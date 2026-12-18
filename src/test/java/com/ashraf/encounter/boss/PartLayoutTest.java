package com.ashraf.encounter.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class PartLayoutTest {
    private static PartDef part(double w, double h, double x, double y, double z) {
        return new PartDef("p", List.of(w, h), List.of(x, y, z), 1, 0, 1, List.of(), 0.25, "", "", 0);
    }

    @Test void formatThenParseRoundTrips() {
        var boxes = PartLayout.parse(PartLayout.format(List.of(part(1, 2, 0.5, 3, -1), part(0.9, 0.9, 0, 1, 0))));
        assertEquals(2, boxes.size());
        assertEquals(new PartLayout.Box(1, 2, 0.5F, 3, -1), boxes.get(0));
        assertEquals(0.9F, boxes.get(1).width());
    }

    @Test void emptyAndGarbageAreSafe() {
        assertTrue(PartLayout.parse("").isEmpty());
        assertTrue(PartLayout.parse(null).isEmpty());
        assertTrue(PartLayout.parse("nonsense;1,2;a,b,c,d,e").isEmpty());
    }

    @Test void neverMoreThanTheSlotLimit() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 40; i++) sb.append(i > 0 ? ";" : "").append("1,1,0,0,0");
        assertEquals(BossDefinition.MAX_PARTS, PartLayout.parse(sb.toString()).size());
    }

    @Test void rotationFollowsMinecraftYaw() {
        float[] none = PartLayout.rotate(0, 2, 0);          // yaw 0 faces +z
        assertEquals(0, none[0], 1e-5);
        assertEquals(2, none[1], 1e-5);
        float[] east = PartLayout.rotate(0, 2, 90);         // yaw 90 faces -x
        assertEquals(-2, east[0], 1e-5);
        assertEquals(0, east[1], 1e-5);
        float[] side = PartLayout.rotate(1, 0, 90);         // local +x moves to +z at yaw 90
        assertEquals(0, side[0], 1e-5);
        assertEquals(1, side[1], 1e-5);
    }
}
