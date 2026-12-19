package com.ashraf.encounter.dialogue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ashraf.encounter.npc.NpcDef;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DialogueTest {
    static final Path HERALD = Path.of("src/main/resources/data/encounter/encounter/dialogue/hollow_king/herald.json");
    static final Path PRESET = Path.of("src/main/resources/data/encounter/encounter/npc/hollow_herald.json");

    static <T> DataResult<T> parse(Codec<T> c, String json) { return c.parse(JsonOps.INSTANCE, JsonParser.parseString(json)); }

    static DialogueDef ok(String json) { return parse(DialogueDef.CODEC, json).getOrThrow(IllegalStateException::new); }

    static String error(String json) {
        DataResult<DialogueDef> r = parse(DialogueDef.CODEC, json);
        assertTrue(r.error().isPresent(), "should be refused: " + json);
        return r.error().get().message();
    }

    /** Facts set by hand. */
    static final class F implements DialogueLogic.Facts {
        final Set<String> flags = new HashSet<>();
        final Map<String, Set<String>> quests = new HashMap<>();
        final Map<String, Integer> factions = new HashMap<>();
        int level;
        boolean party;

        @Override public boolean hasFlag(String f) { return flags.contains(f); }
        @Override public Set<String> questStates(String id) { return quests.getOrDefault(id, Set.of("not_done")); }
        @Override public int factionPoints(String f) { return factions.getOrDefault(f, 0); }
        @Override public int partyLevel() { return level; }
        @Override public boolean inParty() { return party; }
    }

    @Test void theShippedHeraldAndPresetLoad() throws Exception {
        DialogueDef d = ok(Files.readString(HERALD));
        assertEquals("start", d.start());
        assertTrue(d.nodes().size() > 10);
        NpcDef n = parse(NpcDef.CODEC, Files.readString(PRESET)).getOrThrow(IllegalStateException::new);
        assertEquals("encounter:hollow_king/herald", n.dialogue());
        assertTrue(n.ghost());
        assertTrue(Files.exists(Path.of("src/main/resources/assets/encounter/textures/entity/npc/hollow_herald.png")), "the herald's skin");
    }

    @Test void theHeraldFollowsTheChain() throws Exception {
        DialogueDef d = ok(Files.readString(HERALD));
        F f = new F();
        assertEquals("no_party", DialogueLogic.enter(d, "start", f), "alone: come back with a party");
        f.party = true;
        assertEquals("start", DialogueLogic.enter(d, "start", f), "in a party, nothing begun: the greeting");
        f.quests.put("encounter:hollow_king/court", Set.of("active", "not_done"));
        assertEquals("court_wait", DialogueLogic.enter(d, "start", f));
        f.quests.put("encounter:hollow_king/court", Set.of("done"));
        f.quests.put("encounter:hollow_king/audience", Set.of("available", "not_done"));
        assertEquals("audience_offer", DialogueLogic.enter(d, "start", f));
        f.quests.put("encounter:hollow_king/audience", Set.of("done"));
        f.quests.put("encounter:hollow_king/shard", Set.of("active", "not_done"));
        assertEquals("shard_wait", DialogueLogic.enter(d, "start", f));
        f.quests.put("encounter:hollow_king/shard", Set.of("active", "turn_in", "not_done"));
        assertEquals("shard_turn_in", DialogueLogic.enter(d, "start", f));
        f.party = false;
        f.quests.put("encounter:hollow_king/shard", Set.of("done"));
        assertEquals("farewell", DialogueLogic.enter(d, "start", f), "done, even after leaving the party");
    }

    @Test void conditionsAreAllAnd() {
        F f = new F();
        DialogueDef.Condition c = new DialogueDef.Condition(List.of("a:x"), List.of("a:y"), List.of(), List.of(
                new com.ashraf.encounter.quest.QuestDef.FactionRange("a:f", 10, 20)), 2, java.util.Optional.of(true));
        assertFalse(DialogueLogic.holds(c, f));
        f.flags.add("a:x");
        f.factions.put("a:f", 15);
        f.level = 2;
        f.party = true;
        assertTrue(DialogueLogic.holds(c, f));
        f.flags.add("a:y");
        assertFalse(DialogueLogic.holds(c, f), "not_flags");
        f.flags.remove("a:y");
        f.factions.put("a:f", 25);
        assertFalse(DialogueLogic.holds(c, f), "faction above max");
        assertTrue(DialogueLogic.holds(DialogueDef.Condition.ALWAYS, new F()));
    }

    @Test void hiddenChoicesKeepTheirIndexes() {
        DialogueDef d = ok("""
                { "start": "a", "nodes": { "a": { "pages": ["hi"], "choices": [
                  { "text": "secret", "if": { "flags": ["m:k"] } }, { "text": "open" }, { "text": "also" } ] } } }""");
        F f = new F();
        assertEquals(List.of(1, 2), DialogueLogic.visibleChoices(d.nodes().get("a"), f));
        f.flags.add("m:k");
        assertEquals(List.of(0, 1, 2), DialogueLogic.visibleChoices(d.nodes().get("a"), f));
    }

    @Test void redirectLoopsStop() {
        DialogueDef d = ok("""
                { "start": "a", "nodes": { "a": { "pages": ["a"], "redirect": [ { "goto": "b" } ] },
                                           "b": { "pages": ["b"], "redirect": [ { "goto": "a" } ] } } }""");
        String at = DialogueLogic.enter(d, "a", new F());
        assertTrue(at.equals("a") || at.equals("b"), "ends somewhere, does not hang: " + at);
    }

    @Test void mistakesAreRefusedWithAReason() {
        assertTrue(error("""
                { "start": "x", "nodes": { "a": { "pages": ["a"] } } }""").contains("start node 'x'"));
        assertTrue(error("""
                { "start": "a", "nodes": { "a": { "pages": ["a"], "choices": [ { "text": "go", "goto": "nowhere" } ] } } }""").contains("'nowhere'"));
        assertTrue(error("""
                { "start": "a", "nodes": { "a": { "pages": ["a"], "choices": [ { "text": "go", "actions": [ { "type": "fly" } ] } ] } } }""").contains("unknown action type"));
        assertTrue(error("""
                { "start": "a", "nodes": { "a": { "pages": ["a"], "choices": [ { "text": "go", "actions": [ { "type": "accept" } ] } ] } } }""").contains("needs quest"));
        assertTrue(error("""
                { "start": "a", "nodes": { "a": { "pages": ["a"], "choices": [ { "text": "go", "if": { "quests": [ { "id": "q:q", "state": "maybe" } ] } } ] } } }""").contains("unknown quest state"));
        assertTrue(error("""
                { "start": "end", "nodes": { "end": { "pages": ["a"] } } }""").contains("reserved"));
        assertTrue(error("""
                { "start": "a", "nodes": { "a": { } } }""").contains("needs pages"));
        StringBuilder many = new StringBuilder("{ \"start\": \"a\", \"nodes\": { \"a\": { \"pages\": [\"a\"], \"choices\": [");
        for (int i = 0; i < 7; i++) many.append(i == 0 ? "" : ",").append("{ \"text\": \"c").append(i).append("\" }");
        assertTrue(error(many.append("] } } }").toString()).contains("at most 6 choices"));
        assertTrue(parse(NpcDef.CODEC, """
                { "name": "Bob", "model": "dragon" }""").error().get().message().contains("unknown model"));
    }

    @Test void playerNameIsFilledIn() {
        assertEquals("Hello, Steve. Bye, Steve.", DialogueLogic.fill("Hello, {player}. Bye, {player}.", "Steve"));
    }

    @Test void theSchemaAgreesWithTheCode() throws Exception {
        var schema = JsonParser.parseString(Files.readString(Path.of("docs/dialogue.schema.json"))).getAsJsonObject();
        var defs = schema.getAsJsonObject("$defs");
        List<String> actions = new java.util.ArrayList<>(), states = new java.util.ArrayList<>();
        defs.getAsJsonObject("action").getAsJsonObject("properties").getAsJsonObject("type").getAsJsonArray("enum").forEach(e -> actions.add(e.getAsString()));
        defs.getAsJsonObject("quest_state").getAsJsonObject("properties").getAsJsonObject("state").getAsJsonArray("enum").forEach(e -> states.add(e.getAsString()));
        assertEquals(DialogueDef.ACTIONS, actions);
        assertEquals(DialogueDef.STATES, states);
        assertEquals(DialogueDef.MAX_NODES, schema.getAsJsonObject("properties").getAsJsonObject("nodes").get("maxProperties").getAsInt());
        var node = defs.getAsJsonObject("node").getAsJsonObject("properties");
        assertEquals(DialogueDef.MAX_PAGES, node.getAsJsonObject("pages").get("maxItems").getAsInt());
        assertEquals(DialogueDef.MAX_CHOICES, node.getAsJsonObject("choices").get("maxItems").getAsInt());
    }
}
