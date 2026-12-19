package com.ashraf.encounter.gametest;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.faction.Factions;
import com.ashraf.encounter.party.Parties;
import com.ashraf.encounter.pvp.ArenaDef;
import com.ashraf.encounter.pvp.Bounds;
import com.ashraf.encounter.pvp.Match;
import com.ashraf.encounter.pvp.MatchState;
import com.ashraf.encounter.pvp.Matches;
import com.ashraf.encounter.pvp.Pvp;
import com.ashraf.encounter.pvp.PvpNet;
import com.ashraf.encounter.pvp.PvpRewards;
import com.ashraf.encounter.pvp.Snapshot;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 0.9 PvP on a real test server (D150 to D159): the shipped files, a match's snapshot and restore, who may hurt whom, eliminations,
 * last stand, rewards and stats, the boss-assisted boon with no loot, and dropping items in a match. Real damage between two real
 * players is in the two-player rig (FakePlayers cannot be hurt).
 */
@GameTestHolder(Encounter.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PvpGameTests {
    private static final String ARENA = "test_arena";
    private static final ResourceLocation LIGHT = Encounter.id("light_and_shadow");

    private PvpGameTests() {}

    private static FakePlayer player(GameTestHelper h, String name, double x, double z) {
        FakePlayer p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = h.absoluteVec(new Vec3(x, 2, z));
        p.moveTo(at.x, at.y, at.z);
        p.setGameMode(GameType.SURVIVAL);
        Parties.addTestPlayer(p);
        return p;
    }

    /** A test mode under a unique id (countdown 0 unless the JSON says otherwise, a small field dome). */
    private static ResourceLocation mode(String json) {
        ResourceLocation id = Encounter.id("test/pvp_" + UUID.randomUUID().toString().substring(0, 8));
        Pvp.MODES.putForTest(id, Pvp.MODES.parse(JsonParser.parseString(json)));
        return id;
    }

    private static void cleanup(ResourceLocation mode, FakePlayer... ps) {
        for (Match m : Matches.running()) if (m.modeId().equals(mode)) Matches.stop(m.id());
        Pvp.MODES.removeForTest(mode);
        for (FakePlayer p : ps) {
            Snapshot.restore(p);
            p.removeAllEffects();
            Parties.removeTestPlayer(p);
        }
    }

    private static boolean fails(String json, boolean arena) {
        try {
            if (arena) Pvp.ARENAS.parse(JsonParser.parseString(json));
            else Pvp.MODES.parse(JsonParser.parseString(json));
            return false;
        } catch (IllegalArgumentException expected) {
            return true;
        }
    }

    @GameTest(template = ARENA)
    public static void theShippedModesLoadAndBadFilesAreRefused(GameTestHelper h) {
        for (String m : List.of("duel", "duel_kit", "team", "team_deathmatch", "boss_brawl"))
            h.assertTrue(Pvp.MODES.get(Encounter.id(m)).isPresent(), "shipped mode " + m + " loads");
        h.assertTrue(Pvp.problems().isEmpty(), "no PvP problems: " + Pvp.problems());
        h.assertTrue(Pvp.MODES.get(Encounter.id("duel_kit")).orElseThrow().kit().orElseThrow().size() == 9, "the iron kit has 9 stacks");
        h.assertTrue(fails("{\"name\":\"x\",\"type\":\"duel\",\"team_size\":2}", false), "a duel is 1 a side");
        h.assertTrue(fails("{\"name\":\"x\",\"type\":\"boss_assisted\",\"team_size\":2}", false), "boss_assisted needs a boss");
        h.assertTrue(fails("{\"name\":\"x\",\"type\":\"team\",\"win\":\"score\"}", false), "score needs score_to_win");
        h.assertTrue(fails("{\"name\":\"x\",\"type\":\"team\",\"lives\":0}", false), "unlimited lives need score");
        h.assertTrue(fails("{\"name\":\"x\",\"type\":\"brawl\"}", false), "unknown type");
        h.assertTrue(fails("{\"name\":\"x\",\"type\":\"boss_assisted\",\"boss\":{\"id\":\"encounter:ash_warg\",\"boon_by\":\"luck\"}}", false), "bad boon_by");
        String arena = "{\"name\":\"Ring\",\"shape\":{\"type\":\"dome\",\"center\":[0,64,0],\"radius\":10},\"spawns\":[%s]}";
        ArenaDef ok = Pvp.ARENAS.parse(JsonParser.parseString(String.format(arena, "{\"team\":0,\"pos\":[0,64,-8]},{\"team\":1,\"pos\":[0,64,8]}")));
        h.assertTrue(ok.hosts(Encounter.id("duel")) && ok.shape().bounds().dome(), "a good dome arena hosts every mode");
        h.assertTrue(fails(String.format(arena, "{\"team\":0,\"pos\":[0,64,-8]}"), true), "team 1 needs a spawn");
        h.assertTrue(fails(String.format(arena, "{\"team\":0,\"pos\":[0,64,-8]},{\"team\":1,\"pos\":[0,64,30]}"), true), "a spawn outside is refused");
        h.assertTrue(fails("{\"name\":\"Box\",\"shape\":{\"type\":\"box\",\"min\":[0,0,0],\"max\":[2,10,10]},\"spawns\":[]}", true), "a box under 4 wide");
        // the HUD message keeps its limits both ways
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        PvpNet.Hud.CODEC.encode(buf, new PvpNet.Hud(true, "x".repeat(200), 99_999, 9, "A", "B", 5000, 1, 2, 3, true, 500, false, 7));
        PvpNet.Hud back = PvpNet.Hud.CODEC.decode(buf);
        h.assertTrue(back.title().length() == 48 && back.seconds() == 36_000 && back.phase() == 3 && back.standingA() == 1000
                && back.lives() == 99 && back.result() == 1, "the HUD is clamped: " + back);
        h.succeed();
    }

    /** A fingerprint of every block state in the box: the field dome must change nothing in the world (C254). */
    private static int blocks(net.minecraft.server.level.ServerLevel level, Bounds b) {
        int hash = 1;
        for (net.minecraft.core.BlockPos q : net.minecraft.core.BlockPos.betweenClosed((int) Math.floor(b.minX()) - 1, (int) Math.floor(b.minY()),
                (int) Math.floor(b.minZ()) - 1, (int) Math.ceil(b.maxX()) + 1, (int) Math.ceil(Math.min(b.maxY(), b.minY() + 12)), (int) Math.ceil(b.maxZ()) + 1))
            hash = 31 * hash + level.getBlockState(q).hashCode();
        return hash;
    }

    /**
     * C254, the coordinator's three rules: (1) the field dome places no blocks; (3) a logout mid-match is an elimination, and the player
     * gets their things back at the next login; (2) after a crash (the match gone, nothing stopped or restored, the player saved and
     * loaded from disk) the snapshot comes back at login exactly once.
     */
    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void logoutsAndCrashesRestoreAtLoginExactlyOnce(GameTestHelper h) {
        ResourceLocation id = mode("{\"name\":\"Test Crash Duel\",\"type\":\"duel\",\"countdown\":0,\"field_radius\":4,"
                + "\"kit\":[{\"id\":\"minecraft:stone_sword\"}]}");
        FakePlayer a = player(h, "PvpLogA", 1.5, 1.5), b = player(h, "PvpLogB", 5.5, 1.5);
        FakePlayer c = player(h, "PvpCrashC", 1.5, 3.5), d = player(h, "PvpCrashD", 5.5, 3.5);
        try {
            for (FakePlayer p : List.of(a, b, c, d)) {
                p.getInventory().clearContent();
                p.getInventory().add(new ItemStack(Items.EMERALD, 3));
            }
            var server = h.getLevel().getServer();
            Match m = Matches.start(server, id, null, List.of(List.of(a), List.of(b)), new String[] {"PvpLogA", "PvpLogB"});
            int before = blocks(h.getLevel(), m.bounds());
            // (3) b logs out mid-match: out of the match at once; nobody online to restore, so the snapshot stays on b
            Parties.removeTestPlayer(b);
            h.assertTrue(Matches.leave(b.getUUID()), "a logout leaves the match");
            h.assertTrue(m.state().winner() == 0, "a logout is an elimination: a wins");
            // (2) a second match "crashes": it is dropped with no stop and no restore
            Match n = Matches.start(server, id, null, List.of(List.of(c), List.of(d)), new String[] {"PvpCrashC", "PvpCrashD"});
            Matches.forgetForTest(n);
            h.assertTrue(Matches.of(c.getUUID()) == null && c.getInventory().countItem(Items.STONE_SWORD) == 1, "crashed: no match, c still holds the kit");
            // the crash: c's data as it was saved to disk, then loaded into a fresh player object
            CompoundTag saved = c.saveWithoutId(new CompoundTag());
            c.removeData(Pvp.SNAPSHOT);
            c.load(saved);
            h.assertTrue(Snapshot.has(c), "the snapshot survives a save and load");
            h.runAfterDelay(20, () -> {
                h.assertTrue(blocks(h.getLevel(), m.bounds()) == before, "(1) the field dome changed no block");
                h.assertTrue(Matches.of(a.getUUID()) == null || m.ended(), "the first match ends");
                h.assertTrue(Snapshot.has(b) && b.getInventory().countItem(Items.EMERALD) == 0, "b is offline: not restored yet");
                Parties.addTestPlayer(b);
                h.assertTrue(Matches.onLogin(b), "b logs in: restored");
                h.assertTrue(!Snapshot.has(b) && b.getInventory().countItem(Items.EMERALD) == 3 && b.getInventory().countItem(Items.STONE_SWORD) == 0
                        && b.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "b has its own things and game mode back");
                h.assertTrue(Matches.onLogin(c), "c logs in after the crash: restored");
                h.assertTrue(!Snapshot.has(c) && c.getInventory().countItem(Items.EMERALD) == 3 && c.getInventory().countItem(Items.STONE_SWORD) == 0
                        && c.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "c has its own things and game mode back");
                c.getInventory().add(new ItemStack(Items.GOLD_INGOT));
                h.assertTrue(!Matches.onLogin(c) && c.getInventory().countItem(Items.GOLD_INGOT) == 1, "a second login restores nothing (exactly once)");
                h.assertTrue(Matches.onLogin(d), "d too");
                h.succeedWhen(() -> {
                    h.assertTrue(!Snapshot.has(a) && a.getInventory().countItem(Items.EMERALD) == 3, "a, online, is restored by the match's end");
                    cleanup(id, a, b, c, d);
                });
            });
        } catch (RuntimeException ex) {
            cleanup(id, a, b, c, d);
            throw ex;
        }
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void aKitDuelSavesEveryoneAndGivesEverythingBack(GameTestHelper h) {
        ResourceLocation id = mode("{\"name\":\"Test Kit Duel\",\"type\":\"duel\",\"countdown\":0,\"field_radius\":4,"
                + "\"kit\":[{\"id\":\"minecraft:wooden_sword\"}],\"rewards\":[{\"faction\":\"encounter:light_and_shadow\",\"win\":10,\"loss\":-1}]}");
        FakePlayer a = player(h, "PvpKitA", 1.5, 1.5), b = player(h, "PvpKitB", 5.5, 1.5);
        try {
            a.getInventory().clearContent();
            a.getInventory().add(new ItemStack(Items.DIAMOND, 5));
            a.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 2000));
            a.experienceLevel = 7;
            a.setHealth(9);
            Vec3 aWas = a.position();
            int aPoints = Factions.points(a, LIGHT), bPoints = Factions.points(b, LIGHT);
            int wins = PvpRewards.stat(a, "duel", "win");
            Match m = Matches.start(h.getLevel().getServer(), id, null, List.of(List.of(a), List.of(b)), new String[] {"PvpKitA", "PvpKitB"});
            h.assertTrue(Snapshot.has(a) && Snapshot.has(b), "both are saved");
            h.assertTrue(a.getInventory().countItem(Items.DIAMOND) == 0 && a.getInventory().countItem(Items.WOODEN_SWORD) == 1, "the kit replaces the inventory");
            h.assertTrue(a.gameMode.getGameModeForPlayer() == GameType.ADVENTURE, "adventure mode in a match");
            h.assertTrue(a.getHealth() == a.getMaxHealth() && !a.hasEffect(MobEffects.NIGHT_VISION), "evened out: full health, no effects");
            h.assertTrue(m.state().phase() == MatchState.Phase.FIGHT, "countdown 0: straight to the fight");
            h.assertTrue(m.bounds().contains(a.getX(), a.getY(), a.getZ(), 0) && m.bounds().contains(b.getX(), b.getY(), b.getZ(), 0), "both inside the field dome");
            h.assertTrue(Matches.allowed(a, b) && Matches.allowed(b, a), "duellists may hurt each other");
            // dropping an item in a match is refused and the item stays (D154)
            ItemStack sword = a.getInventory().getItem(a.getInventory().findSlotMatchingItem(new ItemStack(Items.WOODEN_SWORD)));
            CommonHooks.onPlayerTossEvent(a, sword.split(1), false);
            h.assertTrue(a.getInventory().countItem(Items.WOODEN_SWORD) == 1, "a tossed item comes back");
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(a.blockPosition()).inflate(4)).isEmpty(), "nothing on the ground");
            m.knockOut(b, a.getUUID());
            h.assertTrue(b.gameMode.getGameModeForPlayer() == GameType.SPECTATOR, "the loser watches");
            h.assertTrue(m.state().winner() == 0, "a wins");
            h.succeedWhen(() -> {
                h.assertTrue(Factions.points(a, LIGHT) == aPoints + 10 && Factions.points(b, LIGHT) == bPoints - 1, "faction points for the result");
                h.assertTrue(PvpRewards.stat(a, "duel", "win") == wins + 1, "a's stats count the win");
                h.assertTrue(Matches.of(a.getUUID()) == null, "the match is over");
                h.assertTrue(!Snapshot.has(a) && !Snapshot.has(b), "snapshots are given back");
                h.assertTrue(a.getInventory().countItem(Items.DIAMOND) == 5 && a.getInventory().countItem(Items.WOODEN_SWORD) == 0, "a has the diamonds back, not the kit");
                h.assertTrue(a.hasEffect(MobEffects.NIGHT_VISION) && a.experienceLevel == 7 && Math.abs(a.getHealth() - 9) < 0.01, "effects, XP and health come back");
                h.assertTrue(a.position().distanceTo(aWas) < 0.01, "a is back where they stood");
                h.assertTrue(b.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, "b's game mode comes back");
                cleanup(id, a, b);
            });
        } catch (RuntimeException ex) {
            cleanup(id, a, b);
            throw ex;
        }
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void matchesAreSealedAndTheLastPlayerMakesAStand(GameTestHelper h) {
        ResourceLocation id = mode("{\"name\":\"Test Clash\",\"type\":\"team\",\"team_size\":3,\"countdown\":1,\"field_radius\":4,"
                + "\"moments\":{\"last_stand\":[{\"effect\":\"minecraft:strength\",\"seconds\":15}]}}");
        FakePlayer a = player(h, "PvpTeamA", 1.5, 1.5), c = player(h, "PvpTeamC", 1.5, 2.5), b = player(h, "PvpTeamB", 5.5, 1.5),
                d = player(h, "PvpTeamD", 5.5, 2.5), out = player(h, "PvpOutsider", 7.5, 7.5);
        try {
            Match m = Matches.start(h.getLevel().getServer(), id, null, List.of(List.of(a, c), List.of(b, d)), new String[] {"Red", "Blue"});
            h.assertTrue(m.state().phase() == MatchState.Phase.COUNTDOWN && !Matches.allowed(a, b), "no damage in the countdown");
            h.succeedWhen(() -> {
                h.assertTrue(m.state().fighting(), "the fight has started");
                h.assertTrue(Matches.allowed(a, b), "opponents may hurt each other");
                h.assertTrue(!Matches.allowed(a, c), "team-mates may not (friendly fire off)");
                h.assertTrue(!Matches.allowed(out, a) && !Matches.allowed(a, out), "nobody outside hurts a match player, or is hurt by one");
                h.assertTrue(Matches.allowed(null, a), "the world (a fall) still hurts a match player");
                m.knockOut(a, b.getUUID());
                h.assertTrue(c.hasEffect(MobEffects.DAMAGE_BOOST), "c, the last of the team, makes a last stand");
                h.assertTrue(!Matches.allowed(b, a), "nobody hits an eliminated player");
                m.knockOut(c, d.getUUID());
                h.assertTrue(m.state().winner() == 1, "Blue wins");
                cleanup(id, a, b, c, d, out);
            });
        } catch (RuntimeException ex) {
            cleanup(id, a, b, c, d, out);
            throw ex;
        }
    }

    @GameTest(template = ARENA, timeoutTicks = 300)
    public static void theBossGivesItsBoonToTheLastHitAndDropsNothing(GameTestHelper h) {
        ResourceLocation id = mode("{\"name\":\"Test Brawl\",\"type\":\"boss_assisted\",\"team_size\":2,\"countdown\":0,\"field_radius\":6,"
                + "\"boss\":{\"id\":\"encounter:test_knight\",\"boon\":[{\"effect\":\"minecraft:speed\",\"seconds\":30}]}}");
        FakePlayer a = player(h, "PvpBossA", 1.5, 1.5), b = player(h, "PvpBossB", 7.5, 1.5);
        try {
            Match m = Matches.start(h.getLevel().getServer(), id, null, List.of(List.of(a), List.of(b)), new String[] {"Red", "Blue"});
            BossEntity boss = m.boss();
            h.assertTrue(boss != null && boss.matchBoss(), "the boss stands in the middle, marked as a match boss");
            h.assertTrue(Matches.allowed(a, boss), "match players may hit the boss");
            FakePlayer out = player(h, "PvpBossOut", 7.5, 7.5);
            h.assertTrue(!Matches.allowed(out, boss), "an outsider may not");
            Parties.removeTestPlayer(out);
            boss.hurt(h.getLevel().damageSources().playerAttack(b), 1);
            boss.invulnerableTime = 0;
            boss.hurt(h.getLevel().damageSources().playerAttack(a), 100_000);
            h.assertTrue(!boss.isAlive(), "the boss is down");
            h.assertTrue(a.hasEffect(MobEffects.MOVEMENT_SPEED) && !b.hasEffect(MobEffects.MOVEMENT_SPEED), "the last hit's team gets the boon");
            h.assertTrue(boss.participants(h.getLevel()).isEmpty(), "no participants: no points, party XP or quest credit");
            h.succeedWhen(() -> {
                h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, boss.getBoundingBox().inflate(8)).isEmpty(), "no loot on the ground");
                h.assertTrue(a.getInventory().isEmpty() || a.getInventory().items.stream().noneMatch(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).getNamespace().equals("encounter")),
                        "no loot in the inventory");
                cleanup(id, a, b);
            });
        } catch (RuntimeException ex) {
            cleanup(id, a, b);
            throw ex;
        }
    }
}
