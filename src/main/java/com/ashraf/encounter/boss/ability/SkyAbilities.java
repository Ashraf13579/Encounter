package com.ashraf.encounter.boss.ability;

import com.ashraf.encounter.boss.Allies;
import com.ashraf.encounter.boss.BossEntity;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 0.7 (D97): the flyer's abilities, kept out of {@link AbilityType} (which only delegates here) so that file stays readable.
 * <ul>
 *   <li>{@code dive}: the boss hovers in place and a line is drawn from it to the spot it locked ({@code at_target}: where the target
 *   stood when the warning started, else {@code radius} ahead); then it flies that line in {@code duration} ticks (default 8), hurting
 *   what it passes through for {@code damage}. With {@code land} it crashes into the spot: {@code damage} again in {@code radius} with
 *   a knockback of {@code speed}, and it stays on the ground for the movement's {@code land_ticks} (the grounded window); without, it
 *   pulls up and flies on.</li>
 *   <li>{@code gust}: one great wingbeat: everyone within {@code radius} is thrown away from the boss at {@code speed} and takes
 *   {@code damage}.</li>
 *   <li>{@code tail_strike}: the boss turns its back on the target and sweeps its tail across an arc ({@code radius}, {@code angle})
 *   behind it, the side the target is on; locked like a cleave.</li>
 *   <li>{@code lightning}: the storm answers: a bolt is marked under every player within {@code radius} of the boss (and
 *   {@code count - 1} more around them); after the warning each strikes: {@code damage} within 2.5 blocks of its mark.</li>
 * </ul>
 */
public final class SkyAbilities {
    private SkyAbilities() {}

    static final int DIVE_TICKS = 8;
    static final double BOLT_RADIUS = 2.5;
    static final int MAX_MARKS = 24;

    // ---------------------------------------------------------------- dive
    static void diveTelegraph(AbilityContext c, int ticksLeft) {
        Vec3 from = c.boss().position().add(0, c.boss().getBbHeight() * 0.4, 0);
        Vec3 to = diveTarget(c);
        if (ticksLeft % 2 == 0) AbilityType.line(c, from, to, ParticleTypes.ELECTRIC_SPARK, 0.8);
        double r = c.def().land() ? c.def().radius() : 1.5;
        AbilityType.ring(c, to, r, ParticleTypes.ELECTRIC_SPARK);
        double fill = 1.0 - (double) ticksLeft / Math.max(1, c.def().telegraph());
        AbilityType.ring(c, to, r * fill, ParticleTypes.SMOKE);
        if (ticksLeft == c.def().telegraph()) sound(c, SoundEvents.PHANTOM_SWOOP, 2.0F, 0.6F);
    }

    static void dive(AbilityContext c) {
        int ticks = c.def().duration() >= 100 ? DIVE_TICKS : Math.max(2, Math.min(40, c.def().duration()));
        Vec3 to = diveTarget(c);
        c.boss().flight().startDive(c, c.def().land() ? to : to.add(0, 1.0, 0), ticks, c.def().land());
        sound(c, SoundEvents.ENDER_DRAGON_GROWL, 2.0F, 1.3F);
    }

    /** The spot the dive goes to: the locked target spot on the ground, or {@code radius} ahead along the locked direction. */
    static Vec3 diveTarget(AbilityContext c) {
        if (c.def().atTarget()) return c.anchor();
        Vec3 p = c.boss().position().add(c.direction().scale(c.def().radius()));
        return ground(c, p);
    }

    /** Each tick of a dive: everyone in the swept box is hurt (vanilla's hurt cooldown keeps it to once per dive). */
    public static void diveHits(AbilityContext c, AABB swept) {
        for (LivingEntity e : AbilityType.victims(c, swept)) hit(c, e, c.def().damage());
    }

    /** A crashing dive lands: the ground breaks around the boss. */
    public static void crash(AbilityContext c) {
        BossEntity b = c.boss();
        Vec3 at = b.position();
        double r = c.def().radius();
        for (LivingEntity e : AbilityType.victims(c, new AABB(at, at).inflate(r, 3, r))) {
            Vec3 d = e.position().subtract(at).multiply(1, 0, 1);
            if (d.length() > r + 0.5) continue;
            hit(c, e, c.def().damage());
            push(e, d, c.def().speed(), 0.5);
        }
        c.level().sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y + 0.3, at.z, 1, 0, 0, 0, 0);
        c.level().sendParticles(ParticleTypes.CLOUD, at.x, at.y + 0.3, at.z, 40, r / 2, 0.2, r / 2, 0.15);
        sound(c, SoundEvents.GENERIC_EXPLODE.value(), 2.0F, 0.6F);
    }

    // ---------------------------------------------------------------- gust
    static void gustTelegraph(AbilityContext c, int ticksLeft) {
        BossEntity b = c.boss();
        double fill = (double) ticksLeft / Math.max(1, c.def().telegraph());
        Vec3 at = ground(c, b.position());
        AbilityType.ring(c, at, c.def().radius(), ParticleTypes.CLOUD);
        AbilityType.ring(c, at, c.def().radius() * fill, ParticleTypes.POOF);   // the air is drawn in toward the boss
        if (ticksLeft == c.def().telegraph()) sound(c, SoundEvents.ENDER_DRAGON_FLAP, 2.0F, 0.8F);
    }

    static void gust(AbilityContext c) {
        BossEntity b = c.boss();
        double r = c.def().radius();
        Vec3 at = b.position();
        for (LivingEntity e : AbilityType.victims(c, new AABB(at, at).inflate(r, r + b.getBbHeight(), r))) {
            Vec3 d = e.position().subtract(at).multiply(1, 0, 1);
            if (d.length() > r + 0.5) continue;
            if (c.def().damage() > 0) hit(c, e, c.def().damage());
            push(e, d, c.def().speed(), 0.45);
        }
        Vec3 g = ground(c, at);
        c.level().sendParticles(ParticleTypes.CLOUD, g.x, g.y + 0.3, g.z, 50, r / 2, 0.3, r / 2, 0.4);
        sound(c, SoundEvents.ENDER_DRAGON_FLAP, 3.0F, 0.5F);
    }

    /** Take-off (no ability): the first downbeat throws back everything within {@code radius} (not its own side); no damage. */
    public static void wingBlast(BossEntity b, ServerLevel level, double radius) {
        if (radius <= 0) return;
        Vec3 at = b.position();
        for (LivingEntity p : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius, 3, radius),
                e -> !Allies.isFriendly(b, e) && !(e instanceof Player pl && (pl.isSpectator() || pl.isCreative())))) {
            Vec3 d = p.position().subtract(at).multiply(1, 0, 1);
            if (d.length() <= radius) push(p, d, 1.2, 0.4);
        }
        level.sendParticles(ParticleTypes.CLOUD, at.x, at.y + 0.2, at.z, 40, radius / 2, 0.1, radius / 2, 0.25);
    }

    // ---------------------------------------------------------------- tail strike
    static void tailTelegraph(AbilityContext c, int ticksLeft) {
        BossEntity b = c.boss();
        Vec3 d = c.direction();
        b.getNavigation().stop();
        b.getMoveControl().setWantedPosition(b.getX(), b.getY(), b.getZ(), 0);
        if (!b.fight().dashing()) b.setDeltaMovement(0, b.getDeltaMovement().y, 0);
        float yaw = (float) Math.toDegrees(Math.atan2(d.x, -d.z));   // back to the target: the tail points at it
        b.setYRot(yaw);
        b.setYBodyRot(yaw);
        b.setYHeadRot(yaw);
        if (ticksLeft % 2 != 0) return;
        double[] edge = Arc.outline(d.x, d.z, c.def().radius(), c.def().angle(), 0.5);
        for (int i = 0; i + 1 < edge.length; i += 2)
            c.level().sendParticles(ParticleTypes.FLAME, b.getX() + edge[i], b.getY() + 0.1, b.getZ() + edge[i + 1], 1, 0, 0, 0, 0);
    }

    static void tailStrike(AbilityContext c) {
        BossEntity b = c.boss();
        Vec3 d = c.direction();
        double r = c.def().radius();
        for (LivingEntity e : AbilityType.victims(c, new AABB(b.position(), b.position()).inflate(r, 3, r))) {
            double dx = e.getX() - b.getX(), dz = e.getZ() - b.getZ();
            if (!Arc.inside(dx, dz, d.x, d.z, r, c.def().angle())) continue;
            hit(c, e, c.def().damage());
            Vec3 side = new Vec3(-d.z, 0, d.x);   // swept sideways, the way the tail travels
            push(e, side.add(d.scale(0.5)), c.def().speed(), 0.35);
        }
        sound(c, SoundEvents.PLAYER_ATTACK_SWEEP, 2.0F, 0.5F);
    }

    // ---------------------------------------------------------------- lightning
    static void lightningTelegraph(AbilityContext c, int ticksLeft) {
        if (c.spots().isEmpty()) mark(c);
        for (Vec3 s : c.spots()) {
            AbilityType.ring(c, s, BOLT_RADIUS, ParticleTypes.ELECTRIC_SPARK);
            if (ticksLeft % 4 == 0)
                for (int k = 0; k < 6; k++) c.level().sendParticles(ParticleTypes.ELECTRIC_SPARK, s.x, s.y + 1 + k * 1.5, s.z, 1, 0.1, 0.3, 0.1, 0);
        }
        if (ticksLeft == c.def().telegraph()) sound(c, SoundEvents.LIGHTNING_BOLT_THUNDER, 1.0F, 1.5F);
    }

    static void lightning(AbilityContext c) {
        if (c.spots().isEmpty()) mark(c);
        for (Vec3 s : c.spots()) {
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(c.level());
            if (bolt != null) {
                bolt.moveTo(s.x, s.y, s.z);
                bolt.setVisualOnly(true);   // no fire, no vanilla damage: ours below, players only
                c.level().addFreshEntity(bolt);
            }
            for (LivingEntity e : AbilityType.victims(c, new AABB(s, s).inflate(BOLT_RADIUS, 3, BOLT_RADIUS)))
                if (e.position().distanceTo(s) <= BOLT_RADIUS + 0.5) hit(c, e, c.def().damage());
        }
    }

    /** Locks the bolt marks: one under each player in range, then the rest scattered around them (max {@code count} in all). */
    private static void mark(AbilityContext c) {
        BossEntity b = c.boss();
        double r = c.def().radius();
        List<LivingEntity> in = AbilityType.victims(c, new AABB(b.position(), b.position()).inflate(r, r, r));
        // one under every victim in range (at most MAX_MARKS), then count - 1 more scattered around them, as documented (C161: it
        // capped all marks at count, so with count 1 an arbitrary first victim was the only one marked)
        for (LivingEntity e : in) if (c.spots().size() < MAX_MARKS) c.spots().add(ground(c, e.position()));
        int max = Math.min(MAX_MARKS, c.spots().size() + Math.max(0, c.def().count() - 1));
        int guard = 0;
        while (!in.isEmpty() && c.spots().size() < max && guard++ < 64) {
            LivingEntity e = in.get(b.getRandom().nextInt(in.size()));
            double a = b.getRandom().nextDouble() * Math.PI * 2, d = 3 + b.getRandom().nextDouble() * 4;
            c.spots().add(ground(c, e.position().add(Math.cos(a) * d, 0, Math.sin(a) * d)));
        }
        if (c.spots().isEmpty()) c.spots().add(ground(c, c.anchor()));
    }

    // ---------------------------------------------------------------- helpers
    private static void hit(AbilityContext c, LivingEntity e, double damage) {
        e.hurt(c.level().damageSources().mobAttack(c.boss()), (float) c.boss().abilityDamage(damage));
    }

    /** Knockback after the hurt (the hurt's own knockback would eat it, lesson of C15). */
    static void push(LivingEntity e, Vec3 dir, double speed, double up) {
        Vec3 d = dir.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : dir.normalize();
        e.setDeltaMovement(d.x * speed, up, d.z * speed);
        e.hurtMarked = true;
    }

    /** The ground under a point (the top of the first solid block within 24 below it, else the point). */
    static Vec3 ground(AbilityContext c, Vec3 p) {
        Vec3 from = p.add(0, 2, 0);
        var hit = c.level().clip(new ClipContext(from, from.add(0, -26, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, c.boss()));
        return hit.getType() == HitResult.Type.MISS ? p : hit.getLocation();
    }

    private static void sound(AbilityContext c, SoundEvent s, float vol, float pitch) {
        c.level().playSound(null, c.boss().getX(), c.boss().getY(), c.boss().getZ(), s, SoundSource.HOSTILE, vol, pitch);
    }
}
