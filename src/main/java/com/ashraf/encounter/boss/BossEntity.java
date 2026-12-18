package com.ashraf.encounter.boss;

import com.ashraf.encounter.Encounter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.entity.PartEntity;
import com.ashraf.encounter.boss.anim.AnimClock;
import com.ashraf.encounter.boss.climb.BossClimb;
import net.minecraft.world.entity.LivingEntity;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * The one boss entity. Everything about a particular boss comes from its {@link BossDefinition}.
 * The server decides everything; the client only gets the fields it needs to draw the boss and aim at its hitbox parts.
 * Fight logic lives in {@link BossFight}, loot in {@link BossLoot}, respawn in {@link BossSpawners}.
 */
public class BossEntity extends PathfinderMob implements GeoEntity {
    private static final EntityDataAccessor<String> DEF_ID = SynchedEntityData.defineId(BossEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> MODEL_TYPE = SynchedEntityData.defineId(BossEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> MODEL_ID = SynchedEntityData.defineId(BossEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> PHASE = SynchedEntityData.defineId(BossEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> BODY_PICKABLE = SynchedEntityData.defineId(BossEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> PARTS = SynchedEntityData.defineId(BossEntity.class, EntityDataSerializers.STRING);
    /** 0.4: the action clip the server plays ({@link AnimClock#encode}), the base loop names and walk speed, the body size. */
    private static final EntityDataAccessor<String> ACTION = SynchedEntityData.defineId(BossEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> ANIM_BASE = SynchedEntityData.defineId(BossEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> BODY_W = SynchedEntityData.defineId(BossEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> BODY_H = SynchedEntityData.defineId(BossEntity.class, EntityDataSerializers.FLOAT);

    /**
     * Set by the client package: the length in ticks of a clip of this boss's GeckoLib model, or -1 when the model has no such clip
     * (then it is skipped, never an error). On a dedicated server it is never called.
     */
    public static volatile java.util.function.ToDoubleBiFunction<BossEntity, String> clientClipTicks = (b, n) -> -1;
    private static final ResourceLocation BREAK_SLOW = Encounter.id("part_break_slow");
    private static final ResourceLocation PLAYER_SCALING = Encounter.id("player_scaling");

    private final ServerBossEvent bossBar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private final BossPart[] parts = new BossPart[BossDefinition.MAX_PARTS];
    private final boolean[] broken = new boolean[BossDefinition.MAX_PARTS];
    private final double[] partHp = new double[BossDefinition.MAX_PARTS];
    private final Map<UUID, Float> damageBy = new HashMap<>();
    private final BossFight fight = new BossFight(this);
    private final BossAnimator animator = new BossAnimator(this);
    private final BossClimb climb = new BossClimb(this);
    private final BossFlight flight = new BossFlight(this);
    private final net.minecraft.world.entity.ai.control.MoveControl groundMove;
    private final net.minecraft.world.entity.ai.control.MoveControl flyMove;
    /** Client: part centres in the boss's frame from the server's last pose message (null = use the synced layout offsets). */
    private float[] clientPartLocal;

    private BossDefinition def;
    private BlockPos home;
    private UUID spawnerId;
    private String lastLayout = "";

    public BossEntity(EntityType<? extends BossEntity> type, Level level) {
        super(type, level);
        // The slots are made right after the boss so their ids follow its id on both sides (see setId).
        for (int i = 0; i < parts.length; i++) parts[i] = new BossPart(this, i);
        this.groundMove = this.moveControl;
        this.flyMove = new net.minecraft.world.entity.ai.control.FlyingMoveControl(this, 10, true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 100.0)
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.ATTACK_DAMAGE, 8.0)
                .add(Attributes.FOLLOW_RANGE, 40.0)
                .add(Attributes.ARMOR, 0.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FLYING_SPEED, 0.5)
                .add(Attributes.SCALE, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DEF_ID, "");
        builder.define(MODEL_TYPE, ModelDef.VANILLA);
        builder.define(MODEL_ID, ModelDef.DEFAULT.id());
        builder.define(PHASE, 0);
        builder.define(PARTS, "");
        builder.define(BODY_PICKABLE, true);
        builder.define(ACTION, "");
        builder.define(ANIM_BASE, "idle|walk|0");
        builder.define(BODY_W, 0F);
        builder.define(BODY_H, 0F);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (BODY_W.equals(key) || BODY_H.equals(key)) refreshDimensions();
    }

    /** The JSON {@code body} size (world blocks) when set; Minecraft multiplies the default box by the scale, so it is divided here. */
    @Override
    protected net.minecraft.world.entity.EntityDimensions getDefaultDimensions(net.minecraft.world.entity.Pose pose) {
        float w = entityData.get(BODY_W), h = entityData.get(BODY_H);
        if (w <= 0.05F || h <= 0.05F) return super.getDefaultDimensions(pose);
        float s = Math.max(0.01F, getScale());
        return net.minecraft.world.entity.EntityDimensions.scalable(w / s, h / s).withEyeHeight(h / s * 0.85F);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, false));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // ---- definition ----

    /** Applies a registered definition: stats, model fields, name, bar, hitbox parts. Server side. */
    public boolean setDefinition(ResourceLocation id) {
        BossDefinition d = BossRegistry.get(id).orElse(null);
        return d != null && setDefinition(id, d);
    }

    /** Same, with a definition given directly (tests, tools). */
    public boolean setDefinition(ResourceLocation id, BossDefinition d) {
        this.def = d;
        entityData.set(DEF_ID, id.toString());
        entityData.set(MODEL_TYPE, d.model().type());
        entityData.set(MODEL_ID, d.model().id());
        entityData.set(PARTS, PartLayout.format(d.parts()));
        entityData.set(BODY_PICKABLE, d.bodyHittable());
        entityData.set(ANIM_BASE, d.animations().idle() + "|" + d.animations().walk() + "|" + d.animations().walkSpeed());
        entityData.set(BODY_W, d.body().set() ? d.body().width() : 0F);
        entityData.set(BODY_H, d.body().set() ? d.body().height() : 0F);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(d.health());
        getAttribute(Attributes.ARMOR).setBaseValue(d.armor());
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(d.speed());
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(d.attackDamage());
        getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(d.followRange());
        getAttribute(Attributes.SCALE).setBaseValue(d.model().scale());
        setHealth((float) d.health());
        setCustomName(Component.literal(d.name()));
        bossBar.setName(Component.literal(d.name()));
        applyBarStyle(d.bar().style());
        applyBar(d.bar().color());
        this.xpReward = d.loot().xp();
        resetParts();
        refreshDimensions();
        setPersistenceRequired();
        return true;
    }

    public BossDefinition definition() {
        if (def == null && !level().isClientSide) {
            ResourceLocation id = ResourceLocation.tryParse(entityData.get(DEF_ID));
            if (id != null) def = BossRegistry.get(id).orElse(null);
        }
        return def;
    }

    public BossFight fight() { return fight; }
    public BossAnimator animator() { return animator; }
    public BossClimb climb() { return climb; }
    public BossFlight flight() { return flight; }

    /** The synced base loop names and walk speed: {@code idle|walk|walk_speed}. */
    String animBase() { return entityData.get(ANIM_BASE); }

    /** Server: the new action string for clients. */
    void syncAction(String encoded) { entityData.set(ACTION, encoded); }

    /** The synced action (both sides). */
    public AnimClock.Action action() { return AnimClock.decode(entityData.get(ACTION)); }

    /** Swaps between the ground and the flying move control (D47). */
    void useFlyingControl(boolean fly) { this.moveControl = fly ? flyMove : groundMove; }

    /** Client: the server's pose for this tick (parts on bones, grips and who holds them). */
    public void acceptPose(float[] partLocal, float[] grips, int[] owners, float hang) {
        this.clientPartLocal = partLocal == null || partLocal.length == 0 ? null : partLocal;
        climb.acceptClient(grips, owners, hang);
    }

    /** The boss definition id this boss was made from, e.g. {@code encounter:test_warden} (empty if none). */
    public String definitionId() { return entityData.get(DEF_ID); }
    public String modelType() { return entityData.get(MODEL_TYPE); }
    public String modelId() { return entityData.get(MODEL_ID); }
    public int phaseIndex() { return entityData.get(PHASE); }
    public void setPhase(int phase) { entityData.set(PHASE, phase); }

    public String phaseId() {
        BossDefinition d = definition();
        return d == null ? "" : d.phases().get(Math.min(phaseIndex(), d.phases().size() - 1)).id();
    }

    public BlockPos home() {
        if (home == null) home = blockPosition();
        return home;
    }

    public void setHome(BlockPos pos) { this.home = pos; }
    public void setSpawnerId(UUID id) { this.spawnerId = id; }
    public UUID spawnerId() { return spawnerId; }

    // ---- boss bar ----

    public void applyBar(String color) {
        bossBar.setColor(switch (color) {
            case "pink" -> BossEvent.BossBarColor.PINK;
            case "blue" -> BossEvent.BossBarColor.BLUE;
            case "green" -> BossEvent.BossBarColor.GREEN;
            case "yellow" -> BossEvent.BossBarColor.YELLOW;
            case "purple" -> BossEvent.BossBarColor.PURPLE;
            case "white" -> BossEvent.BossBarColor.WHITE;
            default -> BossEvent.BossBarColor.RED;
        });
    }

    private void applyBarStyle(String style) {
        bossBar.setOverlay(switch (style) {
            case "notched_6" -> BossEvent.BossBarOverlay.NOTCHED_6;
            case "notched_10" -> BossEvent.BossBarOverlay.NOTCHED_10;
            case "notched_12" -> BossEvent.BossBarOverlay.NOTCHED_12;
            case "notched_20" -> BossEvent.BossBarOverlay.NOTCHED_20;
            default -> BossEvent.BossBarOverlay.PROGRESS;
        });
    }

    public BossEvent.BossBarColor barColor() { return bossBar.getColor(); }

    // ---- ticking ----

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        bossBar.setProgress(getHealth() / getMaxHealth());
        BossDefinition d = definition();
        if (d == null || !(level() instanceof ServerLevel sl)) return;
        home();
        fight.tick(d, sl);
        flight.tick(d);
        if (getTarget() != null && getTarget().getVehicle() == this) climb.ignoreOwnClimber();
    }

    @Override
    public boolean doHurtTarget(net.minecraft.world.entity.Entity target) {
        if (target.getVehicle() == this && climb.gripOf(target) >= 0) return false;   // the climber on its back is out of reach of its own blows
        return super.doHurtTarget(target);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        BossDefinition d = level().isClientSide ? null : definition();
        if (d != null) {
            double dx = getX() - xo, dz = getZ() - zo;
            animator.tick(d, Math.sqrt(dx * dx + dz * dz) * 20.0);
            climb.tick();
            if (animator.partLocal() != null || animator.gripLocal() != null)
                BossNet.sendPose(this, animator.partLocal(), animator.gripLocal(), animator.gripLocal() == null ? null : climb.owners().clone(), (float) d.climb().hang());
        }
        updateParts();
    }

    /** A flying boss does not lose speed to the air the way a jumping mob does (vanilla's 0.02): see {@link BossFlight}. */
    @Override
    protected float getFlyingSpeed() {
        return flight.flying() ? getSpeed() * 0.06F : super.getFlyingSpeed();
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        BossDefinition d = definition();
        return (d == null || !d.movement().flies()) && super.causeFallDamage(distance, multiplier, source);
    }

    // ---- hitbox parts ----

    @Override
    public void setId(int id) {
        super.setId(id);
        for (int i = 0; i < parts.length; i++) {
            if (parts[i] != null) parts[i].setId(id + i + 1);
        }
    }

    @Override
    public boolean isMultipartEntity() { return true; }

    @Override
    public PartEntity<?>[] getParts() { return parts; }

    private void updateParts() {
        String layout = entityData.get(PARTS);
        if (!layout.equals(lastLayout)) {
            lastLayout = layout;
            List<PartLayout.Box> boxes = PartLayout.parse(layout);
            for (int i = 0; i < parts.length; i++) {
                if (i < boxes.size()) parts[i].configure(true, boxes.get(i).width(), boxes.get(i).height());
                else parts[i].configure(false, 0, 0);
            }
        }
        List<PartLayout.Box> boxes = PartLayout.parse(layout);
        float[] local = level().isClientSide ? clientPartLocal : animator.partLocal();   // parts on bones: the server's pose (D32)
        for (int i = 0; i < boxes.size() && i < parts.length; i++) {
            PartLayout.Box b = boxes.get(i);
            boolean posed = local != null && i * 3 + 2 < local.length;
            float x = posed ? local[i * 3] : b.x(), y = posed ? local[i * 3 + 1] : b.y(), z = posed ? local[i * 3 + 2] : b.z();
            float[] r = PartLayout.rotate(x, z, yBodyRot);
            parts[i].setOldPosAndRot();
            parts[i].setPos(getX() + r[0], getY() + y - parts[i].getBbHeight() / 2, getZ() + r[1]);   // offset is the box centre
        }
    }

    /** A hit on hitbox part {@code part}: scaled by the part's multiplier, tracked against its hp. */
    boolean hurtFromPart(BossPart part, DamageSource source, float amount) {
        BossDefinition d = definition();
        if (d == null || part.slot >= d.parts().size() || !isAlive()) return false;   // no part breaking on the corpse (review C54)
        if (fight.invulnerableTicks() > 0 && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;   // nor in the phase window
        PartDef pd = d.parts().get(part.slot);
        if (pd.climbOnly() && !(source.getEntity() instanceof Player p && p.getVehicle() == this && climb.gripOf(p) >= 0)) {   // D44: reachable only while climbing
            if (level() instanceof ServerLevel sl) sl.sendParticles(ParticleTypes.SMOKE, part.getX(), part.getY() + part.getBbHeight() / 2, part.getZ(), 4, 0.2, 0.2, 0.2, 0.01);
            return false;
        }
        boolean open = pd.exposedIn().isEmpty() || pd.exposedIn().contains(phaseId());
        double mult = !open ? pd.closedMultiplier() : broken[part.slot] ? pd.brokenMultiplier() : pd.multiplier();
        if (open && pd.hp() > 0 && !broken[part.slot]) {
            partHp[part.slot] -= amount;
            if (partHp[part.slot] <= 0) breakPart(part.slot, pd);
        }
        if (level() instanceof ServerLevel sl) {
            if (mult > 1.0) sl.sendParticles(ParticleTypes.CRIT, part.getX(), part.getY() + part.getBbHeight() / 2, part.getZ(), 8, 0.2, 0.2, 0.2, 0.2);
            else if (mult < 1.0) sl.sendParticles(ParticleTypes.ENCHANTED_HIT, part.getX(), part.getY() + part.getBbHeight() / 2, part.getZ(), 4, 0.2, 0.2, 0.2, 0.1);
        }
        return doHurt(source, (float) (amount * mult));
    }

    private void breakPart(int slot, PartDef pd) {
        broken[slot] = true;
        if (!(level() instanceof ServerLevel sl)) return;
        sl.sendParticles(ParticleTypes.EXPLOSION, parts[slot].getX(), parts[slot].getY() + parts[slot].getBbHeight() / 2, parts[slot].getZ(), 3, 0.3, 0.3, 0.3, 0);
        if (!pd.onBreakMessage().isBlank()) {
            for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, getBoundingBox().inflate(64)))
                sp.displayClientMessage(Component.literal(pd.onBreakMessage()), true);
        }
        if (pd.breakSlow() > 0) {
            var speed = getAttribute(Attributes.MOVEMENT_SPEED);
            double already = speed.getModifier(BREAK_SLOW) == null ? 0 : -speed.getModifier(BREAK_SLOW).amount();
            speed.addOrReplacePermanentModifier(new AttributeModifier(BREAK_SLOW, -Math.min(0.9, already + pd.breakSlow()), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        if (!pd.onBreakCommand().isBlank() && sl.getServer() != null) {
            var source = createCommandSourceStack().withPermission(2).withSuppressedOutput();
            sl.getServer().getCommands().performPrefixedCommand(source, pd.onBreakCommand());
        }
    }

    public boolean partBroken(int slot) { return slot >= 0 && slot < broken.length && broken[slot]; }

    /** Repairs every part and removes the slow. Used by a fight reset and when a definition is applied. */
    void resetParts() {
        BossDefinition d = def;
        for (int i = 0; i < parts.length; i++) {
            broken[i] = false;
            partHp[i] = d != null && i < d.parts().size() ? d.parts().get(i).hp() : 0;
        }
        var speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(BREAK_SLOW);
    }

    void clearParticipants() { damageBy.clear(); }

    // ---- scaling by player count (D8) ----

    /** Applies the scaling for {@code players}, keeping the health percentage. Replaces any earlier scaling. */
    public void applyScaling(int players) {
        BossDefinition d = definition();
        if (d == null) return;
        double hp = ScalingDef.multiplier(d.scaling().healthPerPlayer(), players, d.scaling().maxPlayers());
        double dmg = ScalingDef.multiplier(d.scaling().damagePerPlayer(), players, d.scaling().maxPlayers());
        float fraction = getHealth() / getMaxHealth();
        getAttribute(Attributes.MAX_HEALTH).addOrReplacePermanentModifier(new AttributeModifier(PLAYER_SCALING, hp - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        getAttribute(Attributes.ATTACK_DAMAGE).addOrReplacePermanentModifier(new AttributeModifier(PLAYER_SCALING, dmg - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        setHealth(getMaxHealth() * fraction);
    }

    /** The boss's damage multiplier from player scaling (1 when not scaled). Read from the saved attribute, so it survives a restart. */
    public double damageScale() {
        var mod = getAttribute(Attributes.ATTACK_DAMAGE).getModifier(PLAYER_SCALING);
        return mod == null ? 1.0 : 1.0 + mod.amount();
    }

    /** An ability's damage after player scaling. */
    public double abilityDamage(double base) {
        return base * damageScale();
    }

    /** Removes the scaling, keeping the health percentage. */
    public void clearScaling() {
        float fraction = getHealth() / getMaxHealth();
        getAttribute(Attributes.MAX_HEALTH).removeModifier(PLAYER_SCALING);
        getAttribute(Attributes.ATTACK_DAMAGE).removeModifier(PLAYER_SCALING);
        setHealth(getMaxHealth() * fraction);
    }

    /**
     * Who took part (D9): every player who damaged the boss, plus party members of those players who are in the same world and
     * within 128 blocks. Used for {@code per_player} loot and the Defeated event.
     */
    public java.util.Set<UUID> participants(ServerLevel level) {
        java.util.Set<UUID> out = new java.util.LinkedHashSet<>(damageBy.keySet());
        var book = com.ashraf.encounter.party.Parties.book(level.getServer());
        if (book != null) {
            for (UUID dealer : damageBy.keySet()) {
                var party = book.partyOf(dealer);
                if (party == null) continue;
                for (UUID m : party.members()) {
                    ServerPlayer p = com.ashraf.encounter.party.Parties.player(level.getServer(), m);
                    if (p != null && p.level() == level && p.isAlive() && p.distanceToSqr(this) <= 128 * 128) out.add(m);
                }
            }
        }
        return out;
    }

    // ---- damage ----

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return doHurt(source, amount * (definition() == null ? 1.0F : (float) definition().bodyMultiplier()));
    }

    private boolean doHurt(DamageSource source, float amount) {
        if (fight.invulnerableTicks() > 0 && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;   // phase enter (D42)
        if (fight.shieldTicks() > 0) amount *= (float) (1.0 - fight.shieldReduction());
        if (amount <= 0) return false;
        if (source.getEntity() instanceof ServerPlayer p) damageBy.merge(p.getUUID(), amount, Float::sum);
        boolean hurt = super.hurt(source, amount);
        if (hurt && isAlive()) animator.hit();
        return hurt;
    }

    // ---- death and loot ----

    @Override
    public void die(DamageSource source) {
        boolean wasAlive = !isRemoved() && !dead;
        super.die(source);
        if (!(level() instanceof ServerLevel sl)) return;
        if (!wasAlive || !dead) return;   // another mod cancelled the death: no Defeated event, no respawn clock (review C25)
        climb.releaseAll();
        flight.dropDead();
        animator.death();   // D40: the death clip plays before the body goes (tickDeath)
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new com.ashraf.encounter.core.events.BossFightEvent.Defeated(this, participants(sl)));
        if (spawnerId != null) BossSpawners.get(sl.getServer()).onBossGone(sl.getServer(), spawnerId);
    }

    /** The body stays while the death clip plays ({@link BossAnimator#deathTicks}), not vanilla's fixed second. */
    @Override
    protected void tickDeath() {
        deathTime++;
        if (deathTime >= animator.deathTicks() && !level().isClientSide() && !isRemoved()) {
            level().broadcastEntityEvent(this, (byte) 60);
            remove(RemovalReason.KILLED);
        }
    }

    // ---- climbing (D31, D44): climbers ride the boss, each at a grip ----

    @Override
    protected boolean canAddPassenger(net.minecraft.world.entity.Entity passenger) {
        return false;   // only Climbing puts players on (it forces the ride after its own checks)
    }

    @Override
    protected void positionRider(net.minecraft.world.entity.Entity passenger, MoveFunction callback) {
        net.minecraft.world.phys.Vec3 at = climb.riderSpot(passenger);
        if (at == null) super.positionRider(passenger, callback);
        else callback.accept(passenger, at.x, at.y, at.z);
    }

    /** Letting go drops the climber where they hang, not on top of the boss (vanilla's dismount spot). */
    @Override
    public net.minecraft.world.phys.Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        return passenger.position();
    }

    @Override
    protected void removePassenger(net.minecraft.world.entity.Entity passenger) {
        super.removePassenger(passenger);
        if (!level().isClientSide && passenger instanceof ServerPlayer sp) com.ashraf.encounter.boss.climb.Climbing.onLeft(this, sp);
    }

    /** The vehicle health bar would show the boss's hundreds of hearts in place of the climber's food bar. */
    @Override
    public boolean showVehicleHealth() { return false; }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        BossDefinition d = definition();
        if (d != null) BossLoot.award(this, level, d.loot(), participants(level));
    }

    @Override
    protected ResourceKey<net.minecraft.world.level.storage.loot.LootTable> getDefaultLootTable() {
        BossDefinition d = definition();
        ResourceLocation id = d == null || d.loot().table().isEmpty() ? null : ResourceLocation.tryParse(d.loot().table());
        return id == null ? super.getDefaultLootTable() : ResourceKey.create(Registries.LOOT_TABLE, id);
    }

    // ---- boss bar viewers ----

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bossBar.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossBar.removePlayer(player);
    }

    @Override
    public void setCustomName(Component name) {
        super.setCustomName(name);
        bossBar.setName(getDisplayName());
    }

    // ---- save ----

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putString("Boss", entityData.get(DEF_ID));
        tag.putInt("Phase", phaseIndex());
        tag.putLong("Home", home().asLong());
        if (spawnerId != null) tag.putUUID("Spawner", spawnerId);
        long brokenBits = 0;
        for (int i = 0; i < broken.length; i++) if (broken[i]) brokenBits |= 1L << i;
        tag.putLong("Broken", brokenBits);
        CompoundTag hp = new CompoundTag();
        for (int i = 0; i < partHp.length; i++) hp.putDouble(Integer.toString(i), partHp[i]);
        tag.put("PartHp", hp);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("Boss"));
        float health = getHealth();
        if (id != null && setDefinition(id)) {
            setHealth(Math.min(health, getMaxHealth()));
            setPhase(tag.getInt("Phase"));
            applyBar(phaseBarColor());
            long bits = tag.getLong("Broken");
            CompoundTag hp = tag.getCompound("PartHp");
            for (int i = 0; i < broken.length; i++) {
                broken[i] = (bits & (1L << i)) != 0;
                if (hp.contains(Integer.toString(i))) partHp[i] = hp.getDouble(Integer.toString(i));
            }
        }
        if (tag.contains("Home")) home = BlockPos.of(tag.getLong("Home"));
        if (tag.hasUUID("Spawner")) spawnerId = tag.getUUID("Spawner");
        bossBar.setProgress(getHealth() / getMaxHealth());
    }

    private String phaseBarColor() {
        BossDefinition d = definition();
        if (d == null) return "red";
        String c = d.phases().get(Math.min(phaseIndex(), d.phases().size() - 1)).barColor();
        return c.isEmpty() ? d.bar().color() : c;
    }

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }

    /** With {@code body_hittable: false} the main box is skipped by crosshairs and arrows, so hitbox parts inside it can be aimed at. */
    @Override
    public boolean isPickable() { return entityData.get(BODY_PICKABLE) && super.isPickable(); }

    // ---- GeckoLib ----

    /**
     * One controller (D40). The server's action (windup, release, hit, phase enter, death) plays over the base loop; a windup is sped up
     * or slowed down to last its telegraph; a clip the model lacks is skipped. The base loop is idle or walk, and the walk plays at the
     * boss's real ground speed over {@code walk_speed} so the feet do not slide.
     */
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 4, animator::animate));
    }


    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return geoCache; }
}
