package com.ashraf.encounter.gametest;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.AbilityDef;
import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossPart;
import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.boss.anim.RigRegistry;
import com.ashraf.encounter.boss.climb.Climbing;
import com.ashraf.encounter.core.EncounterEntities;
import com.ashraf.encounter.party.Parties;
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

/** 0.4 boss tech on a real test server: clips driven by the fight, parts on animated bones, phase and death timing, body size, climbing, flight. */
@GameTestHolder(Encounter.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BossTechGameTests {
    private static final String ARENA = "test_arena";
    private static final ResourceLocation KNIGHT = Encounter.id("test_knight");

    private BossTechGameTests() {}

    private static BossDefinition parse(String json) {
        return BossDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow(IllegalStateException::new);
    }

    private static AbilityDef ability(String json) {
        return AbilityDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow(IllegalStateException::new);
    }

    /** The shipped knight with its phases replaced, so no ability fires by itself during a test. */
    private static BossDefinition quietKnight(String phases) {
        BossDefinition k = BossRegistry.get(KNIGHT).orElseThrow();
        BossDefinition p = parse("{\"name\":\"q\",\"health\":400,\"phases\":" + phases + "}");
        return new BossDefinition(k.name(), k.health(), k.armor(), 0.05, k.attackDamage(), k.followRange(), k.bodyMultiplier(), k.bodyHittable(),
                k.model(), k.bar(), k.parts(), k.reset(), k.respawn(), k.loot(), k.scaling(), p.phases(), k.animations(), k.body(), k.movement(), k.climb());
    }

    private static BossEntity spawn(GameTestHelper h, ResourceLocation id, BossDefinition d) {
        BossEntity boss = EncounterEntities.BOSS.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 4.5));
        boss.moveTo(at.x, at.y, at.z, 0, 0);
        boss.setDefinition(id, d);
        boss.setHome(BlockPos.containing(at));
        h.getLevel().addFreshEntity(boss);
        return boss;
    }

    private static TestClimber climber(GameTestHelper h, String name) {
        TestClimber p = new TestClimber(h.getLevel(), name);
        Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 1.5));
        p.moveTo(at.x, at.y, at.z);
        Parties.addTestPlayer(p);   // so the climbing tick sees it as online
        return p;
    }

    /** Puts {@code p} just under grip {@code i} of the boss (in the air) and asks to grab, the same server path as the client's intent. */
    private static int grabAt(BossEntity b, TestClimber p, int i) {
        Vec3 g = b.climb().gripWorld(i);
        p.moveTo(g.x, g.y - 1.6, g.z);
        p.setOnGround(false);
        return Climbing.tryGrab(p);
    }

    private static int slot(BossDefinition d, String part) {
        for (int i = 0; i < d.parts().size(); i++) if (d.parts().get(i).id().equals(part)) return i;
        throw new IllegalStateException("no part " + part);
    }

    private static double partY(BossEntity b, int slot) {
        BossPart p = (BossPart) b.getParts()[slot];
        return p.getY() + p.getBbHeight() / 2 - b.getY();
    }

    @GameTest(template = ARENA)
    public static void knightLoadsWithItsServerRigAndBodySize(GameTestHelper h) {
        BossDefinition d = BossRegistry.get(KNIGHT).orElse(null);
        h.assertTrue(d != null, "test_knight loads");
        var rig = RigRegistry.get(Encounter.id("knight")).orElse(null);
        h.assertTrue(rig != null && rig.bones().size() == 17 && rig.clip("slam_windup") != null, "the server has the knight rig with its clips");
        h.assertTrue(RigRegistry.problems(d).isEmpty(), "every part and grip bone exists: " + RigRegistry.problems(d));
        BossEntity k = spawn(h, KNIGHT, d);
        h.assertTrue(Math.abs(k.getBbHeight() - 4.9) < 0.01 && Math.abs(k.getBbWidth() - 2.0) < 0.01, "body 2.0 x 4.9, got " + k.getBbWidth() + " x " + k.getBbHeight());
        BossEntity w = spawn(h, Encounter.id("test_warden"), BossRegistry.get(Encounter.id("test_warden")).orElseThrow());
        h.assertTrue(Math.abs(w.getBbHeight() - 1.95 * 2.0) < 0.01, "a boss without body keeps the old box (scale 2): " + w.getBbHeight());
        h.succeed();
    }

    @GameTest(template = ARENA, timeoutTicks = 120)
    public static void windupLastsTheTelegraphThenTheReleasePlays(GameTestHelper h) {
        BossDefinition d = quietKnight("[{\"id\":\"a\"}]");
        BossEntity b = spawn(h, KNIGHT, d);
        Pig pig = h.spawn(EntityType.PIG, 4.5F, 2, 0.5F);
        AbilityDef slam = ability("{\"type\":\"aoe_circle\",\"animation\":\"slam\",\"telegraph\":30,\"radius\":2,\"damage\":1}");
        int sword = slot(d, "sword");
        h.runAfterDelay(5, () -> b.fight().force(slam, pig, h.getLevel()));
        h.runAfterDelay(7, () -> {
            var a = b.action();
            h.assertTrue(a.clip().equals("slam_windup") && a.hold() && a.durationTicks() == 30, "windup held for the telegraph: " + a);
        });
        h.runAfterDelay(34, () -> {
            h.assertTrue(b.action().clip().equals("slam_windup"), "still winding up at the end of the telegraph");
            h.assertTrue(partY(b, sword) > 3.8, "the sword part is up over the head with the bone: y " + partY(b, sword));
        });
        h.runAfterDelay(44, () -> {
            h.assertTrue(b.action().clip().equals("slam_release"), "release after the telegraph: " + b.action());
            h.assertTrue(partY(b, sword) < 1.6, "the sword part came down with the release: y " + partY(b, sword));
        });
        h.runAfterDelay(70, () -> {
            // the 4.9-block knight touches the 5-block arena's roof, so a "hit" flinch may follow; the release itself must be over
            var a = b.action();
            h.assertTrue(!a.clip().startsWith("slam") || !b.animator().clock().actionActive(h.getLevel().getGameTime()), "the release ended: " + a);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void phaseEnterPlaysItsClipAndTheBossCannotBeHurtMeanwhile(GameTestHelper h) {
        BossDefinition d = quietKnight("[{\"id\":\"a\"},{\"id\":\"b\",\"hp_below\":50,\"enter_invulnerable\":20}]");
        BossEntity b = spawn(h, KNIGHT, d);
        h.runAfterDelay(3, () -> b.setHealth(b.getMaxHealth() * 0.4F));
        h.runAfterDelay(6, () -> {
            h.assertTrue(b.phaseIndex() == 1, "phase b started");
            h.assertTrue(b.action().clip().equals("phase_enter"), "the boss's phase_enter clip plays: " + b.action());
            float hp = b.getHealth();
            b.hurt(h.getLevel().damageSources().generic(), 10);
            h.assertTrue(b.getHealth() == hp, "no damage in the window");
        });
        h.runAfterDelay(35, () -> {
            float hp = b.getHealth();
            b.invulnerableTime = 0;
            b.hurt(h.getLevel().damageSources().generic(), 10);
            h.assertTrue(b.getHealth() < hp, "damage again after the window");
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 120)
    public static void deathClipKeepsTheBodyUntilItEnds(GameTestHelper h) {
        BossEntity b = spawn(h, KNIGHT, quietKnight("[{\"id\":\"a\"}]"));
        int expected = b.animator().deathTicks();
        h.assertTrue(expected >= 60, "2.6 s death clip: " + expected + " ticks");
        h.runAfterDelay(3, () -> b.hurt(h.getLevel().damageSources().genericKill(), 10000));
        h.runAfterDelay(30, () -> {
            h.assertTrue(!b.isRemoved() && b.isDeadOrDying(), "the body stays while the death clip plays (vanilla removes it at 20)");
            h.assertTrue(b.action().clip().equals("death") && b.action().hold(), "death plays and holds: " + b.action());
        });
        h.runAfterDelay(expected + 8, () -> {
            h.assertTrue(b.isRemoved(), "removed after the clip");
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void climbersGrabOneGripEachHopAndLetGo(GameTestHelper h) {
        BossEntity b = spawn(h, KNIGHT, quietKnight("[{\"id\":\"a\"}]"));
        TestClimber a = climber(h, "ClimbA"), c = climber(h, "ClimbC");
        h.runAfterDelay(3, () -> {
            h.assertTrue(b.climb().gripWorld(0) != null, "grips are placed");
            a.setOnGround(true);
            Vec3 g = b.climb().gripWorld(0);
            a.moveTo(g.x, g.y - 1.6, g.z);
            h.assertTrue(Climbing.tryGrab(a) == -1, "no grab from the ground: jump first");
            h.assertTrue(grabAt(b, a, 0) == 0 && a.getVehicle() == b, "grab the back grip");
            int other = grabAt(b, c, 0);
            h.assertTrue(other != 0, "one player per grip: the second one gets another grip or none, got " + other);
            if (c.getVehicle() == b) c.stopRiding();
        });
        h.runAfterDelay(6, () -> {
            Vec3 hang = b.climb().hangPosition(0, 1.5);
            h.assertTrue(a.position().distanceTo(hang) < 0.6, "held at the grip: " + a.position() + " vs " + hang);
            h.assertTrue(b.climb().moveTo(a, 1) && b.climb().gripOf(a) == 1 && !b.climb().taken(0), "hop to back_high frees back_low");
            h.assertTrue(Climbing.staminaFraction(a) < 1.0, "stamina drains while holding");
        });
        h.runAfterDelay(9, () -> {
            h.assertTrue(a.position().distanceTo(b.climb().hangPosition(1, 1.5)) < 0.6, "moved with the hop");
            a.stopRiding();   // what sneaking does (vanilla dismount)
        });
        h.runAfterDelay(11, () -> {
            h.assertTrue(a.getVehicle() == null && !b.climb().taken(1), "let go: the grip is free");
            Parties.removeTestPlayer(a);
            Parties.removeTestPlayer(c);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void anEmptyStaminaBarDropsTheClimber(GameTestHelper h) {
        BossDefinition d = quietKnight("[{\"id\":\"a\"}]");
        BossEntity b = spawn(h, KNIGHT, d);
        TestClimber a = climber(h, "TiredA");
        h.runAfterDelay(3, () -> {
            Climbing.setStamina(a, d.climb(), 10);
            h.assertTrue(grabAt(b, a, 1) == -1 && a.getVehicle() == null, "too tired to grab (below min_grab)");
        });
        h.runAfterDelay(10, () -> {
            Climbing.setStamina(a, d.climb(), 21);
            h.assertTrue(grabAt(b, a, 1) == 1, "grabs with enough stamina");
            Climbing.setStamina(a, d.climb(), 0.5);
        });
        h.runAfterDelay(16, () -> {
            h.assertTrue(a.getVehicle() == null, "fell off at zero stamina");
            h.assertTrue(!b.climb().taken(1), "grip freed");
            Parties.removeTestPlayer(a);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void shakeOffThrowsTheUnbracedAndCostsTheBracedStamina(GameTestHelper h) {
        BossDefinition d = quietKnight("[{\"id\":\"a\"}]");
        BossEntity b = spawn(h, KNIGHT, d);
        Pig pig = h.spawn(EntityType.PIG, 4.5F, 2, 8.5F);
        TestClimber loose = climber(h, "LooseA"), brace = climber(h, "BraceB");
        AbilityDef shake = ability("{\"type\":\"shake_off\",\"telegraph\":10,\"damage\":2,\"speed\":1.2,\"amount\":0.3}");
        h.runAfterDelay(3, () -> {
            h.assertTrue(grabAt(b, loose, 2) == 2 && grabAt(b, brace, 3) == 3, "both grab a shoulder");
            brace.setJumping(true);   // holding jump = bracing
            b.fight().force(shake, pig, h.getLevel());
        });
        h.runAfterDelay(8, () -> h.assertTrue(b.climb().shaking(), "the boss shakes during the telegraph"));
        h.runAfterDelay(16, () -> {
            h.assertTrue(loose.getVehicle() == null, "the unbraced climber is thrown");
            Vec3 v = loose.getDeltaMovement();
            h.assertTrue(Math.sqrt(v.x * v.x + v.z * v.z) > 0.8 && v.y > 0.3, "flung out and up: " + v);
            h.assertTrue(brace.getVehicle() == b, "the braced climber holds on");
            h.assertTrue(Climbing.staminaFraction(brace) < 0.65, "and paid for it (0.3 of the bar plus the shake drain): " + Climbing.staminaFraction(brace));
            brace.stopRiding();
            Parties.removeTestPlayer(loose);
            Parties.removeTestPlayer(brace);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void climbOnlyPartsTakeDamageOnlyFromClimbers(GameTestHelper h) {
        BossDefinition d = quietKnight("[{\"id\":\"a\"}]");
        BossEntity b = spawn(h, KNIGHT, d);
        TestClimber a = climber(h, "CrownA");
        BossPart crown = (BossPart) b.getParts()[slot(d, "crown")];
        h.runAfterDelay(3, () -> {
            float hp = b.getHealth();
            h.assertTrue(!crown.hurt(h.getLevel().damageSources().playerAttack(a), 5) && b.getHealth() == hp, "a player on the ground cannot hurt the crown");
            h.assertTrue(grabAt(b, a, 4) == 4, "climb to the crown grip");
            b.invulnerableTime = 0;
            h.assertTrue(crown.hurt(h.getLevel().damageSources().playerAttack(a), 5) && b.getHealth() < hp, "a climber can (x3)");
            a.stopRiding();
            Parties.removeTestPlayer(a);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void flyingBossHoversAndLandsInItsLandPhase(GameTestHelper h) {
        BossDefinition d = parse("{\"name\":\"Flyer\",\"health\":100,\"movement\":{\"mode\":\"fly\",\"fly_height\":1.8,\"fly_speed\":0.6,\"land_in\":[\"down\"]},"
                + "\"phases\":[{\"id\":\"up\"},{\"id\":\"down\",\"hp_below\":50}]}");
        BossEntity b = spawn(h, Encounter.id("test_flyer"), d);
        double ground = b.getY();
        h.runAfterDelay(80, () -> {
            h.assertTrue(b.isNoGravity() && b.flight().flying(), "flying");
            // the arena is 5 blocks tall, so a low fly_height; the aim is fly_height over the boss's home (where it stood)
            h.assertTrue(Math.abs(b.getMoveControl().getWantedY() - ground - 1.8) < 0.6, "aims fly_height over home: " + (b.getMoveControl().getWantedY() - ground));
            h.assertTrue(b.getY() > ground + 1.2, "rose toward fly_height 1.8: dy " + (b.getY() - ground));
            b.setHealth(40);
        });
        h.runAfterDelay(160, () -> {
            h.assertTrue(!b.isNoGravity() && !b.flight().flying(), "landed for the down phase");
            h.assertTrue(b.getY() < ground + 0.6, "back on the ground: dy " + (b.getY() - ground));
            h.succeed();
        });
    }

    /** Review C54: no part breaks while the phase enter window holds damage off, nor on the corpse during the death clip. */
    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void partsDoNotBreakInThePhaseWindowNorOnTheCorpse(GameTestHelper h) {
        BossDefinition d = quietKnight("[{\"id\":\"a\"},{\"id\":\"b\",\"hp_below\":50,\"enter_invulnerable\":40}]");
        BossEntity b = spawn(h, KNIGHT, d);
        TestClimber a = climber(h, "BreakA");
        int crown = slot(d, "crown");
        h.runAfterDelay(3, () -> {
            h.assertTrue(grabAt(b, a, 4) == 4, "climb to the crown grip");
            b.setHealth(b.getMaxHealth() * 0.4F);
        });
        h.runAfterDelay(6, () -> {
            h.assertTrue(b.fight().invulnerableTicks() > 0, "in the phase window");
            ((BossPart) b.getParts()[crown]).hurt(h.getLevel().damageSources().playerAttack(a), 200);
            h.assertTrue(!b.partBroken(crown), "the crown (hp 60) does not break in the window");
            a.stopRiding();
            b.hurt(h.getLevel().damageSources().genericKill(), 100000);
        });
        h.runAfterDelay(12, () -> {
            h.assertTrue(b.isDeadOrDying() && !b.isRemoved(), "dying, body still there");
            h.assertTrue(!((BossPart) b.getParts()[crown]).hurt(h.getLevel().damageSources().playerAttack(a), 200) && !b.partBroken(crown), "no breaking on the corpse");
            Parties.removeTestPlayer(a);
            h.succeed();
        });
    }

    /** Review C54: a flyer that dies comes down (the AI step no longer runs for a dying mob). */
    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void aDyingFlyerFalls(GameTestHelper h) {
        BossDefinition d = parse("{\"name\":\"Flyer\",\"health\":100,\"movement\":{\"mode\":\"fly\",\"fly_height\":1.8},\"phases\":[{\"id\":\"up\"}]}");
        BossEntity b = spawn(h, Encounter.id("test_flyer"), d);
        h.runAfterDelay(40, () -> {
            h.assertTrue(b.isNoGravity(), "flying");
            b.hurt(h.getLevel().damageSources().genericKill(), 10000);
            h.assertTrue(!b.isNoGravity(), "gravity back at death");
            h.succeed();
        });
    }

    /** Review C54: a rider with no grip (as after a logout saved the climber with the boss) is put off, and gets no climber protection. */
    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void aRiderWithoutAGripIsPutOff(GameTestHelper h) {
        BossEntity b = spawn(h, KNIGHT, quietKnight("[{\"id\":\"a\"}]"));
        TestClimber a = climber(h, "NoGrip");
        h.runAfterDelay(3, () -> {
            h.assertTrue(a.startRiding(b, true), "forced on without a grip");
        });
        h.runAfterDelay(6, () -> {
            h.assertTrue(a.getVehicle() == null, "put off: no grip, no ride");
            Parties.removeTestPlayer(a);
            h.succeed();
        });
    }
}
