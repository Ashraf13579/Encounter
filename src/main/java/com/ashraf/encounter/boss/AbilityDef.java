package com.ashraf.encounter.boss;

import com.ashraf.encounter.boss.ability.AbilityType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * One ability in a phase. Which fields matter depends on {@code type}; see {@link AbilityType} and docs/BOSS_JSON.md.
 * {@code telegraph} is the warning time in ticks before the effect lands. {@code weight} is its chance to be picked.
 * {@code targets} is {@code players} (default) or {@code all} (every living thing that is not the boss or its summons).
 * {@code amount} and {@code duration} serve heal, shield and similar abilities.
 * (The codec is at DFU's 16-field limit: new settings go into a nested object like {@code projectile} or {@code effect}.)
 */
public record AbilityDef(String type, int cooldown, int telegraph, int weight, double damage, double radius, double speed,
                         int count, String mob, String command, boolean atTarget, String targets,
                         ProjectileDef projectile, EffectDef effect, double amount, int duration) {

    public static final Codec<AbilityDef> CODEC = RecordCodecBuilder.<AbilityDef>create(i -> i.group(
            Codec.STRING.fieldOf("type").forGetter(AbilityDef::type),
            Codec.intRange(0, 6000).optionalFieldOf("cooldown", 60).forGetter(AbilityDef::cooldown),
            Codec.intRange(0, 200).optionalFieldOf("telegraph", 12).forGetter(AbilityDef::telegraph),
            Codec.intRange(1, 100).optionalFieldOf("weight", 10).forGetter(AbilityDef::weight),
            Codec.doubleRange(0, 1000).optionalFieldOf("damage", 6.0).forGetter(AbilityDef::damage),
            Codec.doubleRange(0, 64).optionalFieldOf("radius", 4.0).forGetter(AbilityDef::radius),
            Codec.doubleRange(0, 8).optionalFieldOf("speed", 1.2).forGetter(AbilityDef::speed),
            Codec.intRange(1, 32).optionalFieldOf("count", 1).forGetter(AbilityDef::count),
            Codec.STRING.optionalFieldOf("mob", "minecraft:zombie").forGetter(AbilityDef::mob),
            Codec.STRING.optionalFieldOf("command", "").forGetter(AbilityDef::command),
            Codec.BOOL.optionalFieldOf("at_target", false).forGetter(AbilityDef::atTarget),
            Codec.STRING.optionalFieldOf("targets", "players").forGetter(AbilityDef::targets),
            ProjectileDef.CODEC.optionalFieldOf("projectile", ProjectileDef.DEFAULT).forGetter(AbilityDef::projectile),
            EffectDef.CODEC.optionalFieldOf("effect", EffectDef.DEFAULT).forGetter(AbilityDef::effect),
            Codec.doubleRange(0, 1000).optionalFieldOf("amount", 0.25).forGetter(AbilityDef::amount),
            Codec.intRange(1, 72000).optionalFieldOf("duration", 100).forGetter(AbilityDef::duration)
    ).apply(i, AbilityDef::new)).validate(a -> AbilityType.byName(a.type()) == null
            ? DataResult.error(() -> "unknown ability type " + a.type() + ", known: " + AbilityType.names())
            : !(a.targets().equals("players") || a.targets().equals("all"))
            ? DataResult.error(() -> "targets must be players or all")
            : DataResult.success(a));

    /** A definition with defaults, for code and tests: only the common fields. */
    public static AbilityDef basic(String type, int count, double radius, double damage) {
        return new AbilityDef(type, 0, 0, 10, damage, radius, 1.0, count, "minecraft:zombie", "", false, "players",
                ProjectileDef.DEFAULT, EffectDef.DEFAULT, 0.25, 100);
    }

    public AbilityDef withCommand(String command) {
        return new AbilityDef(type, cooldown, telegraph, weight, damage, radius, speed, count, mob, command, atTarget, targets,
                projectile, effect, amount, duration);
    }

    public AbilityDef withTargets(String targets) {
        return new AbilityDef(type, cooldown, telegraph, weight, damage, radius, speed, count, mob, command, atTarget, targets,
                projectile, effect, amount, duration);
    }

    public AbilityDef withAmount(double amount) {
        return new AbilityDef(type, cooldown, telegraph, weight, damage, radius, speed, count, mob, command, atTarget, targets,
                projectile, effect, amount, duration);
    }

    public AbilityDef withSpeed(double speed) {
        return new AbilityDef(type, cooldown, telegraph, weight, damage, radius, speed, count, mob, command, atTarget, targets,
                projectile, effect, amount, duration);
    }
}
