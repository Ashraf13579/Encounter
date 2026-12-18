package com.ashraf.encounter.music;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Music Triggers event names (D39, D51). Pure logic, no Minecraft imports. These names are a PLAYER CONTRACT: admins pick them in
 * the Music Triggers GUI, so add new ones, never rename.
 * <ul>
 * <li>per boss: {@code encounter:<boss>_start}, {@code _phase_<phase id>}, {@code _defeated}, {@code _wiped};</li>
 * <li>any boss: {@code encounter:boss_start}, {@code encounter:boss_defeated}, {@code encounter:boss_wiped};</li>
 * <li>{@code encounter:party_level_up}, {@code encounter:tier_<faction>_<tier>}.</li>
 * </ul>
 * {@code <boss>} and {@code <faction>} are the file's path for the {@code encounter} namespace ({@code test_warden}) and
 * {@code <namespace>_<path>} for any other ({@code mypack_dragon}), with {@code /} turned into {@code _} (D51).
 */
public final class MusicNames {
    private MusicNames() {}

    public static final String PREFIX = "encounter:";
    public static final String BOSS_START = PREFIX + "boss_start";
    public static final String BOSS_DEFEATED = PREFIX + "boss_defeated";
    public static final String BOSS_WIPED = PREFIX + "boss_wiped";
    public static final String PARTY_LEVEL_UP = PREFIX + "party_level_up";

    /** Lower case; anything but a-z, 0-9, '_', '-' and '.' becomes '_'. */
    public static String clean(String s) {
        if (s == null) return "";
        String l = s.toLowerCase(Locale.ROOT);
        StringBuilder b = new StringBuilder(l.length());
        for (int i = 0; i < l.length(); i++) {
            char c = l.charAt(i);
            b.append((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-' || c == '.' ? c : '_');
        }
        return b.toString();
    }

    /** The {@code <boss>} / {@code <faction>} part of a name for the file {@code namespace:path}. */
    public static String key(String namespace, String path) {
        String p = clean(path.replace('/', '_'));
        return "encounter".equals(namespace) ? p : clean(namespace) + "_" + p;
    }

    public static String start(String boss) { return PREFIX + boss + "_start"; }
    public static String phase(String boss, String phaseId) { return PREFIX + boss + "_phase_" + clean(phaseId); }
    public static String defeated(String boss) { return PREFIX + boss + "_defeated"; }
    public static String wiped(String boss) { return PREFIX + boss + "_wiped"; }
    public static String tier(String faction, String tier) { return PREFIX + "tier_" + faction + "_" + clean(tier); }

    /** Every name one boss can fire (for registration at server start). */
    public static List<String> forBoss(String boss, List<String> phaseIds) {
        List<String> out = new ArrayList<>();
        out.add(start(boss));
        for (String p : phaseIds) out.add(phase(boss, p));
        out.add(defeated(boss));
        out.add(wiped(boss));
        return out;
    }

    /** The names that do not depend on data files. */
    public static List<String> fixed() {
        return List.of(BOSS_START, BOSS_DEFEATED, BOSS_WIPED, PARTY_LEVEL_UP);
    }
}
