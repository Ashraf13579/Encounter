package com.ashraf.encounter.arena;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** Arena data markers (D79): only {@code encounter:boss <id>} is ours. */
class ArenaMarkerTest {
    @Test void readsABossMarker() {
        assertEquals("encounter:hollow_king", ArenaMarker.bossOf("encounter:boss encounter:hollow_king"));
        assertEquals("mypack:bosses/dragon", ArenaMarker.bossOf("  encounter:boss   mypack:bosses/dragon "));
    }

    @Test void leavesOtherMarkersAlone() {
        assertNull(ArenaMarker.bossOf(null));
        assertNull(ArenaMarker.bossOf(""));
        assertNull(ArenaMarker.bossOf("chest"), "vanilla-style marker");
        assertNull(ArenaMarker.bossOf("encounter:boss"), "no id");
        assertNull(ArenaMarker.bossOf("encounter:boss hollow_king"), "an id needs its namespace");
        assertNull(ArenaMarker.bossOf("encounter:boss Encounter:King"), "ids are lower case");
        assertNull(ArenaMarker.bossOf("encounter:boss a:b extra"), "one id only");
        assertNull(ArenaMarker.bossOf("encounter:mob a:b"), "another kind");
    }
}
