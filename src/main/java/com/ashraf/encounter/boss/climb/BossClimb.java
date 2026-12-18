package com.ashraf.encounter.boss.climb;

import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.PartLayout;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * The grips of one boss (D31, D44): who holds which (one player per grip), where each grip is in the world this tick, and the climbers'
 * hops and stamina while they hold on. A climber rides the boss (Minecraft's passenger mechanism), so every client moves them smoothly
 * with the boss; the boss places each passenger at its grip ({@link BossEntity#positionRider}). On clients the grip places and owners
 * come from the server every tick ({@code BossNet.Pose}).
 */
public final class BossClimb {
    private final BossEntity boss;
    private final int[] owner = new int[ClimbDef.MAX_GRIPS];
    private final Map<UUID, Integer> gripOf = new HashMap<>();
    private final Map<UUID, Boolean> inputHeld = new HashMap<>();
    private final Map<UUID, Integer> hopCooldown = new HashMap<>();
    private int shakeTicks;

    /** Client copies from the last pose message. */
    private float[] clientGrips = new float[0];
    private float clientHang = 1.5F;
    private int[] clientOwners = new int[0];

    public BossClimb(BossEntity boss) {
        this.boss = boss;
        Arrays.fill(owner, -1);
    }

    private ClimbDef def() {
        BossDefinition d = boss.definition();
        return d == null ? ClimbDef.NONE : d.climb();
    }

    public boolean shaking() { return shakeTicks > 0; }

    /** The boss shakes for {@code ticks} (the shake_off telegraph): climbers lose stamina {@code shake_drain} times faster. */
    public void shake(int ticks) { shakeTicks = Math.max(shakeTicks, ticks); }

    public int[] owners() { return owner; }

    public int gripOf(Entity passenger) {
        if (!boss.level().isClientSide) {
            Integer g = gripOf.get(passenger.getUUID());
            return g == null ? -1 : g;
        }
        for (int i = 0; i < clientOwners.length; i++) if (clientOwners[i] == passenger.getId()) return i;
        return -1;
    }

    public boolean taken(int grip) {
        return grip >= 0 && grip < owner.length && owner[grip] != -1;
    }

    public List<ServerPlayer> climbers() {
        List<ServerPlayer> out = new ArrayList<>();
        for (Entity e : boss.getPassengers()) if (e instanceof ServerPlayer sp && gripOf.containsKey(sp.getUUID())) out.add(sp);
        return out;
    }

    /** Client: the newest grip places and owners from the server. */
    public void acceptClient(float[] grips, int[] owners, float hang) {
        clientHang = hang;
        clientGrips = grips == null ? new float[0] : grips;
        clientOwners = owners == null ? new int[0] : owners;
    }

    public int gripCount() {
        return boss.level().isClientSide ? clientGrips.length / 3 : def().points().size();
    }

    /** Where grip {@code i} is in the world, now (the body turn applied). Null when there is no such grip. */
    public Vec3 gripWorld(int i) {
        float[] local = boss.level().isClientSide ? clientGrips : boss.animator().gripLocal();
        if (local == null || i < 0 || i * 3 + 2 >= local.length) return null;
        float[] r = PartLayout.rotate(local[i * 3], local[i * 3 + 2], boss.yBodyRot);
        return new Vec3(boss.getX() + r[0], boss.getY() + local[i * 3 + 1], boss.getZ() + r[1]);
    }

    /** Where a climber on grip {@code i} has their feet: below the grip by {@code hang}, pushed out from the boss's middle. */
    public Vec3 hangPosition(int i, double hang) {
        Vec3 g = gripWorld(i);
        if (g == null) return null;
        Vec3 out = new Vec3(g.x - boss.getX(), 0, g.z - boss.getZ());
        out = out.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, boss.yBodyRot) : out.normalize();
        return new Vec3(g.x + out.x * 0.35, g.y - hang, g.z + out.z * 0.35);
    }

    /** Server: puts the player on grip {@code grip} (riding the boss). False if it is taken or riding failed. */
    public boolean attach(ServerPlayer sp, int grip) {
        if (grip < 0 || grip >= def().points().size() || taken(grip)) return false;
        owner[grip] = sp.getId();
        gripOf.put(sp.getUUID(), grip);
        inputHeld.put(sp.getUUID(), true);   // a held key from the jump must be released before the first hop
        if (!sp.startRiding(boss, true)) {
            owner[grip] = -1;
            gripOf.remove(sp.getUUID());
            return false;
        }
        return true;
    }

    /** Server: the passenger is gone (let go, thrown, fell, died, logged out): free the grip. */
    public void detach(Entity passenger) {
        Integer g = gripOf.remove(passenger.getUUID());
        if (g != null && g >= 0 && g < owner.length && owner[g] == passenger.getId()) owner[g] = -1;
        inputHeld.remove(passenger.getUUID());
        hopCooldown.remove(passenger.getUUID());
    }

    /** Server, every boss tick: stamina, hops, and letting go when the bar is empty. */
    public void tick() {
        if (shakeTicks > 0) shakeTicks--;
        ClimbDef c = def();
        // a rider without a grip (a climber saved with the boss and logged back in, a mod's ride) or a dead climber gets off (review C54)
        for (Entity e : new ArrayList<>(boss.getPassengers())) {
            if (gripOf(e) < 0 || !e.isAlive()) {
                if (e instanceof ServerPlayer sp) Climbing.drop(sp, boss, Vec3.ZERO);
                else e.stopRiding();
            }
        }
        for (ServerPlayer sp : climbers()) {
            Climbing.State st = Climbing.state(sp, c);
            st.stamina = ClimbRules.holdTick(st.stamina, c, shaking());
            Climbing.hud(sp, st, shaking() ? 2 : 1);
            if (st.stamina <= 0) {
                sp.displayClientMessage(Component.literal("You lost your grip!"), true);
                Climbing.drop(sp, boss, Vec3.ZERO);
                continue;
            }
            tryHop(sp, c);
        }
    }

    private void tryHop(ServerPlayer sp, ClimbDef c) {
        UUID id = sp.getUUID();
        int cd = hopCooldown.getOrDefault(id, 0);
        if (cd > 0) hopCooldown.put(id, cd - 1);
        boolean pressed = Math.abs(sp.zza) > 0.3F || Math.abs(sp.xxa) > 0.3F;
        boolean wasHeld = inputHeld.getOrDefault(id, false);
        inputHeld.put(id, pressed);
        if (!pressed || wasHeld || cd > 0) return;   // one hop per key press
        int from = gripOf.getOrDefault(id, -1);
        int n = c.points().size();
        double[][] grips = new double[n][];
        boolean[] taken = new boolean[n];
        for (int i = 0; i < n; i++) {
            Vec3 g = gripWorld(i);
            grips[i] = g == null ? null : new double[] {g.x, g.y, g.z};
            taken[i] = taken(i);
        }
        int to = ClimbRules.hop(grips, taken, from, ClimbRules.hopDirection(sp.zza, sp.xxa, sp.getYRot()), c.hop());
        if (to < 0) return;
        owner[from] = -1;
        owner[to] = sp.getId();
        gripOf.put(id, to);
        hopCooldown.put(id, 6);
        sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(), net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_CHAIN.value(),
                net.minecraft.sounds.SoundSource.PLAYERS, 0.7F, 1.3F);
    }

    /** Test and tool hook: moves a climber to another free grip as a hop would. */
    public boolean moveTo(ServerPlayer sp, int to) {
        Integer from = gripOf.get(sp.getUUID());
        if (from == null || to < 0 || to >= def().points().size() || taken(to)) return false;
        owner[from] = -1;
        owner[to] = sp.getId();
        gripOf.put(sp.getUUID(), to);
        return true;
    }

    /** Everyone lets go (death, reset, removal). */
    public void releaseAll() {
        for (ServerPlayer sp : climbers()) Climbing.drop(sp, boss, Vec3.ZERO);
    }

    /**
     * Where a climber hangs this tick (null if {@code passenger} holds no grip), for {@code positionRider} on both sides. The climber
     * also turns with the boss (as in a boat), so their view, and a third-person camera, stays on the same side of the body.
     */
    public Vec3 riderSpot(Entity passenger) {
        int g = gripOf(passenger);
        if (g < 0) return null;
        Vec3 at = hangPosition(g, boss.level().isClientSide ? clientHang : def().hang());
        if (at == null) return null;
        float turn = net.minecraft.util.Mth.wrapDegrees(boss.yBodyRot - boss.yBodyRotO);
        passenger.setYRot(passenger.getYRot() + turn);
        passenger.setYHeadRot(passenger.getYHeadRot() + turn);
        return at;
    }

    /**
     * A boss never chases or turns to its own climber: that would spin it round forever (the climber turns with it) and let it hit a
     * player on its back. It takes another player if there is one; otherwise it stands, looking ahead, and shake_off is its answer.
     */
    public void ignoreOwnClimber() {
        double range = boss.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE);
        var other = boss.level().getNearestPlayer(net.minecraft.world.entity.ai.targeting.TargetingConditions.forCombat().range(range)
                .selector(e -> e.getVehicle() != boss), boss, boss.getX(), boss.getY(), boss.getZ());
        if (other != null) {
            boss.setTarget(other);
            return;
        }
        boss.getNavigation().stop();
        float yaw = boss.yBodyRot * net.minecraft.util.Mth.DEG_TO_RAD;
        boss.getLookControl().setLookAt(boss.getX() - net.minecraft.util.Mth.sin(yaw) * 4, boss.getEyeY(), boss.getZ() + net.minecraft.util.Mth.cos(yaw) * 4);
    }
}
