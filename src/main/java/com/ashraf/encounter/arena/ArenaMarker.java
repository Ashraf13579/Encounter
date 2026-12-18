package com.ashraf.encounter.arena;

import java.util.regex.Pattern;

/**
 * Pure: reads the text of an arena's data marker (D79). A structure block in DATA mode whose metadata is
 * {@code encounter:boss <boss id>} (for example {@code encounter:boss encounter:hollow_king}) marks where a placed boss stands.
 * Anything else is not ours (vanilla and other mods use data markers too) and is left alone.
 */
public final class ArenaMarker {
    private ArenaMarker() {}

    public static final String BOSS = "encounter:boss";
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    /** The boss id of a boss marker, or null when the text is not a well-formed boss marker. */
    public static String bossOf(String metadata) {
        if (metadata == null) return null;
        String[] words = metadata.trim().split("\\s+");
        if (words.length != 2 || !words[0].equals(BOSS)) return null;
        return ID.matcher(words[1]).matches() ? words[1] : null;
    }
}
