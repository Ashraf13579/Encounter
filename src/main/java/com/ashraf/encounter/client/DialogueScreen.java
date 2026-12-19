package com.ashraf.encounter.client;

import com.ashraf.encounter.dialogue.DialoguePayloads;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * The dialogue screen (0.8, D133, D136): a box at the bottom of the screen with the speaker's name, the page text, Next until the
 * last page, then the choices as buttons. Esc closes the talk. The world keeps running behind it.
 */
public final class DialogueScreen extends Screen {
    private static final int GOLD = 0xFFFFAA00, TEXT = 0xFFF0F0F0, DIM = 0xFF9A9A9A, RED = 0xFFFF6B6B, LINE = 10, MAX_W = 380;

    private DialoguePayloads.View view;
    private int page;
    private boolean quiet;
    private final List<Button> choiceButtons = new ArrayList<>();
    private Button next;
    private int x0, y0, pw, ph;
    private List<FormattedCharSequence> lines = List.of();

    DialogueScreen(DialoguePayloads.View v) {
        super(Component.literal(v.speaker()));
        view = v;
    }

    /** A new node from the server (or the same node again, with a notice). */
    void show(DialoguePayloads.View v) {
        boolean same = view != null && v.node().equals(view.node()) && v.npc() == view.npc();
        view = v;
        if (!same) page = 0;
        else page = Math.min(page, Math.max(0, v.pages().size() - 1));
        rebuildWidgets();
    }

    /** The server ended the talk: close without sending anything back. */
    void closeQuietly() {
        quiet = true;
        onClose();
    }

    @Override
    protected void init() {
        choiceButtons.clear();
        pw = Math.min(MAX_W, width - 16);
        lines = font.split(Component.literal(view.pages().isEmpty() ? "" : view.pages().get(page)), pw - 16);
        boolean last = page >= view.pages().size() - 1;
        int buttons = last ? view.choices().size() : 1;
        int textH = Math.max(2, lines.size()) * LINE;
        int noticeH = view.notice().isEmpty() ? 0 : LINE + 2;
        ph = 22 + textH + noticeH + 6 + Math.max(1, buttons) * 22 + 4;
        x0 = (width - pw) / 2;
        y0 = Math.max(8, height - ph - 12);
        int by = y0 + 22 + textH + noticeH + 6;
        if (!last) {
            next = addRenderableWidget(Button.builder(Component.translatable("screen.encounter.dialogue.next"), b -> nextPage())
                    .bounds(x0 + pw - 8 - 80, by, 80, 20).build());
        } else {
            next = null;
            if (view.choices().isEmpty()) {   // a node with no choices ends the talk when read
                choiceButtons.add(addRenderableWidget(Button.builder(Component.translatable("screen.encounter.dialogue.leave"), b -> onClose())
                        .bounds(x0 + 8, by, pw - 16, 20).build()));
            }
            for (int i = 0; i < view.choices().size(); i++) {
                int choice = view.choiceIds().get(i);
                String text = (i + 1) + ". " + view.choices().get(i);
                choiceButtons.add(addRenderableWidget(Button.builder(Component.literal(font.plainSubstrByWidth(text, pw - 28)),
                        b -> ClientDialogue.choose(view.npc(), view.node(), choice)).bounds(x0 + 8, by + i * 22, pw - 16, 20).build()));
            }
        }
    }

    private void nextPage() {
        if (page < view.pages().size() - 1) {
            page++;
            rebuildWidgets();
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (next != null && (key == 32 || key == 257)) {   // space, enter: next page
            nextPage();
            return true;
        }
        if (next == null && key >= 49 && key <= 54) {   // 1 to 6 pick a choice
            int i = key - 49;
            if (i < view.choices().size()) {
                ClientDialogue.choose(view.npc(), view.node(), view.choiceIds().get(i));
                return true;
            }
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        g.fill(x0, y0, x0 + pw, y0 + ph, 0xE0101018);
        g.renderOutline(x0, y0, pw, ph, 0xFF6B5A3A);
        g.drawString(font, view.speaker(), x0 + 8, y0 + 7, GOLD);
        if (view.pages().size() > 1) {
            String pg = (page + 1) + " / " + view.pages().size();
            g.drawString(font, pg, x0 + pw - 8 - font.width(pg), y0 + 7, DIM);
        }
        g.hLine(x0 + 6, x0 + pw - 7, y0 + 18, 0x806B5A3A);
        int ty = y0 + 22;
        for (FormattedCharSequence l : lines) {
            g.drawString(font, l, x0 + 8, ty, TEXT);
            ty += LINE;
        }
        if (!view.notice().isEmpty()) g.drawString(font, font.plainSubstrByWidth(view.notice(), pw - 16), x0 + 8, y0 + 22 + Math.max(2, lines.size()) * LINE + 2, RED);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {}   // the world stays visible behind the talk

    @Override
    public boolean isPauseScreen() { return false; }

    @Override
    public void onClose() {
        if (!quiet && view != null) ClientDialogue.choose(view.npc(), view.node(), DialoguePayloads.CLOSE);
        super.onClose();
    }

    // ---- dev lab hooks ----
    DialoguePayloads.View current() { return view; }
    int page() { return page; }
    List<Button> choices() { return choiceButtons; }
    Button nextButton() { return next; }
    void pressNext() { nextPage(); }
    int[] panel() { return new int[] {x0, y0, pw, ph}; }
}
