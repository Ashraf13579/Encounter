package com.ashraf.encounter.music;

/**
 * Timing rules of boss music (D52 to D55). Pure logic, no Minecraft imports. All times in ticks unless named otherwise.
 */
public final class MusicTiming {
    private MusicTiming() {}

    /** The current phase is sent again (built-in loop and Music Triggers phase event) this often during a fight: 10 s (D39). */
    public static final int REFIRE_TICKS = 200;
    /** Who hears the fight is checked this often: newcomers get the loop, leavers a fade out. */
    public static final int LISTENER_TICKS = 20;
    /** A client fades its loop out when the server has said nothing about it for this long (server stopped, packet lost): 30 s. */
    public static final int KEEP_TICKS = 600;
    /** A one-shot cuts the loop with this short fade. */
    public static final int CUT_TICKS = 10;
    /** A loop that something else stopped (another mod cleared the music channel) is not restarted for this long. */
    public static final int BACKOFF_TICKS = 100;
    /** Music Triggers keeps the music channel this long after its song ends (its VANILLA_GRACE_MS): we wait as long (D54). */
    public static final long MT_GRACE_MS = 20_000L;

    /** Is a refire due at {@code now}, given the last one at {@code last} (negative = never)? */
    public static boolean refireDue(long now, long last) {
        return last < 0 || now - last >= REFIRE_TICKS;
    }

    /** Has the loop gone quiet on the server's side ({@code lastHeard} = the tick of the last cue)? */
    public static boolean silent(long now, long lastHeard) {
        return now - lastHeard > KEEP_TICKS;
    }

    /**
     * Volume of a track {@code age} ticks after it started with a fade in of {@code fadeIn} ticks, at {@code target} volume, and while
     * fading out with {@code outLeft} of {@code outLen} ticks left ({@code outLen} 0 = not fading). Never below 0.01 while it plays
     * (0 would make the sound engine drop the sound), 0 once a fade out is over.
     */
    public static float volume(int age, int fadeIn, float target, int outLeft, int outLen) {
        float v = fadeIn > 0 ? Math.min(1.0F, age / (float) fadeIn) : 1.0F;
        if (outLen > 0) {
            if (outLeft <= 0) return 0.0F;
            v *= Math.min(1.0F, outLeft / (float) outLen);
        }
        return Math.max(0.01F, v * Math.max(0.0F, Math.min(1.0F, target)));
    }
}
