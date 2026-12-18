package com.ashraf.encounter.party;

import com.ashraf.encounter.Encounter;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * Loads {@code data/<ns>/encounter/party/progression.json} on start and on {@code /reload} (D14). A datapack's own namespace wins
 * over the mod's built-in {@code encounter:progression}; with several, the first by id wins and the others are reported (D20).
 * Errors show in {@code /encounter errors}. Without any valid file parties have no levels and earn no XP.
 */
public final class ProgressionRegistry extends SimpleJsonResourceReloadListener {
    private static volatile PartyProgression loaded = PartyProgression.NONE;
    private static volatile PartyProgression override;
    private static volatile ResourceLocation source;
    private static volatile Map<ResourceLocation, String> errors = Map.of();
    private static final java.util.concurrent.atomic.AtomicBoolean CHANGED = new java.util.concurrent.atomic.AtomicBoolean();

    /** True once after each (re)load, so snapshots can be pushed with the new numbers. */
    static boolean takeChanged() { return CHANGED.getAndSet(false); }

    private ProgressionRegistry() {
        super(new Gson(), "encounter/party");
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new ProgressionRegistry()));
    }

    /** The progression in use (a test override, else the loaded file). */
    public static PartyProgression current() {
        PartyProgression o = override;
        return o != null ? o : loaded;
    }

    /** What the datapacks gave, ignoring any test override. */
    public static PartyProgression loaded() { return loaded; }
    public static ResourceLocation source() { return source; }
    public static Map<ResourceLocation, String> errors() { return errors; }

    /** Test hook: GameTests set one shared progression with known numbers. Null restores the loaded one. */
    public static void overrideForTest(PartyProgression p) { override = p; }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, String> failed = new TreeMap<>();
        Map<ResourceLocation, PartyProgression> ok = new TreeMap<>();
        files.forEach((id, json) -> {
            if (!id.getPath().equals("progression")) {
                failed.put(id, "only progression.json is read in encounter/party/");
                return;
            }
            var parsed = PartyProgression.CODEC.parse(JsonOps.INSTANCE, json);
            if (parsed.error().isPresent()) {   // a partial result (one bad perk dropped) is not used: the file counts as failed (review C29)
                failed.put(id, parsed.error().get().message());
                return;
            }
            parsed.result().ifPresent(p -> {
                String bad = unknownEffect(p);
                if (bad != null) failed.put(id, "unknown aura effect '" + bad + "'");
                else ok.put(id, p);
            });
        });
        ResourceLocation builtIn = Encounter.id("progression");
        ResourceLocation pick = ok.keySet().stream().filter(k -> !k.equals(builtIn)).findFirst().orElse(ok.containsKey(builtIn) ? builtIn : null);
        for (ResourceLocation other : ok.keySet()) {
            if (!other.equals(pick) && !other.equals(builtIn)) failed.put(other, "ignored: " + pick + " is used (only one progression file applies)");
        }
        loaded = pick == null ? PartyProgression.NONE : ok.get(pick);
        CHANGED.set(true);
        source = pick;
        errors = Map.copyOf(failed);
        failed.forEach((id, err) -> Encounter.LOG.error("Party progression {}: {}", id, err));
        Encounter.LOG.info("Party progression: {} ({} levels)", pick == null ? "none (no XP, no perks)" : pick, loaded.maxLevel());
    }

    /** The first aura effect id that is not a registered mob effect, or null. */
    private static String unknownEffect(PartyProgression p) {
        for (PartyProgression.Level l : p.levels()) {
            for (PartyProgression.PerkDef perk : l.perks()) {
                if (!perk.type().equals("aura")) continue;
                ResourceLocation id = ResourceLocation.tryParse(perk.effect());
                if (id == null || !BuiltInRegistries.MOB_EFFECT.containsKey(id)) return perk.effect();
            }
        }
        return null;
    }
}
