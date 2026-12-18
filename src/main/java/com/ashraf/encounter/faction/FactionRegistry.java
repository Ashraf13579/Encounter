package com.ashraf.encounter.faction;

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

/** Loads factions from datapacks ({@code data/<ns>/encounter/faction/}) on start and on {@code /reload}. */
public final class FactionRegistry extends SimpleJsonResourceReloadListener {
    private static volatile Map<ResourceLocation, FactionDef> factions = Map.of();
    private static volatile Map<ResourceLocation, String> errors = Map.of();

    private FactionRegistry() {
        super(new Gson(), "encounter/faction");
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new FactionRegistry()));
    }

    public static Optional<FactionDef> get(ResourceLocation id) { return Optional.ofNullable(factions.get(id)); }
    public static Map<ResourceLocation, FactionDef> all() { return factions; }
    public static Map<ResourceLocation, String> errors() { return errors; }

    /** Test hook. */
    public static void putForTest(ResourceLocation id, FactionDef d) {
        Map<ResourceLocation, FactionDef> copy = new HashMap<>(factions);
        copy.put(id, d);
        factions = Map.copyOf(copy);
    }

    public static void removeForTest(ResourceLocation id) {
        Map<ResourceLocation, FactionDef> copy = new HashMap<>(factions);
        copy.remove(id);
        factions = Map.copyOf(copy);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, FactionDef> loaded = new HashMap<>();
        Map<ResourceLocation, String> failed = new TreeMap<>();
        files.forEach((id, json) -> FactionDef.CODEC.parse(JsonOps.INSTANCE, json)
                .resultOrPartial(err -> {
                    Encounter.LOG.error("Faction {} is invalid: {}", id, err);
                    failed.put(id, err);
                })
                .ifPresent(def -> loaded.put(id, def)));
        factions = Map.copyOf(loaded);
        errors = Map.copyOf(failed);
        Encounter.LOG.info("Loaded {} faction(s), {} invalid", loaded.size(), failed.size());
    }
}
