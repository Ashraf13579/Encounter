package com.ashraf.encounter.party;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class PartyProgressionTest {
    private static PartyProgression parse(String json) {
        return PartyProgression.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow(IllegalStateException::new);
    }

    private static String error(String json) {
        return PartyProgression.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).error().map(e -> e.message()).orElse("");
    }

    private static final String THREE = "{\"levels\":["
            + "{\"level\":2,\"xp\":100,\"perks\":[{\"type\":\"aura\",\"effect\":\"minecraft:speed\",\"radius\":10},{\"type\":\"party_xp_bonus\",\"amount\":0.1}]},"
            + "{\"level\":3,\"xp\":300,\"perks\":[{\"type\":\"aura\",\"effect\":\"minecraft:speed\",\"amplifier\":1,\"radius\":8},{\"type\":\"boss_loot_bonus\",\"amount\":0.7},"
            + "{\"type\":\"max_size_bonus\",\"amount\":1}]},"
            + "{\"level\":4,\"xp\":600,\"perks\":[{\"type\":\"boss_loot_bonus\",\"amount\":0.7},{\"type\":\"party_xp_bonus\",\"amount\":0.15},{\"type\":\"xp_bonus\",\"amount\":0.2,\"radius\":24}]}]}";

    @Test void theCurveGivesLevelsAtTheirThresholds() {
        PartyProgression p = parse(THREE);
        assertEquals(4, p.maxLevel());
        assertEquals(1, p.levelFor(0));
        assertEquals(1, p.levelFor(99));
        assertEquals(2, p.levelFor(100));
        assertEquals(2, p.levelFor(299));
        assertEquals(3, p.levelFor(300));
        assertEquals(4, p.levelFor(600));
        assertEquals(4, p.levelFor(Long.MAX_VALUE), "XP past the top stays at the top level");
        assertEquals(0, p.xpFor(1));
        assertEquals(100, p.xpFor(2));
        assertEquals(600, p.xpFor(4));
        assertEquals(600, p.xpFor(9), "above the top: the last threshold");
    }

    @Test void perksUnlockByLevelAndAddUp() {
        PartyProgression p = parse(THREE);
        assertEquals(0, p.perksAt(1).size());
        assertEquals(2, p.perksAt(2).size());
        assertEquals(5, p.perksAt(3).size());
        assertEquals(0.1, p.sum(3, "party_xp_bonus"), 1e-9);
        assertEquals(0.25, p.sum(4, "party_xp_bonus"), 1e-9, "the same bonus at two levels adds up (D17)");
        assertEquals(0.7, p.bossLootChance(3), 1e-9);
        assertEquals(1.0, p.bossLootChance(4), 1e-9, "the loot chance is capped at 1");
        assertEquals(0, p.sizeBonus(2));
        assertEquals(1, p.sizeBonus(4));
        assertEquals(0, p.xpBonusRadius(3), 1e-9);
        assertEquals(24, p.xpBonusRadius(4), 1e-9);
    }

    @Test void theSameAuraTwiceKeepsTheStrongestAndTheWidest() {
        PartyProgression p = parse(THREE);
        assertEquals(List.of(new PartyProgression.Aura("minecraft:speed", 0, 10)), p.auras(2));
        assertEquals(List.of(new PartyProgression.Aura("minecraft:speed", 1, 10)), p.auras(3), "amplifier 1 from level 3, radius 10 from level 2");
    }

    @Test void badFilesAreRefusedWithAReason() {
        assertTrue(error("{\"levels\":[{\"level\":3,\"xp\":10}]}").contains("2, 3, 4"), "levels start at 2");
        assertTrue(error("{\"levels\":[{\"level\":2,\"xp\":10},{\"level\":3,\"xp\":10}]}").contains("more total XP"), "thresholds must rise");
        assertTrue(error("{\"levels\":[{\"level\":2,\"xp\":0}]}").contains("more total XP"), "level 2 needs more than 0");
        assertTrue(error("{\"levels\":[{\"level\":2,\"xp\":10,\"perks\":[{\"type\":\"flying\"}]}]}").contains("not one of"), "unknown perk type");
        assertTrue(error("{\"levels\":[{\"level\":2,\"xp\":10,\"perks\":[{\"type\":\"aura\"}]}]}").contains("effect"), "aura without effect");
        assertTrue(error("{\"levels\":[{\"level\":2,\"xp\":10,\"perks\":[{\"type\":\"boss_loot_bonus\",\"amount\":1.5}]}]}").contains("at most 1"));
        assertTrue(error("{\"levels\":[{\"level\":2,\"xp\":10,\"perks\":[{\"type\":\"max_size_bonus\",\"amount\":0.5}]}]}").contains("whole number"));
        assertTrue(error("{\"levels\":[{\"level\":2,\"xp\":10,\"perks\":[{\"type\":\"party_xp_bonus\"}]}]}").contains("above 0"));
        assertTrue(error("{}").contains("levels"), "levels is required");
    }

    @Test void noLevelsMeansLevelOneForever() {
        PartyProgression p = parse("{\"levels\":[]}");
        assertEquals(1, p.maxLevel());
        assertEquals(1, p.levelFor(1_000_000));
        assertEquals(0, p.xp().kill(), "no XP numbers given: no XP");
        assertEquals(1, PartyProgression.NONE.levelFor(5));
    }

    /** The shipped file loads, has ten levels with a perk each, and the first perk comes within one evening of play together (D15). */
    @Test void theShippedProgressionLoadsAndTheFirstPerkComesInTheFirstEvening() throws Exception {
        PartyProgression p = parse(Files.readString(Path.of("src/main/resources/data/encounter/encounter/party/progression.json")));
        assertEquals(10, p.maxLevel());
        for (PartyProgression.Level l : p.levels()) assertTrue(!l.perks().isEmpty(), "level " + l.level() + " unlocks something");
        long firstPerkXp = p.levels().get(0).xp();
        long evening = 3 * 60L * p.xp().togetherPerMinute();   // three hours together, no kills at all
        assertTrue(firstPerkXp <= evening, "first perk at " + firstPerkXp + " XP, an evening together gives " + evening);
        assertEquals(2, p.xp().bossMinMembers());
        assertTrue(p.xp().killCapPerMinute() > 0, "the default has a kill cap so farms do not level parties");
    }
}
