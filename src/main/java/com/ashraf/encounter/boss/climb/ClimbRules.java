package com.ashraf.encounter.boss.climb;

/**
 * Pure logic of climbing (D31, D44), no Minecraft classes: which grip a jump reaches, which grip a hop goes to, and stamina.
 * Grip positions are world coordinates as {@code double[3]}; {@code taken[i]} is true when another player holds grip i (one per grip).
 */
public final class ClimbRules {
    private ClimbRules() {}

    /** The free grip nearest to {@code at} within {@code reach} blocks, or -1. */
    public static int grab(double[][] grips, boolean[] taken, double[] at, double reach) {
        int best = -1;
        double bestD = reach * reach;
        for (int i = 0; i < grips.length; i++) {
            if (grips[i] == null || (taken != null && i < taken.length && taken[i])) continue;
            double d = dist2(grips[i], at);
            if (d <= bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    /**
     * The direction a climber wants to hop, from their input and where they look: forward ({@code forward} > 0) is up, back is down,
     * strafe left/right ({@code strafe} > 0 is left, as Minecraft's input) is sideways across their view. Null when there is no input.
     */
    public static double[] hopDirection(float forward, float strafe, float yawDegrees) {
        if (Math.abs(forward) < 0.3F && Math.abs(strafe) < 0.3F) return null;
        double r = Math.toRadians(yawDegrees);
        double lx = Math.cos(r), lz = Math.sin(r);   // the player's left, as Minecraft's strafe
        double x = lx * Math.signum(strafe) * (Math.abs(strafe) < 0.3F ? 0 : 1);
        double z = lz * Math.signum(strafe) * (Math.abs(strafe) < 0.3F ? 0 : 1);
        double y = Math.abs(forward) < 0.3F ? 0 : Math.signum(forward);
        double len = Math.sqrt(x * x + y * y + z * z);
        return new double[] {x / len, y / len, z / len};
    }

    /**
     * The grip a hop from {@code from} in direction {@code dir} lands on: a free grip within {@code maxHop} blocks whose direction from
     * here is within 60 degrees of {@code dir}; among those the best aligned, nearer ones first when equally aligned. -1 if none.
     */
    public static int hop(double[][] grips, boolean[] taken, int from, double[] dir, double maxHop) {
        if (dir == null || from < 0 || from >= grips.length || grips[from] == null) return -1;
        int best = -1;
        double bestScore = -1e9;
        for (int i = 0; i < grips.length; i++) {
            if (i == from || grips[i] == null || (taken != null && i < taken.length && taken[i])) continue;
            double dx = grips[i][0] - grips[from][0], dy = grips[i][1] - grips[from][1], dz = grips[i][2] - grips[from][2];
            double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 1e-6 || len > maxHop) continue;
            double cos = (dx * dir[0] + dy * dir[1] + dz * dir[2]) / len;
            if (cos < 0.5) continue;
            double score = cos - 0.05 * len;
            if (score > bestScore) {
                bestScore = score;
                best = i;
            }
        }
        return best;
    }

    /** Stamina after one tick of holding on: {@code drain} per second, times {@code shakeDrain} while the boss shakes. Never below 0. */
    public static double holdTick(double stamina, ClimbDef c, boolean shaking) {
        return Math.max(0, stamina - c.drain() / 20.0 * (shaking ? c.shakeDrain() : 1.0));
    }

    /** Stamina after one tick on the ground: {@code regen} per second back, up to full. */
    public static double restTick(double stamina, ClimbDef c) {
        return Math.min(c.stamina(), stamina + c.regen() / 20.0);
    }

    /** May a player with this much stamina grab? */
    public static boolean canGrab(double stamina, ClimbDef c) {
        return stamina >= c.minGrab() && stamina > 0;
    }

    /**
     * The shake lands: a climber who braces (holds jump) keeps the grip if they can pay {@code cost} (a fraction of the full bar);
     * returns the stamina left, or -1 when they are thrown.
     */
    public static double shake(double stamina, ClimbDef c, boolean bracing, double cost) {
        double pay = Math.max(0, cost) * c.stamina();
        if (!bracing || stamina <= pay) return -1;
        return stamina - pay;
    }

    static double dist2(double[] a, double[] b) {
        double dx = a[0] - b[0], dy = a[1] - b[1], dz = a[2] - b[2];
        return dx * dx + dy * dy + dz * dz;
    }
}
