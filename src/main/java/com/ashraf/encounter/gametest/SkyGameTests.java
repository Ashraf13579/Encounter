package com.ashraf.encounter.gametest;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.AbilityDef;
import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossPart;
import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.boss.anim.RigRegistry;
import com.ashraf.encounter.core.EncounterEntities;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 0.7 flyer tech (D94 to D98) on a real test server: take-off and landing as moves of their own, perching, the dive and the crash,
 * parts open on the ground, air-only abilities, air clips, gust, tail strike and lightning. The test arena is 9 x 9 and 5 tall,
 * so the test flyers fly low; pigs with {@code "targets": "all"} stand in for players.
 */
@GameTestHolder(Encounter.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SkyGameTests {
    private static final String ARENA = "test_arena";
    private static final ResourceLocation FLYER = Encounter.id("test_sky");

    private SkyGameTests() {}

    private static BossDefinition parse(String json) {
        return BossDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow(IllegalStateException::new);
    }

    private static AbilityDef ability(String json) {
        return AbilityDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow(IllegalStateException::new);
    }

    /** A small flyer with the 0.7 movement: {@code extra} is added to the movement object, {@code phases} replaces the phases. */
    private static BossDefinition flyer(String extra, String phases) {
        return parse("{\"name\":\"Sky\",\"health\":200,\"movement\":{\"mode\":\"fly\",\"fly_height\":1.8,\"fly_speed\":0.6,\"land_ticks\":60"
                + (extra.isEmpty() ? "" : "," + extra) + "},"
                + "\"parts\":[{\"id\":\"core\",\"size\":[0.8,0.8],\"offset\":[0,0.5,0.6],\"multiplier\":3.0,\"exposed_in\":[\"@grounded\"],\"closed_multiplier\":0.2}],"
                + "\"phases\":" + phases + "}");
    }

    private static BossEntity spawn(GameTestHelper h, ResourceLocation id, BossDefinition d, Vec3 rel) {
        BossEntity boss = EncounterEntities.BOSS.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(rel);
        boss.moveTo(at.x, at.y, at.z, 0, 0);
        boss.setDefinition(id, d);
        boss.setHome(BlockPos.containing(at));
        h.getLevel().addFreshEntity(boss);
        return boss;
    }

    private static BossEntity spawn(GameTestHelper h, BossDefinition d) {
        return spawn(h, FLYER, d, new Vec3(4.5, 2, 4.5));
    }

    private static Pig pig(GameTestHelper h, int x, int z) {
        Pig p = h.spawn(EntityType.PIG, new BlockPos(x, 2, z));
        p.setNoAi(true);   // stands still: a hurt pig runs off
        return p;
    }

    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void takeoffCrouchesOnTheGroundThenLaunches(GameTestHelper h) {
        BossEntity b = spawn(h, flyer("\"takeoff_ticks\":30,\"takeoff_blast\":5", "[{\"id\":\"a\"}]"));
        double ground = b.getY();
        Pig near = pig(h, 6, 4);
        h.runAfterDelay(5, () -> {
            h.assertTrue(b.flight().busy() && !b.flight().flying(), "taking off: still on the ground in the crouch");
            h.assertTrue(b.action().clip().equals("takeoff"), "the takeoff clip plays: " + b.action().clip());
            h.assertTrue(b.getY() < ground + 0.1, "the crouch stays down");
        });
        h.runAfterDelay(14, () -> {
            h.assertTrue(b.flight().flying() && b.isNoGravity(), "launched a third of the way in (tick 10)");
            h.assertTrue(near.getDeltaMovement().horizontalDistance() > 0.3, "the first wingbeat threw the pig back: " + near.getDeltaMovement());
        });
        h.runAfterDelay(40, () -> {
            h.assertTrue(!b.flight().busy() && b.getY() > ground + 1.0, "flying free after the take-off: dy " + (b.getY() - ground));
            h.succeed();
        });
    }

    /** C161: a phase change in the air keeps the air loops synced (the 0.5/0.6 base string would put idle and walk back); landing restores them. */
    @GameTest(template = ARENA, timeoutTicks = 160)
    public static void aPhaseChangeInTheAirKeepsTheAirLoops(GameTestHelper h) {
        BossEntity b = spawn(h, flyer("\"landing_ticks\":20,\"land_in\":[\"down\"]",
                "[{\"id\":\"up\"},{\"id\":\"mid\",\"hp_below\":80},{\"id\":\"down\",\"hp_below\":40}]"));
        h.runAfterDelay(60, () -> {
            h.assertTrue(b.flight().flying() && b.animBase().startsWith("hover|fly|"), "flying: " + b.animBase());
            b.setHealth(150);
        });
        h.runAfterDelay(65, () -> h.assertTrue(b.phaseIndex() == 1 && b.animBase().startsWith("hover|fly|"),
                "phase mid, still in the air: " + b.phaseIndex() + " " + b.animBase()));
        h.runAfterDelay(70, () -> b.setHealth(70));
        h.runAfterDelay(130, () -> {
            h.assertTrue(!b.flight().flying() && b.animBase().startsWith("idle|walk|"), "landed for down: " + b.animBase());
            h.succeed();
        });
    }

    /** C158: an ability with land chosen in the air waits for the landing, then warns and strikes on the ground. */
    @GameTest(template = ARENA, timeoutTicks = 160)
    public static void aLandAbilityLandsFirstThenWarnsOnTheGround(GameTestHelper h) {
        BossEntity b = spawn(h, flyer("\"landing_ticks\":30", "[{\"id\":\"a\"}]"));
        double ground = b.getY();
        AbilityDef gust = ability("{\"type\":\"gust\",\"land\":true,\"telegraph\":10,\"radius\":4,\"speed\":1.2,\"damage\":1}");
        Pig pig = pig(h, 4, 6);
        h.runAfterDelay(60, () -> {
            h.assertTrue(b.flight().flying(), "flying first");
            b.fight().force(gust, pig, h.getLevel());
            h.assertTrue(b.fight().activeAbility() == null, "no warning yet: it lands first");
        });
        h.runAfterDelay(75, () -> h.assertTrue(b.flight().busy() && b.fight().activeAbility() == null, "landing, the gust not started"));
        h.runAfterDelay(95, () -> {
            h.assertTrue(!b.flight().flying() && b.getY() < ground + 0.8, "on the ground: dy " + (b.getY() - ground));
            h.assertTrue(b.fight().activeAbility() == gust, "the gust warns on the ground after the landing");
        });
        h.runAfterDelay(130, () -> {
            h.assertTrue(b.fight().activeAbility() == null, "the gust went off");
            h.assertTrue(!b.flight().flying(), "and it stays down (land)");
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 160)
    public static void landingTouchesDownAtTheImpactFrame(GameTestHelper h) {
        BossEntity b = spawn(h, flyer("\"landing_ticks\":30,\"land_in\":[\"down\"]", "[{\"id\":\"up\"},{\"id\":\"down\",\"hp_below\":50}]"));
        double ground = b.getY();
        int[] start = {0};
        h.runAfterDelay(60, () -> {
            h.assertTrue(b.flight().flying(), "flying first");
            b.setHealth(80);
        });
        h.runAfterDelay(63, () -> h.assertTrue(b.flight().busy() && b.flight().flying(), "landing: still gliding down"));
        h.runAfterDelay(76, () -> {
            h.assertTrue(!b.flight().flying() && b.flight().busy(), "touched down a third of the way in, absorbing on the ground");
            h.assertTrue(b.getY() < ground + 0.8, "on the ground: dy " + (b.getY() - ground));
        });
        h.runAfterDelay(100, () -> {
            h.assertTrue(!b.flight().busy() && !b.flight().flying(), "landed for the down phase");
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void aPerchedFlyerWaitsOnTheGroundUntilTheFight(GameTestHelper h) {
        BossEntity b = spawn(h, flyer("\"perch\":true", "[{\"id\":\"a\"}]"));
        h.runAfterDelay(30, () -> {
            h.assertTrue(!b.flight().flying() && !b.isNoGravity(), "perched while nobody fights it");
            b.fight().engage();
        });
        h.runAfterDelay(40, () -> {
            h.assertTrue(b.flight().flying(), "takes off when the fight starts");
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 140)
    public static void aCrashDiveFliesTheLineLandsAndOpensTheCore(GameTestHelper h) {
        BossEntity b = spawn(h, FLYER, flyer("", "[{\"id\":\"a\"}]"), new Vec3(1.5, 2, 1.5));
        Pig target = pig(h, 7, 7);
        float hp = target.getHealth();
        AbilityDef crash = ability("{\"type\":\"dive\",\"land\":true,\"at_target\":true,\"targets\":\"all\",\"telegraph\":10,\"duration\":8,"
                + "\"damage\":4,\"radius\":3,\"speed\":1.0}");
        h.runAfterDelay(40, () -> {
            h.assertTrue(b.flight().flying(), "in the air before the dive");
            float before = b.getHealth();
            ((BossPart) b.getParts()[0]).hurt(h.getLevel().damageSources().magic(), 10);
            h.assertTrue(Math.abs((before - b.getHealth()) - 2.0F) < 0.01, "the core is closed in the air (0.2 x 10): " + (before - b.getHealth()));
            b.setHealth(before);
            b.fight().force(crash, target, h.getLevel());
        });
        h.runAfterDelay(45, () -> h.assertTrue(b.flight().flying() && !b.flight().diving(), "it hovers while it warns"));
        h.runAfterDelay(53, () -> h.assertTrue(b.flight().diving() && b.flight().busy(), "diving"));
        h.runAfterDelay(62, () -> {
            h.assertTrue(!b.flight().diving() && !b.flight().flying(), "crashed into the spot and stays down");
            h.assertTrue(b.position().distanceTo(target.position()) < 2.5, "it went where the target stood: " + b.position().distanceTo(target.position()));
            h.assertTrue(target.getHealth() < hp, "the dive and the crash hurt the target");
            h.assertTrue(b.flight().groundedFor() > 30, "grounded for land_ticks: " + b.flight().groundedFor());
        });
        h.runAfterDelay(80, () -> {
            b.invulnerableTime = 0;
            float before = b.getHealth();
            ((BossPart) b.getParts()[0]).hurt(h.getLevel().damageSources().magic(), 10);
            h.assertTrue(Math.abs((before - b.getHealth()) - 30.0F) < 0.01, "the core is open on the ground (3 x 10): " + (before - b.getHealth()));
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void airAbilitiesWaitForTheAirAndGroundOnesForTheGround(GameTestHelper h) {
        BossEntity b = spawn(h, flyer("\"perch\":true", "[{\"id\":\"a\"}]"));
        AbilityDef air = ability("{\"type\":\"gust\",\"when\":\"air\"}");
        AbilityDef ground = ability("{\"type\":\"gust\",\"when\":\"ground\"}");
        AbilityDef any = ability("{\"type\":\"gust\"}");
        h.runAfterDelay(10, () -> {
            h.assertTrue(!b.fight().fitsFlight(air) && b.fight().fitsFlight(ground) && b.fight().fitsFlight(any), "standing: ground and any");
            b.fight().engage();
        });
        h.runAfterDelay(30, () -> {
            h.assertTrue(b.flight().flying(), "flying");
            h.assertTrue(b.fight().fitsFlight(air) && !b.fight().fitsFlight(ground) && b.fight().fitsFlight(any), "flying: air and any");
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 120)
    public static void vaelithPlaysItsAirClipsInTheAir(GameTestHelper h) {
        BossDefinition d = BossRegistry.get(Encounter.id("storm_wyrm")).orElse(null);
        h.assertTrue(d != null, "storm_wyrm loads");
        h.assertTrue(RigRegistry.problems(d).isEmpty(), "every part and grip bone exists: " + RigRegistry.problems(d));
        BossEntity b = spawn(h, Encounter.id("storm_wyrm"), d, new Vec3(4.5, 2, 4.5));
        h.runAfterDelay(5, () -> {
            h.assertTrue(!b.flight().flying(), "Vaelith perches until the fight");
            b.animator().play("hit", 0, false);
            h.assertTrue(b.action().clip().equals("hit"), "the ground hit on the ground: " + b.action().clip());
            b.fight().engage();
        });
        h.runAfterDelay(8, () -> h.assertTrue(b.action().clip().equals("takeoff") && b.flight().busy(), "the take-off clip plays: " + b.action().clip()));
        h.runAfterDelay(60, () -> {
            h.assertTrue(b.flight().flying(), "airborne");
            b.animator().play("hit", 0, false);
            h.assertTrue(b.action().clip().equals("hit_air"), "the air hit in the air: " + b.action().clip());
            b.animator().play("gust_windup", 20, true);
            h.assertTrue(b.action().clip().equals("gust_air_windup"), "an ability's air windup: " + b.action().clip());
            b.animator().play("bite_windup", 12, true);
            h.assertTrue(b.action().clip().equals("bite_windup"), "no air version: the clip itself: " + b.action().clip());
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void gustThrowsAwayAndTailStrikesBehind(GameTestHelper h) {
        BossEntity b = spawn(h, flyer("\"perch\":true", "[{\"id\":\"a\"}]"));
        Pig behind = pig(h, 4, 7);   // +z of the boss
        Pig front = pig(h, 4, 1);
        float hb = behind.getHealth(), hf = front.getHealth();
        AbilityDef tail = ability("{\"type\":\"tail_strike\",\"targets\":\"all\",\"telegraph\":6,\"radius\":4,\"angle\":120,\"damage\":3,\"speed\":1.0}");
        AbilityDef gust = ability("{\"type\":\"gust\",\"targets\":\"all\",\"telegraph\":4,\"radius\":5,\"damage\":0,\"speed\":1.2}");
        h.runAfterDelay(5, () -> b.fight().force(tail, behind, h.getLevel()));
        h.runAfterDelay(9, () -> {
            float yaw = b.getYRot();
            Vec3 facing = Vec3.directionFromRotation(0, yaw);
            h.assertTrue(facing.z < -0.5, "it turned its back on the target (faces -z): " + facing);
        });
        h.runAfterDelay(14, () -> {
            h.assertTrue(behind.getHealth() < hb, "the tail hit the pig behind");
            h.assertTrue(front.getHealth() == hf, "not the one in front of it");
            front.setDeltaMovement(Vec3.ZERO);
            b.fight().force(gust, front, h.getLevel());
        });
        h.runAfterDelay(20, () -> {
            Vec3 away = front.position().subtract(b.position()).multiply(1, 0, 1).normalize();
            h.assertTrue(front.getDeltaMovement().multiply(1, 0, 1).dot(away) > 0.3 || front.position().distanceTo(b.position()) > 3.6,
                    "the gust threw the pig away: " + front.getDeltaMovement());
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void lightningStrikesWhereItMarked(GameTestHelper h) {
        BossEntity b = spawn(h, flyer("\"perch\":true", "[{\"id\":\"a\"}]"));
        Pig p = pig(h, 6, 6);
        float hp = p.getHealth();
        AbilityDef bolt = ability("{\"type\":\"lightning\",\"targets\":\"all\",\"telegraph\":8,\"radius\":12,\"count\":1,\"damage\":4}");
        h.runAfterDelay(5, () -> b.fight().force(bolt, p, h.getLevel()));
        h.runAfterDelay(15, () -> {
            h.assertTrue(p.getHealth() < hp, "struck on its mark");
            h.assertTrue(!p.isOnFire(), "visual-only bolt: no fire");
            h.succeed();
        });
    }
}
