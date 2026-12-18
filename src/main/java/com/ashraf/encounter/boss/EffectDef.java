package com.ashraf.encounter.boss;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/** A potion effect for the {@code effect} ability, e.g. {@code {"id": "minecraft:slowness", "duration": 100, "amplifier": 1}}. */
public record EffectDef(String id, int duration, int amplifier) {
    public static final EffectDef DEFAULT = new EffectDef("minecraft:slowness", 100, 0);

    public static final Codec<EffectDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("id", "minecraft:slowness").forGetter(EffectDef::id),
            Codec.intRange(1, 72000).optionalFieldOf("duration", 100).forGetter(EffectDef::duration),
            Codec.intRange(0, 255).optionalFieldOf("amplifier", 0).forGetter(EffectDef::amplifier)
    ).apply(i, EffectDef::new));
}
