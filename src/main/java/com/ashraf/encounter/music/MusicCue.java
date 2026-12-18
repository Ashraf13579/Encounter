package com.ashraf.encounter.music;

/**
 * One instruction from the server to a client's boss music (pure, no Minecraft imports; {@link MusicPayload} carries it).
 * {@code sound} is a sound event id from a resource pack ({@code encounter:music.test_warden.siege}); empty for STOP.
 */
public record MusicCue(Kind kind, String sound, int fadeIn, int fadeOut, float volume) {

    public enum Kind {
        /** Loop this track for the current phase (sent again every {@link MusicTiming#REFIRE_TICKS}; the same track keeps playing).
         *  An empty sound: this phase has no loop (a playing loop fades out, a playing one-shot finishes). */
        LOOP,
        /** Play once over a short cut of the loop (intro, phase enter); the loop comes back after it. */
        ONESHOT,
        /** Play once and end the music (defeated): no loop afterwards. */
        FINAL,
        /** Fade out and end the music (wipe, left the arena, boss gone). */
        STOP;

        public static Kind of(int ordinal) {
            Kind[] all = values();
            return ordinal >= 0 && ordinal < all.length ? all[ordinal] : STOP;
        }
    }

    public static final int MAX_SOUND = 256;
    public static final int MAX_FADE = 1200;

    /** Clamped copy: a client never trusts lengths, fades or volumes from the wire. */
    public MusicCue clamped() {
        String s = sound == null ? "" : sound.length() > MAX_SOUND ? sound.substring(0, MAX_SOUND) : sound;
        return new MusicCue(kind == null ? Kind.STOP : kind, s, Math.max(0, Math.min(MAX_FADE, fadeIn)), Math.max(0, Math.min(MAX_FADE, fadeOut)),
                Float.isNaN(volume) ? 1.0F : Math.max(0.0F, Math.min(1.0F, volume)));
    }

    public static MusicCue stop(int fadeOut) {
        return new MusicCue(Kind.STOP, "", 0, fadeOut, 1.0F);
    }
}
