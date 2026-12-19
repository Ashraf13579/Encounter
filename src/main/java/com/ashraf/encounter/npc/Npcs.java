package com.ashraf.encounter.npc;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.dialogue.DialogueDef;
import com.ashraf.encounter.dialogue.DialogueServer;
import com.ashraf.encounter.quest.QuestRegistry;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Quest givers and dialogue (0.8, D132 to D139): the entity, the two data folders, commands, the dialogue server. */
public final class Npcs {
    private Npcs() {}

    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Encounter.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<QuestGiverEntity>> QUEST_GIVER = ENTITIES.register("quest_giver",
            () -> EntityType.Builder.<QuestGiverEntity>of(QuestGiverEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.95F)
                    .clientTrackingRange(10)
                    .build("quest_giver"));

    /** {@code data/<ns>/encounter/dialogue} (D133) and {@code data/<ns>/encounter/npc} (D132). */
    public static final JsonRegistry<DialogueDef> DIALOGUES = new JsonRegistry<>("encounter/dialogue", DialogueDef.CODEC, "dialogue");
    public static final JsonRegistry<NpcDef> PRESETS = new JsonRegistry<>("encounter/npc", NpcDef.CODEC, "NPC preset");

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent e) -> e.put(QUEST_GIVER.get(), QuestGiverEntity.attributes().build()));
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> {
            e.addListener(DIALOGUES);
            e.addListener(PRESETS);
        });
        NpcCommands.register();
        DialogueServer.register(modBus);
    }

    /**
     * Every problem with dialogue and NPC files: parse errors, and files that loaded but point at something that is not there
     * (a preset's dialogue; a dialogue's quests), found now so the order of loading does not matter.
     */
    public static Map<String, String> problems() {
        Map<String, String> out = new TreeMap<>();
        DIALOGUES.errors().forEach((id, e) -> out.put("dialogue " + id, e));
        PRESETS.errors().forEach((id, e) -> out.put("NPC preset " + id, e));
        PRESETS.all().forEach((id, d) -> {
            if (!d.dialogue().isEmpty() && DIALOGUES.get(d.dialogue()).isEmpty())
                out.put("NPC preset " + id, "loaded, but its dialogue " + d.dialogue() + " does not exist");
        });
        DIALOGUES.all().forEach((id, d) -> {
            for (DialogueDef.Node n : d.nodes().values()) {
                for (DialogueDef.Choice c : n.choices()) {
                    for (DialogueDef.Action a : c.actions())
                        if (!a.quest().isEmpty() && QuestRegistry.get(ResourceLocation.tryParse(a.quest())).isEmpty())
                            out.put("dialogue " + id, "loaded, but it names quest " + a.quest() + ", which does not exist");
                    for (DialogueDef.QuestState q : c.condition().quests())
                        if (QuestRegistry.get(ResourceLocation.tryParse(q.id())).isEmpty())
                            out.put("dialogue " + id, "loaded, but it names quest " + q.id() + ", which does not exist");
                }
                for (DialogueDef.Redirect r : n.redirect())
                    for (DialogueDef.QuestState q : r.condition().quests())
                        if (QuestRegistry.get(ResourceLocation.tryParse(q.id())).isEmpty())
                            out.put("dialogue " + id, "loaded, but it names quest " + q.id() + ", which does not exist");
            }
        });
        return out;
    }
}
