package com.ashraf.encounter.boss;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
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
 */
public record BossDefinition(String name, double health, double armor, double speed, double attackDamage,
                             double followRange, double bodyMultiplier, boolean bodyHittable, ModelDef model, BarDef bar, List<PartDef> parts,
                             ResetDef reset, RespawnDef respawn, LootDef loot, ScalingDef scaling, List<PhaseDef> phases) {

    // NOTE: this record codec now has 16 fields, DFU's limit. The next top-level field needs the mapPair split used by AbilityDef.

    /** Hitbox slots per boss: the entity reserves this many part ids when it is created, on both sides. */
    public static final int MAX_PARTS = 12;

    public static final Codec<BossDefinition> CODEC = RecordCodecBuilder.<BossDefinition>create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(BossDefinition::name),
            Codec.doubleRange(1, 1_000_000).fieldOf("health").forGetter(BossDefinition::health),
            Codec.doubleRange(0, 30).optionalFieldOf("armor", 0.0).forGetter(BossDefinition::armor),
            Codec.doubleRange(0.05, 1.5).optionalFieldOf("speed", 0.28).forGetter(BossDefinition::speed),
            Codec.doubleRange(0, 1000).optionalFieldOf("attack_damage", 8.0).forGetter(BossDefinition::attackDamage),
            Codec.doubleRange(8, 128).optionalFieldOf("follow_range", 40.0).forGetter(BossDefinition::followRange),
            Codec.doubleRange(0, 100).optionalFieldOf("body_multiplier", 1.0).forGetter(BossDefinition::bodyMultiplier),
            Codec.BOOL.optionalFieldOf("body_hittable", true).forGetter(BossDefinition::bodyHittable),
            ModelDef.CODEC.optionalFieldOf("model", ModelDef.DEFAULT).forGetter(BossDefinition::model),
            BarDef.CODEC.optionalFieldOf("bar", BarDef.DEFAULT).forGetter(BossDefinition::bar),
            PartDef.CODEC.listOf().optionalFieldOf("parts", List.of()).forGetter(BossDefinition::parts),
            ResetDef.CODEC.optionalFieldOf("reset", ResetDef.DEFAULT).forGetter(BossDefinition::reset),
            RespawnDef.CODEC.optionalFieldOf("respawn", RespawnDef.NEVER).forGetter(BossDefinition::respawn),
            LootDef.CODEC.optionalFieldOf("loot", LootDef.NONE).forGetter(BossDefinition::loot),
            ScalingDef.CODEC.optionalFieldOf("scaling", ScalingDef.DEFAULT).forGetter(BossDefinition::scaling),
            PhaseDef.CODEC.listOf().fieldOf("phases").forGetter(BossDefinition::phases)
    ).apply(i, BossDefinition::new)).validate(BossDefinition::check);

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
                if (!phaseIds.contains(ph)) return DataResult.error(() -> "part " + p.id() + " is exposed_in unknown phase " + ph);
        }
        return DataResult.success(d);
    }

    public List<Double> thresholds() {
        return phases.stream().map(PhaseDef::hpBelow).toList();
    }
}
