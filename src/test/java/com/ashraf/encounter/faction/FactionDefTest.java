package com.ashraf.encounter.faction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FactionDefTest {
    private static DataResult<FactionDef> parse(String json) {
        return FactionDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
    }

    private static FactionDef sample() throws Exception {
        return parse(Files.readString(Path.of("src/main/resources/data/encounter/encounter/faction/light_and_shadow.json"))).getOrThrow(IllegalStateException::new);
    }

    private static FactionDef.KillFacts mob(String id, String... tags) { return new FactionDef.KillFacts(id, Set.of(tags), "", false, 0); }

    @Test void sampleLoads() throws Exception {
        FactionDef f = sample();
        assertEquals("Light and Shadow", f.name());
        assertEquals(5, f.tiers().size());
    }

    @Test void killRulesAddUp() throws Exception {
        FactionDef f = sample();
        assertEquals(-25, f.pointsFor(mob("minecraft:villager")));
        assertEquals(10, f.pointsFor(mob("minecraft:pillager", "minecraft:raiders")), "tag rule");
        assertEquals(0, f.pointsFor(mob("minecraft:cow")));
        assertEquals(100, f.pointsFor(new FactionDef.KillFacts("encounter:boss", Set.of(), "encounter:test_warden", false, 0)));
    }

    @Test void playerKillsDependOnTheVictimsStanding() throws Exception {
        FactionDef f = sample();
        assertEquals(-60, f.pointsFor(new FactionDef.KillFacts("minecraft:player", Set.of(), "", true, 120)), "killing a trusted player");
        assertEquals(40, f.pointsFor(new FactionDef.KillFacts("minecraft:player", Set.of(), "", true, -400)), "killing a shadowed player");
        assertEquals(0, f.pointsFor(new FactionDef.KillFacts("minecraft:player", Set.of(), "", true, 0)), "killing a neutral player");
    }

    @Test void tagRulesAcceptAHash() {
        FactionDef f = parse("{\"name\":\"T\",\"tiers\":[{\"name\":\"a\",\"from\":-1000}],\"rules\":[{\"kill_tag\":\"#minecraft:skeletons\",\"points\":3}]}").getOrThrow(IllegalStateException::new);
        assertEquals(3, f.pointsFor(mob("minecraft:stray", "minecraft:skeletons")));
    }

    @Test void tiersAndClamp() throws Exception {
        FactionDef f = sample();
        assertEquals("Neutral", f.tierOf(0));
        assertEquals("Trusted", f.tierOf(50));
        assertEquals("Neutral", f.tierOf(49));
        assertEquals("Hero", f.tierOf(1000));
        assertEquals("Fallen", f.tierOf(-5000), "below the first tier still names the first tier");
        assertEquals(1000, f.clamp(5000));
        assertEquals(-1000, f.clamp(-5000));
    }

    @Test void validation() {
        String tiers = "\"tiers\":[{\"name\":\"a\",\"from\":0}]";
        assertTrue(parse("{\"name\":\"T\"," + tiers + ",\"rules\":[{\"points\":3}]}").error().isPresent(), "a rule with no target");
        assertTrue(parse("{\"name\":\"T\"," + tiers + ",\"rules\":[{\"kill\":\"minecraft:cow\",\"kill_player\":true,\"points\":3}]}").error().isPresent(), "two targets");
        assertTrue(parse("{\"name\":\"T\",\"tiers\":[{\"name\":\"a\",\"from\":10},{\"name\":\"b\",\"from\":5}]}").error().isPresent(), "tiers out of order");
        assertTrue(parse("{\"name\":\"T\",\"tiers\":[]}").error().isPresent(), "no tiers");
        assertTrue(parse("{\"name\":\"T\",\"color\":\"orange\"," + tiers + "}").error().isPresent(), "bad colour");
        assertTrue(parse("{\"name\":\"T\",\"start\":2000," + tiers + "}").error().isPresent(), "start outside the range");
    }
}
