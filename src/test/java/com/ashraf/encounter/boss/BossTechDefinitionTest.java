package com.ashraf.encounter.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** The 0.4 fields (D40 to D47) and the split codec: old files load unchanged, new fields parse, round-trip and validate. */
class BossTechDefinitionTest {
    private static DataResult<BossDefinition> parse(String json) {
        return BossDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
    }

    private static final String TECH = "{\"name\":\"K\",\"health\":50,"
            + "\"model\":{\"type\":\"geckolib\",\"id\":\"encounter:knight\",\"scale\":1.5},"
            + "\"body\":{\"width\":2.0,\"height\":4.9},"
            + "\"animations\":{\"idle\":\"breathe\",\"walk_speed\":3.0,\"death_ticks\":60,\"rig\":\"encounter:knight_rig\"},"
            + "\"movement\":{\"mode\":\"fly\",\"fly_height\":7,\"land_in\":[\"b\"],\"land_ticks\":30},"
            + "\"climb\":{\"stamina\":80,\"safe_fall\":true,\"points\":[{\"id\":\"back\",\"bone\":\"torso\",\"offset\":[0,1,-0.6]}]},"
            + "\"parts\":[{\"id\":\"crown\",\"size\":[1,1],\"bone\":\"head\",\"climb_only\":true}],"
            + "\"phases\":[{\"id\":\"a\",\"abilities\":[{\"type\":\"shake_off\",\"animation\":\"shake\",\"telegraph\":30,\"amount\":0.4},"
            + "{\"type\":\"aoe_circle\",\"windup\":\"w\",\"release\":\"r\",\"land\":true}]},"
            + "{\"id\":\"b\",\"hp_below\":50,\"enter_animation\":\"roar\",\"enter_invulnerable\":30}]}";

    @Test
    void newFieldsParse() {
        var r = parse(TECH);
        assertTrue(r.result().isPresent(), () -> r.error().toString());
        BossDefinition d = r.result().get();
        assertEquals(2.0F, d.body().width());
        assertTrue(d.body().set());
        assertEquals("breathe", d.animations().idle());
        assertEquals("walk", d.animations().walk(), "defaults inside the block");
        assertEquals("encounter:knight_rig", d.rigId());
        assertTrue(d.movement().flies());
        assertTrue(d.movement().wander(), "wander defaults to true inside a movement block");
        assertEquals(1, d.climb().points().size());
        assertTrue(d.climb().safeFall());
        assertTrue(d.parts().get(0).climbOnly());
        assertTrue(d.usesBones());
        AbilityDef shake = d.phases().get(0).abilities().get(0);
        assertEquals("shake_windup", shake.windupClip());
        assertEquals("shake_release", shake.releaseClip());
        AbilityDef aoe = d.phases().get(0).abilities().get(1);
        assertEquals("w", aoe.windupClip());
        assertEquals("r", aoe.releaseClip());
        assertTrue(aoe.land());
        assertEquals("roar", d.phases().get(1).enterAnimation());
        assertEquals(30, d.phases().get(1).enterInvulnerable());
    }

    @Test
    void oldFilesGetTheDefaults() {
        BossDefinition d = parse("{\"name\":\"B\",\"health\":50,\"parts\":[{\"id\":\"p\",\"size\":[1,1]}],\"phases\":[{\"id\":\"a\",\"abilities\":[{\"type\":\"dash\"}]}]}").getOrThrow();
        assertEquals(AnimationsDef.DEFAULT, d.animations());
        assertFalse(d.body().set());
        assertFalse(d.movement().flies());
        assertTrue(d.movement().wander(), "a boss strolls about unless told not to");
        assertTrue(d.onDeath().isEmpty(), "no on_death commands unless written");
        assertFalse(d.climb().any());
        assertFalse(d.usesBones());
        assertEquals("", d.parts().get(0).bone());
        assertEquals("", d.phases().get(0).abilities().get(0).windupClip());
        assertEquals("minecraft:textures/entity/zombie/zombie.png", d.rigId(), "the rig defaults to the model id");
    }

    @Test
    void everyShippedAndExampleBossStillLoads() throws Exception {
        try (Stream<Path> files = Stream.concat(Files.list(Path.of("src/main/resources/data/encounter/encounter/boss")), Files.list(Path.of("docs/examples")))) {
            for (Path f : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                var r = parse(Files.readString(f));
                assertTrue(r.result().isPresent(), () -> f + ": " + r.error());
            }
        }
    }

    @Test
    void roundTripKeepsEveryField() {
        BossDefinition d = parse(TECH).getOrThrow();
        JsonElement out = BossDefinition.CODEC.encodeStart(JsonOps.INSTANCE, d).getOrThrow();
        assertEquals(d, BossDefinition.CODEC.parse(JsonOps.INSTANCE, out).getOrThrow());
        assertTrue(out.getAsJsonObject().has("climb") && out.getAsJsonObject().has("name"), "flat JSON, both halves");
    }

    @Test
    void badTechIsRejected() {
        String base = "{\"name\":\"B\",\"health\":50,%s\"phases\":[{\"id\":\"a\"}]}";
        assertTrue(parse(String.format(base, "\"parts\":[{\"id\":\"p\",\"size\":[1,1],\"climb_only\":true}],")).error().isPresent(), "climb_only without grips");
        assertTrue(parse(String.format(base, "\"movement\":{\"mode\":\"swim\"},")).error().isPresent(), "unknown movement mode");
        assertTrue(parse(String.format(base, "\"movement\":{\"mode\":\"fly\",\"land_in\":[\"zz\"]},")).error().isPresent(), "land_in unknown phase");
        assertTrue(parse(String.format(base, "\"climb\":{\"points\":[{\"id\":\"a\"},{\"id\":\"a\"}]},")).error().isPresent(), "duplicate grip ids");
        assertTrue(parse(String.format(base, "\"climb\":{\"points\":[{\"id\":\"a\",\"offset\":[1,2]}]},")).error().isPresent(), "offset of 2");
        assertTrue(parse(String.format(base, "\"climb\":{\"min_grab\":200},")).error().isPresent(), "min_grab above stamina");
        StringBuilder many = new StringBuilder("\"climb\":{\"points\":[");
        for (int i = 0; i < 17; i++) many.append(i == 0 ? "" : ",").append("{\"id\":\"g").append(i).append("\"}");
        assertTrue(parse(String.format(base, many + "]},")).error().isPresent(), "17 grips");
        assertTrue(parse(String.format(base, "\"body\":{\"width\":40},")).error().isPresent(), "body too wide");
    }
}
