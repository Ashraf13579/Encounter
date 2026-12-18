package com.ashraf.encounter.boss;

import java.util.List;

/** Pure logic: which phase is active for a health fraction. No Minecraft classes, so JUnit can test it. */
public final class PhaseSelector {
    private PhaseSelector() {}

    /**
     * @param hpBelow the {@code hp_below} percent of each phase, in file order
     * @param hpFraction health from 0 to 1
     * @return the index of the last phase whose threshold the health has reached, never below {@code minIndex}
     *         (a boss never goes back to an earlier phase when healed)
     */
    public static int phaseFor(List<Double> hpBelow, double hpFraction, int minIndex) {
        double percent = hpFraction * 100.0;
        int found = 0;
        for (int i = 0; i < hpBelow.size(); i++) {
            if (percent <= hpBelow.get(i)) found = Math.max(found, i);
        }
        return Math.max(found, Math.min(minIndex, hpBelow.size() - 1));
    }
}
