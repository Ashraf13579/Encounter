package com.ashraf.encounter.core;

import com.ashraf.encounter.Encounter;
import java.lang.reflect.Field;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.neoforged.fml.util.ObfuscationReflectionHelper;

/**
 * Raises vanilla's max-health cap. Vanilla clamps the max-health attribute to 1024, so a boss file with health 1200 got 1024, and party
 * scaling (D8) did nothing once a boss's health times the multiplier passed 1024 (found by the two-player King fight, C85). The boss
 * file allows up to {@link #MAX}; this lifts the attribute's ceiling to match, once, at mod construction, on both sides (the client's
 * copy of the attribute clamps too). Other mods (AttributeFix and similar) do the same; if one already raised it higher, it is kept.
 */
public final class HealthCap {
    private HealthCap() {}

    /** The boss file's own limit on {@code health} ({@code BossDefinition}). */
    public static final double MAX = 1_000_000;

    public static void raise() {
        if (!(Attributes.MAX_HEALTH.value() instanceof RangedAttribute a) || a.getMaxValue() >= MAX) return;
        try {
            Field f = ObfuscationReflectionHelper.findField(RangedAttribute.class, "maxValue");
            f.setDouble(a, MAX);
            Encounter.LOG.info("Max health cap raised from 1024 to {} for bosses", MAX);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Encounter.LOG.warn("Could not raise the max health cap; bosses above 1024 health are capped at 1024", e);
        }
    }
}
