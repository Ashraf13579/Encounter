package com.ashraf.encounter.pvp;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class BoundsTest {
    @Test
    void aDomeIsAHalfSphereWithAShallowFloor() {
        Bounds d = Bounds.dome(0, 64, 0, 10);
        assertTrue(d.contains(0, 64, 0, 0));
        assertTrue(d.contains(9.9, 64, 0, 0));
        assertFalse(d.contains(10.1, 64, 0, 0));
        assertTrue(d.contains(0, 73.9, 0, 0), "the top");
        assertFalse(d.contains(0, 74.1, 0, 0));
        assertTrue(d.contains(9, 62, 0, 0), "below the centre the dome is a cylinder 3 deep");
        assertFalse(d.contains(0, 60.5, 0, 0));
        assertTrue(d.contains(10.5, 64, 0, 1), "margin");
    }

    @Test
    void clampingBringsAPointBackInside() {
        Bounds d = Bounds.dome(0, 64, 0, 10);
        double[] p = d.clampInside(20, 64, 0, 1.5);
        assertEquals(8.5, p[0], 1e-9);
        assertTrue(d.contains(p[0], p[1], p[2], -1.4));
        double[] q = d.clampInside(3, 64, 4, 1.5);
        assertArrayEquals(new double[] {3, 64, 4}, q, 1e-9, "inside stays put");
        Bounds b = Bounds.box(0, 60, 0, 20, 70, 20);
        double[] r = b.clampInside(-5, 65, 30, 1);
        assertArrayEquals(new double[] {1, 65, 19}, r, 1e-9);
    }

    @Test
    void pushingOutPutsAPointBeyondTheEdge() {
        Bounds d = Bounds.dome(0, 64, 0, 10);
        double[] p = d.pushOutside(3, 64, 4, 2);
        assertFalse(d.contains(p[0], p[1], p[2], 1.9));
        assertEquals(12, Math.hypot(p[0], p[2]), 1e-9);
        Bounds b = Bounds.box(0, 60, 0, 20, 70, 20);
        double[] q = b.pushOutside(2, 65, 10, 2);
        assertArrayEquals(new double[] {-2, 65, 10}, q, 1e-9, "the nearest side");
    }

    @Test
    void aDomeClosesInAboutItsCentre() {
        Bounds d = Bounds.dome(5, 64, 5, 20).scaled(0.5);
        assertEquals(10, d.radius(), 1e-9);
        assertEquals(5, d.cx(), 1e-9);
        Bounds b = Bounds.box(0, 60, 0, 20, 70, 40).scaled(0.5);
        assertEquals(5, b.minX(), 1e-9);
        assertEquals(15, b.maxX(), 1e-9);
        assertEquals(10, b.minZ(), 1e-9);
    }

    @Test
    void fieldSpawnsFaceEachOtherAcrossTheCentre() {
        double[] s = Bounds.fieldSpawns(0, 0, 20, 0, 10, 0, 16, 3);
        assertArrayEquals(new double[] {-3, 0, 23, 0}, s, 1e-9);
        double[] same = Bounds.fieldSpawns(5, 5, 5, 5, 5, 5, 16, 3);
        assertEquals(26, Math.abs(same[2] - same[0]), 1e-9, "players on one spot still get two sides");
    }
}
