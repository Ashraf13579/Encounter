package com.ashraf.encounter.music;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The client's music state machine with a fake sound engine (D52 to D55). */
class MusicDirectorTest {

    /** A fake voice: one-shots end when the test says so; anything can be "stopped from outside". */
    static final class Voice {
        final String sound;
        final boolean loop;
        final int fadeIn;
        int fadedOver = -1;
        boolean ended;

        Voice(String sound, boolean loop, int fadeIn) {
            this.sound = sound;
            this.loop = loop;
            this.fadeIn = fadeIn;
        }
    }

    final List<Voice> started = new ArrayList<>();
    final List<String> log = new ArrayList<>();
    MusicDirector<Voice> d;

    @BeforeEach
    void setUp() {
        d = new MusicDirector<>(new MusicDirector.Voices<>() {
            @Override
            public Voice start(String sound, boolean loop, int fadeIn, float volume) {
                Voice v = new Voice(sound, loop, fadeIn);
                started.add(v);
                return v;
            }

            @Override
            public void fadeOut(Voice v, int ticks) { v.fadedOver = ticks; }

            @Override
            public boolean ended(Voice v) { return v.ended; }
        }, log::add);
    }

    static MusicCue loop(String s) { return new MusicCue(MusicCue.Kind.LOOP, s, 40, 60, 1.0F); }
    static MusicCue shot(String s) { return new MusicCue(MusicCue.Kind.ONESHOT, s, 0, 60, 1.0F); }
    static MusicCue fin(String s) { return new MusicCue(MusicCue.Kind.FINAL, s, 0, 60, 1.0F); }

    Voice last() { return started.get(started.size() - 1); }

    @Test
    void introThenLoopWaitsForTheIntro() {
        d.cue(shot("intro"), 0);
        d.cue(loop("siege"), 0);
        assertEquals(1, started.size(), "the loop does not cut the intro");
        assertEquals("intro", d.playing());
        assertTrue(d.active());
        d.tick(10, false);
        assertEquals(1, started.size());
        last().ended = true;
        d.tick(40, false);
        assertEquals("siege", d.playing());
        assertTrue(d.playingLoop());
        assertEquals(40, last().fadeIn);
    }

    @Test
    void sameLoopKeepsPlayingNewLoopCrossFades() {
        d.cue(loop("siege"), 0);
        Voice siege = last();
        d.cue(loop("siege"), 200);   // the refire
        assertEquals(1, started.size());
        assertEquals(-1, siege.fadedOver);
        d.cue(loop("overdrive"), 300);
        assertEquals(60, siege.fadedOver);
        assertEquals("overdrive", d.playing());
    }

    @Test
    void phaseEnterCutsTheLoopAndTheLoopReturns() {
        d.cue(loop("siege"), 0);
        Voice siege = last();
        d.cue(shot("sting"), 100);
        d.cue(loop("overdrive"), 100);
        assertEquals(MusicTiming.CUT_TICKS, siege.fadedOver);
        assertEquals("sting", d.playing());
        last().ended = true;
        d.tick(140, false);
        assertEquals("overdrive", d.playing());
    }

    @Test
    void defeatedEndsTheMusic() {
        d.cue(loop("siege"), 0);
        d.cue(fin("defeated"), 100);
        assertEquals("defeated", d.playing());
        last().ended = true;
        d.tick(200, false);
        assertEquals("", d.playing());
        assertFalse(d.active(), "vanilla music may come back");
    }

    @Test
    void stopFadesWithTheFilesFadeOut() {
        d.cue(loop("siege"), 0);
        Voice siege = last();
        d.cue(MusicCue.stop(60), 50);
        assertEquals(60, siege.fadedOver);
        d.tick(60, false);
        assertEquals(1, started.size(), "nothing restarts after a stop");
        assertFalse(d.active());
    }

    @Test
    void silenceFromTheServerFadesTheLoopOut() {
        d.cue(loop("siege"), 0);
        Voice siege = last();
        d.tick(MusicTiming.KEEP_TICKS, false);
        assertEquals(-1, siege.fadedOver, "still inside the keep time");
        d.tick(MusicTiming.KEEP_TICKS + 1, false);
        assertEquals(60, siege.fadedOver);
        assertFalse(d.active());
    }

    @Test
    void yieldsToMusicTriggersAndComesBack() {
        d.cue(loop("siege"), 0);
        Voice siege = last();
        d.tick(10, true);
        assertTrue(siege.fadedOver > 0, "fades out while Music Triggers plays");
        assertTrue(d.yielded());
        assertFalse(d.active(), "Music Triggers owns the channel: we do not hold anything");
        d.cue(loop("siege"), 200);   // refires while yielded: remembered, not played
        d.cue(shot("sting"), 210);   // one-shots are skipped while yielded
        assertEquals(1, started.size());
        d.tick(220, false);
        assertFalse(d.yielded());
        assertEquals(2, started.size());
        assertEquals("siege", d.playing());
    }

    @Test
    void aLoopStoppedFromOutsideBacksOff() {
        d.cue(loop("siege"), 0);
        last().ended = true;   // another mod cleared the music channel
        d.tick(50, false);
        assertEquals("", d.playing());
        d.tick(50 + MusicTiming.BACKOFF_TICKS - 1, false);
        assertEquals(1, started.size());
        d.cue(loop("siege"), 100);   // a refire during the back-off waits too
        assertEquals(1, started.size());
        d.tick(50 + MusicTiming.BACKOFF_TICKS, false);
        assertEquals(2, started.size());
    }

    @Test
    void aPhaseWithoutLoopLetsTheOneShotFinish() {   // review C63: an intro-only file, or a phase with only "enter"
        d.cue(shot("intro"), 0);
        d.cue(new MusicCue(MusicCue.Kind.LOOP, "", 40, 60, 1.0F), 0);
        Voice intro = last();
        assertEquals(-1, intro.fadedOver, "the intro is not cut");
        d.cue(new MusicCue(MusicCue.Kind.LOOP, "", 40, 60, 1.0F), 200);   // the refire neither
        assertEquals(-1, intro.fadedOver);
        intro.ended = true;
        d.tick(300, false);
        assertEquals(1, started.size(), "nothing follows");
        assertFalse(d.active());
    }

    @Test
    void aPhaseWithoutLoopFadesTheOldLoop() {
        d.cue(loop("siege"), 0);
        Voice siege = last();
        d.cue(new MusicCue(MusicCue.Kind.LOOP, "", 40, 60, 1.0F), 100);
        assertEquals(60, siege.fadedOver);
        d.tick(120, false);
        assertEquals(1, started.size());
    }

    @Test
    void disabledPlaysNothing() {
        d.cue(loop("siege"), 0);
        Voice siege = last();
        d.setEnabled(false);
        assertTrue(siege.fadedOver > 0);
        d.cue(loop("siege"), 10);
        d.tick(20, false);
        assertEquals(1, started.size());
        assertFalse(d.active());
    }

    @Test
    void clearStopsAtOnce() {
        d.cue(loop("siege"), 0);
        Voice siege = last();
        d.clear();
        assertEquals(0, siege.fadedOver);
        assertFalse(d.active());
    }
}
