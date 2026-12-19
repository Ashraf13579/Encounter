package com.ashraf.encounter.gametest;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.core.EncounterEntities;
import com.ashraf.encounter.core.EncounterItems;
import com.ashraf.encounter.core.events.BossFightEvent;
import com.ashraf.encounter.core.events.PartyXpEvent;
import com.ashraf.encounter.core.events.QuestEvent;
import com.ashraf.encounter.faction.Factions;
import com.ashraf.encounter.party.Parties;
import com.ashraf.encounter.party.PartyBook;
import com.ashraf.encounter.quest.PartyQuestData;
import com.ashraf.encounter.quest.PlayerQuests;
import com.ashraf.encounter.quest.QuestBlocks;
import com.ashraf.encounter.quest.QuestBoardBlockEntity;
import com.ashraf.encounter.quest.QuestBook;
import com.ashraf.encounter.quest.QuestDef;
import com.ashraf.encounter.quest.QuestLines;
import com.ashraf.encounter.quest.QuestNet;
import com.ashraf.encounter.quest.QuestPayloads;
import com.ashraf.encounter.quest.QuestProgress;
import com.ashraf.encounter.quest.QuestRegistry;
import com.ashraf.encounter.quest.QuestTriggers;
import com.ashraf.encounter.quest.Quests;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 0.8 on a real test server: personal and party quests, every objective type, stages, prerequisites, rewards (owed ones too), the
 * board's server checks, saving, and the payload limits. Tests run side by side, so each uses its own quest ids and players and looks
 * only at its own events.
 */
@GameTestHolder(Encounter.MOD_ID)
@PrefixGameTestTemplate(false)
public final class QuestGameTests {
    private static final String ARENA = "test_arena";
    private static final ResourceLocation LIGHT = Encounter.id("light_and_shadow");

    private static QuestDef quest(String json) {
        return QuestDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow(IllegalStateException::new);
    }

    private static ResourceLocation put(String path, String json) {
        ResourceLocation id = Encounter.id("test/" + path);
        QuestRegistry.putForTest(id, quest(json));
        return id;
    }

    private static FakePlayer player(GameTestHelper h, String name, double x, double z) {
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

    private static void cleanup(GameTestHelper h, UUID partyId, List<ResourceLocation> quests, FakePlayer... players) {
        if (partyId != null) {
            PartyBook.Party p = Parties.book(h.getLevel().getServer()).byId(partyId);
            if (p != null) Parties.book(h.getLevel().getServer()).disband(p.leader());
            PartyQuestData.get(h.getLevel().getServer()).drop(partyId);
        }
        for (ResourceLocation q : quests) if (q.getPath().startsWith("test/")) QuestRegistry.removeForTest(q);
        for (FakePlayer f : players) Parties.removeTestPlayer(f);
    }

    private static void kill(GameTestHelper h, EntityType<?> type, FakePlayer by) {
        h.spawn(type, new BlockPos(1, 2, 1)).hurt(h.getLevel().damageSources().playerAttack(by), 10_000);
    }

    private static QuestProgress progress(FakePlayer p, ResourceLocation id) { return Quests.data(p).book().active().get(id.toString()); }

    private static QuestBook partyBook(GameTestHelper h, UUID party) { return PartyQuestData.get(h.getLevel().getServer()).book(party); }

    private static final class Recorder<T extends Event> implements AutoCloseable {
        final List<T> seen = new CopyOnWriteArrayList<>();
        private final Consumer<T> listener;

        Recorder(Class<T> type) {
            listener = seen::add;
            NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.NORMAL, false, type, listener);
        }

        @Override public void close() { NeoForge.EVENT_BUS.unregister(listener); }
    }

    // ---- personal quests ----

    @GameTest(template = ARENA)
    public static void aPersonalQuestRunsStageByStageAndPays(GameTestHelper h) {
        ResourceLocation id = put("hunt", """
                { "title": "Hunt", "stages": [
                  { "objectives": [ { "type": "kill", "entity": "minecraft:zombie", "count": 2 }, { "type": "flag", "flag": "test:hunt_go" } ] },
                  { "objectives": [ { "type": "collect", "item": "minecraft:bone", "count": 3 } ] } ],
                  "rewards": { "xp": 7, "items": [ { "item": "minecraft:emerald", "count": 2 } ], "faction": [ { "id": "encounter:light_and_shadow", "points": 9 } ] } }""");
        FakePlayer p = player(h, "Hunter", 2.5, 2.5);
        try (Recorder<QuestEvent.Accepted> acc = new Recorder<>(QuestEvent.Accepted.class); Recorder<QuestEvent.Progress> prog = new Recorder<>(QuestEvent.Progress.class);
             Recorder<QuestEvent.StageCompleted> st = new Recorder<>(QuestEvent.StageCompleted.class); Recorder<QuestEvent.Completed> done = new Recorder<>(QuestEvent.Completed.class)) {
            h.assertTrue(Quests.accept(p, id, true) == null, "a personal quest needs nothing");
            h.assertTrue(Quests.accept(p, id, true) != null, "not twice");
            kill(h, EntityType.ZOMBIE, p);
            kill(h, EntityType.PIG, p);
            h.assertTrue(progress(p, id).count(0) == 1, "one zombie (the pig does not count), got " + progress(p, id).counts());
            kill(h, EntityType.ZOMBIE, p);
            h.assertTrue(progress(p, id).stage() == 0, "the flag is still missing: same stage");
            Quests.setDataForTest(p, Quests.data(p).withFlag("test:hunt_go"));
            QuestTriggers.recheck(p);
            h.assertTrue(progress(p, id).stage() == 1, "both done: stage 2, got " + progress(p, id));
            p.getInventory().add(new ItemStack(Items.BONE, 2));
            QuestTriggers.recheck(p);
            h.assertTrue(progress(p, id).count(0) == 2, "2 bones carried, got " + progress(p, id).counts());
            int xpBefore = p.totalExperience, lightBefore = Factions.points(p, LIGHT);
            p.getInventory().add(new ItemStack(Items.BONE, 1));
            QuestTriggers.recheck(p);
            h.assertTrue(progress(p, id) == null && Quests.data(p).book().everDone(id.toString()), "3 bones: complete");
            h.assertTrue(p.getInventory().countItem(Items.BONE) == 3, "collect counts, it does not take (D112)");
            h.assertTrue(p.getInventory().countItem(Items.EMERALD) == 2, "2 emeralds");
            h.assertTrue(p.totalExperience - xpBefore == 7, "7 xp, got " + (p.totalExperience - xpBefore));
            h.assertTrue(Factions.points(p, LIGHT) - lightBefore == 9, "+9 Light and Shadow");
            long a = acc.seen.stream().filter(e -> e.getQuest().equals(id)).count(), pr = prog.seen.stream().filter(e -> e.getQuest().equals(id)).count(),
                    sc = st.seen.stream().filter(e -> e.getQuest().equals(id)).count(), c = done.seen.stream().filter(e -> e.getQuest().equals(id) && e.getParty() == null).count();
            h.assertTrue(a == 1 && pr >= 5 && sc == 2 && c == 1, "events: accepted " + a + ", progress " + pr + ", stages " + sc + ", completed " + c);
            h.assertTrue(Quests.accept(p, id, true) != null, "not repeatable");
            h.succeed();
        } finally {
            cleanup(h, null, List.of(id), p);
        }
    }

    @GameTest(template = ARENA)
    public static void prerequisitesAndCooldownsHold(GameTestHelper h) {
        ResourceLocation first = put("pre_first", "{ \"title\": \"First\", \"stages\": [ { \"objectives\": [ { \"type\": \"flag\", \"flag\": \"test:pre\" } ] } ] }");
        ResourceLocation second = put("pre_second", "{ \"title\": \"Second\", \"repeatable\": 3600, \"requires\": { \"quests\": [ \"encounter:test/pre_first\" ],"
                + " \"faction\": [ { \"id\": \"encounter:light_and_shadow\", \"min\": 5 } ] }, \"stages\": [ { \"objectives\": [ { \"type\": \"flag\", \"flag\": \"test:pre\" } ] } ] }");
        ResourceLocation leveled = put("pre_level", "{ \"title\": \"Lv\", \"requires\": { \"party_level\": 99 }, \"stages\": [ { \"objectives\": [ { \"type\": \"flag\", \"flag\": \"a:b\" } ] } ] }");
        FakePlayer p = player(h, "Pre", 2.5, 2.5);
        try {
            String why = Quests.accept(p, second, true);
            h.assertTrue(why != null && why.contains("First"), "needs First, said " + why);
            Quests.forceComplete(p, first);
            Factions.set(p, LIGHT, 0);
            why = Quests.accept(p, second, true);
            h.assertTrue(why != null && why.contains("standing"), "needs 5 Light and Shadow, said " + why);
            Factions.set(p, LIGHT, 5);
            h.assertTrue(Quests.accept(p, second, true) == null, "now it can be taken");
            Quests.setDataForTest(p, Quests.data(p).withFlag("test:pre"));
            QuestTriggers.recheck(p);
            h.assertTrue(Quests.data(p).book().everDone(second.toString()), "done by the flag");
            why = Quests.accept(p, second, true);
            h.assertTrue(why != null && why.contains("again in"), "an hour's cooldown, said " + why);
            why = Quests.accept(p, leveled, true);
            h.assertTrue(why != null && why.contains("party of level 99"), "party level, said " + why);
            h.succeed();
        } finally {
            cleanup(h, null, List.of(first, second, leveled), p);
        }
    }

    // ---- party quests: the Hollow King chain from the mod's own files (D126) ----

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void aPartyRunsTheHollowKingChainTogether(GameTestHelper h) {
        ResourceLocation court = Encounter.id("hollow_king/court"), audience = Encounter.id("hollow_king/audience"), shard = Encounter.id("hollow_king/shard");
        h.assertTrue(QuestRegistry.get(court).isPresent() && QuestRegistry.get(shard).isPresent(), "the chain is loaded from data/encounter/encounter/quest");
        FakePlayer a = player(h, "KingA", 2.5, 2.5), b = player(h, "KingB", 6.5, 6.5);
        h.assertTrue(Quests.accept(a, court, true).contains("party"), "alone: a party quest needs a party (D114)");
        UUID pid = party(h, a, b);
        BossEntity king = null;
        try (Recorder<PartyXpEvent> xp = new Recorder<>(PartyXpEvent.class)) {
            h.assertTrue(Quests.accept(b, audience, true) != null, "the audience needs the court first");
            h.assertTrue(Quests.accept(a, court, true) == null, "a member accepts for the party");
            h.assertTrue(Quests.accept(b, court, true) != null, "the party already has it");
            h.assertTrue(QuestLines.log(b).stream().anyMatch(l -> l.id().equals(court.toString()) && l.party() && !l.canAbandon()), "b sees it in the log, without Abandon");
            h.assertTrue(QuestLines.log(a).stream().anyMatch(l -> l.id().equals(court.toString()) && l.canAbandon()), "the leader may abandon it");
            // stage 1: find the King (any member near the living King)
            king = EncounterEntities.BOSS.get().create(h.getLevel());
            Vec3 at = h.absoluteVec(new Vec3(4.5, 2, 4.5));
            king.moveTo(at.x, at.y, at.z, 0, 0);
            king.setDefinition(Encounter.id("hollow_king"), BossDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                    "{\"name\":\"K\",\"health\":100,\"loot\":{\"xp\":0},\"phases\":[{\"id\":\"a\"}]}")).getOrThrow(IllegalStateException::new));
            king.setNoAi(true);
            h.getLevel().addFreshEntity(king);
            QuestTriggers.recheck(b);
            h.assertTrue(partyBook(h, pid).active().get(court.toString()).stage() == 1, "b found the King: the party is on stage 2");
            // stage 2: 4 court knights, kills by either member add up
            kill(h, EntityType.WITHER_SKELETON, a);
            kill(h, EntityType.WITHER_SKELETON, b);
            kill(h, EntityType.WITHER_SKELETON, b);
            h.assertTrue(partyBook(h, pid).active().get(court.toString()).count(0) == 3, "3 of 4");
            int lightA = Factions.points(a, LIGHT), lightB = Factions.points(b, LIGHT);
            kill(h, EntityType.WITHER_SKELETON, a);
            h.assertTrue(partyBook(h, pid).everDone(court.toString()), "the court is done for the party");
            h.assertTrue(Factions.points(a, LIGHT) - lightA == 30 && Factions.points(b, LIGHT) - lightB == 30, "30 Light and Shadow each");
            h.assertTrue(xp.seen.stream().filter(e -> e.getParty().equals(pid) && e.getReason().equals("quest")).mapToLong(PartyXpEvent::getAmount).sum() == 50,
                    "50 party XP, once");
            // the audience: one defeat, both took part, counted once for the party (D127)
            h.assertTrue(Quests.accept(b, audience, true) == null, "now b can take the audience");
            NeoForge.EVENT_BUS.post(new BossFightEvent.Defeated(king, Set.of(a.getUUID(), b.getUUID())));
            h.assertTrue(partyBook(h, pid).everDone(audience.toString()), "the King fell: the audience is done");
            // the shard: delivered at a board by a; partial turn-in never happens with count 1, so check "nothing to give" too
            h.assertTrue(Quests.accept(a, shard, true) == null, "the shard quest");
            h.assertTrue(QuestTriggers.deliver(b, shard).startsWith("You have nothing"), "b carries no shard");
            a.getInventory().add(new ItemStack(EncounterItems.CROWN_SHARD.get(), 2));
            String said = QuestTriggers.deliver(a, shard);
            h.assertTrue(said.startsWith("Handed over 1 item"), "one shard taken, said " + said);
            h.assertTrue(a.getInventory().countItem(EncounterItems.CROWN_SHARD.get()) == 1, "only what was needed is taken");
            h.assertTrue(partyBook(h, pid).everDone(shard.toString()), "the chain is complete");
            h.assertTrue(a.getInventory().countItem(Items.GOLDEN_APPLE) == 1 && b.getInventory().countItem(Items.GOLDEN_APPLE) == 1, "a golden apple each");
            h.assertTrue(Factions.points(a, LIGHT) - lightA == 80, "30 + 50 Light and Shadow in all");
            h.succeed();
        } finally {
            if (king != null) king.discard();
            cleanup(h, pid, List.of(), a, b);
        }
    }

    @GameTest(template = ARENA)
    public static void anOfflineMemberIsPaidAtLogin(GameTestHelper h) {
        ResourceLocation id = put("owed", "{ \"title\": \"Owed\", \"party\": true, \"stages\": [ { \"objectives\": [ { \"type\": \"kill\", \"entity\": \"minecraft:zombie\" } ] } ],"
                + " \"rewards\": { \"items\": [ { \"item\": \"minecraft:diamond\" } ] } }");
        FakePlayer a = player(h, "OwedA", 2.5, 2.5), b = player(h, "OwedB", 6.5, 6.5);
        UUID pid = party(h, a, b);
        try {
            Quests.accept(a, id, true);
            Parties.removeTestPlayer(b);   // b goes offline
            kill(h, EntityType.ZOMBIE, a);
            h.assertTrue(a.getInventory().countItem(Items.DIAMOND) == 1, "a is paid at once");
            h.assertTrue(b.getInventory().countItem(Items.DIAMOND) == 0, "b is not online");
            Parties.addTestPlayer(b);
            Quests.payOwedForTest(b);
            h.assertTrue(b.getInventory().countItem(Items.DIAMOND) == 1, "b is paid at the next login (D115)");
            Quests.payOwedForTest(b);
            h.assertTrue(b.getInventory().countItem(Items.DIAMOND) == 1, "and only once");
            h.succeed();
        } finally {
            cleanup(h, pid, List.of(id), a, b);
        }
    }

    @GameTest(template = ARENA)
    public static void aPartyRangeKeepsAwayMembersFromTheRewards(GameTestHelper h) {
        ResourceLocation id = put("ranged", "{ \"title\": \"Ranged\", \"party\": true, \"party_range\": 16, \"stages\": [ { \"objectives\": ["
                + " { \"type\": \"collect\", \"item\": \"minecraft:flint\", \"count\": 2 }, { \"type\": \"kill\", \"entity\": \"minecraft:zombie\" } ] } ],"
                + " \"rewards\": { \"items\": [ { \"item\": \"minecraft:diamond\" } ] } }");
        FakePlayer a = player(h, "RangeA", 2.5, 2.5), b = player(h, "RangeB", 6.5, 6.5), c = player(h, "RangeC", 4.5, 4.5);
        UUID pid = party(h, a, b, c);
        try {
            Quests.accept(a, id, true);
            b.moveTo(b.getX() + 100, b.getY(), b.getZ());   // the AFK member, far off
            a.getInventory().add(new ItemStack(Items.FLINT, 1));
            b.getInventory().add(new ItemStack(Items.FLINT, 1));
            QuestTriggers.recheck(a);
            h.assertTrue(partyBook(h, pid).active().get(id.toString()).count(0) == 1, "only flint within 16 blocks of a counts, got "
                    + partyBook(h, pid).active().get(id.toString()).counts());
            c.getInventory().add(new ItemStack(Items.FLINT, 1));
            QuestTriggers.recheck(a);
            kill(h, EntityType.ZOMBIE, a);
            h.assertTrue(partyBook(h, pid).everDone(id.toString()), "a's and c's flint, a's kill: done");
            h.assertTrue(a.getInventory().countItem(Items.DIAMOND) == 1 && c.getInventory().countItem(Items.DIAMOND) == 1, "a and c, near, are paid");
            h.assertTrue(b.getInventory().countItem(Items.DIAMOND) == 0, "b, 100 blocks off, is not");
            h.assertTrue(PartyQuestData.get(h.getLevel().getServer()).takeOwed(b.getUUID()).isEmpty(), "and is not owed it");
            h.succeed();
        } finally {
            cleanup(h, pid, List.of(id), a, b, c);
        }
    }

    @GameTest(template = ARENA)
    public static void leavingThePartyLeavesItsQuests(GameTestHelper h) {
        ResourceLocation id = put("leave", "{ \"title\": \"Leave\", \"party\": true, \"stages\": [ { \"objectives\": [ { \"type\": \"kill\", \"entity\": \"minecraft:zombie\", \"count\": 5 } ] } ] }");
        FakePlayer a = player(h, "LeaveA", 2.5, 2.5), b = player(h, "LeaveB", 6.5, 6.5);
        UUID pid = party(h, a, b);
        try {
            Quests.accept(a, id, true);
            kill(h, EntityType.ZOMBIE, b);
            Parties.book(h.getLevel().getServer()).leave(b.getUUID());
            kill(h, EntityType.ZOMBIE, b);
            h.assertTrue(partyBook(h, pid).active().get(id.toString()).count(0) == 1, "after leaving, b's kills no longer count");
            h.assertTrue(QuestLines.log(b).isEmpty(), "and b no longer sees it");
            h.assertTrue(Quests.abandon(b, id) != null, "nor can abandon it");
            h.succeed();
        } finally {
            cleanup(h, pid, List.of(id), a, b);
        }
    }

    // ---- the board (D120, D123) ----

    @GameTest(template = ARENA)
    public static void theBoardChecksReachAndItsOwnList(GameTestHelper h) {
        ResourceLocation here = put("board_here", "{ \"title\": \"Here\", \"stages\": [ { \"objectives\": [ { \"type\": \"flag\", \"flag\": \"a:b\" } ] } ] }");
        ResourceLocation there = put("board_there", "{ \"title\": \"There\", \"boards\": [ \"test:tavern\" ], \"stages\": [ { \"objectives\": [ { \"type\": \"flag\", \"flag\": \"a:b\" } ] } ] }");
        BlockPos rel = new BlockPos(2, 2, 2), abs = h.absolutePos(rel);
        h.setBlock(rel, QuestBlocks.QUEST_BOARD.get());
        FakePlayer p = player(h, "Board", 2.5, 4.5);
        try {
            h.assertTrue(h.getLevel().getBlockEntity(abs) instanceof QuestBoardBlockEntity be && be.board().equals(QuestDef.DEFAULT_BOARD), "default board");
            h.assertTrue(QuestLines.board(p, QuestDef.DEFAULT_BOARD).stream().anyMatch(l -> l.id().equals(here.toString()) && l.state() == QuestLines.AVAILABLE), "listed");
            h.assertTrue(QuestLines.board(p, QuestDef.DEFAULT_BOARD).stream().noneMatch(l -> l.id().equals(there.toString())), "another board's quest is not");
            QuestNet.onAction(p, new QuestPayloads.Action(QuestPayloads.Action.ACCEPT, there.toString(), abs));
            h.assertTrue(progress(p, there) == null, "not on this board: refused");
            p.moveTo(abs.getX() + 20, abs.getY(), abs.getZ());
            QuestNet.onAction(p, new QuestPayloads.Action(QuestPayloads.Action.ACCEPT, here.toString(), abs));
            h.assertTrue(progress(p, here) == null, "20 blocks away: refused");
            p.moveTo(abs.getX() + 2.5, abs.getY(), abs.getZ() + 0.5);
            QuestNet.onAction(p, new QuestPayloads.Action(QuestPayloads.Action.ACCEPT, here.toString(), abs));
            h.assertTrue(progress(p, here) != null, "at the board: accepted");
            ((QuestBoardBlockEntity) h.getLevel().getBlockEntity(abs)).setBoard("test:tavern");
            QuestNet.onAction(p, new QuestPayloads.Action(QuestPayloads.Action.ACCEPT, there.toString(), abs));
            h.assertTrue(progress(p, there) != null, "the board now shows the tavern's quests");
            QuestNet.onAction(p, new QuestPayloads.Action(QuestPayloads.Action.ABANDON, here.toString(), BlockPos.ZERO));
            h.assertTrue(progress(p, here) == null, "abandoned from the log");
            CompoundTag saved = h.getLevel().getBlockEntity(abs).saveWithoutMetadata(h.getLevel().registryAccess());
            h.assertTrue(saved.getString("Board").equals("test:tavern"), "the board id is saved");
            h.succeed();
        } finally {
            cleanup(h, null, List.of(here, there), p);
        }
    }

    // ---- the tracker (D130, D131) ----

    @GameTest(template = ARENA)
    public static void acceptedQuestsAreTrackedAndTheTrackerShowsTheirObjectives(GameTestHelper h) {
        List<ResourceLocation> ids = new ArrayList<>();
        for (int i = 0; i < 4; i++)
            ids.add(put("track" + i, "{ \"title\": \"Track " + i + "\", \"stages\": [ { \"objectives\": [ { \"type\": \"kill\", \"entity\": \"minecraft:zombie\", \"count\": 2 } ] } ] }"));
        FakePlayer p = player(h, "Tracker", 2.5, 2.5);
        try {
            Quests.accept(p, ids.get(0), true);
            h.assertTrue(Quests.data(p).tracked().equals(List.of(ids.get(0).toString())), "an accepted quest is tracked at once");
            for (int i = 1; i < 4; i++) Quests.accept(p, ids.get(i), true);
            h.assertTrue(Quests.data(p).tracked().size() == PlayerQuests.MAX_TRACKED && !Quests.data(p).tracked().contains(ids.get(0).toString()),
                    "three at most, the oldest drops off: " + Quests.data(p).tracked());
            kill(h, EntityType.ZOMBIE, p);
            List<QuestLines.Line> hud = QuestLines.hud(p);
            h.assertTrue(hud.size() == 3 && hud.get(0).id().equals(ids.get(3).toString()), "newest first: " + hud.stream().map(QuestLines.Line::id).toList());
            h.assertTrue(hud.get(0).objectives().get(0).endsWith("1/2") && hud.get(0).description().isEmpty(), "counts shown, long texts left out: " + hud.get(0).objectives());
            QuestNet.onAction(p, new QuestPayloads.Action(QuestPayloads.Action.TRACK, ids.get(3).toString(), BlockPos.ZERO));
            h.assertTrue(!Quests.data(p).tracked().contains(ids.get(3).toString()), "Untrack from the log");
            QuestNet.onAction(p, new QuestPayloads.Action(QuestPayloads.Action.TRACK, ids.get(0).toString(), BlockPos.ZERO));
            h.assertTrue(Quests.data(p).tracked().contains(ids.get(0).toString()), "Track from the log");
            QuestNet.onAction(p, new QuestPayloads.Action(QuestPayloads.Action.TRACK, "encounter:test/nothing", BlockPos.ZERO));
            h.assertTrue(!Quests.data(p).tracked().contains("encounter:test/nothing"), "a quest the player does not have cannot be tracked");
            Quests.forceComplete(p, ids.get(0));
            h.assertTrue(QuestLines.hud(p).stream().noneMatch(l -> l.id().equals(ids.get(0).toString())), "a finished quest leaves the tracker");
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            buf.writeVarInt(PlayerQuests.MAX_TRACKED + 1);
            boolean refused = false;
            try {
                QuestPayloads.Hud.CODEC.decode(buf);
            } catch (RuntimeException e) {
                refused = true;
            }
            h.assertTrue(refused, "a Hud of more than 3 quests is refused");
            h.succeed();
        } finally {
            cleanup(h, null, ids, p);
        }
    }

    // ---- saving and limits (D124, D123) ----

    @GameTest(template = ARENA)
    public static void questsSaveAndAMissingFileKeepsProgress(GameTestHelper h) {
        ResourceLocation id = put("gone", "{ \"title\": \"Gone\", \"stages\": [ { \"objectives\": [ { \"type\": \"kill\", \"entity\": \"minecraft:zombie\", \"count\": 3 } ] } ] }");
        FakePlayer p = player(h, "Gone", 2.5, 2.5);
        try {
            Quests.accept(p, id, true);
            kill(h, EntityType.ZOMBIE, p);
            var tag = PlayerQuests.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, Quests.data(p)).getOrThrow();
            PlayerQuests back = PlayerQuests.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, tag).getOrThrow();
            h.assertTrue(back.equals(Quests.data(p)), "the player's quests survive saving");
            QuestRegistry.removeForTest(id);   // a /reload without the file
            kill(h, EntityType.ZOMBIE, p);
            h.assertTrue(progress(p, id).count(0) == 1, "kept, untouched, while the file is missing");
            h.assertTrue(QuestLines.log(p).stream().anyMatch(l -> l.id().equals(id.toString()) && l.state() == QuestLines.MISSING), "shown as missing");
            QuestRegistry.putForTest(id, quest("{ \"title\": \"Gone\", \"stages\": [ { \"objectives\": [ { \"type\": \"kill\", \"entity\": \"minecraft:zombie\", \"count\": 2 } ] } ] }"));
            kill(h, EntityType.ZOMBIE, p);
            h.assertTrue(Quests.data(p).book().everDone(id.toString()), "back with a smaller count: 2 of 2, done");
            PartyQuestData d = new PartyQuestData();
            UUID party = UUID.randomUUID(), member = UUID.randomUUID();
            d.put(party, QuestBook.EMPTY.with("x:y", new QuestProgress(1, List.of(4))));
            d.owe(member, "x:y");
            PartyQuestData loaded = PartyQuestData.load(d.save(new CompoundTag(), h.getLevel().registryAccess()), h.getLevel().registryAccess());
            h.assertTrue(loaded.book(party).active().get("x:y").count(0) == 4, "party books survive saving");
            h.assertTrue(loaded.takeOwed(member).equals(List.of("x:y")), "owed rewards survive saving");
            h.succeed();
        } finally {
            cleanup(h, null, List.of(id), p);
        }
    }

    @GameTest(template = ARENA)
    public static void questPayloadsHaveHardLimits(GameTestHelper h) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        buf.writeBoolean(true);
        buf.writeBoolean(false);
        buf.writeBlockPos(BlockPos.ZERO);
        buf.writeUtf("");
        buf.writeVarInt(QuestPayloads.MAX_LINES + 1);
        boolean refused = false;
        try {
            QuestPayloads.View.CODEC.decode(buf);
        } catch (RuntimeException e) {
            refused = true;
        }
        h.assertTrue(refused, "a view of more than " + QuestPayloads.MAX_LINES + " lines is refused");
        FriendlyByteBuf a = new FriendlyByteBuf(Unpooled.buffer());
        QuestPayloads.Action.CODEC.encode(a, new QuestPayloads.Action(1, "x".repeat(5000), BlockPos.ZERO));
        h.assertTrue(QuestPayloads.Action.CODEC.decode(a).quest().length() == QuestPayloads.ID_TEXT, "an action's text is cut to " + QuestPayloads.ID_TEXT);
        List<QuestLines.Line> lines = new ArrayList<>();
        for (int i = 0; i < 3; i++) lines.add(new QuestLines.Line("q" + i, "T" + i, i == 1, QuestLines.ACTIVE, "n", "d", "s", List.of("o 1/2"), List.of(false), "r", true, i == 2, i == 0));
        FriendlyByteBuf v = new FriendlyByteBuf(Unpooled.buffer());
        QuestPayloads.View.CODEC.encode(v, new QuestPayloads.View(true, true, new BlockPos(1, 2, 3), "a:b", lines));
        h.assertTrue(QuestPayloads.View.CODEC.decode(v).lines().equals(lines), "a view survives the wire");
        h.succeed();
    }
}
