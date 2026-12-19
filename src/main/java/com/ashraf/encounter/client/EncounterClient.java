package com.ashraf.encounter.client;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.core.EncounterEntities;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Client-only setup. Only this package touches client classes. */
@EventBusSubscriber(modid = Encounter.MOD_ID, value = Dist.CLIENT)
public final class EncounterClient {
    private EncounterClient() {}

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        ClientParty.setup();   // party screen: key, snapshots from the server (0.3, D13)
        ClientQuests.setup();   // quest board and quest log: key J, views from the server (0.8, D120, D121)
        ClientDialogue.setup();   // NPC dialogue screen (0.8, D133)
        PvpHud.setup();   // the fight HUD during a match (0.9, D160)
        HudLayout.setup();   // keeps the boss bars, the quest tracker and the fight HUD apart (C255)
        ClientBossTech.setup();   // boss clips, poses, climbing input and stamina bar (0.4)
        if (DevShots.ENABLED) DevShots.register();   // dev only: -Dencounter.shots=true
        if (DevMpPair.ENABLED) DevMpPair.register();   // dev only: -Dencounter.mp=host|guest (tools/mp_pair.py)
    }

    @SubscribeEvent
    public static void keys(net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent event) {
        ClientParty.registerKeys(event);
        ClientQuests.registerKeys(event);
    }

    @SubscribeEvent
    public static void guiLayers(net.neoforged.neoforge.client.event.RegisterGuiLayersEvent event) {
        ClientBossTech.layers(event);
        QuestTracker.layers(event);   // 0.8: tracked quests at the screen edge (D130)
        PvpHud.layers(event);   // 0.9: the fight HUD (D160)
    }

    @SubscribeEvent
    public static void reloadListeners(net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent event) {
        ClientBossTech.reloadListeners(event);
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(EncounterEntities.BOSS.get(), BossRenderer::new);
        event.registerEntityRenderer(com.ashraf.encounter.npc.Npcs.QUEST_GIVER.get(), QuestGiverRenderer::new);   // 0.8 (D132)
        event.registerEntityRenderer(EncounterEntities.PROJECTILE.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
    }
}
