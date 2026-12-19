package com.ashraf.encounter.quest;

import com.ashraf.encounter.faction.FactionRegistry;
import com.ashraf.encounter.party.PartyBook;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * What the quest log and a board show (D120, D121), built on the server from the books and the files, as plain text lines. The
 * command list, the log screen and the board screen all use these, so they always agree.
 */
public final class QuestLines {
    private QuestLines() {}

    public static final int ACTIVE = 0, AVAILABLE = 1, LATER = 2, MISSING = 3;

    /**
     * One quest as shown: {@code state} one of the constants above; {@code note} a short status ("again in 4 min", "stage 2 of 3");
     * {@code objectives} "label  3/6" lines of the current stage (active) or the first stage (others). {@code canAbandon}: the viewer may
     * abandon it (their own quest, or a party quest and they lead the party; D121).
     */
    public record Line(String id, String title, boolean party, int state, String note, String description, String stageText,
                       List<String> objectives, List<Boolean> done, String rewards, boolean canDeliver, boolean canAbandon,
                       boolean tracked) {}

    /** The quest log: every active quest of the player, their own and their party's (missing ones last, D124); tracked ones marked. */
    public static List<Line> log(ServerPlayer p) {
        List<String> tracked = Quests.data(p).tracked();
        return raw(p).stream().map(l -> tracked.contains(l.id()) ? withTracked(l) : l).toList();
    }

    /** The tracker (D130): the player's tracked quests that are active, in tracking order, without the long texts. */
    public static List<Line> hud(ServerPlayer p) {
        List<Line> all = raw(p), out = new ArrayList<>();
        for (String id : Quests.data(p).tracked())
            for (Line l : all)
                if (l.id().equals(id) && l.state() == ACTIVE)
                    out.add(new Line(l.id(), l.title(), l.party(), l.state(), l.note(), "", "", l.objectives(), l.done(), "", false, false, true));
        return out;
    }

    private static Line withTracked(Line l) {
        return new Line(l.id(), l.title(), l.party(), l.state(), l.note(), l.description(), l.stageText(), l.objectives(), l.done(),
                l.rewards(), l.canDeliver(), l.canAbandon(), true);
    }

    private static List<Line> raw(ServerPlayer p) {
        List<Line> out = new ArrayList<>();
        addActive(out, Quests.data(p).book(), false, null, true);
        PartyBook.Party pt = Quests.party(p);
        if (pt != null) addActive(out, PartyQuestData.get(p.getServer()).book(pt.id), true, null, pt.leader().equals(p.getUUID()));
        out.sort(Comparator.comparingInt(Line::state).thenComparing(Line::title));
        return out;
    }

    /** A board: the player's active quests from this board, then the ones they could take, then repeatable ones on cooldown. */
    public static List<Line> board(ServerPlayer p, String boardId) {
        List<Line> out = new ArrayList<>();
        addActive(out, Quests.data(p).book(), false, boardId, true);
        PartyBook.Party pt = Quests.party(p);
        if (pt != null) addActive(out, PartyQuestData.get(p.getServer()).book(pt.id), true, boardId, pt.leader().equals(p.getUUID()));
        long now = System.currentTimeMillis();
        for (Map.Entry<ResourceLocation, QuestDef> e : QuestRegistry.all().entrySet()) {
            QuestDef def = e.getValue();
            String key = e.getKey().toString();
            if (!def.boards().contains(boardId)) continue;
            QuestBook book = Quests.bookFor(p, def);
            if (book != null && book.isActive(key)) continue;   // listed above
            String why = Quests.cannotAccept(p, e.getKey(), def);
            if (why == null) out.add(line(key, def, AVAILABLE, def.party() ? "party quest" : "", null, false));
            else if (book != null && def.repeatable() && book.everDone(key) && Quests.requirementsFail(p, def) == null)
                out.add(line(key, def, LATER, book.cannotTake(key, def, now) == null ? "" : book.cannotTake(key, def, now), null, false));
            else if (def.party() && book == null && Quests.requirementsFail(p, def) == null)
                out.add(line(key, def, LATER, "needs a party", null, false));
        }
        out.sort(Comparator.comparingInt(Line::state).thenComparing(Line::title));
        return out;
    }

    private static void addActive(List<Line> out, QuestBook book, boolean party, String boardFilter, boolean mayAbandon) {
        for (Map.Entry<String, QuestProgress> e : book.active().entrySet()) {
            ResourceLocation id = ResourceLocation.tryParse(e.getKey());
            QuestDef def = id == null ? null : QuestRegistry.get(id).orElse(null);
            if (def == null) {
                if (boardFilter == null) out.add(new Line(e.getKey(), e.getKey(), party, MISSING, "missing quest file", "", "", List.of(), List.of(), "", false, mayAbandon, false));
                continue;
            }
            if (def.party() != party || boardFilter != null && !def.boards().contains(boardFilter)) continue;
            QuestProgress prog = e.getValue();
            String note = def.stages().size() > 1 && prog.valid(def) ? "stage " + (prog.stage() + 1) + " of " + def.stages().size() : "";
            out.add(line(e.getKey(), def, ACTIVE, note, prog, mayAbandon));
        }
    }

    private static Line line(String id, QuestDef def, int state, String note, QuestProgress prog, boolean mayAbandon) {
        int stage = prog != null && prog.valid(def) ? prog.stage() : 0;
        QuestDef.Stage s = def.stages().get(stage);
        List<String> obj = new ArrayList<>();
        List<Boolean> done = new ArrayList<>();
        boolean deliver = false;
        for (int k = 0; k < s.objectives().size(); k++) {
            QuestDef.Objective o = s.objectives().get(k);
            int have = prog == null ? 0 : Math.min(prog.count(k), o.target());
            obj.add(o.label() + (o.target() > 1 || o.counted() ? "  " + have + "/" + o.target() : ""));
            boolean d = prog != null && prog.objectiveDone(def, k);
            done.add(d);
            deliver |= prog != null && !d && o.type().equals("deliver");
        }
        return new Line(id, def.title(), def.party(), state, note, def.description(), s.text(), obj, done, rewards(def), deliver, mayAbandon, false);
    }

    /** "100 party XP, 30 XP, +50 Light and Shadow, 1 golden apple, a loot roll". */
    static String rewards(QuestDef def) {
        QuestDef.Rewards r = def.rewards();
        List<String> parts = new ArrayList<>();
        for (QuestDef.ItemReward i : r.items()) {
            ResourceLocation id = ResourceLocation.tryParse(i.item());
            String name = id == null ? i.item() : BuiltInRegistries.ITEM.getOptional(id).map(it -> it.getDescription().getString()).orElse(i.item());
            parts.add(i.count() + " " + name);
        }
        if (r.xp() > 0) parts.add(r.xp() + " XP");
        if (r.partyXp() > 0) parts.add(r.partyXp() + " party XP");
        for (QuestDef.FactionReward f : r.factions()) {
            ResourceLocation id = ResourceLocation.tryParse(f.id());
            String name = id == null ? f.id() : FactionRegistry.get(id).map(fd -> fd.name()).orElse(f.id());
            parts.add((f.points() > 0 ? "+" : "") + f.points() + " " + name);
        }
        if (!r.lootTable().isBlank()) parts.add("a loot roll");
        return String.join(", ", parts);
    }
}
