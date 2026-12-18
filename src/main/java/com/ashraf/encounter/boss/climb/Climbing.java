package com.ashraf.encounter.boss.climb;

import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossNet;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Climbing on bosses, the server side (D31, D44). Grabbing: a client sends only {@link BossNet.Grab} (use pressed in the air); the server
 * checks the player is in the air, alive, not already riding, has the stamina, and that a free grip of a boss is within reach of their
 * hands, then puts them on it. Letting go is vanilla's dismount key (sneak). Stamina lives here per player (it drains on any boss,
 * comes back on the ground), and so does the safe fall after a throw when the boss says so.
 */
public final class Climbing {
    private Climbing() {}

    /** One player's climbing stamina. {@code def} is the climb settings of the last boss they were on (for the regen rate and bar size). */
    public static final class State {
        public double stamina;
        ClimbDef def;
        long lastGrab = -100;
        boolean safeFall;
        int safeTicks;
        int hudTick;

        State(ClimbDef def) {
            this.def = def;
            this.stamina = def.stamina();
        }
    }

    private static final Map<UUID, State> STATES = new HashMap<>();

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> tickAll(e.getServer()));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            // let go BEFORE vanilla saves the player: a lone rider's vehicle is saved with them and removed from the world (review C54)
            if (e.getEntity() instanceof ServerPlayer sp && sp.getVehicle() instanceof BossEntity b) drop(sp, b, Vec3.ZERO);
            STATES.remove(e.getEntity().getUUID());
        });
        NeoForge.EVENT_BUS.addListener(Climbing::onFall);
    }

    public static State state(ServerPlayer sp, ClimbDef def) {
        State s = STATES.computeIfAbsent(sp.getUUID(), u -> new State(def));
        if (def.any() && s.def != def) {
            double fraction = s.stamina / Math.max(1e-6, s.def.stamina());
            s.def = def;
            s.stamina = Math.min(def.stamina(), fraction * def.stamina());
        }
        return s;
    }

    /** The stamina a player has now (full when they have never climbed), as a fraction 0 to 1. For tests and tools. */
    public static double staminaFraction(ServerPlayer sp) {
        State s = STATES.get(sp.getUUID());
        return s == null ? 1.0 : s.stamina / Math.max(1e-6, s.def.stamina());
    }

    /** Test hook: sets a player's stamina in points. */
    public static void setStamina(ServerPlayer sp, ClimbDef def, double points) {
        state(sp, def).stamina = Math.max(0, Math.min(def.stamina(), points));
    }

    public static boolean climbing(ServerPlayer sp) {
        return sp.getVehicle() instanceof BossEntity b && b.climb().gripOf(sp) >= 0;
    }

    /** Hands: about a block and a half above the feet. Grips are reached from there. */
    static Vec3 hands(ServerPlayer sp) {
        return sp.position().add(0, 1.5, 0);
    }

    /** The intent "grab": the server decides. Returns the grip taken, or -1. Public so GameTests and tools use the same path. */
    public static int tryGrab(ServerPlayer sp) {
        if (!sp.isAlive() || sp.isSpectator() || sp.isPassenger() || sp.onGround() || sp.isSleeping()) return -1;
        long now = sp.level().getGameTime();
        State existing = STATES.get(sp.getUUID());
        if (existing != null && now - existing.lastGrab < 5) return -1;   // a flood of grab packets does nothing
        Vec3 hands = hands(sp);
        BossEntity best = null;
        int bestGrip = -1;
        double bestD = Double.MAX_VALUE;
        for (BossEntity b : sp.level().getEntitiesOfClass(BossEntity.class, new AABB(hands, hands).inflate(24))) {
            BossDefinition d = b.definition();
            if (d == null || !d.climb().any() || !b.isAlive()) continue;
            ClimbDef c = d.climb();
            int n = c.points().size();
            double[][] grips = new double[n][];
            boolean[] taken = new boolean[n];
            for (int i = 0; i < n; i++) {
                Vec3 g = b.climb().gripWorld(i);
                grips[i] = g == null ? null : new double[] {g.x, g.y, g.z};
                taken[i] = b.climb().taken(i);
            }
            int i = ClimbRules.grab(grips, taken, new double[] {hands.x, hands.y, hands.z}, c.reach());
            if (i < 0) continue;
            double dd = hands.distanceToSqr(grips[i][0], grips[i][1], grips[i][2]);
            if (dd < bestD) {
                bestD = dd;
                best = b;
                bestGrip = i;
            }
        }
        if (best == null) return -1;
        State st = state(sp, best.definition().climb());
        st.lastGrab = now;
        if (!ClimbRules.canGrab(st.stamina, best.definition().climb())) {
            sp.displayClientMessage(net.minecraft.network.chat.Component.literal("Too tired to climb."), true);
            return -1;
        }
        if (!best.climb().attach(sp, bestGrip)) return -1;
        st.safeFall = false;
        sp.fallDistance = 0;
        sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_CHAIN.value(),
                net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 0.9F);
        hud(sp, st, 1);
        return bestGrip;
    }

    /** The player leaves the boss (let go, fell, thrown) with {@code push} as their new velocity. */
    public static void drop(ServerPlayer sp, BossEntity boss, Vec3 push) {
        if (sp.getVehicle() == boss) sp.stopRiding();
        boss.climb().detach(sp);
        BossDefinition d = boss.definition();
        State st = STATES.get(sp.getUUID());
        if (st != null && d != null && d.climb().safeFall()) {
            st.safeFall = true;
            st.safeTicks = 0;
        }
        sp.fallDistance = 0;
        if (push.lengthSqr() > 0) {
            sp.setDeltaMovement(push);
            sp.hurtMarked = true;   // velocity is the client's: tell it
        }
    }

    /** Called by the boss when a passenger leaves for any reason (sneak, death, teleport): the grip is freed and the safe fall starts. */
    public static void onLeft(BossEntity boss, ServerPlayer sp) {
        boolean held = boss.climb().gripOf(sp) >= 0;
        boss.climb().detach(sp);
        if (!held) return;
        State st = STATES.get(sp.getUUID());
        BossDefinition d = boss.definition();
        if (st != null && d != null && d.climb().safeFall()) {
            st.safeFall = true;
            st.safeTicks = 0;
        }
        sp.fallDistance = 0;
    }

    private static final VarHandle JUMPING = jumping();

    private static VarHandle jumping() {
        try {
            return MethodHandles.privateLookupIn(LivingEntity.class, MethodHandles.lookup()).findVarHandle(LivingEntity.class, "jumping", boolean.class);
        } catch (ReflectiveOperationException | RuntimeException e) {
            com.ashraf.encounter.Encounter.LOG.warn("Climbing: cannot read the jump key of riders ({}); bracing against shake_off is off", e.toString());
            return null;
        }
    }

    /** True while a riding player holds jump: vanilla sends it with the rider's input (ServerboundPlayerInputPacket). */
    public static boolean bracing(ServerPlayer sp) {
        try {
            return JUMPING != null && (boolean) JUMPING.get(sp);
        } catch (RuntimeException e) {
            return false;
        }
    }

    static void hud(ServerPlayer sp, State st, int state) {
        if (state == 0 || ++st.hudTick % 2 == 0) BossNet.sendHud(sp, (float) (st.stamina / Math.max(1e-6, st.def.stamina())), state);
    }

    private static void tickAll(MinecraftServer server) {
        Iterator<Map.Entry<UUID, State>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, State> e = it.next();
            ServerPlayer sp = com.ashraf.encounter.party.Parties.player(server, e.getKey());   // also sees GameTest fake players
            State st = e.getValue();
            if (sp == null) {
                it.remove();
                continue;
            }
            if (st.safeFall && (sp.onGround() || sp.isInWater() || ++st.safeTicks > 400)) st.safeFall = false;
            if (climbing(sp)) continue;   // the boss drains it
            if (sp.onGround() || sp.isInWater()) st.stamina = ClimbRules.restTick(st.stamina, st.def);
            if (st.stamina >= st.def.stamina() && !st.safeFall) {
                hud(sp, st, 0);
                it.remove();
            } else hud(sp, st, 3);
        }
    }

    private static void onFall(LivingFallEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        State st = STATES.get(sp.getUUID());
        if (st != null && st.safeFall) {
            e.setDamageMultiplier(0);
            st.safeFall = false;
        }
    }

    /** Test hook: is a safe fall pending for this player? */
    public static boolean safeFallPending(ServerPlayer sp) {
        State st = STATES.get(sp.getUUID());
        return st != null && st.safeFall;
    }
}
