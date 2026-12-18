package com.ashraf.encounter.boss.ability;

/**
 * Pure maths of the {@code cleave} arc (0.5, D75): a slice of a circle in front of the boss. No Minecraft imports, so JUnit tests it.
 * The arc's tip is the boss, it opens along a direction {@code (dirX, dirZ)} (any length above 0), reaches {@code radius} blocks and
 * is {@code angleDegrees} wide in total (120 = 60 to each side; 360 = a full circle).
 */
public final class Arc {
    private Arc() {}

    /** Players this close to the tip are always hit, whatever the angle: a body standing inside the boss is not "beside" it. */
    public static final double CORE = 0.75;

    /** True when the point {@code (dx, dz)} (relative to the tip) is inside the arc. */
    public static boolean inside(double dx, double dz, double dirX, double dirZ, double radius, double angleDegrees) {
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist > radius) return false;
        if (dist <= CORE || angleDegrees >= 360) return true;
        double len = Math.sqrt(dirX * dirX + dirZ * dirZ);
        if (len < 1e-9) return false;
        double cos = (dx * dirX + dz * dirZ) / (dist * len);
        return cos >= Math.cos(Math.toRadians(angleDegrees / 2.0)) - 1e-9;
    }

    /**
     * Points along the arc's outline for the telegraph, as {@code [x0, z0, x1, z1, ...]} relative to the tip: the curved edge at
     * {@code radius} and, when the arc is not a full circle, its two straight sides. {@code step} is the spacing in blocks.
     */
    public static double[] outline(double dirX, double dirZ, double radius, double angleDegrees, double step) {
        double base = Math.atan2(dirZ, dirX);
        double half = Math.toRadians(Math.min(360, angleDegrees) / 2.0);
        int edge = (int) Math.max(6, Math.ceil(2 * half * radius / step));
        boolean full = angleDegrees >= 360;
        int side = full ? 0 : (int) Math.max(2, Math.ceil(radius / step));
        double[] out = new double[(edge + 1 + 2 * side) * 2];
        int k = 0;
        for (int i = 0; i <= edge; i++) {
            double a = base - half + 2 * half * i / edge;
            out[k++] = Math.cos(a) * radius;
            out[k++] = Math.sin(a) * radius;
        }
        for (int s = -1; s <= 1 && !full; s += 2) {
            double a = base + s * half;
            for (int i = 1; i <= side; i++) {
                double r = radius * i / (side + 1.0);
                out[k++] = Math.cos(a) * r;
                out[k++] = Math.sin(a) * r;
            }
        }
        return out;
    }
}
