package com.ashraf.encounter.client;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Keeps Encounter's top-of-screen panels apart (0.9, C255): the vanilla boss bars (top centre, measured each frame from the boss
 * bar event), the quest tracker and the PvP fight panel. A panel that would overlap one already there moves down below it, so at any
 * GUI scale (4 on a small window is 240 units wide) nothing is drawn on top of anything else. All in GUI units.
 */
public final class HudLayout {
    private HudLayout() {}

    /** A box on screen. */
    public record Rect(int x, int y, int w, int h) {
        public int bottom() { return y + h; }
        public boolean intersects(Rect o) {
            return o != null && x < o.x + o.w && o.x < x + w && y < o.y + o.h && o.y < y + h;
        }
    }

    private static int bossLeft, bossRight, bossTop, bossBottom;
    private static boolean bossShown;
    /** What was drawn last frame (the two-player rig checks these). */
    public static volatile Rect lastBoss, lastTracker, lastPanel;

    static void setup() {
        NeoForge.EVENT_BUS.addListener((RenderGuiEvent.Pre e) -> {
            lastBoss = boss();
            bossShown = false;
            lastTracker = null;
            lastPanel = null;
        });
        NeoForge.EVENT_BUS.addListener((CustomizeGuiOverlayEvent.BossEventProgress e) -> {
            Minecraft mc = Minecraft.getInstance();
            int half = Math.max(91, mc.font.width(e.getBossEvent().getName()) / 2 + 1);
            int centre = e.getX() + 91;
            if (!bossShown) {
                bossShown = true;
                bossLeft = centre - half;
                bossRight = centre + half;
                bossTop = e.getY() - 10;
                bossBottom = e.getY() + 6;
            } else {
                bossLeft = Math.min(bossLeft, centre - half);
                bossRight = Math.max(bossRight, centre + half);
                bossBottom = Math.max(bossBottom, e.getY() + 6);
            }
        });
    }

    /** The boss bars drawn this frame (they draw before our layers), or null. */
    static Rect boss() {
        return bossShown ? new Rect(bossLeft, Math.max(0, bossTop), bossRight - bossLeft, bossBottom - Math.max(0, bossTop)) : null;
    }

    /** {@code want} moved down below anything in {@code avoid} it would overlap. */
    static Rect place(Rect want, Rect... avoid) {
        Rect r = want;
        for (int pass = 0; pass < 6; pass++) {
            boolean moved = false;
            for (Rect o : avoid) {
                if (r.intersects(o)) {
                    r = new Rect(r.x(), o.bottom() + 2, r.w(), r.h());
                    moved = true;
                }
            }
            if (!moved) break;
        }
        return r;
    }
}
