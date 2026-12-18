package com.ashraf.encounter.boss;

/** Pure logic: is a dead boss ready to come back. No Minecraft classes, so JUnit can test it. */
public final class RespawnRule {
    private RespawnRule() {}

    /**
     * @param elapsedSeconds seconds since the kill (real or game time, as the definition says)
     * @param playersNearby living players within the definition's radius
     * @param dayTime the dimension's time of day in ticks (any value; taken modulo 24000)
     */
    public static boolean ready(RespawnDef d, long elapsedSeconds, int playersNearby, long dayTime) {
        if (!d.automatic() || elapsedSeconds < d.cooldownSeconds() || playersNearby < d.minPlayers()) return false;
        long t = Math.floorMod(dayTime, 24000L);
        boolean day = t < 13000;
        return switch (d.timeOfDay()) {
            case "day" -> day;
            case "night" -> !day;
            default -> true;
        };
    }
}
