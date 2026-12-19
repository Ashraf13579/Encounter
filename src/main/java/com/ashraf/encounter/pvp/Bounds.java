package com.ashraf.encounter.pvp;

/**
 * An arena's space (D151): a half-sphere dome standing on its centre's level (with {@link #FLOOR} blocks below it for uneven
 * ground), or a box. Pure logic, no Minecraft imports, so JUnit tests it.
 */
public record Bounds(boolean dome, double cx, double cy, double cz, double radius,
                     double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
    /** A dome also reaches this far below its centre, for floors that are not flat. */
    public static final double FLOOR = 3;

    public static Bounds dome(double cx, double cy, double cz, double radius) {
        return new Bounds(true, cx, cy, cz, radius, cx - radius, cy - FLOOR, cz - radius, cx + radius, cy + radius, cz + radius);
    }

    public static Bounds box(double x1, double y1, double z1, double x2, double y2, double z2) {
        double ax = Math.min(x1, x2), ay = Math.min(y1, y2), az = Math.min(z1, z2), bx = Math.max(x1, x2), by = Math.max(y1, y2), bz = Math.max(z1, z2);
        return new Bounds(false, (ax + bx) / 2, ay, (az + bz) / 2, 0, ax, ay, az, bx, by, bz);
    }

    /** Inside, with {@code margin} blocks of slack (negative to require that much room). */
    public boolean contains(double x, double y, double z, double margin) {
        if (dome) {
            if (y < cy - FLOOR - margin) return false;
            double dy = Math.max(0, y - cy);
            double dx = x - cx, dz = z - cz;
            double r = radius + margin;
            return r > 0 && dx * dx + dy * dy + dz * dz <= r * r;
        }
        return x >= minX - margin && x <= maxX + margin && y >= minY - margin && y <= maxY + margin && z >= minZ - margin && z <= maxZ + margin;
    }

    /** The nearest point at least {@code inset} blocks inside; the point itself when it already is. */
    public double[] clampInside(double x, double y, double z, double inset) {
        if (contains(x, y, z, -inset)) return new double[] {x, y, z};
        if (dome) {
            double ny = Math.max(y, cy);
            double dy = Math.max(0, ny - cy);
            double dx = x - cx, dz = z - cz;
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double r = Math.max(0.5, radius - inset);
            if (d < 1e-6) return new double[] {cx, cy, cz};
            double k = r / d;
            return new double[] {cx + dx * k, cy + dy * k, cz + dz * k};
        }
        double in = Math.min(inset, Math.min((maxX - minX) / 2, (maxZ - minZ) / 2));
        return new double[] {
                Math.max(minX + in, Math.min(maxX - in, x)),
                Math.max(minY, Math.min(maxY - 1, y)),
                Math.max(minZ + in, Math.min(maxZ - in, z))};
    }

    /** The nearest point at least {@code gap} blocks outside, for pushing a non-match player out; the point itself when outside. */
    public double[] pushOutside(double x, double y, double z, double gap) {
        if (!contains(x, y, z, gap)) return new double[] {x, y, z};
        if (dome) {
            double dx = x - cx, dz = z - cz;
            double d = Math.sqrt(dx * dx + dz * dz);
            double r = radius + gap;
            if (d < 1e-6) return new double[] {cx + r, y, cz};
            return new double[] {cx + dx / d * r, y, cz + dz / d * r};
        }
        double[] opts = {x - (minX - gap), (maxX + gap) - x, z - (minZ - gap), (maxZ + gap) - z};
        int best = 0;
        for (int i = 1; i < 4; i++) if (opts[i] < opts[best]) best = i;
        return switch (best) {
            case 0 -> new double[] {minX - gap, y, z};
            case 1 -> new double[] {maxX + gap, y, z};
            case 2 -> new double[] {x, y, minZ - gap};
            default -> new double[] {x, y, maxZ + gap};
        };
    }

    /** The same space scaled about its centre (a dome closing in during overtime, D159); a factor of at most 1. */
    public Bounds scaled(double factor) {
        double f = Math.max(0.05, Math.min(1, factor));
        if (dome) return dome(cx, cy, cz, radius * f);
        double hx = (maxX - minX) / 2 * f, hz = (maxZ - minZ) / 2 * f;
        return new Bounds(false, cx, cy, cz, 0, cx - hx, minY, cz - hz, cx + hx, maxY, cz + hz);
    }

    /**
     * A field dome's two spawn points (D151): on the line from side A's position to side B's, each {@code inset} blocks inside the
     * dome's edge. Returns {ax, az, bx, bz}.
     */
    public static double[] fieldSpawns(double ax, double az, double bx, double bz, double cx, double cz, double radius, double inset) {
        double dx = bx - ax, dz = bz - az;
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d < 1e-6) { dx = 1; dz = 0; d = 1; }
        double r = Math.max(1, radius - inset);
        double ux = dx / d, uz = dz / d;
        return new double[] {cx - ux * r, cz - uz * r, cx + ux * r, cz + uz * r};
    }
}
