package com.ashraf.encounter.music;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Names, timing and track choice of boss music (D50 to D55). */
class MusicLogicTest {

    private static BossMusicDef parse(String json) {
        return BossMusicDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow(IllegalStateException::new);
    }

    private static boolean fails(String json) {
        return BossMusicDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).error().isPresent();
    }

    // ---- names (D39, D51) ----

    @Test
    void namesFollowD39() {
        String k = MusicNames.key("encounter", "test_warden");
        assertEquals("test_warden", k);
        assertEquals("encounter:test_warden_start", MusicNames.start(k));
        assertEquals("encounter:test_warden_phase_overdrive", MusicNames.phase(k, "overdrive"));
        assertEquals("encounter:test_warden_defeated", MusicNames.defeated(k));
        assertEquals("encounter:test_warden_wiped", MusicNames.wiped(k));
        assertEquals("encounter:boss_start", MusicNames.BOSS_START);
        assertEquals("encounter:boss_defeated", MusicNames.BOSS_DEFEATED);
        assertEquals("encounter:boss_wiped", MusicNames.BOSS_WIPED);
        assertEquals("encounter:party_level_up", MusicNames.PARTY_LEVEL_UP);
        assertEquals("encounter:tier_light_and_shadow_hero", MusicNames.tier(MusicNames.key("encounter", "light_and_shadow"), "Hero"));
    }

    @Test
    void otherNamespacesAndOddCharactersAreKeptApart() {
        assertEquals("mypack_dragon", MusicNames.key("mypack", "dragon"));
        assertEquals("mypack_caves_dragon", MusicNames.key("mypack", "caves/dragon"));
        assertEquals("encounter:tier_x_great_hero", MusicNames.tier("x", "Great Hero"));
        assertEquals("encounter:b_phase_phase_2_", MusicNames.phase("b", "Phase 2!"));
        assertEquals(List.of("encounter:b_start", "encounter:b_phase_one", "encounter:b_phase_two", "encounter:b_defeated", "encounter:b_wiped"),
                MusicNames.forBoss("b", List.of("one", "two")));
    }

    // ---- timing (D52) ----

    @Test
    void refireEveryTenSeconds() {
        assertTrue(MusicTiming.refireDue(5, -1));
        assertFalse(MusicTiming.refireDue(199, 0));
        assertTrue(MusicTiming.refireDue(200, 0));
        assertEquals(200, MusicTiming.REFIRE_TICKS);
        assertTrue(MusicTiming.KEEP_TICKS > MusicTiming.REFIRE_TICKS * 2, "a lost refire or two never silences the loop");
        assertFalse(MusicTiming.silent(600, 0));
        assertTrue(MusicTiming.silent(601, 0));
    }

    @Test
    void fadeVolumes() {
        assertEquals(0.01F, MusicTiming.volume(0, 40, 1.0F, 0, 0), 1e-6);
        assertEquals(0.5F, MusicTiming.volume(20, 40, 1.0F, 0, 0), 1e-6);
        assertEquals(1.0F, MusicTiming.volume(400, 40, 1.0F, 0, 0), 1e-6);
        assertEquals(0.8F, MusicTiming.volume(400, 40, 0.8F, 0, 0), 1e-6);
        assertEquals(1.0F, MusicTiming.volume(5, 0, 1.0F, 0, 0), 1e-6);            // no fade in
        assertEquals(0.25F, MusicTiming.volume(400, 40, 1.0F, 15, 60), 1e-6);      // a quarter of the fade out left
        assertEquals(0.0F, MusicTiming.volume(400, 40, 1.0F, 0, 60), 1e-6);        // fade out over
        assertEquals(0.25F, MusicTiming.volume(10, 40, 1.0F, 60, 60), 1e-6);       // fading out during the fade in
    }

    // ---- the music file and track choice (D50) ----

    @Test
    void trackPerPhase() {
        BossMusicDef d = parse("""
                { "loop": "encounter:a", "intro": "encounter:i", "defeated": "encounter:d",
                  "phases": { "two": { "loop": "encounter:b", "enter": "encounter:s" }, "three": { "enter": "encounter:s3" } } }""");
        assertEquals("encounter:a", d.loopFor("one"));
        assertEquals("encounter:b", d.loopFor("two"));
        assertEquals("encounter:a", d.loopFor("three"));
        assertEquals("", d.enterFor("one"));
        assertEquals("encounter:s", d.enterFor("two"));
        assertEquals(40, d.fadeIn());
        assertEquals(60, d.fadeOut());
        MusicCue c = d.loopCue("two");
        assertEquals(MusicCue.Kind.LOOP, c.kind());
        assertEquals("encounter:b", c.sound());
        assertEquals(MusicCue.Kind.FINAL, d.oneShot(d.defeated(), true).kind());
        assertNull(d.oneShot("", false));
        assertEquals(List.of("three", "two"), d.unknownPhases(List.of("one")));
        assertEquals(List.of(), d.unknownPhases(List.of("one", "two", "three")));
        assertEquals(Set.of("encounter:a", "encounter:i", "encounter:d", "encounter:b", "encounter:s", "encounter:s3"), Set.copyOf(d.sounds()));
        assertEquals(6, d.sounds().size(), "no duplicates");
    }

    @Test
    void phaseWithoutAnyLoopIsSilence() {
        BossMusicDef d = parse("{ \"phases\": { \"rage\": { \"loop\": \"encounter:r\" } } }");
        assertEquals(MusicCue.Kind.LOOP, d.loopCue("calm").kind());
        assertEquals("", d.loopCue("calm").sound(), "an empty loop: no music in this phase");
        assertEquals("encounter:r", d.loopCue("rage").sound());
    }

    @Test
    void badFilesAreRefused() {
        assertTrue(fails("{}"), "no track at all");
        assertTrue(fails("{ \"loop\": \"Encounter:Big Song\" }"), "not a sound id");
        assertTrue(fails("{ \"loop\": \"encounter:a\", \"fade_in\": -1 }"));
        assertTrue(fails("{ \"loop\": \"encounter:a\", \"volume\": 2 }"));
        assertTrue(fails("{ \"phases\": { \"x\": { \"enter\": \"bad id!\" } } }"));
        assertFalse(fails("{ \"intro\": \"minecraft:music.dragon\" }"));
        assertTrue(fails("{ \"loop\": \"encounter:" + "a".repeat(300) + "\" }"), "too long for the packet");
    }

    @Test
    void shippedSampleParsesAndMatchesTheWarden() throws Exception {
        BossMusicDef d = parse(Files.readString(Path.of("src/main/resources/data/encounter/encounter/boss_music/test_warden.json")));
        assertEquals(List.of(), d.unknownPhases(List.of("siege", "overdrive", "meltdown")));
        String sounds = Files.readString(Path.of("src/main/resources/assets/encounter/sounds.json"));
        for (String s : d.sounds()) {
            assertTrue(sounds.contains("\"" + s.substring("encounter:".length()) + "\""), s + " is in sounds.json");
        }
        for (String f : List.of("siege", "overdrive", "sting", "defeated"))
            assertTrue(Files.size(Path.of("src/main/resources/assets/encounter/sounds/music/test_warden_" + f + ".ogg")) > 1000);
    }

    @Test
    void cueClamping() {
        MusicCue c = new MusicCue(MusicCue.Kind.LOOP, "x".repeat(1000), -5, 99999, Float.NaN).clamped();
        assertEquals(MusicCue.MAX_SOUND, c.sound().length());
        assertEquals(0, c.fadeIn());
        assertEquals(MusicCue.MAX_FADE, c.fadeOut());
        assertEquals(1.0F, c.volume());
        assertEquals(MusicCue.Kind.STOP, MusicCue.Kind.of(99));
    }
}
