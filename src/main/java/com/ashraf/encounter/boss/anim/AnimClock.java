package com.ashraf.encounter.boss.anim;

/**
 * Pure logic: which clip a boss is playing and how far in, decided by the SERVER (D33, D40). A boss has a base loop (idle or walk)
 * and at most one action clip on top (a windup, a release, hit, phase enter, death). The action is synced to clients as one short
 * string ({@link #encode()}); every new action gets a new sequence number, so the same clip twice in a row still restarts.
 * The server uses the same clock to pose bones for hitbox parts and climb points, so what clients play and what the server
 * computes start on the same tick.
 */
public final class AnimClock {
    /** Longest clip name on the wire. */
    public static final int MAX_NAME = 64;
    /** Longest action the server will time (10 minutes); a hold clip has no end. */
    public static final int MAX_TICKS = 12000;

    /** A synced action: {@code durationTicks} is how long it should take (the client scales the clip's speed to fit), 0 = its own length. */
    public record Action(String clip, int seq, int durationTicks, boolean hold) {
        public static final Action NONE = new Action("", 0, 0, false);
        public boolean none() { return clip.isEmpty(); }
    }

    private String base = "";
    private long baseStart;
    private double baseSpeed = 1.0;

    private String action = "";
    private long actionStart;
    private int actionTicks;
    private double actionSpeed = 1.0;
    private boolean hold;
    private int seq;

    /** Sets the base loop; restarts its clock only when the clip changes. */
    public void setBase(String clip, long now, double speed) {
        if (clip == null) clip = "";
        if (!clip.equals(base)) {
            base = clip;
            baseStart = now;
        }
        baseSpeed = speed <= 0 ? 1.0 : speed;
    }

    public String base() { return base; }

    /**
     * Starts an action clip. {@code durationTicks} 0 means the clip's own length ({@code clipSeconds}); otherwise the clip is sped up
     * or slowed down to last exactly that long (a windup fits the ability's telegraph). {@code clipSeconds} 0 or less means unknown
     * (no rig on the server): the action then lasts {@code durationTicks}, or 20 ticks.
     */
    public int play(String clip, long now, int durationTicks, double clipSeconds, boolean hold) {
        if (clip == null || clip.isEmpty()) {
            stop();
            return seq;
        }
        action = clip.length() > MAX_NAME ? clip.substring(0, MAX_NAME) : clip;
        actionStart = now;
        int natural = clipSeconds > 0 ? (int) Math.ceil(clipSeconds * 20.0) : 20;
        actionTicks = Math.max(1, Math.min(MAX_TICKS, durationTicks > 0 ? durationTicks : natural));
        actionSpeed = clipSeconds > 0 ? clipSeconds * 20.0 / actionTicks : 1.0;
        this.hold = hold;
        seq = (seq + 1) & 0x3fffffff;
        lastSent = new Action(action, seq, durationTicks > 0 ? actionTicks : 0, hold);
        return seq;
    }

    /** Ends any action now (an ability cut short by a phase change, a reset); clients go back to the base loop. */
    public void stop() {
        if (action.isEmpty()) return;
        action = "";
        hold = false;
        seq = (seq + 1) & 0x3fffffff;
        lastSent = new Action("", seq, 0, false);
    }

    private Action lastSent = Action.NONE;

    public Action current() { return lastSent; }

    public boolean actionActive(long now) {
        return !action.isEmpty() && (hold || now - actionStart < actionTicks);
    }

    public String action() { return action; }

    /** Ticks since the current action started (0 when there is none). */
    public long actionAge(long now) { return action.isEmpty() ? 0 : now - actionStart; }

    /** The clip and time (seconds) to pose at {@code now}: the action while it plays, otherwise the base loop. Null clip = rest. */
    public Rig.Clip clipAt(Rig rig, long now, double[] secondsOut) {
        if (rig == null) return null;
        if (actionActive(now)) {
            Rig.Clip c = rig.clip(action);
            if (c != null) {
                secondsOut[0] = Math.min(c.length(), Math.max(0, now - actionStart) * actionSpeed / 20.0);
                return c;
            }
            return null;   // an action the rig does not have: the client skips it too, and GeckoLib shows the rest pose meanwhile
        }
        Rig.Clip c = rig.clip(base);
        if (c == null) return null;
        double t = Math.max(0, now - baseStart) * baseSpeed / 20.0;
        secondsOut[0] = c.length() <= 0 ? 0 : c.loop() == Rig.Loop.LOOP ? t % c.length() : Math.min(t, c.length());
        return c;
    }

    /** {@code clip|seq|durationTicks|hold}, what the entity syncs. */
    public String encode() {
        Action a = lastSent;
        return a.clip() + "|" + a.seq() + "|" + a.durationTicks() + "|" + (a.hold() ? 1 : 0);
    }

    /** Reads a synced action; anything malformed is {@link Action#NONE} (a bad string never crashes a client). */
    public static Action decode(String s) {
        if (s == null || s.isEmpty()) return Action.NONE;
        String[] f = s.split("\\|", -1);
        if (f.length != 4 || f[0].length() > MAX_NAME) return Action.NONE;
        try {
            int seq = Integer.parseInt(f[1]);
            int dur = Integer.parseInt(f[2]);
            if (dur < 0 || dur > MAX_TICKS) dur = 0;
            return new Action(f[0], seq, dur, "1".equals(f[3]));
        } catch (NumberFormatException bad) {
            return Action.NONE;
        }
    }
}
