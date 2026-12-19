package com.ashraf.encounter.quest;

import java.util.Set;
import java.util.function.Predicate;

/** Checks across quest files (D110): what a quest names that does not exist. Pure logic for JUnit. */
public final class QuestChecks {
    private QuestChecks() {}

    /** The first thing {@code def} points at that is missing, as a sentence fragment, or null when all is there. */
    public static String warning(QuestDef def, Set<String> questIds, Predicate<String> itemExists) {
        for (String q : def.requires().quests()) if (!questIds.contains(q)) return "requires quest " + q + ", which is not loaded";
        for (QuestDef.Stage s : def.stages())
            for (QuestDef.Objective o : s.objectives())
                if (!o.item().isEmpty() && !itemExists.test(o.item())) return "objective item " + o.item() + " does not exist";
        for (QuestDef.ItemReward r : def.rewards().items()) if (!itemExists.test(r.item())) return "reward item " + r.item() + " does not exist";
        return null;
    }
}
