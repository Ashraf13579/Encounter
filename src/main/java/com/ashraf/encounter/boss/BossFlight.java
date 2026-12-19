package com.ashraf.encounter.boss;

import com.ashraf.encounter.boss.ability.AbilityContext;
import com.ashraf.encounter.boss.ability.SkyAbilities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Flying movement (D47) for a boss with {@code "movement": {"mode": "fly"}}. While flying it has no gravity and uses vanilla's
 * {@code FlyingMoveControl} (bees, allays), aiming at a point {@code fly_height} above its target and {@code fly_distance} back from
 * it; the ground navigation that the melee goal starts is stopped every tick so it does not fight the flight. It lands (gravity and the
 * ground move control back) in the phases of {@code land_in}, and for an ability with {@code land}: from the start of its telegraph
 * until {@code land_ticks} after it lands.
 *
 * <p>0.7 (D94): moves of their own. With {@code takeoff_ticks} the boss crouches on the ground for the first third of its
 * {@code takeoff} clip, then launches (an upward push, and a wing blast that throws nearby players back); with {@code landing_ticks}
 * it glides down so that it touches the ground a third of the way into its {@code land} clip (the clip's impact frame), then absorbs
 * the landing on the ground. A {@code dive} (D97) flies the boss along a straight line to a locked spot in a fixed number of ticks,
 * so the clip's impact frame is the moment it arrives; a crashing dive ends on the ground for {@code land_ticks}. No ability starts
 * during these moves ({@link #busy}). {@link #hold} keeps the boss hovering in place while an air ability warns.
 */
public final class BossFlight {
    /** Where in the take-off and landing clips the feet leave and touch the ground (Vaelith's: 0.65 s of 2.0, 0.55 s of 1.6). */
    static final double LAUNCH_AT = 0.33, TOUCH_AT = 0.34;

    private enum Move { NONE, TAKEOFF, LANDING, DIVE }

    private final BossEntity boss;
    private int landTicks;
    private boolean abilityLanding;
    private double launchY;
    private boolean flying;
    private Move move = Move.NONE;
    private int moveTick, moveLength;
    private double groundY;
    private int holdTicks;
    private AbilityContext dive;
    private Vec3 diveTo = Vec3.ZERO;
    private boolean diveCrash;

    BossFlight(BossEntity boss) {
        this.boss = boss;
    }

    /** In the air: no gravity, the flying move control (from launch until touch-down). */
    public boolean flying() { return flying; }

    /** Taking off, landing or diving: the boss starts no ability. */
    public boolean busy() { return move != Move.NONE; }

    public boolean diving() { return move == Move.DIVE; }

    /** An ability with {@code land} starts its telegraph: come down. */
    void landForAbility() { abilityLanding = true; }

    /** That ability landed (or was cut short): stay down a little, then take off. */
    void abilityDone(int stayTicks) {
        if (abilityLanding) landTicks = Math.max(landTicks, stayTicks);
        abilityLanding = false;
    }

    /** Stay on the ground (or come down) for this many ticks: a crash, a broken wing. */
    public void ground(int ticks) { landTicks = Math.max(landTicks, ticks); }

    /** Ticks left on the ground before it may take off again (0 = free to fly). */
    public int groundedFor() { return landTicks; }

    /** Hover where it is (an air ability's warning: the line drawn from it must not move). */
    void hold(int ticks) { holdTicks = Math.max(holdTicks, ticks); }

    void reset() {
        landTicks = 0;
        abilityLanding = false;
        holdTicks = 0;
        move = Move.NONE;
        dive = null;
    }

    /** Death: the AI step no longer runs (dying mobs are immobile), so come down now instead of hovering through the death clip. */
    void dropDead() {
        move = Move.NONE;
        dive = null;
        if (flying || boss.isNoGravity()) setFlying(false);
    }

    /**
     * Starts a dive (D97): straight to {@code to} in {@code ticks} ticks, hurting what it passes through ({@link SkyAbilities#diveHits});
     * {@code crash}: it ends in the ground ({@link SkyAbilities#crash}) and stays there {@code land_ticks}, else it pulls up.
     */
    public void startDive(AbilityContext c, Vec3 to, int ticks, boolean crash) {
        if (!flying) setFlying(true);
        dive = c;
        diveTo = to;
        diveCrash = crash;
        move = Move.DIVE;
        moveTick = 0;
        moveLength = Math.max(1, ticks);
        holdTicks = 0;
    }

    /** Server, from the AI step (after the goals and the navigation ran, before the move control). */
    void tick(BossDefinition d) {
        MovementDef m = d.movement();
        if (!m.flies()) {
            if (flying || boss.isNoGravity()) setFlying(false);   // also a NoGravity saved while the file still said fly (review C54)
            move = Move.NONE;
            return;
        }
        if (landTicks > 0) landTicks--;
        if (holdTicks > 0) holdTicks--;
        switch (move) {
            case TAKEOFF -> { tickTakeoff(m); return; }
            case LANDING -> { tickLanding(); return; }
            case DIVE -> { tickDive(m); return; }
            default -> { }
        }
        boolean land = abilityLanding || landTicks > 0 || m.landIn().contains(boss.phaseId()) || !boss.isAlive()
                || m.perch() && !boss.fight().engaged();
        if (land && flying) {
            if (m.landingTicks() > 0 && boss.isAlive()) startLanding(m);
            else setFlying(false);
        } else if (!land && !flying) {
            if (m.takeoffTicks() > 0 && boss.isAlive()) startTakeoff(m);
            else setFlying(true);
        }
        if (flying && move == Move.NONE) aim(m);
    }

    private void aim(MovementDef m) {
        boss.getNavigation().stop();
        LivingEntity t = boss.getTarget();
        Vec3 aim;
        if (holdTicks > 0) aim = boss.position();
        else if (t != null && t.isAlive()) {
            Vec3 back = boss.position().subtract(t.position()).multiply(1, 0, 1);
            back = back.lengthSqr() < 1e-4 ? Vec3.ZERO : back.normalize().scale(m.flyDistance());
            aim = t.position().add(back).add(0, m.flyHeight(), 0);
        } else {
            Vec3 home = Vec3.atBottomCenterOf(boss.home());
            // over home, not over the heightmap: home is where the boss stood, and a roofed arena would put the heightmap on the roof
            aim = new Vec3(home.x, home.y + m.flyHeight(), home.z);
        }
        boss.getMoveControl().setWantedPosition(aim.x, aim.y, aim.z, holdTicks > 0 ? 0.3 : 1.0);
        if (t != null) boss.getLookControl().setLookAt(t, 30F, 30F);
    }

    // ---- take-off: crouch on the ground, launch, rise ----

    private void startTakeoff(MovementDef m) {
        move = Move.TAKEOFF;
        moveTick = 0;
        moveLength = m.takeoffTicks();
        boss.animator().playMove(boss.definition().animations().takeoff(), moveLength);
    }

    private void tickTakeoff(MovementDef m) {
        moveTick++;
        int launch = Math.max(1, (int) Math.round(moveLength * LAUNCH_AT));
        if (moveTick < launch) {
            stand();
        } else if (moveTick == launch) {
            launchY = boss.getY();
            setFlying(true);
            boss.setDeltaMovement(boss.getDeltaMovement().multiply(0.2, 0, 0.2).add(0, 0.85, 0));
            boss.hurtMarked = true;
            if (boss.level() instanceof ServerLevel sl) {
                SkyAbilities.wingBlast(boss, sl, m.takeoffBlast());
                sl.playSound(null, boss.getX(), boss.getY(), boss.getZ(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.HOSTILE, 2.0F, 0.7F);
            }
        } else if (flying) {
            boss.getNavigation().stop();
            // straight up out of the launch, to its flying height (chasing a point 3 above itself climbed 18 blocks; C158)
            boss.getMoveControl().setWantedPosition(boss.getX(), Math.min(boss.getY() + 3, launchY + m.flyHeight()), boss.getZ(), 0.6);
            Vec3 v = boss.getDeltaMovement();
            if (v.y > 0 && boss.getY() > launchY + m.flyHeight() - 1) boss.setDeltaMovement(v.x, v.y * 0.5, v.z);   // brake: no coasting past it
        }
        if (moveTick >= moveLength) move = Move.NONE;
    }

    // ---- landing: glide down to touch at the clip's impact frame, then absorb on the ground ----

    private void startLanding(MovementDef m) {
        move = Move.LANDING;
        moveTick = 0;
        moveLength = m.landingTicks();
        groundY = groundBelow();
        boss.animator().playMove(boss.definition().animations().land(), moveLength);
    }

    private void tickLanding() {
        moveTick++;
        int touch = Math.max(1, (int) Math.round(moveLength * TOUCH_AT));
        if (flying) {
            int left = touch - moveTick;
            if (left <= 0 || boss.onGround()) {
                setFlying(false);
                boss.setDeltaMovement(0, -0.4, 0);
                if (boss.level() instanceof ServerLevel sl)
                    sl.sendParticles(ParticleTypes.CLOUD, boss.getX(), boss.getY() + 0.2, boss.getZ(), 30, boss.getBbWidth() / 2, 0.1, boss.getBbWidth() / 2, 0.08);
            } else {
                Vec3 v = boss.getDeltaMovement();
                boss.setDeltaMovement(v.x * 0.5, (groundY - boss.getY()) / left, v.z * 0.5);
                boss.getMoveControl().setWantedPosition(boss.getX(), groundY, boss.getZ(), 0);
            }
            boss.hurtMarked = true;
        } else stand();
        if (moveTick >= moveLength) move = Move.NONE;
    }

    // ---- dive: a straight line in a fixed time ----

    private void tickDive(MovementDef m) {
        moveTick++;
        boss.getNavigation().stop();
        int left = moveLength - moveTick + 1;
        Vec3 step = diveTo.subtract(boss.position()).scale(1.0 / Math.max(1, left));
        boss.setDeltaMovement(step);
        boss.hurtMarked = true;
        boss.getMoveControl().setWantedPosition(diveTo.x, diveTo.y, diveTo.z, 0);
        if (step.horizontalDistanceSqr() > 1e-4) {
            float yaw = (float) Math.toDegrees(Math.atan2(-step.x, step.z));
            boss.setYRot(yaw);
            boss.setYBodyRot(yaw);
            boss.setYHeadRot(yaw);
        }
        if (dive != null) SkyAbilities.diveHits(dive, boss.getBoundingBox().inflate(1.0).expandTowards(step));
        if (moveTick < moveLength) return;
        AbilityContext c = dive;
        move = Move.NONE;
        dive = null;
        if (diveCrash) {
            setFlying(false);
            boss.setDeltaMovement(0, -0.6, 0);
            landTicks = Math.max(landTicks, m.landTicks());
            if (c != null) SkyAbilities.crash(c);
        } else {
            Vec3 out = step.multiply(1, 0, 1);
            boss.setDeltaMovement(out.scale(0.5).add(0, 0.9, 0));   // pull up out of it
        }
    }

    private void stand() {
        boss.getNavigation().stop();
        boss.getMoveControl().setWantedPosition(boss.getX(), boss.getY(), boss.getZ(), 0);
        Vec3 v = boss.getDeltaMovement();
        boss.setDeltaMovement(0, v.y, 0);
    }

    private double groundBelow() {
        Vec3 from = boss.position();
        var hit = boss.level().clip(new ClipContext(from, from.add(0, -64, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, boss));
        return hit.getType() == HitResult.Type.MISS ? from.y - 64 : hit.getLocation().y;
    }

    private void setFlying(boolean on) {
        flying = on;
        boss.setNoGravity(on);
        boss.useFlyingControl(on);
        boss.loops().refresh();   // the synced base loops follow the flight (D94)
        var fly = boss.getAttribute(Attributes.FLYING_SPEED);
        BossDefinition d = boss.definition();
        if (fly != null && d != null) fly.setBaseValue(d.movement().flySpeed());
        if (!on) boss.getMoveControl().setWantedPosition(boss.getX(), boss.getY(), boss.getZ(), 0);
    }
}
