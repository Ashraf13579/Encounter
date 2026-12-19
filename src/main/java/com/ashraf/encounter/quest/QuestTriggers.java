package com.ashraf.encounter.quest;

import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.core.events.BossFightEvent;
import com.ashraf.encounter.core.events.PartyEvent;
import com.ashraf.encounter.party.Parties;
import com.ashraf.encounter.party.PartyBook;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiFunction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * What moves quests (D112, D117, D127): kills and boss defeats from their events; carried items, places and flags checked once a
 * second (and right after anything that could change them). Also the deliver turn-in and logins (owed rewards, D115).
 */
public final class QuestTriggers {
    private static final Set<UUID> SOON = new HashSet<>();
    private static int tick;

    private QuestTriggers() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(QuestTriggers::onDeath);
        NeoForge.EVENT_BUS.addListener(QuestTriggers::onBossDefeated);
        NeoForge.EVENT_BUS.addListener(QuestTriggers::onTick);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer sp) {
                Quests.payOwed(sp);
                recheckSoon(sp);
                PartyBook.Party pt = Quests.party(sp);
                QuestNet.refresh(sp.getServer(), sp, pt == null ? null : pt.id);   // the tracker's lines (D131)
            }
        });
        NeoForge.EVENT_BUS.addListener((PartyEvent.Left e) -> {
            MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            if (server == null) return;
            if (Parties.book(server).byId(e.getParty()) == null) PartyQuestData.get(server).drop(e.getParty());   // disbanded (D114)
            ServerPlayer sp = Parties.player(server, e.getPlayer());
            if (sp != null) QuestNet.refresh(server, sp, null);   // the party's quests leave the tracker
        });
        NeoForge.EVENT_BUS.addListener((PartyEvent.Joined e) -> {
            MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            ServerPlayer sp = server == null ? null : Parties.player(server, e.getPlayer());
            if (sp != null) QuestNet.refresh(server, sp, null);   // the party's quests join the log and tracker
        });
    }

    // ---- kills and bosses (counted, D112) ----

    private static void onDeath(LivingDeathEvent e) {
        if (!(e.getSource().getEntity() instanceof ServerPlayer killer) || e.getEntity() == killer) return;
        LivingEntity victim = e.getEntity();
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(victim.getType()).toString();
        Quests.progress(killer, "kill", (o, c) -> kills(o, id, victim) ? c + 1 : c);
    }

    static boolean kills(QuestDef.Objective o, String entityId, LivingEntity victim) {
        if (!o.entity().isEmpty()) return o.entity().equals(entityId);
        ResourceLocation tag = ResourceLocation.tryParse(o.tag().startsWith("#") ? o.tag().substring(1) : o.tag());
        return tag != null && victim.getType().is(TagKey.create(Registries.ENTITY_TYPE, tag));
    }

    /** Every participant's own quests get one; each party's quests get one, however many members took part (D127). */
    private static void onBossDefeated(BossFightEvent.Defeated e) {
        BossEntity boss = e.getBoss();
        MinecraftServer server = boss.getServer();
        if (server == null) return;
        String bossId = boss.definitionId();
        BiFunction<QuestDef.Objective, Integer, Integer> f = (o, c) -> o.type().equals("boss") && o.boss().equals(bossId) ? c + 1 : c;
        Set<UUID> partiesDone = new HashSet<>();
        for (UUID u : e.getParticipants()) {
            ServerPlayer p = server.getPlayerList().getPlayer(u);
            if (p == null) p = Parties.player(server, u);
            if (p == null) continue;
            Quests.progressBook(p, false, f);
            PartyBook.Party pt = Quests.party(p);
            if (pt != null && partiesDone.add(pt.id)) Quests.progressBook(p, true, f);
        }
    }

    // ---- items, places, flags (state, D117) ----

    /** Check this player's item, place and flag objectives now. */
    public static void recheck(ServerPlayer p) {
        SOON.remove(p.getUUID());
        Quests.progressBook(p, false, (o, c) -> state(o, c, List.of(p)));
        PartyBook.Party pt = Quests.party(p);
        if (pt != null) {
            int serverRange = com.ashraf.encounter.core.EncounterConfig.questPartyRange();
            Quests.progressPerQuest(p, true, def -> {   // carried items count only within the quest's range of p (D127)
                int range = def.rangeWith(serverRange);
                List<ServerPlayer> group = Quests.audience(p.getServer(), pt.id, p).stream().filter(m -> Quests.inRange(m, p, range)).toList();
                return (o, c) -> state(o, c, group);
            }, null);
        }
    }

    /** Check this player at the next tick (used from inside a progress update, to avoid running one inside another). */
    static void recheckSoon(ServerPlayer p) { SOON.add(p.getUUID()); }

    private static void onTick(ServerTickEvent.Post e) {
        MinecraftServer server = e.getServer();
        boolean second = ++tick % 20 == 0;
        if (!second && SOON.isEmpty()) return;
        for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers()))
            if (second || SOON.contains(p.getUUID())) recheck(p);
        SOON.clear();
    }

    /**
     * The new count of a state objective for a group of players (one player, or a party's online members): collect adds up what they
     * carry; reach and flag are done (1) once any of them has it and stay done. Other types are left as they are.
     */
    static int state(QuestDef.Objective o, int count, List<ServerPlayer> group) {
        switch (o.type()) {
            case "collect" -> {
                ResourceLocation id = ResourceLocation.tryParse(o.item());
                Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
                if (item == null) return count;
                int n = 0;
                for (ServerPlayer p : group) n += p.getInventory().countItem(item);
                return n;
            }
            case "reach" -> {
                if (count >= 1) return count;
                for (ServerPlayer p : group) if (reached(o, p)) return 1;
                return count;
            }
            case "flag" -> {
                if (count >= 1) return count;
                for (ServerPlayer p : group) if (Quests.data(p).hasFlag(o.flag())) return 1;
                return count;
            }
            default -> { return count; }
        }
    }

    static boolean reached(QuestDef.Objective o, ServerPlayer p) {
        if (!o.nearBoss().isEmpty()) {
            return !p.level().getEntitiesOfClass(BossEntity.class, p.getBoundingBox().inflate(o.radius()),
                    b -> b.isAlive() && o.nearBoss().equals(b.definitionId()) && b.distanceTo(p) <= o.radius()).isEmpty();
        }
        if (!p.level().dimension().location().toString().equals(o.dimension())) return false;
        Vec3 at = new Vec3(o.pos().get(0) + 0.5, o.pos().get(1), o.pos().get(2) + 0.5);
        return p.position().distanceTo(at) <= o.radius();
    }

    // ---- deliver (D112) ----

    /**
     * Hands over the items of {@code id}'s current deliver objectives from {@code p}'s inventory (as many as are still needed).
     * Returns a line for the player: what was handed over, or why nothing was.
     */
    public static String deliver(ServerPlayer p, ResourceLocation id) {
        return handIn(p, id).line();
    }

    /** What a turn-in did: how many items were handed over (0: nothing, see {@code line}) and the line for the player. */
    public record Delivery(int items, String line) {}

    /** {@link #deliver}, also saying how many items went (a dialogue's turn_in stops its choice on 0, D135). */
    public static Delivery handIn(ServerPlayer p, ResourceLocation id) {
        QuestDef def = QuestRegistry.get(id).orElse(null);
        if (def == null) return new Delivery(0, "No such quest.");
        QuestBook book = Quests.bookFor(p, def);
        QuestProgress prog = book == null ? null : book.active().get(id.toString());
        if (prog == null || !prog.valid(def)) return new Delivery(0, "You do not have that quest.");
        List<QuestDef.Objective> obj = def.stages().get(prog.stage()).objectives();
        int[] give = new int[obj.size()];
        int total = 0;
        for (int k = 0; k < obj.size(); k++) {
            QuestDef.Objective o = obj.get(k);
            if (!o.type().equals("deliver")) continue;
            ResourceLocation iid = ResourceLocation.tryParse(o.item());
            Item item = iid == null ? null : BuiltInRegistries.ITEM.getOptional(iid).orElse(null);
            int need = o.target() - prog.count(k);
            if (item == null || need <= 0) continue;
            give[k] = take(p, item, need);
            total += give[k];
        }
        if (total == 0) return new Delivery(0, obj.stream().anyMatch(o -> o.type().equals("deliver")) ? "You have nothing this quest asks for." : "This stage asks for nothing to be brought.");
        int[] k = {0};   // update() visits the stage's objectives in order, so a counter finds each one's share
        Quests.progressBook(p, def.party(), (o, c) -> c + give[k[0]++], id.toString());
        return new Delivery(total, "Handed over " + total + " item" + (total == 1 ? "" : "s") + " for " + def.title() + ".");
    }

    private static int take(ServerPlayer p, Item item, int max) {
        int taken = 0;
        var inv = p.getInventory();
        for (int s = 0; s < inv.getContainerSize() && taken < max; s++) {
            ItemStack st = inv.getItem(s);
            if (st.is(item)) {
                int n = Math.min(st.getCount(), max - taken);
                st.shrink(n);
                taken += n;
            }
        }
        if (taken > 0) inv.setChanged();
        return taken;
    }
}
