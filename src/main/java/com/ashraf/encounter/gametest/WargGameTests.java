package com.ashraf.encounter.gametest;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.core.EncounterEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 0.6, the Ash Warg: the quadruped template's second beast (docs/TEMPLATES.md). Proves that a beast made from the template alone
 * loads with its rig, picks idle, walk and run by ground speed like the Behemoth, and that its frenzy speeds it up until a reset.
 */
@GameTestHolder(Encounter.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WargGameTests {
    private static final String ARENA = "test_arena";
    private static final ResourceLocation WARG = Encounter.id("ash_warg");

    private WargGameTests() {}

    private static BossEntity spawn(GameTestHelper h, BossDefinition d) {
        BossEntity boss = EncounterEntities.BOSS.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 4.5));
        boss.moveTo(at.x, at.y, at.z, 0, 0);
        boss.setDefinition(WARG, d);
        boss.setHome(BlockPos.containing(at));
        h.getLevel().addFreshEntity(boss);
        return boss;
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void wargLoadsWithItsRigAndPicksItsGaitBySpeed(GameTestHelper h) {
        BossDefinition d = BossRegistry.get(WARG).orElse(null);
        h.assertTrue(d != null, "the Ash Warg's JSON loads (see /encounter errors)");
        BossEntity b = spawn(h, d);
        h.runAfterDelay(3, () -> {
            var anim = b.animator();
            h.assertTrue(anim.rig() != null, "the server rig data/encounter/encounter/rig/ash_warg is there");
            anim.tick(d, 9.0);
            h.assertTrue("run".equals(anim.clock().base()), "9 b/s runs (walk_speed 2.05, run_speed 8.36): " + anim.clock().base());
            anim.tick(d, 1.5);
            h.assertTrue("walk".equals(anim.clock().base()), "1.5 b/s walks: " + anim.clock().base());
            anim.tick(d, 0.0);
            h.assertTrue("idle".equals(anim.clock().base()), "standing still idles: " + anim.clock().base());
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 120)
    public static void frenzyMakesItFasterAndResetUndoesIt(GameTestHelper h) {
        BossDefinition d = BossRegistry.get(WARG).orElseThrow();
        BossEntity b = spawn(h, d);
        double base = b.getAttribute(Attributes.MOVEMENT_SPEED).getValue();
        h.runAfterDelay(3, () -> b.setHealth(b.getMaxHealth() * 0.35F));
        h.runAfterDelay(60, () -> {
            h.assertTrue(b.phaseId().equals("frenzy"), "frenzy: " + b.phaseId());
            h.assertTrue(Math.abs(b.getAttribute(Attributes.MOVEMENT_SPEED).getValue() / base - 1.3) < 0.01, "frenzy: 30% faster");
            b.fight().resetFight(d, h.getLevel());
            h.assertTrue(Math.abs(b.getAttribute(Attributes.MOVEMENT_SPEED).getValue() - base) < 1e-6, "on_reset removes it");
            h.succeed();
        });
    }
}
