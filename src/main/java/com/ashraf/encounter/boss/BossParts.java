package com.ashraf.encounter.boss;

import com.ashraf.encounter.Encounter;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/**
 * A boss's hitbox parts (moved out of {@link BossEntity} to keep it under the size rule): the part entities, their layout from the
 * synced string, their place each tick (fixed offsets, or the server's bone pose, D32), hits on them (multipliers, open and closed
 * phases, breakable hp, climb-only parts), breaking, repair and saving.
 */
final class BossParts {
    private static final ResourceLocation BREAK_SLOW = Encounter.id("part_break_slow");

    private final BossEntity boss;
    private final BossPart[] parts = new BossPart[BossDefinition.MAX_PARTS];
    private final boolean[] broken = new boolean[BossDefinition.MAX_PARTS];
    private final double[] partHp = new double[BossDefinition.MAX_PARTS];
    private String lastLayout = "";
    /** Client: part centres in the boss's frame from the server's last pose message (null = use the synced layout offsets). */
    private float[] clientLocal;

    BossParts(BossEntity boss) {
        this.boss = boss;
        // The slots are made right after the boss so their ids follow its id on both sides (see setIds).
        for (int i = 0; i < parts.length; i++) parts[i] = new BossPart(boss, i);
    }

    BossPart[] array() { return parts; }

    void setIds(int bossId) {
        for (int i = 0; i < parts.length; i++) if (parts[i] != null) parts[i].setId(bossId + i + 1);
    }

    void acceptClientPose(float[] local) {
        clientLocal = local == null || local.length == 0 ? null : local;
    }

    /** Sizes the parts when the synced layout changes, then places them: on the server's bone pose when there is one. */
    void update(String layout, float[] serverLocal) {
        List<PartLayout.Box> boxes = PartLayout.parse(layout);
        if (!layout.equals(lastLayout)) {
            lastLayout = layout;
            for (int i = 0; i < parts.length; i++) {
                if (i < boxes.size()) parts[i].configure(true, boxes.get(i).width(), boxes.get(i).height());
                else parts[i].configure(false, 0, 0);
            }
        }
        float[] local = boss.level().isClientSide ? clientLocal : serverLocal;
        for (int i = 0; i < boxes.size() && i < parts.length; i++) {
            PartLayout.Box b = boxes.get(i);
            boolean posed = local != null && i * 3 + 2 < local.length;
            float x = posed ? local[i * 3] : b.x(), y = posed ? local[i * 3 + 1] : b.y(), z = posed ? local[i * 3 + 2] : b.z();
            float[] r = PartLayout.rotate(x, z, boss.yBodyRot);
            parts[i].setOldPosAndRot();
            parts[i].setPos(boss.getX() + r[0], boss.getY() + y - parts[i].getBbHeight() / 2, boss.getZ() + r[1]);   // offset is the box centre
        }
    }

    /** A hit on hitbox part {@code part}: scaled by the part's multiplier, tracked against its hp. */
    boolean hurt(BossPart part, DamageSource source, float amount) {
        BossDefinition d = boss.definition();
        if (d == null || part.slot >= d.parts().size() || !boss.isAlive()) return false;   // no part breaking on the corpse (review C54)
        if (boss.fight().invulnerableTicks() > 0 && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;   // nor in the phase window
        PartDef pd = d.parts().get(part.slot);
        if (pd.climbOnly() && !(source.getEntity() instanceof Player p && p.getVehicle() == boss && boss.climb().gripOf(p) >= 0)) {   // D44: reachable only while climbing
            if (boss.level() instanceof ServerLevel sl) sl.sendParticles(ParticleTypes.SMOKE, part.getX(), part.getY() + part.getBbHeight() / 2, part.getZ(), 4, 0.2, 0.2, 0.2, 0.01);
            return false;
        }
        boolean open = open(pd);
        double mult = !open ? pd.closedMultiplier() : broken[part.slot] ? pd.brokenMultiplier() : pd.multiplier();
        if (open && pd.hp() > 0 && !broken[part.slot]) {
            partHp[part.slot] -= amount;
            if (partHp[part.slot] <= 0) breakPart(part.slot, pd);
        }
        if (boss.level() instanceof ServerLevel sl) {
            if (mult > 1.0) sl.sendParticles(ParticleTypes.CRIT, part.getX(), part.getY() + part.getBbHeight() / 2, part.getZ(), 8, 0.2, 0.2, 0.2, 0.2);
            else if (mult < 1.0) sl.sendParticles(ParticleTypes.ENCHANTED_HIT, part.getX(), part.getY() + part.getBbHeight() / 2, part.getZ(), 4, 0.2, 0.2, 0.2, 0.1);
        }
        return boss.doHurt(source, (float) (amount * mult));
    }

    /**
     * Open (takes its full multiplier and its hp): no {@code exposed_in}, or the current phase is listed, or (0.7, D98) the list has
     * {@code @grounded} and the boss stands, or {@code @airborne} and it flies.
     */
    boolean open(PartDef pd) {
        List<String> in = pd.exposedIn();
        if (in.isEmpty() || in.contains(boss.phaseId())) return true;
        boolean air = boss.flight().flying();
        return air ? in.contains(PartDef.AIRBORNE) : in.contains(PartDef.GROUNDED);
    }

    private void breakPart(int slot, PartDef pd) {
        broken[slot] = true;
        BossDefinition def = boss.definition();
        if (pd.breakSlow() > 0 && def != null && def.movement().flies()) boss.flight().ground(def.movement().landTicks());   // D98: a crippled wing brings it down
        syncHiddenBones();
        if (!(boss.level() instanceof ServerLevel sl)) return;
        sl.sendParticles(ParticleTypes.EXPLOSION, parts[slot].getX(), parts[slot].getY() + parts[slot].getBbHeight() / 2, parts[slot].getZ(), 3, 0.3, 0.3, 0.3, 0);
        if (!pd.onBreakMessage().isBlank()) {
            for (ServerPlayer sp : sl.getEntitiesOfClass(ServerPlayer.class, boss.getBoundingBox().inflate(64)))
                sp.displayClientMessage(Component.literal(pd.onBreakMessage()), true);
        }
        if (pd.breakSlow() > 0) {
            var speed = boss.getAttribute(Attributes.MOVEMENT_SPEED);
            double already = speed.getModifier(BREAK_SLOW) == null ? 0 : -speed.getModifier(BREAK_SLOW).amount();
            speed.addOrReplacePermanentModifier(new AttributeModifier(BREAK_SLOW, -Math.min(0.9, already + pd.breakSlow()), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        if (!pd.onBreakCommand().isBlank() && sl.getServer() != null) {
            var source = boss.createCommandSourceStack().withPermission(2).withSuppressedOutput();
            sl.getServer().getCommands().performPrefixedCommand(source, pd.onBreakCommand());
        }
    }

    /** Server: the bones of broken parts with {@code hide_bone}, for every client (D77). */
    private void syncHiddenBones() {
        BossDefinition d = boss.definition();
        if (d == null || boss.level().isClientSide) return;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < d.parts().size(); i++) {
            String bone = d.parts().get(i).hideBone();
            if (!bone.isEmpty() && broken(i)) sb.append(sb.isEmpty() ? "" : ",").append(bone);
        }
        boss.setHiddenBones(sb.toString());
    }

    /** Where beams start (0.7): the centre of the part with the id {@code head} (its mouth follows the bone pose), else the eyes. */
    net.minecraft.world.phys.Vec3 beamOrigin() {
        BossDefinition d = boss.definition();
        if (d != null)
            for (int i = 0; i < d.parts().size() && i < parts.length; i++)
                if ("head".equals(d.parts().get(i).id())) return parts[i].position().add(0, parts[i].getBbHeight() / 2, 0);
        return boss.getEyePosition();
    }

    boolean broken(int slot) { return slot >= 0 && slot < broken.length && broken[slot]; }

    /** Repairs every part and removes the slow. Used by a fight reset and when a definition is applied. */
    void reset(BossDefinition d) {
        for (int i = 0; i < parts.length; i++) {
            broken[i] = false;
            partHp[i] = d != null && i < d.parts().size() ? d.parts().get(i).hp() : 0;
        }
        var speed = boss.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(BREAK_SLOW);
        syncHiddenBones();
    }

    void save(CompoundTag tag) {
        long brokenBits = 0;
        for (int i = 0; i < broken.length; i++) if (broken[i]) brokenBits |= 1L << i;
        tag.putLong("Broken", brokenBits);
        CompoundTag hp = new CompoundTag();
        for (int i = 0; i < partHp.length; i++) hp.putDouble(Integer.toString(i), partHp[i]);
        tag.put("PartHp", hp);
    }

    void load(CompoundTag tag) {
        long bits = tag.getLong("Broken");
        CompoundTag hp = tag.getCompound("PartHp");
        for (int i = 0; i < broken.length; i++) {
            broken[i] = (bits & (1L << i)) != 0;
            if (hp.contains(Integer.toString(i))) partHp[i] = hp.getDouble(Integer.toString(i));
        }
        syncHiddenBones();
    }
}
