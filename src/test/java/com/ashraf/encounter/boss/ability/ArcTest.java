package com.ashraf.encounter.boss.ability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The cleave arc (D75): who is inside, and the outline the telegraph draws. */
class ArcTest {
    @Test void frontIsInBehindAndBesideAreOut() {
        // facing +z, 5 blocks, 120 degrees (60 each side)
        assertTrue(Arc.inside(0, 3, 0, 1, 5, 120), "straight ahead");
        assertTrue(Arc.inside(2.5, 2.5, 0, 1, 5, 120), "45 degrees to the side");
        assertFalse(Arc.inside(3, 0, 0, 1, 5, 120), "90 degrees: outside a 120-degree arc");
        assertFalse(Arc.inside(0, -3, 0, 1, 5, 120), "behind");
        assertFalse(Arc.inside(0, 5.2, 0, 1, 5, 120), "beyond the reach");
    }

    @Test void theEdgeOfTheAngleCounts() {
        double a = Math.toRadians(60);
        assertTrue(Arc.inside(Math.sin(a) * 3, Math.cos(a) * 3, 0, 1, 5, 120), "exactly on the 60-degree side line");
        double b = Math.toRadians(61);
        assertFalse(Arc.inside(Math.sin(b) * 3, Math.cos(b) * 3, 0, 1, 5, 120), "one degree outside");
    }

    @Test void aWideArcReachesTheSidesAndAFullCircleEverything() {
        assertTrue(Arc.inside(3, 0, 0, 1, 5, 181), "just over 180 degrees reaches 90 to the side");
        assertTrue(Arc.inside(0, -3, 0, 1, 5, 360), "360 is a full circle");
        assertFalse(Arc.inside(0, -3, 0, 1, 5, 359), "359 still leaves the back out");
    }

    @Test void anyDirectionLengthWorksAndTheCoreIsAlwaysHit() {
        assertTrue(Arc.inside(-2, 0, -10, 0, 5, 90), "direction need not be a unit vector");
        assertTrue(Arc.inside(0, -0.5, 0, 1, 5, 90), "inside the boss's own body (0.5 behind) still counts");
        assertFalse(Arc.inside(0, 1, 0, 0, 5, 90), "no direction: nothing outside the core");
    }

    @Test void outlineHasTheEdgeAtTheRadiusAndTwoSides() {
        double[] o = Arc.outline(0, 1, 5, 120, 0.5);
        assertEquals(0, o.length % 2);
        int atEdge = 0, inside = 0;
        for (int i = 0; i < o.length; i += 2) {
            double r = Math.hypot(o[i], o[i + 1]);
            if (Math.abs(r - 5) < 1e-6) atEdge++;
            else inside++;
            assertTrue(Arc.inside(o[i], o[i + 1], 0, 1, 5 + 1e-6, 120 + 1e-6), "every outline point lies on the arc");
        }
        assertTrue(atEdge >= 10 && inside >= 10, "curved edge " + atEdge + ", sides " + inside);
        double[] full = Arc.outline(1, 0, 3, 360, 0.5);
        for (int i = 0; i < full.length; i += 2) assertEquals(3, Math.hypot(full[i], full[i + 1]), 1e-6, "a full circle has no side lines");
    }
}
