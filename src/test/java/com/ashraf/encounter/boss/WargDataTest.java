package com.ashraf.encounter.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The Ash Warg (0.6, the quadruped template's second beast, docs/TEMPLATES.md): two phases, every clip the fight names is shipped,
 * the windups are authored at their telegraph's length, the server rig is the same export, and the run loop is wired.
 */
class WargDataTest {
    private static final String BOSS = "src/main/resources/data/encounter/encounter/boss/ash_warg.json";
    private static final String ANIM = "src/main/resources/assets/encounter/animations/entity/ash_warg.animation.json";
    private static final String RIG = "src/main/resources/data/encounter/encounter/rig/ash_warg.animation.json";

    private static BossDefinition warg() throws IOException {
        var r = BossDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(BOSS))));
        assertTrue(r.result().isPresent(), () -> r.error().toString());
        return r.result().get();
    }

    private static JsonObject clips(String file) throws IOException {
        return JsonParser.parseString(Files.readString(Path.of(file))).getAsJsonObject().getAsJsonObject("animations");
    }

    @Test void twoPhasesAndTheRun() throws IOException {
        BossDefinition d = warg();
        assertEquals(List.of("hunt", "frenzy"), d.phases().stream().map(PhaseDef::id).toList());
        assertTrue(d.animations().runSpeed() > d.animations().walkSpeed() && d.animations().walkSpeed() > 0, "walk and run speeds from the gates");
        assertEquals("phase_enter", d.phases().get(1).enterAnimation());
    }

    @Test void everyClipIsShippedAtItsTelegraph() throws IOException {
        BossDefinition d = warg();
        JsonObject anim = clips(ANIM), rig = clips(RIG);
        assertEquals(anim.keySet(), rig.keySet(), "the server rig is the same export as the client model");
        for (String base : List.of("idle", "walk", "run", "hit", "death", "phase_enter"))
            assertTrue(anim.has(base), "clip " + base);
        for (PhaseDef p : d.phases())
            for (AbilityDef a : p.abilities()) {
                assertTrue(anim.has(a.animation() + "_windup") && anim.has(a.animation() + "_release"), a.animation());
                double wind = anim.getAsJsonObject(a.animation() + "_windup").get("animation_length").getAsDouble();
                assertEquals(a.telegraph() / 20.0, wind, 0.051, a.animation() + ": windup = telegraph");
                assertTrue(a.telegraph() >= 16, a.type() + ": a readable telegraph");
            }
    }
}
