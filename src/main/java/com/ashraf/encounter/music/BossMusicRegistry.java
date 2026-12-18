package com.ashraf.encounter.music;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.BossRegistry;
import com.ashraf.encounter.boss.PhaseDef;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Loads {@code data/<ns>/encounter/boss_music/*.json} on start and on {@code /reload} (D50). A file that fails to parse is not used
 * (shown by {@code /encounter music errors}); a file whose boss or phase ids do not exist is used but listed there too (D57).
 */
public final class BossMusicRegistry extends SimpleJsonResourceReloadListener {
    private static volatile Map<ResourceLocation, BossMusicDef> music = Map.of();
    private static volatile Map<ResourceLocation, String> errors = Map.of();

    BossMusicRegistry() {
        super(new Gson(), "encounter/boss_music");
    }

    public static Optional<BossMusicDef> get(ResourceLocation bossId) {
        return Optional.ofNullable(music.get(bossId));
    }

    public static Map<ResourceLocation, BossMusicDef> all() { return music; }

    /** Test hook: adds or removes a music file without a datapack. */
    public static void putForTest(ResourceLocation id, BossMusicDef d) {
        Map<ResourceLocation, BossMusicDef> copy = new HashMap<>(music);
        if (d == null) copy.remove(id);
        else copy.put(id, d);
        music = Map.copyOf(copy);
    }

    /**
     * Files that failed to load, plus loaded files that name a boss or phases that do not exist. Checked now, not at reload, because the
     * boss files reload in the same pass and may come after this listener.
     */
    public static Map<ResourceLocation, String> errors() {
        Map<ResourceLocation, String> out = new TreeMap<>(errors);
        music.forEach((id, d) -> {
            Optional<BossDefinition> boss = BossRegistry.get(id);
            if (boss.isEmpty()) {
                out.put(id, "no boss file encounter/boss/" + id.getPath() + ".json in namespace " + id.getNamespace() + " (the music file must have the boss's id)");
                return;
            }
            List<String> unknown = d.unknownPhases(boss.get().phases().stream().map(PhaseDef::id).toList());
            if (!unknown.isEmpty()) out.put(id, "phases " + unknown + " are not phases of this boss (it has "
                    + boss.get().phases().stream().map(PhaseDef::id).toList() + ")");
        });
        return out;
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, BossMusicDef> loaded = new HashMap<>();
        Map<ResourceLocation, String> failed = new TreeMap<>();
        files.forEach((id, json) -> {
            var result = BossMusicDef.CODEC.parse(JsonOps.INSTANCE, json);
            result.error().ifPresentOrElse(err -> {   // any error: the file is not used (no half-read music)
                Encounter.LOG.error("Boss music {} is invalid: {}", id, err.message());
                failed.put(id, err.message());
            }, () -> loaded.put(id, result.getOrThrow()));
        });
        music = Map.copyOf(loaded);
        errors = Map.copyOf(failed);
        Encounter.LOG.info("Loaded {} boss music file(s), {} invalid", loaded.size(), failed.size());
    }
}
