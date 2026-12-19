package com.ashraf.encounter.pvp;

import com.ashraf.encounter.faction.Factions;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;

/** A match's result for one player (D158): the mode's faction points and the player's stats. No items, no party XP. */
public final class PvpRewards {
    private PvpRewards() {}

    /** {@code result}: 1 win, 0 draw, -1 loss. */
    static void result(ServerPlayer p, Match m, int result) {
        for (ModeDef.Reward r : m.mode.rewards()) {
            int pts = result > 0 ? r.win() : result < 0 ? r.loss() : r.draw();
            if (pts != 0) Factions.add(p, r.faction(), pts);
        }
        String key = m.mode.statKind() + (result > 0 ? ".win" : result < 0 ? ".loss" : ".draw");
        Map<String, Integer> s = new HashMap<>(p.getData(Pvp.STATS));
        s.merge(key, 1, Integer::sum);
        p.setData(Pvp.STATS, Map.copyOf(s));
    }

    public static int stat(ServerPlayer p, String kind, String what) {
        return p.getData(Pvp.STATS).getOrDefault(kind + "." + what, 0);
    }
}
