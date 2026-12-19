package com.ashraf.encounter.client;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.dialogue.DialogueServer;
import com.ashraf.encounter.npc.NpcDef;
import com.ashraf.encounter.npc.Npcs;
import com.ashraf.encounter.npc.QuestGiverEntity;
import com.ashraf.encounter.party.Parties;
import com.ashraf.encounter.party.PartyBook;
import com.ashraf.encounter.quest.PartyQuestData;
import com.ashraf.encounter.quest.PlayerQuests;
import com.ashraf.encounter.quest.QuestBook;
import com.ashraf.encounter.quest.Quests;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import org.lwjgl.glfw.GLFW;

/**
 * DEV ONLY: the herald lab ({@code -DencounterScenes=herald}, part of {@code all}), run by {@link DevShots}. A real player in a party
 * talks to the shipped Hollow Herald through the client's own entity-use path, reads the pages, clicks the screen's choices to take
 * the court, then (the court and audience finished by the lab) takes the shard quest and hands a Crown Shard over in dialogue. Checks
 * the server after each step, the screen's layout at two GUI scales, Esc, and that walking away ends the talk. Saves
 * {@code encounter_herald_*.png}. Log lines: {@code [Herald] RESULT}.
 */
final class DevHeraldLab {
    private DevHeraldLab() {}

    private static final UUID SQUIRE = UUID.nameUUIDFromBytes("encounter-dev-squire".getBytes());
    private static final String COURT = "encounter:hollow_king/court", AUDIENCE = "encounter:hollow_king/audience", SHARD = "encounter:hollow_king/shard";
    private static volatile int herald = -1;

    static int run(Minecraft mc, int t) {
        int s = t;
        DevShots.at(s, () -> {
            DevShots.unlook(mc);
            DevPartyLab.quietToasts(mc);
            mc.getEntityRenderDispatcher().setRenderHitBoxes(false);
            DevShots.server(mc, (level, p) -> {
                DevShots.clearWorld(level);
                int g = level.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
                p.teleportTo(level, 0.5, g, 0.5, 180f, 5f);   // facing north, at the herald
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
                NpcDef d = Npcs.PRESETS.get("encounter:hollow_herald").orElse(null);
                result("the herald preset is loaded", d != null, "");
                if (d == null) return;
                QuestGiverEntity n = Npcs.QUEST_GIVER.get().create(level);
                n.moveTo(0.5, g, -2.5, 0f, 0f);   // facing south, at the player
                n.setYHeadRot(0f);
                n.apply("encounter:hollow_herald", d);
                level.addFreshEntity(n);
                herald = n.getId();
            });
        });
        DevShots.at(s + 12, () -> DevShots.shot(mc, "herald_npc"));
        DevShots.at(s + 14, () -> talk(mc));
        DevShots.at(s + 22, () -> {
            DialogueScreen d = screen(mc);
            result("using the herald opens his dialogue", d != null && d.current().speaker().equals("The Hollow Herald") && d.page() == 0
                    && d.nextButton() != null, d == null ? "no screen: " + mc.screen : "node " + d.current().node() + ", page " + d.page());
            DevShots.shot(mc, "herald_dialogue_page1");
        });
        DevShots.at(s + 24, () -> clickNext(mc));
        DevShots.at(s + 28, () -> {
            DialogueScreen d = screen(mc);
            result("Next shows the last page and its three choices", d != null && d.page() == 1 && d.choices().size() == 3
                    && d.current().pages().get(1).contains(mc.player.getGameProfile().getName()), d == null ? "no screen" : "page " + d.page() + ", " + d.choices().size() + " choices");
            layout(mc, "choices");
            DevShots.shot(mc, "herald_dialogue_choices");
            mc.options.guiScale().set(2);
            mc.resizeDisplay();
        });
        DevShots.at(s + 31, () -> layout(mc, "choices, GUI scale 2"));
        DevShots.at(s + 32, () -> { mc.options.guiScale().set(0); mc.resizeDisplay(); });
        DevShots.at(s + 34, () -> clickChoice(mc, "What must"));
        DevShots.at(s + 40, () -> result("the choice goes to the court offer", node(mc).equals("court_offer"), node(mc)));
        DevShots.at(s + 42, () -> clickChoice(mc, "We will do it"));
        DevShots.at(s + 50, () -> {
            result("accepting in dialogue: the accepted page", node(mc).equals("court_accepted"), node(mc));
            DevShots.server(mc, (level, p) -> result("the party has the court", partyBook(level, p).isActive(COURT), ""));
            DevShots.shot(mc, "herald_dialogue_accepted");
        });
        DevShots.at(s + 52, () -> clickChoice(mc, ""));   // a node without choices: Leave
        DevShots.at(s + 58, () -> {
            result("Leave closes the screen", mc.screen == null, "" + mc.screen);
            result("the tracker shows the court", QuestTracker.rows().stream().anyMatch(r -> r.startsWith("The Hollow Court")), "rows " + QuestTracker.rows());
            DevShots.server(mc, (level, p) -> {
                result("and the server's talk is over", DialogueServer.talk(p) == null, "");
                Quests.forceComplete(p, ResourceLocation.parse(COURT));
                Quests.forceComplete(p, ResourceLocation.parse(AUDIENCE));
                p.getInventory().add(new ItemStack(BuiltInRegistries.ITEM.get(Encounter.id("crown_shard"))));
            });
        });
        DevShots.at(s + 64, () -> talk(mc));
        DevShots.at(s + 72, () -> {
            result("after the King: he offers the shard quest", node(mc).equals("shard_offer"), node(mc));
            clickNext(mc);
        });
        DevShots.at(s + 76, () -> clickChoice(mc, "We will bring it"));
        DevShots.at(s + 82, () -> {
            result("carrying a shard already: the hand-over comes at once", node(mc).equals("shard_turn_in") || node(mc).equals("shard_accepted"), node(mc));
            if (screen(mc) != null) screen(mc).onClose();
        });
        DevShots.at(s + 86, () -> talk(mc));
        DevShots.at(s + 94, () -> {
            result("talking again while carrying the shard: hand it over", node(mc).equals("shard_turn_in"), node(mc));
            clickChoice(mc, "Hand over");
        });
        DevShots.at(s + 102, () -> {
            result("handed over: he is freed", node(mc).equals("freed"), node(mc));
            DevShots.server(mc, (level, p) -> {
                result("the chain is done, the flag set, the apple paid", partyBook(level, p).everDone(SHARD) && Quests.data(p).hasFlag("encounter:hollow_herald_freed")
                        && p.getInventory().countItem(Items.GOLDEN_APPLE) == 1, "apples " + p.getInventory().countItem(Items.GOLDEN_APPLE));
            });
            clickNext(mc);
        });
        DevShots.at(s + 106, () -> DevShots.shot(mc, "herald_dialogue_freed"));
        DevShots.at(s + 108, () -> {
            DialogueScreen d = screen(mc);
            if (d != null) d.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0);
        });
        DevShots.at(s + 114, () -> {
            result("Esc closes the talk", mc.screen == null, "" + mc.screen);
            DevShots.server(mc, (level, p) -> result("and ends it on the server", DialogueServer.talk(p) == null, ""));
        });
        DevShots.at(s + 116, () -> talk(mc));
        DevShots.at(s + 124, () -> {
            result("afterwards: a farewell", node(mc).equals("farewell"), node(mc));
            DevShots.server(mc, (level, p) -> p.teleportTo(level, 0.5, p.getY(), 14.5, 180f, 5f));   // walk away
        });
        DevShots.at(s + 140, () -> {
            result("walking away closes the screen", mc.screen == null, "" + mc.screen);
            DevShots.server(mc, (level, p) -> {
                result("and ends the talk on the server", DialogueServer.talk(p) == null, "");
                Entity n = level.getEntity(herald);
                if (n != null) n.discard();
                PartyBook book = Parties.book(level.getServer());
                if (book.partyOf(p.getUUID()) != null) book.disband(p.getUUID());
            });
            mc.getEntityRenderDispatcher().setRenderHitBoxes(true);
        });
        return s + 146;
    }

    /** Uses the herald through the client's own entity-use path, as a player's right click does. */
    private static void talk(Minecraft mc) {
        Entity n = mc.level == null ? null : mc.level.getEntity(herald);
        if (n == null || mc.gameMode == null) {
            Encounter.LOG.info("[Herald] cannot use the herald: {}", n == null ? "not on the client" : "no game mode");
            return;
        }
        mc.gameMode.interact(mc.player, n, InteractionHand.MAIN_HAND);
        Encounter.LOG.info("[Herald] used the herald");
    }

    private static DialogueScreen screen(Minecraft mc) { return mc.screen instanceof DialogueScreen d ? d : null; }

    private static String node(Minecraft mc) {
        DialogueScreen d = screen(mc);
        return d == null ? "no screen" : d.current().node();
    }

    private static void press(DialogueScreen d, Button b) {
        double x = b.getX() + b.getWidth() / 2.0, y = b.getY() + b.getHeight() / 2.0;
        d.mouseMoved(x, y);
        d.mouseClicked(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        d.mouseReleased(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }

    private static void clickNext(Minecraft mc) {
        DialogueScreen d = screen(mc);
        if (d != null && d.nextButton() != null) press(d, d.nextButton());
    }

    /** Clicks the choice button whose text (after "N. ") starts with {@code text}; "" clicks the first. */
    private static void clickChoice(Minecraft mc, String text) {
        DialogueScreen d = screen(mc);
        if (d == null) {
            Encounter.LOG.info("[Herald] cannot click '{}': no screen", text);
            return;
        }
        for (Button b : d.choices()) {
            String m = b.getMessage().getString();
            if (m.substring(m.indexOf(' ') + 1).startsWith(text)) {
                press(d, b);
                Encounter.LOG.info("[Herald] clicked '{}'", m);
                return;
            }
        }
        Encounter.LOG.info("[Herald] no choice '{}' among {}", text, d.choices().stream().map(b -> b.getMessage().getString()).toList());
    }

    /** The box inside the window, every button inside the box, none overlapping. */
    private static void layout(Minecraft mc, String state) {
        DialogueScreen d = screen(mc);
        if (d == null) {
            result("layout (" + state + ")", false, "screen not open");
            return;
        }
        int[] p = d.panel();
        int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
        List<Button> shown = new java.util.ArrayList<>(d.choices());
        if (d.nextButton() != null) shown.add(d.nextButton());
        String bad = "";
        if (p[0] < 0 || p[1] < 0 || p[0] + p[2] > sw || p[1] + p[3] > sh) bad = "box outside the window";
        for (Button b : shown) {
            if (b.getX() < p[0] || b.getY() < p[1] || b.getX() + b.getWidth() > p[0] + p[2] || b.getY() + b.getHeight() > p[1] + p[3])
                bad = "'" + b.getMessage().getString() + "' outside the box";
            for (Button o : shown)
                if (o != b && b.getX() < o.getX() + o.getWidth() && o.getX() < b.getX() + b.getWidth() && b.getY() < o.getY() + o.getHeight() && o.getY() < b.getY() + b.getHeight())
                    bad = "'" + b.getMessage().getString() + "' overlaps '" + o.getMessage().getString() + "'";
        }
        result("layout (" + state + ", " + sw + "x" + sh + ")", bad.isEmpty(), bad);
    }

    private static QuestBook partyBook(ServerLevel level, ServerPlayer p) {
        PartyBook.Party party = Parties.book(level.getServer()).partyOf(p.getUUID());
        return party == null ? QuestBook.EMPTY : PartyQuestData.get(level.getServer()).book(party.id);
    }

    private static void result(String what, boolean pass, String detail) {
        Encounter.LOG.info("[Herald] RESULT {} {}{}", what, pass ? "PASS" : "FAIL", detail.isEmpty() ? "" : " (" + detail + ")");
    }
}
