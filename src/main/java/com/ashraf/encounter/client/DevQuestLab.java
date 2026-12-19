package com.ashraf.encounter.client;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.BossEntity;
import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.core.EncounterEntities;
import com.ashraf.encounter.core.EncounterItems;
import com.ashraf.encounter.party.Parties;
import com.ashraf.encounter.party.PartyBook;
import com.ashraf.encounter.quest.PartyQuestData;
import com.ashraf.encounter.quest.PlayerQuests;
import com.ashraf.encounter.quest.QuestBlocks;
import com.ashraf.encounter.quest.QuestBoardBlock;
import com.ashraf.encounter.quest.QuestBook;
import com.ashraf.encounter.quest.QuestLines;
import com.ashraf.encounter.quest.QuestPayloads;
import com.ashraf.encounter.quest.Quests;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * DEV ONLY: the quest lab ({@code -DencounterScenes=quests}, part of {@code all}), run by {@link DevShots}. A real player in a party
 * runs the Hollow King chain from the shipped files: opens the log with its key, uses a quest board (the client's own block-use
 * path), accepts through the screen's buttons, finds the real King, kills real wither skeletons, kills the King for his Crown Shard,
 * and turns it in at the board. Checks the server's books after each step, the screen layout at GUI scale 3 and 2, and saves
 * {@code encounter_quest_*.png}. Log lines: {@code [Quests] RESULT}.
 */
final class DevQuestLab {
    private DevQuestLab() {}

    private static final UUID SQUIRE = UUID.nameUUIDFromBytes("encounter-dev-squire".getBytes());
    private static final ResourceLocation KING = Encounter.id("hollow_king");
    private static final String COURT = "encounter:hollow_king/court", AUDIENCE = "encounter:hollow_king/audience", SHARD = "encounter:hollow_king/shard";
    private static volatile BlockPos board = BlockPos.ZERO;
    private static volatile int king = -1;

    static int run(Minecraft mc, int t) {
        int s = t;
        DevShots.at(s, () -> {
            DevShots.unlook(mc);
            DevPartyLab.quietToasts(mc);
            DevShots.server(mc, (level, p) -> {
                DevShots.clearWorld(level);
                int g = level.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
                p.teleportTo(level, 0.5, g, 0.5, 180f, 15f);   // facing north, at the board
                board = new BlockPos(0, g, -2);
                level.setBlockAndUpdate(board, QuestBlocks.QUEST_BOARD.get().defaultBlockState().setValue(QuestBoardBlock.FACING, Direction.SOUTH));
                // a fresh start: no quests, a party with one (offline) squire, so the chain's party quests show
                Quests.setDataForTest(p, PlayerQuests.EMPTY);
                PartyBook book = Parties.book(level.getServer());
                if (book.partyOf(p.getUUID()) != null) {
                    PartyQuestData.get(level.getServer()).drop(book.partyOf(p.getUUID()).id);
                    book.leave(p.getUUID());
                }
                if (book.partyOf(SQUIRE) != null) book.leave(SQUIRE);
                level.getServer().getProfileCache().add(new GameProfile(SQUIRE, "Squire"));
                book.create(p.getUUID(), System.currentTimeMillis());
                book.invite(p.getUUID(), SQUIRE, System.currentTimeMillis());
                book.accept(SQUIRE, System.currentTimeMillis());
                p.getInventory().clearContent();
            });
        });
        DevShots.at(s + 6, () -> DevShots.shot(mc, "quest_board_block"));   // the block itself, 2 blocks ahead
        // 1. J opens the empty log, J closes it
        DevShots.at(s + 10, () -> KeyMapping.click(ClientQuests.KEY.getKey()));
        DevShots.at(s + 25, () -> {
            QuestScreen q = screen(mc);
            result("the quest log key (" + ClientQuests.KEY.getKey().getDisplayName().getString() + ") opens the log", q != null && !q.isBoard(), "");
            layout(mc, "empty log");
            DevShots.shot(mc, "quest_log_empty");
        });
        DevShots.at(s + 30, () -> { if (screen(mc) != null) screen(mc).keyPressed(ClientQuests.KEY.getKey().getValue(), 0, 0); });
        DevShots.at(s + 35, () -> result("the key closes the log again", screen(mc) == null, ""));
        // 2. using the board opens the board screen with the first quest of the chain
        DevShots.at(s + 40, () -> useBoard(mc));
        DevShots.at(s + 55, () -> {
            QuestScreen q = screen(mc);
            boolean listed = lineState(COURT) == QuestLines.AVAILABLE && lineState(AUDIENCE) < 0;
            result("using the board opens it, the court is offered and the audience not yet", q != null && q.isBoard() && listed,
                    "court " + lineState(COURT) + ", audience " + lineState(AUDIENCE));
            if (q != null) q.clickRow(COURT);
            layout(mc, "board");
            DevShots.shot(mc, "quest_board");
        });
        // 3. Accept
        DevShots.at(s + 60, () -> click(mc, "accept"));
        DevShots.at(s + 75, () -> DevShots.server(mc, (level, p) -> {
            QuestBook b = partyBook(level, p);
            result("Accept through the screen gives the party the court", b.isActive(COURT), "");
        }));
        DevShots.at(s + 78, () -> {
            result("the screen updates: the court is now active", lineState(COURT) == QuestLines.ACTIVE, "state " + lineState(COURT));
            DevShots.shot(mc, "quest_board_accepted");
            if (screen(mc) != null) screen(mc).onClose();
        });
        // 4. the King appears 20 blocks north: within 40 is "found" (checked once a second)
        DevShots.at(s + 85, () -> DevShots.server(mc, (level, p) -> {
            BossEntity b = EncounterEntities.BOSS.get().create(level);
            b.setDefinition(KING, DevBossTechLab.calm(BossRegistry.get(KING).orElseThrow()));
            b.moveTo(0.5, board.getY(), -20.5, 0f, 0f);
            b.setNoAi(true);
            level.addFreshEntity(b);
            king = b.getId();
        }));
        DevShots.at(s + 82, () -> {   // the HUD tracker (D130): the accepted quest is tracked at once
            List<String> rows = QuestTracker.rows();
            result("the tracker shows the accepted quest", QuestTracker.showing(mc) && !rows.isEmpty() && rows.get(0).startsWith("The Hollow Court"), "rows " + rows);
        });
        DevShots.at(s + 130, () -> DevShots.server(mc, (level, p) -> {
            var prog = partyBook(level, p).active().get(COURT);
            result("near the living King: the court moves to stage 2", prog != null && prog.stage() == 1, prog == null ? "not active" : "stage " + prog.stage());
        }));
        DevShots.at(s + 133, () -> {
            List<String> rows = QuestTracker.rows();
            result("the tracker follows the stage: the knights, 0/4", rows.stream().anyMatch(r -> r.contains("Slay court knights") && r.endsWith("0/4")), "rows " + rows);
            DevShots.shot(mc, "quest_tracker");
        });
        // 5. four real wither skeletons, killed by the player's attack
        for (int i = 0; i < 4; i++) {
            int k = i;
            DevShots.at(s + 135 + i * 5, () -> DevShots.server(mc, (level, p) -> {
                LivingEntity w = EntityType.WITHER_SKELETON.create(level);
                w.moveTo(2.5 + k, board.getY(), 0.5, 0f, 0f);
                level.addFreshEntity(w);
                w.hurt(level.damageSources().playerAttack(p), 10_000);
            }));
        }
        DevShots.at(s + 160, () -> DevShots.server(mc, (level, p) -> {
            QuestBook b = partyBook(level, p);
            result("4 court knights slain: the court is complete", b.everDone(COURT) && !b.isActive(COURT), "");
        }));
        // 6. the audience, from the board, then the real King killed by the player
        DevShots.at(s + 165, () -> useBoard(mc));
        DevShots.at(s + 180, () -> {
            QuestScreen q = screen(mc);
            result("the board now offers the audience", lineState(AUDIENCE) == QuestLines.AVAILABLE, "state " + lineState(AUDIENCE));
            if (q != null) q.clickRow(AUDIENCE);
        });
        DevShots.at(s + 185, () -> click(mc, "accept"));
        DevShots.at(s + 195, () -> { if (screen(mc) != null) screen(mc).onClose(); });
        for (int i = 0; i < 20; i++)
            DevShots.at(s + 200 + i * 5, () -> DevShots.server(mc, (level, p) -> {
                if (level.getEntity(king) instanceof BossEntity b && b.isAlive()) {
                    b.invulnerableTime = 0;
                    b.hurt(level.damageSources().playerAttack(p), 100_000);
                }
            }));
        DevShots.at(s + 320, () -> DevShots.server(mc, (level, p) -> {
            QuestBook b = partyBook(level, p);
            for (var item : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(48),
                    e -> e.getItem().is(EncounterItems.CROWN_SHARD.get()))) {   // per-player loot that fell instead of going straight in
                p.getInventory().add(item.getItem().copy());
                item.discard();
            }
            int shards = p.getInventory().countItem(EncounterItems.CROWN_SHARD.get());
            result("the King killed by the player: the audience is complete", b.everDone(AUDIENCE), "");
            result("the King's own loot gave a Crown Shard", shards >= 1, shards + " shards");
            if (shards == 0) p.getInventory().add(new net.minecraft.world.item.ItemStack(EncounterItems.CROWN_SHARD.get()));   // so step 7 still runs
            DevShots.clearWorld(level);
        }));
        // 7. the shard: accept and turn in at the board
        DevShots.at(s + 330, () -> useBoard(mc));
        DevShots.at(s + 345, () -> { if (screen(mc) != null) screen(mc).clickRow(SHARD); });
        DevShots.at(s + 350, () -> click(mc, "accept"));
        DevShots.at(s + 365, () -> {
            QuestScreen q = screen(mc);
            result("the shard quest offers Turn in", q != null && q.visibleButton("turn_in") != null, "");
            layout(mc, "board with Turn in");
            DevShots.shot(mc, "quest_board_turn_in");
            // the log at the same moment, at GUI scale 2 too
        });
        DevShots.at(s + 370, () -> click(mc, "turn_in"));
        DevShots.at(s + 385, () -> DevShots.server(mc, (level, p) -> {
            QuestBook b = partyBook(level, p);
            result("Turn in hands over the shard and completes the chain", b.everDone(SHARD)
                    && p.getInventory().countItem(Items.GOLDEN_APPLE) == 1, "apples " + p.getInventory().countItem(Items.GOLDEN_APPLE));
            QuestPayloads.Notice n = ClientQuests.notice();
            Encounter.LOG.info("[Quests] notice: {}", n == null ? "none" : n.text());
        }));
        DevShots.at(s + 390, () -> DevShots.shot(mc, "quest_board_done"));
        DevShots.at(s + 395, () -> { if (screen(mc) != null) screen(mc).onClose(); });
        // 8. a quest in the log, at GUI scale 3 and 2: start the court again by command (it is not repeatable, so force it)
        DevShots.at(s + 400, () -> DevShots.server(mc, (level, p) -> {
            PartyBook.Party party = Parties.book(level.getServer()).partyOf(p.getUUID());
            PartyQuestData d = PartyQuestData.get(level.getServer());
            d.put(party.id, d.book(party.id).reset(COURT));
            Quests.accept(p, ResourceLocation.parse(COURT), false);
        }));
        DevShots.at(s + 410, () -> KeyMapping.click(ClientQuests.KEY.getKey()));
        DevShots.at(s + 425, () -> {
            result("the log lists the active party quest", lineState(COURT) == QuestLines.ACTIVE && screen(mc) != null && screen(mc).visibleButton("abandon") != null, "");
            layout(mc, "log, one quest");
            DevShots.shot(mc, "quest_log");
        });
        DevShots.at(s + 430, () -> { mc.options.guiScale().set(2); mc.resizeDisplay(); });
        DevShots.at(s + 440, () -> { layout(mc, "log, gui scale 2"); DevShots.shot(mc, "quest_log_scale2"); });
        DevShots.at(s + 445, () -> { mc.options.guiScale().set(0); mc.resizeDisplay(); });
        DevShots.at(s + 447, () -> click(mc, "track"));   // the court is tracked (accepted again above): Untrack
        DevShots.at(s + 453, () -> result("Untrack in the log takes it off the tracker", QuestTracker.rows().isEmpty()
                && screen(mc) != null && screen(mc).visibleButton("track") != null
                && screen(mc).visibleButton("track").getMessage().getString().equals("Track"), "rows " + QuestTracker.rows()));
        DevShots.at(s + 455, () -> click(mc, "abandon"));
        DevShots.at(s + 470, () -> DevShots.server(mc, (level, p) -> {
            result("Abandon (as leader) drops the party quest", !partyBook(level, p).isActive(COURT), "");
        }));
        DevShots.at(s + 475, () -> { if (screen(mc) != null) screen(mc).onClose(); });
        DevShots.at(s + 480, () -> DevShots.server(mc, (level, p) -> {
            level.setBlockAndUpdate(board, Blocks.AIR.defaultBlockState());
            PartyBook book = Parties.book(level.getServer());
            if (book.partyOf(p.getUUID()) != null) book.disband(p.getUUID());
        }));
        return s + 490;
    }

    private static QuestBook partyBook(ServerLevel level, net.minecraft.server.level.ServerPlayer p) {
        PartyBook.Party party = Parties.book(level.getServer()).partyOf(p.getUUID());
        return party == null ? QuestBook.EMPTY : PartyQuestData.get(level.getServer()).book(party.id);
    }

    /** Right-clicks the board through the client's own block-use path, as a player would. */
    private static void useBoard(Minecraft mc) {
        if (mc.player == null || mc.gameMode == null) return;
        BlockPos b = board;
        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(b), Direction.SOUTH, b, false));
        Encounter.LOG.info("[Quests] used the board at {}", b);
    }

    /** The state of quest {@code id} in the client's last view, or -1 when it is not listed. */
    private static int lineState(String id) {
        QuestPayloads.View v = ClientQuests.view();
        if (v == null) return -1;
        for (QuestLines.Line l : v.lines()) if (l.id().equals(id)) return l.state();
        return -1;
    }

    private static QuestScreen screen(Minecraft mc) { return mc.screen instanceof QuestScreen q ? q : null; }

    private static void click(Minecraft mc, String which) {
        QuestScreen q = screen(mc);
        Button b = q == null ? null : q.visibleButton(which);
        if (b == null) {
            Encounter.LOG.info("[Quests] cannot click '{}': {}", which, q == null ? "screen not open" : "not shown");
            return;
        }
        double x = b.getX() + b.getWidth() / 2.0, y = b.getY() + b.getHeight() / 2.0;
        q.mouseMoved(x, y);
        q.mouseClicked(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        q.mouseReleased(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        Encounter.LOG.info("[Quests] clicked '{}' on {}", which, q.selected());
    }

    /** Every visible button inside the panel and the window, none overlapping. */
    private static void layout(Minecraft mc, String state) {
        QuestScreen q = screen(mc);
        if (q == null) {
            result("layout (" + state + ")", false, "screen not open");
            return;
        }
        int[] p = q.panel();
        int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
        List<Button> shown = new java.util.ArrayList<>();
        for (String w : List.of("accept", "turn_in", "abandon")) if (q.visibleButton(w) != null) shown.add(q.visibleButton(w));
        String bad = "";
        if (p[0] < 0 || p[1] < 0 || p[0] + p[2] > sw || p[1] + p[3] > sh) bad = "panel outside the window";
        for (Button b : shown) {
            if (b.getX() < p[0] || b.getY() < p[1] || b.getX() + b.getWidth() > p[0] + p[2] || b.getY() + b.getHeight() > p[1] + p[3])
                bad = "'" + b.getMessage().getString() + "' outside the panel";
            for (Button o : shown)
                if (o != b && b.getX() < o.getX() + o.getWidth() && o.getX() < b.getX() + b.getWidth() && b.getY() < o.getY() + o.getHeight() && o.getY() < b.getY() + b.getHeight())
                    bad = "'" + b.getMessage().getString() + "' overlaps '" + o.getMessage().getString() + "'";
        }
        result("layout (" + state + ", " + sw + "x" + sh + ")", bad.isEmpty(), bad);
    }

    private static void result(String what, boolean pass, String detail) {
        Encounter.LOG.info("[Quests] RESULT {} {}{}", what, pass ? "PASS" : "FAIL", detail.isEmpty() ? "" : " (" + detail + ")");
    }
}
