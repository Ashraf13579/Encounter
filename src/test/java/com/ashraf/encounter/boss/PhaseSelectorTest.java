package com.ashraf.encounter.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class PhaseSelectorTest {
    private static final List<Double> T = List.of(100.0, 60.0, 25.0);

    @Test void fullHealthIsFirstPhase() { assertEquals(0, PhaseSelector.phaseFor(T, 1.0, 0)); }
    @Test void justAboveThresholdStays() { assertEquals(0, PhaseSelector.phaseFor(T, 0.61, 0)); }
    @Test void atThresholdEnters() { assertEquals(1, PhaseSelector.phaseFor(T, 0.60, 0)); }
    @Test void lowHealthIsLastPhase() { assertEquals(2, PhaseSelector.phaseFor(T, 0.10, 0)); }
    @Test void healingNeverGoesBack() { assertEquals(2, PhaseSelector.phaseFor(T, 0.90, 2)); }
    @Test void minIndexClampedToLastPhase() { assertEquals(2, PhaseSelector.phaseFor(T, 1.0, 9)); }
}
