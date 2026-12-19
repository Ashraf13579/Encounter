package com.ashraf.encounter.quest;

import com.ashraf.encounter.Encounter;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/** Loads quests (D110) from datapacks ({@code data/<ns>/encounter/quest/}) on start and on {@code /reload}. */
public final class QuestRegistry extends SimpleJsonResourceReloadListener {
    private static volatile Map<ResourceLocation, QuestDef> quests = Map.of();
    private static volatile Map<ResourceLocation, String> errors = Map.of();

    private QuestRegistry() {
        super(new Gson(), "encounter/quest");
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new QuestRegistry()));
    }

    public static Optional<QuestDef> get(ResourceLocation id) { return Optional.ofNullable(quests.get(id)); }
    public static Map<ResourceLocation, QuestDef> all() { return quests; }
    public static Map<ResourceLocation, String> errors() { return errors; }

    /** Test hook. */
    public static void putForTest(ResourceLocation id, QuestDef d) {
        Map<ResourceLocation, QuestDef> copy = new HashMap<>(quests);
        copy.put(id, d);
        quests = Map.copyOf(copy);
    }

    public static void removeForTest(ResourceLocation id) {
        Map<ResourceLocation, QuestDef> copy = new HashMap<>(quests);
        copy.remove(id);
        quests = Map.copyOf(copy);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, QuestDef> loaded = new HashMap<>();
        Map<ResourceLocation, String> failed = new TreeMap<>();
        files.forEach((id, json) -> {   // all or nothing: a half-read quest could silently lose a stage
            var r = QuestDef.CODEC.parse(JsonOps.INSTANCE, json);
            if (r.error().isPresent()) {
                String err = r.error().get().message();
                Encounter.LOG.error("Quest {} is invalid: {}", id, err);
                failed.put(id, err);
            } else r.result().ifPresent(def -> loaded.put(id, def));
        });
        loaded.forEach((id, def) -> {   // loaded, but pointing at something that is not there: listed so authors see it
            String w = QuestChecks.warning(def, loaded.keySet().stream().map(ResourceLocation::toString).collect(java.util.stream.Collectors.toSet()),
                    item -> { ResourceLocation r = ResourceLocation.tryParse(item); return r != null && net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(r); });
            if (w != null) {
                Encounter.LOG.warn("Quest {}: {}", id, w);
                failed.put(id, "loaded, but " + w);
            }
        });
        quests = Map.copyOf(loaded);
        errors = Map.copyOf(failed);
        Encounter.LOG.info("Loaded {} quest(s), {} with problems", loaded.size(), failed.size());
    }
}
