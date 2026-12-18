package com.ashraf.encounter.party;

import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.core.events.BossFightEvent;
import com.ashraf.encounter.core.events.PartyLevelEvent;
import com.ashraf.encounter.core.events.PartyXpEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Party XP, levels and perks on the server (0.3, D14 to D16). XP sources: time together, kills with a member near, boss kills with
 * 2+ members, and {@link #grant} for anything else (quests in 0.4). Perks: auras, extra boss loot, more party XP, more slots, more
 * vanilla experience. All numbers come from {@link ProgressionRegistry} (the progression file); the rules are in {@link PartyXp}.
 */
public final class PartyProgress {
    private PartyProgress() {}

    private static final int MINUTE = 20 * 60;
    /** Kill XP already given per party in the current minute (party id to [minute, xp]); in memory only. */
    private static final Map<UUID, long[]> KILL_WINDOW = new ConcurrentHashMap<>();
    /** Players picking up an experience orb right now (player to server tick), so only orb experience gets {@code xp_bonus}. */
    private static final Map<UUID, Integer> PICKING = new ConcurrentHashMap<>();

    static void register() {
        NeoForge.EVENT_BUS.addListener(PartyProgress::onTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingDeathEvent.class, PartyProgress::onKill);
        NeoForge.EVENT_BUS.addListener(PartyProgress::onBossDefeated);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, PlayerXpEvent.PickupXp.class, PartyProgress::onPickupXp);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, PlayerXpEvent.XpChange.class, PartyProgress::onXpChange);
    }

    // ---- the public API ----

    /** The level of a party (1 if there is no such party). */
    public static int level(MinecraftServer server, UUID partyId) {
        PartyBook.Party p = Parties.book(server).byId(partyId);
        return p == null ? 1 : ProgressionRegistry.current().levelFor(p.xp());
    }

    /**
     * Gives a party XP (for quests and other mods; D14). The party's {@code party_xp_bonus} is added. Posts {@link PartyXpEvent}, and on
     * a new level {@link PartyLevelEvent} with a title for the online members. Returns the XP actually added (0 if no such party).
     */
    public static long grant(MinecraftServer server, UUID partyId, long amount, String reason) {
        PartyData data = PartyData.get(server);
        PartyBook.Party p = data.book().byId(partyId);
        if (p == null || amount <= 0) return 0;
        PartyProgression prog = ProgressionRegistry.current();
        int oldLevel = prog.levelFor(p.xp());
        long add = PartyXp.withBonus(amount, prog.sum(oldLevel, "party_xp_bonus"));
        long xp = data.book().addXp(partyId, add);
        data.setDirty();
        int newLevel = prog.levelFor(xp);
        NeoForge.EVENT_BUS.post(new PartyXpEvent(partyId, add, xp, reason == null ? "" : reason));
        if (newLevel > oldLevel) levelUp(server, p, oldLevel, newLevel, prog);
        PartySync.push(server, p.members());
        return add;
    }

    /** Chance (0 to 1) that this player gets one extra per-player boss loot roll (the {@code boss_loot_bonus} perk). */
    public static double bossLootChance(MinecraftServer server, UUID player) {
        PartyBook book = Parties.book(server);
        PartyBook.Party p = book == null ? null : book.partyOf(player);
        if (p == null) return 0;
        PartyProgression prog = ProgressionRegistry.current();
        return prog.bossLootChance(prog.levelFor(p.xp()));
    }

    private static void levelUp(MinecraftServer server, PartyBook.Party p, int oldLevel, int newLevel, PartyProgression prog) {
        List<String> unlocked = new ArrayList<>();
        for (PartyProgression.Level l : prog.levels()) {
            if (l.level() > oldLevel && l.level() <= newLevel) for (PartyProgression.PerkDef perk : l.perks()) unlocked.add(PartyText.describe(perk));
        }
        Component title = Component.literal("Party level " + newLevel + "!").withStyle(ChatFormatting.GOLD);
        Component sub = Component.literal(unlocked.isEmpty() ? Parties.displayName(server, p) : unlocked.size() == 1 ? unlocked.get(0) : unlocked.size() + " new perks")
                .withStyle(ChatFormatting.YELLOW);
        for (UUID m : p.members()) {
            ServerPlayer sp = server.getPlayerList().getPlayer(m);
            if (sp == null) continue;
            sp.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
            sp.connection.send(new ClientboundSetTitleTextPacket(title));
            sp.connection.send(new ClientboundSetSubtitleTextPacket(sub));
            sp.sendSystemMessage(Component.literal("Your party reached level " + newLevel + "." + (unlocked.isEmpty() ? "" : " Unlocked: " + String.join(", ", unlocked) + "."))
                    .withStyle(ChatFormatting.GOLD));
        }
        NeoForge.EVENT_BUS.post(new PartyLevelEvent(p.id, oldLevel, newLevel));
    }

    // ---- XP sources ----

    private static void onTick(ServerTickEvent.Post e) {
        MinecraftServer server = e.getServer();
        int tick = server.getTickCount();
        if (tick % MINUTE == 0) {
            long minute = tick / MINUTE;
            KILL_WINDOW.values().removeIf(w -> w[0] < minute);   // old minutes and disbanded parties (review C29)
            togetherTick(server);
        }
        if (tick % (20 * ProgressionRegistry.current().auraIntervalSeconds()) == 0) auraTick(server);
    }

    /** Once a minute: every party with 2+ members together (online, alive, within {@code together_radius}) earns XP. Public for tests. */
    public static void togetherTick(MinecraftServer server) {
        PartyProgression prog = ProgressionRegistry.current();
        if (prog.xp().togetherPerMinute() <= 0) return;
        for (PartyBook.Party p : Parties.book(server).all()) {
            List<PartyXp.Spot> spots = new ArrayList<>();
            for (ServerPlayer m : active(server, p)) spots.add(spot(m));
            if (spots.size() >= 2 && PartyXp.together(spots, prog.xp().togetherRadius())) grant(server, p.id, prog.xp().togetherPerMinute(), "together");
        }
    }

    private static void onKill(LivingDeathEvent e) {
        LivingEntity victim = e.getEntity();
        if (e.isCanceled() || victim instanceof BossEntity || !(victim instanceof Enemy) || !(e.getSource().getEntity() instanceof ServerPlayer killer)) return;
        MinecraftServer server = killer.getServer();
        PartyBook.Party p = server == null ? null : Parties.book(server).partyOf(killer.getUUID());
        if (p == null) return;
        PartyProgression.XpRules rules = ProgressionRegistry.current().xp();
        if (rules.kill() <= 0) return;
        List<PartyXp.Spot> others = new ArrayList<>();
        for (ServerPlayer m : active(server, p)) if (m != killer) others.add(spot(m));
        if (!PartyXp.anyNear(spot(killer), others, rules.killRadius())) return;
        long minute = server.getTickCount() / MINUTE;
        long[] w = KILL_WINDOW.compute(p.id, (k, old) -> old == null || old[0] != minute ? new long[]{minute, 0} : old);
        long amount = PartyXp.underKillCap(w[1], rules.kill(), rules.killCapPerMinute());
        if (amount <= 0) return;
        w[1] += amount;
        grant(server, p.id, amount, "kill");
    }

    private static void onBossDefeated(BossFightEvent.Defeated e) {
        BossEntity boss = e.getBoss();
        MinecraftServer server = boss.getServer();
        if (server == null || boss.definition() == null) return;
        PartyBook book = Parties.book(server);
        Map<UUID, Integer> perParty = new LinkedHashMap<>();
        for (UUID u : e.getParticipants()) {
            PartyBook.Party p = book.partyOf(u);
            if (p != null) perParty.merge(p.id, 1, Integer::sum);
        }
        PartyProgression.XpRules rules = ProgressionRegistry.current().xp();
        perParty.forEach((partyId, count) -> {
            long xp = PartyXp.bossXp(rules, count, boss.definition().health());
            if (xp <= 0) return;
            long added = grant(server, partyId, xp, "boss");
            PartyBook.Party p = book.byId(partyId);
            if (p != null) Parties.tellParty(server, p.leader(), "+" + added + " party XP for defeating " + boss.getName().getString() + ".", null);
        });
    }

    // ---- perks ----

    /** Every aura interval: members near another member get the party's aura effects. Public for tests. */
    public static void auraTick(MinecraftServer server) {
        PartyProgression prog = ProgressionRegistry.current();
        int duration = (prog.auraIntervalSeconds() + 2) * 20;   // outlasts the interval, so the effect never blinks off between refreshes
        for (PartyBook.Party p : Parties.book(server).all()) {
            List<PartyProgression.Aura> auras = prog.auras(prog.levelFor(p.xp()));
            if (auras.isEmpty()) continue;
            List<ServerPlayer> act = active(server, p);
            if (act.size() < 2) continue;
            for (ServerPlayer m : act) {
                List<PartyXp.Spot> others = new ArrayList<>();
                for (ServerPlayer o : act) if (o != m) others.add(spot(o));
                for (PartyProgression.Aura a : auras) {
                    if (!PartyXp.anyNear(spot(m), others, a.radius())) continue;
                    ResourceLocation id = ResourceLocation.tryParse(a.effect());
                    var holder = id == null ? null : BuiltInRegistries.MOB_EFFECT.getHolder(id).orElse(null);
                    if (holder != null) m.addEffect(new MobEffectInstance(holder, duration, a.amplifier(), true, false, true));
                }
            }
        }
    }

    private static void onPickupXp(PlayerXpEvent.PickupXp e) {
        if (!e.isCanceled() && e.getEntity() instanceof ServerPlayer sp && sp.getServer() != null) PICKING.put(sp.getUUID(), sp.getServer().getTickCount());
    }

    /** {@code xp_bonus}: experience from an orb picked up this tick grows while another member is near. */
    private static void onXpChange(PlayerXpEvent.XpChange e) {
        if (!(e.getEntity() instanceof ServerPlayer sp) || sp.getServer() == null) return;
        Integer tick = PICKING.remove(sp.getUUID());
        if (tick == null || tick != sp.getServer().getTickCount() || e.isCanceled() || e.getAmount() <= 0) return;
        MinecraftServer server = sp.getServer();
        PartyBook.Party p = Parties.book(server).partyOf(sp.getUUID());
        if (p == null) return;
        PartyProgression prog = ProgressionRegistry.current();
        int level = prog.levelFor(p.xp());
        double bonus = prog.sum(level, "xp_bonus");
        if (bonus <= 0) return;
        List<PartyXp.Spot> others = new ArrayList<>();
        for (ServerPlayer m : active(server, p)) if (m != sp) others.add(spot(m));
        if (PartyXp.anyNear(spot(sp), others, prog.xpBonusRadius(level))) e.setAmount(PartyXp.vanillaXpWithBonus(e.getAmount(), bonus, sp.getRandom().nextDouble()));
    }

    // ---- helpers ----

    /** Online members who are alive and not spectators. */
    static List<ServerPlayer> active(MinecraftServer server, PartyBook.Party p) {
        List<ServerPlayer> out = new ArrayList<>();
        for (UUID m : p.members()) {
            ServerPlayer sp = Parties.player(server, m);
            if (sp != null && sp.isAlive() && !sp.isSpectator()) out.add(sp);
        }
        return out;
    }

    static PartyXp.Spot spot(ServerPlayer p) {
        return new PartyXp.Spot(p.level().dimension().location().toString(), p.getX(), p.getY(), p.getZ());
    }
}
