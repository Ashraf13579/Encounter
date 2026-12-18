package com.ashraf.encounter.boss;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * The boss's own collision box (D43), in world blocks: {@code width} and {@code height}. 0 (the default) keeps the old box, the
 * entity's 0.6 x 1.95 times the model scale. A 4.9-block knight needs a 4.9-block box, or it walks into gaps it does not fit and its
 * body hits land at its knees. Like part sizes, these are final sizes: they do not grow with {@code model.scale}.
 */
public record BodyDef(float width, float height) {
    public static final BodyDef DEFAULT = new BodyDef(0, 0);

    public static final Codec<BodyDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.floatRange(0, 16).optionalFieldOf("width", 0F).forGetter(BodyDef::width),
            Codec.floatRange(0, 32).optionalFieldOf("height", 0F).forGetter(BodyDef::height)
    ).apply(i, BodyDef::new));

    public boolean set() { return width > 0.05F && height > 0.05F; }
}
