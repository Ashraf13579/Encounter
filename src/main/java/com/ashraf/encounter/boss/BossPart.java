package com.ashraf.encounter.boss;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.neoforged.neoforge.entity.PartEntity;

/**
 * One hitbox slot of a boss (a leg, a head, a core). A boss owns {@link BossDefinition#MAX_PARTS} slots from the moment it
 * exists, so the ids line up between server and client; unused slots are tiny and cannot be hit.
 */
public class BossPart extends PartEntity<BossEntity> {
    public final int slot;
    private EntityDimensions size = EntityDimensions.scalable(0.01F, 0.01F);
    private boolean active;

    public BossPart(BossEntity parent, int slot) {
        super(parent);
        this.slot = slot;
        refreshDimensions();
    }

    public void configure(boolean active, float width, float height) {
        this.active = active;
        this.size = EntityDimensions.scalable(active ? width : 0.01F, active ? height : 0.01F);
        refreshDimensions();
    }

    public boolean isActive() {
        return active;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public boolean isPickable() {
        return active;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return active && !isInvulnerableTo(source) && getParent().hurtFromPart(this, source, amount);
    }

    @Override
    public boolean is(Entity other) {
        return this == other || getParent() == other;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return size;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
