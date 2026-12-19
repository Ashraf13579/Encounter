package com.ashraf.encounter.npc;

import com.ashraf.encounter.dialogue.DialogueServer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * The quest giver (0.8, D132): stands where it is put, looks at the nearest player, cannot be hurt (but by creative players and
 * {@code /kill}) or pushed, never despawns; using it opens its dialogue. What it looks like and says is saved on it (copied from a
 * preset when placed), and synced for the renderer.
 */
public class QuestGiverEntity extends Mob {
    private static final EntityDataAccessor<String> MODEL = SynchedEntityData.defineId(QuestGiverEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> SKIN = SynchedEntityData.defineId(QuestGiverEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> GHOST = SynchedEntityData.defineId(QuestGiverEntity.class, EntityDataSerializers.BOOLEAN);
    private String preset = "", dialogue = "";

    public QuestGiverEntity(EntityType<? extends QuestGiverEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCustomNameVisible(true);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0).add(Attributes.KNOCKBACK_RESISTANCE, 1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODEL, "player").define(SKIN, "").define(GHOST, false);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 8f, 1f));
        goalSelector.addGoal(2, new RandomLookAroundGoal(this));
    }

    /** Copies a preset's values onto this NPC (D132: later preset edits do not change it, unless refreshed). */
    public void apply(String presetId, NpcDef d) {
        preset = presetId;
        dialogue = d.dialogue();
        setCustomName(Component.literal(d.name()));
        entityData.set(MODEL, d.model());
        entityData.set(SKIN, d.skin());
        entityData.set(GHOST, d.ghost());
    }

    public String preset() { return preset; }
    public String dialogue() { return dialogue; }
    public void setDialogue(String d) { dialogue = d == null ? "" : d; }
    public String model() { return entityData.get(MODEL); }
    public void setModel(String m) { if (NpcDef.MODELS.contains(m)) entityData.set(MODEL, m); }
    public String skin() { return entityData.get(SKIN); }
    public void setSkin(String s) { entityData.set(SKIN, s == null ? "" : s); }
    public boolean ghost() { return entityData.get(GHOST); }
    public void setGhost(boolean g) { entityData.set(GHOST, g); }
    public String displayName() { return getCustomName() == null ? "Stranger" : getCustomName().getString(); }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) DialogueServer.open(sp, this);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;   // /kill, the void
        return !(source.getEntity() instanceof Player p && p.getAbilities().instabuild);
    }

    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override public void push(Entity e) {}
    @Override public void knockback(double strength, double x, double z) {}
    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override protected boolean shouldDespawnInPeaceful() { return false; }
    @Override public boolean canBeLeashed() { return false; }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Preset", preset);
        tag.putString("Dialogue", dialogue);
        tag.putString("Model", model());
        tag.putString("Skin", skin());
        tag.putBoolean("Ghost", ghost());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        preset = tag.getString("Preset");
        dialogue = tag.getString("Dialogue");
        if (tag.contains("Model")) setModel(tag.getString("Model"));
        setSkin(tag.getString("Skin"));
        setGhost(tag.getBoolean("Ghost"));
    }
}
