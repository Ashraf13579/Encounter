package com.ashraf.encounter.party;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PartyTextTest {
    @Test void ageReadsLikeASentence() {
        assertEquals("less than a minute", PartyText.age(59_000));
        assertEquals("1 minute", PartyText.age(60_000));
        assertEquals("59 minutes", PartyText.age(59 * 60_000L));
        assertEquals("1 hour", PartyText.age(60 * 60_000L));
        assertEquals("23 hours", PartyText.age(23 * 3_600_000L + 59 * 60_000L));
        assertEquals("3 days", PartyText.age(3 * 86_400_000L + 5));
        assertEquals("less than a minute", PartyText.age(-10), "a clock going backwards shows no negative age");
    }

    @Test void perksDescribeThemselves() {
        assertEquals("Speed I aura (16 blocks)", PartyText.describe(new PartyProgression.PerkDef("aura", "minecraft:speed", 0, 16, 0, "")));
        assertEquals("Night Vision II aura (8.5 blocks)", PartyText.describe(new PartyProgression.PerkDef("aura", "minecraft:night_vision", 1, 8.5, 0, "")));
        assertEquals("15% chance of extra boss loot", PartyText.describe(new PartyProgression.PerkDef("boss_loot_bonus", "", 0, 16, 0.15, "")));
        assertEquals("+10% party XP", PartyText.describe(new PartyProgression.PerkDef("party_xp_bonus", "", 0, 16, 0.1, "")));
        assertEquals("+1 party slot", PartyText.describe(new PartyProgression.PerkDef("max_size_bonus", "", 0, 16, 1, "")));
        assertEquals("+2 party slots", PartyText.describe(new PartyProgression.PerkDef("max_size_bonus", "", 0, 16, 2, "")));
        assertEquals("+10% experience near party", PartyText.describe(new PartyProgression.PerkDef("xp_bonus", "", 0, 32, 0.1, "")));
        assertEquals("Swift Feet", PartyText.describe(new PartyProgression.PerkDef("aura", "minecraft:speed", 0, 16, 0, "Swift Feet")), "a name from the file wins");
    }

    @Test void romanNumerals() {
        assertEquals("I", PartyText.roman(1));
        assertEquals("X", PartyText.roman(10));
        assertEquals("11", PartyText.roman(11));
    }
}
