package com.ashraf.encounter.boss.anim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AnimClockTest {
    private static final Rig RIG = Rig.parse(
            "{\"minecraft:geometry\":[{\"bones\":[{\"name\":\"root\",\"pivot\":[0,0,0]}]}]}",
            "{\"animations\":{\"idle\":{\"loop\":true,\"animation_length\":2},\"slam_windup\":{\"animation_length\":1},"
                    + "\"slam_release\":{\"animation_length\":0.7},\"death\":{\"loop\":\"hold_on_last_frame\",\"animation_length\":2.6}}}");

    @Test
    void windupIsStretchedToTheTelegraph() {
        AnimClock c = new AnimClock();
        c.play("slam_windup", 100, 40, 1.0, true);   // 1 s clip over 40 ticks: half speed
        double[] t = new double[1];
        assertEquals("slam_windup", c.clipAt(RIG, 120, t).name());
        assertEquals(0.5, t[0], 1e-9, "20 ticks in = half the clip");
        c.clipAt(RIG, 1000, t);
        assertEquals(1.0, t[0], 1e-9, "a held windup stays on its last frame until the release");
        assertTrue(c.actionActive(1000));
    }

    @Test
    void releaseRunsItsOwnLengthThenTheBaseLoopReturns() {
        AnimClock c = new AnimClock();
        c.setBase("idle", 0, 1.0);
        c.play("slam_release", 100, 0, 0.7, false);
        assertTrue(c.actionActive(113));
        assertFalse(c.actionActive(114), "0.7 s = 14 ticks");
        double[] t = new double[1];
        assertEquals("idle", c.clipAt(RIG, 150, t).name());
        assertEquals(1.5, t[0], 1e-9);
        c.clipAt(RIG, 170, t);
        assertEquals(0.5, t[0], 1e-9, "the loop wraps (2 s clip, 170 ticks = 8.5 s)");
    }

    @Test
    void sameClipTwiceGetsANewSequenceAndStopIsSynced() {
        AnimClock c = new AnimClock();
        int a = c.play("hit", 0, 0, 0.5, false);
        int b = c.play("hit", 5, 0, 0.5, false);
        assertNotEquals(a, b);
        c.stop();
        AnimClock.Action s = AnimClock.decode(c.encode());
        assertTrue(s.none());
        assertNotEquals(b, s.seq(), "a stop is a new action too, so clients notice it");
    }

    @Test
    void unknownClipOrNoRigPosesNothing() {
        AnimClock c = new AnimClock();
        c.play("roar", 0, 0, 0, false);
        double[] t = new double[1];
        assertNull(c.clipAt(RIG, 5, t));
        assertNull(c.clipAt(null, 5, t));
        assertTrue(c.actionActive(19) && !c.actionActive(20), "unknown length: 20 ticks");
    }

    @Test
    void encodeDecodeAndMalformedStrings() {
        AnimClock c = new AnimClock();
        c.play("death", 0, 0, 2.6, true);
        AnimClock.Action a = AnimClock.decode(c.encode());
        assertEquals("death", a.clip());
        assertTrue(a.hold());
        assertEquals(0, a.durationTicks());
        c.play("slam_windup", 0, 20, 1.0, true);
        assertEquals(20, AnimClock.decode(c.encode()).durationTicks());
        for (String bad : new String[] {null, "", "x", "a|b|c|d", "a|1|99999999|0x", "a|1|2"})
            assertTrue(AnimClock.decode(bad).none() || AnimClock.decode(bad).durationTicks() == 0, bad);
        assertTrue(AnimClock.decode("x".repeat(65) + "|1|0|0").none(), "over-long names are refused");
        assertEquals(0, AnimClock.decode("a|1|-5|0").durationTicks());
    }
}
