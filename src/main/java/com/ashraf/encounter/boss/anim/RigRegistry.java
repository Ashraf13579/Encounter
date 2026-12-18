package com.ashraf.encounter.boss.anim;

import com.ashraf.encounter.Encounter;
import com.ashraf.encounter.boss.BossDefinition;
import com.ashraf.encounter.boss.PartDef;
import com.ashraf.encounter.boss.climb.GripDef;
import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * The server's copies of boss models (D41): {@code data/<ns>/encounter/rig/<path>.geo.json} and {@code <path>.animation.json}, the
 * same files as the client's {@code assets/<ns>/geo/entity/<path>.geo.json} and {@code animations/entity/<path>.animation.json}.
 * A dedicated server has no assets (they are client resources), so a boss whose parts or grips follow bones, or whose death and windup
 * times should come from its clips, needs this copy. Loaded on start and on {@code /reload}.
 */
public final class RigRegistry extends SimplePreparableReloadListener<Map<ResourceLocation, Rig>> {
    private static final String FOLDER = "encounter/rig";
    private static volatile Map<ResourceLocation, Rig> rigs = Map.of();
    private static volatile Map<ResourceLocation, String> errors = Map.of();

    private RigRegistry() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new RigRegistry()));
    }

    public static Optional<Rig> get(ResourceLocation id) {
        return id == null ? Optional.empty() : Optional.ofNullable(rigs.get(id));
    }

    public static Optional<Rig> forBoss(BossDefinition d) {
        return get(ResourceLocation.tryParse(d.rigId()));
    }

    /** Rig files that failed to load (or loaded with warnings), for {@code /encounter errors}. */
    public static Map<ResourceLocation, String> errors() { return errors; }

    /** Test hook. */
    public static void putForTest(ResourceLocation id, Rig rig) {
        Map<ResourceLocation, Rig> copy = new HashMap<>(rigs);
        copy.put(id, rig);
        rigs = Map.copyOf(copy);
    }

    /**
     * What is wrong between a boss and its rig: a bone-attached part or grip without a rig on the server, or a bone the rig does not
     * have. Such a part or grip falls back to its offset from the boss's feet. Empty when all is well.
     */
    public static List<String> problems(BossDefinition d) {
        List<String> out = new ArrayList<>();
        if (!d.usesBones()) return out;
        Rig rig = forBoss(d).orElse(null);
        if (rig == null) {
            out.add("parts or climb points follow bones, but the server has no rig " + d.rigId() + " (data/<ns>/" + FOLDER + "/<path>.geo.json)");
            return out;
        }
        for (PartDef p : d.parts()) if (!p.bone().isEmpty() && rig.bone(p.bone()) < 0) out.add("part " + p.id() + ": rig " + d.rigId() + " has no bone " + p.bone());
        for (GripDef g : d.climb().points()) if (!g.bone().isEmpty() && rig.bone(g.bone()) < 0) out.add("climb point " + g.id() + ": rig " + d.rigId() + " has no bone " + g.bone());
        return out;
    }

    @Override
    protected Map<ResourceLocation, Rig> prepare(ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, Rig> loaded = new HashMap<>();
        Map<ResourceLocation, String> failed = new TreeMap<>();
        Map<ResourceLocation, Resource> geos = manager.listResources(FOLDER, rl -> rl.getPath().endsWith(".geo.json"));
        geos.forEach((file, res) -> {
            String path = file.getPath().substring(FOLDER.length() + 1, file.getPath().length() - ".geo.json".length());
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(file.getNamespace(), path);
            try {
                String geo = read(res);
                ResourceLocation animFile = ResourceLocation.fromNamespaceAndPath(file.getNamespace(), FOLDER + "/" + path + ".animation.json");
                Optional<Resource> anim = manager.getResource(animFile);
                Rig rig = Rig.parse(geo, anim.isPresent() ? read(anim.get()) : null);
                loaded.put(id, rig);
                if (!rig.warnings().isEmpty()) {
                    Encounter.LOG.warn("Rig {}: {}", id, rig.warnings());
                    failed.put(id, "loaded with warnings: " + String.join("; ", rig.warnings().subList(0, Math.min(5, rig.warnings().size()))));
                }
            } catch (IOException | RuntimeException bad) {
                Encounter.LOG.error("Rig {} is invalid: {}", id, bad.toString());
                failed.put(id, bad.getMessage() == null ? bad.toString() : bad.getMessage());
            }
        });
        errors = Map.copyOf(failed);
        return loaded;
    }

    private static String read(Resource res) throws IOException {
        try (BufferedReader r = res.openAsReader()) {
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[8192];
            for (int n; (n = r.read(buf)) > 0; ) sb.append(buf, 0, n);
            return sb.toString();
        }
    }

    @Override
    protected void apply(Map<ResourceLocation, Rig> loaded, ResourceManager manager, ProfilerFiller profiler) {
        rigs = Map.copyOf(loaded);
        Encounter.LOG.info("Loaded {} boss rig(s)", loaded.size());
    }
}
