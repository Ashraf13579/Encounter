package com.ashraf.encounter.boss;

import com.ashraf.encounter.Encounter;
import java.util.List;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Our own projectile: a particle trail, optional gravity, homing and an explosion on impact. It never hits its boss, the
 * boss's parts or summons. Particles are sent by the server, so it needs no model.
 */
public class BossProjectile extends Projectile {
    private float damage = 6.0F;
    private int lifetime = 100;
    private int age;
    private double gravity;
    private double homing;
    private double explodeRadius;
    private ParticleOptions particle = ParticleTypes.FLAME;

    public BossProjectile(EntityType<? extends BossProjectile> type, Level level) {
        super(type, level);
    }

    /** Sets everything from the ability. {@code velocity} is blocks per tick. */
    public void configure(BossEntity owner, ProjectileDef def, double damage, Vec3 velocity) {
        setOwner(owner);
        this.damage = (float) damage;
        this.lifetime = def.lifetime();
        this.gravity = def.gravity();
        this.homing = def.homing();
        this.explodeRadius = def.explodeRadius();
        this.particle = resolveParticle(def.particle());
        setDeltaMovement(velocity);
    }

    static ParticleOptions resolveParticle(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl != null && BuiltInRegistries.PARTICLE_TYPE.get(rl) instanceof SimpleParticleType simple) return simple;
        Encounter.LOG.warn("projectile: unknown or non-simple particle {}, using flame", id);
        return ParticleTypes.FLAME;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected boolean canHitEntity(Entity e) {
        if (getOwner() instanceof BossEntity boss && Allies.isFriendly(boss, e)) return false;
        return e.canBeHitByProjectile();
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel sl)) return;
        if (++age > lifetime) {
            discard();
            return;
        }
        Vec3 motion = getDeltaMovement();
        if (homing > 0) {
            Player nearest = sl.getNearestPlayer(this, 32);
            if (nearest != null && !nearest.isSpectator()) {
                Vec3 want = nearest.getEyePosition().subtract(position()).normalize().scale(motion.length());
                motion = motion.scale(1 - homing * 0.2).add(want.scale(homing * 0.2));
            }
        }
        setDeltaMovement(motion);
        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hit.getType() != HitResult.Type.MISS) {
            onHit(hit);
            if (isRemoved()) return;
        }
        setPos(position().add(motion));
        setDeltaMovement(motion.add(0, -gravity, 0));
        sl.sendParticles(particle, getX(), getY(), getZ(), 1, 0.02, 0.02, 0.02, 0.0);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        Entity e = result.getEntity();
        e.hurt(damageSources().mobProjectile(this, getOwner() instanceof LivingEntity l ? l : null), damage);
        finish(result.getLocation());
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        finish(result.getLocation());
    }

    private void finish(Vec3 at) {
        if (level() instanceof ServerLevel sl) {
            if (explodeRadius > 0) {
                BossEntity boss = getOwner() instanceof BossEntity b ? b : null;
                AABB box = new AABB(at, at).inflate(explodeRadius);
                List<Player> victims = sl.getEntitiesOfClass(Player.class, box, p -> !p.isSpectator() && (boss == null || !Allies.isFriendly(boss, p)));
                for (Player p : victims) {
                    if (p.position().distanceTo(at) <= explodeRadius + 0.5) {
                        p.hurt(damageSources().mobProjectile(this, getOwner() instanceof LivingEntity l ? l : null), damage);
                    }
                }
                sl.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 3, explodeRadius / 3, 0.2, explodeRadius / 3, 0);
                sl.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.8F, 1.1F);
            } else {
                sl.sendParticles(particle, at.x, at.y, at.z, 8, 0.2, 0.2, 0.2, 0.05);
            }
        }
        discard();
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
