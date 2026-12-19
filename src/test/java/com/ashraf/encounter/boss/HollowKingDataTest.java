package com.ashraf.encounter.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The Hollow King's data (D62 to D64) and the 0.5 format additions (D75 to D77: {@code cleave} with {@code angle}, {@code then}, {@code on_reset}).
 * The fairness rules here are the ones the fight was designed to (written in docs/VERSION_0.5.md D78): every attack warns long enough
 * to react, every combo ends with Kingsfall (a jump), the crown is only for climbers and the heart opens only in the last phase.
 */
class HollowKingDataTest {
    private static final String BOSS = "src/main/resources/data/encounter/encounter/boss/hollow_king.json";

    private static BossDefinition king() throws IOException {
        var r = BossDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(BOSS))));
        assertTrue(r.result().isPresent(), () -> r.error().toString());
        return r.result().get();
    }

    private static AbilityDef ability(String json) {
        var r = AbilityDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
        return r.result().orElse(null);
    }

    private static PartDef part(BossDefinition d, String id) {
        return d.parts().stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow(() -> new AssertionError("no part " + id));
    }

    private static List<AbilityDef> all(PhaseDef p) {
        List<AbilityDef> out = new ArrayList<>();
        for (AbilityDef a : p.abilities()) {
            out.add(a);
            out.addAll(a.then());
        }
        return out;
    }

    @Test void threePhasesAtTheDesignedThresholds() throws IOException {
        BossDefinition d = king();
        assertEquals(List.of("duel", "court", "hollow"), d.phases().stream().map(PhaseDef::id).toList());
        assertEquals(List.of(100.0, 65.0, 30.0), d.thresholds());
        assertEquals(BossDefinition.MAX_PARTS, d.parts().size(), "every part slot used");
        assertTrue(d.usesBones(), "parts and grips follow the rig");
        assertEquals("per_player", d.loot().mode());
        assertTrue(d.loot().entries().stream().anyMatch(e -> e.item().equals("encounter:crown_shard") && e.chance() == 1.0), "every participant gets a Crown Shard");
    }

    @Test void weakPointsAsDesigned() throws IOException {
        BossDefinition d = king();
        PartDef crown = part(d, "crown");
        assertTrue(crown.climbOnly() && crown.multiplier() == 2.5 && crown.hp() == 0, "crown: 2.5x, climbers only, never breaks");
        PartDef heart = part(d, "heart");
        assertEquals(List.of("hollow"), heart.exposedIn());
        assertTrue(heart.multiplier() == 3.0 && heart.closedMultiplier() < 0.5, "heart: 3x only in the hollow, armour before");
        for (String side : List.of("right_pauldron", "left_pauldron")) {
            PartDef p = part(d, side);
            assertTrue(p.hp() > 0 && p.breakSlow() > 0 && p.exposedIn().equals(List.of("court", "hollow")), side + ": breakable from the court on, slows");
        }
        assertTrue(d.climb().points().stream().map(g -> g.id()).toList().containsAll(List.of("back_low", "back_high", "right_shoulder", "left_shoulder", "crown")),
                "grips up the back to the shoulders and the crown");
    }

    @Test void eachPhaseHasItsAttacks() throws IOException {
        BossDefinition d = king();
        List<String> duel = d.phases().get(0).abilities().stream().map(AbilityDef::type).toList();
        assertTrue(duel.containsAll(List.of("cleave", "dash", "leap", "shield")) && !duel.contains("shake_off"), "duel: sword only, no shaking off yet: " + duel);
        List<String> court = d.phases().get(1).abilities().stream().map(AbilityDef::type).toList();
        assertTrue(court.containsAll(List.of("cleave", "summon", "beam", "shake_off")), "court: " + court);
        List<String> hollow = d.phases().get(2).abilities().stream().map(AbilityDef::type).toList();
        assertTrue(hollow.containsAll(List.of("cleave", "teleport", "beam", "shake_off")), "hollow: " + hollow);
        for (PhaseDef p : d.phases())
            for (AbilityDef a : p.abilities())
                if (a.type().equals("beam")) assertTrue(a.atTarget(), "a 5-block King's beam must aim down at the players (at_target)");
    }

    @Test void everyComboEndsWithKingsfallAndOnlyInTheHollow() throws IOException {
        BossDefinition d = king();
        int combos = 0;
        for (PhaseDef p : d.phases()) {
            for (AbilityDef a : p.abilities()) {
                if (a.then().isEmpty()) continue;
                combos++;
                assertEquals("hollow", p.id(), "combos come in the last phase");
                assertEquals("shockwave", a.then().get(a.then().size() - 1).type(), "a combo ends with Kingsfall, the shockwave you jump");
            }
        }
        assertEquals(2, combos);
    }

    @Test void telegraphsAreLongEnoughToReact() throws IOException {
        BossDefinition d = king();
        for (PhaseDef p : d.phases()) {
            for (AbilityDef a : all(p)) {
                int floor = switch (a.type()) {
                    case "shockwave" -> 24;          // a jump needs a closing ring to time it
                    case "beam", "leap" -> 20;       // long lines and jumps to your spot: time to reach cover or step aside
                    case "shield" -> 0;              // harmless
                    default -> 14;                   // 0.7 s: about two blocks of sprint after a human reaction
                };
                assertTrue(a.telegraph() >= floor, p.id() + " " + a.type() + " telegraph " + a.telegraph() + " < " + floor);
                assertTrue(a.damage() <= 14, p.id() + " " + a.type() + " damage " + a.damage() + " (7 hearts at most before armour)");
            }
        }
        // the plain swing has no warning, so it is the weakest hit (12 landed six times in eight seconds in the real client, C84)
        assertTrue(d.attackDamage() <= 8, "melee " + d.attackDamage());
        assertFalse(d.movement().wander(), "he waits on his throne until someone walks in");
        assertTrue(d.onDeath().stream().anyMatch(c -> c.contains("lit=false")), "his braziers go out after a kill");
    }

    @Test void braziersLightOnEnterAndGoOutOnResetInsideTheFillLimit() throws IOException {
        BossDefinition d = king();
        String light = d.phases().get(0).onEnter().stream().filter(c -> c.startsWith("fill")).findFirst().orElseThrow();
        String out = d.onReset().stream().filter(c -> c.startsWith("fill")).findFirst().orElseThrow();
        assertTrue(light.contains("soul_campfire[lit=true] replace minecraft:soul_campfire[lit=false]"), light);
        assertTrue(out.contains("soul_campfire[lit=false] replace minecraft:soul_campfire[lit=true]"), out);
        for (String fill : List.of(light, out)) {
            Matcher m = Pattern.compile("~(-?\\d+) ~(-?\\d+) ~(-?\\d+) ~(-?\\d+) ~(-?\\d+) ~(-?\\d+)").matcher(fill);
            assertTrue(m.find(), fill);
            int[] v = new int[6];
            for (int i = 0; i < 6; i++) v[i] = Integer.parseInt(m.group(i + 1));
            long volume = (long) (v[3] - v[0] + 1) * (v[4] - v[1] + 1) * (v[5] - v[2] + 1);
            assertTrue(volume <= 32768, "vanilla fill limit: " + volume);
            assertTrue(v[0] == -v[3] && v[2] == -v[5], "symmetric in x and z, so a rotated hall works too");
            assertTrue(v[1] <= -1 && v[4] >= 1, "reaches the braziers (1 below the throne) whether he stands on the dais or the floor");
        }
        assertTrue(d.onReset().stream().anyMatch(c -> c.contains("modifier remove encounter:hollow_haste")), "the hollow's haste goes on reset");
    }

    @Test void musicSoundsAndTheFactionRuleExist() throws IOException {
        JsonObject music = JsonParser.parseString(Files.readString(Path.of("src/main/resources/data/encounter/encounter/boss_music/hollow_king.json"))).getAsJsonObject();
        JsonObject sounds = JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/encounter/sounds.json"))).getAsJsonObject();
        List<String> ids = new ArrayList<>(List.of(music.get("loop").getAsString(), music.get("intro").getAsString(), music.get("defeated").getAsString()));
        for (var ph : music.getAsJsonObject("phases").entrySet()) {
            assertTrue(List.of("court", "hollow").contains(ph.getKey()), "music phase ids match the boss: " + ph.getKey());
            ph.getValue().getAsJsonObject().entrySet().forEach(e -> ids.add(e.getValue().getAsString()));
        }
        for (String id : ids) {
            assertTrue(id.startsWith("encounter:music.hollow_king."), "own sound events, so real tracks only change sounds.json: " + id);
            String key = id.substring("encounter:".length());
            assertTrue(sounds.has(key), "sounds.json has " + key);
            String file = sounds.getAsJsonObject(key).getAsJsonArray("sounds").get(0).getAsJsonObject().get("name").getAsString().substring("encounter:".length());
            assertTrue(Files.exists(Path.of("src/main/resources/assets/encounter/sounds/" + file + ".ogg")), "track file for " + key);
        }
        String faction = Files.readString(Path.of("src/main/resources/data/encounter/encounter/faction/light_and_shadow.json"));
        assertTrue(faction.contains("{ \"kill_boss\": \"encounter:hollow_king\", \"points\": 150 }"), "+150 Light and Shadow for freeing the King");
    }

    @Test void comboFormat() {
        AbilityDef a = ability("{\"type\":\"teleport\",\"then\":[{\"type\":\"cleave\",\"angle\":90},{\"type\":\"shockwave\"}]}");
        assertTrue(a != null && a.then().size() == 2 && a.then().get(0).angle() == 90.0 && a.then().get(1).then().isEmpty());
        var json = AbilityDef.CODEC.encodeStart(JsonOps.INSTANCE, a).getOrThrow();
        assertEquals(a, AbilityDef.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow(), "round trip with follow-ups");
        assertEquals(120.0, ability("{\"type\":\"cleave\"}").angle(), "default arc 120 degrees");
        assertEquals(null, ability("{\"type\":\"cleave\",\"angle\":0}"), "angle at least 1");
        assertEquals(null, ability("{\"type\":\"cleave\",\"angle\":400}"), "angle at most 360");
        assertEquals(null, ability("{\"type\":\"dash\",\"then\":[{\"type\":\"dash\",\"then\":[{\"type\":\"dash\"}]}]}"), "a follow-up cannot have its own then");
        assertEquals(null, ability("{\"type\":\"dash\",\"then\":[{\"type\":\"dash\"},{\"type\":\"dash\"},{\"type\":\"dash\"},{\"type\":\"dash\"},{\"type\":\"dash\"},{\"type\":\"dash\"},{\"type\":\"dash\"}]}"),
                "at most " + AbilityDef.MAX_CHAIN + " follow-ups");
        assertEquals(null, ability("{\"type\":\"dash\",\"then\":[{\"type\":\"nope\"}]}"), "a follow-up's type is checked too");
    }

    @Test void onResetFormat() {
        var r = BossDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"name\":\"a\",\"health\":10,\"on_reset\":[\"say hi\"],\"phases\":[{\"id\":\"a\"}]}"));
        assertEquals(List.of("say hi"), r.result().orElseThrow().onReset());
        var none = BossDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"name\":\"a\",\"health\":10,\"phases\":[{\"id\":\"a\"}]}"));
        assertFalse(none.result().isEmpty());
        assertTrue(none.result().get().onReset().isEmpty(), "on_reset is optional");
        var json = BossDefinition.CODEC.encodeStart(JsonOps.INSTANCE, r.result().get()).getOrThrow();
        assertEquals(r.result().get(), BossDefinition.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow(), "round trip");
    }
}
