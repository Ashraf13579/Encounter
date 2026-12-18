package com.ashraf.encounter.party;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ashraf.encounter.party.PartyXp.Spot;
import java.util.List;
import org.junit.jupiter.api.Test;

class PartyXpTest {
    private static Spot at(double x) { return new Spot("minecraft:overworld", x, 64, 0); }

    @Test void togetherNeedsTwoMembersWithinTheRadiusInTheSameWorld() {
        assertFalse(PartyXp.together(List.of(at(0)), 64), "one player alone is never together");
        assertTrue(PartyXp.together(List.of(at(0), at(64)), 64), "exactly on the radius counts");
        assertFalse(PartyXp.together(List.of(at(0), at(64.5)), 64));
        assertFalse(PartyXp.together(List.of(at(0), new Spot("minecraft:the_nether", 0, 64, 0)), 64), "the same coordinates in another dimension are not together");
        assertTrue(PartyXp.together(List.of(at(0), at(500), at(530)), 64), "any pair is enough");
    }

    @Test void anyNearLooksOnlyAtTheOthers() {
        assertFalse(PartyXp.anyNear(at(0), List.of(), 32));
        assertTrue(PartyXp.anyNear(at(0), List.of(at(100), at(20)), 32));
        assertFalse(PartyXp.anyNear(at(0), List.of(at(33)), 32));
    }

    @Test void bossXpNeedsEnoughMembersAndGrowsWithHealth() {
        PartyProgression.XpRules r = new PartyProgression.XpRules(0, 64, 0, 32, 0, 100, 0.2, 2);
        assertEquals(0, PartyXp.bossXp(r, 1, 300), "one member alone: nothing");
        assertEquals(160, PartyXp.bossXp(r, 2, 300));
        assertEquals(160, PartyXp.bossXp(r, 5, 300), "more members do not multiply it");
        assertEquals(300, PartyXp.bossXp(r, 2, 1000));
    }

    @Test void thePartyXpBonusRoundsHalfUp() {
        assertEquals(10, PartyXp.withBonus(10, 0));
        assertEquals(11, PartyXp.withBonus(10, 0.1));
        assertEquals(3, PartyXp.withBonus(2, 0.25), "2.5 rounds up");
        assertEquals(0, PartyXp.withBonus(0, 0.5));
        assertEquals(0, PartyXp.withBonus(-5, 0.5), "never negative");
    }

    @Test void theKillCapLimitsXpPerMinute() {
        assertEquals(5, PartyXp.underKillCap(100, 5, 0), "0 means no cap");
        assertEquals(5, PartyXp.underKillCap(30, 5, 40));
        assertEquals(2, PartyXp.underKillCap(38, 5, 40), "only what is left");
        assertEquals(0, PartyXp.underKillCap(40, 5, 40));
        assertEquals(0, PartyXp.underKillCap(45, 5, 40));
    }

    @Test void vanillaXpBonusKeepsTheFractionAsAChance() {
        assertEquals(15, PartyXp.vanillaXpWithBonus(10, 0.5, 0.99));
        assertEquals(3, PartyXp.vanillaXpWithBonus(3, 0.1, 0.5), "3.3: the 0.3 is a 30% chance; roll 0.5 misses");
        assertEquals(4, PartyXp.vanillaXpWithBonus(3, 0.1, 0.1), "roll 0.1 hits");
        assertEquals(7, PartyXp.vanillaXpWithBonus(7, 0, 0.0), "no bonus, no change");
        assertEquals(0, PartyXp.vanillaXpWithBonus(0, 1, 0.0));
    }
}
