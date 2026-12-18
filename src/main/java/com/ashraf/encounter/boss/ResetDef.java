package com.ashraf.encounter.boss;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * When a fight counts as lost. Once the boss has a target, if no living player is within {@code radius} of its home for
 * {@code grace_ticks} (everyone dead or ran away), or the boss is dragged 1.5 x {@code radius} from home, it resets:
 * heals (if {@code heal}), goes back to phase 0, returns home and removes its own summons.
 */
public record ResetDef(double radius, int graceTicks, boolean heal) {
    public static final ResetDef DEFAULT = new ResetDef(48.0, 200, true);

    public static final Codec<ResetDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.doubleRange(4, 256).optionalFieldOf("radius", 48.0).forGetter(ResetDef::radius),
            Codec.intRange(0, 72000).optionalFieldOf("grace_ticks", 200).forGetter(ResetDef::graceTicks),
            Codec.BOOL.optionalFieldOf("heal", true).forGetter(ResetDef::heal)
    ).apply(i, ResetDef::new));
}
