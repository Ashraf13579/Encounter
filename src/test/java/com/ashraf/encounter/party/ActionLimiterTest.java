package com.ashraf.encounter.party;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class ActionLimiterTest {
    @Test void aBurstIsAllowedThenItRefillsOverTime() {
        ActionLimiter l = new ActionLimiter(3, 2);
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        assertTrue(l.tryAcquire(a, 0));
        assertTrue(l.tryAcquire(a, 0));
        assertTrue(l.tryAcquire(a, 0));
        assertFalse(l.tryAcquire(a, 0), "the fourth at once is refused");
        assertTrue(l.tryAcquire(b, 0), "each player has their own bucket");
        assertFalse(l.tryAcquire(a, 400), "0.8 of a token after 400 ms at 2 per second");
        assertTrue(l.tryAcquire(a, 600), "a whole token after 500 ms");
        assertTrue(l.tryAcquire(a, 100_000) && l.tryAcquire(a, 100_000) && l.tryAcquire(a, 100_000), "a long wait refills to capacity");
        assertFalse(l.tryAcquire(a, 100_000), "but never above it");
    }
}
