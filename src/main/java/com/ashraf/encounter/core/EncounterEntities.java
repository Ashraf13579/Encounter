package com.ashraf.encounter.core;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossProjectile;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Entity types. One generic boss entity; what it is comes from its JSON definition. */
public final class EncounterEntities {
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, Encounter.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<BossEntity>> BOSS = ENTITIES.register("boss",
            () -> EntityType.Builder.of(BossEntity::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.95F)
                    .clientTrackingRange(10)
                    .build("boss"));

    public static final DeferredHolder<EntityType<?>, EntityType<BossProjectile>> PROJECTILE = ENTITIES.register("boss_projectile",
            () -> EntityType.Builder.<BossProjectile>of(BossProjectile::new, MobCategory.MISC)
                    .sized(0.4F, 0.4F)
                    .clientTrackingRange(8)
                    .updateInterval(2)
                    .build("boss_projectile"));

    private EncounterEntities() {}

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener(EncounterEntities::attributes);
    }

    private static void attributes(EntityAttributeCreationEvent event) {
        event.put(BOSS.get(), BossEntity.createAttributes().build());
    }
}
