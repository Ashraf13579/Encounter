package com.ashraf.encounter.client;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.core.EncounterEntities;
import com.ashraf.encounter.faction.Factions;
import com.ashraf.encounter.party.Parties;
import com.ashraf.encounter.party.PartyBook;
import com.ashraf.encounter.quest.PartyQuestData;
import com.ashraf.encounter.quest.QuestBlocks;
import com.ashraf.encounter.quest.QuestBoardBlock;
import com.ashraf.encounter.quest.QuestBook;
import com.ashraf.encounter.quest.QuestLines;
import com.ashraf.encounter.quest.QuestPayloads;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * DEV ONLY: the two-player quest step of {@link DevMpPair} (0.8). Dev and Dev2 are one party; Dev accepts the Hollow Court at a real
 * quest board through the board screen; Dev2 opens the quest log with its own J key and checks, on its own client, that the party
 * quest is there; both stand near the King, both kill court knights, and both are paid. Results: {@code [MP] RESULT} lines (host and guest).
 */
final class DevMpQuest {
    private DevMpQuest() {}

    private static final String COURT = "encounter:hollow_king/court";
    private static final ResourceLocation LIGHT = Encounter.id("light_and_shadow");
    private static volatile BlockPos board = BlockPos.ZERO;
    private static volatile int king = -1, lightA, lightB;

    static int run(Minecraft mc, MinecraftServer server, int t) {
        int g = DevMpPair.groundY;
        DevMpPair.at(t, () -> DevMpPair.both(server, (a, b) -> {
            PartyBook book = Parties.book(server);
            if (book.partyOf(a.getUUID()) != null) book.leave(a.getUUID());
            if (book.partyOf(b.getUUID()) != null) book.leave(b.getUUID());
            book.create(a.getUUID(), System.currentTimeMillis());
            book.invite(a.getUUID(), b.getUUID(), System.currentTimeMillis());
            book.accept(b.getUUID(), System.currentTimeMillis());
            board = BlockPos.containing(a.getX(), g, a.getZ() - 2);
            a.serverLevel().setBlockAndUpdate(board, QuestBlocks.QUEST_BOARD.get().defaultBlockState().setValue(QuestBoardBlock.FACING, Direction.SOUTH));
            lightA = Factions.points(a, LIGHT);
            lightB = Factions.points(b, LIGHT);
        }));
        DevMpPair.at(t + 10, () -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(board), Direction.SOUTH, board, false)));
        DevMpPair.at(t + 25, () -> { if (mc.screen instanceof QuestScreen q) q.clickRow(COURT); });
        DevMpPair.at(t + 28, () -> {
            var acc = mc.screen instanceof QuestScreen q ? q.visibleButton("accept") : null;
            if (acc == null) return;
            double x = acc.getX() + acc.getWidth() / 2.0, y = acc.getY() + acc.getHeight() / 2.0;
            mc.screen.mouseClicked(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
            mc.screen.mouseReleased(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        });
        DevMpPair.at(t + 40, () -> DevMpPair.both(server, (a, b) -> {
            DevMpPair.result("Dev accepts the Hollow Court for the party at a real board", book(server, a).isActive(COURT), "");
            b.sendSystemMessage(Component.literal("[rig] questlog"));
        }));
        DevMpPair.at(t + 42, () -> DevMpPair.shot(mc, "host_quest_board"));
        DevMpPair.at(t + 44, () -> { if (mc.screen != null) mc.screen.onClose(); });
        DevMpPair.at(t + 50, () -> DevMpPair.both(server, (a, b) -> {   // the King, calm, in sight of both
            BossEntity k = EncounterEntities.BOSS.get().create(a.serverLevel());
            k.setDefinition(Encounter.id("hollow_king"), DevBossTechLab.calm(BossRegistry.get(Encounter.id("hollow_king")).orElseThrow()));
            k.moveTo(a.getX(), g, a.getZ() - 20, 0f, 0f);
            k.setNoAi(true);
            a.serverLevel().addFreshEntity(k);
            king = k.getId();
        }));
        DevMpPair.at(t + 95, () -> DevMpPair.both(server, (a, b) -> {
            var prog = book(server, a).active().get(COURT);
            DevMpPair.result("near the King: the party's court moves to stage 2", prog != null && prog.stage() == 1, prog == null ? "not active" : "stage " + prog.stage());
            for (int i = 0; i < 4; i++) knight(i % 2 == 0 ? a : b, i);   // two knights each
        }));
        DevMpPair.at(t + 110, () -> DevMpPair.both(server, (a, b) -> {
            DevMpPair.result("kills by both players add up: the court is complete", book(server, a).everDone(COURT), "");
            DevMpPair.result("both players get 30 Light and Shadow", Factions.points(a, LIGHT) - lightA == 30 && Factions.points(b, LIGHT) - lightB == 30,
                    "Dev +" + (Factions.points(a, LIGHT) - lightA) + ", Dev2 +" + (Factions.points(b, LIGHT) - lightB));
            if (a.serverLevel().getEntity(king) != null) a.serverLevel().getEntity(king).discard();
            a.serverLevel().setBlockAndUpdate(board, Blocks.AIR.defaultBlockState());
        }));
        return t + 120;
    }

    private static void knight(ServerPlayer by, int i) {
        LivingEntity w = EntityType.WITHER_SKELETON.create(by.serverLevel());
        w.moveTo(by.getX() + 2 + i, by.getY(), by.getZ(), 0f, 0f);
        by.serverLevel().addFreshEntity(w);
        w.hurt(by.damageSources().playerAttack(by), 10_000);
    }

    private static QuestBook book(MinecraftServer server, ServerPlayer p) {
        PartyBook.Party party = Parties.book(server).partyOf(p.getUUID());
        return party == null ? QuestBook.EMPTY : PartyQuestData.get(server).book(party.id);
    }

    /** Guest side: J opens the log on Dev2's own client; the party quest must be listed there. */
    static void guestLog(Minecraft mc) {
        KeyMapping.click(ClientQuests.KEY.getKey());
        DevMpPair.at(DevMpPair.clock + 20, () -> {
            QuestPayloads.View v = ClientQuests.view();
            boolean listed = v != null && !v.board() && v.lines().stream().anyMatch(l -> l.id().equals(COURT) && l.party() && l.state() == QuestLines.ACTIVE);
            DevMpPair.result("guest's own client: J opens the log and the party's court is in it", mc.screen instanceof QuestScreen && listed,
                    "screen " + (mc.screen == null ? "none" : mc.screen.getClass().getSimpleName()) + ", listed " + listed);
            DevMpPair.shot(mc, "guest_quest_log");
        });
        DevMpPair.at(DevMpPair.clock + 30, () -> { if (mc.screen != null) mc.screen.onClose(); });
    }
}
