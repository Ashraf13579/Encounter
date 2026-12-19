package com.ashraf.encounter.gametest;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.arena.Arenas;
import com.ashraf.encounter.boss.AbilityDef;
import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossPart;
import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.boss.BossSpawners;
import com.ashraf.encounter.core.EncounterEntities;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 0.5, the Hollow King (D62 to D64, D75 to D79): the cleave arc, combos ({@code then}), {@code on_reset}, the beam aimed at the target,
 * the King's breakable pauldrons and his heart, and the throne hall with its placed boss and braziers.
 */
@GameTestHolder(Encounter.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KingGameTests {
    private static final String ARENA = "test_arena";
    private static final ResourceLocation KING = Encounter.id("hollow_king");

    private KingGameTests() {}

    private static BossDefinition parse(String json) {
        return BossDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow(IllegalStateException::new);
    }

    private static AbilityDef ability(String json) {
        return AbilityDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow(IllegalStateException::new);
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

    private static Pig pig(GameTestHelper h, double x, double z) {
        Pig p = h.spawn(EntityType.PIG, new Vec3(x, 2, z));
        p.setNoAi(true);   // stays where it is put
        return p;
    }

    private static int slot(BossDefinition d, String part) {
        for (int i = 0; i < d.parts().size(); i++) if (d.parts().get(i).id().equals(part)) return i;
        throw new IllegalStateException("no part " + part);
    }

    /** One hit on a hitbox part, the way a melee hit on that box arrives; magic damage skips armour so multipliers compare exactly. */
    private static float hitPart(GameTestHelper h, BossEntity b, int slot, float amount) {
        float before = b.getHealth();
        b.invulnerableTime = 0;
        ((BossPart) b.getParts()[slot]).hurt(h.getLevel().damageSources().magic(), amount);
        return before - b.getHealth();
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void cleaveHitsTheArcInFrontNotBehindNorBeside(GameTestHelper h) {
        BossEntity b = spawn(h, Encounter.id("cleave_test"), parse("{\"name\":\"c\",\"health\":200,\"speed\":0.3,\"phases\":[{\"id\":\"a\"}]}"));
        Pig front = pig(h, 4.5, 7.5), behind = pig(h, 4.5, 1.5), side = pig(h, 7.5, 4.5);
        AbilityDef cleave = ability("{\"type\":\"cleave\",\"radius\":4,\"angle\":120,\"telegraph\":12,\"damage\":4,\"targets\":\"all\"}");
        Vec3[] start = new Vec3[1];
        h.runAfterDelay(4, () -> {
            b.fight().force(cleave, front, h.getLevel());
            start[0] = b.position();
        });
        h.runAfterDelay(12, () -> {
            h.assertTrue(b.position().distanceTo(start[0]) < 0.05, "the boss stands still while it winds up: moved " + b.position().distanceTo(start[0]));
            h.assertTrue(Math.abs(Mth.wrapDegrees(b.yBodyRot)) < 10, "it faces the locked direction (+z): body yaw " + b.yBodyRot);
        });
        h.runAfterDelay(22, () -> {
            h.assertTrue(front.getHealth() < front.getMaxHealth(), "the pig in front is hit");
            h.assertTrue(behind.getHealth() == behind.getMaxHealth(), "the pig behind is not hit");
            h.assertTrue(side.getHealth() == side.getMaxHealth(), "the pig at 90 degrees (outside a 120-degree arc) is not hit");
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void aComboRunsItsFollowUpsInOrder(GameTestHelper h) {
        BossEntity b = spawn(h, Encounter.id("combo_test"), parse("{\"name\":\"c\",\"health\":200,\"phases\":[{\"id\":\"a\"}]}"));
        Pig target = pig(h, 4.5, 8.0);
        AbilityDef combo = ability("{\"type\":\"command\",\"command\":\"tag @s add head\",\"telegraph\":2,\"then\":["
                + "{\"type\":\"command\",\"command\":\"tag @s add first\",\"telegraph\":6},"
                + "{\"type\":\"command\",\"command\":\"tag @s add second\",\"telegraph\":6}]}");
        h.runAfterDelay(3, () -> b.fight().force(combo, target, h.getLevel()));
        h.runAfterDelay(11, () -> {
            h.assertTrue(b.getTags().contains("head") && !b.getTags().contains("first"), "head done, first still winding up: " + b.getTags());
            h.assertTrue(b.fight().inCombo(), "the combo has a follow-up to come");
        });
        h.runAfterDelay(18, () -> h.assertTrue(b.getTags().contains("first") && !b.getTags().contains("second"), "first done, second winding up: " + b.getTags()));
        h.runAfterDelay(32, () -> {
            h.assertTrue(b.getTags().contains("second"), "second done: " + b.getTags());
            h.assertTrue(!b.fight().inCombo() && b.fight().activeAbility() == null, "the combo is over");
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void aPhaseChangeCutsACombo(GameTestHelper h) {
        BossEntity b = spawn(h, Encounter.id("combo_cut_test"), parse("{\"name\":\"c\",\"health\":200,\"phases\":[{\"id\":\"a\"},{\"id\":\"b\",\"hp_below\":50}]}"));
        Pig target = pig(h, 4.5, 8.0);
        AbilityDef combo = ability("{\"type\":\"command\",\"command\":\"tag @s add head\",\"telegraph\":1,\"then\":["
                + "{\"type\":\"command\",\"command\":\"tag @s add late\",\"telegraph\":30},"
                + "{\"type\":\"command\",\"command\":\"tag @s add later\",\"telegraph\":1}]}");   // a step still queued when the cut comes (review C86)
        h.runAfterDelay(3, () -> b.fight().force(combo, target, h.getLevel()));
        // keep the target, so only the cut can end the combo. Registered here, not inside a delayed callback: onEachTick adds one
        // delayed task per tick, and adding while vanilla walks that map crashed the test server now and then (C88)
        h.onEachTick(() -> { if (h.getTick() >= 4) b.setTarget(target); });
        h.runAfterDelay(12, () -> {
            h.assertTrue(b.getTags().contains("head") && b.fight().activeAbility() != null && b.fight().inCombo(), "the first follow-up is winding up, one more queued");
            b.setHealth(b.getMaxHealth() * 0.4F);
        });
        h.runAfterDelay(60, () -> {
            h.assertTrue(b.phaseIndex() == 1, "phase b");
            h.assertTrue(!b.getTags().contains("late") && !b.getTags().contains("later") && !b.fight().inCombo(), "the phase change cut the combo: " + b.getTags());
            h.succeed();
        });
    }

    /** Review C86: the pause after a combo is the head's cooldown, not the last follow-up's default 60. */
    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void theCombosOwnCooldownComesAfterItsLastStep(GameTestHelper h) {
        String combo = "{\"type\":\"command\",\"command\":\"summon minecraft:marker ~ ~ ~ {Tags:[\\\"combo_head\\\"]}\",\"telegraph\":1,\"cooldown\":5,"
                + "\"then\":[{\"type\":\"command\",\"command\":\"tag @s add step\",\"telegraph\":1}]}";
        BossDefinition d = parse("{\"name\":\"k\",\"health\":200,\"phases\":[{\"id\":\"a\",\"ability_delay\":0,\"abilities\":[" + combo + "]}]}");
        BossEntity b = spawn(h, Encounter.id("combo_cooldown_test"), d);
        Pig target = pig(h, 4.5, 8.0);
        h.runAfterDelay(3, () -> b.fight().force(d.phases().get(0).abilities().get(0), target, h.getLevel()));
        h.runAfterDelay(45, () -> {
            int heads = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Marker.class, b.getBoundingBox().inflate(8), m -> m.getTags().contains("combo_head")).size();
            h.assertTrue(heads >= 3, "the combo came back after its own 5-tick cooldown: " + heads + " in 42 ticks");
            b.discard();
            h.succeed();
        });
    }

    /** Review C86: a lunge's follow-up locks its spot where the lunge ends, not where it began. */
    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void aFollowUpAfterALungeStartsWhereTheLungeEnds(GameTestHelper h) {
        BossEntity b = spawn(h, Encounter.id("combo_dash_test"), parse("{\"name\":\"d\",\"health\":200,\"phases\":[{\"id\":\"a\"}]}"));
        Pig target = pig(h, 4.5, 8.5);
        AbilityDef combo = ability("{\"type\":\"dash\",\"speed\":0.4,\"damage\":1,\"telegraph\":1,"
                + "\"then\":[{\"type\":\"shockwave\",\"radius\":3,\"damage\":1,\"telegraph\":20}]}");
        double[] start = new double[1];
        boolean[] early = new boolean[1];
        h.onEachTick(() -> {   // the follow-up's anchor is locked when it starts: it must not start while he still slides
            var act = b.fight().activeAbility();
            if (act != null && act.type().equals("shockwave") && b.fight().dashing()) early[0] = true;
        });
        h.runAfterDelay(3, () -> {
            start[0] = b.getZ();
            b.fight().force(combo, target, h.getLevel());
        });
        h.runAfterDelay(25, () -> {
            h.assertTrue(b.fight().activeAbility() != null && b.fight().activeAbility().type().equals("shockwave"), "the shockwave is warning");
            h.assertTrue(b.getZ() - start[0] > 1.0, "the lunge moved him: " + (b.getZ() - start[0]));
            h.assertTrue(!early[0], "the follow-up started while the lunge still slid");
            b.discard();
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void onResetCommandsRunAtHomeAfterALostFight(GameTestHelper h) {
        BossDefinition d = parse("{\"name\":\"r\",\"health\":200,\"on_reset\":[\"summon minecraft:marker ~ ~ ~ {Tags:[\\\"reset_mark\\\"]}\",\"tag @s add was_reset\"],"
                + "\"phases\":[{\"id\":\"a\"}]}");
        BossEntity b = spawn(h, Encounter.id("reset_test"), d);
        Vec3 home = Vec3.atBottomCenterOf(b.home());
        h.runAfterDelay(3, () -> {
            b.teleportTo(home.x + 3, home.y, home.z + 2);
            b.fight().resetFight(d, h.getLevel());
        });
        h.runAfterDelay(6, () -> {
            h.assertTrue(b.getTags().contains("was_reset"), "on_reset ran as the boss");
            List<Marker> marks = h.getLevel().getEntitiesOfClass(Marker.class, new AABB(home, home).inflate(8), m -> m.getTags().contains("reset_mark"));
            h.assertTrue(marks.size() == 1 && marks.get(0).position().distanceTo(home) < 0.6, "it ran at home, after the boss was put back: " + marks);
            marks.forEach(m -> m.discard());
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 60)
    public static void aTallBossBeamNeedsAtTargetToReachAPig(GameTestHelper h) {
        BossEntity b = spawn(h, Encounter.id("beam_test"), parse("{\"name\":\"t\",\"health\":200,\"speed\":0.05,\"body\":{\"width\":1.5,\"height\":3.8},\"phases\":[{\"id\":\"a\"}]}"));
        Pig target = pig(h, 4.5, 8.0);
        AbilityDef level = ability("{\"type\":\"beam\",\"radius\":10,\"telegraph\":2,\"damage\":3,\"targets\":\"all\"}");
        AbilityDef aimed = ability("{\"type\":\"beam\",\"radius\":10,\"telegraph\":2,\"damage\":3,\"targets\":\"all\",\"at_target\":true}");
        h.runAfterDelay(3, () -> b.fight().force(level, target, h.getLevel()));
        h.runAfterDelay(9, () -> {
            h.assertTrue(target.getHealth() == target.getMaxHealth(), "a level beam from the eyes of a 3.8-block boss passes over a pig (eye "
                    + (b.getEyeY() - target.getY()) + " above the pig's feet, box h " + b.getBbHeight() + ", pig hurt by " + target.getLastDamageSource() + ")");
            b.fight().force(aimed, target, h.getLevel());
        });
        h.runAfterDelay(16, () -> {
            h.assertTrue(target.getHealth() < target.getMaxHealth(), "at_target slopes the beam down to the pig's chest");
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 160)
    public static void theKingsPauldronsBreakFromTheCourtOnAndSlowHim(GameTestHelper h) {
        BossDefinition d = BossRegistry.get(KING).orElseThrow();
        BossEntity b = spawn(h, KING, d);
        int right = slot(d, "right_pauldron"), left = slot(d, "left_pauldron");
        double base = b.getAttribute(Attributes.MOVEMENT_SPEED).getValue();
        h.runAfterDelay(3, () -> {
            hitPart(h, b, right, 200);
            h.assertTrue(!b.partBroken(right), "in the duel the pauldron is closed armour and does not break");
            b.setHealth(b.getMaxHealth() * 0.6F);
        });
        h.runAfterDelay(50, () -> {   // after the court's 40-tick enter window
            h.assertTrue(b.phaseId().equals("court"), "court phase: " + b.phaseId());
            hitPart(h, b, right, 95);
            h.assertTrue(b.partBroken(right), "95 damage breaks the right pauldron (hp 90)");
            double one = b.getAttribute(Attributes.MOVEMENT_SPEED).getValue();
            h.assertTrue(Math.abs(one / base - 0.85) < 0.01, "one broken: 15% slower, got x" + one / base);
            h.assertTrue(b.hiddenBones().equals("right_pauldron"), "the broken pauldron's bone is hidden for clients (D77): " + b.hiddenBones());
            hitPart(h, b, left, 95);
            double two = b.getAttribute(Attributes.MOVEMENT_SPEED).getValue();
            h.assertTrue(b.partBroken(left) && Math.abs(two / base - 0.70) < 0.01, "both broken: 30% slower, got x" + two / base);
            b.fight().resetFight(d, h.getLevel());
            h.assertTrue(!b.partBroken(right) && Math.abs(b.getAttribute(Attributes.MOVEMENT_SPEED).getValue() - base) < 1e-6, "a lost fight repairs them");
            h.assertTrue(b.hiddenBones().isEmpty(), "and shows the bones again: " + b.hiddenBones());
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 160)
    public static void theKingsHeartIsOpenOnlyInTheHollow(GameTestHelper h) {
        BossDefinition d = BossRegistry.get(KING).orElseThrow();
        BossEntity b = spawn(h, KING, d);
        int heart = slot(d, "heart"), torso = slot(d, "torso");
        double base = b.getAttribute(Attributes.MOVEMENT_SPEED).getValue();
        h.runAfterDelay(3, () -> {
            float t = hitPart(h, b, torso, 20), x = hitPart(h, b, heart, 20);
            h.assertTrue(Math.abs(x / t - 0.15) < 0.01, "closed heart in the duel: x" + x / t);
            b.setHealth(b.getMaxHealth() * 0.25F);
        });
        h.runAfterDelay(60, () -> {   // after the hollow's 50-tick enter window
            h.assertTrue(b.phaseId().equals("hollow"), "hollow phase: " + b.phaseId());
            float t = hitPart(h, b, torso, 20), x = hitPart(h, b, heart, 20);
            h.assertTrue(Math.abs(x / t - 3.0) < 0.01, "open heart in the hollow: x" + x / t);
            double fast = b.getAttribute(Attributes.MOVEMENT_SPEED).getValue();
            h.assertTrue(Math.abs(fast / base - 1.25) < 0.01, "the hollow's on_enter makes him 25% faster: x" + fast / base);
            b.fight().resetFight(d, h.getLevel());
            h.assertTrue(Math.abs(b.getAttribute(Attributes.MOVEMENT_SPEED).getValue() - base) < 1e-6, "on_reset takes the haste away");
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void theThroneHallPlacesTheKingOnHisThroneAndTheFightLightsTheBraziers(GameTestHelper h) {
        BlockPos corner = h.absolutePos(new BlockPos(0, 60, 0));
        Arenas.Placed placed = Arenas.place(h.getLevel(), Encounter.id("throne_hall"), corner, Rotation.NONE);
        h.assertTrue(placed != null, "the throne hall structure exists");
        h.assertTrue(placed.box().getXSpan() == 31 && placed.box().getYSpan() == 14 && placed.box().getZSpan() == 40, "31 x 14 x 40: " + placed.box());
        h.assertTrue(placed.bosses().size() == 1 && placed.unknownBosses().isEmpty(), "one boss marker: " + placed.bosses() + " " + placed.unknownBosses());
        BossSpawners.Spawner sp = placed.bosses().get(0);
        h.assertTrue(sp.boss.equals(KING) && sp.pos.equals(corner.offset(15, 3, 5)), "the King's spawner is on the throne: " + sp.pos);
        h.assertTrue(h.getLevel().getBlockState(sp.pos).isAir() && h.getLevel().getBlockState(sp.pos.below()).isSolid(), "the marker is gone and he stands on the dais");
        AABB box = AABB.of(placed.box());
        h.assertTrue(campfires(h, placed, false) == 10 && campfires(h, placed, true) == 0, "ten cold braziers");
        List<BossEntity> kings = h.getLevel().getEntitiesOfClass(BossEntity.class, box);
        h.assertTrue(kings.size() == 1 && kings.get(0).definitionId().equals(KING.toString()), "the King stands in the hall");
        BossEntity king = kings.get(0);
        h.runAfterDelay(2, () -> {
            for (int dx : new int[] {-30, 30}) for (int dz : new int[] {-30, 30})   // the braziers' fill needs its corners loaded, as in play
                h.getLevel().getChunk((king.getBlockX() + dx) >> 4, (king.getBlockZ() + dz) >> 4);
            king.fight().engage();
            h.assertTrue(campfires(h, placed, true) == 10, "the first phase's on_enter lit every brazier: " + campfires(h, placed, true));
            king.fight().resetFight(king.definition(), h.getLevel());
            h.assertTrue(campfires(h, placed, false) == 10, "on_reset put them out again: " + campfires(h, placed, false));
            king.fight().engage();
            h.assertTrue(campfires(h, placed, true) == 10, "a second fight lights them again");
            king.kill();   // D100: on_death puts them out after a win too
            h.assertTrue(campfires(h, placed, false) == 10, "on_death put them out after the kill: " + campfires(h, placed, true) + " still lit");
            BossSpawners.get(h.getLevel().getServer()).remove(sp);
            king.discard();
            h.succeed();
        });
    }

    /** D77: a phase's own idle, walk and hit replace the boss's while it lasts, and go back after a reset. */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void aPhaseCanHaveItsOwnBaseClips(GameTestHelper h) {
        BossDefinition d = parse("""
                { "name": "T", "health": 100, "animations": { "idle": "idle", "walk": "walk", "hit": "hit" },
                  "phases": [ { "id": "a", "hp_below": 100 },
                              { "id": "b", "hp_below": 50, "animations": { "idle": "idle_b", "hit": "hit_b" } } ] }""");
        BossEntity b = spawn(h, Encounter.id("phase_clips_test"), d);
        h.assertTrue(b.animBase().startsWith("idle|walk|"), "phase a: " + b.animBase());
        b.setPhase(1);
        h.assertTrue(b.animBase().startsWith("idle_b|walk|"), "phase b: its own idle, the boss's walk: " + b.animBase());
        b.fight().resetFight(d, h.getLevel());
        h.assertTrue(b.animBase().startsWith("idle|walk|"), "after a reset: " + b.animBase());
        b.discard();
        h.succeed();
    }

    /** Vanilla caps max health at 1024; the King has 1200 and grows for a party (C85, {@code core/HealthCap}). */
    @GameTest(template = ARENA, timeoutTicks = 20)
    public static void theKingHasHisFullHealthPastVanillasCapAndScales(GameTestHelper h) {
        BossEntity b = spawn(h, KING, BossRegistry.get(KING).orElseThrow());
        h.assertTrue(b.getMaxHealth() == 1200F && b.getHealth() == 1200F, "max " + b.getMaxHealth() + ", health " + b.getHealth());
        b.applyScaling(2);
        h.assertTrue(b.getMaxHealth() == 1800F && b.getHealth() == 1800F, "for two: max " + b.getMaxHealth() + ", health " + b.getHealth());
        b.discard();
        h.succeed();
    }

    /** The slam's release clip hits the ground at 0.97 s (C77): the leap's landing, where the damage is, must come then (19 or 20 ticks). */
    @GameTest(template = ARENA, timeoutTicks = 80)
    public static void theKingsSlamLandsOnTheClipsImpactFrame(GameTestHelper h) {
        BossDefinition d = BossRegistry.get(KING).orElseThrow();
        AbilityDef leap = d.phases().get(0).abilities().stream().filter(a -> a.type().equals("leap")).findFirst().orElseThrow();
        BossEntity b = spawn(h, KING, d);
        Pig target = pig(h, 4.5, 8.0);
        int[] up = {-1}, down = {-1};
        h.runAfterDelay(3, () -> b.fight().force(leap, target, h.getLevel()));
        h.onEachTick(() -> {
            int t = (int) h.getTick();
            if (up[0] < 0 && b.fight().leaping()) up[0] = t;
            if (up[0] >= 0 && down[0] < 0 && !b.fight().leaping()) down[0] = t;
        });
        h.runAfterDelay(70, () -> {
            int air = down[0] - up[0];
            Encounter.LOG.info("[KingTest] leap: released at {}, landed at {}, {} ticks in the air", up[0], down[0], air);
            h.assertTrue(up[0] >= 0 && down[0] > up[0], "the leap never landed: up " + up[0] + ", down " + down[0]);
            h.assertTrue(Math.abs(air - 19.4) <= 2, "the slam lands " + air + " ticks after its release starts; the clip's impact is at 19.4");
            b.discard();
            h.succeed();
        });
    }

    private static int campfires(GameTestHelper h, Arenas.Placed placed, boolean lit) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(placed.box().minX(), placed.box().minY(), placed.box().minZ(), placed.box().maxX(), placed.box().maxY(), placed.box().maxZ())) {
            BlockState s = h.getLevel().getBlockState(p);
            if (s.is(Blocks.SOUL_CAMPFIRE) && s.getValue(CampfireBlock.LIT) == lit) n++;
        }
        return n;
    }
}
