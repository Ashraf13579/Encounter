package com.ashraf.encounter.pvp;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * An arena (D150, D151): {@code data/<ns>/encounter/pvp/arena/<path>.json}, a place in one dimension with a shape, spawn points per
 * team and an optional boss point. Limits D162.
 */
public record ArenaDef(String name, ResourceLocation dimension, Shape shape, List<Spawn> spawns, Optional<List<Double>> boss,
                       List<ResourceLocation> modes) {

    private static final Codec<List<Double>> XYZ = Codec.DOUBLE.listOf()
            .validate(l -> l.size() == 3 ? DataResult.success(l) : DataResult.error(() -> "a position is [x, y, z]"));

    /** {@code dome} (center, radius) or {@code box} (min, max). */
    public record Shape(String type, Optional<List<Double>> center, double radius, Optional<List<Double>> min, Optional<List<Double>> max) {
        public static final Codec<Shape> CODEC = RecordCodecBuilder.<Shape>create(i -> i.group(
                Codec.STRING.fieldOf("type").forGetter(Shape::type),
                XYZ.optionalFieldOf("center").forGetter(Shape::center),
                Codec.doubleRange(4, 128).optionalFieldOf("radius", 16.0).forGetter(Shape::radius),
                XYZ.optionalFieldOf("min").forGetter(Shape::min),
                XYZ.optionalFieldOf("max").forGetter(Shape::max)
        ).apply(i, Shape::new)).validate(Shape::check);

        private static DataResult<Shape> check(Shape s) {
            if (s.type().equals("dome")) return s.center().isPresent() ? DataResult.success(s) : DataResult.error(() -> "a dome needs a center");
            if (!s.type().equals("box")) return DataResult.error(() -> "shape type must be dome or box, not " + s.type());
            if (s.min().isEmpty() || s.max().isEmpty()) return DataResult.error(() -> "a box needs min and max");
            for (int k = 0; k < 3; k++) {
                double d = Math.abs(s.max().get().get(k) - s.min().get().get(k));
                if (d < 4 || d > 256) return DataResult.error(() -> "a box is 4 to 256 blocks on each side");
            }
            return DataResult.success(s);
        }

        public Bounds bounds() {
            if (type.equals("dome")) {
                List<Double> c = center.orElseThrow();
                return Bounds.dome(c.get(0), c.get(1), c.get(2), radius);
            }
            List<Double> a = min.orElseThrow(), b = max.orElseThrow();
            return Bounds.box(a.get(0), a.get(1), a.get(2), b.get(0), b.get(1), b.get(2));
        }
    }

    /** A spawn point of team 0 or 1; without {@code yaw} the player faces the arena's centre. */
    public record Spawn(int team, List<Double> pos, Optional<Float> yaw) {
        public static final Codec<Spawn> CODEC = RecordCodecBuilder.<Spawn>create(i -> i.group(
                Codec.intRange(0, MatchState.TEAMS - 1).fieldOf("team").forGetter(Spawn::team),
                XYZ.fieldOf("pos").forGetter(Spawn::pos),
                Codec.FLOAT.optionalFieldOf("yaw").forGetter(Spawn::yaw)
        ).apply(i, Spawn::new));
    }

    public static final Codec<ArenaDef> CODEC = RecordCodecBuilder.<ArenaDef>create(i -> i.group(
            Codec.STRING.fieldOf("name").forGetter(ArenaDef::name),
            ResourceLocation.CODEC.optionalFieldOf("dimension", ResourceLocation.withDefaultNamespace("overworld")).forGetter(ArenaDef::dimension),
            Shape.CODEC.fieldOf("shape").forGetter(ArenaDef::shape),
            Spawn.CODEC.listOf().fieldOf("spawns").forGetter(ArenaDef::spawns),
            XYZ.optionalFieldOf("boss").forGetter(ArenaDef::boss),
            ResourceLocation.CODEC.listOf().optionalFieldOf("modes", List.of()).forGetter(ArenaDef::modes)
    ).apply(i, ArenaDef::new)).validate(ArenaDef::check);

    private static DataResult<ArenaDef> check(ArenaDef a) {
        if (a.name().isBlank() || a.name().length() > 48) return DataResult.error(() -> "name must be 1 to 48 characters");
        if (a.spawns().size() > 32) return DataResult.error(() -> "at most 32 spawn points");
        for (int t = 0; t < MatchState.TEAMS; t++) {
            int team = t;
            if (a.spawns().stream().noneMatch(s -> s.team() == team)) return DataResult.error(() -> "team " + team + " has no spawn point");
        }
        Bounds b = a.shape().bounds();
        for (Spawn s : a.spawns()) {
            if (!b.contains(s.pos().get(0), s.pos().get(1), s.pos().get(2), 0))
                return DataResult.error(() -> "spawn " + s.pos() + " is outside the arena");
        }
        if (a.boss().isPresent() && !b.contains(a.boss().get().get(0), a.boss().get().get(1), a.boss().get().get(2), 0))
            return DataResult.error(() -> "the boss point is outside the arena");
        return DataResult.success(a);
    }

    /** Hosts this mode: listed, or (no list) any mode. */
    public boolean hosts(ResourceLocation mode) { return modes.isEmpty() || modes.contains(mode); }
}
