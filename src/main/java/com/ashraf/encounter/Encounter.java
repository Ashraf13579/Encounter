package com.ashraf.encounter;

import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.command.EncounterCommands;
import com.ashraf.encounter.core.EncounterEntities;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

/**
 * Encounter entry point (both sides). Every feature package registers itself from here with one call,
 * so this class stays a short table of contents. Client-only setup lives in {@code client}.
 */
@Mod(Encounter.MOD_ID)
public final class Encounter {
    public static final String MOD_ID = "encounter";
    public static final Logger LOG = LogUtils.getLogger();

    public Encounter(IEventBus modBus, ModContainer container) {
        LOG.info("Encounter {} loading", container.getModInfo().getVersion());
        com.ashraf.encounter.core.EncounterConfig.register(container);
        EncounterEntities.register(modBus);
        com.ashraf.encounter.core.EncounterItems.register(modBus);   // trophies (0.5, D64)
        com.ashraf.encounter.core.HealthCap.raise();   // bosses above 1024 health (C85)
        BossRegistry.register();
        com.ashraf.encounter.boss.anim.RigRegistry.register();   // server copies of boss rigs (0.4, D41)
        com.ashraf.encounter.boss.BossNet.register(modBus);   // boss poses, climb HUD and grab (0.4)
        com.ashraf.encounter.boss.climb.Climbing.register();   // climbing on bosses (0.4, D31, D44)
        com.ashraf.encounter.boss.BossSpawners.register();
        EncounterCommands.register();
        com.ashraf.encounter.party.Parties.register(modBus);   // parties, friendly fire (0.2, D6, D7); screen, XP, perks (0.3, D13 to D16)
        com.ashraf.encounter.faction.Factions.register(modBus);   // alignment points and tiers (0.2, D10)
        com.ashraf.encounter.music.BossMusic.register(modBus, container);   // boss music and the Music Triggers bridge (0.4, D39, D50 to D59)
        com.ashraf.encounter.quest.Quests.register(modBus);   // quests, quest boards and the quest log (0.8, D110 to D129)
        com.ashraf.encounter.npc.Npcs.register(modBus);   // 0.8: quest givers and dialogue (D132)
        com.ashraf.encounter.pvp.Pvp.register(modBus);   // 0.9: PvP matches, arenas and modes (D150 to D162)
    }

    /** {@code encounter:<path>} */
    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
