package com.ashraf.encounter.boss.climb;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ClimbRulesTest {
    private static final ClimbDef C = new ClimbDef(List.of(), 100, 10, 4, 25, 20, 2.0, 4.0, 1.5, false);
    /** A column of grips up a back (z -1), plus one to the side. */
    private static final double[][] GRIPS = {{0, 2, -1}, {0, 3, -1}, {0, 4.5, -1}, {1.5, 3, -1}, {0, 9, -1}};

    @Test
    void grabTakesTheNearestFreeGripInReach() {
        assertEquals(0, ClimbRules.grab(GRIPS, new boolean[5], new double[] {0, 2.4, -1.2}, 2.0));
        assertEquals(1, ClimbRules.grab(GRIPS, new boolean[] {true, false, false, false, false}, new double[] {0, 2.4, -1.2}, 2.0), "one player per grip");
        assertEquals(-1, ClimbRules.grab(GRIPS, new boolean[5], new double[] {5, 0, 5}, 2.0), "nothing in reach");
        assertEquals(-1, ClimbRules.grab(new double[][] {null}, null, new double[] {0, 0, 0}, 5.0), "a missing grip is skipped");
    }

    @Test
    void forwardIsUpBackIsDownStrafeIsSideways() {
        assertArrayEquals(new double[] {0, 1, 0}, ClimbRules.hopDirection(1, 0, 0), 1e-9);
        assertArrayEquals(new double[] {0, -1, 0}, ClimbRules.hopDirection(-1, 0, 0), 1e-9);
        // facing south (yaw 0, +z), Minecraft's left (strafe +1) is east (+x)
        assertArrayEquals(new double[] {1, 0, 0}, ClimbRules.hopDirection(0, 1, 0), 1e-9);
        assertArrayEquals(new double[] {-1, 0, 0}, ClimbRules.hopDirection(0, -1, 0), 1e-9);
        assertNull(ClimbRules.hopDirection(0.1F, 0.1F, 0));
    }

    @Test
    void hopGoesToTheBestAlignedFreeGripInRange() {
        boolean[] free = new boolean[5];
        assertEquals(1, ClimbRules.hop(GRIPS, free, 0, new double[] {0, 1, 0}, 4.0), "up: the nearest above");
        assertEquals(2, ClimbRules.hop(GRIPS, new boolean[] {false, true, false, false, false}, 0, new double[] {0, 1, 0}, 4.0), "the taken one is skipped");
        assertEquals(3, ClimbRules.hop(GRIPS, free, 1, new double[] {1, 0, 0}, 4.0), "sideways");
        assertEquals(-1, ClimbRules.hop(GRIPS, free, 1, new double[] {-1, 0, 0}, 4.0), "nothing that way");
        assertEquals(-1, ClimbRules.hop(GRIPS, free, 2, new double[] {0, 1, 0}, 4.0), "the grip 4.5 above is beyond the hop");
        assertEquals(-1, ClimbRules.hop(GRIPS, free, 0, null, 4.0));
    }

    @Test
    void staminaDrainsFasterWhileShakingAndComesBackOnTheGround() {
        assertEquals(99.5, ClimbRules.holdTick(100, C, false), 1e-9, "10 per second = 0.5 per tick");
        assertEquals(98.0, ClimbRules.holdTick(100, C, true), 1e-9, "x4 while shaking");
        assertEquals(0, ClimbRules.holdTick(0.1, C, true), 1e-9, "never below 0");
        double s = 100;
        int ticks = 0;
        while (s > 0) { s = ClimbRules.holdTick(s, C, false); ticks++; }
        assertEquals(200, ticks, "a full bar holds 10 s");
        assertEquals(1.25, ClimbRules.restTick(0, C), 1e-9);
        assertEquals(100, ClimbRules.restTick(99.9, C), 1e-9, "never above full");
        assertTrue(ClimbRules.canGrab(20, C));
        assertFalse(ClimbRules.canGrab(19.9, C), "below min_grab");
    }

    @Test
    void bracingAgainstAShakeCostsStaminaOrYouAreThrown() {
        assertEquals(60, ClimbRules.shake(100, C, true, 0.4), 1e-9);
        assertEquals(-1, ClimbRules.shake(100, C, false, 0.4), "not bracing: thrown");
        assertEquals(-1, ClimbRules.shake(30, C, true, 0.4), "bracing without the stamina: thrown");
    }
}
