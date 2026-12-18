package com.ashraf.encounter.boss;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure logic: the hitbox layout as one short string, so the server can sync it to clients, which need it to aim at
 * parts. Format {@code w,h,x,y,z;w,h,x,y,z}; slot i is the i-th entry. No Minecraft classes.
 */
public final class PartLayout {
    private PartLayout() {}

    public record Box(float width, float height, float x, float y, float z) {}

    public static String format(List<PartDef> parts) {
        StringBuilder sb = new StringBuilder();
        for (PartDef p : parts) {
            if (sb.length() > 0) sb.append(';');
            sb.append(p.width()).append(',').append(p.height()).append(',')
              .append(p.offset().get(0).floatValue()).append(',').append(p.offset().get(1).floatValue()).append(',').append(p.offset().get(2).floatValue());
        }
        return sb.toString();
    }

    public static List<Box> parse(String s) {
        List<Box> out = new ArrayList<>();
        if (s == null || s.isEmpty()) return out;
        for (String part : s.split(";")) {
            String[] f = part.split(",");
            if (f.length != 5 || out.size() >= BossDefinition.MAX_PARTS) continue;
            try {
                out.add(new Box(Float.parseFloat(f[0]), Float.parseFloat(f[1]), Float.parseFloat(f[2]), Float.parseFloat(f[3]), Float.parseFloat(f[4])));
            } catch (NumberFormatException ignored) {
                // a bad slot is skipped, never crashes the client
            }
        }
        return out;
    }

    /** Rotates an offset around the vertical axis by {@code yawDegrees} (the boss's body turn). */
    public static float[] rotate(float x, float z, float yawDegrees) {
        double r = Math.toRadians(yawDegrees);
        double c = Math.cos(r), s = Math.sin(r);
        return new float[] {(float) (x * c - z * s), (float) (x * s + z * c)};
    }
}
