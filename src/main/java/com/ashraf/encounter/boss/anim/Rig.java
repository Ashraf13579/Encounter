package com.ashraf.encounter.boss.anim;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Pure logic (no Minecraft classes): a boss skeleton and its animation clips, read from the same GeckoLib files the client draws
 * ({@code <id>.geo.json} and {@code <id>.animation.json}), so the SERVER can compute where an animated bone is (D32, D41). Only what
 * the pose needs is kept: bone names, parents, pivots, rest rotations, and the rotation and position keys of every clip.
 * Keys are linear between frames (GeckoLib's default); a key written as a Molang expression is read as 0 (logged by the loader as a warning).
 * Bone scale channels are ignored (a scaled bone still has its pivot where the pose puts it).
 */
public final class Rig {
    public static final int MAX_BONES = 256;
    public static final int MAX_CLIPS = 128;

    public enum Loop { ONCE, LOOP, HOLD }

    /** {@code parent} is an index into {@link #bones()}, -1 for a root. Pivot and rest rotation are as written in the file. */
    public record Bone(String name, int parent, double[] pivot, double[] rest) {}

    /** One channel's keys, sorted by time (seconds). */
    public record Channel(double[] times, double[][] values) {
        public double[] sample(double t) {
            if (times.length == 0) return new double[3];
            if (t <= times[0]) return values[0].clone();
            int last = times.length - 1;
            if (t >= times[last]) return values[last].clone();
            int lo = 0, hi = last;
            while (hi - lo > 1) {
                int mid = (lo + hi) >>> 1;
                if (times[mid] <= t) lo = mid; else hi = mid;
            }
            double span = times[hi] - times[lo];
            double x = span <= 0 ? 0 : (t - times[lo]) / span;
            double[] a = values[lo], b = values[hi];
            return new double[] {a[0] + (b[0] - a[0]) * x, a[1] + (b[1] - a[1]) * x, a[2] + (b[2] - a[2]) * x};
        }
    }

    /** A clip: length in seconds, loop mode, and per-bone rotation (degrees) and position (model units) channels. */
    public record Clip(String name, double length, Loop loop, Map<String, Channel> rotation, Map<String, Channel> position) {}

    private final List<Bone> bones;
    private final Map<String, Integer> byName;
    private final Map<String, Clip> clips;
    private final List<String> warnings;

    private Rig(List<Bone> bones, Map<String, Clip> clips, List<String> warnings) {
        this.bones = List.copyOf(bones);
        this.byName = new HashMap<>();
        for (int i = 0; i < bones.size(); i++) byName.put(bones.get(i).name(), i);
        this.clips = Map.copyOf(clips);
        this.warnings = List.copyOf(warnings);
    }

    public List<Bone> bones() { return bones; }
    public Map<String, Clip> clips() { return clips; }
    /** Things the loader could read but not fully (Molang keys, unknown parents): worth a log line, never fatal. */
    public List<String> warnings() { return warnings; }

    /** Index of a bone, or -1. */
    public int bone(String name) {
        Integer i = byName.get(name);
        return i == null ? -1 : i;
    }

    public Clip clip(String name) { return name == null ? null : clips.get(name); }

    public static Rig parse(String geoJson, String animJson) {
        return parse(JsonParser.parseString(geoJson).getAsJsonObject(), animJson == null ? null : JsonParser.parseString(animJson).getAsJsonObject());
    }

    /**
     * Reads a geo file (format 1.12: {@code minecraft:geometry[0].bones}) and, optionally, an animation file. Throws
     * {@link IllegalArgumentException} with a readable reason when the geo file has no bones.
     */
    public static Rig parse(JsonObject geo, JsonObject anim) {
        List<String> warn = new ArrayList<>();
        JsonArray geos = geo.has("minecraft:geometry") ? geo.getAsJsonArray("minecraft:geometry") : null;
        if (geos == null || geos.isEmpty()) throw new IllegalArgumentException("no minecraft:geometry in the geo file");
        JsonObject g = geos.get(0).getAsJsonObject();
        JsonArray rawBones = g.has("bones") ? g.getAsJsonArray("bones") : new JsonArray();
        if (rawBones.isEmpty()) throw new IllegalArgumentException("the geo file has no bones");
        if (rawBones.size() > MAX_BONES) throw new IllegalArgumentException("more than " + MAX_BONES + " bones");
        List<String> names = new ArrayList<>();
        List<String> parents = new ArrayList<>();
        List<double[]> pivots = new ArrayList<>(), rests = new ArrayList<>();
        for (JsonElement e : rawBones) {
            JsonObject b = e.getAsJsonObject();
            names.add(b.get("name").getAsString());
            parents.add(b.has("parent") ? b.get("parent").getAsString() : null);
            pivots.add(vec(b.get("pivot"), warn, "pivot"));
            rests.add(vec(b.get("rotation"), warn, "rotation"));
        }
        List<Bone> bones = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            int parent = parents.get(i) == null ? -1 : names.indexOf(parents.get(i));
            if (parents.get(i) != null && parent < 0) warn.add("bone " + names.get(i) + " has an unknown parent " + parents.get(i) + " (treated as a root)");
            if (parent == i) parent = -1;
            bones.add(new Bone(names.get(i), parent, pivots.get(i), rests.get(i)));
        }
        // a parent loop would make the pose recurse forever: cut it
        for (int i = 0; i < bones.size(); i++) {
            int steps = 0;
            for (int p = bones.get(i).parent(); p >= 0; p = bones.get(p).parent()) {
                if (++steps > bones.size()) {
                    warn.add("bone " + bones.get(i).name() + " is in a parent loop (treated as a root)");
                    Bone b = bones.get(i);
                    bones.set(i, new Bone(b.name(), -1, b.pivot(), b.rest()));
                    break;
                }
            }
        }
        Map<String, Clip> clips = new LinkedHashMap<>();
        if (anim != null && anim.has("animations")) {
            for (Map.Entry<String, JsonElement> e : anim.getAsJsonObject("animations").entrySet()) {
                if (clips.size() >= MAX_CLIPS) {
                    warn.add("more than " + MAX_CLIPS + " clips: the rest are ignored");
                    break;
                }
                clips.put(e.getKey(), clip(e.getKey(), e.getValue().getAsJsonObject(), warn));
            }
        }
        return new Rig(bones, clips, warn);
    }

    private static Clip clip(String name, JsonObject c, List<String> warn) {
        Loop loop = Loop.ONCE;
        if (c.has("loop")) {
            JsonElement l = c.get("loop");
            if (l.isJsonPrimitive() && l.getAsJsonPrimitive().isBoolean()) loop = l.getAsBoolean() ? Loop.LOOP : Loop.ONCE;
            else if (l.isJsonPrimitive() && "hold_on_last_frame".equals(l.getAsString())) loop = Loop.HOLD;
        }
        Map<String, Channel> rot = new HashMap<>(), pos = new HashMap<>();
        double maxKey = 0;
        if (c.has("bones")) {
            for (Map.Entry<String, JsonElement> b : c.getAsJsonObject("bones").entrySet()) {
                JsonObject chans = b.getValue().getAsJsonObject();
                Channel r = channel(chans.get("rotation"), warn, name + "/" + b.getKey());
                Channel p = channel(chans.get("position"), warn, name + "/" + b.getKey());
                if (r != null) { rot.put(b.getKey(), r); maxKey = Math.max(maxKey, r.times()[r.times().length - 1]); }
                if (p != null) { pos.put(b.getKey(), p); maxKey = Math.max(maxKey, p.times()[p.times().length - 1]); }
            }
        }
        double length = c.has("animation_length") ? c.get("animation_length").getAsDouble() : maxKey;
        return new Clip(name, Math.max(0, length), loop, rot, pos);
    }

    private static Channel channel(JsonElement e, List<String> warn, String where) {
        if (e == null || e.isJsonNull()) return null;
        if (e.isJsonArray() || e.isJsonPrimitive()) return new Channel(new double[] {0}, new double[][] {vec(e, warn, where)});
        TreeMap<Double, double[]> keys = new TreeMap<>();
        for (Map.Entry<String, JsonElement> k : e.getAsJsonObject().entrySet()) {
            double t;
            try {
                t = Double.parseDouble(k.getKey());
            } catch (NumberFormatException bad) {
                warn.add(where + ": key time '" + k.getKey() + "' is not a number (skipped)");
                continue;
            }
            JsonElement v = k.getValue();
            if (v.isJsonObject()) {
                JsonObject o = v.getAsJsonObject();
                v = o.has("post") ? o.get("post") : o.has("vector") ? o.get("vector") : o.get("pre");
            }
            keys.put(t, vec(v, warn, where));
        }
        if (keys.isEmpty()) return null;
        double[] times = new double[keys.size()];
        double[][] values = new double[keys.size()][];
        int i = 0;
        for (Map.Entry<Double, double[]> k : keys.entrySet()) {
            times[i] = k.getKey();
            values[i++] = k.getValue();
        }
        return new Channel(times, values);
    }

    /** [x, y, z] from an array of numbers or numeric strings; a single number means all three; anything else is 0. */
    private static double[] vec(JsonElement e, List<String> warn, String where) {
        double[] out = new double[3];
        if (e == null || e.isJsonNull()) return out;
        if (e.isJsonPrimitive()) {
            double v = num(e, warn, where);
            return new double[] {v, v, v};
        }
        if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            for (int i = 0; i < 3 && i < a.size(); i++) out[i] = num(a.get(i), warn, where);
        }
        return out;
    }

    private static double num(JsonElement e, List<String> warn, String where) {
        if (!e.isJsonPrimitive()) return 0;
        if (e.getAsJsonPrimitive().isNumber()) return e.getAsDouble();
        try {
            return Double.parseDouble(e.getAsString().trim());
        } catch (NumberFormatException bad) {
            if (warn.size() < 50) warn.add(where + ": Molang '" + e.getAsString() + "' is not evaluated on the server (read as 0)");
            return 0;
        }
    }
}
