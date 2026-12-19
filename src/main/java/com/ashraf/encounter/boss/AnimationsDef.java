package com.ashraf.encounter.boss;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * The boss's own clips (D33, D40): the base loops {@code idle} and {@code walk}, {@code hit} (when hurt and nothing else plays),
 * {@code death} (plays before the body goes; held on its last frame) and {@code phase_enter} (when a later phase starts, unless the
 * phase names its own). Names are the Blender rig contract's (tools/blender/README.md). A clip the model does not have is skipped.
 * {@code walk_speed} is how many blocks per second the walk clip covers at normal speed (the Blender gates print it): the walk then
 * plays faster or slower with the boss's real ground speed so the feet do not slide; 0 = always normal speed. {@code death_ticks}
 * 0 = the death clip's own length when the server knows the rig, else 20 (vanilla). {@code rig} is the server copy of the model
 * ({@code data/<ns>/encounter/rig/<path>.geo.json} and {@code .animation.json}); empty = the model id.
 * {@code run} / {@code run_speed} (0.6, D80): a third base loop for fast movement (a quadruped's trot or gallop). With {@code run_speed}
 * above 0 and the model having the clip, the boss runs once its ground speed passes halfway between {@code walk_speed} and
 * {@code run_speed} (and walks again a little below it, so it does not flicker), the run playing at ground speed / {@code run_speed}.
 * 0.7 (D94): a flyer's air loops {@code hover} (in the air, still) and {@code fly} (in the air, moving), and the transition clips
 * {@code takeoff} and {@code land} (played for {@code movement.takeoff_ticks} / {@code landing_ticks}). While the boss is in the air
 * every action clip X is replaced by {@code X_air} when the model has it (D95; for a pair, {@code <animation>_air_windup}).
 */
public record AnimationsDef(String idle, String walk, String hit, String death, String phaseEnter, double walkSpeed, int deathTicks, String rig,
                            String run, double runSpeed, String hover, String fly, String takeoff, String land) {
    public static final AnimationsDef DEFAULT = new AnimationsDef("idle", "walk", "hit", "death", "phase_enter", 0, 0, "", "run", 0,
            "hover", "fly", "takeoff", "land");

    /** The pre-0.6 shape (no run, no air clips: the defaults). */
    public AnimationsDef(String idle, String walk, String hit, String death, String phaseEnter, double walkSpeed, int deathTicks, String rig) {
        this(idle, walk, hit, death, phaseEnter, walkSpeed, deathTicks, rig, "run", 0);
    }

    /** The 0.6 shape (a run, the default air clips). */
    public AnimationsDef(String idle, String walk, String hit, String death, String phaseEnter, double walkSpeed, int deathTicks, String rig,
                         String run, double runSpeed) {
        this(idle, walk, hit, death, phaseEnter, walkSpeed, deathTicks, rig, run, runSpeed, "hover", "fly", "takeoff", "land");
    }

    /** Ground speed (blocks/s) above which the run plays, given whether it is playing now (hysteresis); infinite without a run. */
    public double runAbove(boolean running) {
        if (runSpeed <= 0) return Double.POSITIVE_INFINITY;
        double mid = (Math.max(0, walkSpeed) + runSpeed) / 2;
        return running ? mid * 0.85 : mid * 1.1;
    }

    public static final Codec<AnimationsDef> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf("idle", "idle").forGetter(AnimationsDef::idle),
            Codec.STRING.optionalFieldOf("walk", "walk").forGetter(AnimationsDef::walk),
            Codec.STRING.optionalFieldOf("hit", "hit").forGetter(AnimationsDef::hit),
            Codec.STRING.optionalFieldOf("death", "death").forGetter(AnimationsDef::death),
            Codec.STRING.optionalFieldOf("phase_enter", "phase_enter").forGetter(AnimationsDef::phaseEnter),
            Codec.doubleRange(0, 64).optionalFieldOf("walk_speed", 0.0).forGetter(AnimationsDef::walkSpeed),
            Codec.intRange(0, 600).optionalFieldOf("death_ticks", 0).forGetter(AnimationsDef::deathTicks),
            Codec.STRING.optionalFieldOf("rig", "").forGetter(AnimationsDef::rig),
            Codec.STRING.optionalFieldOf("run", "run").forGetter(AnimationsDef::run),
            Codec.doubleRange(0, 64).optionalFieldOf("run_speed", 0.0).forGetter(AnimationsDef::runSpeed),
            Codec.STRING.optionalFieldOf("hover", "hover").forGetter(AnimationsDef::hover),
            Codec.STRING.optionalFieldOf("fly", "fly").forGetter(AnimationsDef::fly),
            Codec.STRING.optionalFieldOf("takeoff", "takeoff").forGetter(AnimationsDef::takeoff),
            Codec.STRING.optionalFieldOf("land", "land").forGetter(AnimationsDef::land)
    ).apply(i, AnimationsDef::new));
}
