package com.ashraf.encounter.client;

import com.ashraf.encounter.party.PartyActions;
import com.ashraf.encounter.party.PartyBook;
import com.ashraf.encounter.party.PartyPayloads;
import com.ashraf.encounter.party.PartyText;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * The party screen (0.3, D13). Shows the server's last snapshot: name, level and XP bar, age, members (leader crown, online, health),
 * friendly fire and perks; every button only sends an intent ({@link ClientParty#send}). Built for the smallest normal GUI (426 x 240,
 * a 1280 x 720 window at GUI scale 3): one panel, members on the left, perks on the right, actions in the bottom row.
 */
public final class PartyScreen extends Screen {
    private static final int GOLD = 0xFFFFAA00, WHITE = 0xFFFFFFFF, GREY = 0xFF8A8A8A, DIM = 0xFF5A5A5A, GREEN = 0xFF55FF55, RED = 0xFFFF5555;
    private static final int ROW = 18, LINE = 10;

    private int x0, y0, w, h, bodyTop, bodyBottom, leftW, perkScroll;
    private String layoutKey = "";
    private boolean opened;
    private EditBox nameBox;
    private String keptText = "";
    private final List<MemberRow> rows = new ArrayList<>();

    /** One member line (its buttons are widgets; name and health are drawn from the newest snapshot). */
    private record MemberRow(UUID id, int y) {}

    public PartyScreen() {
        super(Component.literal("Party"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;   // the server keeps sending updates; single player must not freeze while it is open
    }

    @Override
    protected void init() {
        if (!opened) {
            opened = true;
            ClientParty.send(PartyActions.Kind.OPEN, "");
        }
        boolean refocus = nameBox != null && nameBox.isFocused();
        if (nameBox != null) keptText = nameBox.getValue();
        rows.clear();
        PartyPayloads.Snapshot s = ClientParty.snapshot();
        layoutKey = layoutKey(s);
        w = Math.min(width - 8, 420);
        h = Math.min(height - 8, 232);
        x0 = (width - w) / 2;
        y0 = (height - h) / 2;
        boolean narrow = w < 396;
        int bottomY = y0 + h - 22;
        int upperY = narrow ? bottomY - 20 : bottomY;   // on narrow screens the name box row moves up
        bodyTop = y0 + 38;
        bodyBottom = (narrow ? upperY : bottomY) - 23;   // room for a two-line notice
        leftW = (w - 18) * 52 / 100;
        boolean leader = s.inParty() && s.leader().equals(myId());

        // bottom rows: the name box with Invite and Rename on the left, the party buttons on the right
        if (!s.inParty() || leader) {
            nameBox = new EditBox(font, x0 + 6, upperY + 1, 96, 14, Component.literal("Player or party name"));
            nameBox.setMaxLength(PartyBook.MAX_NAME);
            nameBox.setHint(Component.literal("name...").withColor(GREY));
            nameBox.setValue(keptText);
            nameBox.setResponder(this::suggest);
            addRenderableWidget(nameBox);
            int x = x0 + 6 + 96 + 3;
            addRenderableWidget(button("Invite", x, upperY, 40, () -> ClientParty.send(PartyActions.Kind.INVITE, nameBox.getValue().strip()),
                    "Invite the player named in the box"));
            if (leader) addRenderableWidget(button("Rename", x + 43, upperY, 46, () -> ClientParty.send(PartyActions.Kind.RENAME, nameBox.getValue()),
                    "Name the party as typed in the box"));
        } else {
            nameBox = null;
        }
        if (s.inParty()) {
            int right = x0 + w - 6;
            List<Button> group = new ArrayList<>();
            if (leader) {
                group.add(button(s.friendlyFire() ? "Friendly fire: on" : "Friendly fire: off", 0, bottomY, 98,
                        () -> ClientParty.send(s.friendlyFire() ? PartyActions.Kind.FF_OFF : PartyActions.Kind.FF_ON, ""),
                        "Let party members hurt each other, or not"));
            }
            group.add(button("Leave", 0, bottomY, 40, () -> ClientParty.send(PartyActions.Kind.LEAVE, ""), "Leave the party"));
            if (leader) group.add(button("Disband", 0, bottomY, 48, () -> ClientParty.send(PartyActions.Kind.DISBAND, ""), "End the party for everyone"));
            int total = group.stream().mapToInt(AbstractWidget::getWidth).sum() + 3 * (group.size() - 1);
            int x = right - total;
            for (Button b : group) {
                b.setX(x);
                x += b.getWidth() + 3;
                addRenderableWidget(b);
            }
            // member rows: Kick and Lead for the leader
            int y = bodyTop + 12;
            int maxRows = Math.max(1, (bodyBottom - y) / ROW);
            for (int i = 0; i < s.members().size() && i < maxRows; i++) {
                PartyPayloads.Member m = s.members().get(i);
                rows.add(new MemberRow(m.id(), y));
                if (leader && !m.id().equals(s.leader())) {
                    int bx = x0 + 6 + leftW - 62;
                    String id = m.id().toString();
                    addRenderableWidget(button("Kick", bx, y + 1, 30, () -> ClientParty.send(PartyActions.Kind.KICK, id), "Remove " + m.name() + " from the party"));
                    addRenderableWidget(button("Lead", bx + 32, y + 1, 30, () -> ClientParty.send(PartyActions.Kind.PROMOTE, id), "Make " + m.name() + " the leader"));
                }
                y += ROW;
            }
        } else {
            int cx = x0 + w / 2;
            int y = bodyTop + 22;
            addRenderableWidget(button("Create a party", cx - 50, y, 100, () -> ClientParty.send(PartyActions.Kind.CREATE, ""), "Start a party with you as leader"));
            if (!s.inviter().isEmpty()) {
                addRenderableWidget(button("Accept", cx - 62, y + 58, 60, () -> ClientParty.send(PartyActions.Kind.ACCEPT, ""), "Join " + s.inviteParty()));
                addRenderableWidget(button("Decline", cx + 2, y + 58, 60, () -> ClientParty.send(PartyActions.Kind.DECLINE, ""), "Turn the invite down"));
            }
        }
        if (refocus && nameBox != null) setFocused(nameBox);
    }

    /** What decides which widgets exist. Health and XP change every second and must NOT rebuild (that would steal the name box's focus). */
    private String layoutKey(PartyPayloads.Snapshot s) {
        StringBuilder k = new StringBuilder().append(s.inParty()).append(s.leader()).append(s.friendlyFire()).append(s.inviter()).append(width).append('x').append(height);
        for (PartyPayloads.Member m : s.members()) k.append(m.id());
        return k.toString();
    }

    @Override
    protected void setInitialFocus() {
        // no initial focus: the name box should not swallow the party key that closes the screen
    }

    private Button button(String text, int x, int y, int width, Runnable action, String tip) {
        return Button.builder(Component.literal(text), b -> action.run()).bounds(x, y, width, 16).tooltip(Tooltip.create(Component.literal(tip))).build();
    }

    private UUID myId() {
        return minecraft != null && minecraft.player != null ? minecraft.player.getUUID() : PartyPayloads.Snapshot.NOBODY;
    }

    /** Grey completion text: the first online player whose name starts with what was typed and who is not in the party. Tab takes it. */
    private void suggest(String typed) {
        if (nameBox == null) return;
        String full = completion(typed);
        nameBox.setSuggestion(full == null || typed.isEmpty() ? null : full.substring(typed.length()));
    }

    private String completion(String typed) {
        if (typed.isEmpty() || minecraft == null || minecraft.getConnection() == null) return null;
        PartyPayloads.Snapshot s = ClientParty.snapshot();
        for (PlayerInfo info : minecraft.getConnection().getOnlinePlayers()) {
            String n = info.getProfile().getName();
            if (info.getProfile().getId().equals(myId()) || s.members().stream().anyMatch(m -> m.id().equals(info.getProfile().getId()))) continue;
            if (n.length() > typed.length() && n.toLowerCase(java.util.Locale.ROOT).startsWith(typed.toLowerCase(java.util.Locale.ROOT))) return typed + n.substring(typed.length());
        }
        return null;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (nameBox != null && nameBox.isFocused()) {
            if (key == GLFW.GLFW_KEY_TAB) {
                String full = completion(nameBox.getValue());
                if (full != null) {
                    nameBox.setValue(full);
                    nameBox.setSuggestion(null);
                }
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                ClientParty.send(PartyActions.Kind.INVITE, nameBox.getValue().strip());
                return true;
            }
        }
        if (ClientParty.KEY.matches(key, scan) && (nameBox == null || !nameBox.isFocused())) {
            onClose();   // the same key closes it again
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (mx > x0 + 6 + leftW) {
            perkScroll = Math.max(0, perkScroll - (int) Math.signum(dy));
            return true;
        }
        return super.mouseScrolled(mx, my, dx, dy);
    }

    @Override
    public void tick() {
        if (!layoutKey.equals(layoutKey(ClientParty.snapshot()))) rebuildWidgets();   // members, leader or friendly fire changed: other buttons
    }

    @Override
    public void removed() {
        ClientParty.send(PartyActions.Kind.CLOSE, "");
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);   // background, then widgets
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        g.fill(x0, y0, x0 + w, y0 + h, 0xE0101018);
        g.renderOutline(x0, y0, w, h, 0xFF505070);
        PartyPayloads.Snapshot s = ClientParty.snapshot();
        if (s.inParty()) drawParty(g, s, mx, my);
        else drawNoParty(g, s);
        PartyPayloads.Notice n = ClientParty.notice();
        if (n != null) {
            var lines = font.split(Component.literal(n.text()), w - 12);
            for (int i = 0; i < lines.size() && i < 2; i++) g.drawString(font, lines.get(i), x0 + 6, bodyBottom + 2 + i * 10, n.ok() ? GREEN : RED, false);
        }
    }

    private void drawParty(GuiGraphics g, PartyPayloads.Snapshot s, int mx, int my) {
        // header: name, level, age, XP bar
        String level = "Level " + s.level() + (s.maxLevel() > 0 ? " / " + s.maxLevel() : "");
        String age = "together for " + PartyText.age(s.ageMs());
        int ageW = font.width(age);
        int levelW = font.width(level);
        String name = font.plainSubstrByWidth(s.name(), w - 12 - ageW - levelW - 16);
        g.drawString(font, name, x0 + 6, y0 + 6, GOLD, false);
        g.drawString(font, level, x0 + 6 + font.width(name) + 8, y0 + 6, WHITE, false);
        g.drawString(font, age, x0 + w - 6 - ageW, y0 + 6, GREY, false);
        int barX = x0 + 6, barY = y0 + 18, barW = w - 12;
        g.fill(barX, barY, barX + barW, barY + 5, 0xFF2A2A2A);
        double frac = s.xpNextLevel() < 0 ? 1.0 : (double) (s.xp() - s.xpLevelStart()) / Math.max(1, s.xpNextLevel() - s.xpLevelStart());
        g.fill(barX, barY, barX + (int) Math.round(barW * Math.max(0, Math.min(1, frac))), barY + 5, 0xFF7CD13A);
        String xp = s.xpNextLevel() < 0 ? s.xp() + " XP (top level)" : s.xp() + " / " + s.xpNextLevel() + " XP to level " + (s.level() + 1);
        g.drawString(font, xp, x0 + 6, y0 + 26, GREY, false);
        boolean leader = s.leader().equals(myId());

        // members (a member sees friendly fire in the header; the leader has the button)
        int lx = x0 + 6;
        g.drawString(font, "Members " + s.members().size() + "/" + s.maxSize(), lx, bodyTop, WHITE, false);
        if (!leader) {
            String ff = "Friendly fire: " + (s.friendlyFire() ? "on" : "off");
            g.drawString(font, ff, lx + leftW - font.width(ff), bodyTop, s.friendlyFire() ? RED : GREY, false);
        }
        g.fill(lx, bodyTop + 9, lx + leftW, bodyTop + 10, 0xFF404050);
        int nameW = leftW - (leader ? 62 : 0) - 46;
        for (MemberRow r : rows) {
            PartyPayloads.Member m = s.members().stream().filter(x -> x.id().equals(r.id())).findFirst().orElse(null);
            if (m == null) continue;
            boolean isLeader = m.id().equals(s.leader());
            String label = font.plainSubstrByWidth(m.name(), nameW - 10);
            int ty = r.y() + 5;
            if (isLeader) g.drawString(font, "♛", lx, ty, GOLD, false);
            g.drawString(font, label, lx + 10, ty, !m.online() ? GREY : m.id().equals(myId()) ? 0xFF55FFFF : WHITE, false);
            int hx = lx + nameW;
            if (m.online()) {
                g.fill(hx, ty + 2, hx + 40, ty + 6, 0xFF3A1010);
                float f = m.maxHealth() <= 0 ? 0 : Math.max(0, Math.min(1, m.health() / m.maxHealth()));
                g.fill(hx, ty + 2, hx + Math.round(40 * f), ty + 6, 0xFFE03030);
                if (mx >= hx && mx < hx + 40 && my >= ty && my < ty + 9)
                    setTooltipForNextRenderPass(Component.literal(Math.round(m.health()) + " / " + Math.round(m.maxHealth()) + " health"));
            } else {
                g.drawString(font, "offline", hx, ty, DIM, false);
            }
        }
        if (s.members().size() > rows.size()) g.drawString(font, "+" + (s.members().size() - rows.size()) + " more", lx, bodyBottom - 9, GREY, false);

        // perks
        int px = x0 + 6 + leftW + 6, pw = x0 + w - 6 - px;
        g.drawString(font, "Perks", px, bodyTop, WHITE, false);
        g.fill(px, bodyTop + 9, px + pw, bodyTop + 10, 0xFF404050);
        int lines = Math.max(1, (bodyBottom - bodyTop - 12) / LINE);
        perkScroll = Math.max(0, Math.min(perkScroll, Math.max(0, s.perks().size() - lines)));
        if (s.perks().isEmpty()) g.drawString(font, "No perks on this server.", px, bodyTop + 13, GREY, false);
        int lvW = font.width("Lv" + Math.max(1, s.maxLevel())) + 5;
        for (int i = 0; i < lines && i + perkScroll < s.perks().size(); i++) {
            PartyPayloads.PerkLine p = s.perks().get(i + perkScroll);
            int ty = bodyTop + 13 + i * LINE;
            int colour = p.unlocked() ? GREEN : DIM;
            g.drawString(font, "Lv" + p.level(), px, ty, p.unlocked() ? WHITE : DIM, false);
            String text = font.plainSubstrByWidth(p.text(), pw - lvW);
            g.drawString(font, text, px + lvW, ty, colour, false);
            if (!text.equals(p.text()) && mx >= px && mx < px + pw && my >= ty && my < ty + LINE)
                setTooltipForNextRenderPass(Component.literal(p.text()));
        }
        if (s.perks().size() > lines) g.drawString(font, "scroll for more", px + pw - font.width("scroll for more"), bodyTop, DIM, false);
    }

    private void drawNoParty(GuiGraphics g, PartyPayloads.Snapshot s) {
        int cx = x0 + w / 2;
        g.drawCenteredString(font, "Party", cx, y0 + 6, GOLD);
        g.drawCenteredString(font, "You are not in a party.", cx, bodyTop + 6, WHITE);
        g.drawCenteredString(font, "Create one, or type a name below and press Invite.", cx, bodyTop + 44, GREY);
        if (!s.inviter().isEmpty()) {
            String line = font.plainSubstrByWidth(s.inviter() + " invites you to " + s.inviteParty() + ".", w - 12);
            g.drawCenteredString(font, line, cx, bodyTop + 66, 0xFFFFFF55);
        }
    }

    // ---- for the dev harness (DevPartyLab): the real widgets, so it clicks exactly what a player clicks ----

    /** The button with this label, or null. */
    Button buttonLabelled(String label) {
        for (var c : children()) if (c instanceof Button b && b.getMessage().getString().equals(label)) return b;
        return null;
    }

    /** Every Kick (or Lead) button, top to bottom. */
    List<Button> buttonsLabelled(String label) {
        List<Button> out = new ArrayList<>();
        for (var c : children()) if (c instanceof Button b && b.getMessage().getString().equals(label)) out.add(b);
        return out;
    }

    EditBox nameBox() { return nameBox; }

    /** Panel bounds: x, y, width, height. */
    int[] panel() { return new int[]{x0, y0, w, h}; }

    /** Every widget box (x, y, w, h), for the overlap check. */
    List<int[]> widgetBoxes() {
        List<int[]> out = new ArrayList<>();
        for (var c : children()) if (c instanceof AbstractWidget a) out.add(new int[]{a.getX(), a.getY(), a.getWidth(), a.getHeight()});
        return out;
    }

    static boolean isOpen() {
        return Minecraft.getInstance().screen instanceof PartyScreen;
    }
}
