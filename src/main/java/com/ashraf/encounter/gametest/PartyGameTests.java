package com.ashraf.encounter.gametest;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.core.EncounterConfig;
import com.ashraf.encounter.core.EncounterEntities;
import com.ashraf.encounter.core.events.PartyEvent;
import com.ashraf.encounter.core.events.PartyLevelEvent;
import com.ashraf.encounter.core.events.PartyXpEvent;
import com.ashraf.encounter.party.Parties;
import com.ashraf.encounter.party.PartyActions;
import com.ashraf.encounter.party.PartyBook;
import com.ashraf.encounter.party.PartyData;
import com.ashraf.encounter.party.PartyPayloads;
import com.ashraf.encounter.party.PartyProgress;
import com.ashraf.encounter.party.PartyProgression;
import com.ashraf.encounter.party.ProgressionRegistry;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 0.3 on a real test server: party XP from kills, boss kills and time together, perks (aura, extra loot, experience, slots), level-up
 * events, saving, the shared action path, and the screen payloads' limits. GameTests run side by side in one server, so every check
 * looks at its own party's {@link PartyXpEvent}s, never at totals another test could change.
 */
@GameTestHolder(Encounter.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PartyGameTests {
    private static final String ARENA = "test_arena";

    /** One progression for every party test (they run at the same time, so they must agree on it). */
    private static final PartyProgression TEST = PartyProgression.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
            "{\"xp\":{\"together_per_minute\":7,\"together_radius\":64,\"kill\":5,\"kill_radius\":32,\"boss_base\":100,\"boss_per_health\":0.5,\"boss_min_members\":2},"
                    + "\"levels\":[{\"level\":2,\"xp\":50,\"perks\":[{\"type\":\"aura\",\"effect\":\"minecraft:speed\",\"radius\":16}]},"
                    + "{\"level\":3,\"xp\":100,\"perks\":[{\"type\":\"boss_loot_bonus\",\"amount\":1},{\"type\":\"max_size_bonus\",\"amount\":1},"
                    + "{\"type\":\"xp_bonus\",\"amount\":0.5,\"radius\":32},{\"type\":\"party_xp_bonus\",\"amount\":0.5}]}]}"))
            .getOrThrow(IllegalStateException::new);

    private PartyGameTests() {}

    private static BossDefinition parse(String json) {
        return BossDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow(IllegalStateException::new);
    }

    /** A fake player counted as online for party rules (registered with Parties), standing at {@code (x, 2, z)} in the arena. */
    private static FakePlayer member(GameTestHelper h, String name, double x, double z) {
        FakePlayer p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = h.absoluteVec(new Vec3(x, 2, z));
        p.moveTo(at.x, at.y, at.z);
        Parties.addTestPlayer(p);
        return p;
    }

    private static UUID party(GameTestHelper h, FakePlayer leader, FakePlayer... others) {
        PartyBook book = Parties.book(h.getLevel().getServer());
        UUID id = book.create(leader.getUUID(), System.currentTimeMillis()).party().id;
        for (FakePlayer o : others) {
            book.invite(leader.getUUID(), o.getUUID(), 0);
            book.accept(o.getUUID(), 0);
        }
        return id;
    }

    private static void cleanup(GameTestHelper h, UUID partyId, FakePlayer... players) {
        PartyBook book = Parties.book(h.getLevel().getServer());
        PartyBook.Party p = book.byId(partyId);
        if (p != null) book.disband(p.leader());
        for (FakePlayer f : players) Parties.removeTestPlayer(f);
    }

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

    private static long xpFor(List<PartyXpEvent> seen, UUID party, String reason) {
        return seen.stream().filter(e -> e.getParty().equals(party) && e.getReason().equals(reason)).mapToLong(PartyXpEvent::getAmount).sum();
    }

    @GameTest(template = ARENA)
    public static void aKillWithAMemberNearGivesPartyXpButNotAloneOrForAnimals(GameTestHelper h) {
        ProgressionRegistry.overrideForTest(TEST);
        FakePlayer a = member(h, "KillA", 2.5, 2.5), b = member(h, "KillB", 4.5, 2.5);
        UUID id = party(h, a, b);
        try (Recorder<PartyXpEvent> xp = new Recorder<>(PartyXpEvent.class)) {
            h.spawn(EntityType.ZOMBIE, new BlockPos(1, 2, 1)).hurt(h.getLevel().damageSources().playerAttack(a), 1000);
            h.assertTrue(xpFor(xp.seen, id, "kill") == 5, "a zombie killed with a member 2 blocks away: +5, got " + xpFor(xp.seen, id, "kill"));
            Parties.removeTestPlayer(b);   // b goes offline
            h.spawn(EntityType.ZOMBIE, new BlockPos(2, 2, 1)).hurt(h.getLevel().damageSources().playerAttack(a), 1000);
            h.assertTrue(xpFor(xp.seen, id, "kill") == 5, "no member online near: nothing more");
            Parties.addTestPlayer(b);
            b.moveTo(a.getX() + 40, a.getY(), a.getZ());
            h.spawn(EntityType.ZOMBIE, new BlockPos(3, 2, 1)).hurt(h.getLevel().damageSources().playerAttack(a), 1000);
            h.assertTrue(xpFor(xp.seen, id, "kill") == 5, "the member is 40 blocks away (radius 32): nothing more");
            b.moveTo(a.getX() + 3, a.getY(), a.getZ());
            h.spawn(EntityType.PIG, new BlockPos(1, 2, 3)).hurt(h.getLevel().damageSources().playerAttack(a), 1000);
            h.assertTrue(xpFor(xp.seen, id, "kill") == 5, "a pig is not hostile: nothing");
            h.succeed();
        } finally {
            cleanup(h, id, a, b);
        }
    }

    @GameTest(template = ARENA)
    public static void aBossKillWithTwoMembersGivesPartyXpScaledByItsHealth(GameTestHelper h) {
        ProgressionRegistry.overrideForTest(TEST);
        BossDefinition d = parse("{\"name\":\"T\",\"health\":100,\"loot\":{\"xp\":0},\"phases\":[{\"id\":\"a\"}]}");
        FakePlayer a = member(h, "BossA", 2.5, 2.5), b = member(h, "BossB", 3.5, 2.5);
        FakePlayer solo = member(h, "BossSolo", 2.5, 6.5);
        UUID id = party(h, a, b);
        UUID soloParty = party(h, solo);
        try (Recorder<PartyXpEvent> xp = new Recorder<>(PartyXpEvent.class); Recorder<PartyLevelEvent> levels = new Recorder<>(PartyLevelEvent.class)) {
            BossEntity boss = spawnBoss(h, "party_boss", d);
            boss.hurt(h.getLevel().damageSources().playerAttack(a), 1000);   // only a hits; b is a near party member (D9)
            BossEntity boss2 = spawnBoss(h, "party_boss_solo", d);
            boss2.hurt(h.getLevel().damageSources().playerAttack(solo), 1000);
            h.assertTrue(xpFor(xp.seen, id, "boss") == 150, "2 members took part: 100 + 0.5 x 100 health = 150, got " + xpFor(xp.seen, id, "boss"));
            h.assertTrue(xpFor(xp.seen, soloParty, "boss") == 0, "a party with one member in the fight gets no boss XP");
            h.assertTrue(levels.seen.stream().anyMatch(e -> e.getParty().equals(id) && e.getOldLevel() == 1 && e.getNewLevel() == 3),
                    "150 XP jumps from level 1 to 3 in one PartyLevelEvent");
            h.succeed();
        } finally {
            cleanup(h, id, a, b);
            cleanup(h, soloParty, solo);
        }
    }

    private static BossEntity spawnBoss(GameTestHelper h, String name, BossDefinition d) {
        BossEntity boss = EncounterEntities.BOSS.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 4.5));
        boss.moveTo(at.x, at.y, at.z, 0, 0);
        boss.setDefinition(Encounter.id(name), d);
        boss.setHome(BlockPos.containing(at));
        h.getLevel().addFreshEntity(boss);
        return boss;
    }

    @GameTest(template = ARENA)
    public static void timeTogetherGivesXpOnlyWhileMembersAreNear(GameTestHelper h) {
        ProgressionRegistry.overrideForTest(TEST);
        FakePlayer a = member(h, "TogA", 2.5, 2.5), b = member(h, "TogB", 6.5, 6.5);
        UUID id = party(h, a, b);
        try (Recorder<PartyXpEvent> xp = new Recorder<>(PartyXpEvent.class)) {
            PartyProgress.togetherTick(h.getLevel().getServer());
            h.assertTrue(xpFor(xp.seen, id, "together") == 7, "two members together for a minute: +7, got " + xpFor(xp.seen, id, "together"));
            b.moveTo(a.getX() + 100, a.getY(), a.getZ());
            PartyProgress.togetherTick(h.getLevel().getServer());
            h.assertTrue(xpFor(xp.seen, id, "together") == 7, "100 blocks apart (radius 64): nothing more");
            h.succeed();
        } finally {
            cleanup(h, id, a, b);
        }
    }

    @GameTest(template = ARENA)
    public static void perksApplyAuraLootExperienceAndSlots(GameTestHelper h) {
        ProgressionRegistry.overrideForTest(TEST);
        var server = h.getLevel().getServer();
        FakePlayer a = member(h, "PerkA", 2.5, 2.5), b = member(h, "PerkB", 4.5, 2.5);
        FakePlayer c = member(h, "PerkC", 6.5, 6.5), far = member(h, "PerkFar", 6.5, 6.5);
        far.moveTo(c.getX() + 100, c.getY(), c.getZ());
        UUID id = party(h, a, b);
        UUID other = party(h, c, far);
        PartyBook book = Parties.book(server);
        book.addXp(id, 100);    // level 3: every test perk
        book.addXp(other, 100);
        try {
            // aura: a and b are 2 blocks apart; c's only member is 100 blocks away
            PartyProgress.auraTick(server);
            h.assertTrue(a.hasEffect(MobEffects.MOVEMENT_SPEED) && b.hasEffect(MobEffects.MOVEMENT_SPEED), "members near each other get the Speed aura");
            h.assertTrue(!c.hasEffect(MobEffects.MOVEMENT_SPEED), "a member with nobody near gets no aura");
            // xp_bonus: +50% from an orb while a member is near
            int before = a.totalExperience;
            ExperienceOrb orb = new ExperienceOrb(h.getLevel(), a.getX(), a.getY(), a.getZ(), 10);
            orb.playerTouch(a);
            h.assertTrue(a.totalExperience - before == 15, "a 10 xp orb gives 15 with +50%, got " + (a.totalExperience - before));
            // max_size_bonus: one more slot
            int limit = EncounterConfig.partyMaxSize();
            h.assertTrue(book.maxSizeOf(book.byId(id)) == limit + 1, "slots: server limit " + limit + " + 1, got " + book.maxSizeOf(book.byId(id)));
            // boss_loot_bonus 1.0: every member gets two per-player rolls
            BossDefinition d = parse("{\"name\":\"T\",\"health\":50,\"loot\":{\"mode\":\"per_player\",\"xp\":0,\"entries\":[{\"item\":\"minecraft:diamond\"}]},\"phases\":[{\"id\":\"a\"}]}");
            spawnBoss(h, "perk_boss", d).hurt(h.getLevel().damageSources().playerAttack(a), 1000);
            int da = a.getInventory().countItem(Items.DIAMOND), db = b.getInventory().countItem(Items.DIAMOND);
            h.assertTrue(da == 2 && db == 2, "extra loot roll for both members: diamonds " + da + " and " + db + ", expected 2 each");
            h.succeed();
        } finally {
            cleanup(h, id, a, b);
            cleanup(h, other, c, far);
        }
    }

    @GameTest(template = ARENA)
    public static void grantAddsTheBonusPostsEventsAndPartiesSurviveSaveAndLoad(GameTestHelper h) {
        ProgressionRegistry.overrideForTest(TEST);
        var server = h.getLevel().getServer();
        FakePlayer a = member(h, "SaveA", 2.5, 2.5);
        UUID id = party(h, a);
        PartyBook book = Parties.book(server);
        try (Recorder<PartyXpEvent> xp = new Recorder<>(PartyXpEvent.class); Recorder<PartyLevelEvent> levels = new Recorder<>(PartyLevelEvent.class)) {
            h.assertTrue(PartyProgress.grant(server, id, 60, "quest") == 60, "level 1 has no party XP bonus");
            h.assertTrue(levels.seen.stream().anyMatch(e -> e.getParty().equals(id) && e.getNewLevel() == 2), "60 XP reaches level 2");
            h.assertTrue(PartyProgress.grant(server, id, 40, "quest") == 40, "still level 2: no bonus");
            h.assertTrue(PartyProgress.level(server, id) == 3, "100 XP is level 3");
            h.assertTrue(PartyProgress.grant(server, id, 10, "quest") == 15, "level 3 adds +50% party XP");
            h.assertTrue(xpFor(xp.seen, id, "quest") == 115, "the events carry the XP after the bonus");
            h.assertTrue(PartyProgress.grant(server, UUID.randomUUID(), 10, "quest") == 0, "no such party: nothing");
            book.rename(a.getUUID(), "Night Watch");
            CompoundTag saved = PartyData.get(server).save(new CompoundTag(), server.registryAccess());
            PartyBook.Party copy = PartyData.load(saved, server.registryAccess()).book().byId(id);
            PartyBook.Party live = book.byId(id);
            h.assertTrue(copy != null && copy.xp() == live.xp() && copy.name().equals("Night Watch") && copy.createdAt() == live.createdAt()
                    && copy.leader().equals(a.getUUID()), "XP, name, age and leader survive save and load");
            h.assertTrue(!PartyData.load(saved, server.registryAccess()).isDirty(), "a 0.3 save loads clean");
            for (net.minecraft.nbt.Tag t : saved.getList("Parties", net.minecraft.nbt.Tag.TAG_COMPOUND)) ((CompoundTag) t).remove("CreatedAt");
            h.assertTrue(PartyData.load(saved, server.registryAccess()).isDirty(), "a 0.2 save (no CreatedAt) is marked to be written, so its age sticks");
            h.succeed();
        } finally {
            cleanup(h, id, a);
        }
    }

    /** Commands and the screen both call PartyActions.perform: the book's rules and the events hold on that path. */
    @GameTest(template = ARENA)
    public static void theSharedActionPathFollowsThePartyRules(GameTestHelper h) {
        var server = h.getLevel().getServer();
        FakePlayer a = member(h, "ActA", 2.5, 2.5), b = member(h, "ActB", 4.5, 2.5);
        try (Recorder<PartyEvent.Joined> joined = new Recorder<>(PartyEvent.Joined.class); Recorder<PartyEvent.Left> left = new Recorder<>(PartyEvent.Left.class)) {
            h.assertTrue(PartyActions.perform(server, a, PartyActions.Kind.INVITE, b.getUUID(), "ActB", "").ok(), "invite (makes a party)");
            UUID id = Parties.book(server).partyOf(a.getUUID()).id;
            h.assertTrue(joined.seen.stream().anyMatch(e -> e.getPlayer().equals(a.getUUID())), "the invite that made the party posts Joined for its leader");
            h.assertTrue(PartyActions.perform(server, b, PartyActions.Kind.ACCEPT, null, "", "").ok(), "accept");
            h.assertTrue(joined.seen.stream().anyMatch(e -> e.getPlayer().equals(b.getUUID()) && e.getParty().equals(id)), "Joined for b");
            PartyActions.Result notLeader = PartyActions.perform(server, b, PartyActions.Kind.RENAME, null, "", "Mine");
            h.assertTrue(!notLeader.ok() && notLeader.message().contains("leader"), "only the leader renames: " + notLeader.message());
            h.assertTrue(PartyActions.perform(server, a, PartyActions.Kind.RENAME, null, "", "Night Watch").ok(), "leader renames");
            PartyActions.Result bad = PartyActions.perform(server, a, PartyActions.Kind.RENAME, null, "", "§cRed");
            h.assertTrue(!bad.ok(), "a name with a formatting code is refused");
            h.assertTrue(PartyActions.perform(server, a, PartyActions.Kind.FF_ON, null, "", "").ok() && Parties.book(server).byId(id).friendlyFire(), "friendly fire on");
            h.assertTrue(!PartyActions.perform(server, a, PartyActions.Kind.KICK, null, "", "").ok(), "kick without a target is refused");
            h.assertTrue(PartyActions.perform(server, a, PartyActions.Kind.KICK, b.getUUID(), "ActB", "").ok(), "kick");
            h.assertTrue(left.seen.stream().anyMatch(e -> e.getPlayer().equals(b.getUUID())), "Left for b");
            h.assertTrue(PartyActions.perform(server, a, PartyActions.Kind.INVITE, b.getUUID(), "ActB", "").ok(), "invite again");
            h.assertTrue(PartyActions.perform(server, b, PartyActions.Kind.DECLINE, null, "", "").ok(), "decline");
            h.assertTrue(!PartyActions.perform(server, b, PartyActions.Kind.ACCEPT, null, "", "").ok(), "nothing left to accept after declining");
            h.assertTrue(PartyActions.perform(server, a, PartyActions.Kind.DISBAND, null, "", "").ok(), "disband");
            h.succeed();
        } finally {
            Parties.removeTestPlayer(a);
            Parties.removeTestPlayer(b);
        }
    }

    /** The screen's payloads: a snapshot survives the wire, and oversized lists or texts from a bad peer are refused, not trusted. */
    @GameTest(template = ARENA)
    public static void partyPayloadsRoundTripAndRefuseOversizedData(GameTestHelper h) {
        UUID leader = UUID.randomUUID();
        PartyPayloads.Snapshot s = new PartyPayloads.Snapshot(true, "Night Watch", 3, 10, 420, 400, 800, 123456, true, 7, leader,
                List.of(new PartyPayloads.Member(leader, "Dev", true, 18.5f, 20f), new PartyPayloads.Member(UUID.randomUUID(), "Dev2", false, 0, 0)),
                List.of(new PartyPayloads.PerkLine(2, "Speed I aura (16 blocks)", true), new PartyPayloads.PerkLine(4, "+10% experience near party", false)), "", "");
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        PartyPayloads.Snapshot.CODEC.encode(buf, s);
        h.assertTrue(PartyPayloads.Snapshot.CODEC.decode(buf).equals(s), "the snapshot round-trips");

        FriendlyByteBuf evil = new FriendlyByteBuf(Unpooled.buffer());
        evil.writeBoolean(true).writeUtf("x").writeVarInt(1).writeVarInt(1).writeVarLong(0).writeVarLong(0).writeLong(-1).writeVarLong(0).writeBoolean(false).writeVarInt(1);
        evil.writeUUID(leader).writeVarInt(100_000);   // 100 000 members
        h.assertTrue(throwsOnDecode(() -> PartyPayloads.Snapshot.CODEC.decode(evil)), "a member list above the limit is refused");

        FriendlyByteBuf longText = new FriendlyByteBuf(Unpooled.buffer());
        longText.writeVarInt(PartyActions.Kind.RENAME.ordinal()).writeUtf("y".repeat(500));
        h.assertTrue(throwsOnDecode(() -> PartyPayloads.Action.CODEC.decode(longText)), "an action text above 36 characters is refused");
        h.assertTrue(PartyActions.Kind.of(-1) == null && PartyActions.Kind.of(999) == null, "unknown action numbers map to nothing");
        h.succeed();
    }

    private static boolean throwsOnDecode(Runnable r) {
        try {
            r.run();
            return false;
        } catch (RuntimeException expected) {
            return true;
        }
    }

    @GameTest(template = ARENA)
    public static void theShippedProgressionLoadsFromData(GameTestHelper h) {
        PartyProgression p = ProgressionRegistry.loaded();
        h.assertTrue(p.maxLevel() == 10 && Encounter.id("progression").equals(ProgressionRegistry.source()),
                "encounter:progression loaded with 10 levels, got " + p.maxLevel() + " from " + ProgressionRegistry.source());
        h.assertTrue(ProgressionRegistry.errors().isEmpty(), "no progression errors: " + ProgressionRegistry.errors());
        h.succeed();
    }
}
