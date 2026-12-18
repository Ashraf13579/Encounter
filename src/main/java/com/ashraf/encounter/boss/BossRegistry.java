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

    public static Set<ResourceLocation> ids() {
        return bosses.keySet();
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, BossDefinition> loaded = new HashMap<>();
        files.forEach((id, json) -> BossDefinition.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json)
                .resultOrPartial(err -> Encounter.LOG.error("Boss {} is invalid: {}", id, err))
                .ifPresent(def -> loaded.put(id, def)));
        bosses = Map.copyOf(loaded);
        Encounter.LOG.info("Loaded {} boss definition(s)", loaded.size());
    }
}
