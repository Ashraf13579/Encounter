package com.ashraf.encounter.boss;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * A projectile ability's shot. {@code kind} {@code custom} is our own projectile (a particle trail, optional gravity,
 * homing and explosion); {@code fireball} is the vanilla small fireball. {@code homing} 0 to 1 is how hard it turns toward
 * the nearest player. {@code explode_radius} above 0 damages players around the impact.
 */
public record ProjectileDef(String kind, String particle, int lifetime, double gravity, double homing, double explodeRadius) {
    public static final ProjectileDef DEFAULT = new ProjectileDef("custom", "minecraft:flame", 100, 0.0, 0.0, 0.0);

    public static final Codec<ProjectileDef> CODEC = RecordCodecBuilder.<ProjectileDef>create(i -> i.group(
            Codec.STRING.optionalFieldOf("kind", "custom").forGetter(ProjectileDef::kind),
            Codec.STRING.optionalFieldOf("particle", "minecraft:flame").forGetter(ProjectileDef::particle),
            Codec.intRange(1, 1200).optionalFieldOf("lifetime", 100).forGetter(ProjectileDef::lifetime),
            Codec.doubleRange(0, 1).optionalFieldOf("gravity", 0.0).forGetter(ProjectileDef::gravity),
            Codec.doubleRange(0, 1).optionalFieldOf("homing", 0.0).forGetter(ProjectileDef::homing),
            Codec.doubleRange(0, 16).optionalFieldOf("explode_radius", 0.0).forGetter(ProjectileDef::explodeRadius)
    ).apply(i, ProjectileDef::new)).validate(p -> p.kind().equals("custom") || p.kind().equals("fireball")
            ? DataResult.success(p) : DataResult.error(() -> "projectile kind must be custom or fireball"));
}
