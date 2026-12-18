package com.ashraf.encounter.boss;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

/**
 * Flying movement (D47) for a boss with {@code "movement": {"mode": "fly"}}. While flying it has no gravity and uses vanilla's
 * {@code FlyingMoveControl} (bees, allays), aiming at a point {@code fly_height} above its target and {@code fly_distance} back from
 * it; the ground navigation that the melee goal starts is stopped every tick so it does not fight the flight. It lands (gravity and the
 * ground move control back) in the phases of {@code land_in}, and for an ability with {@code land}: from the start of its telegraph
 * until {@code land_ticks} after it lands.
 */
public final class BossFlight {
    private final BossEntity boss;
    private int landTicks;
    private boolean abilityLanding;
    private boolean flying;

    BossFlight(BossEntity boss) {
        this.boss = boss;
    }

    public boolean flying() { return flying; }

    /** An ability with {@code land} starts its telegraph: come down. */
    void landForAbility() { abilityLanding = true; }

    /** That ability landed (or was cut short): stay down a little, then take off. */
    void abilityDone(int stayTicks) {
        if (abilityLanding) landTicks = Math.max(landTicks, stayTicks);
        abilityLanding = false;
    }

    void reset() {
        landTicks = 0;
        abilityLanding = false;
    }

    /** Death: the AI step no longer runs (dying mobs are immobile), so come down now instead of hovering through the death clip. */
    void dropDead() {
        if (flying || boss.isNoGravity()) setFlying(false);
    }

    /** Server, from the AI step (after the goals and the navigation ran, before the move control). */
    void tick(BossDefinition d) {
        MovementDef m = d.movement();
        if (!m.flies()) {
            if (flying || boss.isNoGravity()) setFlying(false);   // also a NoGravity saved while the file still said fly (review C54)
            return;
        }
        if (landTicks > 0) landTicks--;
        boolean land = abilityLanding || landTicks > 0 || m.landIn().contains(boss.phaseId()) || !boss.isAlive();
        if (land == flying) setFlying(!land);
        if (!flying) return;
        boss.getNavigation().stop();
        LivingEntity t = boss.getTarget();
        Vec3 aim;
        if (t != null && t.isAlive()) {
            Vec3 back = boss.position().subtract(t.position()).multiply(1, 0, 1);
            back = back.lengthSqr() < 1e-4 ? Vec3.ZERO : back.normalize().scale(m.flyDistance());
            aim = t.position().add(back).add(0, m.flyHeight(), 0);
        } else {
            Vec3 home = Vec3.atBottomCenterOf(boss.home());
            // over home, not over the heightmap: home is where the boss stood, and a roofed arena would put the heightmap on the roof
            aim = new Vec3(home.x, home.y + m.flyHeight(), home.z);
        }
        boss.getMoveControl().setWantedPosition(aim.x, aim.y, aim.z, 1.0);
        if (t != null) boss.getLookControl().setLookAt(t, 30F, 30F);
    }

    private void setFlying(boolean on) {
        flying = on;
        boss.setNoGravity(on);
        boss.useFlyingControl(on);
        var fly = boss.getAttribute(Attributes.FLYING_SPEED);
        BossDefinition d = boss.definition();
        if (fly != null && d != null) fly.setBaseValue(d.movement().flySpeed());
        if (!on) boss.getMoveControl().setWantedPosition(boss.getX(), boss.getY(), boss.getZ(), 0);
    }
}
