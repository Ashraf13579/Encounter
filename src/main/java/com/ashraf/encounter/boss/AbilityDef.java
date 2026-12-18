package com.ashraf.encounter.boss;

import com.ashraf.encounter.boss.ability.AbilityType;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * One ability in a phase. Which fields matter depends on {@code type}; see {@link AbilityType} and docs/BOSS_JSON.md.
 * {@code telegraph} is the warning time in ticks before the effect lands. {@code weight} is its chance to be picked.
 * {@code targets} is {@code players} (default) or {@code all} (every living thing that is not the boss or its summons).
 * {@code amount} and {@code duration} serve heal, shield and similar abilities. {@code maxUses} above 0 limits how many times
 * the ability can run in one fight (1 = once); a lost fight resets the count.
 *
 * <p>The JSON stays flat, but the codec is built from two halves joined with {@code mapPair}, because one record codec
 * cannot have more than 16 fields. New settings can simply go into the second half.
 */
public record AbilityDef(String type, int cooldown, int telegraph, int weight, double damage, double radius, double speed,
                         int count, String mob, String command, boolean atTarget, String targets,
                         ProjectileDef projectile, EffectDef effect, double amount, int duration, int maxUses) {

    private record Main(String type, int cooldown, int telegraph, int weight, double damage, double radius, double speed,
                        int count, String mob, String command, boolean atTarget, String targets) {}

    private record Rest(ProjectileDef projectile, EffectDef effect, double amount, int duration, int maxUses) {}

    private static final MapCodec<Main> MAIN = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("type").forGetter(Main::type),
            Codec.intRange(0, 6000).optionalFieldOf("cooldown", 60).forGetter(Main::cooldown),
            Codec.intRange(0, 200).optionalFieldOf("telegraph", 12).forGetter(Main::telegraph),
            Codec.intRange(1, 100).optionalFieldOf("weight", 10).forGetter(Main::weight),
            Codec.doubleRange(0, 1000).optionalFieldOf("damage", 6.0).forGetter(Main::damage),
            Codec.doubleRange(0, 64).optionalFieldOf("radius", 4.0).forGetter(Main::radius),
            Codec.doubleRange(0, 8).optionalFieldOf("speed", 1.2).forGetter(Main::speed),
            Codec.intRange(1, 32).optionalFieldOf("count", 1).forGetter(Main::count),
            Codec.STRING.optionalFieldOf("mob", "minecraft:zombie").forGetter(Main::mob),
            Codec.STRING.optionalFieldOf("command", "").forGetter(Main::command),
            Codec.BOOL.optionalFieldOf("at_target", false).forGetter(Main::atTarget),
            Codec.STRING.optionalFieldOf("targets", "players").forGetter(Main::targets)
    ).apply(i, Main::new));

    private static final MapCodec<Rest> REST = RecordCodecBuilder.mapCodec(i -> i.group(
            ProjectileDef.CODEC.optionalFieldOf("projectile", ProjectileDef.DEFAULT).forGetter(Rest::projectile),
            EffectDef.CODEC.optionalFieldOf("effect", EffectDef.DEFAULT).forGetter(Rest::effect),
            Codec.doubleRange(0, 1000).optionalFieldOf("amount", 0.25).forGetter(Rest::amount),
            Codec.intRange(1, 72000).optionalFieldOf("duration", 100).forGetter(Rest::duration),
            Codec.intRange(0, 1000).optionalFieldOf("max_uses", 0).forGetter(Rest::maxUses)
    ).apply(i, Rest::new));

    public static final Codec<AbilityDef> CODEC = Codec.mapPair(MAIN, REST).codec().xmap(
            pair -> new AbilityDef(pair.getFirst().type(), pair.getFirst().cooldown(), pair.getFirst().telegraph(), pair.getFirst().weight(),
                    pair.getFirst().damage(), pair.getFirst().radius(), pair.getFirst().speed(), pair.getFirst().count(), pair.getFirst().mob(),
                    pair.getFirst().command(), pair.getFirst().atTarget(), pair.getFirst().targets(),
                    pair.getSecond().projectile(), pair.getSecond().effect(), pair.getSecond().amount(), pair.getSecond().duration(), pair.getSecond().maxUses()),
            a -> Pair.of(new Main(a.type, a.cooldown, a.telegraph, a.weight, a.damage, a.radius, a.speed, a.count, a.mob, a.command, a.atTarget, a.targets),
                    new Rest(a.projectile, a.effect, a.amount, a.duration, a.maxUses))
    ).validate(a -> AbilityType.byName(a.type()) == null
            ? DataResult.error(() -> "unknown ability type " + a.type() + ", known: " + AbilityType.names())
            : !(a.targets().equals("players") || a.targets().equals("all"))
            ? DataResult.error(() -> "targets must be players or all")
            : DataResult.success(a));

    /** A definition with defaults, for code and tests: only the common fields. */
    public static AbilityDef basic(String type, int count, double radius, double damage) {
        return new AbilityDef(type, 0, 0, 10, damage, radius, 1.0, count, "minecraft:zombie", "", false, "players",
                ProjectileDef.DEFAULT, EffectDef.DEFAULT, 0.25, 100, 0);
    }

    public AbilityDef withCommand(String v) {
        return new AbilityDef(type, cooldown, telegraph, weight, damage, radius, speed, count, mob, v, atTarget, targets, projectile, effect, amount, duration, maxUses);
    }

    public AbilityDef withTargets(String v) {
        return new AbilityDef(type, cooldown, telegraph, weight, damage, radius, speed, count, mob, command, atTarget, v, projectile, effect, amount, duration, maxUses);
    }

    public AbilityDef withAmount(double v) {
        return new AbilityDef(type, cooldown, telegraph, weight, damage, radius, speed, count, mob, command, atTarget, targets, projectile, effect, v, duration, maxUses);
    }

    public AbilityDef withSpeed(double v) {
        return new AbilityDef(type, cooldown, telegraph, weight, damage, radius, v, count, mob, command, atTarget, targets, projectile, effect, amount, duration, maxUses);
    }

    public AbilityDef withMaxUses(int v) {
        return new AbilityDef(type, cooldown, telegraph, weight, damage, radius, speed, count, mob, command, atTarget, targets, projectile, effect, amount, duration, v);
    }
}
