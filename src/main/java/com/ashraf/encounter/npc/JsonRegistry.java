package com.ashraf.encounter.npc;

import com.ashraf.encounter.Encounter;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/** A datapack folder of one JSON kind (dialogues, NPC presets), loaded strictly: a file with any error is skipped and listed. */
public final class JsonRegistry<T> extends SimpleJsonResourceReloadListener {
    private final Codec<T> codec;
    private final String what;
    private volatile Map<ResourceLocation, T> values = Map.of();
    private volatile Map<ResourceLocation, String> errors = Map.of();

    public JsonRegistry(String folder, Codec<T> codec, String what) {
        super(new Gson(), folder);
        this.codec = codec;
        this.what = what;
    }

    public Optional<T> get(ResourceLocation id) { return id == null ? Optional.empty() : Optional.ofNullable(values.get(id)); }
    public Optional<T> get(String id) { return get(ResourceLocation.tryParse(id)); }
    public Map<ResourceLocation, T> all() { return values; }
    public Map<ResourceLocation, String> errors() { return errors; }

    /** Test hooks. */
    public void putForTest(ResourceLocation id, T v) {
        Map<ResourceLocation, T> copy = new HashMap<>(values);
        copy.put(id, v);
        values = Map.copyOf(copy);
    }

    public void removeForTest(ResourceLocation id) {
        Map<ResourceLocation, T> copy = new HashMap<>(values);
        copy.remove(id);
        values = Map.copyOf(copy);
    }

    /** Parses one JSON text with this registry's codec: the value, or throws with the error (tests and commands). */
    public T parse(JsonElement json) {
        var r = codec.parse(JsonOps.INSTANCE, json);
        if (r.error().isPresent()) throw new IllegalArgumentException(r.error().get().message());
        return r.result().orElseThrow();
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, T> loaded = new HashMap<>();
        Map<ResourceLocation, String> failed = new TreeMap<>();
        files.forEach((id, json) -> {
            var r = codec.parse(JsonOps.INSTANCE, json);
            if (r.error().isPresent()) {
                String err = r.error().get().message();
                Encounter.LOG.error("{} {} is invalid: {}", what, id, err);
                failed.put(id, err);
            } else r.result().ifPresent(v -> loaded.put(id, v));
        });
        values = Map.copyOf(loaded);
        errors = Map.copyOf(failed);
        Encounter.LOG.info("Loaded {} {}(s), {} invalid", loaded.size(), what, failed.size());
    }
}
