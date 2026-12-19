package com.ashraf.encounter.client;

import com.ashraf.encounter.quest.QuestLines;
import com.ashraf.encounter.quest.QuestPayloads;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

/**
 * The quest board and the quest log (0.8, D120, D121): one screen, two modes. Quests on the left, the chosen one on the right with its
 * current stage, objectives and rewards; Accept and Turn in on a board, Abandon in the log. Built for the smallest normal GUI
 * (426 x 240). Everything shown is the server's last {@link QuestPayloads.View}; every button only sends an intent.
 */
public final class QuestScreen extends Screen {
    private static final int GOLD = 0xFFFFAA00, WHITE = 0xFFFFFFFF, GREY = 0xFF8A8A8A, DIM = 0xFF5A5A5A, GREEN = 0xFF55FF55, RED = 0xFFFF5555,
            AQUA = 0xFF55FFFF, YELLOW = 0xFFFFFF55;
    private static final int ROW = 14, LINE = 10;

    private final boolean board;
    private int x0, y0, w, h, listW, bodyTop, bodyBottom, scroll, seenVersion = -1;
    private String selected = "";
    private Button accept, turnIn, abandon, track;

    public QuestScreen(boolean board) {
        super(Component.translatable(board ? "screen.encounter.quest_board" : "screen.encounter.quest_log"));
        this.board = board;
    }

    public boolean isBoard() { return board; }

    // ---- for the dev lab (DevQuestLab): the same paths a player's clicks take ----

    /** The visible Accept, Turn in or Abandon button ({@code "accept"}, {@code "turn_in"}, {@code "abandon"}), else null. */
    Button visibleButton(String which) {
        Button b = switch (which) { case "accept" -> accept; case "turn_in" -> turnIn; case "track" -> track; default -> abandon; };
        return b != null && b.visible ? b : null;
    }

    /** Clicks the list row of quest {@code id} through the mouse handler; false if it is not on screen. */
    boolean clickRow(String id) {
        List<QuestLines.Line> ls = lines();
        for (int i = scroll; i < ls.size(); i++) {
            if (!ls.get(i).id().equals(id)) continue;
            double y = bodyTop + (i - scroll) * ROW + ROW / 2.0;
            if (y >= bodyBottom) return false;
            return mouseClicked(x0 + 6 + listW / 2.0, y, 0);
        }
        return false;
    }

    String selected() { return selected; }

    int[] panel() { return new int[]{x0, y0, w, h}; }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        w = Math.min(width - 8, 420);
        h = Math.min(height - 8, 232);
        x0 = (width - w) / 2;
        y0 = (height - h) / 2;
        listW = (w - 18) * 40 / 100;
        bodyTop = y0 + 24;
        bodyBottom = y0 + h - 26;
        int by = y0 + h - 22, right = x0 + w - 6;
        accept = addRenderableWidget(button("screen.encounter.quest.accept", right - 60, by, 60, "Take this quest", () -> act(QuestPayloads.Action.ACCEPT)));
        turnIn = addRenderableWidget(button("screen.encounter.quest.turn_in", right - 60 - 64, by, 60, "Hand over what this quest asks you to bring", () -> act(QuestPayloads.Action.DELIVER)));
        abandon = addRenderableWidget(button("screen.encounter.quest.abandon", right - 60, by, 60, "Give this quest up (a party quest: leader only)", () -> act(QuestPayloads.Action.ABANDON)));
        track = addRenderableWidget(button("screen.encounter.quest.track", right - 60 - 64, by, 60, "Show this quest on the screen while you play", () -> act(QuestPayloads.Action.TRACK)));
        updateButtons();
    }

    private Button button(String key, int x, int y, int width, String tip, Runnable r) {
        return Button.builder(Component.translatable(key), b -> r.run()).bounds(x, y, width, 16).tooltip(Tooltip.create(Component.literal(tip))).build();
    }

    private void act(int kind) {
        QuestPayloads.View v = ClientQuests.view();
        if (v != null && !selected.isEmpty()) ClientQuests.send(kind, selected, v.pos());
    }

    private List<QuestLines.Line> lines() {
        QuestPayloads.View v = ClientQuests.view();
        return v == null || v.board() != board ? List.of() : v.lines();
    }

    private QuestLines.Line current() {
        for (QuestLines.Line l : lines()) if (l.id().equals(selected)) return l;
        return null;
    }

    private void updateButtons() {
        if (lines().stream().noneMatch(l -> l.id().equals(selected))) selected = lines().isEmpty() ? "" : lines().get(0).id();
        QuestLines.Line l = current();
        accept.visible = board && l != null && l.state() == QuestLines.AVAILABLE;
        turnIn.visible = board && l != null && l.canDeliver();
        if (!accept.visible) turnIn.setX(x0 + w - 6 - 60);
        else turnIn.setX(x0 + w - 6 - 60 - 64);
        abandon.visible = !board && l != null && l.canAbandon();   // a party quest: only its leader sees Abandon (the server checks too)
        track.visible = !board && l != null && l.state() == QuestLines.ACTIVE;
        if (track.visible) track.setMessage(Component.translatable(l.tracked() ? "screen.encounter.quest.untrack" : "screen.encounter.quest.track"));
        track.setX(abandon.visible ? x0 + w - 6 - 60 - 64 : x0 + w - 6 - 60);
    }

    @Override
    public void tick() {
        if (seenVersion != ClientQuests.version()) {
            seenVersion = ClientQuests.version();
            updateButtons();
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int lx = x0 + 6;
        if (mx >= lx && mx < lx + listW && my >= bodyTop && my < bodyBottom) {
            int i = scroll + (int) ((my - bodyTop) / ROW);
            List<QuestLines.Line> ls = lines();
            if (i >= 0 && i < ls.size()) {
                selected = ls.get(i).id();
                updateButtons();
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        int rows = Math.max(1, (bodyBottom - bodyTop) / ROW);
        scroll = Math.max(0, Math.min(Math.max(0, lines().size() - rows), scroll - (int) Math.signum(dy)));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (!board && ClientQuests.KEY.matches(key, scan)) {
            onClose();   // the log key closes the log again
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void removed() {
        ClientQuests.send(QuestPayloads.Action.CLOSE, "", null);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        g.fill(x0, y0, x0 + w, y0 + h, 0xE0101018);
        g.renderOutline(x0, y0, w, h, 0xFF404050);
        g.drawString(font, title, x0 + 8, y0 + 8, GOLD);
        QuestPayloads.View v = ClientQuests.view();
        if (board && v != null && !v.boardId().equals("encounter:default")) {
            String id = v.boardId();
            g.drawString(font, id, x0 + w - 8 - font.width(id), y0 + 8, DIM);
        }
        drawList(g, mx, my);
        drawDetails(g);
        QuestPayloads.Notice n = ClientQuests.notice();
        if (n != null) {
            int room = w - 12 - (accept.visible || abandon.visible ? 66 : 0) - (turnIn.visible || track.visible ? 64 : 0);
            List<FormattedCharSequence> parts = font.split(Component.literal(n.text()), Math.max(40, room));
            for (int i = 0; i < parts.size() && i < 2; i++) g.drawString(font, parts.get(i), x0 + 6, y0 + h - 22 + i * LINE, n.ok() ? GREEN : RED);
        }
    }

    private void drawList(GuiGraphics g, int mx, int my) {
        int lx = x0 + 6;
        g.fill(lx + listW + 2, bodyTop, lx + listW + 3, bodyBottom, 0xFF404050);
        List<QuestLines.Line> ls = lines();
        if (ls.isEmpty()) {
            String key = board ? "screen.encounter.quest.none_board" : "screen.encounter.quest.none_log";
            List<FormattedCharSequence> parts = font.split(Component.translatable(key), listW - 4);
            for (int i = 0; i < parts.size(); i++) g.drawString(font, parts.get(i), lx + 2, bodyTop + 4 + i * LINE, GREY);
            return;
        }
        int rows = Math.max(1, (bodyBottom - bodyTop) / ROW);
        for (int i = scroll; i < ls.size() && i < scroll + rows; i++) {
            QuestLines.Line l = ls.get(i);
            int y = bodyTop + (i - scroll) * ROW;
            boolean sel = l.id().equals(selected), hover = mx >= lx && mx < lx + listW && my >= y && my < y + ROW;
            if (sel) g.fill(lx, y, lx + listW, y + ROW - 1, 0xFF2A2A40);
            else if (hover) g.fill(lx, y, lx + listW, y + ROW - 1, 0xFF1E1E2C);
            int mark = switch (l.state()) {
                case QuestLines.ACTIVE -> YELLOW;
                case QuestLines.AVAILABLE -> GREEN;
                case QuestLines.MISSING -> RED;
                default -> DIM;
            };
            g.fill(lx + 2, y + 4, lx + 6, y + 8, mark);
            String t = font.plainSubstrByWidth(l.title(), listW - 14 - (l.party() ? 8 : 0));
            g.drawString(font, t, lx + 10, y + 3, l.state() == QuestLines.LATER ? GREY : WHITE);
            if (l.party()) g.drawString(font, "P", lx + listW - 8, y + 3, AQUA);
        }
        if (ls.size() > rows) g.drawString(font, (scroll + 1) + "-" + Math.min(ls.size(), scroll + rows) + "/" + ls.size(), lx + 2, bodyBottom + 1, DIM);
    }

    private void drawDetails(GuiGraphics g) {
        QuestLines.Line l = current();
        if (l == null) return;
        int dx = x0 + 6 + listW + 8, dw = x0 + w - 6 - dx, y = bodyTop + 2;
        g.drawString(font, font.plainSubstrByWidth(l.title(), dw), dx, y, GOLD);
        y += LINE + 1;
        String sub = (l.party() ? Component.translatable("screen.encounter.quest.party").getString() : "")
                + (l.party() && !l.note().isEmpty() ? " · " : "") + (l.party() && l.note().equals("party quest") ? "" : l.note());
        if (!sub.isBlank()) {
            g.drawString(font, font.plainSubstrByWidth(sub, dw), dx, y, l.party() ? AQUA : GREY);
            y += LINE + 2;
        }
        y = para(g, l.description(), dx, y, dw, GREY, 4) + 4;
        if (!l.stageText().isBlank()) y = para(g, l.stageText(), dx, y, dw, WHITE, 2) + 2;
        for (int k = 0; k < l.objectives().size(); k++) {
            boolean done = l.done().get(k);
            String box = done ? "✔ " : "□ ";
            g.drawString(font, font.plainSubstrByWidth(box + l.objectives().get(k), dw), dx + 2, y, done ? GREEN : WHITE);
            y += LINE;
        }
        if (!l.rewards().isBlank() && y < bodyBottom - LINE * 2) {
            y += 4;
            g.drawString(font, Component.translatable("screen.encounter.quest.rewards"), dx, y, GOLD);
            y += LINE;
            para(g, l.rewards(), dx, y, dw, YELLOW, Math.max(1, (bodyBottom - y) / LINE));
        }
    }

    /** Draws wrapped text, at most {@code maxLines}; returns the y below it. */
    private int para(GuiGraphics g, String text, int x, int y, int width, int color, int maxLines) {
        if (text.isBlank()) return y;
        List<FormattedCharSequence> parts = font.split(FormattedText.of(text), width);
        for (int i = 0; i < parts.size() && i < maxLines && y < bodyBottom - LINE; i++) {
            g.drawString(font, parts.get(i), x, y, color);
            y += LINE;
        }
        return y;
    }
}
