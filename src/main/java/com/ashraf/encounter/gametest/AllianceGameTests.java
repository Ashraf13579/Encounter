package com.ashraf.encounter.gametest;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.core.EncounterEntities;
import com.ashraf.encounter.core.events.AlignmentChangedEvent;
import com.ashraf.encounter.core.events.BossFightEvent;
import com.ashraf.encounter.faction.FactionDef;
import com.ashraf.encounter.faction.FactionRegistry;
import com.ashraf.encounter.faction.Factions;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 0.2 on a real test server: scaling, fight events, alignment points, participants. */
@GameTestHolder(Encounter.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AllianceGameTests {
    private static final String ARENA = "test_arena";

    private AllianceGameTests() {}

    private static BossDefinition parse(String json) {
        return BossDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow(IllegalStateException::new);
    }

    private static BossEntity spawn(GameTestHelper h, String name, BossDefinition d) {
        BossEntity boss = EncounterEntities.BOSS.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 4.5));
        boss.moveTo(at.x, at.y, at.z, 0, 0);
        boss.setDefinition(Encounter.id(name), d);
        boss.setHome(BlockPos.containing(at));
        h.getLevel().addFreshEntity(boss);
        return boss;
    }

    /** A fresh fake player with its own profile, standing in the arena. */
    private static FakePlayer fake(GameTestHelper h, String name) {
        FakePlayer p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = h.absoluteVec(new Vec3(2.5, 2, 2.5));
        p.moveTo(at.x, at.y, at.z);
        return p;
    }

    /** Listens for one event type during a test. Call {@code close()} at the end. */
    private static final class Recorder<T extends Event> implements AutoCloseable {
        final List<T> seen = new CopyOnWriteArrayList<>();
        private final Consumer<T> listener;

        Recorder(Class<T> type) {
            listener = seen::add;
            NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.NORMAL, false, type, listener);
        }

        @Override
        public void close() { NeoForge.EVENT_BUS.unregister(listener); }
    }

    @GameTest(template = ARENA)
    public static void scalingRaisesHealthAndDamageAndResetRemovesIt(GameTestHelper h) {
        BossDefinition d = parse("{\"name\":\"T\",\"health\":100,\"attack_damage\":10,\"scaling\":{\"health_per_player\":0.5,\"damage_per_player\":0.25,\"max_players\":4},"
                + "\"phases\":[{\"id\":\"a\"}]}");
        BossEntity boss = spawn(h, "scale_test", d);
        boss.setHealth(50);   // 50 %
        boss.applyScaling(3);  // 1 + 0.5 * 2 = 2.0 health, 1 + 0.25 * 2 = 1.5 damage
        h.assertTrue(boss.getMaxHealth() == 200, "3 players: max health x2, got " + boss.getMaxHealth());
        h.assertTrue(boss.getHealth() == 100, "the health percentage is kept, got " + boss.getHealth());
        h.assertTrue(Math.abs(boss.getAttributeValue(Attributes.ATTACK_DAMAGE) - 15) < 0.01, "melee x1.5");
        h.assertTrue(Math.abs(boss.abilityDamage(8) - 12) < 0.01, "ability damage x1.5");
        boss.applyScaling(10);
        h.assertTrue(boss.getMaxHealth() == 250, "capped at 4 players (x2.5), got " + boss.getMaxHealth());
        boss.fight().resetFight(d, h.getLevel());
        h.assertTrue(boss.getMaxHealth() == 100 && boss.getHealth() == 100, "a reset removes the scaling and heals");
        h.assertTrue(Math.abs(boss.abilityDamage(8) - 8) < 0.01, "and the damage scaling");
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void fightEventsArePostedForStartPhaseWipeAndDefeat(GameTestHelper h) {
        BossDefinition d = parse("{\"name\":\"T\",\"health\":100,\"phases\":[{\"id\":\"a\"},{\"id\":\"b\",\"hp_below\":50}]}");
        Recorder<BossFightEvent.Start> start = new Recorder<>(BossFightEvent.Start.class);
        Recorder<BossFightEvent.PhaseChange> phase = new Recorder<>(BossFightEvent.PhaseChange.class);
        Recorder<BossFightEvent.Wiped> wiped = new Recorder<>(BossFightEvent.Wiped.class);
        Recorder<BossFightEvent.Defeated> defeated = new Recorder<>(BossFightEvent.Defeated.class);
        BossEntity boss = spawn(h, "events_test", d);
        FakePlayer hero = fake(h, "Hero");
        boss.fight().engage();
        boss.setHealth(40);
        h.runAfterDelay(3, () -> {
            boss.fight().resetFight(d, h.getLevel());
            boss.hurt(h.getLevel().damageSources().playerAttack(hero), 1000);
        });
        h.runAfterDelay(6, () -> {
            try (start; phase; wiped; defeated) {
                h.assertTrue(start.seen.stream().anyMatch(e -> e.getBoss() == boss), "Start posted");
                h.assertTrue(phase.seen.stream().anyMatch(e -> e.getBoss() == boss && e.getTo() == 1 && e.getPhaseId().equals("b")), "PhaseChange to b posted");
                h.assertTrue(wiped.seen.stream().anyMatch(e -> e.getBoss() == boss), "Wiped posted");
                var won = defeated.seen.stream().filter(e -> e.getBoss() == boss).findFirst().orElse(null);
                h.assertTrue(won != null, "Defeated posted");
                h.assertTrue(won.getParticipants().contains(hero.getUUID()), "the player who hit it is a participant");
            }
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void killsChangeFactionPointsAndTiers(GameTestHelper h) {
        ResourceLocation id = Encounter.id("test_faction");
        FactionDef f = FactionDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                "{\"name\":\"Test\",\"min\":-100,\"max\":100,\"start\":0,\"tiers\":[{\"name\":\"Bad\",\"from\":-100},{\"name\":\"Mid\",\"from\":-10},{\"name\":\"Good\",\"from\":10}],"
                        + "\"rules\":[{\"kill\":\"minecraft:zombie\",\"points\":6},{\"kill\":\"minecraft:villager\",\"points\":-30}]}")).getOrThrow(IllegalStateException::new);
        FactionRegistry.putForTest(id, f);
        Recorder<AlignmentChangedEvent> changes = new Recorder<>(AlignmentChangedEvent.class);
        try (changes) {
            FakePlayer p = fake(h, "Killer");
            h.assertTrue(Factions.points(p, id) == 0, "starts at the faction's start value");
            Zombie z1 = h.spawn(EntityType.ZOMBIE, new BlockPos(1, 2, 1));
            z1.hurt(h.getLevel().damageSources().playerAttack(p), 1000);
            Zombie z2 = h.spawn(EntityType.ZOMBIE, new BlockPos(2, 2, 1));
            z2.hurt(h.getLevel().damageSources().playerAttack(p), 1000);
            h.assertTrue(Factions.points(p, id) == 12, "two zombie kills: +12, got " + Factions.points(p, id));
            h.assertTrue(changes.seen.stream().anyMatch(e -> e.tierChanged() && e.getNewTier().equals("Good")), "the second kill crossed into Good");
            Villager v = h.spawn(EntityType.VILLAGER, new BlockPos(3, 2, 1));
            v.hurt(h.getLevel().damageSources().playerAttack(p), 1000);
            h.assertTrue(Factions.points(p, id) == -18, "a villager kill: -30, got " + Factions.points(p, id));
            Factions.add(p, id, -500);
            h.assertTrue(Factions.points(p, id) == -100, "points are clamped to the faction's minimum");
            h.succeed();
        } finally {
            FactionRegistry.removeForTest(id);
        }
    }

    @GameTest(template = ARENA)
    public static void aCancelledDeathPostsNoDefeatedEvent(GameTestHelper h) {
        BossDefinition d = parse("{\"name\":\"T\",\"health\":50,\"phases\":[{\"id\":\"a\"}]}");
        BossEntity boss = spawn(h, "cancel_test", d);
        Consumer<net.neoforged.neoforge.event.entity.living.LivingDeathEvent> veto = e -> { if (e.getEntity() == boss) e.setCanceled(true); };
        NeoForge.EVENT_BUS.addListener(veto);
        Recorder<BossFightEvent.Defeated> defeated = new Recorder<>(BossFightEvent.Defeated.class);
        try (defeated) {
            boss.hurt(h.getLevel().damageSources().playerAttack(fake(h, "Hero2")), 1000);
            h.assertTrue(defeated.seen.stream().noneMatch(e -> e.getBoss() == boss), "another mod cancelled the death: no Defeated event (review C25)");
        } finally {
            NeoForge.EVENT_BUS.unregister(veto);
        }
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void hugePointChangesDoNotWrapAround(GameTestHelper h) {
        ResourceLocation id = Encounter.id("overflow_faction");
        FactionDef f = FactionDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                "{\"name\":\"O\",\"min\":-100,\"max\":100,\"start\":50,\"tiers\":[{\"name\":\"x\",\"from\":-100}]}")).getOrThrow(IllegalStateException::new);
        FactionRegistry.putForTest(id, f);
        try {
            FakePlayer p = fake(h, "Big");
            Factions.add(p, id, Integer.MAX_VALUE);
            h.assertTrue(Factions.points(p, id) == 100, "a huge gain clamps to max, not wraps to min (review C25), got " + Factions.points(p, id));
            h.succeed();
        } finally {
            FactionRegistry.removeForTest(id);
        }
    }

    @GameTest(template = ARENA)
    public static void theSampleFactionLoadsFromData(GameTestHelper h) {
        var f = FactionRegistry.get(Encounter.id("light_and_shadow")).orElse(null);
        h.assertTrue(f != null && f.name().equals("Light and Shadow") && f.tiers().size() == 5, "light_and_shadow loaded");
        h.succeed();
    }
}
