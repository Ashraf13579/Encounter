package com.ashraf.encounter.party;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Pure rate limit for party screen actions (CLAUDE.md: rate-limit client intents). A token bucket per player: {@code capacity} actions
 * at once, refilled at {@code perSecond}. A player clicking normally never meets it; a modified client spamming packets does.
 */
public final class ActionLimiter {
    private final int capacity;
    private final double perSecond;
    private final Map<UUID, double[]> buckets = new HashMap<>();   // [tokens, last refill ms]

    public ActionLimiter(int capacity, double perSecond) {
        this.capacity = Math.max(1, capacity);
        this.perSecond = Math.max(0.01, perSecond);
    }

    /** True if the player may act now (and uses one token). */
    public synchronized boolean tryAcquire(UUID player, long nowMs) {
        double[] b = buckets.computeIfAbsent(player, k -> new double[]{capacity, nowMs});
        b[0] = Math.min(capacity, b[0] + Math.max(0, nowMs - b[1]) / 1000.0 * perSecond);
        b[1] = nowMs;
        if (b[0] < 1) return false;
        b[0] -= 1;
        return true;
    }

    public synchronized void forget(UUID player) {
        buckets.remove(player);
    }
}
