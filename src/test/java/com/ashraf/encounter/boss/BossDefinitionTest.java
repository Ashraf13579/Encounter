package com.ashraf.encounter.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

class BossDefinitionTest {
    private static com.mojang.serialization.DataResult<BossDefinition> parse(String json) {
        return BossDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
    }

    @Test void minimalBossParsesWithDefaults() {
        var r = parse("{\"name\":\"B\",\"health\":50,\"phases\":[{\"id\":\"a\"}]}");
        assertTrue(r.result().isPresent(), () -> r.error().toString());
        assertEquals(ModelDef.VANILLA, r.result().get().model().type());
        assertEquals(100.0, r.result().get().phases().get(0).hpBelow());
    }

    @Test void abilityFieldsAreParsed() {
        var r = parse("{\"name\":\"B\",\"health\":50,\"phases\":[{\"id\":\"a\",\"abilities\":[{\"type\":\"aoe_circle\",\"radius\":5,\"telegraph\":20}]}]}");
        assertTrue(r.result().isPresent(), () -> r.error().toString());
        AbilityDef a = r.result().get().phases().get(0).abilities().get(0);
        assertEquals(5.0, a.radius());
        assertEquals(20, a.telegraph());
    }

    @Test void noPhasesIsRejected() { assertTrue(parse("{\"name\":\"B\",\"health\":50,\"phases\":[]}").error().isPresent()); }

    @Test void firstPhaseMustStartAt100() {
        assertTrue(parse("{\"name\":\"B\",\"health\":50,\"phases\":[{\"id\":\"a\",\"hp_below\":80}]}").error().isPresent());
    }

    @Test void phasesMustFall() {
        assertTrue(parse("{\"name\":\"B\",\"health\":50,\"phases\":[{\"id\":\"a\"},{\"id\":\"b\",\"hp_below\":50},{\"id\":\"c\",\"hp_below\":70}]}").error().isPresent());
    }

    @Test void unknownAbilityTypeIsRejected() {
        assertTrue(parse("{\"name\":\"B\",\"health\":50,\"phases\":[{\"id\":\"a\",\"abilities\":[{\"type\":\"nope\"}]}]}").error().isPresent());
    }

    @Test void unknownModelTypeIsRejected() {
        assertTrue(parse("{\"name\":\"B\",\"health\":50,\"model\":{\"type\":\"blockbench\"},\"phases\":[{\"id\":\"a\"}]}").error().isPresent());
    }

    @Test void outOfRangeHealthIsRejected() {
        assertTrue(parse("{\"name\":\"B\",\"health\":0,\"phases\":[{\"id\":\"a\"}]}").error().isPresent());
    }

    private static final String M = "{\"name\":\"B\",\"health\":50,";

    @Test void barColourAndStyleParse() {
        var r = parse(M + "\"bar\":{\"color\":\"blue\",\"style\":\"notched_12\"},\"phases\":[{\"id\":\"a\",\"bar_color\":\"pink\"}]}");
        assertTrue(r.result().isPresent(), () -> r.error().toString());
        assertEquals("blue", r.result().get().bar().color());
        assertEquals("pink", r.result().get().phases().get(0).barColor());
    }

    @Test void badBarColourIsRejected() {
        assertTrue(parse(M + "\"bar\":{\"color\":\"teal\"},\"phases\":[{\"id\":\"a\"}]}").error().isPresent());
        assertTrue(parse(M + "\"phases\":[{\"id\":\"a\",\"bar_color\":\"teal\"}]}").error().isPresent());
    }

    @Test void partsParseAndValidate() {
        var ok = parse(M + "\"parts\":[{\"id\":\"head\",\"size\":[1,1],\"offset\":[0,2,0],\"multiplier\":2.5,\"hp\":20,\"exposed_in\":[\"a\"]}],\"phases\":[{\"id\":\"a\"}]}");
        assertTrue(ok.result().isPresent(), () -> ok.error().toString());
        assertEquals(2.5, ok.result().get().parts().get(0).multiplier());
        assertTrue(parse(M + "\"parts\":[{\"id\":\"h\",\"size\":[1]}],\"phases\":[{\"id\":\"a\"}]}").error().isPresent(), "size needs two numbers");
        assertTrue(parse(M + "\"parts\":[{\"id\":\"h\",\"size\":[1,1],\"exposed_in\":[\"ghost\"]}],\"phases\":[{\"id\":\"a\"}]}").error().isPresent(), "unknown phase");
        assertTrue(parse(M + "\"parts\":[{\"id\":\"h\",\"size\":[1,1]},{\"id\":\"h\",\"size\":[1,1]}],\"phases\":[{\"id\":\"a\"}]}").error().isPresent(), "duplicate id");
    }

    @Test void tooManyPartsIsRejected() {
        StringBuilder sb = new StringBuilder(M + "\"parts\":[");
        for (int i = 0; i < BossDefinition.MAX_PARTS + 1; i++) sb.append(i > 0 ? "," : "").append("{\"id\":\"p").append(i).append("\",\"size\":[1,1]}");
        sb.append("],\"phases\":[{\"id\":\"a\"}]}");
        assertTrue(parse(sb.toString()).error().isPresent());
    }

    @Test void resetRespawnAndLootParse() {
        var r = parse(M + "\"reset\":{\"radius\":30,\"grace_ticks\":40},\"respawn\":{\"cooldown_seconds\":600,\"real_time\":false,\"time_of_day\":\"night\"},"
                + "\"loot\":{\"mode\":\"per_player\",\"entries\":[{\"item\":\"minecraft:diamond\",\"min\":1,\"max\":3,\"chance\":0.5}]},\"phases\":[{\"id\":\"a\"}]}");
        assertTrue(r.result().isPresent(), () -> r.error().toString());
        assertEquals(30.0, r.result().get().reset().radius());
        assertEquals(600L, r.result().get().respawn().cooldownSeconds());
        assertEquals("per_player", r.result().get().loot().mode());
        assertEquals(0.5, r.result().get().loot().entries().get(0).chance());
    }

    @Test void respawnDefaultsToNever() {
        assertTrue(!parse(M + "\"phases\":[{\"id\":\"a\"}]}").result().get().respawn().automatic());
    }

    @Test void badLootAndRespawnAreRejected() {
        assertTrue(parse(M + "\"loot\":{\"mode\":\"chest\"},\"phases\":[{\"id\":\"a\"}]}").error().isPresent());
        assertTrue(parse(M + "\"loot\":{\"entries\":[{\"item\":\"minecraft:dirt\",\"min\":5,\"max\":2}]},\"phases\":[{\"id\":\"a\"}]}").error().isPresent());
        assertTrue(parse(M + "\"respawn\":{\"time_of_day\":\"dusk\"},\"phases\":[{\"id\":\"a\"}]}").error().isPresent());
    }

    @Test void allAbilityTypesParse() {
        for (String t : com.ashraf.encounter.boss.ability.AbilityType.names()) {
            var r = parse(M + "\"phases\":[{\"id\":\"a\",\"abilities\":[{\"type\":\"" + t + "\"}]}]}");
            assertTrue(r.result().isPresent(), t + ": " + r.error());
        }
    }

    @Test void projectileAndEffectOptionsParse() {
        var r = parse(M + "\"phases\":[{\"id\":\"a\",\"abilities\":[{\"type\":\"projectile\",\"projectile\":{\"kind\":\"fireball\",\"homing\":0.4,\"explode_radius\":3}},"
                + "{\"type\":\"effect\",\"effect\":{\"id\":\"minecraft:blindness\",\"duration\":60,\"amplifier\":0}}]}]}");
        assertTrue(r.result().isPresent(), () -> r.error().toString());
        assertEquals("fireball", r.result().get().phases().get(0).abilities().get(0).projectile().kind());
        assertEquals("minecraft:blindness", r.result().get().phases().get(0).abilities().get(1).effect().id());
        assertTrue(parse(M + "\"phases\":[{\"id\":\"a\",\"abilities\":[{\"type\":\"projectile\",\"projectile\":{\"kind\":\"laser\"}}]}]}").error().isPresent());
    }

    @Test void badTargetsIsRejected() {
        assertTrue(parse(M + "\"phases\":[{\"id\":\"a\",\"abilities\":[{\"type\":\"aoe_circle\",\"targets\":\"everyone\"}]}]}").error().isPresent());
    }

    @Test void bodyHittableDefaultsToTrueAndCanBeTurnedOff() {
        assertTrue(parse(M + "\"phases\":[{\"id\":\"a\"}]}").result().get().bodyHittable());
        assertTrue(!parse(M + "\"body_hittable\":false,\"phases\":[{\"id\":\"a\"}]}").result().get().bodyHittable());
    }

    @Test void maxUsesAndOnEnterParse() {
        var r = parse(M + "\"phases\":[{\"id\":\"a\",\"on_enter\":[\"say hi\",\"particle minecraft:flame ~ ~ ~\"],\"abilities\":[{\"type\":\"heal\",\"max_uses\":1}]}]}");
        assertTrue(r.result().isPresent(), () -> r.error().toString());
        assertEquals(1, r.result().get().phases().get(0).abilities().get(0).maxUses());
        assertEquals(2, r.result().get().phases().get(0).onEnter().size());
        assertEquals(0, parse(M + "\"phases\":[{\"id\":\"a\",\"abilities\":[{\"type\":\"heal\"}]}]}").result().get().phases().get(0).abilities().get(0).maxUses(), "unlimited by default");
    }

    @Test void abilityCodecRoundTripsAllSeventeenFields() {
        var full = AbilityDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"type\":\"projectile\",\"cooldown\":7,\"telegraph\":8,\"weight\":9,\"damage\":10,\"radius\":11,\"speed\":1.5,\"count\":3,"
                + "\"mob\":\"minecraft:husk\",\"command\":\"say x\",\"at_target\":true,\"targets\":\"all\",\"projectile\":{\"kind\":\"fireball\"},"
                + "\"effect\":{\"id\":\"minecraft:weakness\"},\"amount\":0.5,\"duration\":20,\"max_uses\":4}")).result().orElseThrow();
        var again = AbilityDef.CODEC.encodeStart(JsonOps.INSTANCE, full).result().orElseThrow();
        assertEquals(full, AbilityDef.CODEC.parse(JsonOps.INSTANCE, again).result().orElseThrow());
        assertEquals(4, full.maxUses());
        assertEquals("minecraft:husk", full.mob());
    }
}
