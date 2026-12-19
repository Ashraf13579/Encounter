package com.ashraf.encounter.dialogue;

import com.ashraf.encounter.quest.QuestDef;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Walking a dialogue (D133, D134): conditions, redirects, visible choices, text. Pure logic for JUnit; the facts come from outside. */
public final class DialogueLogic {
    private DialogueLogic() {}

    /** What a condition may ask about one player. The server implements it; tests use a stub. */
    public interface Facts {
        boolean hasFlag(String flag);
        /** The states that hold for quest {@code id} now (any of {@link DialogueDef#STATES}). */
        Set<String> questStates(String id);
        int factionPoints(String faction);
        /** The player's party level, 0 without a party. */
        int partyLevel();
        boolean inParty();
    }

    public static boolean holds(DialogueDef.Condition c, Facts f) {
        for (String flag : c.flags()) if (!f.hasFlag(flag)) return false;
        for (String flag : c.notFlags()) if (f.hasFlag(flag)) return false;
        for (DialogueDef.QuestState q : c.quests()) if (!f.questStates(q.id()).contains(q.state())) return false;
        for (QuestDef.FactionRange r : c.factions()) if (!r.holds(f.factionPoints(r.id()))) return false;
        if (c.partyLevel() > 0 && f.partyLevel() < c.partyLevel()) return false;
        return c.party().isEmpty() || c.party().get() == f.inParty();
    }

    /** The node where entering {@code node} lands after its redirects (and theirs), at most 16 jumps; a loop stops where it is. */
    public static String enter(DialogueDef d, String node, Facts f) {
        String at = node;
        for (int hop = 0; hop < 16; hop++) {
            DialogueDef.Node n = d.nodes().get(at);
            if (n == null) return at;
            String next = null;
            for (DialogueDef.Redirect r : n.redirect())
                if (holds(r.condition(), f)) {
                    next = r.target();
                    break;
                }
            if (next == null || next.equals(at)) return at;
            at = next;
        }
        return at;
    }

    /** Indexes (into the node's choices) of the choices whose condition holds, in order. */
    public static List<Integer> visibleChoices(DialogueDef.Node n, Facts f) {
        List<Integer> out = new ArrayList<>();
        for (int k = 0; k < n.choices().size(); k++) if (holds(n.choices().get(k).condition(), f)) out.add(k);
        return out;
    }

    /** {@code {player}} replaced by the player's name. */
    public static String fill(String text, String player) {
        return text.replace("{player}", player);
    }
}
