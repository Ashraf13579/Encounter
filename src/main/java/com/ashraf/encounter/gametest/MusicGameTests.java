package com.ashraf.encounter.gametest;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.core.EncounterEntities;
import com.ashraf.encounter.core.events.AlignmentChangedEvent;
import com.ashraf.encounter.core.events.PartyLevelEvent;
import com.ashraf.encounter.music.BossMusic;
import com.ashraf.encounter.music.BossMusicDef;
import com.ashraf.encounter.music.BossMusicRegistry;
import com.ashraf.encounter.music.FightMusic;
import com.ashraf.encounter.music.MusicCue;
import com.ashraf.encounter.music.MusicTriggersBridge;
import com.ashraf.encounter.party.Parties;
import com.ashraf.encounter.party.PartyBook;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Boss music on a real test server (D39, D50 to D59): which Music Triggers events and which built-in cues reach which players.
 * Music Triggers is not installed here, so its sink and the cue sender are replaced by recorders (installed once; the other test
 * classes never use them). Each test uses its own boss id and its own sound names, so fights of parallel tests cannot mix in.
 */
@GameTestHolder(Encounter.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MusicGameTests {
    private static final String ARENA = "test_arena";

    private MusicGameTests() {}

    record Fired(String name, BlockPos pos, Set<UUID> players) {}
    record Sent(UUID player, MusicCue cue) {}

    static final List<Fired> FIRED = new CopyOnWriteArrayList<>();
    static final List<Sent> SENT = new CopyOnWriteArrayList<>();
    static final List<String> REGISTERED = new CopyOnWriteArrayList<>();
    private static boolean installed;

    private static synchronized void install() {
        if (installed) return;
        installed = true;
        MusicTriggersBridge.sink = new MusicTriggersBridge.Sink() {
            @Override
            public void register(String name) { REGISTERED.add(name); }

            @Override
            public void fireFor(ServerLevel level, String name, BlockPos pos, Collection<UUID> players) {
                FIRED.add(new Fired(name, pos, Set.copyOf(players)));
            }

            @Override
            public boolean live() { return true; }
        };
        FightMusic.out = (p, c) -> SENT.add(new Sent(p.getUUID(), c));
    }

    private static final String BOSS_JSON = """
            { "name": "Music Test", "health": 200, "speed": 0.05, "attack_damage": 0,
              "reset": { "radius": 16, "grace_ticks": 6000, "heal": true },
              "phases": [ { "id": "calm", "hp_below": 100, "ability_delay": 6000 }, { "id": "rage", "hp_below": 50, "ability_delay": 6000 } ] }""";

    /** A boss and its music under a test-only id, so the names are this test's own. */
    private static BossEntity boss(GameTestHelper h, String name) {
        install();
        ResourceLocation id = Encounter.id(name);
        BossRegistry.putForTest(id, BossDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(BOSS_JSON)).getOrThrow(IllegalStateException::new));
        BossMusicRegistry.putForTest(id, BossMusicDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                { "loop": "encounter:%1$s.calm", "intro": "encounter:%1$s.intro", "defeated": "encounter:%1$s.won",
                  "phases": { "rage": { "loop": "encounter:%1$s.rage", "enter": "encounter:%1$s.sting" } } }""".formatted(name)))
                .getOrThrow(IllegalStateException::new));
        BossEntity boss = EncounterEntities.BOSS.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 4.5));
        boss.moveTo(at.x, at.y, at.z, 0, 0);
        boss.setDefinition(id);
        boss.setHome(BlockPos.containing(at));
        h.getLevel().addFreshEntity(boss);
        return boss;
    }

    private static ServerPlayer player(GameTestHelper h, double dx) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        Vec3 at = h.absoluteVec(new Vec3(4.5 + dx, 2, 2.5));
        p.moveTo(at.x, at.y, at.z);
        return p;
    }

    private static void done(GameTestHelper h, String name, ServerPlayer... players) {
        for (ServerPlayer p : players) h.getLevel().getServer().getPlayerList().remove(p);
        BossRegistry.removeForTest(Encounter.id(name));
        BossMusicRegistry.putForTest(Encounter.id(name), null);
    }

    private static List<String> firedFor(UUID player, String prefix) {
        return FIRED.stream().filter(f -> f.players().contains(player) && f.name().startsWith(prefix)).map(Fired::name).toList();
    }

    /** Generic names (boss_start...) for this boss only: matched by where they were fired. */
    private static List<String> genericFor(UUID player, BossEntity boss, String name) {
        return FIRED.stream().filter(f -> f.players().contains(player) && f.name().equals(name) && f.pos() != null
                && f.pos().closerThan(boss.blockPosition(), 3)).map(Fired::name).toList();
    }

    private static List<String> cuesFor(UUID player, String soundPrefix) {
        return SENT.stream().filter(s -> s.player().equals(player)
                && (s.cue().kind() == MusicCue.Kind.STOP || s.cue().sound().startsWith(soundPrefix)))
                .map(s -> s.cue().kind() + " " + s.cue().sound()).toList();
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void fightMusicOnlyForThePlayersInTheArena(GameTestHelper h) {
        String n = "music_t1";
        BossEntity boss = boss(h, n);
        ServerPlayer near = player(h, 0), far = player(h, 300);
        boss.fight().engage();
        h.runAfterDelay(2, () -> boss.setHealth(boss.getMaxHealth() * 0.4F));   // next boss tick: phase "rage"
        h.runAfterDelay(10, () -> boss.kill());
        h.runAfterDelay(14, () -> {
            String k = "encounter:" + n + "_";
            h.assertTrue(firedFor(near.getUUID(), k).equals(List.of(k + "start", k + "phase_calm", k + "phase_rage", k + "defeated")),
                    "near player's boss events in order, got " + firedFor(near.getUUID(), k));
            h.assertTrue(genericFor(near.getUUID(), boss, "encounter:boss_start").size() == 1, "boss_start once");
            h.assertTrue(genericFor(near.getUUID(), boss, "encounter:boss_defeated").size() == 1, "boss_defeated once");
            h.assertTrue(firedFor(far.getUUID(), k).isEmpty(), "the far player gets no event: " + firedFor(far.getUUID(), k));
            String s = "encounter:" + n + ".";
            List<String> cues = cuesFor(near.getUUID(), s);
            h.assertTrue(cues.equals(List.of("ONESHOT " + s + "intro", "LOOP " + s + "calm", "ONESHOT " + s + "sting", "LOOP " + s + "rage", "FINAL " + s + "won")),
                    "near player's built-in cues, got " + cues);
            h.assertTrue(cuesFor(far.getUUID(), s).isEmpty(), "the far player hears nothing: " + cuesFor(far.getUUID(), s));
            done(h, n, near, far);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void wipeStopsTheMusic(GameTestHelper h) {
        String n = "music_t2";
        BossEntity boss = boss(h, n);
        ServerPlayer near = player(h, 1);
        boss.fight().engage();
        h.runAfterDelay(3, () -> boss.fight().resetFight(boss.definition(), h.getLevel()));
        h.runAfterDelay(6, () -> {
            String k = "encounter:" + n + "_";
            h.assertTrue(firedFor(near.getUUID(), k).equals(List.of(k + "start", k + "phase_calm", k + "wiped")), "events " + firedFor(near.getUUID(), k));
            h.assertTrue(genericFor(near.getUUID(), boss, "encounter:boss_wiped").size() == 1, "boss_wiped once");
            List<String> cues = cuesFor(near.getUUID(), "encounter:" + n + ".");
            h.assertTrue(cues.size() == 3 && cues.get(2).equals("STOP "), "intro, loop, stop: " + cues);
            h.assertTrue(FightMusic.listenersOf(boss).isEmpty(), "the fight is no longer followed");
            done(h, n, near);
            h.succeed();
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void phaseIsSentAgainEveryTenSecondsAndLeaversFadeOut(GameTestHelper h) {
        String n = "music_t3";
        BossEntity boss = boss(h, n);
        ServerPlayer near = player(h, 0), late = player(h, 300);
        boss.fight().engage();
        h.runAfterDelay(40, () -> {   // a newcomer walks in: the loop at once, without the intro
            Vec3 at = h.absoluteVec(new Vec3(3.5, 2, 3.5));
            late.moveTo(at.x, at.y, at.z);
        });
        h.runAfterDelay(240, () -> {   // past one refire (200 ticks after the start)
            String calm = "encounter:" + n + "_phase_calm";
            long phase = firedFor(near.getUUID(), calm).size();
            h.assertTrue(phase >= 2, "the phase event came again (" + phase + " times)");
            long loops = SENT.stream().filter(s -> s.player().equals(near.getUUID()) && s.cue().kind() == MusicCue.Kind.LOOP
                    && s.cue().sound().equals("encounter:" + n + ".calm")).count();
            h.assertTrue(loops >= 2, "the loop cue came again (" + loops + ")");
            List<String> lateCues = cuesFor(late.getUUID(), "encounter:" + n + ".");
            h.assertTrue(!lateCues.isEmpty() && lateCues.get(0).equals("LOOP encounter:" + n + ".calm"), "newcomer gets the loop, no intro: " + lateCues);
            h.assertTrue(firedFor(late.getUUID(), calm).size() >= 1, "newcomer gets the phase event");
            Vec3 away = h.absoluteVec(new Vec3(304.5, 2, 2.5));
            near.moveTo(away.x, away.y, away.z);   // and walks out
        });
        h.runAfterDelay(270, () -> {
            List<String> cues = cuesFor(near.getUUID(), "encounter:" + n + ".");
            h.assertTrue(cues.get(cues.size() - 1).equals("STOP "), "the leaver's music fades out: " + cues);
            h.assertTrue(!FightMusic.listenersOf(boss).contains(near.getUUID()), "no longer a listener");
            boss.discard();
            done(h, n, near, late);
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void partyAndTierEventsReachTheirPlayers(GameTestHelper h) {
        install();
        ServerPlayer a = player(h, 0), b = player(h, 1), stranger = player(h, 2);
        PartyBook book = Parties.book(h.getLevel().getServer());
        UUID party = book.create(a.getUUID(), System.currentTimeMillis()).party().id;
        book.invite(a.getUUID(), b.getUUID(), 0);
        book.accept(b.getUUID(), 0);
        NeoForge.EVENT_BUS.post(new PartyLevelEvent(party, 2, 3));
        NeoForge.EVENT_BUS.post(new PartyLevelEvent(party, 3, 3));   // not a level up: nothing
        ResourceLocation faction = Encounter.id("light_and_shadow");
        NeoForge.EVENT_BUS.post(new AlignmentChangedEvent(stranger, faction, 0, 150, "Neutral", "Hero"));
        NeoForge.EVENT_BUS.post(new AlignmentChangedEvent(stranger, faction, 150, 160, "Hero", "Hero"));   // same tier: nothing
        h.assertTrue(firedFor(a.getUUID(), "encounter:party_level_up").size() == 1, "member a: one level-up");
        h.assertTrue(firedFor(b.getUUID(), "encounter:party_level_up").size() == 1, "member b: one level-up");
        h.assertTrue(firedFor(stranger.getUUID(), "encounter:party_level_up").isEmpty(), "not for others");
        h.assertTrue(firedFor(stranger.getUUID(), "encounter:tier_").equals(List.of("encounter:tier_light_and_shadow_hero")),
                "tier event for the player only: " + firedFor(stranger.getUUID(), "encounter:tier_"));
        h.assertTrue(firedFor(a.getUUID(), "encounter:tier_").isEmpty(), "no tier event for others");
        book.disband(a.getUUID());
        for (ServerPlayer p : List.of(a, b, stranger)) h.getLevel().getServer().getPlayerList().remove(p);
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void namesAndBossTag(GameTestHelper h) {
        Set<String> names = BossMusic.allNames();
        for (String want : List.of("encounter:test_warden_start", "encounter:test_warden_phase_siege", "encounter:test_warden_phase_overdrive",
                "encounter:test_warden_phase_meltdown", "encounter:test_warden_defeated", "encounter:test_warden_wiped",
                "encounter:boss_start", "encounter:boss_defeated", "encounter:boss_wiped", "encounter:party_level_up"))
            h.assertTrue(names.contains(want), "registered name " + want);
        h.assertTrue(names.stream().anyMatch(s -> s.startsWith("encounter:tier_light_and_shadow_")), "tier names of the sample faction");
        h.assertTrue(BossMusicRegistry.get(Encounter.id("test_warden")).isPresent(), "the sample music file loaded");
        h.assertTrue(!BossMusicRegistry.errors().containsKey(Encounter.id("test_warden")), "the sample has no errors: " + BossMusicRegistry.errors());
        TagKey<EntityType<?>> bosses = TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath("c", "bosses"));
        h.assertTrue(EncounterEntities.BOSS.get().is(bosses), "Encounter's boss is in #c:bosses");
        h.succeed();
    }

    /** C97: {@code /encounter errors} lists boss music problems too (they were only in {@code /encounter music errors}, D57). */
    @GameTest(template = ARENA)
    public static void encounterErrorsListsMusicProblemsToo(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var source = server.createCommandSourceStack().withPermission(4).withSuppressedOutput();
        ResourceLocation orphan = Encounter.id("no_such_boss_c97");
        BossMusicDef any = BossMusicRegistry.get(Encounter.id("test_warden")).orElseThrow();
        try {
            int before = server.getCommands().getDispatcher().execute("encounter errors", source);
            BossMusicRegistry.putForTest(orphan, any);   // a music file for a boss that does not exist
            int after = server.getCommands().getDispatcher().execute("encounter errors", source);
            int musicOnly = server.getCommands().getDispatcher().execute("encounter music errors", source);
            h.assertTrue(after == before + 1, "/encounter errors counted " + before + " then " + after);
            h.assertTrue(musicOnly >= 1, "/encounter music errors still works: " + musicOnly);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new IllegalStateException(e);
        } finally {
            BossMusicRegistry.putForTest(orphan, null);
        }
        h.succeed();
    }
}
