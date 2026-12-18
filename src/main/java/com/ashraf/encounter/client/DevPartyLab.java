package com.ashraf.encounter.client;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.party.Parties;
import com.ashraf.encounter.party.PartyBook;
import com.ashraf.encounter.party.PartyData;
import com.ashraf.encounter.party.PartyPayloads;
import com.ashraf.encounter.party.PartyProgress;
import com.ashraf.encounter.party.PartySync;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import org.lwjgl.glfw.GLFW;

/**
 * DEV ONLY: the party screen lab ({@code -DencounterScenes=party}, part of {@code all}), run by {@link DevShots}. It opens the screen
 * with the key and with {@code /party}, clicks its buttons and types into its box through the screen's own input methods (the same
 * path as a player's mouse and keyboard), checks the server's state after each step, checks the layout (every widget inside the panel,
 * none overlapping) at GUI scale 3 (1280 x 720 auto) and 2, and saves {@code encounter_party_*.png}. Log lines: {@code [Party] RESULT}.
 */
final class DevPartyLab {
    private DevPartyLab() {}

    private static final UUID WANDERER = UUID.nameUUIDFromBytes("encounter-dev-wanderer".getBytes());
    private static final UUID SCOUT = UUID.nameUUIDFromBytes("encounter-dev-scout".getBytes());

    static int run(Minecraft mc, int t) {
        int s = t;
        DevShots.at(s, () -> {
            DevShots.unlook(mc);
            quietToasts(mc);
            DevShots.server(mc, (level, p) -> {
                DevShots.clearWorld(level);
                PartyBook book = Parties.book(level.getServer());
                if (book.partyOf(p.getUUID()) != null) book.leave(p.getUUID());
                // two offline members with names, so the member list and the Kick and Lead buttons have something to show
                level.getServer().getProfileCache().add(new GameProfile(WANDERER, "Wanderer"));
                level.getServer().getProfileCache().add(new GameProfile(SCOUT, "Scout"));
                for (UUID u : List.of(WANDERER, SCOUT)) if (book.partyOf(u) != null) book.leave(u);
                PartySync.push(level.getServer(), List.of(p.getUUID()));
            });
            Encounter.LOG.info("[Party] gui scale {} -> {}x{} scaled", mc.getWindow().getGuiScale(), mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
        });
        // 1. the key opens it
        DevShots.at(s + 10, () -> KeyMapping.click(ClientParty.KEY.getKey()));
        DevShots.at(s + 20, () -> result("the party key (" + ClientParty.KEY.getKey().getDisplayName().getString() + ") opens the screen", PartyScreen.isOpen(), ""));
        DevShots.at(s + 30, () -> { layout(mc, "no party"); DevShots.shot(mc, "party_none"); });
        // 2. Create
        DevShots.at(s + 35, () -> click(mc, "Create a party"));
        DevShots.at(s + 55, () -> DevShots.server(mc, (level, p) -> {
            PartyBook.Party party = Parties.book(level.getServer()).partyOf(p.getUUID());
            result("Create makes a party with me as leader", party != null && party.leader().equals(p.getUUID()), "");
            if (party == null) return;
            PartyBook book = Parties.book(level.getServer());
            for (UUID u : List.of(WANDERER, SCOUT)) {
                book.invite(p.getUUID(), u, System.currentTimeMillis());
                book.accept(u, System.currentTimeMillis());
            }
            PartyData.get(level.getServer()).setDirty();
            PartyProgress.grant(level.getServer(), party.id, 450, "dev");   // level 3 of the shipped progression: two perks lit
        }));
        DevShots.at(s + 75, () -> {
            PartyPayloads.Snapshot snap = ClientParty.snapshot();
            result("the screen's snapshot shows the party", snap.inParty() && snap.members().size() == 3 && snap.level() == 3 && snap.xp() == 450,
                    "members " + snap.members().size() + ", level " + snap.level() + ", xp " + snap.xp());
            layout(mc, "leader, 3 members");
            DevShots.shot(mc, "party_level3");
        });
        // 3. Rename by typing into the box
        DevShots.at(s + 80, () -> type(mc, "Night Watch"));
        DevShots.at(s + 83, () -> click(mc, "Rename"));
        DevShots.at(s + 100, () -> DevShots.server(mc, (level, p) -> {
            PartyBook.Party party = Parties.book(level.getServer()).partyOf(p.getUUID());
            result("Rename through the screen", party != null && party.name().equals("Night Watch"), party == null ? "no party" : "name '" + party.name() + "'");
        }));
        // 4. Friendly fire toggle
        DevShots.at(s + 105, () -> click(mc, "Friendly fire: off"));
        DevShots.at(s + 125, () -> DevShots.server(mc, (level, p) -> {
            PartyBook.Party party = Parties.book(level.getServer()).partyOf(p.getUUID());
            boolean label = screen(mc) != null && screen(mc).buttonLabelled("Friendly fire: on") != null;
            result("Friendly fire toggle", party != null && party.friendlyFire() && label, "server " + (party != null && party.friendlyFire()) + ", button relabelled " + label);
        }));
        DevShots.at(s + 128, () -> DevShots.shot(mc, "party_renamed_ff"));
        // 5. Kick the first other member (Wanderer)
        DevShots.at(s + 130, () -> clickNth(mc, "Kick", 0));
        DevShots.at(s + 150, () -> DevShots.server(mc, (level, p) -> {
            PartyBook.Party party = Parties.book(level.getServer()).partyOf(p.getUUID());
            result("Kick through the screen", party != null && party.size() == 2 && !party.members().contains(WANDERER), party == null ? "no party" : "size " + party.size());
        }));
        // 6. Invite someone who is not online: the server refuses and the screen shows why
        DevShots.at(s + 155, () -> { clearBox(mc); type(mc, "Nobody"); });
        DevShots.at(s + 158, () -> click(mc, "Invite"));
        DevShots.at(s + 175, () -> {
            PartyPayloads.Notice n = ClientParty.notice();
            result("a refused invite shows its reason on the screen", n != null && !n.ok() && n.text().contains("Nobody"), n == null ? "no notice" : n.text());
            DevShots.shot(mc, "party_invite_refused");
        });
        // 7. GUI scale 2 (640 x 360): the same screen, bigger panel space
        DevShots.at(s + 180, () -> { mc.options.guiScale().set(2); mc.resizeDisplay(); });
        DevShots.at(s + 190, () -> { layout(mc, "gui scale 2"); DevShots.shot(mc, "party_scale2"); });
        DevShots.at(s + 195, () -> { mc.options.guiScale().set(0); mc.resizeDisplay(); });
        // 8. Lead: Scout leads; my screen becomes a member's screen
        DevShots.at(s + 205, () -> clickNth(mc, "Lead", 0));
        DevShots.at(s + 225, () -> DevShots.server(mc, (level, p) -> {
            PartyBook.Party party = Parties.book(level.getServer()).partyOf(p.getUUID());
            boolean memberView = screen(mc) != null && screen(mc).buttonLabelled("Rename") == null && screen(mc).buttonsLabelled("Kick").isEmpty()
                    && screen(mc).buttonLabelled("Leave") != null;
            result("Lead hands over and the screen turns into a member's view", party != null && SCOUT.equals(party.leader()) && memberView,
                    "leader " + (party == null ? "none" : Parties.displayName(level.getServer(), party)) + ", member view " + memberView);
        }));
        DevShots.at(s + 228, () -> { layout(mc, "member view"); DevShots.shot(mc, "party_member_view"); });
        // 9. Leave
        DevShots.at(s + 232, () -> click(mc, "Leave"));
        DevShots.at(s + 250, () -> DevShots.server(mc, (level, p) -> {
            boolean gone = Parties.book(level.getServer()).partyOf(p.getUUID()) == null;
            result("Leave through the screen", gone && !ClientParty.snapshot().inParty(), "server " + gone + ", snapshot in party " + ClientParty.snapshot().inParty());
        }));
        DevShots.at(s + 253, () -> DevShots.shot(mc, "party_left"));
        // 10. the key closes it, /party opens it again
        DevShots.at(s + 256, () -> { if (screen(mc) != null) screen(mc).keyPressed(ClientParty.KEY.getKey().getValue(), 0, 0); });
        DevShots.at(s + 262, () -> {
            result("the party key closes the screen", !PartyScreen.isOpen(), "");
            mc.player.connection.sendCommand("party");
        });
        DevShots.at(s + 280, () -> result("/party opens the screen", PartyScreen.isOpen(), ""));
        DevShots.at(s + 284, () -> { if (screen(mc) != null) screen(mc).onClose(); });
        return s + 295;
    }

    /** The first-world movement tutorial toast sits over the screen's top right; a player sees it once, the screenshots should not. */
    static void quietToasts(Minecraft mc) {
        mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
        mc.getToasts().clear();
    }

    private static PartyScreen screen(Minecraft mc) {
        return mc.screen instanceof PartyScreen p ? p : null;
    }

    private static void result(String what, boolean pass, String detail) {
        Encounter.LOG.info("[Party] RESULT {} {}{}", what, pass ? "PASS" : "FAIL", detail.isEmpty() ? "" : " (" + detail + ")");
    }

    /** Clicks a button through the screen's mouse handler, as a player's click would. */
    static void click(Minecraft mc, String label) {
        PartyScreen ps = screen(mc);
        Button b = ps == null ? null : ps.buttonLabelled(label);
        press(ps, b, label);
    }

    private static void clickNth(Minecraft mc, String label, int n) {
        PartyScreen ps = screen(mc);
        List<Button> all = ps == null ? List.of() : ps.buttonsLabelled(label);
        press(ps, all.size() > n ? all.get(n) : null, label + " #" + n);
    }

    private static void press(PartyScreen ps, Button b, String what) {
        if (ps == null || b == null) {
            Encounter.LOG.info("[Party] cannot click '{}': {}", what, ps == null ? "screen not open" : "no such button");
            return;
        }
        double x = b.getX() + b.getWidth() / 2.0, y = b.getY() + b.getHeight() / 2.0;
        ps.mouseMoved(x, y);
        ps.mouseClicked(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ps.mouseReleased(x, y, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        Encounter.LOG.info("[Party] clicked '{}'", what);
    }

    /** Clicks into the name box and types, character by character, through the screen's keyboard handler. */
    static void type(Minecraft mc, String text) {
        PartyScreen ps = screen(mc);
        if (ps == null || ps.nameBox() == null) {
            Encounter.LOG.info("[Party] cannot type: no name box");
            return;
        }
        var box = ps.nameBox();
        ps.mouseClicked(box.getX() + 4, box.getY() + box.getHeight() / 2.0, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ps.mouseReleased(box.getX() + 4, box.getY() + box.getHeight() / 2.0, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        for (char ch : text.toCharArray()) ps.charTyped(ch, 0);
        Encounter.LOG.info("[Party] typed '{}' (box now '{}')", text, box.getValue());
    }

    private static void clearBox(Minecraft mc) {
        PartyScreen ps = screen(mc);
        if (ps != null && ps.nameBox() != null) ps.nameBox().setValue("");
    }

    /** Every widget inside the panel and the window, and no two widgets overlapping. */
    private static void layout(Minecraft mc, String state) {
        PartyScreen ps = screen(mc);
        if (ps == null) {
            result("layout (" + state + ")", false, "screen not open");
            return;
        }
        int[] panel = ps.panel();
        int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
        List<int[]> boxes = ps.widgetBoxes();
        StringBuilder bad = new StringBuilder();
        if (panel[0] < 0 || panel[1] < 0 || panel[0] + panel[2] > sw || panel[1] + panel[3] > sh) bad.append("panel outside the window; ");
        for (int[] b : boxes) {
            if (b[0] < panel[0] || b[1] < panel[1] || b[0] + b[2] > panel[0] + panel[2] || b[1] + b[3] > panel[1] + panel[3])
                bad.append("widget at ").append(b[0]).append(',').append(b[1]).append(" leaves the panel; ");
        }
        for (int i = 0; i < boxes.size(); i++) {
            for (int j = i + 1; j < boxes.size(); j++) {
                int[] a = boxes.get(i), b = boxes.get(j);
                if (a[0] < b[0] + b[2] && b[0] < a[0] + a[2] && a[1] < b[1] + b[3] && b[1] < a[1] + a[3])
                    bad.append("overlap ").append(a[0]).append(',').append(a[1]).append(" / ").append(b[0]).append(',').append(b[1]).append("; ");
            }
        }
        result("layout (" + state + ")", bad.isEmpty(), boxes.size() + " widgets, window " + sw + "x" + sh + ", panel " + panel[2] + "x" + panel[3]
                + (bad.isEmpty() ? "" : ": " + bad));
        for (var c : ps.children()) if (c instanceof AbstractWidget w) Encounter.LOG.info("[Party]   widget '{}' at {},{} {}x{}", w.getMessage().getString(), w.getX(), w.getY(), w.getWidth(), w.getHeight());
    }
}
