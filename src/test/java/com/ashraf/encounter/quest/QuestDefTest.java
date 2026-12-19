package com.ashraf.encounter.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class QuestDefTest {
    static final Path CHAIN = Path.of("src/main/resources/data/encounter/encounter/quest/hollow_king");

    static DataResult<QuestDef> parse(String json) {
        return QuestDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
    }

    static QuestDef ok(String json) { return parse(json).getOrThrow(IllegalStateException::new); }

    static String error(String json) {
        DataResult<QuestDef> r = parse(json);
        assertTrue(r.error().isPresent(), "should be refused: " + json);
        return r.error().get().message();
    }

    static QuestDef chain(String name) throws Exception { return ok(Files.readString(CHAIN.resolve(name + ".json"))); }

    @Test void theSmallestQuestLoadsWithDefaults() {
        QuestDef q = ok("""
                { "title": "Rats", "stages": [ { "objectives": [ { "type": "kill", "entity": "minecraft:silverfish", "count": 3 } ] } ] }""");
        assertFalse(q.party());
        assertFalse(q.repeatable());
        assertEquals(List.of(QuestDef.DEFAULT_BOARD), q.boards());
        assertEquals(3, q.stages().get(0).objectives().get(0).target());
        assertEquals("Slay silverfish", q.stages().get(0).objectives().get(0).label());
        assertEquals(QuestDef.Requires.NONE, q.requires());
    }

    @Test void theQuestsPartyRangeWinsOverTheServers() {
        String base = "{ \"title\": \"T\", \"party\": true, \"stages\": [ { \"objectives\": [ { \"type\": \"flag\", \"flag\": \"a:b\" } ] } ]";
        QuestDef open = ok(base + " }"), near = ok(base + ", \"party_range\": 32 }");
        assertEquals(0, open.rangeWith(0), "no limit by default");
        assertEquals(64, open.rangeWith(64), "the server's range");
        assertEquals(32, near.rangeWith(64), "the quest's own range wins");
        assertTrue(error(base + ", \"party_range\": -1 }").length() > 0);
    }

    @Test void repeatableIsFalseTrueOrSeconds() {
        String base = "{ \"title\": \"T\", \"stages\": [ { \"objectives\": [ { \"type\": \"flag\", \"flag\": \"a:b\" } ] } ], \"repeatable\": ";
        assertFalse(ok(base + "false }").repeatable());
        assertEquals(0, ok(base + "true }").cooldown());
        assertEquals(600, ok(base + "600 }").cooldown());
    }

    @Test void badObjectivesAreRefusedWithAReason() {
        String pre = "{ \"title\": \"T\", \"stages\": [ { \"objectives\": [ ", post = " ] } ] }";
        assertTrue(error(pre + "{ \"type\": \"fetch\" }" + post).contains("unknown objective type"));
        assertTrue(error(pre + "{ \"type\": \"kill\" }" + post).contains("exactly one of entity or tag"));
        assertTrue(error(pre + "{ \"type\": \"kill\", \"entity\": \"a:b\", \"tag\": \"c:d\" }" + post).contains("exactly one"));
        assertTrue(error(pre + "{ \"type\": \"collect\", \"item\": \"a:b\", \"count\": 0 }" + post).contains("count must be"));
        assertTrue(error(pre + "{ \"type\": \"reach\", \"pos\": [1, 2] }" + post).contains("[x, y, z]"));
        assertTrue(error(pre + "{ \"type\": \"reach\", \"near_boss\": \"a:b\", \"radius\": 0 }" + post).contains("radius"));
        assertTrue(error(pre + "{ \"type\": \"boss\" }" + post).contains("needs boss"));
        assertTrue(error(pre + "{ \"type\": \"flag\" }" + post).contains("needs flag"));
    }

    @Test void limitsHold() {
        assertTrue(error("{ \"title\": \"T\", \"stages\": [] }").contains("1 to 8 stages"));
        assertTrue(error("{ \"title\": \"\", \"stages\": [ { \"objectives\": [ { \"type\": \"flag\", \"flag\": \"a:b\" } ] } ] }").contains("title"));
        StringBuilder many = new StringBuilder();
        for (int i = 0; i < 9; i++) many.append(i == 0 ? "" : ",").append("{ \"type\": \"flag\", \"flag\": \"a:b\" }");
        assertTrue(error("{ \"title\": \"T\", \"stages\": [ { \"objectives\": [" + many + "] } ] }").contains("1 to 8 objectives"));
    }

    @Test void theHollowKingChainLoadsAndLinksUp() throws Exception {
        QuestDef court = chain("court"), audience = chain("audience"), shard = chain("shard");
        for (QuestDef q : List.of(court, audience, shard)) assertTrue(q.party(), q.title() + " is a party quest (D126)");
        assertEquals(2, court.stages().size());
        assertEquals("reach", court.stages().get(0).objectives().get(0).type());
        assertEquals("encounter:hollow_king", court.stages().get(0).objectives().get(0).nearBoss());
        assertEquals(4, court.stages().get(1).objectives().get(0).target());
        assertEquals(List.of("encounter:hollow_king/court"), audience.requires().quests());
        assertEquals("encounter:hollow_king", audience.stages().get(0).objectives().get(0).boss());
        assertEquals(List.of("encounter:hollow_king/audience"), shard.requires().quests());
        assertEquals("encounter:crown_shard", shard.stages().get(0).objectives().get(0).item());
        assertEquals(150, shard.rewards().partyXp());
        Set<String> ids = Set.of("encounter:hollow_king/court", "encounter:hollow_king/audience", "encounter:hollow_king/shard");
        Set<String> items = Set.of("encounter:crown_shard", "minecraft:golden_apple");
        for (QuestDef q : List.of(court, audience, shard)) assertNull(QuestChecks.warning(q, ids, items::contains), q.title());
    }

    @Test void theSchemaAgreesWithTheCode() throws Exception {
        var schema = JsonParser.parseString(Files.readString(Path.of("docs/quest.schema.json"))).getAsJsonObject();
        var types = schema.getAsJsonObject("$defs").getAsJsonObject("objective").getAsJsonObject("properties").getAsJsonObject("type").getAsJsonArray("enum");
        List<String> listed = new java.util.ArrayList<>();
        types.forEach(t -> listed.add(t.getAsString()));
        assertEquals(QuestDef.TYPES, listed, "objective types in docs/quest.schema.json");
        var stages = schema.getAsJsonObject("properties").getAsJsonObject("stages");
        assertEquals(QuestDef.MAX_STAGES, stages.get("maxItems").getAsInt());
        assertEquals(QuestDef.MAX_OBJECTIVES, stages.getAsJsonObject("items").getAsJsonObject("properties").getAsJsonObject("objectives").get("maxItems").getAsInt());
    }

    @Test void aTalkObjectiveNeedsAnNpc() {
        assertTrue(error("""
                { "title": "T", "stages": [ { "objectives": [ { "type": "talk" } ] } ] }""").contains("needs npc"));
        QuestDef q = ok("""
                { "title": "T", "stages": [ { "objectives": [ { "type": "talk", "npc": "encounter:hollow_herald", "node": "lore" } ] } ] }""");
        assertEquals("Talk to hollow herald", q.stages().get(0).objectives().get(0).label());
        assertEquals(1, q.stages().get(0).objectives().get(0).target());
    }

    @Test void checksNameWhatIsMissing() throws Exception {
        assertEquals("requires quest encounter:hollow_king/court, which is not loaded",
                QuestChecks.warning(chain("audience"), Set.of(), s -> true));
        assertEquals("objective item encounter:crown_shard does not exist",
                QuestChecks.warning(chain("shard"), Set.of("encounter:hollow_king/audience"), s -> false));
    }
}
