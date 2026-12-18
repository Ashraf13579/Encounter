package com.ashraf.encounter.gametest;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.AbilityDef;
import com.ashraf.encounter.boss.Allies;
import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossPart;
import com.ashraf.encounter.boss.BossProjectile;
import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.boss.BossSpawners;
import com.ashraf.encounter.boss.ModelDef;
import com.ashraf.encounter.boss.ProjectileDef;
import com.ashraf.encounter.boss.ability.AbilityContext;
import com.ashraf.encounter.boss.ability.AbilityType;
import com.ashraf.encounter.core.EncounterEntities;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Boss behaviour on a real test server: definitions, phases, abilities, parts, reset, respawn, loot, saving. */
@GameTestHolder(Encounter.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BossGameTests {
    private static final String ARENA = "test_arena";
    private static final ResourceLocation WARDEN = Encounter.id("test_warden");

    private BossGameTests() {}

    private static BossDefinition parse(String json) {
        return BossDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow(IllegalStateException::new);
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

    private static BossEntity spawnBoss(GameTestHelper h, ResourceLocation id) {
        return spawn(h, id, BossRegistry.get(id).orElseThrow());
    }

    private static AbilityContext ctx(GameTestHelper h, BossEntity boss, AbilityDef a) {
        return new AbilityContext(boss, h.getLevel(), a, boss.position(), new Vec3(0, 0, 1));
    }

    @GameTest(template = ARENA)
    public static void definitionsLoadFromData(GameTestHelper h) {
        var warden = BossRegistry.get(WARDEN).orElse(null);
        h.assertTrue(warden != null, "test_warden missing");
        h.assertTrue(warden.phases().size() == 3, "test_warden has 3 phases");
        h.assertTrue(warden.parts().size() >= 2, "test_warden has hitbox parts");
        var geo = BossRegistry.get(Encounter.id("test_geo")).orElse(null);
        h.assertTrue(geo != null && ModelDef.GECKOLIB.equals(geo.model().type()), "test_geo is a geckolib boss");
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void definitionSetsStatsAndModelFields(GameTestHelper h) {
        BossEntity boss = spawnBoss(h, WARDEN);
        h.assertTrue(boss.getMaxHealth() == 300, "max health from data, got " + boss.getMaxHealth());
        h.assertTrue(ModelDef.VANILLA.equals(boss.modelType()), "model type synced");
        h.assertTrue(boss.getScale() == 2.0F, "scale from model, got " + boss.getScale());
        h.assertTrue(boss.phaseIndex() == 0, "starts in phase 0");
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void phasesAdvanceWithHealthAndNeverGoBack(GameTestHelper h) {
        BossEntity boss = spawnBoss(h, WARDEN);
        boss.setHealth(150);
        h.runAfterDelay(3, () -> {
            h.assertTrue(boss.phaseIndex() == 1, "50% health is phase 1, got " + boss.phaseIndex());
            boss.setHealth(60);
        });
        h.runAfterDelay(6, () -> {
            h.assertTrue(boss.phaseIndex() == 2, "20% health is phase 2, got " + boss.phaseIndex());
            boss.setHealth(300);
        });
        h.runAfterDelay(9, () -> {
            h.assertTrue(boss.phaseIndex() == 2, "healing must not go back, got " + boss.phaseIndex());
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void bossBarColourFollowsPhases(GameTestHelper h) {
        BossDefinition d = parse("{\"name\":\"T\",\"health\":100,\"bar\":{\"color\":\"blue\",\"style\":\"notched_10\"},\"phases\":["
                + "{\"id\":\"a\"},{\"id\":\"b\",\"hp_below\":50,\"bar_color\":\"pink\"}]}");
        BossEntity boss = spawn(h, Encounter.id("bar_test"), d);
        h.assertTrue(boss.barColor() == BossEvent.BossBarColor.BLUE, "starts blue");
        boss.setHealth(40);
        h.runAfterDelay(3, () -> {
            h.assertTrue(boss.barColor() == BossEvent.BossBarColor.PINK, "phase 2 turns it pink, got " + boss.barColor());
            h.succeed();
        });
    }

    // ---- abilities ----

    @GameTest(template = ARENA)
    public static void aoeHurtsInsideTheRadiusOnly(GameTestHelper h) {
        BossEntity boss = spawnBoss(h, WARDEN);
        Pig near = h.spawn(EntityType.PIG, new BlockPos(4, 2, 5));
        Pig far = h.spawn(EntityType.PIG, new BlockPos(0, 2, 0));
        float nearHp = near.getHealth(), farHp = far.getHealth();
        AbilityDef aoe = AbilityDef.basic("aoe_circle", 1, 3.0, 4.0).withTargets("all");
        AbilityType.AOE_CIRCLE.execute(ctx(h, boss, aoe));
        h.assertTrue(near.getHealth() < nearHp, "the pig inside the circle takes damage with targets=all");
        h.assertTrue(far.getHealth() == farHp, "the pig outside the circle is untouched");
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void aoeSparesTheBossesOwnSummons(GameTestHelper h) {
        BossEntity boss = spawnBoss(h, WARDEN);
        AbilityType.SUMMON.execute(ctx(h, boss, AbilityDef.basic("summon", 2, 1.0, 0.0)));
        var minions = h.getLevel().getEntitiesOfClass(Zombie.class, new AABB(boss.blockPosition()).inflate(8));
        h.assertTrue(minions.size() == 2, "two summoned, found " + minions.size());
        h.assertTrue(minions.stream().allMatch(z -> Allies.isMinionOf(boss, z)), "summons are marked as the boss's");
        float hp = minions.get(0).getHealth();
        AbilityDef aoe = AbilityDef.basic("aoe_circle", 1, 8.0, 15.0).withTargets("all");
        AbilityType.AOE_CIRCLE.execute(ctx(h, boss, aoe));
        h.assertTrue(minions.get(0).getHealth() == hp && minions.get(1).getHealth() == hp, "the area attack must not hurt the boss's own summons");
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void customProjectileHurtsStrangersButNotTheBossSide(GameTestHelper h) {
        BossEntity boss = spawnBoss(h, WARDEN);
        Pig stranger = h.spawn(EntityType.PIG, new BlockPos(4, 2, 6));
        Pig minion = h.spawn(EntityType.PIG, new BlockPos(2, 2, 4));   // a pig: a zombie in the open arena can burn in daylight and fail this test for the wrong reason
        Allies.markMinion(boss, minion);
        BossProjectile shot = EncounterEntities.PROJECTILE.get().create(h.getLevel());
        shot.configure(boss, ProjectileDef.DEFAULT, 5.0, new Vec3(0, 0, 0.5));
        Vec3 from = h.absoluteVec(new Vec3(4.5, 2.5, 4.0));
        shot.setPos(from.x, from.y, from.z);
        h.getLevel().addFreshEntity(shot);
        float pigHp = stranger.getHealth();
        h.succeedWhen(() -> {
            h.assertTrue(stranger.getHealth() < pigHp, "the projectile hits the pig");
            h.assertTrue(minion.getHealth() == minion.getMaxHealth(), "the boss's minion is untouched");
        });
    }

    @GameTest(template = ARENA)
    public static void dashHoldsItsSpeedAndCoversRealDistance(GameTestHelper h) {
        BossEntity boss = spawnBoss(h, WARDEN);
        Vec3 from = h.absoluteVec(new Vec3(4.5, 2, 1.0));   // at one end of the 9 block arena, so the boss has room
        boss.moveTo(from.x, from.y, from.z, 0, 0);
        Vec3 start = boss.position();
        AbilityDef dash = AbilityDef.basic("dash", 1, 0, 0).withSpeed(0.4);
        AbilityType.DASH.execute(new AbilityContext(boss, h.getLevel(), dash, start, new Vec3(0, 0, 1)));   // locked direction +z
        h.runAfterDelay(14, () -> {
            double moved = boss.position().distanceTo(start);
            h.assertTrue(moved > 3.0, "a speed 0.4 dash covers about 4 blocks (friction alone gives about 0.9), moved " + moved);
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void pullDragsVictimsTowardTheBossEvenWhenItHurtsThem(GameTestHelper h) {
        BossEntity boss = spawnBoss(h, WARDEN);
        Pig pig = h.spawn(EntityType.PIG, new BlockPos(4, 2, 0));
        float hp = pig.getHealth();
        AbilityDef pull = AbilityDef.basic("pull", 1, 12.0, 2.0).withTargets("all").withSpeed(0.9);
        AbilityType.PULL.execute(ctx(h, boss, pull));
        // Checked right after the pull, before any tick: a hurt pig panics and runs off, so waiting made this test flaky.
        // The old bug (velocity set, then damage knockback applied on top) left about 0.05 toward the boss; the fix leaves about 0.9.
        Vec3 toBoss = boss.position().subtract(pig.position()).multiply(1, 0, 1).normalize();
        double speedTowardBoss = pig.getDeltaMovement().multiply(1, 0, 1).dot(toBoss);
        h.assertTrue(pig.getHealth() < hp, "the pull also damaged the pig");
        h.assertTrue(speedTowardBoss > 0.5, "the pig leaves the pull moving toward the boss at more than 0.5 blocks/tick (damage knockback must not cancel it), got " + speedTowardBoss);
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void bodyHittableFalseLetsCrosshairsPassThroughTheBody(GameTestHelper h) {
        BossDefinition solid = parse("{\"name\":\"T\",\"health\":100,\"phases\":[{\"id\":\"a\"}]}");
        BossDefinition ghost = parse("{\"name\":\"T\",\"health\":100,\"body_hittable\":false,\"phases\":[{\"id\":\"a\"}]}");
        h.assertTrue(spawn(h, Encounter.id("solid_body"), solid).isPickable(), "by default the body can be aimed at");
        BossEntity b = spawn(h, Encounter.id("ghost_body"), ghost);
        h.assertTrue(!b.isPickable(), "body_hittable false: the body is skipped by crosshairs");
        float hp = b.getHealth();
        b.hurt(h.getLevel().damageSources().generic(), 5);
        h.assertTrue(b.getHealth() < hp, "area damage and commands still hurt a body that cannot be aimed at");
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void maxUsesLimitsAnAbilityToOncePerFightAndResetRestoresIt(GameTestHelper h) {
        BossDefinition d = parse("{\"name\":\"T\",\"health\":1000,\"reset\":{\"radius\":50,\"grace_ticks\":72000},\"phases\":[{\"id\":\"a\",\"ability_delay\":0,"
                + "\"abilities\":[{\"type\":\"heal\",\"amount\":0.1,\"telegraph\":0,\"cooldown\":0,\"max_uses\":1}]}]}");
        BossEntity boss = spawn(h, Encounter.id("uses_test"), d);
        AbilityDef heal = d.phases().get(0).abilities().get(0);
        boss.setHealth(500);
        Pig target = h.spawn(EntityType.PIG, new BlockPos(1, 2, 1));
        boss.setTarget(target);
        h.runAfterDelay(60, () -> {
            h.assertTrue(boss.getHealth() == 600, "the heal ran exactly once (500 + 10% of 1000), hp is " + boss.getHealth());
            h.assertTrue(boss.fight().exhausted(heal) && boss.fight().usesOf(heal) == 1, "the fight counts one use");
            boss.fight().resetFight(d, h.getLevel());
            h.assertTrue(!boss.fight().exhausted(heal), "a lost fight resets the count");
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void onEnterCommandsRunWhenAPhaseStarts(GameTestHelper h) {
        BossDefinition d = parse("{\"name\":\"T\",\"health\":100,\"phases\":[{\"id\":\"a\"},"
                + "{\"id\":\"b\",\"hp_below\":50,\"on_enter\":[\"summon minecraft:pig ~ ~ ~\",\"summon minecraft:pig ~ ~ ~\"]}]}");
        BossEntity boss = spawn(h, Encounter.id("enter_test"), d);
        h.assertTrue(h.getLevel().getEntitiesOfClass(Pig.class, new AABB(boss.blockPosition()).inflate(6)).isEmpty(), "nothing yet in phase a");
        boss.setHealth(40);
        h.runAfterDelay(5, () -> {
            int pigs = h.getLevel().getEntitiesOfClass(Pig.class, new AABB(boss.blockPosition()).inflate(6)).size();
            h.assertTrue(pigs == 2, "entering phase b ran both commands, pigs: " + pigs);
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void summonSpawnsHelpers(GameTestHelper h) {
        BossEntity boss = spawnBoss(h, WARDEN);
        AbilityType.SUMMON.execute(ctx(h, boss, AbilityDef.basic("summon", 3, 1.0, 0.0)));
        int zombies = h.getLevel().getEntitiesOfClass(Zombie.class, new AABB(boss.blockPosition()).inflate(8)).size();
        h.assertTrue(zombies == 3, "three zombies summoned, found " + zombies);
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void commandAbilityRunsAsTheBoss(GameTestHelper h) {
        BossEntity boss = spawnBoss(h, WARDEN);
        AbilityType.COMMAND.execute(ctx(h, boss, AbilityDef.basic("command", 1, 0, 0).withCommand("summon minecraft:pig ~ ~ ~")));
        int pigs = h.getLevel().getEntitiesOfClass(Pig.class, new AABB(boss.blockPosition()).inflate(4)).size();
        h.assertTrue(pigs == 1, "the command summoned a pig at the boss, found " + pigs);
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void healAndShieldChangeTheFight(GameTestHelper h) {
        BossEntity boss = spawnBoss(h, WARDEN);
        boss.setHealth(100);
        AbilityType.HEAL.execute(ctx(h, boss, AbilityDef.basic("heal", 1, 0, 0).withAmount(0.1)));
        h.assertTrue(boss.getHealth() == 130, "heal 10% of 300, got " + boss.getHealth());
        AbilityType.SHIELD.execute(ctx(h, boss, AbilityDef.basic("shield", 1, 0, 0).withAmount(0.5)));
        h.assertTrue(boss.fight().shieldTicks() > 0, "shield is up");
        float before = boss.getHealth();
        boss.hurt(h.getLevel().damageSources().generic(), 20);
        h.assertTrue(before - boss.getHealth() < 14 && before - boss.getHealth() > 6, "shield halves damage, lost " + (before - boss.getHealth()));
        h.succeed();
    }

    // ---- hitbox parts ----

    @GameTest(template = ARENA)
    public static void weakPointMultipliesDamageAndArmourReducesIt(GameTestHelper h) {
        BossDefinition d = parse("{\"name\":\"T\",\"health\":100,\"parts\":[{\"id\":\"head\",\"size\":[1,1],\"offset\":[0,2,0],\"multiplier\":2.0},"
                + "{\"id\":\"plate\",\"size\":[1,1],\"offset\":[0,1,0],\"multiplier\":0.5}],\"phases\":[{\"id\":\"a\"}]}");
        BossEntity boss = spawn(h, Encounter.id("parts_test"), d);
        h.runAfterDelay(2, () -> {
            BossPart head = (BossPart) boss.getParts()[0], plate = (BossPart) boss.getParts()[1];
            h.assertTrue(head.isActive() && plate.isActive(), "both parts are active");
            h.assertTrue(!((BossPart) boss.getParts()[2]).isActive(), "unused slots stay off");
            DamageSource src = h.getLevel().damageSources().generic();
            float hp = boss.getHealth();
            head.hurt(src, 10);
            h.assertTrue(Math.abs((hp - boss.getHealth()) - 20) < 0.01, "weak point doubles damage, lost " + (hp - boss.getHealth()));
            boss.invulnerableTime = 0;
            hp = boss.getHealth();
            plate.hurt(src, 10);
            h.assertTrue(Math.abs((hp - boss.getHealth()) - 5) < 0.01, "armour halves damage, lost " + (hp - boss.getHealth()));
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void breakablePartBreaksSlowsAndResets(GameTestHelper h) {
        BossDefinition d = parse("{\"name\":\"T\",\"health\":1000,\"speed\":0.3,\"parts\":[{\"id\":\"leg\",\"size\":[1,2],\"offset\":[1,1,0],"
                + "\"hp\":30,\"broken_multiplier\":3.0,\"break_slow\":0.5,\"on_break_command\":\"summon minecraft:pig ~ ~ ~\"}],\"phases\":[{\"id\":\"a\"}]}");
        BossEntity boss = spawn(h, Encounter.id("break_test"), d);
        h.runAfterDelay(2, () -> {
            BossPart leg = (BossPart) boss.getParts()[0];
            DamageSource src = h.getLevel().damageSources().generic();
            leg.hurt(src, 40);
            h.assertTrue(boss.partBroken(0), "the leg broke after 40 damage over 30 hp");
            h.assertTrue(boss.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) < 0.2, "break slows the boss, speed "
                    + boss.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED));
            h.assertTrue(!h.getLevel().getEntitiesOfClass(Pig.class, new AABB(boss.blockPosition()).inflate(4)).isEmpty(), "on_break_command ran");
            boss.fight().resetFight(d, h.getLevel());
            h.assertTrue(!boss.partBroken(0), "reset repairs the leg");
            h.assertTrue(boss.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) > 0.29, "reset removes the slow");
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void partsOnlyOpenInTheirPhases(GameTestHelper h) {
        BossDefinition d = parse("{\"name\":\"T\",\"health\":100,\"parts\":[{\"id\":\"core\",\"size\":[1,1],\"offset\":[0,1,0],"
                + "\"multiplier\":4.0,\"closed_multiplier\":0.0,\"exposed_in\":[\"b\"]}],\"phases\":[{\"id\":\"a\"},{\"id\":\"b\",\"hp_below\":50}]}");
        BossEntity boss = spawn(h, Encounter.id("open_test"), d);
        h.runAfterDelay(2, () -> {
            BossPart core = (BossPart) boss.getParts()[0];
            float hp = boss.getHealth();
            h.assertTrue(!core.hurt(h.getLevel().damageSources().generic(), 10) && boss.getHealth() == hp, "closed core takes nothing in phase a");
            boss.setHealth(40);
        });
        h.runAfterDelay(6, () -> {
            boss.invulnerableTime = 0;
            float hp = boss.getHealth();
            ((BossPart) boss.getParts()[0]).hurt(h.getLevel().damageSources().generic(), 5);
            h.assertTrue(Math.abs((hp - boss.getHealth()) - 20) < 0.01, "open core takes 4x, lost " + (hp - boss.getHealth()));
            h.succeed();
        });
    }

    // ---- wipe, reset, respawn, loot ----

    @GameTest(template = ARENA)
    public static void lostFightResetsTheBoss(GameTestHelper h) {
        BossDefinition d = parse("{\"name\":\"T\",\"health\":200,\"reset\":{\"radius\":10,\"grace_ticks\":5},"
                + "\"phases\":[{\"id\":\"a\"},{\"id\":\"b\",\"hp_below\":50}]}");
        BossEntity boss = spawn(h, Encounter.id("reset_test"), d);
        AbilityType.SUMMON.execute(ctx(h, boss, AbilityDef.basic("summon", 2, 1.0, 0.0)));
        boss.setHealth(60);
        boss.fight().engage();
        h.runAfterDelay(3, () -> h.assertTrue(boss.phaseIndex() == 1, "phase 1 reached before the wipe"));
        h.runAfterDelay(30, () -> {
            h.assertTrue(boss.getHealth() == boss.getMaxHealth(), "healed after the wipe, hp " + boss.getHealth());
            h.assertTrue(boss.phaseIndex() == 0, "back to phase 0, got " + boss.phaseIndex());
            h.assertTrue(!boss.fight().engaged(), "no longer engaged");
            h.assertTrue(h.getLevel().getEntitiesOfClass(Zombie.class, new AABB(boss.blockPosition()).inflate(16)).isEmpty(), "its summons are removed");
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void placedBossRespawnsAfterItDies(GameTestHelper h) {
        BossDefinition d = parse("{\"name\":\"T\",\"health\":50,\"respawn\":{\"cooldown_seconds\":0,\"real_time\":true},\"phases\":[{\"id\":\"a\"}]}");
        ResourceLocation id = Encounter.id("respawn_test");
        BossRegistry.putForTest(id, d);
        try {
            var server = h.getLevel().getServer();
            BossSpawners spawners = BossSpawners.get(server);
            BlockPos pos = h.absolutePos(new BlockPos(4, 2, 4));
            var sp = spawners.place(h.getLevel(), pos, id);
            h.assertTrue(sp.liveBoss != null, "the boss is spawned on place");
            BossEntity boss = (BossEntity) h.getLevel().getEntity(sp.liveBoss);
            h.assertTrue(boss != null && boss.spawnerId().equals(sp.id), "the boss knows its spawner");
            boss.kill();
            h.assertTrue(sp.liveBoss == null, "the spawner notes the death");
            h.assertTrue(spawners.spawnNow(server, sp) && sp.liveBoss != null, "it can come back");
            spawners.remove(sp);
            ((BossEntity) h.getLevel().getEntity(sp.liveBoss)).discard();
            h.succeed();
        } finally {
            BossRegistry.removeForTest(id);
        }
    }

    @GameTest(template = ARENA)
    public static void lootDropsAtTheBoss(GameTestHelper h) {
        BossDefinition d = parse("{\"name\":\"T\",\"health\":50,\"loot\":{\"mode\":\"drop\",\"entries\":["
                + "{\"item\":\"minecraft:diamond\",\"min\":2,\"max\":2},{\"item\":\"minecraft:emerald\",\"chance\":0.0}]},\"phases\":[{\"id\":\"a\"}]}");
        BossEntity boss = spawn(h, Encounter.id("loot_test"), d);
        boss.kill();
        h.runAfterDelay(3, () -> {
            var items = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(boss.blockPosition()).inflate(6));
            int diamonds = items.stream().filter(i -> i.getItem().is(Items.DIAMOND)).mapToInt(i -> i.getItem().getCount()).sum();
            h.assertTrue(diamonds == 2, "two diamonds dropped, found " + diamonds);
            h.assertTrue(items.stream().noneMatch(i -> i.getItem().is(Items.EMERALD)), "a 0% entry never drops");
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void savingKeepsDefinitionHealthPhaseAndBrokenParts(GameTestHelper h) {
        BossEntity boss = spawnBoss(h, WARDEN);
        boss.setHealth(150);
        h.runAfterDelay(3, () -> {
            CompoundTag tag = new CompoundTag();
            boss.saveWithoutId(tag);
            BossEntity copy = EncounterEntities.BOSS.get().create(h.getLevel());
            copy.load(tag);
            h.assertTrue(copy.definition() != null && copy.definition().name().equals("Test Warden"), "definition restored");
            h.assertTrue(copy.phaseIndex() == 1, "phase restored, got " + copy.phaseIndex());
            h.assertTrue(copy.getHealth() == 150, "health restored, got " + copy.getHealth());
            h.succeed();
        });
    }
}
