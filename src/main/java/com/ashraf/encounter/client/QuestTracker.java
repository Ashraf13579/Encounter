package com.ashraf.encounter.client;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.core.EncounterConfig;
import com.ashraf.encounter.quest.QuestLines;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * The HUD quest tracker (0.8, D130, D131): the tracked quests' titles and current objectives at a screen edge, from the server's
 * last {@code Hud} message. Position, size and on/off are client config ({@code config/encounter-quests-client.toml}). Hidden while a
 * screen is open, the HUD is hidden (F1) or the debug screen is on.
 */
final class QuestTracker {
    private QuestTracker() {}

    private static final int GOLD = 0xFFFFAA00, AQUA = 0xFF55FFFF, WHITE = 0xFFFFFFFF, DONE = 0xFF6FBF6F, PAD = 4, LINE = 10;

    static void layers(RegisterGuiLayersEvent e) {
        e.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, Encounter.id("quest_tracker"), QuestTracker::render);
    }

    /** What would be drawn, as plain rows (for the dev lab's checks too): title rows and "[x] objective" rows. */
    static List<String> rows() {
        List<String> out = new ArrayList<>();
        for (QuestLines.Line l : ClientQuests.hud()) {
            out.add(l.title() + (l.note().isEmpty() ? "" : "  (" + l.note() + ")"));
            for (int k = 0; k < l.objectives().size(); k++) out.add((l.done().get(k) ? "✔ " : "□ ") + l.objectives().get(k));
        }
        return out;
    }

    /** True when the tracker is on and has something to show and nothing hides it now. */
    static boolean showing(Minecraft mc) {
        return EncounterConfig.clientValue(EncounterConfig.TRACKER_ENABLED) && !ClientQuests.hud().isEmpty() && mc.screen == null
                && !mc.options.hideGui && !mc.getDebugOverlay().showDebugScreen() && mc.player != null;
    }

    private static void render(GuiGraphics g, DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (!showing(mc)) return;
        Font font = mc.font;
        float scale = (float) (double) EncounterConfig.clientValue(EncounterConfig.TRACKER_SCALE);
        String pos = EncounterConfig.clientValue(EncounterConfig.TRACKER_POSITION);
        List<QuestLines.Line> hud = ClientQuests.hud();
        int maxW = 0, rows = 0;
        for (QuestLines.Line l : hud) {
            maxW = Math.max(maxW, font.width(l.title()) + (l.party() ? font.width(" P") : 0));
            for (String o : l.objectives()) maxW = Math.max(maxW, font.width("□ " + o) + 4);
            rows += 1 + l.objectives().size();
        }
        maxW = Math.min(maxW, 180);
        int boxW = maxW + PAD * 2, boxH = rows * LINE + (hud.size() - 1) * 4 + PAD * 2;
        int sw = (int) (g.guiWidth() / scale), sh = (int) (g.guiHeight() / scale);
        boolean right = pos.endsWith("right") || pos.equals("right");
        int x = right ? sw - boxW - 4 : 4;
        int y = pos.startsWith("top") ? 4 : Math.max(4, (sh - boxH) / 2);
        if (pos.equals("top_right")) y = 24;   // below where vanilla shows status effect icons
        // C255: never over the boss bars (measured this frame, in GUI units; the tracker draws scaled)
        HudLayout.Rect at = HudLayout.place(new HudLayout.Rect(Math.round(x * scale), Math.round(y * scale), Math.round(boxW * scale), Math.round(boxH * scale)),
                HudLayout.boss());
        y = (int) Math.ceil(at.y() / scale);
        HudLayout.lastTracker = at;
        PvpHud.remember(at);
        g.pose().pushPose();
        g.pose().scale(scale, scale, 1f);
        g.fill(x, y, x + boxW, y + boxH, 0x80000000);
        int ty = y + PAD;
        for (QuestLines.Line l : hud) {
            g.drawString(font, font.plainSubstrByWidth(l.title(), maxW), x + PAD, ty, GOLD);
            if (l.party()) g.drawString(font, "P", x + PAD + maxW - font.width("P"), ty, AQUA);
            ty += LINE;
            for (int k = 0; k < l.objectives().size(); k++) {
                boolean done = l.done().get(k);
                g.drawString(font, font.plainSubstrByWidth((done ? "✔ " : "□ ") + l.objectives().get(k), maxW - 4), x + PAD + 4, ty, done ? DONE : WHITE);
                ty += LINE;
            }
            ty += 4;
        }
        g.pose().popPose();
    }
}
