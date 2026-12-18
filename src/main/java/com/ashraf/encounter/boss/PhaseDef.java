package com.ashraf.encounter.boss;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * One phase. It is active once the boss health is at or below {@code hpBelow} percent (the first phase uses 100).
 * {@code message} is shown to nearby players when the phase starts. {@code abilityDelay} is the ticks between abilities.
 * {@code barColor} (optional) changes the boss bar colour for this phase.
 */
public record PhaseDef(String id, double hpBelow, int abilityDelay, String message, String barColor, List<AbilityDef> abilities) {
    public static final Codec<PhaseDef> CODEC = RecordCodecBuilder.<PhaseDef>create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(PhaseDef::id),
            Codec.doubleRange(0, 100).optionalFieldOf("hp_below", 100.0).forGetter(PhaseDef::hpBelow),
            Codec.intRange(0, 6000).optionalFieldOf("ability_delay", 40).forGetter(PhaseDef::abilityDelay),
            Codec.STRING.optionalFieldOf("message", "").forGetter(PhaseDef::message),
            Codec.STRING.optionalFieldOf("bar_color", "").forGetter(PhaseDef::barColor),
            AbilityDef.CODEC.listOf().optionalFieldOf("abilities", List.of()).forGetter(PhaseDef::abilities)
    ).apply(i, PhaseDef::new)).validate(p -> p.barColor().isEmpty() || BarDef.COLORS.contains(p.barColor())
            ? DataResult.success(p) : DataResult.error(() -> "phase " + p.id() + ": bar_color must be one of " + BarDef.COLORS));
}
