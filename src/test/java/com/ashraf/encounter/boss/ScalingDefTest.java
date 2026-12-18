package com.ashraf.encounter.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ScalingDefTest {
    @Test void onePlayerIsNoChange() { assertEquals(1.0, ScalingDef.multiplier(0.5, 1, 6)); }
    @Test void zeroPlayersCountsAsOne() { assertEquals(1.0, ScalingDef.multiplier(0.5, 0, 6)); }
    @Test void fiftyPercentPerExtraPlayer() { assertEquals(2.0, ScalingDef.multiplier(0.5, 3, 6)); }
    @Test void cappedAtMaxPlayers() { assertEquals(3.5, ScalingDef.multiplier(0.5, 20, 6)); }
    @Test void zeroPerPlayerNeverScales() { assertEquals(1.0, ScalingDef.multiplier(0.0, 5, 6)); }
}
