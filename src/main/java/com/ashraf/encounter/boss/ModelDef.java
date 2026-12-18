package com.ashraf.encounter.boss;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * How a boss looks. {@code type} is {@code "vanilla"} (a scaled humanoid with a vanilla texture, no model files needed)
 * or {@code "geckolib"} (files under {@code assets/<ns>/geo/entity/<id>.geo.json}, {@code textures/entity/<id>.png},
 * {@code animations/entity/<id>.animation.json}). {@code id} is a resource path such as {@code encounter:sample_geo}.
 */
public record ModelDef(String type, String id, float scale) {
    public static final String VANILLA = "vanilla";
    public static final String GECKOLIB = "geckolib";

    public static final ModelDef DEFAULT = new ModelDef(VANILLA, "minecraft:textures/entity/zombie/zombie.png", 1.0F);

    public static final Codec<ModelDef> CODEC = RecordCodecBuilder.<ModelDef>create(i -> i.group(
            Codec.STRING.optionalFieldOf("type", VANILLA).forGetter(ModelDef::type),
            Codec.STRING.optionalFieldOf("id", DEFAULT.id()).forGetter(ModelDef::id),
            Codec.floatRange(0.1F, 16.0F).optionalFieldOf("scale", 1.0F).forGetter(ModelDef::scale)
    ).apply(i, ModelDef::new)).validate(m ->
            m.type().equals(VANILLA) || m.type().equals(GECKOLIB)
                    ? com.mojang.serialization.DataResult.success(m)
                    : com.mojang.serialization.DataResult.error(() -> "model type must be vanilla or geckolib, not " + m.type()));
}
