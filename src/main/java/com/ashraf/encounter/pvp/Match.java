package com.ashraf.encounter.pvp;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.core.EncounterEntities;
import com.ashraf.encounter.party.Parties;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** One running match (D156): the players of two teams in one arena or field dome, under one mode. */
public final class Match {
    /** Team colours: red and blue. */
    public static final int[] COLORS = {0xFF5555, 0x5599FF};
    static final ChatFormatting[] CHAT = {ChatFormatting.RED, ChatFormatting.BLUE};
    /** Ticks between the result and everyone being sent back. */
    static final int END_TICKS = 60;
    /** Eliminated spectators may drift this far outside the arena. */
    static final double SPECTATOR_MARGIN = 8;

    public record Spot(Vec3 pos, float yaw) {}

    final int id;
    final MinecraftServer server;
    final ServerLevel level;
    final ResourceLocation modeId;
    final ModeDef mode;
    /** The arena's id, or null for a field dome. */
    final ResourceLocation arenaId;
    final String placeName;
    final Bounds base;
    Bounds bounds;
    final List<List<Spot>> spawns;
    final Vec3 bossPoint;
    final MatchState state;
    public final String[] teamNames = new String[MatchState.TEAMS];
    private final Set<UUID> restored = new HashSet<>();
    private MatchState.Phase lastPhase;
    private int endTimer = -1;
    private boolean hudDirty = true;
    // boss-assisted (D157)
    UUID bossId;
    final double[] bossDamage = new double[MatchState.TEAMS];
    private int bossRespawnAt = -1;

    Match(int id, MinecraftServer server, ServerLevel level, ResourceLocation modeId, ModeDef mode, ResourceLocation arenaId, String placeName,
          Bounds bounds, List<List<Spot>> spawns, Vec3 bossPoint, List<List<UUID>> teams, String[] names) {
        this.id = id;
        this.server = server;
        this.level = level;
        this.modeId = modeId;
        this.mode = mode;
        this.arenaId = arenaId;
        this.placeName = placeName;
        this.base = bounds;
        this.bounds = bounds;
        this.spawns = spawns;
        this.bossPoint = bossPoint;
        this.state = new MatchState(mode.rules(), teams);
        System.arraycopy(names, 0, teamNames, 0, MatchState.TEAMS);
        this.lastPhase = state.phase();
    }

    public int id() { return id; }
    public MatchState state() { return state; }
    public ModeDef mode() { return mode; }
    public ResourceLocation modeId() { return modeId; }
    public ResourceLocation arenaId() { return arenaId; }
    public Bounds bounds() { return bounds; }
    public boolean ended() { return state.phase() == MatchState.Phase.ENDED; }
    boolean finished() { return endTimer == 0; }

    List<UUID> everyone() {
        List<UUID> l = new ArrayList<>();
        for (List<UUID> t : state.teams()) l.addAll(t);
        return l;
    }

    ServerPlayer player(UUID u) { return Parties.player(server, u); }

    // ---- start ----

    /** Saves, evens out, equips and places every player (D154, D156). */
    void start() {
        for (int t = 0; t < MatchState.TEAMS; t++) {
            List<UUID> team = state.teams().get(t);
            for (int i = 0; i < team.size(); i++) {
                ServerPlayer p = player(team.get(i));
                if (p == null) continue;
                Snapshot.save(p);
                Snapshot.even(p);
                p.setGameMode(GameType.ADVENTURE);   // no building, no breaking (D156)
                mode.kit().ifPresent(kit -> {
                    p.getInventory().clearContent();
                    for (ItemStack s : kit) {   // armour and a shield are worn; the rest goes in the inventory
                        ItemStack c = s.copy();
                        net.minecraft.world.entity.EquipmentSlot slot = p.getEquipmentSlotForItem(c);
                        boolean wear = slot.isArmor() || slot == net.minecraft.world.entity.EquipmentSlot.OFFHAND;
                        if (wear && p.getItemBySlot(slot).isEmpty()) p.setItemSlot(slot, c);
                        else p.getInventory().add(c);
                    }
                    p.inventoryMenu.broadcastChanges();
                });
                place(p, t, i);
            }
        }
        String vs = teamNames[0] + " vs " + teamNames[1];
        tell(Component.literal(mode.name() + ": " + vs + " at " + placeName + ".").withStyle(ChatFormatting.GOLD));
        if (state.phase() == MatchState.Phase.FIGHT) beginFight();
        else titleAll(Component.literal(String.valueOf(mode.countdown())).withStyle(ChatFormatting.GOLD), Component.literal(vs), 0, 25, 0);
    }

    void place(ServerPlayer p, int team, int index) {
        List<Spot> list = spawns.get(team);
        Spot s = list.get(index % list.size());
        p.teleportTo(level, s.pos().x, s.pos().y, s.pos().z, s.yaw(), 0);
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0;
    }

    private Spot spotOf(UUID u) {
        int t = state.teamOf(u);
        List<Spot> list = spawns.get(t);
        return list.get(state.teams().get(t).indexOf(u) % list.size());
    }

    private void beginFight() {
        titleAll(Component.literal("Fight!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), Component.empty(), 0, 20, 10);
        sound(SoundEvents.RAID_HORN.value(), 0.8F, 1.2F);
        if (mode.boss().isPresent()) spawnBoss();
    }

    // ---- tick ----

    void tick() {
        if (endTimer > 0) {
            if (--endTimer == 0) restoreAll();
            return;
        }
        int before = state.ticksLeft();
        List<UUID> back = state.tick();
        MatchState.Phase ph = state.phase();
        if (ph != lastPhase) {
            if (lastPhase == MatchState.Phase.COUNTDOWN && ph != MatchState.Phase.ENDED) beginFight();
            if (ph == MatchState.Phase.OVERTIME) beginOvertime();
            lastPhase = ph;
            hudDirty = true;
        }
        if (ph == MatchState.Phase.COUNTDOWN) {
            int sec = (state.ticksLeft() + 19) / 20;
            if (sec != (before + 19) / 20 && sec > 0) {
                titleAll(Component.literal(String.valueOf(sec)).withStyle(ChatFormatting.GOLD), Component.empty(), 0, 25, 0);
                sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1F, 1F);
            }
            for (UUID u : everyone()) {   // nobody leaves their spawn before "Fight!"
                ServerPlayer p = player(u);
                Spot s = spotOf(u);
                if (p != null && p.position().distanceToSqr(s.pos()) > 0.25) p.teleportTo(level, s.pos().x, s.pos().y, s.pos().z, p.getYRot(), p.getXRot());
            }
        }
        for (UUID u : back) respawn(u);
        if (ph == MatchState.Phase.OVERTIME && base.dome()) bounds = base.scaled(1 - 0.5 * state.overtimeProgress());
        keepInside();
        if (state.ticks() % 10 == 0) drawBounds();
        if (state.fighting() && mode.boss().isPresent()) tickBoss();
        if (ph == MatchState.Phase.ENDED) {
            finish();
            return;
        }
        if (hudDirty || state.ticks() % 20 == 0) {
            hudDirty = false;
            for (UUID u : everyone()) {
                ServerPlayer p = player(u);
                if (p != null) PvpNet.sendHud(p, this);
            }
        }
    }

    /** Match players stay inside (spectators within a margin); nobody else gets in (D156). */
    private void keepInside() {
        for (UUID u : everyone()) {
            ServerPlayer p = player(u);
            if (p == null || p.level() != level) continue;
            boolean spec = state.isOut(u) || state.isWaiting(u);
            double margin = spec ? SPECTATOR_MARGIN : 0;
            if (!bounds.contains(p.getX(), p.getY(), p.getZ(), margin)) {
                double[] in = bounds.clampInside(p.getX(), p.getY(), p.getZ(), spec ? 0 : 1.5);
                p.teleportTo(level, in[0], in[1], in[2], p.getYRot(), p.getXRot());
                p.setDeltaMovement(Vec3.ZERO);
                p.fallDistance = 0;
                if (!spec) p.displayClientMessage(Component.literal("The arena holds you in.").withStyle(ChatFormatting.GRAY), true);
            }
        }
        if (state.ticks() % 10 != 0) return;
        AABB box = new AABB(base.minX(), base.minY(), base.minZ(), base.maxX(), base.maxY(), base.maxZ()).inflate(1);
        for (ServerPlayer p : level.getEntitiesOfClass(ServerPlayer.class, box, p -> !state.has(p.getUUID()) && !p.isSpectator())) {
            if (!bounds.contains(p.getX(), p.getY(), p.getZ(), 0.5)) continue;
            double[] out = bounds.pushOutside(p.getX(), p.getY(), p.getZ(), 2);
            p.teleportTo(level, out[0], level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    (int) Math.floor(out[0]), (int) Math.floor(out[2])), out[2], p.getYRot(), p.getXRot());
            p.displayClientMessage(Component.literal("A match is on in there.").withStyle(ChatFormatting.GRAY), true);
        }
    }

    /** The arena's edge in particles, so players see the dome (D151): a ring on the ground and one higher up; a box's floor edges. */
    private void drawBounds() {
        var dust = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(1.0F, 0.85F, 0.4F), 1.2F);
        var over = state.phase() == MatchState.Phase.OVERTIME
                ? new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(1.0F, 0.25F, 0.2F), 1.4F) : dust;
        if (bounds.dome()) {
            double r = bounds.radius();
            int n = (int) Math.min(160, Math.max(24, r * 5));
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n;
                level.sendParticles(over, bounds.cx() + Math.cos(a) * r, bounds.cy() + 0.2, bounds.cz() + Math.sin(a) * r, 1, 0, 0, 0, 0);
                if (i % 2 == 0) {
                    double h = r * 0.5, rr = Math.sqrt(r * r - h * h);
                    level.sendParticles(over, bounds.cx() + Math.cos(a) * rr, bounds.cy() + h, bounds.cz() + Math.sin(a) * rr, 1, 0, 0, 0, 0);
                }
            }
        } else {
            // two lines round the walls, at knee and head height whether the floor is the box's lowest layer or one above it (C256)
            for (double y : new double[] {bounds.minY() + 1.4, bounds.minY() + 2.9}) {
                if (y > bounds.maxY()) continue;
                for (double x = bounds.minX(); x <= bounds.maxX(); x += 1) {
                    level.sendParticles(over, x, y, bounds.minZ(), 1, 0, 0, 0, 0);
                    level.sendParticles(over, x, y, bounds.maxZ(), 1, 0, 0, 0, 0);
                }
                for (double z = bounds.minZ(); z <= bounds.maxZ(); z += 1) {
                    level.sendParticles(over, bounds.minX(), y, z, 1, 0, 0, 0, 0);
                    level.sendParticles(over, bounds.maxX(), y, z, 1, 0, 0, 0, 0);
                }
            }
        }
    }

    // ---- eliminations (D153) ----

    /** A lethal hit or a fall: the player is knocked out instead of dying. */
    public void knockOut(ServerPlayer victim, UUID killer) {
        MatchState.Elimination e = state.eliminate(victim.getUUID(), killer);
        if (e == null) return;
        apply(e);
    }

    /** Leaving or logging out (D155, D156). */
    void forfeit(UUID player) {
        MatchState.Elimination e = state.forfeit(player);
        if (e == null) return;
        ServerPlayer p = player(player);
        tell(Component.literal(name(player) + " left the match.").withStyle(ChatFormatting.GRAY));
        if (p != null && !p.hasDisconnected()) toSpectator(p);
        afterElimination(e);
    }

    private void apply(MatchState.Elimination e) {
        ServerPlayer v = player(e.victim());
        String by = e.killer() == null ? "" : " by " + name(e.killer());
        tell(Component.literal(name(e.victim()) + " was eliminated" + by + (e.out() ? "." : " (" + livesText(e.livesLeft()) + " left).")).withStyle(CHAT[state.teamOf(e.victim())]));
        if (v != null) {
            level.playSound(null, v.getX(), v.getY(), v.getZ(), SoundEvents.PLAYER_DEATH, SoundSource.PLAYERS, 1F, 1F);
            Snapshot.even(v);
            toSpectator(v);
            if (e.out()) v.connection.send(new ClientboundSetTitleTextPacket(Component.literal("Eliminated").withStyle(ChatFormatting.GRAY)));
        }
        if (e.firstBlood() && e.killer() != null) {
            ServerPlayer k = player(e.killer());
            if (k != null) give(k, mode.moments().firstBlood());
            tell(Component.literal("First blood: " + name(e.killer()) + "!").withStyle(ChatFormatting.DARK_RED));
        }
        afterElimination(e);
    }

    private void afterElimination(MatchState.Elimination e) {
        if (e.lastStand() != null && !mode.moments().lastStand().isEmpty()) {
            ServerPlayer s = player(e.lastStand());
            if (s != null) give(s, mode.moments().lastStand());
            tell(Component.literal(name(e.lastStand()) + " makes a last stand!").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            sound(SoundEvents.WITHER_SPAWN, 0.4F, 1.4F);
        }
        hudDirty = true;
    }

    private static String livesText(int n) { return n < 0 ? "respawning" : n == 1 ? "1 life" : n + " lives"; }

    private void toSpectator(ServerPlayer p) {
        p.setGameMode(GameType.SPECTATOR);
        p.setDeltaMovement(Vec3.ZERO);
    }

    private void respawn(UUID u) {
        ServerPlayer p = player(u);
        if (p == null) return;
        Snapshot.even(p);
        p.setGameMode(GameType.ADVENTURE);
        Spot s = spotOf(u);
        p.teleportTo(level, s.pos().x, s.pos().y, s.pos().z, s.yaw(), 0);
        hudDirty = true;
    }

    private void beginOvertime() {
        titleAll(Component.literal("Overtime").withStyle(ChatFormatting.RED, ChatFormatting.BOLD),
                Component.literal(base.dome() ? "Nowhere to hide: the dome closes in" : "Nowhere to hide"), 5, 40, 10);
        sound(SoundEvents.ELDER_GUARDIAN_CURSE, 0.6F, 1F);
        for (UUID u : everyone()) {
            ServerPlayer p = player(u);
            if (p != null && state.active(u)) give(p, mode.moments().overtime().effects());
        }
    }

    // ---- boss-assisted (D157) ----

    private void spawnBoss() {
        ModeDef.BossRule rule = mode.boss().orElseThrow();
        BossEntity b = EncounterEntities.BOSS.get().create(level);
        if (b == null || !b.setDefinition(rule.id())) {
            Encounter.LOG.error("Match {}: boss {} could not be made", id, rule.id());
            return;
        }
        b.moveTo(bossPoint.x, bossPoint.y, bossPoint.z, 0, 0);
        b.setHome(BlockPos.containing(bossPoint));
        b.addTag(Pvp.MATCH_BOSS_TAG);
        b.finalizeSpawn(level, level.getCurrentDifficultyAt(b.blockPosition()), MobSpawnType.COMMAND, null);
        level.addFreshEntity(b);
        bossId = b.getUUID();
        bossDamage[0] = bossDamage[1] = 0;
        tell(Component.literal(b.getDisplayName().getString() + " enters the arena. Its fall gives a boon.").withStyle(ChatFormatting.DARK_PURPLE));
    }

    public BossEntity boss() {
        return bossId != null && level.getEntity(bossId) instanceof BossEntity b && b.isAlive() ? b : null;
    }

    private void tickBoss() {
        BossEntity b = boss();
        if (b != null) {
            if (!bounds.contains(b.getX(), b.getY(), b.getZ(), 0)) b.teleportTo(bossPoint.x, bossPoint.y, bossPoint.z);
            return;
        }
        int respawn = mode.boss().get().respawn();
        if (bossId != null && bossRespawnAt < 0) {   // gone without onBossDeath (removed): treat as killed by nobody
            bossId = null;
            bossRespawnAt = respawn > 0 ? state.ticks() + respawn * 20 : Integer.MAX_VALUE;
        }
        if (bossRespawnAt >= 0 && state.ticks() >= bossRespawnAt) {
            bossRespawnAt = -1;
            spawnBoss();
        }
    }

    /** Called when the match's boss dies: the boon goes to the team that earned it. */
    void onBossDeath(UUID lastHitter) {
        ModeDef.BossRule rule = mode.boss().orElseThrow();
        int team;
        if (rule.boonBy().equals("most_damage")) team = bossDamage[0] == bossDamage[1] ? -1 : bossDamage[0] > bossDamage[1] ? 0 : 1;
        else team = lastHitter == null ? -1 : state.teamOf(lastHitter);
        bossId = null;
        bossRespawnAt = rule.respawn() > 0 ? state.ticks() + rule.respawn() * 20 : Integer.MAX_VALUE;
        if (team < 0) {
            tell(Component.literal("The boss fell, and nobody earned its boon.").withStyle(ChatFormatting.GRAY));
            return;
        }
        for (UUID u : state.teams().get(team)) {
            ServerPlayer p = player(u);
            if (p != null && state.active(u)) give(p, rule.boon());
        }
        titleAll(Component.literal(teamNames[team] + " takes the boon").withStyle(CHAT[team], ChatFormatting.BOLD), Component.empty(), 5, 40, 10);
        sound(SoundEvents.TOTEM_USE, 0.6F, 1F);
        hudDirty = true;
    }

    void bossHurtBy(UUID player, double amount) {
        int t = state.teamOf(player);
        if (t >= 0 && state.active(player)) bossDamage[t] += amount;
    }

    // ---- the end ----

    /** Stops the match now with no winner (an operator, or the server stopping). */
    /** True when an operator or a server stop ended the match: no result, no rewards, no stats (D155, C256). */
    private boolean stopped;

    void stop() {
        if (!ended()) {
            stopped = true;
            state.end(MatchState.DRAW);
        }
        if (endTimer < 0) finish();
        endTimer = 0;
        restoreAll();
    }

    private void finish() {
        if (endTimer >= 0) return;
        endTimer = END_TICKS;
        int w = state.winner();
        for (UUID u : everyone()) {
            ServerPlayer p = player(u);
            if (p == null) continue;
            int t = state.teamOf(u);
            Component title = w == MatchState.DRAW ? Component.literal("Draw").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)
                    : w == t ? Component.literal("Victory").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                    : Component.literal("Defeat").withStyle(ChatFormatting.GRAY, ChatFormatting.BOLD);
            if (stopped) title = Component.literal("Stopped").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD);
            title(p, title, Component.literal(stopped ? "Nobody wins" : w == MatchState.DRAW ? "Nobody wins" : teamNames[w] + " wins"), 5, 50, 10);
            if (!stopped) PvpRewards.result(p, this, w == MatchState.DRAW ? 0 : w == t ? 1 : -1);
            PvpNet.sendHud(p, this);
        }
        tell(Component.literal(stopped ? "The match was stopped: nobody wins, and it counts for nothing."
                : w == MatchState.DRAW ? "The match is a draw." : teamNames[w] + " wins the match.").withStyle(ChatFormatting.GOLD));
        for (UUID u : everyone()) {
            tell(Component.literal("  " + name(u) + ": " + state.kills(u) + " eliminations, " + Math.round(state.damage(u)) + " damage")
                    .withStyle(CHAT[state.teamOf(u)]));
        }
        BossEntity b = boss();
        if (b != null) b.discard();
        bossId = null;
    }

    /** Everyone online gets their snapshot back; the rest get it when they next log in (D154). */
    void restoreAll() {
        for (UUID u : everyone()) {
            if (restored.contains(u)) continue;
            ServerPlayer p = player(u);
            if (p == null || p.hasDisconnected()) continue;
            Snapshot.restore(p);
            PvpNet.sendHudOff(p);
            restored.add(u);
        }
        AABB box = new AABB(base.minX(), base.minY(), base.minZ(), base.maxX(), base.maxY(), base.maxZ()).inflate(4);
        Set<UUID> all = new HashSet<>(everyone());
        for (Entity e : level.getEntitiesOfClass(Entity.class, box, e -> e instanceof ItemEntity
                || e instanceof Projectile pr && pr.getOwner() != null && all.contains(pr.getOwner().getUUID()))) e.discard();
        BossEntity b = boss();
        if (b != null) b.discard();
    }

    // ---- helpers ----

    public String name(UUID u) {
        ServerPlayer p = player(u);
        return p != null ? p.getGameProfile().getName() : "someone";
    }

    void tell(Component c) {
        for (UUID u : everyone()) {
            ServerPlayer p = player(u);
            if (p != null) p.sendSystemMessage(c);
        }
    }

    private void titleAll(Component title, Component sub, int in, int stay, int out) {
        for (UUID u : everyone()) {
            ServerPlayer p = player(u);
            if (p != null) title(p, title, sub, in, stay, out);
        }
    }

    private static void title(ServerPlayer p, Component title, Component sub, int in, int stay, int out) {
        p.connection.send(new ClientboundSetTitlesAnimationPacket(in, stay, out));
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(sub));
        p.connection.send(new ClientboundSetTitleTextPacket(title));
    }

    private void sound(net.minecraft.sounds.SoundEvent s, float vol, float pitch) {
        for (UUID u : everyone()) {
            ServerPlayer p = player(u);
            if (p != null) p.playNotifySound(s, SoundSource.MASTER, vol, pitch);
        }
    }

    static void give(ServerPlayer p, List<ModeDef.EffectSpec> effects) {
        for (ModeDef.EffectSpec e : effects) {
            BuiltInRegistries.MOB_EFFECT.getHolder(e.effect()).ifPresentOrElse(
                    h -> p.addEffect(new MobEffectInstance(h, e.seconds() * 20, e.amplifier())),
                    () -> Encounter.LOG.warn("Unknown effect {} in a PvP mode", e.effect()));
        }
    }
}
