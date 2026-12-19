package com.ashraf.encounter.boss;

import com.ashraf.encounter.boss.anim.AnimClock;
import com.ashraf.encounter.boss.anim.Rig;
import com.ashraf.encounter.boss.anim.RigPose;
import com.ashraf.encounter.boss.anim.RigRegistry;
import com.ashraf.encounter.boss.climb.ClimbDef;
import com.ashraf.encounter.boss.climb.GripDef;
import java.util.List;
import net.minecraft.resources.ResourceLocation;

/**
 * Server side of the fight-driven animations (D33, D40) and the bone poses (D32, D41) of one boss. The server decides what plays
 * ({@link AnimClock}); the entity syncs the action as a string and every client's GeckoLib plays it. Each tick, when the boss has
 * parts or grips on bones, the same clock poses the server's copy of the rig ({@link RigRegistry}) and gives every part and grip its
 * place in the boss's frame; {@link BossNet} sends those places to the clients, so aiming and climbing use the server's numbers.
 */
public final class BossAnimator {
    private final BossEntity boss;
    private final AnimClock clock = new AnimClock();
    private long lastHit = -1000;

    /** Part centres and grips in the boss's frame (blocks, before the body turn); null when the boss has none on bones / no grips. */
    private float[] partLocal;
    private float[] gripLocal;

    BossAnimator(BossEntity boss) {
        this.boss = boss;
    }

    public AnimClock clock() { return clock; }
    public float[] partLocal() { return partLocal; }
    public float[] gripLocal() { return gripLocal; }

    public Rig rig() {
        BossDefinition d = boss.definition();
        return d == null ? null : RigRegistry.forBoss(d).orElse(null);
    }

    private long now() { return boss.level().getGameTime(); }

    private double clipSeconds(String clip) {
        Rig r = rig();
        Rig.Clip c = r == null ? null : r.clip(clip);
        return c == null ? 0 : c.length();
    }

    /**
     * Starts an action clip and syncs it. {@code ticks} 0 = its own length. Empty names are ignored (no clip for this moment).
     * 0.7 (D95): while a flyer is in the air, the clip's air version plays instead when the rig has it ({@link #airName}).
     */
    public void play(String clip, int ticks, boolean hold) {
        if (clip == null || clip.isEmpty() || boss.level().isClientSide) return;
        Rig r = rig();
        if (r != null && boss.flight().flying()) {
            String air = airName(clip);
            if (r.clip(air) != null) clip = air;
        }
        if (r != null && r.clip(clip) == null) return;   // the model lacks it: keep the base loop, as clients do (review C54)
        clock.play(clip, now(), ticks, clipSeconds(clip), hold);
        boss.syncAction(clock.encode());
    }

    /** A take-off or landing clip (D94): stretched to {@code ticks}, never swapped for an air version. */
    void playMove(String clip, int ticks) {
        if (clip == null || clip.isEmpty() || boss.level().isClientSide) return;
        Rig r = rig();
        if (r != null && r.clip(clip) == null) return;
        clock.play(clip, now(), ticks, clipSeconds(clip), false);
        boss.syncAction(clock.encode());
    }

    /** The air version of a clip (D95): {@code X_windup} -> {@code X_air_windup}, {@code X_release} -> {@code X_air_release}, else {@code X_air}. */
    public static String airName(String clip) {
        for (String suffix : new String[]{"_windup", "_release"})
            if (clip.endsWith(suffix)) return clip.substring(0, clip.length() - suffix.length()) + "_air" + suffix;
        return clip + "_air";
    }

    /** Ends the current action (an ability cut short); clients return to the base loop. */
    public void stop() {
        if (boss.level().isClientSide) return;
        clock.stop();
        boss.syncAction(clock.encode());
    }

    public void windup(AbilityDef a) {
        if (a.telegraph() > 0) play(a.windupClip(), a.telegraph(), true);   // held on its last frame until the release comes
    }

    public void release(AbilityDef a) {
        if (!a.releaseClip().isEmpty()) play(a.releaseClip(), 0, false);
        else if (!a.windupClip().isEmpty()) stop();   // a windup with no release: back to the loop
    }

    /** The hit flinch: only when nothing else plays, at most once per its own length. */
    public void hit() {
        BossDefinition d = boss.definition();
        if (d == null || boss.loops().hit().isEmpty()) return;
        long n = now();
        if (clock.actionActive(n) || n - lastHit < 10) return;
        lastHit = n;
        play(boss.loops().hit(), 0, false);
    }

    public void death() {
        BossDefinition d = boss.definition();
        if (d != null) play(d.animations().death(), 0, true);
    }

    /** How long the body stays after death: {@code death_ticks}, else the death clip's length on the server's rig, else 20. */
    public int deathTicks() {
        BossDefinition d = boss.definition();
        if (d == null) return 20;
        if (d.animations().deathTicks() > 0) return d.animations().deathTicks();
        double s = clipSeconds(d.animations().death());
        return s > 0 ? Math.max(20, Math.min(600, (int) Math.ceil(s * 20) + 10)) : 20;
    }

    /** Server, every tick after the boss moved: the base loop and the bone poses. In the air (D94): hover, or fly when moving. Public for GameTests. */
    public void tick(BossDefinition d, double groundSpeed) {
        AnimationsDef a = d.animations();
        if (boss.flight().flying()) {
            serverRunning = false;
            clock.setBase(groundSpeed > AIR_MOVING ? a.fly() : a.hover(), now(), 1.0);
            pose(d);
            return;
        }
        boolean moving = groundSpeed > 0.4;   // blocks per second
        serverRunning = moving && groundSpeed > a.runAbove(serverRunning) && clipSeconds(a.run()) > 0;   // the run base loop (D80)
        double ref = serverRunning ? a.runSpeed() : a.walkSpeed();
        double speed = moving && ref > 0 ? Math.max(0.25, Math.min(3.0, groundSpeed / ref)) : 1.0;
        clock.setBase(serverRunning ? a.run() : moving ? boss.loops().walk() : boss.loops().idle(), now(), speed);   // a phase may have its own idle/walk (D77)
        pose(d);
    }

    /** Above this horizontal speed (blocks per second) a flyer plays its fly loop instead of the hover. */
    static final double AIR_MOVING = 2.5;

    private void pose(BossDefinition d) {
        boolean bones = d.usesBones();
        ClimbDef c = d.climb();
        if (!bones && !c.any()) {
            partLocal = null;
            gripLocal = null;
            return;
        }
        Rig rig = bones ? rig() : null;
        RigPose.Sample sample = RigPose.REST;
        double scale = d.model().scale();
        if (rig != null) {
            double[] t = new double[1];
            Rig.Clip clip = clock.clipAt(rig, now(), t);
            sample = RigPose.of(clip, t[0]);
        }
        List<PartDef> parts = d.parts();
        if (bones) {
            float[] out = new float[parts.size() * 3];
            for (int i = 0; i < parts.size(); i++) {
                PartDef p = parts.get(i);
                double[] o = {p.offset().get(0), p.offset().get(1), p.offset().get(2)};
                double[] v = place(rig, sample, p.bone(), o, scale);
                out[i * 3] = (float) v[0];
                out[i * 3 + 1] = (float) v[1];
                out[i * 3 + 2] = (float) v[2];
            }
            partLocal = out;
        } else partLocal = null;
        if (c.any()) {
            float[] out = new float[c.points().size() * 3];
            for (int i = 0; i < c.points().size(); i++) {
                GripDef g = c.points().get(i);
                double[] v = place(rig, sample, g.bone(), g.offsetArray(), scale);
                out[i * 3] = (float) v[0];
                out[i * 3 + 1] = (float) v[1];
                out[i * 3 + 2] = (float) v[2];
            }
            gripLocal = out;
        } else gripLocal = null;
    }

    private static double[] place(Rig rig, RigPose.Sample sample, String bone, double[] offset, double scale) {
        int b = rig == null || bone.isEmpty() ? -1 : rig.bone(bone);
        return b < 0 ? offset : RigPose.point(rig, sample, b, offset, scale);
    }

    // ---- client: GeckoLib ----

    private boolean serverRunning, clientRunning;
    private int clientSeq = -1;
    private boolean clientActionDone = true;

    /**
     * The one GeckoLib controller's state handler (D40), run on clients. The server's action (windup, release, hit, phase enter, death)
     * plays over the base loop; a windup is sped up or slowed down to last its telegraph; a clip the model lacks is skipped. The base
     * loop is idle or walk, and the walk plays at the boss's real ground speed over {@code walk_speed} so the feet do not slide.
     */
    software.bernie.geckolib.animation.PlayState animate(software.bernie.geckolib.animation.AnimationState<BossEntity> state) {
        BossEntity b = boss;
        software.bernie.geckolib.animation.AnimationController<BossEntity> c = state.getController();
        AnimClock.Action a = b.action();
        if (a.seq() != clientSeq) {
            boolean afterWindup = clientSeq >= 0 && !clientActionDone;
            clientSeq = a.seq();
            clientActionDone = a.none();
            if (!a.none()) {
                double len = BossEntity.clientClipTicks.applyAsDouble(b, a.clip());
                if (len < 0) clientActionDone = true;   // the model has no such clip: skip it
                else {
                    c.forceAnimationReset();
                    c.transitionLength(afterWindup ? 1 : 3);   // windup -> release share a pose: no long blend
                    c.setAnimationSpeed(a.durationTicks() > 0 && len > 0 ? Math.max(0.05, Math.min(20, len / a.durationTicks())) : 1.0);
                }
            }
        }
        if (!clientActionDone) {
            state.setAnimation(a.hold() ? software.bernie.geckolib.animation.RawAnimation.begin().thenPlayAndHold(a.clip()) : software.bernie.geckolib.animation.RawAnimation.begin().thenPlay(a.clip()));
            if (a.hold() || !c.hasAnimationFinished()) return software.bernie.geckolib.animation.PlayState.CONTINUE;
            clientActionDone = true;
        }
        String[] base = b.animBase().split("\\|", -1);
        double dx = b.getX() - b.xo, dz = b.getZ() - b.zo;
        double ground = Math.sqrt(dx * dx + dz * dz) * 20.0;
        boolean moving = ground > 0.4 || state.isMoving() && ground > 0.05;
        double walkSpeed = 0;
        try { walkSpeed = base.length > 2 ? Double.parseDouble(base[2]) : 0; } catch (NumberFormatException ignored) { }
        if (base.length > 5 && !base[5].isEmpty()) {   // the air loops (D94): "hover|fly|0||0|<speed above which it plays fly>"
            try { moving = ground > Double.parseDouble(base[5]); } catch (NumberFormatException ignored) { }
        }
        String loop = base.length > 1 ? (moving ? base[1] : base[0]) : (moving ? "walk" : "idle");
        double runSpeed = 0;
        try { runSpeed = base.length > 4 ? Double.parseDouble(base[4]) : 0; } catch (NumberFormatException ignored) { }
        double mid = (Math.max(0, walkSpeed) + runSpeed) / 2;
        clientRunning = moving && runSpeed > 0 && ground > (clientRunning ? mid * 0.85 : mid * 1.1)
                && BossEntity.clientClipTicks.applyAsDouble(b, base[3]) >= 0;
        if (clientRunning) loop = base[3];
        double ref = clientRunning ? runSpeed : walkSpeed;
        c.transitionLength(clientRunning ? 6 : 4);
        c.setAnimationSpeed(moving && ref > 0 ? Math.max(0.25, Math.min(3.0, ground / ref)) : 1.0);
        if (BossEntity.clientClipTicks.applyAsDouble(b, loop) < 0 && !loop.equals("idle") && !loop.equals("walk")) return software.bernie.geckolib.animation.PlayState.STOP;
        return state.setAndContinue(software.bernie.geckolib.animation.RawAnimation.begin().thenLoop(loop));
    }

    /** The rig id as a resource location (null if unparsable). */
    static ResourceLocation rigId(BossDefinition d) {
        return ResourceLocation.tryParse(d.rigId());
    }
}
