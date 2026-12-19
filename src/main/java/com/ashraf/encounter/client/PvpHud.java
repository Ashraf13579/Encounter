package com.ashraf.encounter.client;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.pvp.Match;
import com.ashraf.encounter.pvp.PvpNet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The fight HUD (0.9, D160): during a match, a panel at the top left with the mode, the time left, both teams with how many are
 * standing (or their score) and your own lives. It only draws what the server sent.
 */
public final class PvpHud {
    private PvpHud() {}

    private static volatile PvpNet.Hud hud = PvpNet.Hud.OFF;

    static void setup() {
        PvpNet.clientSink = p -> {
            if (p instanceof PvpNet.Hud h) hud = h;
        };
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> hud = PvpNet.Hud.OFF);
    }

    static void layers(RegisterGuiLayersEvent e) {
        e.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, Encounter.id("pvp_hud"), PvpHud::render);
    }

    /** What the panel shows, line by line (for the lab). */
    public static PvpNet.Hud current() { return hud; }

    static String clock(int seconds) {
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    /** The panel's lines: text and colour. */
    static List<Object[]> lines(PvpNet.Hud h) {
        List<Object[]> out = new ArrayList<>();
        String time = switch (h.phase()) {
            case 0 -> "starts in " + h.seconds();
            case 2 -> "OVERTIME " + clock(h.seconds());
            case 3 -> "";
            default -> clock(h.seconds());
        };
        int timeColor = h.phase() == 2 || h.phase() == 1 && h.seconds() <= 10 ? 0xFF5555 : 0xFFFFFF;
        out.add(new Object[] {h.title() + (time.isEmpty() ? "" : "   " + time), timeColor});
        String unit = h.scoreMode() ? "" : " standing";
        out.add(new Object[] {"■ " + h.nameA() + "   " + (h.scoreMode() ? h.scoreA() : h.standingA()) + unit, Match.COLORS[0]});
        out.add(new Object[] {"■ " + h.nameB() + "   " + (h.scoreMode() ? h.scoreB() : h.standingB()) + unit, Match.COLORS[1]});
        String me;
        int meColor = 0xBBBBBB;
        if (h.phase() == 3) {
            me = h.result() > 0 ? "Victory" : h.result() < 0 ? "Defeat" : "Draw";
            meColor = h.result() > 0 ? 0xFFAA00 : 0xBBBBBB;
        } else if (h.out()) me = "Eliminated: watching";
        else me = h.lives() < 0 ? "Respawns: unlimited" : h.lives() == 1 ? "1 life" : h.lives() + " lives";
        out.add(new Object[] {me, meColor});
        return out;
    }

    /** The tracker's box when it has not drawn yet this frame: the last frame's (the layers' order is NeoForge's). */
    private static HudLayout.Rect lastTrackerSeen;

    private static HudLayout.Rect trackerGuess(Minecraft mc) {
        return QuestTracker.showing(mc) ? lastTrackerSeen : null;
    }

    static void remember(HudLayout.Rect tracker) { lastTrackerSeen = tracker; }

    private static void render(GuiGraphics g, DeltaTracker dt) {
        PvpNet.Hud h = hud;
        Minecraft mc = Minecraft.getInstance();
        if (!h.on() || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen() || mc.player == null) return;
        Font f = mc.font;
        List<Object[]> l = lines(h);
        int w = 0;
        for (Object[] x : l) w = Math.max(w, f.width((String) x[0]));
        int pad = 4, lh = f.lineHeight + 2;
        // C255: below the boss bars and the quest tracker when they would overlap (the tracker's box is from this frame or the last)
        HudLayout.Rect at = HudLayout.place(new HudLayout.Rect(4, 4, w + pad * 2, l.size() * lh + pad * 2 - 2), HudLayout.boss(),
                HudLayout.lastTracker != null ? HudLayout.lastTracker : trackerGuess(mc));
        HudLayout.lastPanel = at;
        int x0 = at.x(), y0 = at.y();
        g.fill(x0, y0, x0 + w + pad * 2, y0 + l.size() * lh + pad * 2 - 2, 0x90000000);
        for (int i = 0; i < l.size(); i++) g.drawString(f, (String) l.get(i)[0], x0 + pad, y0 + pad + i * lh, 0xFF000000 | (Integer) l.get(i)[1], true);
    }
}
