package com.ashraf.encounter.pvp;

import com.ashraf.encounter.Encounter;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;

/**
 * Everything a player brings into a match (D154), saved on the player as NBT so it survives a logout or a crash, and given back at
 * the end: inventory, health, hunger, effects, experience, game mode and where they stood.
 */
public final class Snapshot {
    private Snapshot() {}

    public static boolean has(ServerPlayer p) {
        return !p.getData(Pvp.SNAPSHOT).isEmpty();
    }

    /** Saves the player now (replacing an older snapshot). */
    public static void save(ServerPlayer p) {
        CompoundTag t = new CompoundTag();
        t.put("Inv", p.getInventory().save(new ListTag()));
        t.putFloat("Health", p.getHealth());
        t.putInt("Food", p.getFoodData().getFoodLevel());
        t.putFloat("Saturation", p.getFoodData().getSaturationLevel());
        ListTag effects = new ListTag();
        for (MobEffectInstance e : p.getActiveEffects()) effects.add(e.save());
        t.put("Effects", effects);
        t.putInt("XpLevel", p.experienceLevel);
        t.putFloat("XpProgress", p.experienceProgress);
        t.putInt("XpTotal", p.totalExperience);
        t.putInt("Mode", p.gameMode.getGameModeForPlayer().getId());
        t.putString("Dim", p.level().dimension().location().toString());
        t.putDouble("X", p.getX());
        t.putDouble("Y", p.getY());
        t.putDouble("Z", p.getZ());
        t.putFloat("Yaw", p.getYRot());
        t.putFloat("Pitch", p.getXRot());
        t.putInt("Fire", p.getRemainingFireTicks());
        p.setData(Pvp.SNAPSHOT, t);
    }

    /** Gives the snapshot back and forgets it. False when there was none. */
    public static boolean restore(ServerPlayer p) {
        CompoundTag t = p.getData(Pvp.SNAPSHOT);
        if (t.isEmpty()) return false;
        p.setData(Pvp.SNAPSHOT, new CompoundTag());
        try {
            p.closeContainer();
            p.getInventory().clearContent();
            p.getInventory().load(t.getList("Inv", Tag.TAG_COMPOUND));
            p.inventoryMenu.broadcastChanges();
            p.setGameMode(GameType.byId(t.getInt("Mode")));
            p.removeAllEffects();
            ListTag effects = t.getList("Effects", Tag.TAG_COMPOUND);
            for (int i = 0; i < effects.size(); i++) {
                MobEffectInstance e = MobEffectInstance.load(effects.getCompound(i));
                if (e != null) p.addEffect(e);
            }
            p.setHealth(Math.max(1, Math.min(p.getMaxHealth(), t.getFloat("Health"))));
            p.getFoodData().setFoodLevel(t.getInt("Food"));
            p.getFoodData().setSaturation(t.getFloat("Saturation"));
            p.experienceLevel = t.getInt("XpLevel");
            p.experienceProgress = t.getFloat("XpProgress");
            p.totalExperience = t.getInt("XpTotal");
            p.resetSentInfo();
            p.setRemainingFireTicks(t.getInt("Fire"));
            p.fallDistance = 0;
            ServerLevel level = p.server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(t.getString("Dim"))));
            if (level == null) level = p.server.getLevel(Level.OVERWORLD);
            p.teleportTo(level, t.getDouble("X"), t.getDouble("Y"), t.getDouble("Z"), t.getFloat("Yaw"), t.getFloat("Pitch"));
        } catch (RuntimeException ex) {
            Encounter.LOG.error("Could not fully restore {} after a match", p.getGameProfile().getName(), ex);
        }
        return true;
    }

    /** Health, hunger and effects for the start of a match (D156): everyone even. */
    public static void even(ServerPlayer p) {
        p.removeAllEffects();
        p.setHealth(p.getMaxHealth());
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(5);
        p.setRemainingFireTicks(0);
        p.fallDistance = 0;
        p.setAbsorptionAmount(0);
    }
}
