package com.ashraf.encounter.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The Ironhide Behemoth's data (0.6, D80 to D86): three phases, every ability has its windup and release clip in the shipped
 * animation file, telegraphs are long enough and match the windup clips, and the run loop (D80) is wired.
 */
class BehemothDataTest {
    private static final String BOSS = "src/main/resources/data/encounter/encounter/boss/ironhide_behemoth.json";
    private static final String ANIM = "src/main/resources/assets/encounter/animations/entity/ironhide_behemoth.animation.json";
    private static final String RIG = "src/main/resources/data/encounter/encounter/rig/ironhide_behemoth.animation.json";

    private static BossDefinition beast() throws IOException {
        var r = BossDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(BOSS))));
        assertTrue(r.result().isPresent(), () -> r.error().toString());
        return r.result().get();
    }

    private static JsonObject clips(String file) throws IOException {
        return JsonParser.parseString(Files.readString(Path.of(file))).getAsJsonObject().getAsJsonObject("animations");
    }

    private static List<AbilityDef> all(BossDefinition d) {
        List<AbilityDef> out = new ArrayList<>();
        for (PhaseDef p : d.phases())
            for (AbilityDef a : p.abilities()) {
                out.add(a);
                out.addAll(a.then());
            }
        return out;
    }

    @Test void threePhasesTwelvePartsAndTheRun() throws IOException {
        BossDefinition d = beast();
        assertEquals(List.of("siege", "rampage", "unbound"), d.phases().stream().map(PhaseDef::id).toList());
        assertEquals(BossDefinition.MAX_PARTS, d.parts().size());
        assertTrue(d.animations().runSpeed() > d.animations().walkSpeed() && d.animations().walkSpeed() > 0, "walk and run speeds from the Blender gates");
        assertEquals("phase_enter_rampage", d.phases().get(1).enterAnimation());
        assertEquals("phase_enter_unbound", d.phases().get(2).enterAnimation());
    }

    @Test void everyClipTheFightNamesIsShippedAndTheServerRigMatches() throws IOException {
        BossDefinition d = beast();
        JsonObject anim = clips(ANIM), rig = clips(RIG);
        assertEquals(anim.keySet(), rig.keySet(), "the server rig is the same export as the client model");
        for (String base : List.of("idle", "walk", "run", "hit", "death", "phase_enter_rampage", "phase_enter_unbound"))
            assertTrue(anim.has(base), "clip " + base);
        for (AbilityDef a : all(d)) {
            if (a.animation().isEmpty()) continue;
            assertTrue(anim.has(a.animation() + "_windup") && anim.has(a.animation() + "_release"), a.animation());
            double wind = anim.getAsJsonObject(a.animation() + "_windup").get("animation_length").getAsDouble();
            assertEquals(a.telegraph() / 20.0, wind, 0.051, a.animation() + ": the windup clip is authored at its telegraph's length");
        }
    }

    @Test void fairTelegraphs() throws IOException {
        for (AbilityDef a : all(beast())) {
            int floor = switch (a.type()) {
                case "shockwave" -> 24;   // a ring to jump
                case "dash" -> 30;        // a 6-block-long animal charging: the long dig-in is the tell
                default -> 14;
            };
            assertTrue(a.telegraph() >= floor, a.type() + " telegraph " + a.telegraph());
        }
    }

    @Test void runThresholdHasHysteresis() {
        AnimationsDef a = new AnimationsDef("idle", "walk", "hit", "death", "phase_enter", 1.6, 0, "", "run", 4.4);
        assertTrue(a.runAbove(false) > a.runAbove(true), "harder to start running than to keep running");
        assertTrue(a.runAbove(false) > 1.6 && a.runAbove(false) < 4.4);
        assertEquals(Double.POSITIVE_INFINITY, AnimationsDef.DEFAULT.runAbove(false), "no run_speed, never runs");
    }
}
