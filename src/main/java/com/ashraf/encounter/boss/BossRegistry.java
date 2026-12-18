package com.ashraf.encounter.boss;

import com.ashraf.encounter.Encounter;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/** Loads boss definitions from datapacks on start and on {@code /reload}. Server side only. */
public final class BossRegistry extends SimpleJsonResourceReloadListener {
    private static volatile Map<ResourceLocation, BossDefinition> bosses = Map.of();
    private static volatile Map<ResourceLocation, String> errors = Map.of();

    private BossRegistry() {
        super(new Gson(), "encounter/boss");
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new BossRegistry()));
    }

    public static Optional<BossDefinition> get(ResourceLocation id) {
        return Optional.ofNullable(bosses.get(id));
    }

    /** Test hook: adds or removes a definition without a datapack. */
    public static void putForTest(ResourceLocation id, BossDefinition d) {
        Map<ResourceLocation, BossDefinition> copy = new HashMap<>(bosses);
        copy.put(id, d);
        bosses = Map.copyOf(copy);
    }

    public static void removeForTest(ResourceLocation id) {
        Map<ResourceLocation, BossDefinition> copy = new HashMap<>(bosses);
        copy.remove(id);
        bosses = Map.copyOf(copy);
    }

    /** Boss files that failed to load in the last reload, with the reason. Shown by {@code /encounter errors}. */
    public static Map<ResourceLocation, String> errors() {
        return errors;
    }

    public static Set<ResourceLocation> ids() {
        return bosses.keySet();
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, BossDefinition> loaded = new HashMap<>();
        Map<ResourceLocation, String> failed = new java.util.TreeMap<>();
        files.forEach((id, json) -> BossDefinition.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json)
                .resultOrPartial(err -> {
                    Encounter.LOG.error("Boss {} is invalid: {}", id, err);
                    failed.put(id, err);
                })
                .ifPresent(def -> loaded.put(id, def)));
        bosses = Map.copyOf(loaded);
        errors = Map.copyOf(failed);
        Encounter.LOG.info("Loaded {} boss definition(s), {} invalid", loaded.size(), failed.size());
    }
}
