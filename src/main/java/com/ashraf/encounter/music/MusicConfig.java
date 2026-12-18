package com.ashraf.encounter.music;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * CLIENT settings ({@code config/encounter-client.toml}), D56: each player decides for themself. The spec is plain data, so this class
 * is safe on a dedicated server (the CLIENT file is simply never loaded there).
 */
public final class MusicConfig {
    private MusicConfig() {}

    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();
    public static final ModConfigSpec.BooleanValue BOSS_MUSIC = B.comment(
                    "Play the bosses' built-in music during a fight (on the Music volume slider).",
                    "Turn off to hear only your own music, or only what a Music Triggers server plays.")
            .define("music.bossMusic", true);
    public static final ModConfigSpec.BooleanValue YIELD_TO_MUSIC_TRIGGERS = B.comment(
                    "While the Music Triggers mod plays a song for you, the built-in boss music fades out and waits (D54).",
                    "Turn off only if you want both at once (they will then fight over the music channel).")
            .define("music.yieldToMusicTriggers", true);
    public static final ModConfigSpec SPEC = B.build();

    static void register(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, SPEC);
    }

    public static boolean bossMusic() {
        try {
            return BOSS_MUSIC.get();
        } catch (IllegalStateException notLoaded) {
            return BOSS_MUSIC.getDefault();
        }
    }

    public static boolean yieldToMusicTriggers() {
        try {
            return YIELD_TO_MUSIC_TRIGGERS.get();
        } catch (IllegalStateException notLoaded) {
            return YIELD_TO_MUSIC_TRIGGERS.getDefault();
        }
    }
}
