package com.ashraf.encounter.boss;

import com.ashraf.encounter.boss.climb.ClimbDef;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A boss as map makers write it: {@code data/<ns>/encounter/boss/<name>.json}.
 * {@code body_hittable} false makes the main body box invisible to crosshairs and arrows, so only the hitbox parts can be aimed at
 * (needed when weak points sit inside the body: the body box is bigger and would always be hit first). Area damage, commands and
 * explosions still hurt the boss.
 *
 * <p>0.4 (D40 to D47): {@code animations} (the boss's own clips), {@code body} (collision box), {@code movement} (walk or fly) and
 * {@code climb} (grips and stamina). The JSON stays flat; the codec is two halves joined with {@code Codec.mapPair} (DFU allows 16
 * fields per record codec), the same way {@link AbilityDef} does it, so every older boss file still loads.
 * 0.5 (D77): {@code on_reset} commands run as the boss, at its home, after a lost fight has put it back (put out the braziers that
 * the first phase's {@code on_enter} lit, remove a speed boost a later phase gave). {@code on_death} (D100) commands run as the boss,
 * at its home, the moment it dies (put the braziers out after a kill too; {@code execute at @s} reaches where it fell).
 */
public record BossDefinition(String name, double health, double armor, double speed, double attackDamage,
                             double followRange, double bodyMultiplier, boolean bodyHittable, ModelDef model, BarDef bar, List<PartDef> parts,
                             ResetDef reset, RespawnDef respawn, LootDef loot, ScalingDef scaling, List<PhaseDef> phases,
                             AnimationsDef animations, BodyDef body, MovementDef movement, ClimbDef climb, List<String> onReset,
                             List<String> onDeath) {

    /** The 16 fields up to 0.3, unchanged. */
    private record Main(String name, double health, double armor, double speed, double attackDamage,
                        double followRange, double bodyMultiplier, boolean bodyHittable, ModelDef model, BarDef bar, List<PartDef> parts,
                        ResetDef reset, RespawnDef respawn, LootDef loot, ScalingDef scaling, List<PhaseDef> phases) {}

    /** 0.4 and later: new top-level fields go here. */
    private record Tech(AnimationsDef animations, BodyDef body, MovementDef movement, ClimbDef climb, List<String> onReset,
                        List<String> onDeath) {}

    /** The pre-0.4 constructor, for code and tests: every 0.4 field at its default. */
    public BossDefinition(String name, double health, double armor, double speed, double attackDamage,
                          double followRange, double bodyMultiplier, boolean bodyHittable, ModelDef model, BarDef bar, List<PartDef> parts,
                          ResetDef reset, RespawnDef respawn, LootDef loot, ScalingDef scaling, List<PhaseDef> phases) {
        this(name, health, armor, speed, attackDamage, followRange, bodyMultiplier, bodyHittable, model, bar, parts, reset, respawn, loot, scaling, phases,
                AnimationsDef.DEFAULT, BodyDef.DEFAULT, MovementDef.DEFAULT, ClimbDef.NONE, List.of(), List.of());
    }

    /** The 0.4 constructor (no {@code on_reset}). */
    public BossDefinition(String name, double health, double armor, double speed, double attackDamage,
                          double followRange, double bodyMultiplier, boolean bodyHittable, ModelDef model, BarDef bar, List<PartDef> parts,
                          ResetDef reset, RespawnDef respawn, LootDef loot, ScalingDef scaling, List<PhaseDef> phases,
                          AnimationsDef animations, BodyDef body, MovementDef movement, ClimbDef climb) {
        this(name, health, armor, speed, attackDamage, followRange, bodyMultiplier, bodyHittable, model, bar, parts, reset, respawn, loot, scaling, phases,
                animations, body, movement, climb, List.of(), List.of());
    }

    /** The 0.5 constructor (no {@code on_death}). */
    public BossDefinition(String name, double health, double armor, double speed, double attackDamage,
                          double followRange, double bodyMultiplier, boolean bodyHittable, ModelDef model, BarDef bar, List<PartDef> parts,
                          ResetDef reset, RespawnDef respawn, LootDef loot, ScalingDef scaling, List<PhaseDef> phases,
                          AnimationsDef animations, BodyDef body, MovementDef movement, ClimbDef climb, List<String> onReset) {
        this(name, health, armor, speed, attackDamage, followRange, bodyMultiplier, bodyHittable, model, bar, parts, reset, respawn, loot, scaling, phases,
                animations, body, movement, climb, onReset, List.of());
    }

    /** Hitbox slots per boss: the entity reserves this many part ids when it is created, on both sides. */
    public static final int MAX_PARTS = 12;

    private static final MapCodec<Main> MAIN = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(Main::name),
            Codec.doubleRange(1, 1_000_000).fieldOf("health").forGetter(Main::health),
            Codec.doubleRange(0, 30).optionalFieldOf("armor", 0.0).forGetter(Main::armor),
            Codec.doubleRange(0.05, 1.5).optionalFieldOf("speed", 0.28).forGetter(Main::speed),
            Codec.doubleRange(0, 1000).optionalFieldOf("attack_damage", 8.0).forGetter(Main::attackDamage),
            Codec.doubleRange(8, 128).optionalFieldOf("follow_range", 40.0).forGetter(Main::followRange),
            Codec.doubleRange(0, 100).optionalFieldOf("body_multiplier", 1.0).forGetter(Main::bodyMultiplier),
            Codec.BOOL.optionalFieldOf("body_hittable", true).forGetter(Main::bodyHittable),
            ModelDef.CODEC.optionalFieldOf("model", ModelDef.DEFAULT).forGetter(Main::model),
            BarDef.CODEC.optionalFieldOf("bar", BarDef.DEFAULT).forGetter(Main::bar),
            PartDef.CODEC.listOf().optionalFieldOf("parts", List.of()).forGetter(Main::parts),
            ResetDef.CODEC.optionalFieldOf("reset", ResetDef.DEFAULT).forGetter(Main::reset),
            RespawnDef.CODEC.optionalFieldOf("respawn", RespawnDef.NEVER).forGetter(Main::respawn),
            LootDef.CODEC.optionalFieldOf("loot", LootDef.NONE).forGetter(Main::loot),
            ScalingDef.CODEC.optionalFieldOf("scaling", ScalingDef.DEFAULT).forGetter(Main::scaling),
            PhaseDef.CODEC.listOf().fieldOf("phases").forGetter(Main::phases)
    ).apply(i, Main::new));

    private static final MapCodec<Tech> TECH = RecordCodecBuilder.mapCodec(i -> i.group(
            AnimationsDef.CODEC.optionalFieldOf("animations", AnimationsDef.DEFAULT).forGetter(Tech::animations),
            BodyDef.CODEC.optionalFieldOf("body", BodyDef.DEFAULT).forGetter(Tech::body),
            MovementDef.CODEC.optionalFieldOf("movement", MovementDef.DEFAULT).forGetter(Tech::movement),
            ClimbDef.CODEC.optionalFieldOf("climb", ClimbDef.NONE).forGetter(Tech::climb),
            Codec.STRING.listOf().optionalFieldOf("on_reset", List.of()).forGetter(Tech::onReset),
            Codec.STRING.listOf().optionalFieldOf("on_death", List.of()).forGetter(Tech::onDeath)
    ).apply(i, Tech::new));

    public static final Codec<BossDefinition> CODEC = Codec.mapPair(MAIN, TECH).codec().xmap(
            p -> {
                Main m = p.getFirst();
                Tech t = p.getSecond();
                return new BossDefinition(m.name, m.health, m.armor, m.speed, m.attackDamage, m.followRange, m.bodyMultiplier, m.bodyHittable,
                        m.model, m.bar, m.parts, m.reset, m.respawn, m.loot, m.scaling, m.phases, t.animations, t.body, t.movement, t.climb, t.onReset, t.onDeath);
            },
            d -> Pair.of(new Main(d.name, d.health, d.armor, d.speed, d.attackDamage, d.followRange, d.bodyMultiplier, d.bodyHittable,
                    d.model, d.bar, d.parts, d.reset, d.respawn, d.loot, d.scaling, d.phases), new Tech(d.animations, d.body, d.movement, d.climb, d.onReset, d.onDeath))
    ).validate(BossDefinition::check);

    private static DataResult<BossDefinition> check(BossDefinition d) {
        if (d.phases().isEmpty()) return DataResult.error(() -> "a boss needs at least one phase");
        if (d.phases().get(0).hpBelow() < 100.0) return DataResult.error(() -> "the first phase must have hp_below 100");
        for (int i = 1; i < d.phases().size(); i++) {
            if (d.phases().get(i).hpBelow() >= d.phases().get(i - 1).hpBelow())
                return DataResult.error(() -> "phases must have falling hp_below values, got "
                        + d.phases().stream().map(p -> String.valueOf(p.hpBelow())).collect(Collectors.joining(", ")));
        }
        if (d.parts().size() > MAX_PARTS) return DataResult.error(() -> "a boss can have at most " + MAX_PARTS + " parts");
        Set<String> phaseIds = d.phases().stream().map(PhaseDef::id).collect(Collectors.toSet());
        Set<String> seen = new HashSet<>();
        for (PartDef p : d.parts()) {
            if (!seen.add(p.id())) return DataResult.error(() -> "two parts share the id " + p.id());
            for (String ph : p.exposedIn())
                if (!phaseIds.contains(ph) && !ph.equals(PartDef.GROUNDED) && !ph.equals(PartDef.AIRBORNE))
                    return DataResult.error(() -> "part " + p.id() + " is exposed_in unknown phase " + ph + " (or " + PartDef.GROUNDED + ", " + PartDef.AIRBORNE + ")");
            if (p.climbOnly() && !d.climb().any())
                return DataResult.error(() -> "part " + p.id() + " is climb_only but the boss has no climb points");
        }
        for (String ph : d.movement().landIn())
            if (!phaseIds.contains(ph)) return DataResult.error(() -> "movement land_in names unknown phase " + ph);
        return DataResult.success(d);
    }

    /** The server rig id: {@code animations.rig}, else the model id. */
    public String rigId() {
        return animations.rig().isEmpty() ? model.id() : animations.rig();
    }

    /** True when any part or grip follows a bone, so the server must pose the rig every tick and send the result to clients. */
    public boolean usesBones() {
        for (PartDef p : parts) if (!p.bone().isEmpty()) return true;
        for (var g : climb.points()) if (!g.bone().isEmpty()) return true;
        return false;
    }

    public List<Double> thresholds() {
        return phases.stream().map(PhaseDef::hpBelow).toList();
    }
}
