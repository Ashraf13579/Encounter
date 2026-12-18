package com.ashraf.encounter.boss.anim;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The server's bone pose against the Blender kit's forward kinematics ({@code encounter_kit.fk}, which was checked against GeckoLib in
 * the game, CHANGE.md C42). The expected numbers were printed by the kit for the biped knight template (docs/models/biped_knight).
 */
class RigPoseTest {
    private static Rig knight;

    @BeforeAll
    static void load() throws Exception {
        Path dir = Path.of("docs/models/biped_knight");
        knight = Rig.parse(Files.readString(dir.resolve("biped_knight.geo.json")), Files.readString(dir.resolve("biped_knight.animation.json")));
    }

    private static double[] at(String clip, double t, String bone, double... offset) {
        RigPose.Sample s = clip == null ? RigPose.REST : RigPose.of(knight.clip(clip), t);
        return RigPose.point(knight, s, knight.bone(bone), offset, 1.5);
    }

    @Test
    void restPoseIsPivotPlusOffset() {
        assertArrayEquals(new double[] {-0.984375, 1.40625, 1.6}, at(null, 0, "right_item", 0, 0, 1.6), 1e-6);
    }

    @Test
    void swordFollowsTheSlamWindupAndRelease() {
        assertArrayEquals(new double[] {-1.074693, 4.33779, -1.722846}, at("slam_windup", 1.0, "right_item", 0, 0, 1.6), 1e-4);
        assertArrayEquals(new double[] {-1.351074, 0.627409, 2.620641}, at("slam_release", 0.35, "right_item", 0, 0, 1.6), 1e-4);
    }

    @Test
    void headFollowsWindupAndDeath() {
        assertArrayEquals(new double[] {-0.028679, 4.200823, -0.299491}, at("slam_windup", 0.5, "head", 0, 0.75, 0.05), 1e-4);
        assertArrayEquals(new double[] {0.006976, 2.126595, 2.143405}, at("death", 2.6, "head", 0, 0.75, 0.05), 1e-4);
    }

    @Test
    void legAndCoreDuringLoops() {
        assertArrayEquals(new double[] {0.405153, 0.791743, -0.418112}, at("walk", 0.25, "left_shin", 0, -0.2, 0.05), 1e-4);
        assertArrayEquals(new double[] {0, 2.625, 0.8625}, at("idle", 1.2, "core", 0, 0, 0.3), 1e-4);
    }

    @Test
    void readsTheKnightsClipsAndLoopModes() {
        assertEquals(17, knight.bones().size());
        assertEquals(Rig.Loop.LOOP, knight.clip("idle").loop());
        assertEquals(Rig.Loop.HOLD, knight.clip("death").loop());
        assertEquals(Rig.Loop.ONCE, knight.clip("slam_windup").loop());
        assertEquals(1.0, knight.clip("slam_windup").length(), 1e-9);
        assertTrue(knight.warnings().isEmpty(), "warnings: " + knight.warnings());
    }

    @Test
    void toleratesMolangPrePostAndBadParents() {
        String geo = "{\"minecraft:geometry\":[{\"bones\":[{\"name\":\"root\",\"pivot\":[0,0,0]},"
                + "{\"name\":\"arm\",\"parent\":\"nope\",\"pivot\":[0,16,0]},{\"name\":\"a\",\"parent\":\"b\",\"pivot\":[0,0,0]},{\"name\":\"b\",\"parent\":\"a\",\"pivot\":[0,0,0]}]}]}";
        String anim = "{\"animations\":{\"swing\":{\"loop\":\"hold_on_last_frame\",\"bones\":{\"arm\":{\"rotation\":{"
                + "\"0\":[\"math.sin(q.anim_time)\",0,0],\"1\":{\"pre\":[0,0,0],\"post\":[90,0,0]}},\"position\":[0,\"2\",0]}}}}}";
        Rig r = Rig.parse(geo, anim);
        assertNotNull(r.clip("swing"));
        assertEquals(1.0, r.clip("swing").length(), 1e-9, "length from the last key when animation_length is missing");
        assertEquals(-1, r.bones().get(1).parent(), "unknown parent: root");
        assertTrue(r.warnings().stream().anyMatch(w -> w.contains("Molang")));
        assertTrue(r.warnings().stream().anyMatch(w -> w.contains("parent loop")));
        assertArrayEquals(new double[] {90, 0, 0}, r.clip("swing").rotation().get("arm").sample(1.0), 1e-9, "post value of a key");
        // the pose finishes (no endless recursion through the cut loop)
        RigPose.point(r, RigPose.of(r.clip("swing"), 0.5), r.bone("a"), new double[3], 1.0);
    }

    @Test
    void rotatingAnArmMovesAPointAroundItsPivot() {
        String geo = "{\"minecraft:geometry\":[{\"bones\":[{\"name\":\"arm\",\"pivot\":[0,16,0]}]}]}";
        String anim = "{\"animations\":{\"raise\":{\"bones\":{\"arm\":{\"rotation\":{\"0\":[-90,0,0]}}}}}}";
        Rig r = Rig.parse(geo, anim);
        // a point 1 block below the pivot (a hanging hand), arm swung forward 90 degrees (negative x in the file is forward)
        double[] p = RigPose.point(r, RigPose.of(r.clip("raise"), 0), 0, new double[] {0, -1, 0}, 1.0);
        assertArrayEquals(new double[] {0, 1, 1}, p, 1e-9, "the hand is now in front (+z) at shoulder height");
    }
}
