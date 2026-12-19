package com.ashraf.encounter.boss;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;

/**
 * How the boss moves (D47). {@code mode} {@code walk} (default, as before) or {@code fly}: no gravity, it hovers {@code fly_height}
 * blocks above its target (above home without one), {@code fly_distance} blocks back from it, at {@code fly_speed} (blocks per tick
 * scale, like vanilla's flying speed attribute). It lands (gravity back, ground movement) during the phases in {@code land_in}, and for
 * any ability with {@code "land": true}: it comes down during the telegraph, and takes off {@code land_ticks} after the ability lands.
 * A flying boss takes no fall damage. {@code wander} (default true): it strolls about when it has no target; {@code false} keeps it
 * standing where it was placed (a king on his throne) until a fight starts (D78).
 */
public record MovementDef(String mode, double flyHeight, double flySpeed, double flyDistance, List<String> landIn, int landTicks, boolean wander) {
    public static final String WALK = "walk", FLY = "fly";
    public static final MovementDef DEFAULT = new MovementDef(WALK, 5, 0.5, 5, List.of(), 40, true);

    /** The 0.4 constructor (no {@code wander}). */
    public MovementDef(String mode, double flyHeight, double flySpeed, double flyDistance, List<String> landIn, int landTicks) {
        this(mode, flyHeight, flySpeed, flyDistance, landIn, landTicks, true);
    }

    public static final Codec<MovementDef> CODEC = RecordCodecBuilder.<MovementDef>create(i -> i.group(
            Codec.STRING.optionalFieldOf("mode", WALK).forGetter(MovementDef::mode),
            Codec.doubleRange(1, 64).optionalFieldOf("fly_height", 5.0).forGetter(MovementDef::flyHeight),
            Codec.doubleRange(0.05, 4).optionalFieldOf("fly_speed", 0.5).forGetter(MovementDef::flySpeed),
            Codec.doubleRange(0, 64).optionalFieldOf("fly_distance", 5.0).forGetter(MovementDef::flyDistance),
            Codec.STRING.listOf().optionalFieldOf("land_in", List.of()).forGetter(MovementDef::landIn),
            Codec.intRange(0, 6000).optionalFieldOf("land_ticks", 40).forGetter(MovementDef::landTicks),
            Codec.BOOL.optionalFieldOf("wander", true).forGetter(MovementDef::wander)
    ).apply(i, MovementDef::new)).validate(m -> m.mode().equals(WALK) || m.mode().equals(FLY)
            ? DataResult.success(m) : DataResult.error(() -> "movement mode must be walk or fly, not " + m.mode()));

    public boolean flies() { return FLY.equals(mode); }
}
