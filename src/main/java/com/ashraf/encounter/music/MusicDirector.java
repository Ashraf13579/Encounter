package com.ashraf.encounter.music;

import java.util.function.Consumer;

/**
 * The client's boss music decisions (D52 to D55), as pure logic so JUnit can drive it with a fake sound engine. The client class
 * ({@code client/ClientBossMusic}) only feeds it cues and ticks and carries out {@link Voices} calls.
 * <ul>
 * <li>LOOP: plays the track looping with a fade in; the same track already playing just keeps playing; a different one cross-fades.
 * A loop that arrives while a one-shot plays waits for the one-shot to end (the intro is never cut by the first phase).</li>
 * <li>ONESHOT: cuts the loop ({@link MusicTiming#CUT_TICKS}) and plays once; the loop fades back in afterwards.</li>
 * <li>FINAL: like a one-shot, but nothing follows. STOP: fade out, nothing follows.</li>
 * <li>No cue for {@link MusicTiming#KEEP_TICKS}: the loop fades out by itself.</li>
 * <li>While another music owner plays (Music Triggers, D54) everything fades out and waits; the loop comes back when it is done.</li>
 * <li>A loop that someone else stopped (it never ends by itself) is retried after {@link MusicTiming#BACKOFF_TICKS}.</li>
 * </ul>
 */
public final class MusicDirector<H> {

    /** What the director needs from the sound engine. */
    public interface Voices<H> {
        H start(String sound, boolean loop, int fadeIn, float volume);
        void fadeOut(H handle, int ticks);
        /** Not playing any more (finished, stopped by the fade, or stopped by someone else). */
        boolean ended(H handle);
    }

    private final Voices<H> voices;
    private final Consumer<String> log;
    private H cur;
    private MusicCue curCue;
    private boolean curLoop;
    private MusicCue pendingLoop;
    private long lastHeard = Long.MIN_VALUE / 2, backoffUntil;
    private boolean yielded, enabled = true;

    public MusicDirector(Voices<H> voices, Consumer<String> log) {
        this.voices = voices;
        this.log = log;
    }

    public void setEnabled(boolean on) {
        if (enabled == on) return;
        enabled = on;
        if (!on) {
            fade(MusicTiming.CUT_TICKS * 2, "disabled");
            pendingLoop = null;
        }
    }

    public void cue(MusicCue raw, long now) {
        MusicCue c = raw.clamped();
        if (!enabled) return;
        lastHeard = now;
        switch (c.kind()) {
            case LOOP -> {
                if (c.sound().isEmpty()) {   // a phase without a loop: silence after any one-shot, which may finish
                    pendingLoop = null;
                    if (curLoop) fade(c.fadeOut(), "phase has no loop");
                    return;
                }
                pendingLoop = c;
                if (yielded) return;
                if (cur != null && (!curLoop || curCue.sound().equals(c.sound()))) return;   // a one-shot plays first, or already on
                fade(c.fadeOut(), "new loop");
                if (now >= backoffUntil) start(c, true, c.fadeIn());
            }
            case ONESHOT, FINAL -> {
                if (c.kind() == MusicCue.Kind.FINAL) pendingLoop = null;
                if (yielded) return;
                fade(MusicTiming.CUT_TICKS, "one-shot");
                start(c, false, 0);
            }
            case STOP -> {
                pendingLoop = null;
                fade(c.fadeOut(), "stop");
            }
        }
    }

    /** Once per client tick. {@code otherOwnsMusic}: Music Triggers (or another owner) plays for this player now. */
    public void tick(long now, boolean otherOwnsMusic) {
        if (cur != null && voices.ended(cur)) {
            if (curLoop) {   // a loop never ends by itself: someone stopped the music channel
                backoffUntil = now + MusicTiming.BACKOFF_TICKS;
                log.accept("loop " + curCue.sound() + " was stopped from outside; retry in " + MusicTiming.BACKOFF_TICKS + " ticks");
            } else {
                log.accept("one-shot " + curCue.sound() + " ended");
            }
            cur = null;
            curCue = null;
        }
        if (otherOwnsMusic != yielded) {
            yielded = otherOwnsMusic;
            if (yielded) fade(MusicTiming.CUT_TICKS * 2, "yield to Music Triggers");
            else log.accept("Music Triggers is done: built-in music may play again");
        }
        if (yielded || !enabled) return;
        if (pendingLoop != null && MusicTiming.silent(now, lastHeard)) {
            log.accept("no word from the server for " + MusicTiming.KEEP_TICKS + " ticks: fading out");
            if (curLoop) fade(pendingLoop.fadeOut(), "silent");
            pendingLoop = null;
        }
        if (cur == null && pendingLoop != null && now >= backoffUntil) start(pendingLoop, true, pendingLoop.fadeIn());
    }

    /** The level went away: stop at once and forget everything. */
    public void clear() {
        if (cur != null) voices.fadeOut(cur, 0);
        cur = null;
        curCue = null;
        pendingLoop = null;
        yielded = false;
        backoffUntil = 0;
    }

    /** Something of ours plays or is about to: vanilla music stays off. */
    public boolean active() {
        return cur != null || (pendingLoop != null && !yielded);
    }

    /** The track playing now (empty when none): for logs and tests. */
    public String playing() {
        return cur == null ? "" : curCue.sound();
    }

    public boolean playingLoop() { return cur != null && curLoop; }

    public boolean yielded() { return yielded; }

    private void start(MusicCue c, boolean loop, int fadeIn) {
        cur = voices.start(c.sound(), loop, fadeIn, c.volume());
        curCue = c;
        curLoop = loop;
        log.accept((loop ? "loop " : c.kind() == MusicCue.Kind.FINAL ? "final " : "one-shot ") + c.sound() + " starts (fade in " + fadeIn + ")");
    }

    private void fade(int ticks, String why) {
        if (cur == null) return;
        voices.fadeOut(cur, ticks);
        log.accept("fade out " + curCue.sound() + " over " + ticks + " ticks (" + why + ")");
        cur = null;
        curCue = null;
    }
}
