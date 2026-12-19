package com.ashraf.encounter.quest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

class QuestBookTest {
    private static final String BASE = "{ \"title\": \"T\", \"stages\": [ { \"objectives\": [ { \"type\": \"flag\", \"flag\": \"a:b\" } ] } ]";
    private static final QuestDef ONCE = QuestDefTest.ok(BASE + " }");
    private static final QuestDef HOURLY = QuestDefTest.ok(BASE + ", \"repeatable\": 3600 }");

    @Test void aQuestIsTakenOnceUnlessRepeatable() {
        QuestBook b = QuestBook.EMPTY;
        assertNull(b.cannotTake("q", ONCE, 0));
        b = b.with("q", QuestProgress.start(ONCE));
        assertEquals("already on it", b.cannotTake("q", ONCE, 0));
        b = b.complete("q", 1000);
        assertFalse(b.isActive("q"));
        assertEquals(1, b.done().get("q").times());
        assertEquals("already done", b.cannotTake("q", ONCE, 5000));
    }

    @Test void aCooldownCountsFromTheLastCompletion() {
        QuestBook b = QuestBook.EMPTY.with("h", QuestProgress.start(HOURLY)).complete("h", 0);
        assertEquals("again in 1 h", b.cannotTake("h", HOURLY, 0));
        assertEquals("again in 30 min", b.cannotTake("h", HOURLY, 1_800_000));
        assertNull(b.cannotTake("h", HOURLY, 3_600_000));
        b = b.with("h", QuestProgress.start(HOURLY)).complete("h", 3_600_000);
        assertEquals(2, b.done().get("h").times());
    }

    @Test void theActiveLimitHolds() {
        QuestBook b = QuestBook.EMPTY;
        for (int i = 0; i < QuestBook.MAX_ACTIVE; i++) b = b.with("q" + i, QuestProgress.start(ONCE));
        assertTrue(b.cannotTake("more", ONCE, 0).startsWith("too many"));
    }

    @Test void resetForgetsEverythingAboutAQuest() {
        QuestBook b = QuestBook.EMPTY.with("q", QuestProgress.start(ONCE)).complete("q", 0).with("q", QuestProgress.start(ONCE));
        b = b.reset("q");
        assertFalse(b.isActive("q"));
        assertFalse(b.everDone("q"));
        assertSame(b, b.without("nothing"));
    }

    @Test void aBookSurvivesTheCodec() {
        QuestBook b = QuestBook.EMPTY.with("a", new QuestProgress(1, java.util.List.of(3, 4))).complete("z", 77);
        QuestBook back = QuestBook.CODEC.parse(JsonOps.INSTANCE, QuestBook.CODEC.encodeStart(JsonOps.INSTANCE, b).getOrThrow()).getOrThrow();
        assertEquals(b, back);
    }

    @Test void waitsReadWell() {
        assertEquals("1 s", QuestBook.formatWait(1));
        assertEquals("59 s", QuestBook.formatWait(59_000));
        assertEquals("2 min", QuestBook.formatWait(120_000));
        assertEquals("2 h 5 min", QuestBook.formatWait(7_500_000));
    }

    @Test void theTrackedListKeepsTheNewestThree() {
        PlayerQuests p = PlayerQuests.EMPTY.track("a").track("b").track("c");
        assertEquals(java.util.List.of("c", "b", "a"), p.tracked());
        assertSame(p, p.track("b"));
        assertEquals(java.util.List.of("d", "c", "b"), p.track("d").tracked());
        assertEquals(java.util.List.of("c", "a"), p.untrack("b").tracked());
    }

    @Test void flagsAreCleanedAndCapped() {
        assertEquals("minecraft:met_the_smith", PlayerQuests.cleanFlag(" Met_The_Smith "));
        assertEquals("mymap:door/1", PlayerQuests.cleanFlag("mymap:door/1"));
        assertNull(PlayerQuests.cleanFlag("has space"));
        assertNull(PlayerQuests.cleanFlag(""));
        PlayerQuests p = PlayerQuests.EMPTY.withFlag("a:b");
        assertSame(p, p.withFlag("a:b"));
        assertTrue(p.withoutFlag("a:b").flags().isEmpty());
        for (int i = 0; i < PlayerQuests.MAX_FLAGS + 5; i++) p = p.withFlag("f:" + i);
        assertEquals(PlayerQuests.MAX_FLAGS, p.flags().size());
    }
}
