package com.ashraf.encounter.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/**
 * Where one active quest is (D111): the current stage and a count per objective of that stage. Immutable; pure logic for JUnit.
 * Counts are kept raw (not clamped to a target) so a {@code /reload} that changes targets never loses progress (D124); "done" compares
 * with the definition of the moment.
 */
public record QuestProgress(int stage, List<Integer> counts) {
    public static final Codec<QuestProgress> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("stage").forGetter(QuestProgress::stage),
            Codec.INT.listOf().fieldOf("counts").forGetter(QuestProgress::counts)
    ).apply(i, QuestProgress::new));

    /** A quest just accepted: stage 0, nothing done. */
    public static QuestProgress start(QuestDef def) {
        return new QuestProgress(0, zeros(def.stages().get(0).objectives().size()));
    }

    private static List<Integer> zeros(int n) {
        List<Integer> z = new ArrayList<>(n);
        for (int k = 0; k < n; k++) z.add(0);
        return List.copyOf(z);
    }

    /** The count of objective {@code k} of the current stage (0 when the save has fewer, e.g. after a reload added one). */
    public int count(int k) { return k >= 0 && k < counts.size() ? counts.get(k) : 0; }

    /** False when the quest no longer has this stage (a reload shortened it, D124): the quest is then simply finished. */
    public boolean valid(QuestDef def) { return stage >= 0 && stage < def.stages().size(); }

    /**
     * A new progress after {@code f(objective, current count)} for every objective of the current stage (it returns the new count;
     * returning the same count changes nothing). Counts are clamped to 0 .. {@link QuestDef#MAX_COUNT}.
     */
    public QuestProgress update(QuestDef def, BiFunction<QuestDef.Objective, Integer, Integer> f) {
        if (!valid(def)) return this;
        List<QuestDef.Objective> obj = def.stages().get(stage).objectives();
        List<Integer> out = new ArrayList<>(obj.size());
        boolean changed = obj.size() != counts.size();
        for (int k = 0; k < obj.size(); k++) {
            int now = count(k);
            int next = Math.max(0, Math.min(QuestDef.MAX_COUNT, f.apply(obj.get(k), now)));
            changed |= next != now;
            out.add(next);
        }
        return changed ? new QuestProgress(stage, List.copyOf(out)) : this;
    }

    public boolean objectiveDone(QuestDef def, int k) {
        return valid(def) && k < def.stages().get(stage).objectives().size() && count(k) >= def.stages().get(stage).objectives().get(k).target();
    }

    /** Every objective of the current stage is done. */
    public boolean stageDone(QuestDef def) {
        if (!valid(def)) return true;
        int n = def.stages().get(stage).objectives().size();
        for (int k = 0; k < n; k++) if (!objectiveDone(def, k)) return false;
        return true;
    }

    /** The next stage with fresh counts, or null when this was the last stage (the quest is complete). */
    public QuestProgress nextStage(QuestDef def) {
        int next = stage + 1;
        if (next >= def.stages().size()) return null;
        return new QuestProgress(next, zeros(def.stages().get(next).objectives().size()));
    }
}
