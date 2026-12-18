package com.ashraf.encounter.boss;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * How a boss grows with the number of players (D8). Counted when the fight starts (living players within {@code reset.radius} of
 * the boss's home) and locked until the fight ends. {@code health_per_player} 0.5 = +50 % max health for every player after the
 * first; {@code damage_per_player} the same for all the boss's damage (melee and abilities); {@code max_players} caps the count.
 */
public record ScalingDef(double healthPerPlayer, double damagePerPlayer, int maxPlayers) {
    public static final ScalingDef DEFAULT = new ScalingDef(0.5, 0.0, 6);

    public static final Codec<ScalingDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.doubleRange(0, 10).optionalFieldOf("health_per_player", 0.5).forGetter(ScalingDef::healthPerPlayer),
            Codec.doubleRange(0, 10).optionalFieldOf("damage_per_player", 0.0).forGetter(ScalingDef::damagePerPlayer),
            Codec.intRange(1, 64).optionalFieldOf("max_players", 6).forGetter(ScalingDef::maxPlayers)
    ).apply(i, ScalingDef::new));

    /** Pure: the multiplier for {@code players} (at least 1 counts as 1, capped at {@code maxPlayers}). */
    public static double multiplier(double perPlayer, int players, int maxPlayers) {
        int n = Math.max(1, Math.min(players, maxPlayers));
        return 1.0 + perPlayer * (n - 1);
    }
}
