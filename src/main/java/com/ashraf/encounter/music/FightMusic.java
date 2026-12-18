package com.ashraf.encounter.music;

import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.core.events.BossFightEvent;
import com.ashraf.encounter.party.Parties;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Server side of boss music (D39, D52, D53): follows every engaged fight through the {@link BossFightEvent}s (it never touches the
 * boss classes), works out who hears it and sends the built-in cues and the Music Triggers events to exactly those players.
 * <p>Who hears a fight (D53): living, non-spectator players in the boss's world within its {@code reset.radius} of its home (the arena,
 * the same area that keeps a fight alive), plus the fight's participants (damage dealers and their party, D9) within 128 blocks of
 * the boss. Checked every second: a newcomer gets the loop (no intro), a leaver a fade out.
 * <p>{@link #out} is a seam: GameTests record the cues instead of sending packets.
 */
public final class FightMusic {
    private FightMusic() {}

    /** Where cues go: the real one sends a {@link MusicPayload} (when the client has the channel). */
    public static volatile BiConsumer<ServerPlayer, MusicCue> out = MusicNet::send;

    private static final double PARTICIPANT_RANGE = 128;

    private static final class Fight {
        final BossEntity boss;
        final ResourceLocation id;
        final String key;
        String phase;
        Set<UUID> listeners = new LinkedHashSet<>();
        long lastRefire = -1;

        Fight(BossEntity boss, ResourceLocation id) {
            this.boss = boss;
            this.id = id;
            this.key = MusicNames.key(id.getNamespace(), id.getPath());
            this.phase = boss.phaseId();
        }

        BossMusicDef music() { return BossMusicRegistry.get(id).orElse(null); }
    }

    /** Engaged fights by boss entity UUID. Server thread only; cleared when the server stops. */
    private static final Map<UUID, Fight> FIGHTS = new LinkedHashMap<>();

    static void clear() { FIGHTS.clear(); }

    /** For tests and the dev harness: who hears this boss's fight now (empty when it is not followed). */
    public static Set<UUID> listenersOf(BossEntity boss) {
        Fight f = FIGHTS.get(boss.getUUID());
        return f == null ? Set.of() : Set.copyOf(f.listeners);
    }

    private static ResourceLocation idOf(BossEntity boss) {
        return ResourceLocation.tryParse(boss.definitionId());
    }

    // ---- events ----

    static void onStart(BossFightEvent.Start e) {
        BossEntity boss = e.getBoss();
        if (!(boss.level() instanceof ServerLevel level) || idOf(boss) == null) return;
        Fight f = new Fight(boss, idOf(boss));
        FIGHTS.put(boss.getUUID(), f);
        f.listeners = listeners(boss, level);
        BossMusicDef m = f.music();
        if (m != null) {
            MusicCue intro = m.oneShot(m.intro(), false);
            for (UUID u : f.listeners) {
                ServerPlayer p = player(level, u);
                if (p == null) continue;
                if (intro != null) send(p, intro);
                send(p, m.loopCue(f.phase));
            }
        }
        BlockPos at = boss.blockPosition();
        MusicTriggersBridge.fireFor(level, MusicNames.start(f.key), at, f.listeners);
        MusicTriggersBridge.fireFor(level, MusicNames.BOSS_START, at, f.listeners);
        MusicTriggersBridge.fireFor(level, MusicNames.phase(f.key, f.phase), at, f.listeners);
        f.lastRefire = level.getGameTime();
    }

    static void onPhase(BossFightEvent.PhaseChange e) {
        BossEntity boss = e.getBoss();
        if (!(boss.level() instanceof ServerLevel level)) return;
        Fight f = FIGHTS.get(boss.getUUID());
        if (f == null) return;   // not engaged (a phase set by a command or test before the fight): nothing to score
        f.phase = e.getPhaseId();
        f.listeners = listeners(boss, level);
        BossMusicDef m = f.music();
        if (m != null) {
            MusicCue enter = m.oneShot(m.enterFor(f.phase), false);
            for (UUID u : f.listeners) {
                ServerPlayer p = player(level, u);
                if (p == null) continue;
                if (enter != null) send(p, enter);
                send(p, m.loopCue(f.phase));
            }
        }
        MusicTriggersBridge.fireFor(level, MusicNames.phase(f.key, f.phase), boss.blockPosition(), f.listeners);
        f.lastRefire = level.getGameTime();
    }

    static void onDefeated(BossFightEvent.Defeated e) {
        BossEntity boss = e.getBoss();
        if (!(boss.level() instanceof ServerLevel level)) return;
        Fight f = FIGHTS.remove(boss.getUUID());
        ResourceLocation id = f != null ? f.id : idOf(boss);
        if (id == null) return;
        String key = f != null ? f.key : MusicNames.key(id.getNamespace(), id.getPath());
        Set<UUID> who = new LinkedHashSet<>(f != null ? f.listeners : listeners(boss, level));
        for (UUID u : e.getParticipants()) {   // everyone who took part hears the victory, even from the edge
            ServerPlayer p = player(level, u);
            if (p != null && p.level() == level) who.add(u);
        }
        BossMusicDef m = BossMusicRegistry.get(id).orElse(null);
        if (m != null) {
            MusicCue fin = m.oneShot(m.defeated(), true);
            for (UUID u : who) {
                ServerPlayer p = player(level, u);
                if (p != null) send(p, fin != null ? fin : MusicCue.stop(m.fadeOut()));
            }
        }
        MusicTriggersBridge.fireFor(level, MusicNames.defeated(key), boss.blockPosition(), who);
        MusicTriggersBridge.fireFor(level, MusicNames.BOSS_DEFEATED, boss.blockPosition(), who);
    }

    static void onWiped(BossFightEvent.Wiped e) {
        BossEntity boss = e.getBoss();
        if (!(boss.level() instanceof ServerLevel level)) return;
        Fight f = FIGHTS.remove(boss.getUUID());
        if (f == null) return;   // a reset of a boss that was not fighting: no music to end, no wipe to announce
        stopFor(level, f, f.listeners);
        MusicTriggersBridge.fireFor(level, MusicNames.wiped(f.key), boss.blockPosition(), f.listeners);
        MusicTriggersBridge.fireFor(level, MusicNames.BOSS_WIPED, boss.blockPosition(), f.listeners);
    }

    /** Every server tick: once a second, listeners and lost bosses; every {@link MusicTiming#REFIRE_TICKS}, the phase again. */
    static void tick(MinecraftServer server) {
        if (FIGHTS.isEmpty() || server.getTickCount() % MusicTiming.LISTENER_TICKS != 0) return;
        for (Fight f : new ArrayList<>(FIGHTS.values())) {
            BossEntity boss = f.boss;
            if (!(boss.level() instanceof ServerLevel level)) {
                FIGHTS.remove(boss.getUUID());
                continue;
            }
            if (boss.isRemoved() || !boss.fight().engaged()) {   // unloaded, discarded or reset without a Wiped event: end quietly
                FIGHTS.remove(boss.getUUID());
                stopFor(level, f, f.listeners);
                continue;
            }
            Set<UUID> now = listeners(boss, level);
            BossMusicDef m = f.music();
            Set<UUID> left = new HashSet<>(f.listeners);
            left.removeAll(now);
            stopFor(level, f, left);
            Set<UUID> came = new LinkedHashSet<>(now);
            came.removeAll(f.listeners);
            f.listeners = now;
            long t = level.getGameTime();
            boolean refire = MusicTiming.refireDue(t, f.lastRefire);
            Set<UUID> to = refire ? now : came;
            if (to.isEmpty()) continue;
            if (m != null) {
                MusicCue loop = m.loopCue(f.phase);
                for (UUID u : to) {
                    ServerPlayer p = player(level, u);
                    if (p != null) send(p, loop);
                }
            }
            MusicTriggersBridge.fireFor(level, MusicNames.phase(f.key, f.phase), boss.blockPosition(), to);
            if (refire) f.lastRefire = t;
        }
    }

    private static void stopFor(ServerLevel level, Fight f, Set<UUID> who) {
        BossMusicDef m = f.music();
        if (m == null || who.isEmpty()) return;
        for (UUID u : who) {
            ServerPlayer p = player(level, u);
            if (p != null) send(p, MusicCue.stop(m.fadeOut()));
        }
    }

    // ---- who hears it (D53) ----

    static Set<UUID> listeners(BossEntity boss, ServerLevel level) {
        BossDefinition d = boss.definition();
        double r = d == null ? 48 : d.reset().radius();
        Vec3 home = Vec3.atBottomCenterOf(boss.home());
        Set<UUID> out = new LinkedHashSet<>();
        for (ServerPlayer p : level.players())
            if (hears(p) && p.position().distanceToSqr(home) <= r * r) out.add(p.getUUID());
        for (UUID u : boss.participants(level)) {
            ServerPlayer p = player(level, u);
            if (p != null && p.level() == level && hears(p) && p.distanceToSqr(boss) <= PARTICIPANT_RANGE * PARTICIPANT_RANGE) out.add(u);
        }
        return out;
    }

    private static boolean hears(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator();
    }

    private static ServerPlayer player(ServerLevel level, UUID u) {
        return Parties.player(level.getServer(), u);
    }

    private static void send(ServerPlayer p, MusicCue c) {
        out.accept(p, c);
    }
}
