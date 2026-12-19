package com.ashraf.encounter.boss.climb;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Climbing on the boss (D31, D44). {@code points}: the grips (at most {@link #MAX_GRIPS}). Stamina is in points: {@code stamina} the
 * full bar, {@code drain} points per second while holding, times {@code shake_drain} while the boss shakes ({@code shake_off}
 * telegraph), {@code regen} points per second back while standing on the ground, and a grab needs at least {@code min_grab}.
 * {@code reach}: how close (blocks, from the player's chest) a grip must be to grab it (default 2.5, D104); {@code hop}: the longest hop between grips.
 * {@code hang}: how far below the grip the climber's feet hang. {@code safe_fall}: true = a climber who lets go, falls or is thrown
 * takes no fall damage on that fall.
 */
public record ClimbDef(List<GripDef> points, double stamina, double drain, double shakeDrain, double regen, double minGrab,
                       double reach, double hop, double hang, boolean safeFall) {
    public static final int MAX_GRIPS = 16;
    public static final ClimbDef NONE = new ClimbDef(List.of(), 100, 10, 4, 25, 20, 2.5, 4.0, 1.5, false);

    public static final Codec<ClimbDef> CODEC = RecordCodecBuilder.<ClimbDef>create(i -> i.group(
            GripDef.CODEC.listOf().optionalFieldOf("points", List.of()).forGetter(ClimbDef::points),
            Codec.doubleRange(1, 10000).optionalFieldOf("stamina", 100.0).forGetter(ClimbDef::stamina),
            Codec.doubleRange(0, 10000).optionalFieldOf("drain", 10.0).forGetter(ClimbDef::drain),
            Codec.doubleRange(1, 100).optionalFieldOf("shake_drain", 4.0).forGetter(ClimbDef::shakeDrain),
            Codec.doubleRange(0, 10000).optionalFieldOf("regen", 25.0).forGetter(ClimbDef::regen),
            Codec.doubleRange(0, 10000).optionalFieldOf("min_grab", 20.0).forGetter(ClimbDef::minGrab),
            Codec.doubleRange(0.5, 6).optionalFieldOf("reach", 2.5).forGetter(ClimbDef::reach),
            Codec.doubleRange(0.5, 16).optionalFieldOf("hop", 4.0).forGetter(ClimbDef::hop),
            Codec.doubleRange(0, 3).optionalFieldOf("hang", 1.5).forGetter(ClimbDef::hang),
            Codec.BOOL.optionalFieldOf("safe_fall", false).forGetter(ClimbDef::safeFall)
    ).apply(i, ClimbDef::new)).validate(ClimbDef::check);

    private static DataResult<ClimbDef> check(ClimbDef c) {
        if (c.points().size() > MAX_GRIPS) return DataResult.error(() -> "a boss can have at most " + MAX_GRIPS + " climb points");
        Set<String> seen = new HashSet<>();
        for (GripDef g : c.points()) if (!seen.add(g.id())) return DataResult.error(() -> "two climb points share the id " + g.id());
        if (c.minGrab() > c.stamina()) return DataResult.error(() -> "climb min_grab is above the full stamina");
        return DataResult.success(c);
    }

    public boolean any() { return !points.isEmpty(); }
}
