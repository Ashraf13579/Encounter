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
 * The Gravewarden (0.6, the biped template's second boss after the Hollow King, docs/TEMPLATES.md): two phases, every clip the
 * fight names is shipped at its telegraph's length, the server rig is the same export, and the template's secondary motion (the
 * loincloths, the jaw and the grave-cloak on springs) moves in every clip.
 */
class GravewardenDataTest {
    private static final String BOSS = "src/main/resources/data/encounter/encounter/boss/gravewarden.json";
    private static final String ANIM = "src/main/resources/assets/encounter/animations/entity/gravewarden.animation.json";
    private static final String RIG = "src/main/resources/data/encounter/encounter/rig/gravewarden.animation.json";

    private static BossDefinition warden() throws IOException {
        var r = BossDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(BOSS))));
        assertTrue(r.result().isPresent(), () -> r.error().toString());
        return r.result().get();
    }

    private static JsonObject clips(String file) throws IOException {
        return JsonParser.parseString(Files.readString(Path.of(file))).getAsJsonObject().getAsJsonObject("animations");
    }

    @Test void twoPhasesAndItsWalk() throws IOException {
        BossDefinition d = warden();
        assertEquals(List.of("watch", "risen"), d.phases().stream().map(PhaseDef::id).toList());
        assertTrue(d.animations().walkSpeed() > 2 && d.animations().walkSpeed() < 3.5, "walk speed from the gates");
        assertEquals("phase_enter", d.phases().get(1).enterAnimation());
    }

    @Test void theSpringsMoveInEveryClip() throws IOException {
        JsonObject anim = clips(ANIM);
        for (String clip : anim.keySet()) {
            JsonObject bones = anim.getAsJsonObject(clip).getAsJsonObject("bones");
            for (String b : List.of("loincloth", "loincloth_back", "jaw", "cape"))
                assertTrue(bones != null && bones.has(b), clip + ": " + b + " is animated");
        }
    }

    @Test void everyClipIsShippedAtItsTelegraph() throws IOException {
        BossDefinition d = warden();
        JsonObject anim = clips(ANIM), rig = clips(RIG);
        assertEquals(anim.keySet(), rig.keySet(), "the server rig is the same export as the client model");
        for (String base : List.of("idle", "walk", "hit", "death", "phase_enter"))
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
