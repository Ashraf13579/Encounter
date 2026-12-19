package com.ashraf.encounter.gametest;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossPart;
import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.boss.climb.Climbing;
import com.ashraf.encounter.core.EncounterEntities;
import com.ashraf.encounter.party.Parties;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 0.6, the Ironhide Behemoth (D80 to D86): the quadruped rig on the server (parts and grips follow its bones), the run base loop
 * (D80), the breakable leg plates, the tower anchors only climbers can reach, and the phase speed-ups that make it run.
 */
@GameTestHolder(Encounter.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BehemothGameTests {
    private static final String ARENA = "test_arena";
    private static final ResourceLocation BEHEMOTH = Encounter.id("ironhide_behemoth");

    private BehemothGameTests() {}

    private static BossEntity spawn(GameTestHelper h, BossDefinition d) {
        BossEntity boss = EncounterEntities.BOSS.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 4.5));
        boss.moveTo(at.x, at.y, at.z, 0, 0);
        boss.setDefinition(BEHEMOTH, d);
        boss.setHome(BlockPos.containing(at));
        h.getLevel().addFreshEntity(boss);
        return boss;
    }

    private static int slot(BossDefinition d, String part) {
        for (int i = 0; i < d.parts().size(); i++) if (d.parts().get(i).id().equals(part)) return i;
        throw new IllegalStateException("no part " + part);
    }

    private static Vec3 partAt(BossEntity b, int slot) {
        BossPart p = (BossPart) b.getParts()[slot];
        // in the boss's own frame (x left, z forward), as if it faced +z: it may turn in its first ticks (C99: 1 run in 10 failed so)
        double dx = p.getX() - b.getX(), dz = p.getZ() - b.getZ(), yaw = Math.toRadians(b.yBodyRot);
        return new Vec3(dx * Math.cos(yaw) + dz * Math.sin(yaw), p.getY() + p.getBbHeight() / 2 - b.getY(), -dx * Math.sin(yaw) + dz * Math.cos(yaw));
    }

    private static float hitPart(GameTestHelper h, BossEntity b, int slot, float amount) {
        float before = b.getHealth();
        b.invulnerableTime = 0;
        ((BossPart) b.getParts()[slot]).hurt(h.getLevel().damageSources().magic(), amount);
        return before - b.getHealth();
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void behemothLoadsWithItsRigAndItsPartsSitOnTheBody(GameTestHelper h) {
        BossDefinition d = BossRegistry.get(BEHEMOTH).orElse(null);
        h.assertTrue(d != null, "the Behemoth's JSON loads (see /encounter errors)");
        h.assertTrue(d.parts().size() == BossDefinition.MAX_PARTS && d.usesBones(), "12 parts, on bones");
        BossEntity b = spawn(h, d);
        h.runAfterDelay(4, () -> {
            h.assertTrue(b.animator().rig() != null, "the server rig data/encounter/encounter/rig/ironhide_behemoth is there");
            h.assertTrue(b.animator().partLocal() != null && b.animator().gripLocal() != null, "parts and grips are posed");
            // facing +z (yaw 0): the head is in front, the rump behind, the tower's top grip high over the back
            Vec3 head = partAt(b, slot(d, "head")), rump = partAt(b, slot(d, "rump")), plate = partAt(b, slot(d, "front_left_plate"));
            h.assertTrue(head.z > 2.0 && head.y > 1.2 && head.y < 3.2, "head in front at head height: " + head);
            h.assertTrue(rump.z < 0.5 && rump.y > 1.5, "rump behind: " + rump);
            h.assertTrue(plate.y < 1.6 && plate.z > 1.0 && plate.x > 0.4, "the front left greave low on the front left leg: " + plate);
            Vec3 top = b.climb().gripWorld(d.climb().points().size() - 2).subtract(b.position());
            h.assertTrue(top.y > 4.8, "the tower-top grip is high on the tower: " + top);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void itRunsWhenFastWalksWhenSlowAndIdlesStill(GameTestHelper h) {
        BossDefinition d = BossRegistry.get(BEHEMOTH).orElseThrow();
        BossEntity b = spawn(h, d);
        h.runAfterDelay(3, () -> {   // the server's base-loop choice for a given ground speed (blocks/s), as aiStep feeds it
            var anim = b.animator();
            anim.tick(d, 5.0);
            h.assertTrue("run".equals(anim.clock().base()), "5 b/s runs (walk_speed 1.59, run_speed 4.39): " + anim.clock().base());
            anim.tick(d, 2.9);
            h.assertTrue("run".equals(anim.clock().base()), "2.9 b/s keeps running (hysteresis): " + anim.clock().base());
            anim.tick(d, 2.0);
            h.assertTrue("walk".equals(anim.clock().base()), "2 b/s walks: " + anim.clock().base());
            anim.tick(d, 3.1);
            h.assertTrue("walk".equals(anim.clock().base()), "3.1 b/s keeps walking (hysteresis): " + anim.clock().base());
            anim.tick(d, 0.0);
            h.assertTrue("idle".equals(anim.clock().base()), "standing still idles: " + anim.clock().base());
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void brokenGreavesSlowItAndAResetRepairsThem(GameTestHelper h) {
        BossDefinition d = BossRegistry.get(BEHEMOTH).orElseThrow();
        BossEntity b = spawn(h, d);
        double base = b.getAttribute(Attributes.MOVEMENT_SPEED).getValue();
        int fr = slot(d, "front_right_plate"), bl = slot(d, "back_left_plate");
        h.runAfterDelay(3, () -> {
            hitPart(h, b, fr, 230);
            h.assertTrue(b.partBroken(fr), "230 raw breaks a greave (hp 120 counts the raw hit)");
            hitPart(h, b, bl, 230);
            double two = b.getAttribute(Attributes.MOVEMENT_SPEED).getValue();
            h.assertTrue(b.partBroken(bl) && Math.abs(two / base - 0.8) < 0.01, "two greaves: 20% slower, got x" + two / base);
            b.fight().resetFight(d, h.getLevel());
            h.assertTrue(!b.partBroken(fr) && Math.abs(b.getAttribute(Attributes.MOVEMENT_SPEED).getValue() - base) < 1e-6, "a lost fight repairs them");
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void onlyAClimberCanTearAnAnchorAndItStripsArmour(GameTestHelper h) {
        BossDefinition d = BossRegistry.get(BEHEMOTH).orElseThrow();
        BossEntity b = spawn(h, d);
        b.setNoAi(true);
        TestClimber a = new TestClimber(h.getLevel(), "AnchorA");
        Vec3 at = h.absoluteVec(new Vec3(1.5, 2, 4.5));
        a.moveTo(at.x, at.y, at.z);
        Parties.addTestPlayer(a);
        int anchor = slot(d, "front_left_anchor");
        int saddle = -1;
        for (int i = 0; i < d.climb().points().size(); i++) if (d.climb().points().get(i).id().equals("left_saddle")) saddle = i;
        int grip = saddle;
        BossPart part = (BossPart) b.getParts()[anchor];
        h.runAfterDelay(4, () -> {
            float hp = b.getHealth();
            h.assertTrue(!part.hurt(h.getLevel().damageSources().playerAttack(a), 10) && b.getHealth() == hp, "from the ground the anchor cannot be hit");
            Vec3 g = b.climb().gripWorld(grip);
            a.moveTo(g.x, g.y - 1.6, g.z);
            a.setOnGround(false);
            h.assertTrue(Climbing.tryGrab(a) == grip, "a climber grabs the left saddle grip");
            b.invulnerableTime = 0;
            double armour = b.getAttribute(Attributes.ARMOR).getValue();
            h.assertTrue(part.hurt(h.getLevel().damageSources().playerAttack(a), 40) && !b.partBroken(anchor), "part hp counts the raw hit: 40 of 70");
            b.invulnerableTime = 0;
            h.assertTrue(part.hurt(h.getLevel().damageSources().playerAttack(a), 40) && b.partBroken(anchor), "80 raw tears the anchor (hp 70)");
            h.assertTrue(Math.abs(b.getAttribute(Attributes.ARMOR).getValue() - (armour - 3)) < 1e-6, "a torn anchor strips 3 armour: " + b.getAttribute(Attributes.ARMOR).getValue());
            b.fight().resetFight(d, h.getLevel());
            h.assertTrue(Math.abs(b.getAttribute(Attributes.ARMOR).getValue() - armour) < 1e-6 && !b.partBroken(anchor), "a lost fight re-straps the tower");
            a.stopRiding();
            Parties.removeTestPlayer(a);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void rampageAndUnboundMakeItFasterAndResetUndoesIt(GameTestHelper h) {
        BossDefinition d = BossRegistry.get(BEHEMOTH).orElseThrow();
        BossEntity b = spawn(h, d);
        double base = b.getAttribute(Attributes.MOVEMENT_SPEED).getValue();
        h.runAfterDelay(3, () -> b.setHealth(b.getMaxHealth() * 0.55F));
        h.runAfterDelay(60, () -> {
            h.assertTrue(b.phaseId().equals("rampage"), "rampage: " + b.phaseId());
            h.assertTrue(Math.abs(b.getAttribute(Attributes.MOVEMENT_SPEED).getValue() / base - 1.6) < 0.01, "rampage: 60% faster");
            b.setHealth(b.getMaxHealth() * 0.2F);
        });
        h.runAfterDelay(130, () -> {
            h.assertTrue(b.phaseId().equals("unbound"), "unbound: " + b.phaseId());
            h.assertTrue(Math.abs(b.getAttribute(Attributes.MOVEMENT_SPEED).getValue() / base - 2.0) < 0.01, "unbound: twice the speed");
            b.fight().resetFight(d, h.getLevel());
            h.assertTrue(Math.abs(b.getAttribute(Attributes.MOVEMENT_SPEED).getValue() - base) < 1e-6, "on_reset removes both");
            h.succeed();
        });
    }
}
