package com.ashraf.encounter.boss;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * One phase. It is active once the boss health is at or below {@code hpBelow} percent (the first phase uses 100).
 * {@code message} is shown to nearby players when the phase starts. {@code abilityDelay} is the ticks between abilities.
 * {@code barColor} (optional) changes the boss bar colour for this phase. {@code onEnter} commands run as the boss when the phase starts
 * (for the first phase: when the fight starts), e.g. a sound, a title, a particle burst or a summon.
 * {@code enterAnimation} (0.4, D42): the clip played when this phase starts (empty = the boss's {@code animations.phase_enter}; the first
 * phase plays none); {@code enterInvulnerable}: ticks the boss takes no damage and starts no ability after the phase starts.
 * {@code animations} (0.5, D77): this phase's own idle, walk and hit clips ({@link PhaseAnimations}).
 */
public record PhaseDef(String id, double hpBelow, int abilityDelay, String message, String barColor, List<String> onEnter, List<AbilityDef> abilities,
                       String enterAnimation, int enterInvulnerable, PhaseAnimations animations) {

    /** The pre-0.4 constructor. */
    public PhaseDef(String id, double hpBelow, int abilityDelay, String message, String barColor, List<String> onEnter, List<AbilityDef> abilities) {
        this(id, hpBelow, abilityDelay, message, barColor, onEnter, abilities, "", 0);
    }

    /** The 0.4 constructor. */
    public PhaseDef(String id, double hpBelow, int abilityDelay, String message, String barColor, List<String> onEnter, List<AbilityDef> abilities,
                    String enterAnimation, int enterInvulnerable) {
        this(id, hpBelow, abilityDelay, message, barColor, onEnter, abilities, enterAnimation, enterInvulnerable, PhaseAnimations.NONE);
    }

    public static final Codec<PhaseDef> CODEC = RecordCodecBuilder.<PhaseDef>create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(PhaseDef::id),
            Codec.doubleRange(0, 100).optionalFieldOf("hp_below", 100.0).forGetter(PhaseDef::hpBelow),
            Codec.intRange(0, 6000).optionalFieldOf("ability_delay", 40).forGetter(PhaseDef::abilityDelay),
            Codec.STRING.optionalFieldOf("message", "").forGetter(PhaseDef::message),
            Codec.STRING.optionalFieldOf("bar_color", "").forGetter(PhaseDef::barColor),
            Codec.STRING.listOf().optionalFieldOf("on_enter", List.of()).forGetter(PhaseDef::onEnter),
            AbilityDef.CODEC.listOf().optionalFieldOf("abilities", List.of()).forGetter(PhaseDef::abilities),
            Codec.STRING.optionalFieldOf("enter_animation", "").forGetter(PhaseDef::enterAnimation),
            Codec.intRange(0, 600).optionalFieldOf("enter_invulnerable", 0).forGetter(PhaseDef::enterInvulnerable),
            PhaseAnimations.CODEC.optionalFieldOf("animations", PhaseAnimations.NONE).forGetter(PhaseDef::animations)
    ).apply(i, PhaseDef::new)).validate(p -> p.barColor().isEmpty() || BarDef.COLORS.contains(p.barColor())
            ? DataResult.success(p) : DataResult.error(() -> "phase " + p.id() + ": bar_color must be one of " + BarDef.COLORS));
}
