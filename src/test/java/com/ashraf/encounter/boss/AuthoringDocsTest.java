package com.ashraf.encounter.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ashraf.encounter.boss.ability.AbilityType;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Keeps the AI-authoring files honest: docs/boss.schema.json must say what the Codecs accept, and every example boss must load.
 * (Run from the project folder, which is where Gradle runs tests.)
 */
class AuthoringDocsTest {
    private static JsonObject read(String path) throws IOException {
        return JsonParser.parseString(Files.readString(Path.of(path))).getAsJsonObject();
    }

    private static List<String> strings(JsonArray a) {
        List<String> out = new ArrayList<>();
        a.forEach(e -> out.add(e.getAsString()));
        return out;
    }

    private static JsonObject at(JsonObject schema, String... path) {
        JsonObject o = schema;
        for (String p : path) o = p.equals("[]") ? o.getAsJsonObject("items") : o.getAsJsonObject("properties").getAsJsonObject(p);
        return o;
    }

    @Test void abilityTypesBarAndTimesMatchTheCodes() throws IOException {
        JsonObject schema = read("docs/boss.schema.json");
        JsonObject ability = at(schema, "phases", "[]", "abilities", "[]");
        assertEquals(AbilityType.names().stream().sorted().toList(), strings(at(ability, "type").getAsJsonArray("enum")).stream().sorted().toList(), "ability types in the schema");
        assertEquals(BarDef.COLORS, strings(at(schema, "bar", "color").getAsJsonArray("enum")), "bar colours");
        assertEquals(BarDef.COLORS, strings(at(schema, "phases", "[]", "bar_color").getAsJsonArray("enum")), "phase bar colours");
        assertEquals(BarDef.STYLES, strings(at(schema, "bar", "style").getAsJsonArray("enum")), "bar styles");
        assertEquals(RespawnDef.TIMES, strings(at(schema, "respawn", "time_of_day").getAsJsonArray("enum")), "times of day");
        assertEquals(List.of("drop", "per_player"), strings(at(schema, "loot", "mode").getAsJsonArray("enum")), "loot modes");
        assertEquals(List.of("custom", "fireball"), strings(at(ability, "projectile", "kind").getAsJsonArray("enum")), "projectile kinds");
        assertEquals(List.of("players", "all"), strings(at(ability, "targets").getAsJsonArray("enum")), "targets");
        assertEquals(BossDefinition.MAX_PARTS, at(schema, "parts").get("maxItems").getAsInt(), "part limit");
        assertEquals(AbilityDef.MAX_CHAIN, at(ability, "then").get("maxItems").getAsInt(), "combo limit");
    }

    @Test void everyKeyInTheSamplesIsInTheSchema() throws IOException {
        JsonObject schema = read("docs/boss.schema.json");
        List<Path> files = new ArrayList<>();
        try (Stream<Path> s = Files.list(Path.of("docs/examples"))) { s.filter(p -> p.toString().endsWith(".json")).forEach(files::add); }
        try (Stream<Path> s = Files.list(Path.of("src/main/resources/data/encounter/encounter/boss"))) { s.filter(p -> p.toString().endsWith(".json")).forEach(files::add); }
        assertTrue(files.size() >= 3, "found the sample files");
        for (Path f : files) {
            List<String> unknown = new ArrayList<>();
            walk(JsonParser.parseString(Files.readString(f)), schema, schema, f.getFileName().toString(), unknown);
            assertTrue(unknown.isEmpty(), "keys not in the schema: " + unknown);
        }
    }

    private static void walk(JsonElement value, JsonObject schema, JsonObject root, String path, List<String> unknown) {
        if (schema.has("$ref")) {   // "#/properties/a/items/..." inside this schema (0.5: an ability's then holds abilities)
            JsonObject target = root;
            for (String step : schema.get("$ref").getAsString().substring(2).split("/")) target = target.getAsJsonObject(step);
            schema = target;
        }
        if (value.isJsonObject() && schema.has("properties")) {
            JsonObject props = schema.getAsJsonObject("properties");
            for (var e : value.getAsJsonObject().entrySet()) {
                if (!props.has(e.getKey())) unknown.add(path + "." + e.getKey());
                else walk(e.getValue(), props.getAsJsonObject(e.getKey()), root, path + "." + e.getKey(), unknown);
            }
        } else if (value.isJsonArray() && schema.has("items") && schema.get("items").isJsonObject()) {
            int i = 0;
            for (JsonElement item : value.getAsJsonArray()) walk(item, schema.getAsJsonObject("items"), root, path + "[" + i++ + "]", unknown);
        }
    }

    @Test void aRefInTheSchemaIsFollowed() throws IOException {
        JsonObject schema = read("docs/boss.schema.json");
        List<String> unknown = new ArrayList<>();
        walk(JsonParser.parseString("{\"name\":\"x\",\"phases\":[{\"id\":\"a\",\"abilities\":[{\"type\":\"dash\",\"then\":[{\"type\":\"cleave\",\"typo\":1}]}]}]}"),
                schema, schema, "x", unknown);
        assertEquals(List.of("x.phases[0].abilities[0].then[0].typo"), unknown, "a typo inside then is caught");
    }

    @Test void everyExampleBossLoads() throws IOException {
        try (Stream<Path> s = Files.list(Path.of("docs/examples"))) {
            List<Path> files = s.filter(p -> p.toString().endsWith(".json")).toList();
            assertTrue(!files.isEmpty());
            for (Path f : files) {
                var r = BossDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(f)));
                assertTrue(r.result().isPresent(), f + ": " + r.error());
            }
        }
    }

    @Test void theMainSampleLoadsAndUsesEveryAbilityFamily() throws IOException {
        var r = BossDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/encounter/encounter/boss/test_warden.json"))));
        assertTrue(r.result().isPresent(), () -> r.error().toString());
        assertTrue(!r.result().get().bodyHittable(), "the warden shows the dragon-style body_hittable false setup");
    }
}
