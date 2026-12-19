package com.ashraf.encounter.gametest;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.arena.Arenas;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossSpawners;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;
import com.ashraf.encounter.dialogue.DialogueDef;
import com.ashraf.encounter.dialogue.DialoguePayloads;
import com.ashraf.encounter.dialogue.DialogueServer;
import com.ashraf.encounter.npc.NpcDef;
import com.ashraf.encounter.npc.Npcs;
import com.ashraf.encounter.npc.QuestGiverEntity;
import com.ashraf.encounter.party.PartyBook;
import com.ashraf.encounter.party.Parties;
import com.ashraf.encounter.quest.PartyQuestData;
import com.ashraf.encounter.quest.QuestDef;
import com.ashraf.encounter.quest.QuestRegistry;
import com.ashraf.encounter.quest.Quests;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 0.8 part 2 on a real test server: the quest giver and dialogue (D132 to D138). The shipped Hollow Herald walks a party through the
 * Hollow King chain; a test dialogue covers hidden choices, failed actions, flags, commands, stale choices, walking away, and the
 * talk objective.
 */
@GameTestHolder(Encounter.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DialogueGameTests {
    private static final String ARENA = "test_arena";
    private static final ResourceLocation COURT = Encounter.id("hollow_king/court"), AUDIENCE = Encounter.id("hollow_king/audience"),
            SHARD = Encounter.id("hollow_king/shard");

    private static FakePlayer player(GameTestHelper h, String name, double x, double z) {
        FakePlayer p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
        Vec3 at = h.absoluteVec(new Vec3(x, 2, z));
        p.moveTo(at.x, at.y, at.z);
        Parties.addTestPlayer(p);
        return p;
    }

    private static QuestGiverEntity npc(GameTestHelper h, String preset, NpcDef d) {
        QuestGiverEntity n = Npcs.QUEST_GIVER.get().create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(3, 2, 3));
        n.moveTo(at.x, at.y, at.z);
        n.apply(preset, d);
        h.getLevel().addFreshEntity(n);
        return n;
    }

    /** Picks the visible choice whose text starts with {@code text} on the player's current node. */
    private static void pick(GameTestHelper h, FakePlayer p, String text) {
        DialoguePayloads.View v = DialogueServer.lastView(p);
        h.assertTrue(v != null && !v.close(), "a dialogue is open for " + p.getName().getString());
        for (int i = 0; i < v.choices().size(); i++)
            if (v.choices().get(i).startsWith(text)) {
                DialogueServer.choose(p, new DialoguePayloads.Choose(v.npc(), v.node(), v.choiceIds().get(i)));
                return;
            }
        throw new net.minecraft.gametest.framework.GameTestAssertException("no choice '" + text + "' at node " + v.node() + ": " + v.choices());
    }

    private static String node(FakePlayer p) {
        DialoguePayloads.View v = DialogueServer.lastView(p);
        return v == null ? "none" : v.close() ? "closed" : v.node();
    }

    @GameTest(template = ARENA)
    public static void theHeraldGivesTheHollowKingChainToAParty(GameTestHelper h) {
        NpcDef herald = Npcs.PRESETS.get("encounter:hollow_herald").orElse(null);
        h.assertTrue(herald != null && Npcs.DIALOGUES.get(herald.dialogue()).isPresent(), "the shipped herald and his dialogue load");
        h.assertTrue(Npcs.problems().isEmpty(), "no dialogue or NPC file has a problem: " + Npcs.problems());
        QuestGiverEntity n = npc(h, "encounter:hollow_herald", herald);
        FakePlayer a = player(h, "HeraldA", 2.5, 2.5), b = player(h, "HeraldB", 4.5, 2.5), solo = player(h, "HeraldSolo", 3.5, 4.5);
        PartyBook book = Parties.book(h.getLevel().getServer());
        UUID party = book.create(a.getUUID(), System.currentTimeMillis()).party().id;
        book.invite(a.getUUID(), b.getUUID(), 0);
        book.accept(b.getUUID(), 0);
        try {
            DialogueServer.open(solo, n);
            h.assertTrue(node(solo).equals("no_party"), "alone: told to come back with a party, is " + node(solo));
            DialogueServer.open(a, n);
            h.assertTrue(node(a).equals("start") && DialogueServer.lastView(a).pages().get(1).contains("HeraldA"), "the greeting, with the name");
            h.assertTrue(DialogueServer.lastView(a).speaker().equals("The Hollow Herald"), "the speaker is the NPC's name");
            pick(h, a, "Who was");
            h.assertTrue(node(a).equals("lore") && DialogueServer.lastView(a).pages().size() == 3, "lore, three pages");
            pick(h, a, "What must");
            pick(h, a, "We will do it");
            h.assertTrue(node(a).equals("court_accepted"), "accepted, is " + node(a));
            h.assertTrue(PartyQuestData.get(h.getLevel().getServer()).book(party).isActive(COURT.toString()), "the court is the party's");
            h.assertTrue(Quests.data(b).tracked().contains(COURT.toString()), "and on the other member's tracker");
            DialogueServer.open(b, n);
            h.assertTrue(node(b).equals("court_wait"), "the other member hears where the party is: " + node(b));
            Quests.forceComplete(a, COURT);
            DialogueServer.open(a, n);
            h.assertTrue(node(a).equals("audience_offer"), "after the court: the audience, is " + node(a));
            pick(h, a, "We are ready");
            Quests.forceComplete(a, AUDIENCE);
            DialogueServer.open(b, n);
            h.assertTrue(node(b).equals("shard_offer"), "after the King: the shard, is " + node(b));
            pick(h, b, "We will bring it");
            DialogueServer.open(a, n);
            h.assertTrue(node(a).equals("shard_wait"), "no shard carried: wait, is " + node(a));
            a.getInventory().add(new ItemStack(BuiltInRegistries.ITEM.get(Encounter.id("crown_shard"))));
            DialogueServer.open(a, n);
            h.assertTrue(node(a).equals("shard_turn_in"), "carrying a shard: hand it over, is " + node(a));
            pick(h, a, "Hand over");
            h.assertTrue(node(a).equals("freed"), "handed over, is " + node(a));
            h.assertTrue(PartyQuestData.get(h.getLevel().getServer()).book(party).everDone(SHARD.toString()), "the chain is done");
            h.assertTrue(Quests.data(a).hasFlag("encounter:hollow_herald_freed"), "the flag is set");
            h.assertTrue(a.getInventory().countItem(Items.GOLDEN_APPLE) == 1 && b.getInventory().countItem(Items.GOLDEN_APPLE) == 1, "both are paid");
            DialogueServer.open(b, n);
            h.assertTrue(node(b).equals("farewell"), "afterwards, a farewell: " + node(b));
            h.succeed();
        } finally {
            if (book.byId(party) != null) book.disband(a.getUUID());
            PartyQuestData.get(h.getLevel().getServer()).drop(party);
            for (FakePlayer f : List.of(a, b, solo)) {
                DialogueServer.choose(f, new DialoguePayloads.Choose(0, "", DialoguePayloads.CLOSE));
                Parties.removeTestPlayer(f);
            }
            n.discard();
        }
    }

    /** D138: the throne hall places the herald by its door, once, however often it is placed, and facing as the hall is turned. */
    @GameTest(template = ARENA)
    public static void theThroneHallPlacesTheHeraldOnce(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos corner = h.absolutePos(new BlockPos(0, 100, 0)), turned = corner.offset(60, 0, 0);
        // C251: the halls reach past the test's own chunks; entities in chunks that are not entity-ticking are invisible to lookups,
        // so the test loads them itself (and releases only the chunks it forced, C208)
        List<net.minecraft.world.level.ChunkPos> forced = new java.util.ArrayList<>();
        for (int cx = (corner.getX() - 8) >> 4; cx <= (corner.getX() + 110) >> 4; cx++)
            for (int cz = (corner.getZ() - 8) >> 4; cz <= (corner.getZ() + 50) >> 4; cz++)
                if (!level.getForcedChunks().contains(net.minecraft.world.level.ChunkPos.asLong(cx, cz)) && level.setChunkForced(cx, cz, true))
                    forced.add(new net.minecraft.world.level.ChunkPos(cx, cz));
        h.runAfterDelay(5, () -> hallTwice(h, level, corner, turned, forced));
    }

    private static void hallTwice(GameTestHelper h, ServerLevel level, BlockPos corner, BlockPos turned, List<net.minecraft.world.level.ChunkPos> forced) {
        List<Arenas.Placed> all = new java.util.ArrayList<>();
        try {
            Arenas.Placed a = Arenas.place(level, Encounter.id("throne_hall"), corner, Rotation.NONE);
            all.add(a);
            h.assertTrue(a.npcs().size() == 1 && a.unknownNpcs().isEmpty(), "one herald placed: " + a.npcs() + " " + a.unknownNpcs());
            QuestGiverEntity n = a.npcs().get(0);
            h.assertTrue(n.preset().equals("encounter:hollow_herald") && n.ghost() && n.dialogue().equals("encounter:hollow_king/herald"), "it is the herald");
            h.assertTrue(n.blockPosition().equals(corner.offset(18, 1, 37)), "by the door: " + n.blockPosition().subtract(corner));
            h.assertTrue(Math.abs(n.getYRot()) < 1, "facing the door (south): " + n.getYRot());
            h.assertTrue(level.getBlockState(n.blockPosition()).isAir(), "its marker block is gone");
            Arenas.Placed b = Arenas.place(level, Encounter.id("throne_hall"), corner, Rotation.NONE);
            all.add(b);
            List<QuestGiverEntity> there = level.getEntitiesOfClass(QuestGiverEntity.class, AABB.of(a.box()).inflate(2));
            h.assertTrue(there.size() == 1 && b.npcs().size() == 1 && b.npcs().get(0) == n, "placing again keeps the one herald: " + there.size());
            Arenas.Placed c = Arenas.place(level, Encounter.id("throne_hall"), turned, Rotation.CLOCKWISE_90);
            all.add(c);
            float yaw = c.npcs().get(0).getYRot();
            h.assertTrue(Math.abs(yaw - 90f) < 1, "a turned hall turns its herald (west, 90): " + yaw);
            h.succeed();
        } finally {
            for (Arenas.Placed p : all) {
                for (BossSpawners.Spawner sp : p.bosses()) BossSpawners.get(level.getServer()).remove(sp);
                level.getEntitiesOfClass(BossEntity.class, AABB.of(p.box()).inflate(2)).forEach(Entity::discard);
                level.getEntitiesOfClass(QuestGiverEntity.class, AABB.of(p.box()).inflate(2)).forEach(Entity::discard);
            }
            for (net.minecraft.world.level.ChunkPos c : forced) level.setChunkForced(c.x, c.z, false);
        }
    }

    @GameTest(template = ARENA, timeoutTicks = 100)
    public static void choicesAreCheckedOnTheServer(GameTestHelper h) {
        ResourceLocation talkQ = Encounter.id("test/talk_q"), dlg = Encounter.id("test/dlg");
        String preset = "encounter:test_npc";
        QuestRegistry.putForTest(talkQ, QuestDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                { "title": "Ask about the lore", "stages": [ { "objectives": [ { "type": "talk", "npc": "encounter:test_npc", "node": "lore" } ] } ] }"""))
                .getOrThrow(IllegalStateException::new));
        DialogueDef d = Npcs.DIALOGUES.parse(JsonParser.parseString("""
                { "start": "start", "nodes": {
                  "start": { "pages": ["Hello."], "choices": [
                    { "text": "The secret", "if": { "flags": ["test:key"] }, "goto": "lore" },
                    { "text": "Hand it in", "actions": [ { "type": "turn_in", "quest": "encounter:test/talk_q" } ], "goto": "lore" },
                    { "text": "Give me the key", "actions": [ { "type": "set_flag", "flag": "test:key" } ], "goto": "start" } ] },
                  "lore": { "speaker": "Old voice", "pages": ["Long ago."], "choices": [
                    { "text": "Mark me", "actions": [ { "type": "command", "command": "tag @s add enc_dialogue_test" } ] } ] } } }"""));
        Npcs.DIALOGUES.putForTest(dlg, d);
        QuestGiverEntity n = npc(h, preset, new NpcDef("Tester", "villager", "", false, dlg.toString()));
        FakePlayer p = player(h, "Talker", 2.5, 2.5);
        Runnable cleanup = () -> {
            QuestRegistry.removeForTest(talkQ);
            Npcs.DIALOGUES.removeForTest(dlg);
            Parties.removeTestPlayer(p);
            n.discard();
        };
        try {
            Quests.accept(p, talkQ, false);
            DialogueServer.open(p, n);
            DialoguePayloads.View v = DialogueServer.lastView(p);
            h.assertTrue(v.choiceIds().equals(List.of(1, 2)), "the secret is hidden: " + v.choiceIds());
            DialogueServer.choose(p, new DialoguePayloads.Choose(n.getId(), "start", 0));
            h.assertTrue(node(p).equals("start"), "a hidden choice sent anyway is refused");
            DialogueServer.choose(p, new DialoguePayloads.Choose(n.getId(), "start", 1));
            h.assertTrue(node(p).equals("start") && !DialogueServer.lastView(p).notice().isEmpty(),
                    "a turn-in with nothing to hand stops the choice, with a reason: " + DialogueServer.lastView(p).notice());
            DialogueServer.choose(p, new DialoguePayloads.Choose(n.getId(), "start", 2));
            h.assertTrue(Quests.data(p).hasFlag("test:key") && DialogueServer.lastView(p).choiceIds().contains(0), "the flag is set and the secret shows");
            DialogueServer.choose(p, new DialoguePayloads.Choose(n.getId(), "start", 0));
            h.assertTrue(node(p).equals("lore") && DialogueServer.lastView(p).speaker().equals("Old voice"), "a node's own speaker");
            h.assertTrue(Quests.data(p).book().everDone(talkQ.toString()), "reaching the node finished the talk objective");
            DialogueServer.choose(p, new DialoguePayloads.Choose(n.getId(), "start", 2));
            h.assertTrue(node(p).equals("lore"), "a stale node is answered with where the talk really is");
            DialogueServer.choose(p, new DialoguePayloads.Choose(n.getId() + 1000, "lore", 0));
            h.assertTrue(node(p).equals("lore") && !p.getTags().contains("enc_dialogue_test"), "the wrong NPC is refused");
            DialogueServer.choose(p, new DialoguePayloads.Choose(n.getId(), "lore", 0));
            h.assertTrue(p.getTags().contains("enc_dialogue_test"), "the command ran at the player");
            h.assertTrue(node(p).equals("closed") && DialogueServer.talk(p) == null, "goto end closes the talk");
            // the NPC itself: cannot be hurt by a survival player, saves what it is
            n.hurt(h.getLevel().damageSources().playerAttack(p), 1000);
            h.assertTrue(n.isAlive() && n.getHealth() == n.getMaxHealth(), "the NPC cannot be hurt");
            CompoundTag tag = new CompoundTag();
            n.saveWithoutId(tag);
            QuestGiverEntity copy = Npcs.QUEST_GIVER.get().create(h.getLevel());
            copy.load(tag);
            h.assertTrue(copy.dialogue().equals(dlg.toString()) && copy.model().equals("villager") && copy.preset().equals(preset)
                    && copy.displayName().equals("Tester"), "the NPC saves its dialogue, model, preset and name");
            // payload limits
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            buf.writeBoolean(false);
            buf.writeVarInt(1);
            buf.writeUtf("n");
            buf.writeUtf("s");
            buf.writeUtf("node");
            buf.writeVarInt(DialogueDef.MAX_PAGES + 1);
            boolean refused = false;
            try {
                DialoguePayloads.View.CODEC.decode(buf);
            } catch (RuntimeException e) {
                refused = true;
            }
            h.assertTrue(refused, "a view with too many pages is refused");
            // walking away ends the talk (D136)
            DialogueServer.open(p, n);
            h.assertTrue(DialogueServer.talk(p) != null, "talking again");
            p.moveTo(p.getX() + 20, p.getY(), p.getZ());
            h.succeedWhen(() -> {
                h.assertTrue(DialogueServer.talk(p) == null && node(p).equals("closed"), "walking away closes the talk");
                cleanup.run();
            });
        } catch (RuntimeException e) {
            cleanup.run();
            throw e;
        }
    }
}
