package com.ashraf.encounter.boss;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * When a placed boss (see {@code /encounter place}) comes back after it dies. {@code cooldown_seconds} below 0 means never.
 * {@code real_time} counts real seconds (kept across restarts and while the server is off); otherwise game time (20 ticks = 1 s).
 * {@code min_players} within {@code radius} of the spawner and {@code time_of_day} (any, day, night) must also hold.
 */
public record RespawnDef(long cooldownSeconds, boolean realTime, int minPlayers, double radius, String timeOfDay) {
    public static final RespawnDef NEVER = new RespawnDef(-1, true, 0, 64.0, "any");
    public static final List<String> TIMES = List.of("any", "day", "night");

    public static final Codec<RespawnDef> CODEC = RecordCodecBuilder.<RespawnDef>create(i -> i.group(
            Codec.LONG.optionalFieldOf("cooldown_seconds", -1L).forGetter(RespawnDef::cooldownSeconds),
            Codec.BOOL.optionalFieldOf("real_time", true).forGetter(RespawnDef::realTime),
            Codec.intRange(0, 64).optionalFieldOf("min_players", 0).forGetter(RespawnDef::minPlayers),
            Codec.doubleRange(4, 512).optionalFieldOf("radius", 64.0).forGetter(RespawnDef::radius),
            Codec.STRING.optionalFieldOf("time_of_day", "any").forGetter(RespawnDef::timeOfDay)
    ).apply(i, RespawnDef::new)).validate(r -> TIMES.contains(r.timeOfDay())
            ? DataResult.success(r) : DataResult.error(() -> "time_of_day must be any, day or night"));

    public boolean automatic() { return cooldownSeconds >= 0; }
}
