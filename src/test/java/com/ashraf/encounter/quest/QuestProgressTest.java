package com.ashraf.encounter.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class QuestProgressTest {
    private static final QuestDef TWO_STAGES = QuestDefTest.ok("""
            { "title": "Two", "stages": [
              { "objectives": [ { "type": "kill", "entity": "minecraft:zombie", "count": 2 }, { "type": "flag", "flag": "t:met" } ] },
              { "objectives": [ { "type": "deliver", "item": "minecraft:bone", "count": 3 } ] } ] }""");

    @Test void stagesGoInOrderAndObjectivesInAnyOrder() {
        QuestProgress p = QuestProgress.start(TWO_STAGES);
        assertEquals(List.of(0, 0), p.counts());
        p = p.update(TWO_STAGES, (o, c) -> o.type().equals("flag") ? 1 : c);   // the flag first
        assertFalse(p.stageDone(TWO_STAGES));
        p = p.update(TWO_STAGES, (o, c) -> o.type().equals("kill") ? c + 1 : c);
        p = p.update(TWO_STAGES, (o, c) -> o.type().equals("kill") ? c + 1 : c);
        assertTrue(p.objectiveDone(TWO_STAGES, 0));
        assertTrue(p.stageDone(TWO_STAGES));
        QuestProgress next = p.nextStage(TWO_STAGES);
        assertEquals(1, next.stage());
        assertEquals(List.of(0), next.counts(), "a new stage starts from nothing");
        assertNull(next.nextStage(TWO_STAGES), "the last stage has no next: the quest is complete");
    }

    @Test void anUpdateThatChangesNothingReturnsTheSameProgress() {
        QuestProgress p = QuestProgress.start(TWO_STAGES);
        assertSame(p, p.update(TWO_STAGES, (o, c) -> c));
    }

    @Test void countsAreClampedButKeptAboveTheTarget() {
        QuestProgress p = QuestProgress.start(TWO_STAGES).update(TWO_STAGES, (o, c) -> o.type().equals("kill") ? 5 : -3);
        assertEquals(List.of(5, 0), p.counts(), "above the target is kept (D124); below zero is zero");
        p = p.update(TWO_STAGES, (o, c) -> Integer.MAX_VALUE);
        assertEquals(QuestDef.MAX_COUNT, p.count(0));
    }

    @Test void aReloadThatChangedTheFileNeverLosesProgress() {
        QuestProgress saved = new QuestProgress(0, List.of(2));   // saved when stage 0 had one objective
        assertEquals(2, saved.count(0));
        assertEquals(0, saved.count(1), "a new objective counts from zero");
        QuestProgress grown = saved.update(TWO_STAGES, (o, c) -> c);
        assertEquals(List.of(2, 0), grown.counts());
        assertFalse(new QuestProgress(5, List.of()).valid(TWO_STAGES), "a stage the file no longer has");
        assertTrue(new QuestProgress(5, List.of()).stageDone(TWO_STAGES), "then the quest simply finishes");
    }
}
