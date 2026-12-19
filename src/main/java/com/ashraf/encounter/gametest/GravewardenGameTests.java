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
 * 0.6, the Gravewarden: the biped template's second boss (docs/TEMPLATES.md). Proves that a biped made from the template's clip
 * builders loads with its rig and picks idle and walk by ground speed, and that its risen phase speeds it up until a reset.
 */
@GameTestHolder(Encounter.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GravewardenGameTests {
    private static final String ARENA = "test_arena";
    private static final ResourceLocation WARDEN = Encounter.id("gravewarden");

    private GravewardenGameTests() {}

    private static BossEntity spawn(GameTestHelper h, BossDefinition d) {
        BossEntity boss = EncounterEntities.BOSS.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 4.5));
        boss.moveTo(at.x, at.y, at.z, 0, 0);
        boss.setDefinition(WARDEN, d);
        boss.setHome(BlockPos.containing(at));
        h.getLevel().addFreshEntity(boss);
        return boss;
    }

    @GameTest(template = ARENA, timeoutTicks = 40)
    public static void gravewardenLoadsWithItsRigAndWalksBySpeed(GameTestHelper h) {
        BossDefinition d = BossRegistry.get(WARDEN).orElse(null);
        h.assertTrue(d != null, "the Gravewarden's JSON loads (see /encounter errors)");
        BossEntity b = spawn(h, d);
        h.runAfterDelay(3, () -> {
            var anim = b.animator();
            h.assertTrue(anim.rig() != null, "the server rig data/encounter/encounter/rig/gravewarden is there");
            anim.tick(d, 1.5);
            h.assertTrue("walk".equals(anim.clock().base()), "1.5 b/s walks: " + anim.clock().base());
            anim.tick(d, 0.0);
            h.assertTrue("idle".equals(anim.clock().base()), "standing still idles: " + anim.clock().base());
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 120)
    public static void risenMakesItFasterAndResetUndoesIt(GameTestHelper h) {
        BossDefinition d = BossRegistry.get(WARDEN).orElseThrow();
        BossEntity b = spawn(h, d);
        double base = b.getAttribute(Attributes.MOVEMENT_SPEED).getValue();
        h.runAfterDelay(3, () -> b.setHealth(b.getMaxHealth() * 0.45F));
        h.runAfterDelay(60, () -> {
            h.assertTrue(b.phaseId().equals("risen"), "risen: " + b.phaseId());
            h.assertTrue(Math.abs(b.getAttribute(Attributes.MOVEMENT_SPEED).getValue() / base - 1.2) < 0.01, "risen: 20% faster");
            b.fight().resetFight(d, h.getLevel());
            h.assertTrue(Math.abs(b.getAttribute(Attributes.MOVEMENT_SPEED).getValue() - base) < 1e-6, "on_reset removes it");
            h.succeed();
        });
    }
}
