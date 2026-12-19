package com.ashraf.encounter.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
 * Vaelith, the Storm Wyrm (0.7, D90 to D99): the data matches the fight it was designed as, and the shipped clips match the data
 * (every clip the fight asks for exists, in its air version where it fights in the air, and every windup lasts about its telegraph,
 * so GeckoLib does not have to stretch it far: the timing rule of docs/ANIMATION_QUALITY.md).
 */
class StormWyrmDataTest {
    private static final String BOSS = "src/main/resources/data/encounter/encounter/boss/storm_wyrm.json";
    private static final String ANIM = "src/main/resources/data/encounter/encounter/rig/storm_wyrm.animation.json";

    private static BossDefinition wyrm() throws IOException {
        var r = BossDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(Path.of(BOSS))));
        assertTrue(r.result().isPresent(), () -> r.error().toString());
        return r.result().get();
    }

    private static JsonObject clips() throws IOException {
        return JsonParser.parseString(Files.readString(Path.of(ANIM))).getAsJsonObject().getAsJsonObject("animations");
    }

    private static double seconds(JsonObject clips, String name) {
        assertTrue(clips.has(name), "the model has no clip " + name);
        return clips.getAsJsonObject(name).get("animation_length").getAsDouble();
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

    @Test void threePhasesAndAFlyerThatPerches() throws IOException {
        BossDefinition d = wyrm();
        assertEquals(List.of("skyborne", "tempest", "storm"), d.phases().stream().map(PhaseDef::id).toList());
        assertEquals(List.of(100.0, 65.0, 30.0), d.thresholds());
        MovementDef m = d.movement();
        assertTrue(m.flies() && m.perch(), "flies, and rests on the ground until the fight starts");
        assertTrue(m.landIn().isEmpty(), "it comes down by crashing (and broken wings), not for a whole phase");
        assertTrue(m.landTicks() >= 120, "the grounded window is long enough to climb it and hit the core: " + m.landTicks());
        assertTrue(d.usesBones());
    }

    @Test void takeoffAndLandingLastTheirClips() throws IOException {
        BossDefinition d = wyrm();
        JsonObject c = clips();
        assertEquals(Math.round(seconds(c, "takeoff") * 20), d.movement().takeoffTicks());
        assertEquals(Math.round(seconds(c, "land") * 20), d.movement().landingTicks());
        for (String loop : List.of("idle", "walk", "hover", "fly"))
            assertTrue(c.getAsJsonObject(loop).get("loop").getAsBoolean(), loop + " loops");
    }

    @Test void everyClipTheFightAsksForExistsAndLastsItsTelegraph() throws IOException {
        BossDefinition d = wyrm();
        JsonObject c = clips();
        for (String s : List.of("hit", "hit_air", "death", "death_air", "phase_enter", "phase_enter_air", "phase_enter_storm", "phase_enter_storm_air"))
            seconds(c, s);
        for (PhaseDef p : d.phases()) {
            for (AbilityDef a : p.abilities()) {
                assertFalse(a.windupClip().isEmpty(), p.id() + " " + a.type() + " has clips");
                boolean air = !a.when().equals(AbilityDef.GROUND), ground = !a.when().equals(AbilityDef.AIR);
                List<String> windups = new ArrayList<>();
                if (ground) windups.add(a.windupClip());
                if (air) windups.add(c.has(BossAnimator.airName(a.windupClip())) ? BossAnimator.airName(a.windupClip()) : a.windupClip());
                for (String w : windups) {
                    double ticks = seconds(c, w) * 20;
                    String rel = w.replace("_windup", "_release");
                    seconds(c, rel);
                    double stretch = a.telegraph() / ticks;
                    assertTrue(stretch > 0.8 && stretch < 1.25, p.id() + " " + w + ": " + ticks + " clip ticks for a telegraph of " + a.telegraph());
                }
                for (AbilityDef f : a.then()) assertTrue(f.windupClip().isEmpty() && f.releaseClip().isEmpty(), "follow-ups ride on the first clip");
            }
        }
    }

    @Test void weakPointsOpenWhenItComesDown() throws IOException {
        BossDefinition d = wyrm();
        PartDef core = part(d, "core");
        assertEquals(List.of(PartDef.GROUNDED), core.exposedIn(), "the storm core opens only while it stands on the ground");
        assertTrue(core.multiplier() >= 3 && core.closedMultiplier() <= 0.25);
        for (String w : List.of("right_wing", "left_wing")) {
            PartDef p = part(d, w);
            assertEquals(List.of("tempest", "storm"), p.exposedIn());
            assertTrue(p.hp() > 0 && p.breakSlow() > 0, w + ": breakable, and breaking it grounds Vaelith");
            assertTrue(p.bone().endsWith("_wing_fore"), w + " follows the wing");
        }
        assertTrue(part(d, "crest").climbOnly());
        assertTrue(d.climb().points().stream().map(g -> g.id()).toList().containsAll(List.of("back_low", "back_high", "neck_base", "neck_high")),
                "grips on the back and up the neck");
        assertTrue(d.parts().stream().anyMatch(p -> p.id().equals("head")), "the beam starts at the head part (the mouth)");
    }

    @Test void eachPhaseFightsInTheAirAndOnTheGround() throws IOException {
        BossDefinition d = wyrm();
        for (PhaseDef p : d.phases()) {
            assertTrue(p.abilities().stream().anyMatch(a -> !a.when().equals(AbilityDef.GROUND)), p.id() + ": something to do in the air");
            assertTrue(p.abilities().stream().anyMatch(a -> !a.when().equals(AbilityDef.AIR)), p.id() + ": something to do on the ground");
            assertTrue(p.abilities().stream().anyMatch(a -> a.type().equals("dive") && a.land()), p.id() + ": a crash, the way it comes down");
        }
        assertTrue(d.phases().get(2).abilities().stream().anyMatch(a -> a.type().equals("lightning")), "the storm phase calls lightning");
        assertTrue(d.phases().get(0).abilities().stream().noneMatch(a -> a.type().equals("shake_off")), "no shaking off in the first phase");
    }

    @Test void telegraphsAreFair() throws IOException {
        BossDefinition d = wyrm();
        for (PhaseDef p : d.phases()) {
            for (AbilityDef a : p.abilities()) {
                int floor = switch (a.type()) {
                    case "beam", "dive" -> 22;      // long lines from the sky: time to step out of the drawn line
                    case "lightning", "gust" -> 20;
                    default -> 14;                   // 0.7 s
                };
                assertTrue(a.telegraph() >= floor, p.id() + " " + a.type() + " telegraph " + a.telegraph() + " < " + floor);
                assertTrue(a.damage() <= 15, p.id() + " " + a.type() + " damage " + a.damage());
                if (a.type().equals("beam") || a.type().equals("dive")) assertTrue(a.atTarget(), "aimed at where the target stood");
            }
            for (AbilityDef a : all(p)) assertTrue(a.telegraph() >= 3, "even a breath sweep step warns");
        }
    }

    @Test void airNames() {
        assertEquals("gust_air_windup", BossAnimator.airName("gust_windup"));
        assertEquals("gust_air_release", BossAnimator.airName("gust_release"));
        assertEquals("hit_air", BossAnimator.airName("hit"));
        assertEquals("phase_enter_storm_air", BossAnimator.airName("phase_enter_storm"));
    }

    @Test void whenIsChecked() {
        var bad = AbilityDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"type\":\"gust\",\"when\":\"sometimes\"}"));
        assertTrue(bad.result().isEmpty(), "when must be any, air or ground");
        var ok = AbilityDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"type\":\"dive\",\"when\":\"air\"}"));
        assertNotNull(ok.result().orElse(null));
        assertEquals(AbilityDef.ANY, AbilityDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"type\":\"gust\"}")).result().orElseThrow().when());
    }
}
