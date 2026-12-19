package com.ashraf.encounter.pvp;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.BossEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** The running matches (D156) and the game events that keep them fair: damage, eliminations, isolation, logouts, containers. */
public final class Matches {
    /** At most this many matches at once (D162). */
    public static final int MAX_MATCHES = 16;
    private static final List<Match> RUNNING = new ArrayList<>();
    private static int nextId = 1;

    private Matches() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, Matches::onIncoming);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Matches::onDamagePre);
        NeoForge.EVENT_BUS.addListener(Matches::onDamagePost);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGH, Matches::onDeath);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) leave(p.getUUID());
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) onLogin(p);
        });
        NeoForge.EVENT_BUS.addListener((PlayerContainerEvent.Open e) -> {
            if (e.getEntity() instanceof ServerPlayer p && of(p.getUUID()) != null && e.getContainer() != p.inventoryMenu) {
                p.closeContainer();
                p.displayClientMessage(net.minecraft.network.chat.Component.literal("No containers during a match."), true);
            }
        });
        NeoForge.EVENT_BUS.addListener((ItemTossEvent e) -> {
            if (e.getPlayer() instanceof ServerPlayer p && of(p.getUUID()) != null) {
                e.setCanceled(true);   // the event takes the stack out of the inventory either way: give it back (D154)
                p.getInventory().add(e.getEntity().getItem().copy());
                p.inventoryMenu.broadcastChanges();
            }
        });
        NeoForge.EVENT_BUS.addListener((BlockEvent.BreakEvent e) -> {
            if (e.getPlayer() instanceof ServerPlayer p && of(p.getUUID()) != null) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> stopAll());
        // C254: a crash skips ServerStoppingEvent. No match state may carry over into the next server, in this JVM or after a
        // restart; the players' snapshots are on the players (saved with them) and restore at their next login.
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerAboutToStartEvent e) -> resetAtStartup());
    }

    /** Test hook (C254): drops one match as a crash would, with no stop and no restore. */
    public static void forgetForTest(Match m) {
        RUNNING.remove(m);
    }

    /** Forgets every match without touching players (they are restored from their own snapshots when they log in), C254. */
    public static void resetAtStartup() {
        RUNNING.clear();
        PvpCommands.clear();
    }

    // ---- lookups ----

    /** The match the player is in (until everyone is sent back), or null. */
    public static Match of(UUID player) {
        for (Match m : RUNNING) if (m.state.has(player) && !m.finished()) return m;
        return null;
    }

    public static List<Match> running() { return List.copyOf(RUNNING); }

    public static Match byId(int id) {
        for (Match m : RUNNING) if (m.id == id) return m;
        return null;
    }

    public static boolean arenaBusy(ResourceLocation arena) {
        for (Match m : RUNNING) if (arena.equals(m.arenaId)) return true;
        return false;
    }

    // ---- starting ----

    /**
     * Starts a match. {@code arenaId} null = a field dome between the two teams' first players. Returns the match, or throws
     * {@link IllegalStateException} with the reason in player words.
     */
    public static Match start(MinecraftServer server, ResourceLocation modeId, ResourceLocation arenaId, List<List<ServerPlayer>> teams, String[] names) {
        ModeDef mode = Pvp.MODES.get(modeId).orElseThrow(() -> new IllegalStateException("There is no PvP mode " + modeId + "."));
        if (RUNNING.size() >= MAX_MATCHES) throw new IllegalStateException("Too many matches are running; try again soon.");
        for (List<ServerPlayer> t : teams) {
            if (t.isEmpty()) throw new IllegalStateException("A team has nobody in it.");
            if (t.size() > mode.teamSize()) throw new IllegalStateException(mode.name() + " has at most " + mode.teamSize() + " a side.");
            for (ServerPlayer p : t) {
                if (of(p.getUUID()) != null) throw new IllegalStateException(p.getGameProfile().getName() + " is already in a match.");
                if (!p.isAlive()) throw new IllegalStateException(p.getGameProfile().getName() + " is not alive.");
            }
        }
        List<List<UUID>> ids = new ArrayList<>();
        for (List<ServerPlayer> t : teams) ids.add(t.stream().map(ServerPlayer::getUUID).toList());
        Match m;
        if (arenaId != null) {
            ArenaDef a = Pvp.ARENAS.get(arenaId).orElseThrow(() -> new IllegalStateException("There is no PvP arena " + arenaId + "."));
            if (!a.hosts(modeId)) throw new IllegalStateException(a.name() + " does not host " + mode.name() + ".");
            if (arenaBusy(arenaId)) throw new IllegalStateException(a.name() + " is in use.");
            ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, a.dimension()));
            if (level == null) throw new IllegalStateException("The arena's world " + a.dimension() + " does not exist.");
            if (mode.boss().isPresent() && a.boss().isEmpty()) throw new IllegalStateException(a.name() + " has no boss point.");
            Bounds b = a.shape().bounds();
            List<List<Match.Spot>> spawns = new ArrayList<>();
            for (int t = 0; t < MatchState.TEAMS; t++) {
                List<Match.Spot> l = new ArrayList<>();
                for (ArenaDef.Spawn s : a.spawns()) {
                    if (s.team() != t) continue;
                    Vec3 v = new Vec3(s.pos().get(0), s.pos().get(1), s.pos().get(2));
                    l.add(new Match.Spot(v, s.yaw().orElse(yawTo(v, b.cx(), b.cz()))));
                }
                spawns.add(l);
            }
            Vec3 boss = a.boss().map(l -> new Vec3(l.get(0), l.get(1), l.get(2))).orElse(new Vec3(b.cx(), b.cy(), b.cz()));
            m = new Match(nextId++, server, level, modeId, mode, arenaId, a.name(), b, spawns, boss, ids, names);
        } else {
            m = field(server, modeId, mode, teams, ids, names);
        }
        RUNNING.add(m);
        m.start();
        Encounter.LOG.info("PvP match {} started: {} at {}, {} vs {}", m.id, modeId, m.placeName, names[0], names[1]);
        return m;
    }

    /** A field dome (D151): centred halfway between the two teams' first players, spawns on opposite sides. */
    private static Match field(MinecraftServer server, ResourceLocation modeId, ModeDef mode, List<List<ServerPlayer>> teams, List<List<UUID>> ids, String[] names) {
        ServerPlayer a = teams.get(0).get(0), b = teams.get(1).get(0);
        if (a.level() != b.level()) throw new IllegalStateException("Both sides must be in the same world for a field match.");
        if (a.distanceTo(b) > 48) throw new IllegalStateException("Stand within 48 blocks of each other for a field match.");
        ServerLevel level = a.serverLevel();
        double r = mode.fieldRadius();
        double cx = (a.getX() + b.getX()) / 2, cz = (a.getZ() + b.getZ()) / 2;
        double cy = Math.min(a.getY(), b.getY());
        Bounds bounds = Bounds.dome(cx, cy, cz, r);
        double[] s = Bounds.fieldSpawns(a.getX(), a.getZ(), b.getX(), b.getZ(), cx, cz, r, 3);
        Vec3 sa = ground(level, s[0], s[1], a.position(), bounds), sb = ground(level, s[2], s[3], b.position(), bounds);
        List<List<Match.Spot>> spawns = List.of(List.of(new Match.Spot(sa, yawTo(sa, cx, cz))), List.of(new Match.Spot(sb, yawTo(sb, cx, cz))));
        Vec3 boss = ground(level, cx, cz, new Vec3(cx, cy, cz), bounds);
        return new Match(nextId++, server, level, modeId, mode, null, "a field dome", bounds, spawns, boss, ids, names);
    }

    /** The top of the ground at (x, z) when it is inside the dome; else {@code fallback}. */
    private static Vec3 ground(ServerLevel level, double x, double z, Vec3 fallback, Bounds b) {
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
        Vec3 v = new Vec3(x, y, z);
        return b.contains(v.x, v.y, v.z, -1) ? v : fallback;
    }

    private static float yawTo(Vec3 from, double x, double z) {
        return (float) Math.toDegrees(Math.atan2(-(x - from.x), z - from.z));
    }

    // ---- ticking and stopping ----

    private static void tick() {
        if (RUNNING.isEmpty()) return;
        for (Match m : List.copyOf(RUNNING)) {
            try {
                m.tick();
            } catch (RuntimeException ex) {
                Encounter.LOG.error("PvP match {} failed; stopping it and sending everyone back", m.id, ex);
                m.stop();
            }
            if (m.finished()) RUNNING.remove(m);
        }
    }

    /** An operator's stop (D155): no winner, everyone sent back now. */
    public static boolean stop(int id) {
        Match m = byId(id);
        if (m == null) return false;
        m.stop();
        RUNNING.remove(m);
        return true;
    }

    public static void stopAll() {
        for (Match m : List.copyOf(RUNNING)) m.stop();
        RUNNING.clear();
    }

    /** Leaving a match (a command or a logout): eliminated for good (D155). False when not in one. */
    public static boolean leave(UUID player) {
        Match m = of(player);
        if (m == null || m.ended()) return false;
        m.forfeit(player);
        return true;
    }

    /**
     * At login: a player with a snapshot gets it back and the snapshot is cleared, so it is restored exactly once (C254). They came
     * back after the match, after a crash (no match runs any more), or mid-match after a logout (out of it already). Public for the
     * GameTest. True when something was restored.
     */
    public static boolean onLogin(ServerPlayer p) {
        if (!Snapshot.has(p)) return false;
        Match m = of(p.getUUID());
        if (m != null && !m.ended()) m.forfeit(p.getUUID());
        Snapshot.restore(p);   // came back after the match, after a crash, or mid-match after a logout (D154)
        PvpNet.sendHudOff(p);
        return true;
    }

    // ---- damage (D153, D156) ----

    /** The player behind a hit: the attacker itself, or a pet's owner. */
    static ServerPlayer playerBehind(Entity e) {
        if (e instanceof ServerPlayer p) return p;
        if (e instanceof OwnableEntity o && o.getOwner() instanceof ServerPlayer p) return p;
        return null;
    }

    /** Which match boss this is, or null. */
    private static Match bossMatch(Entity e) {
        if (!(e instanceof BossEntity b) || !b.getTags().contains(Pvp.MATCH_BOSS_TAG)) return null;
        for (Match m : RUNNING) if (b.getUUID().equals(m.bossId)) return m;
        return null;
    }

    /**
     * Who may hurt whom (D156). Match players only hurt each other by the mode's rules; nobody outside hurts them or is hurt by
     * them; the match's boss is fair game for its players. Returns true when the hit is allowed.
     */
    public static boolean allowed(Entity attackerEntity, LivingEntity victim) {
        ServerPlayer attacker = playerBehind(attackerEntity);
        Match vm = victim instanceof ServerPlayer vp ? of(vp.getUUID()) : null;
        Match am = attacker != null ? of(attacker.getUUID()) : null;
        Match boss = bossMatch(victim);
        if (boss != null) return am == boss && boss.state.active(attacker.getUUID()) && boss.state.fighting();
        if (vm == null) return am == null;   // isolation: a match player cannot hurt anyone outside it
        if (!vm.state.fighting() || !vm.state.active(victim.getUUID())) return false;
        if (attacker != null) return am == vm && vm.state.canHurt(attacker.getUUID(), victim.getUUID());
        Match fromBoss = bossMatch(attackerEntity);
        if (fromBoss != null) return fromBoss == vm;
        return attackerEntity == null || attackerEntity instanceof net.minecraft.world.entity.Mob;   // the world: falls, lava, wild mobs
    }

    private static void onIncoming(LivingIncomingDamageEvent e) {
        if (RUNNING.isEmpty()) return;
        LivingEntity v = e.getEntity();
        Entity src = e.getSource().getEntity();
        boolean involved = v instanceof ServerPlayer vp && of(vp.getUUID()) != null || bossMatch(v) != null
                || playerBehind(src) != null && of(playerBehind(src).getUUID()) != null;
        if (involved && !allowed(src, v)) e.setCanceled(true);
    }

    /** A hit that would kill a match player knocks them out instead (D153): no death, no drops, no totem. */
    private static void onDamagePre(LivingDamageEvent.Pre e) {
        if (RUNNING.isEmpty() || !(e.getEntity() instanceof ServerPlayer v)) return;
        Match m = of(v.getUUID());
        if (m == null) return;
        if (!m.state.active(v.getUUID())) {
            e.setNewDamage(0);
            return;
        }
        if (e.getNewDamage() < v.getHealth() + v.getAbsorptionAmount()) return;
        e.setNewDamage(0);
        m.knockOut(v, killerOf(m, v, e.getSource().getEntity()));
    }

    private static UUID killerOf(Match m, ServerPlayer v, Entity src) {
        ServerPlayer k = playerBehind(src);
        if (k == null && v.getKillCredit() instanceof ServerPlayer c) k = c;   // knocked off a ledge
        return k != null && m.state.has(k.getUUID()) && !k.getUUID().equals(v.getUUID()) ? k.getUUID() : null;
    }

    private static void onDamagePost(LivingDamageEvent.Post e) {
        if (RUNNING.isEmpty() || e.getNewDamage() <= 0) return;
        ServerPlayer a = playerBehind(e.getSource().getEntity());
        if (a == null) return;
        Match m = of(a.getUUID());
        if (m == null) return;
        if (bossMatch(e.getEntity()) == m) m.bossHurtBy(a.getUUID(), e.getNewDamage());
        else if (e.getEntity() instanceof ServerPlayer v && m.state.has(v.getUUID()) && m.state.teamOf(v.getUUID()) != m.state.teamOf(a.getUUID()))
            m.state.addDamage(a.getUUID(), e.getNewDamage());
    }

    private static void onDeath(LivingDeathEvent e) {
        if (RUNNING.isEmpty()) return;
        Match bm = bossMatch(e.getEntity());
        if (bm != null) {
            ServerPlayer k = playerBehind(e.getSource().getEntity());
            bm.onBossDeath(k != null && bm.state.has(k.getUUID()) ? k.getUUID() : null);
            return;
        }
        if (e.getEntity() instanceof ServerPlayer v) {   // a death that got past onDamagePre (a mod's direct kill): still no death
            Match m = of(v.getUUID());
            if (m == null) return;
            e.setCanceled(true);
            v.setHealth(v.getMaxHealth());
            m.knockOut(v, killerOf(m, v, e.getSource().getEntity()));
        }
    }

    /** Test hook: how many matches are running. */
    public static int count() { return RUNNING.size(); }
}
