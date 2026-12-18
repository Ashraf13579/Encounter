package com.ashraf.encounter.boss;

import java.util.UUID;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.entity.PartEntity;

/** Who counts as on the boss's side: itself, its hitbox parts, other bosses and everything it summoned. */
public final class Allies {
    public static final String OWNER_TAG = "encounter_owner";

    private Allies() {}

    /** Marks an entity as summoned by this boss. */
    public static void markMinion(BossEntity boss, Entity minion) {
        minion.getPersistentData().putUUID(OWNER_TAG, boss.getUUID());
    }

    public static boolean isMinionOf(BossEntity boss, Entity e) {
        return e.getPersistentData().hasUUID(OWNER_TAG) && e.getPersistentData().getUUID(OWNER_TAG).equals(boss.getUUID());
    }

    public static boolean isFriendly(BossEntity boss, Entity e) {
        if (e == boss || e instanceof BossEntity) return true;
        if (e instanceof PartEntity<?> part) return part.getParent() instanceof BossEntity;
        if (isMinionOf(boss, e)) return true;
        // a minion of another boss is also on the bosses' side
        if (e.getPersistentData().hasUUID(OWNER_TAG)) {
            UUID owner = e.getPersistentData().getUUID(OWNER_TAG);
            return boss.level() instanceof net.minecraft.server.level.ServerLevel sl && sl.getEntity(owner) instanceof BossEntity;
        }
        return false;
    }
}
