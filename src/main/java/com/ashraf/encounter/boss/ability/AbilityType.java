package com.ashraf.encounter.boss.ability;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.Allies;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossProjectile;
import com.ashraf.encounter.boss.ProjectileDef;
import com.ashraf.encounter.core.EncounterEntities;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The ability library. Each type warns first ({@link #telegraph}) and then lands ({@link #execute}).
 * Everything runs on the server; telegraphs are server-sent particles, so no client code is needed.
 * New types are added here and nowhere else. Damage only reaches players unless the ability says {@code "targets": "all"},
 * and never the boss, its parts or anything it summoned.
 */
public enum AbilityType {
    /** A circle of damage around the boss, or around the target's spot if {@code at_target}. radius, damage. */
    AOE_CIRCLE("aoe_circle") {
        @Override public void telegraph(AbilityContext c, int ticksLeft) {
            ring(c, c.anchor(), c.def().radius(), ParticleTypes.FLAME);
            double fill = 1.0 - (double) ticksLeft / Math.max(1, c.def().telegraph());
            ring(c, c.anchor(), c.def().radius() * fill, ParticleTypes.SMOKE);
        }

        @Override public void execute(AbilityContext c) {
            double r = c.def().radius();
            for (LivingEntity e : victims(c, boxAround(c.anchor(), r))) {
                if (e.position().distanceTo(c.anchor()) <= r + 0.5) hit(c, e, c.def().damage());
            }
            c.level().sendParticles(ParticleTypes.EXPLOSION, c.anchor().x, c.anchor().y + 0.5, c.anchor().z, 6, r / 3, 0.3, r / 3, 0);
            sound(c, SoundEvents.GENERIC_EXPLODE.value(), 1.0F, 0.9F);
        }
    },

    /**
     * 0.5 (D75): a sweep in an arc in front of the boss. radius (reach), angle (width in degrees, default 120), damage.
     * The direction is locked when the warning starts and the boss stands still facing it until the blow, so the arc drawn on the
     * ground is exactly where it lands (fair: step out of it, or behind the boss). The tip is the boss, wherever it is when it lands.
     */
    CLEAVE("cleave") {
        @Override public void telegraph(AbilityContext c, int ticksLeft) {
            BossEntity b = c.boss();
            b.getNavigation().stop();
            b.getMoveControl().setWantedPosition(b.getX(), b.getY(), b.getZ(), 0);
            if (!b.fight().dashing()) b.setDeltaMovement(0, b.getDeltaMovement().y, 0);   // no drift from the walk it was in
            float yaw = (float) Math.toDegrees(Math.atan2(-c.direction().x, c.direction().z));
            b.setYRot(yaw);
            b.setYBodyRot(yaw);
            b.setYHeadRot(yaw);
            if (ticksLeft % 2 != 0) return;
            Vec3 tip = b.position();
            double r = c.def().radius();
            double[] edge = Arc.outline(c.direction().x, c.direction().z, r, c.def().angle(), 0.5);
            for (int i = 0; i + 1 < edge.length; i += 2)
                c.level().sendParticles(ParticleTypes.FLAME, tip.x + edge[i], groundY(c.level(), tip.x + edge[i], tip.y, tip.z + edge[i + 1]) + 0.1, tip.z + edge[i + 1], 1, 0, 0, 0, 0);
            double fill = 1.0 - (double) ticksLeft / Math.max(1, c.def().telegraph());
            if (fill * r > 0.5) {
                double[] sweep = Arc.outline(c.direction().x, c.direction().z, r * fill, Math.min(359, c.def().angle()), 0.6);
                int curve = (int) Math.max(6, Math.ceil(Math.toRadians(Math.min(359, c.def().angle())) * r * fill / 0.6)) + 1;   // only the curved edge
                for (int i = 0; i < curve && 2 * i + 1 < sweep.length; i++)
                    c.level().sendParticles(ParticleTypes.SMOKE, tip.x + sweep[2 * i], groundY(c.level(), tip.x + sweep[2 * i], tip.y, tip.z + sweep[2 * i + 1]) + 0.15, tip.z + sweep[2 * i + 1], 1, 0, 0, 0, 0);
            }
        }

        @Override public void execute(AbilityContext c) {
            BossEntity b = c.boss();
            Vec3 tip = b.position();
            double r = c.def().radius();
            for (LivingEntity e : victims(c, boxAround(tip, r))) {
                double dy = e.getY() - tip.y;
                if (dy < -1.5 || dy > b.getBbHeight()) continue;
                if (Arc.inside(e.getX() - tip.x, e.getZ() - tip.z, c.direction().x, c.direction().z, r + 0.3, c.def().angle())) hit(c, e, c.def().damage());
            }
            double[] mid = Arc.outline(c.direction().x, c.direction().z, r * 0.6, c.def().angle(), 1.2);
            for (int i = 0; i + 1 < mid.length; i += 2)
                c.level().sendParticles(ParticleTypes.SWEEP_ATTACK, tip.x + mid[i], tip.y + 1.0, tip.z + mid[i + 1], 1, 0, 0, 0, 0);
            sound(c, SoundEvents.PLAYER_ATTACK_SWEEP, 1.5F, 0.55F);
        }
    },

    /** A blast that only hurts players who are standing on the ground (jump it) and knocks them back. radius, damage, speed. */
    SHOCKWAVE("shockwave") {
        @Override public void telegraph(AbilityContext c, int ticksLeft) {
            ring(c, c.anchor(), c.def().radius(), ParticleTypes.FLAME);   // 0.5: flame marks the reach, as for leap and cleave (crit was hard to see, C84)
            // 0.5: a ring closing in from the edge reaches the boss when it lands: the cue to jump (it was a still ring only)
            ring(c, c.anchor(), c.def().radius() * ticksLeft / Math.max(1, c.def().telegraph()), ParticleTypes.SMOKE);
        }

        @Override public void execute(AbilityContext c) {
            double r = c.def().radius();
            for (LivingEntity e : victims(c, boxAround(c.anchor(), r))) {
                if (e.position().distanceTo(c.anchor()) > r + 0.5 || !e.onGround()) continue;
                hit(c, e, c.def().damage());
                Vec3 away = e.position().subtract(c.anchor()).multiply(1, 0, 1).normalize().scale(c.def().speed());
                e.setDeltaMovement(away.x, 0.45, away.z);
                e.hurtMarked = true;
            }
            for (int i = 0; i < 24; i++) {
                double a = Math.PI * 2 * i / 24;
                c.level().sendParticles(ParticleTypes.CLOUD, c.anchor().x + Math.cos(a) * r, c.anchor().y + 0.2, c.anchor().z + Math.sin(a) * r, 2, 0.2, 0.1, 0.2, 0.02);
            }
            sound(c, SoundEvents.GENERIC_EXPLODE.value(), 0.8F, 0.6F);
        }
    },

    /** Shots toward the target. count (spread), speed, damage, and a nested "projectile" (kind, particle, lifetime, gravity, homing, explode_radius). */
    PROJECTILE("projectile") {
        @Override public void telegraph(AbilityContext c, int ticksLeft) {
            Vec3 from = c.boss().getEyePosition();
            for (int i = 1; i <= 6; i++) {
                Vec3 p = from.add(c.direction().scale(i * 0.8));
                c.level().sendParticles(ParticleTypes.CRIT, p.x, p.y, p.z, 1, 0, 0, 0, 0);
            }
        }

        @Override public void execute(AbilityContext c) {
            LivingEntity target = c.boss().getTarget();
            Vec3 from = c.boss().getEyePosition().add(0, -0.2, 0);
            Vec3 aim = target != null ? target.getEyePosition().subtract(from).normalize() : c.direction();
            int n = c.def().count();
            ProjectileDef pd = c.def().projectile();
            for (int i = 0; i < n; i++) {
                double spread = n == 1 ? 0 : (i - (n - 1) / 2.0) * 0.18;
                Vec3 dir = aim.yRot((float) spread);
                if (pd.kind().equals("fireball")) {
                    SmallFireball ball = new SmallFireball(c.level(), c.boss(), dir.scale(c.def().speed() * 0.5));
                    ball.setPos(from.x + dir.x, from.y, from.z + dir.z);
                    c.level().addFreshEntity(ball);
                } else {
                    BossProjectile p = EncounterEntities.PROJECTILE.get().create(c.level());
                    p.configure(c.boss(), pd, c.boss().abilityDamage(c.def().damage()), dir.scale(c.def().speed() * 0.5));
                    p.setPos(from.x + dir.x, from.y, from.z + dir.z);
                    c.level().addFreshEntity(p);
                }
            }
            sound(c, SoundEvents.BLAZE_SHOOT, 1.0F, 1.0F);
        }
    },

    /** An instant line of damage along the locked direction. radius = length, damage. Stops at walls. at_target (0.5): aimed at the target's chest locked at the warning. */
    BEAM("beam") {
        @Override public void telegraph(AbilityContext c, int ticksLeft) {
            Vec3 from = c.boss().beamOrigin();
            Vec3 to = end(c, from);
            line(c, from, to, ParticleTypes.ELECTRIC_SPARK, 1.0);
        }

        @Override public void execute(AbilityContext c) {
            Vec3 from = c.boss().beamOrigin();
            Vec3 to = end(c, from);
            for (LivingEntity e : victims(c, new AABB(from, to).inflate(1.5))) {
                if (e.getBoundingBox().inflate(0.4).clip(from, to).isPresent()) hit(c, e, c.def().damage());
            }
            line(c, from, to, ParticleTypes.END_ROD, 0.4);
            sound(c, SoundEvents.LIGHTNING_BOLT_THUNDER, 0.5F, 1.8F);
        }

        private Vec3 end(AbilityContext c, Vec3 from) {
            // 0.5: at_target aims at the target's chest as it stood when the warning started, so a tall boss's beam slopes down to the
            // players instead of passing over their heads at eye height (it was always level, which only works for a boss of player size)
            Vec3 aim = c.def().atTarget() ? c.anchor().add(0, 1.0, 0).subtract(from).normalize() : c.direction();
            Vec3 to = from.add(aim.scale(c.def().radius()));
            var clip = c.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, c.boss()));
            return clip.getType() == HitResult.Type.MISS ? to : clip.getLocation();
        }
    },

    /** Drags players toward the boss. radius, speed, damage (0 for none). */
    PULL("pull") {
        @Override public void telegraph(AbilityContext c, int ticksLeft) {
            double fill = (double) ticksLeft / Math.max(1, c.def().telegraph());
            ring(c, c.boss().position(), c.def().radius() * fill, ParticleTypes.PORTAL);
        }

        @Override public void execute(AbilityContext c) {
            Vec3 centre = c.boss().position();
            for (LivingEntity e : victims(c, boxAround(centre, c.def().radius()))) {
                if (e.position().distanceTo(centre) > c.def().radius()) continue;
                // damage first: a hit applies its own knockback, which would halve the pull and push the victim away
                if (c.def().damage() > 0) hit(c, e, c.def().damage());
                Vec3 in = centre.subtract(e.position()).multiply(1, 0, 1).normalize().scale(c.def().speed());
                e.setDeltaMovement(in.x, 0.2, in.z);
                e.hurtMarked = true;
            }
            sound(c, SoundEvents.ENDERMAN_TELEPORT, 1.0F, 0.5F);
        }
    },

    /** The boss blinks to a spot just behind its target. */
    TELEPORT("teleport") {
        @Override public void telegraph(AbilityContext c, int ticksLeft) {
            c.level().sendParticles(ParticleTypes.PORTAL, c.boss().getX(), c.boss().getY() + 1, c.boss().getZ(), 12, 0.5, 1, 0.5, 0.2);
            // 0.5 (D101): the landing spot is marked for the whole warning (it follows the target, as the landing will)
            Vec3 dest = teleportDestination(c);
            if (dest == null) return;
            if (ticksLeft == c.def().telegraph())
                c.level().playSound(null, dest.x, dest.y, dest.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.8F, 0.6F);
            if (ticksLeft % 2 != 0) return;
            ring(c, dest, 1.2, ParticleTypes.SOUL_FIRE_FLAME);
            c.level().sendParticles(ParticleTypes.REVERSE_PORTAL, dest.x, dest.y + 0.3, dest.z, 6, 0.4, 0.1, 0.4, 0.05);
        }

        @Override public void execute(AbilityContext c) {
            Vec3 dest = teleportDestination(c);
            if (dest == null) return;
            c.level().sendParticles(ParticleTypes.PORTAL, c.boss().getX(), c.boss().getY() + 1, c.boss().getZ(), 20, 0.5, 1, 0.5, 0.3);
            c.boss().teleportTo(dest.x, dest.y, dest.z);
            // C99: a blink keeps no momentum; his walk carried on and slid him about 0.1 off the mark he had shown
            c.boss().setDeltaMovement(Vec3.ZERO);
            c.boss().getNavigation().stop();
            c.boss().setSpeed(0);
            c.boss().setZza(0);
            c.boss().setXxa(0);
            c.level().sendParticles(ParticleTypes.PORTAL, dest.x, dest.y + 1, dest.z, 20, 0.5, 1, 0.5, 0.3);
            sound(c, SoundEvents.ENDERMAN_TELEPORT, 1.0F, 1.0F);
        }
    },

    /** Jumps to the locked spot and slams on landing. radius, damage, speed. */
    LEAP("leap") {
        @Override public void telegraph(AbilityContext c, int ticksLeft) {
            ring(c, c.anchor(), c.def().radius(), ParticleTypes.FLAME);
        }

        @Override public void execute(AbilityContext c) {
            Vec3 to = c.anchor().subtract(c.boss().position()).multiply(1, 0, 1);
            double dist = to.length();
            Vec3 v = dist < 0.5 ? Vec3.ZERO : to.normalize().scale(Math.min(c.def().speed(), dist / 14.0));
            c.boss().setDeltaMovement(v.x, 0.75, v.z);
            c.boss().hurtMarked = true;
            c.boss().fight().startSlam(c.def().damage(), c.def().radius());
        }
    },

    /** Heals the boss by "amount" (a fraction of max health, 0.25 = 25 %). */
    HEAL("heal") {
        @Override public void telegraph(AbilityContext c, int ticksLeft) {
            c.level().sendParticles(ParticleTypes.HEART, c.boss().getX(), c.boss().getY() + c.boss().getBbHeight(), c.boss().getZ(), 2, 0.5, 0.3, 0.5, 0);
        }

        @Override public void execute(AbilityContext c) {
            c.boss().heal((float) (c.boss().getMaxHealth() * Math.min(1.0, c.def().amount())));
        }
    },

    /** Damage reduction for "duration" ticks. amount = the fraction removed (0.8 = takes 20 %). */
    SHIELD("shield") {
        @Override public void telegraph(AbilityContext c, int ticksLeft) {
            c.level().sendParticles(ParticleTypes.ENCHANT, c.boss().getX(), c.boss().getY() + 1, c.boss().getZ(), 10, 0.6, 1, 0.6, 0.5);
        }

        @Override public void execute(AbilityContext c) {
            c.boss().fight().startShield(c.def().duration(), Math.min(1.0, c.def().amount()));
            sound(c, SoundEvents.BEACON_ACTIVATE, 1.0F, 1.2F);
        }
    },

    /** A potion effect on everyone in range. radius, nested "effect" (id, duration, amplifier). */
    EFFECT("effect") {
        @Override public void telegraph(AbilityContext c, int ticksLeft) {
            ring(c, c.boss().position(), c.def().radius(), ParticleTypes.WITCH);
        }

        @Override public void execute(AbilityContext c) {
            ResourceLocation id = ResourceLocation.tryParse(c.def().effect().id());
            var effect = id == null ? java.util.Optional.<net.minecraft.core.Holder.Reference<net.minecraft.world.effect.MobEffect>>empty()
                    : BuiltInRegistries.MOB_EFFECT.getHolder(id);
            if (effect.isEmpty()) {
                Encounter.LOG.warn("effect: unknown effect {}", c.def().effect().id());
                return;
            }
            for (LivingEntity e : victims(c, boxAround(c.boss().position(), c.def().radius()))) {
                if (e.position().distanceTo(c.boss().position()) <= c.def().radius()) {
                    e.addEffect(new MobEffectInstance(effect.get(), c.def().effect().duration(), c.def().effect().amplifier()));
                }
            }
        }
    },

    /** A fast lunge along the locked line that hurts players it passes; covers about speed x 10 blocks. speed, damage. */
    DASH("dash") {
        @Override public void telegraph(AbilityContext c, int ticksLeft) {
            line(c, c.boss().position().add(0, 0.1, 0), c.boss().position().add(c.direction().scale(9)), ParticleTypes.SOUL_FIRE_FLAME, 0.9);
        }

        @Override public void execute(AbilityContext c) {
            Vec3 v = c.direction().scale(c.def().speed());
            c.boss().setDeltaMovement(v.x, 0.25, v.z);
            c.boss().hurtMarked = true;
            c.boss().fight().startDash(c.def().damage(), c.direction(), c.def().speed());
        }
    },

    /** Spawns helpers around the boss that the boss's attacks never hurt. mob, count. */
    SUMMON("summon") {
        @Override public void telegraph(AbilityContext c, int ticksLeft) {
            c.level().sendParticles(ParticleTypes.PORTAL, c.boss().getX(), c.boss().getY() + 1, c.boss().getZ(), 20, 2, 1, 2, 0.1);
        }

        @Override public void execute(AbilityContext c) {
            ResourceLocation id = ResourceLocation.tryParse(c.def().mob());
            if (id == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
                Encounter.LOG.warn("summon: unknown mob {}", c.def().mob());
                return;
            }
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(id);
            for (int i = 0; i < c.def().count(); i++) {
                double a = Math.PI * 2 * i / c.def().count();
                Entity e = type.create(c.level());
                if (e == null) continue;
                e.moveTo(c.boss().getX() + Math.cos(a) * 3, c.boss().getY(), c.boss().getZ() + Math.sin(a) * 3, c.boss().getYRot(), 0);
                Allies.markMinion(c.boss(), e);
                if (e instanceof Mob m) {
                    m.finalizeSpawn(c.level(), c.level().getCurrentDifficultyAt(m.blockPosition()), MobSpawnType.MOB_SUMMONED, null);
                    if (c.boss().getTarget() != null) m.setTarget(c.boss().getTarget());
                }
                c.level().addFreshEntity(e);
            }
        }
    },

    /** Runs a command as the boss with permission 2. The hook for anything else (WMD, Fantasia, vanilla effects). */
    /**
     * 0.4 (D45): the boss shakes climbers off. During the telegraph it shakes (climbers lose stamina {@code shake_drain} times faster);
     * when it lands, a climber holding jump (bracing) keeps the grip by paying {@code amount} of the full stamina bar, everyone else is
     * thrown off: hurt for {@code damage}, flung outward at {@code speed}. Fall damage after the throw follows the boss's {@code climb.safe_fall}.
     */
    SHAKE_OFF("shake_off") {
        @Override public void telegraph(AbilityContext c, int ticksLeft) {
            c.boss().climb().shake(ticksLeft + 1);
            if (ticksLeft == c.def().telegraph()) sound(c, SoundEvents.RAVAGER_ROAR, 1.0F, 1.2F);
            if (ticksLeft % 3 == 0) {
                BossEntity b = c.boss();
                c.level().sendParticles(ParticleTypes.POOF, b.getX(), b.getY() + b.getBbHeight() * 0.6, b.getZ(), 6, b.getBbWidth() / 2, b.getBbHeight() / 3, b.getBbWidth() / 2, 0.02);
            }
        }

        @Override public void execute(AbilityContext c) {
            BossEntity b = c.boss();
            var climb = b.definition() == null ? null : b.definition().climb();
            if (climb == null) return;
            for (net.minecraft.server.level.ServerPlayer sp : b.climb().climbers()) {
                var st = com.ashraf.encounter.boss.climb.Climbing.state(sp, climb);
                double left = com.ashraf.encounter.boss.climb.ClimbRules.shake(st.stamina, climb,
                        com.ashraf.encounter.boss.climb.Climbing.bracing(sp), c.def().amount());
                if (left >= 0) {
                    st.stamina = left;
                    sp.displayClientMessage(net.minecraft.network.chat.Component.literal("You held on!"), true);
                    continue;
                }
                Vec3 out = sp.position().subtract(b.position()).multiply(1, 0, 1);
                out = out.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, b.yBodyRot) : out.normalize();
                hit(c, sp, c.def().damage());   // damage first, then the throw: the hurt knockback would eat the push (lesson of C15)
                com.ashraf.encounter.boss.climb.Climbing.drop(sp, b, out.scale(c.def().speed()).add(0, 0.35 + 0.25 * c.def().speed(), 0));
                sp.displayClientMessage(net.minecraft.network.chat.Component.literal("Thrown off!"), true);
            }
            c.level().sendParticles(ParticleTypes.EXPLOSION, b.getX(), b.getY() + b.getBbHeight() * 0.6, b.getZ(), 3, b.getBbWidth() / 2, b.getBbHeight() / 3, b.getBbWidth() / 2, 0);
            sound(c, SoundEvents.RAVAGER_STUNNED, 1.0F, 0.8F);
        }
    },

    /** 0.7 (D97): a flyer's straight dive at a locked spot; with {@code land} it crashes there. See {@link SkyAbilities}. */
    DIVE("dive") {
        @Override public void telegraph(AbilityContext c, int ticksLeft) { SkyAbilities.diveTelegraph(c, ticksLeft); }
        @Override public void execute(AbilityContext c) { SkyAbilities.dive(c); }
    },

    /** 0.7: one great wingbeat that throws everyone within radius away. See {@link SkyAbilities}. */
    GUST("gust") {
        @Override public void telegraph(AbilityContext c, int ticksLeft) { SkyAbilities.gustTelegraph(c, ticksLeft); }
        @Override public void execute(AbilityContext c) { SkyAbilities.gust(c); }
    },

    /** 0.7: a sweep of the tail across an arc behind the boss (it turns its back on the target). See {@link SkyAbilities}. */
    TAIL_STRIKE("tail_strike") {
        @Override public void telegraph(AbilityContext c, int ticksLeft) { SkyAbilities.tailTelegraph(c, ticksLeft); }
        @Override public void execute(AbilityContext c) { SkyAbilities.tailStrike(c); }
    },

    /** 0.7: marked lightning bolts under the players. See {@link SkyAbilities}. */
    LIGHTNING("lightning") {
        @Override public void telegraph(AbilityContext c, int ticksLeft) { SkyAbilities.lightningTelegraph(c, ticksLeft); }
        @Override public void execute(AbilityContext c) { SkyAbilities.lightning(c); }
    },

    COMMAND("command") {
        @Override public void telegraph(AbilityContext c, int ticksLeft) {}

        @Override public void execute(AbilityContext c) {
            if (c.def().command().isBlank() || c.level().getServer() == null) return;
            var source = c.boss().createCommandSourceStack().withPermission(2).withSuppressedOutput();
            c.level().getServer().getCommands().performPrefixedCommand(source, c.def().command());
        }
    };

    private final String id;

    AbilityType(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public abstract void telegraph(AbilityContext c, int ticksLeft);

    public abstract void execute(AbilityContext c);

    public static AbilityType byName(String name) {
        for (AbilityType t : values()) if (t.id.equals(name)) return t;
        return null;
    }

    public static List<String> names() {
        return Arrays.stream(values()).map(AbilityType::id).toList();
    }

    // ---- shared helpers ----

    /** Everyone the ability may hurt in a box: players, or every living thing with {@code "targets": "all"}; never the boss's side. */
    public static List<LivingEntity> victims(AbilityContext c, AABB box) {
        boolean all = "all".equals(c.def().targets());
        return c.level().getEntitiesOfClass(LivingEntity.class, box, e -> {
            if (Allies.isFriendly(c.boss(), e)) return false;
            if (e instanceof Player p) return !p.isSpectator();
            return all;
        });
    }

    private static void hit(AbilityContext c, LivingEntity e, double damage) {
        e.hurt(c.level().damageSources().mobAttack(c.boss()), (float) c.boss().abilityDamage(damage));
    }

    private static AABB boxAround(Vec3 centre, double r) {
        return new AABB(centre.subtract(r, 2, r), centre.add(r, 4, r));
    }

    /** Where a teleport lands: 2.5 blocks behind its target (behind its view), or on it when that spot is blocked. Null: no target. */
    public static Vec3 teleportDestination(AbilityContext c) {
        LivingEntity t = c.boss().getTarget();
        if (t == null) return null;
        Vec3 back = t.getLookAngle().multiply(1, 0, 1).normalize().scale(-2.5);
        Vec3 dest = t.position().add(back);
        AABB moved = c.boss().getBoundingBox().move(dest.subtract(c.boss().position()));
        return c.level().noCollision(c.boss(), moved) ? dest : t.position();   // blocked: appear on the target instead
    }

    /**
     * 0.5 (D102): the height a ground warning is drawn at, at (x, z): the top of the highest block within 2 above or below {@code y} that
     * has open space over it. Rubble, steps and slabs no longer hide a ring drawn at the floor's height.
     */
    public static double groundY(net.minecraft.world.level.Level level, double x, double y, double z) {
        int bx = net.minecraft.util.Mth.floor(x), bz = net.minecraft.util.Mth.floor(z), by = net.minecraft.util.Mth.floor(y);
        for (int dy = 2; dy >= -2; dy--) {
            net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(bx, by + dy, bz);
            var shape = level.getBlockState(pos).getCollisionShape(level, pos);
            if (shape.isEmpty()) continue;
            double top = pos.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
            if (top > y + 2.01) continue;
            if (level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty() || top < pos.getY() + 1) return top;
        }
        return y;
    }

    private static void sound(AbilityContext c, net.minecraft.sounds.SoundEvent s, float vol, float pitch) {
        c.level().playSound(null, c.boss().getX(), c.boss().getY(), c.boss().getZ(), s, SoundSource.HOSTILE, vol, pitch);
    }

    static void ring(AbilityContext c, Vec3 centre, double r, ParticleOptions p) {
        if (r < 0.2) return;
        int points = (int) Math.max(12, r * 6);
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2 * i / points;
            double x = centre.x + Math.cos(a) * r, z = centre.z + Math.sin(a) * r;
            c.level().sendParticles(p, x, groundY(c.level(), x, centre.y, z) + 0.1, z, 1, 0, 0, 0, 0);
        }
    }

    static void line(AbilityContext c, Vec3 from, Vec3 to, ParticleOptions p, double step) {
        Vec3 d = to.subtract(from);
        int n = (int) Math.max(1, d.length() / step);
        for (int i = 0; i <= n; i++) {
            Vec3 at = from.add(d.scale((double) i / n));
            c.level().sendParticles(p, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        }
    }
}
