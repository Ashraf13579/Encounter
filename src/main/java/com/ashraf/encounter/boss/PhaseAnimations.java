package com.ashraf.encounter.boss;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * A phase's own base clips (0.5, D77): {@code idle}, {@code walk} and {@code hit} replace the boss's {@code animations} ones while the
 * phase lasts (empty = the boss's). The Hollow King keeps his chest open through his last phase with {@code idle_hollow} and friends.
 */
public record PhaseAnimations(String idle, String walk, String hit) {
    public static final PhaseAnimations NONE = new PhaseAnimations("", "", "");

    public static final Codec<PhaseAnimations> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("idle", "").forGetter(PhaseAnimations::idle),
            Codec.STRING.optionalFieldOf("walk", "").forGetter(PhaseAnimations::walk),
            Codec.STRING.optionalFieldOf("hit", "").forGetter(PhaseAnimations::hit)
    ).apply(i, PhaseAnimations::new));

    /** {@code own} unless empty, else {@code fallback}. */
    public static String or(String own, String fallback) {
        return own.isEmpty() ? fallback : own;
    }
}
