package com.ashraf.encounter.core;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Settings. SERVER ({@code serverconfig/encounter-server.toml} in each world): party size, party quest range. COMMON ({@code config/encounter-common.toml}):
 * the short {@code /party} command. Gameplay numbers live in datapack JSON; these are server rules.
 */
public final class EncounterConfig {
    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();

    public static final ModConfigSpec.IntValue PARTY_MAX_SIZE = B.comment("Most players in one party (D6: 6 matches the Fantasia boss scaling).")
            .defineInRange("party.maxSize", 6, 2, 32);
    public static final ModConfigSpec.IntValue QUEST_PARTY_RANGE = B.comment(
            "Party quests (0.8, D127): when above 0, only members in the same dimension and within this many blocks of the member who",
            "finishes a party quest are rewarded (offline members get nothing), and carried items count only within this range.",
            "0 = no limit (the default, for maps). A quest's own party_range, when set, is used instead.")
            .defineInRange("quests.partyRange", 0, 0, 100_000);
    public static final ModConfigSpec SPEC = B.build();

    // A COMMON (startup) setting: commands are registered while the server loads, BEFORE per-world SERVER configs exist (review C25),
    // so a SERVER setting here would always read its default.
    private static final ModConfigSpec.Builder C = new ModConfigSpec.Builder();
    public static final ModConfigSpec.BooleanValue PARTY_SHORT_COMMAND = C.comment("Also register /party as a short form of /encounter party. Turn off if another mod uses /party.")
            .define("party.shortCommand", true);
    public static final ModConfigSpec COMMON_SPEC = C.build();

    private EncounterConfig() {}

    public static void register(ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, SPEC);
        container.registerConfig(ModConfig.Type.COMMON, COMMON_SPEC);
    }

    /** Safe to call before the config is loaded (early commands, tests): falls back to the default. */
    public static int partyMaxSize() {
        try {
            return PARTY_MAX_SIZE.get();
        } catch (IllegalStateException notLoaded) {
            return PARTY_MAX_SIZE.getDefault();
        }
    }

    public static int questPartyRange() {
        try {
            return QUEST_PARTY_RANGE.get();
        } catch (IllegalStateException notLoaded) {
            return QUEST_PARTY_RANGE.getDefault();
        }
    }

    public static boolean partyShortCommand() {
        try {
            return PARTY_SHORT_COMMAND.get();
        } catch (IllegalStateException notLoaded) {
            return PARTY_SHORT_COMMAND.getDefault();
        }
    }
}
