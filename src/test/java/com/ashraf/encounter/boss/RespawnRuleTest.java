package com.ashraf.encounter.boss;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RespawnRuleTest {
    private static RespawnDef d(long cooldown, int minPlayers, String time) { return new RespawnDef(cooldown, true, minPlayers, 64, time); }

    @Test void neverRespawnsWhenDisabled() { assertFalse(RespawnRule.ready(RespawnDef.NEVER, 999999, 5, 0)); }
    @Test void waitsForTheCooldown() {
        assertFalse(RespawnRule.ready(d(100, 0, "any"), 99, 0, 0));
        assertTrue(RespawnRule.ready(d(100, 0, "any"), 100, 0, 0));
    }
    @Test void needsEnoughPlayersNearby() {
        assertFalse(RespawnRule.ready(d(0, 2, "any"), 10, 1, 0));
        assertTrue(RespawnRule.ready(d(0, 2, "any"), 10, 2, 0));
    }
    @Test void dayAndNightRules() {
        assertTrue(RespawnRule.ready(d(0, 0, "day"), 0, 0, 6000));
        assertFalse(RespawnRule.ready(d(0, 0, "day"), 0, 0, 18000));
        assertTrue(RespawnRule.ready(d(0, 0, "night"), 0, 0, 18000));
        assertFalse(RespawnRule.ready(d(0, 0, "night"), 0, 0, 6000));
        assertTrue(RespawnRule.ready(d(0, 0, "night"), 0, 0, 24000 * 5 + 15000), "time wraps every day");
    }
}
