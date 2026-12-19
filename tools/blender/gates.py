"""Quality gates for a GeckoLib boss model, run on the EXPORTED files (so they also check models made by hand in Blockbench).

  python tools/blender/gates.py <folder> <id> [--body biped] [--scale 1.5] [--glow-bones head,core] [--report file.md]

<folder> holds <id>.geo.json, <id>.animation.json, <id>.png and <id>_glowmask.png (flat), or is an assets/<ns> folder with
geo/entity, animations/entity and textures/entity. Prints one line per gate (PASS / WARN / FAIL) and exits 1 on any FAIL.
What each gate checks and why: README.md, "Quality gates".
"""
import argparse
import json
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import encounter_kit as K  # noqa: E402
import rig_contract as RC  # noqa: E402


def find_files(folder, fid):
    flat = {"geo": fid + ".geo.json", "anim": fid + ".animation.json", "tex": fid + ".png", "glow": fid + "_glowmask.png"}
    if os.path.exists(os.path.join(folder, flat["geo"])):
        return {k: os.path.join(folder, v) for k, v in flat.items()}
    return {"geo": os.path.join(folder, "geo", "entity", flat["geo"]),
            "anim": os.path.join(folder, "animations", "entity", flat["anim"]),
            "tex": os.path.join(folder, "textures", "entity", flat["tex"]),
            "glow": os.path.join(folder, "textures", "entity", flat["glow"])}


class Report:
    def __init__(self):
        self.rows = []

    def add(self, status, name, detail):
        self.rows.append((status, name, detail))

    def check(self, ok, name, detail, warn_only=False):
        self.add("PASS" if ok else ("WARN" if warn_only else "FAIL"), name, detail)
        return ok

    def failed(self):
        return any(s == "FAIL" for s, _n, _d in self.rows)

    def text(self):
        return "\n".join("%-4s  %-28s %s" % r for r in self.rows)


def run(folder, fid, body="biped", scale=1.0, glow_bones=()):
    R = Report()
    files = find_files(folder, fid)
    for k, p in files.items():
        if not os.path.exists(p):
            R.add("FAIL", "file " + k, "missing: " + p)
    if R.failed():
        return R, {}
    geo = json.load(open(files["geo"]))["minecraft:geometry"][0]
    anims = json.load(open(files["anim"]))["animations"]
    tex, glow = K.read_png(files["tex"]), K.read_png(files["glow"])
    bones = geo["bones"]
    names = [b["name"] for b in bones]
    by = {b["name"]: b for b in bones}
    C = RC.CONTRACTS[body]
    lim = C["limits"]
    cubes = [(b["name"], c) for b in bones for c in b.get("cubes", [])]
    info = {"bones": len(bones), "cubes": len(cubes)}

    # ---- rig contract
    miss = [n for n in C["required"] if n not in by]
    R.check(not miss, "rig: required bones", "all %d present" % len(C["required"]) if not miss else "missing " + ", ".join(miss))
    anyp = C.get("parent_any", {})
    wrong = [n for n, p in list(C["required"].items()) + list(C["optional"].items())
             if n in by and by[n].get("parent") != p and by[n].get("parent") not in anyp.get(n, ())]
    R.check(not wrong, "rig: parents", "as the contract says" if not wrong else
            "; ".join("%s parent %s, contract %s" % (n, by[n].get("parent"), (C["required"].get(n) or C["optional"].get(n))) for n in wrong))
    dup = len(names) != len(set(names))
    R.check(not dup, "rig: unique bone names", "ok" if not dup else "duplicate bone names")
    side_bad = [(r, l) for r, l in C["sides"] if r in by and l in by and not (by[r]["pivot"][0] < 0 < by[l]["pivot"][0])]
    R.check(not side_bad, "rig: right is -x", "right_* pivots at -x, left_* at +x" if not side_bad else
            "mirrored: " + ", ".join("%s x=%s / %s x=%s" % (r, by[r]["pivot"][0], l, by[l]["pivot"][0]) for r, l in side_bad))
    extra = [n for n in names if n not in C["required"] and n not in C["optional"]]
    if extra:
        R.add("PASS", "rig: extra bones", "%d model-specific bones (allowed): %s" % (len(extra), ", ".join(extra[:12]) + (" ..." if len(extra) > 12 else "")))

    # ---- counts
    R.check(len(bones) <= lim["max_bones"], "count: bones", "%d (max %d)" % (len(bones), lim["max_bones"]))
    R.check(len(cubes) <= lim["max_cubes"], "count: cubes", "%d (max %d)" % (len(cubes), lim["max_cubes"]))

    # ---- texture
    tw, th = geo["description"]["texture_width"], geo["description"]["texture_height"]
    pow2 = lambda n: n > 0 and n & (n - 1) == 0
    # an HD texture is a whole multiple of the geo's box-UV size (GeckoLib and Blockbench scale UVs by the image size)
    ks = tex.shape[1] // tw if tw else 0
    R.check(ks >= 1 and tex.shape[1] == tw * ks and tex.shape[0] == th * ks, "texture: size matches geo",
            "png %dx%d, geo %dx%d%s" % (tex.shape[1], tex.shape[0], tw, th, " (x%d texels per unit)" % ks if ks > 1 else ""))
    ks = max(ks, 1)
    R.check(tw * ks <= 1024 and th * ks <= 1024 and pow2(tw) and pow2(th), "texture: size",
            "%dx%d (powers of two, max 1024)" % (tw * ks, th * ks))
    if ks > 1:     # the per-texel checks below run on the geo's unit grid: a unit is painted / lit if any of its texels is
        tex = tex.reshape(th, ks, tw, ks, tex.shape[2]).max(axis=(1, 3))
        glow = glow.reshape(th, ks, tw, ks, glow.shape[2]).max(axis=(1, 3))
    R.check(glow.shape == tex.shape, "glowmask: size", "%dx%d" % (glow.shape[1], glow.shape[0]))

    # ---- cubes: size, UV bounds, overlap, texel density
    zero, frac, out, dens = [], [], [], []
    used = np.zeros((th, tw), np.int16)
    for bn, c in cubes:
        s = c["size"]
        if min(s) < 0.01 or sorted(s)[1] < 0.01:
            zero.append(bn)
        uv = c.get("uv", [0, 0])
        if isinstance(uv, list):
            if any(abs(x - round(x)) > 1e-6 for x in s):
                frac.append(bn)
            si = [int(math.floor(x)) for x in s]
            for face, (x, y, w, h) in K.box_faces(int(uv[0]), int(uv[1]), si).items():
                if w <= 0 or h <= 0:
                    continue
                if x < 0 or y < 0 or x + w > tw or y + h > th:
                    out.append(bn)
                    continue
                used[y:y + h, x:x + w] += 1
            dens.append(float(ks))                # box UV: ks texels per model unit (1 for a plain texture)
        else:
            for face, fu in uv.items():
                fs = {"north": (s[0], s[1]), "south": (s[0], s[1]), "east": (s[2], s[1]), "west": (s[2], s[1]),
                      "up": (s[0], s[2]), "down": (s[0], s[2])}[face]
                us = fu.get("uv_size", [0, 0])
                if fs[0] > 0:
                    dens.append(abs(us[0]) / fs[0])
                x0, y0 = min(fu["uv"][0], fu["uv"][0] + us[0]), min(fu["uv"][1], fu["uv"][1] + us[1])
                if x0 < 0 or y0 < 0 or x0 + abs(us[0]) > tw or y0 + abs(us[1]) > th:
                    out.append(bn)
    R.check(not zero, "geometry: no zero-size cubes", "ok" if not zero else "flat/zero cubes on " + ", ".join(sorted(set(zero))))
    R.check(not frac, "geometry: whole-unit sizes", "ok" if not frac else "box UV floors fractional sizes on " + ", ".join(sorted(set(frac))))
    R.check(not out, "texture: UVs inside", "ok" if not out else "outside the texture on " + ", ".join(sorted(set(out))))
    overlap = int((used > 1).sum())
    R.check(overlap == 0, "texture: no shared texels", "ok" if overlap == 0 else "%d texels used by more than one face" % overlap, warn_only=True)
    in_game = [16.0 * d / scale for d in dens] or [0]
    lo_d, hi_d = min(in_game), max(in_game)
    R.check(8 <= lo_d and hi_d <= 32 and hi_d / max(lo_d, 1e-6) <= 2.0, "texture: texel density",
            "%.1f to %.1f texels per block in game at scale %g (want 8 to 32, even)" % (lo_d, hi_d, scale))
    info["texels_per_block"] = round(lo_d, 2)
    unpainted = int(((used > 0) & (tex[..., 3] == 0)).sum())
    R.check(unpainted == 0, "texture: faces painted", "ok" if unpainted == 0 else "%d used texels are transparent" % unpainted, warn_only=True)

    # ---- glowmask
    lit = glow[..., 3] > 0
    R.check(lit.any(), "glowmask: present", "%d glowing texels" % int(lit.sum()))
    stray = int((lit & (used == 0)).sum())
    R.check(stray == 0, "glowmask: on the model", "ok" if stray == 0 else "%d glowing texels outside every face" % stray, warn_only=True)
    for gb in glow_bones:
        if gb not in by:
            R.add("FAIL", "glowmask: " + gb, "bone %s does not exist" % gb)
            continue
        n = 0
        for c in by[gb].get("cubes", []):
            si = [int(math.floor(x)) for x in c["size"]]
            for face, (x, y, w, h) in K.box_faces(int(c["uv"][0]), int(c["uv"][1]), si).items():
                if w > 0 and h > 0:
                    n += int(lit[y:y + h, x:x + w].sum())
        R.check(n > 0, "glowmask: " + gb, "%d glowing texels on bone %s" % (n, gb))

    # ---- rest pose: ground, height, floating parts, visible bounds
    posed = K.posed_cubes(bones)
    pts = np.concatenate([p for _b, _k, p in posed])
    lo, hi = pts.min(axis=0), pts.max(axis=0)
    R.check(-0.5 <= lo[1] <= 1.0, "pose: feet on the ground", "lowest point y=%.2f units (want 0)" % lo[1])
    height = (hi[1] - min(lo[1], 0)) * K.UNIT * scale
    hmin, hmax = lim["height_blocks"]
    R.check(hmin <= height <= hmax, "pose: height in game", "%.2f blocks at scale %g (want %g to %g)" % (height, scale, hmin, hmax))
    info["height_blocks"] = round(height, 2)
    info["width_blocks"] = round((hi[0] - lo[0]) * K.UNIT * scale, 2)
    boxes = [(p.min(axis=0) - 0.26, p.max(axis=0) + 0.26) for _b, _k, p in posed]
    n = len(boxes)
    parent = list(range(n))

    def find(a):
        while parent[a] != a:
            parent[a] = parent[parent[a]]
            a = parent[a]
        return a
    for a in range(n):
        for b in range(a + 1, n):
            if np.all(boxes[a][0] <= boxes[b][1]) and np.all(boxes[b][0] <= boxes[a][1]):
                parent[find(a)] = find(b)
    groups = {}
    for a in range(n):
        groups.setdefault(find(a), []).append(a)
    main = max(groups.values(), key=len) if groups else []
    floating = sorted({"%s#%d" % (posed[a][0], posed[a][1]) for g in groups.values() if g is not main for a in g})
    R.check(not floating, "geometry: no floating parts", "every cube touches the body" if not floating else
            "%d cube(s) touch nothing: %s" % (len(floating), ", ".join(floating[:10])))
    d = geo["description"]
    vb_ok = d.get("visible_bounds_height", 0) * 1.0 >= hi[1] * K.UNIT and d.get("visible_bounds_width", 0) / 2 >= \
        max(abs(lo[0]), abs(hi[0]), abs(lo[2]), abs(hi[2])) * K.UNIT
    R.check(vb_ok, "geo: visible bounds", "cover the model" if vb_ok else "smaller than the model (it may be culled)", warn_only=True)

    # ---- animations
    for name, loop in RC.REQUIRED_ANIMATIONS.items():
        if name not in anims:
            alias = [k for k in anims if k.endswith("." + name)]
            R.add("FAIL", "anim: " + name, "missing" + (" (found %s: Encounter plays the bare name)" % alias[0] if alias else ""))
            continue
        got = anims[name].get("loop", False)
        R.check(got == loop, "anim: " + name, "present, loop=%s" % json.dumps(got) if got == loop else
                "loop is %s, must be %s" % (json.dumps(got), json.dumps(loop)))
    winds = {k[:-len(RC.WINDUP)] for k in anims if k.endswith(RC.WINDUP)}
    rels = {k[:-len(RC.RELEASE)] for k in anims if k.endswith(RC.RELEASE)}
    R.check(len(winds & rels) >= RC.MIN_ABILITY_PAIRS and winds == rels, "anim: windup/release pairs",
            "pairs: %s" % (", ".join(sorted(winds & rels)) or "none") + ("" if winds == rels else "; unpaired: " + ", ".join(sorted(winds ^ rels))))
    for a in sorted(winds & rels):
        w, r = anims[a + RC.WINDUP], anims[a + RC.RELEASE]
        pw, pr = K.sample_pose(w, w["animation_length"]), K.sample_pose(r, 0.0)
        gap = pose_gap(pw, pr)
        R.check(gap <= 2.0, "anim: %s windup->release" % a, "last windup pose = first release pose (max gap %.1f)" % gap)
    for name, an in anims.items():
        bad = [b for b in an.get("bones", {}) if b not in by]
        if bad:
            R.add("FAIL", "anim: %s bones" % name, "animates bones the model lacks: " + ", ".join(bad))
        if an.get("loop") is True:
            gap = pose_gap(K.sample_pose(an, 0.0), K.sample_pose(an, an["animation_length"]))
            R.check(gap <= 0.5, "anim: %s loops cleanly" % name, "first = last key (max gap %.2f)" % gap)
        big = max([abs(x) for ch in an.get("bones", {}).values() for k in ch.get("rotation", {}).values()
                   for x in (k if isinstance(k, list) else [0])] or [0])
        if big > 200:
            R.add("WARN", "anim: %s rotations" % name, "a rotation of %.0f degrees (likely a unit or sign slip)" % big)
        if name in RC.GROUND_TOLERANCE:
            glo, ghi = RC.GROUND_TOLERANCE[name]
            ys = []
            for k in range(13):
                t = an["animation_length"] * k / 12
                ys.append(min(p[:, 1].min() for _b, _k, p in K.posed_cubes(bones, K.sample_pose(an, t))))
            R.check(glo <= min(ys) and max(ys) <= ghi, "anim: %s ground" % name,
                    "lowest point stays between %.1f and %.1f units (allowed %g to %g)" % (min(ys), max(ys), glo, ghi))
    for r, l in C.get("walk_pairs", []):
        if "walk" not in anims or C.get("gaits"):
            break                      # a body type with gait checks (quadruped) is judged by footfall phase instead
        w = anims["walk"]
        sr = [K.sample_pose(w, w["animation_length"] * k / 8).get(r, {}).get("rot", (0, 0, 0))[0] for k in range(8)]
        sl = [K.sample_pose(w, w["animation_length"] * k / 8).get(l, {}).get("rot", (0, 0, 0))[0] for k in range(8)]
        amp = (max(sr) - min(sr)) / 2
        corr = float(np.corrcoef(sr, sl)[0, 1]) if np.std(sr) > 0 and np.std(sl) > 0 else 1.0
        R.check(amp >= 10 and corr < -0.5, "anim: walk %s/%s" % (r, l), "swing +-%.0f deg, phase correlation %.2f (want >= 10, < -0.5)" % (amp, corr))
    feet = C.get("feet", [])
    if "walk" in anims and len(feet) == 2 and all(f in by for f in feet):
        w, step = anims["walk"], 0.0
        for k in range(16):
            pc = K.posed_cubes(bones, K.sample_pose(w, w["animation_length"] * k / 16))
            # a foot bone's lowest cube, its child bones included (a sabaton on its own bone under the shin)
            fam = {f: {f} | {b["name"] for b in bones if b.get("parent") == f} for f in feet}
            z = [min((p for b, _k, p in pc if b in fam[f]), key=lambda p: p[:, 1].min())[:, 2].mean() for f in feet]
            step = max(step, abs(z[0] - z[1]))
        speed = 2 * step / w["animation_length"] * K.UNIT * scale
        info["walk_blocks_per_s"] = round(speed, 2)
        R.add("PASS", "anim: walk ground speed", "feet cover about %.1f blocks/s at scale %g (2 steps of %.1f units per %.2f s): "
              "match the boss's walking speed or the feet slide" % (speed, scale, step, w["animation_length"]))
    if len(feet) == 4 and all(f in by for f in feet):
        quadruped_gates(R, info, bones, anims, C, feet, scale)
    for name in C.get("air_loops", []):
        R.check(name in anims and anims[name].get("loop") is True, "anim: " + name, "present, loops" if name in anims else "missing")
    for r, l in C.get("flap_pairs", []):
        if "hover" not in anims:
            break
        h = anims["hover"]
        sr = [K.sample_pose(h, h["animation_length"] * k / 12).get(r, {}).get("rot", (0, 0, 0))[2] for k in range(12)]
        sl = [K.sample_pose(h, h["animation_length"] * k / 12).get(l, {}).get("rot", (0, 0, 0))[2] for k in range(12)]
        amp = (max(sr) - min(sr)) / 2
        corr = float(np.corrcoef(sr, [-x for x in sl])[0, 1]) if np.std(sr) > 0 and np.std(sl) > 0 else 0.0
        R.check(amp >= 20 and corr > 0.8, "anim: hover %s/%s flap" % (r, l),
                "beat +-%.0f deg, together (mirrored correlation %.2f; want >= 20, > 0.8)" % (amp, corr))
    if "idle" in anims:
        moving = bool(anims["idle"].get("bones"))
        R.check(moving, "anim: idle breathes", "idle moves" if moving else "idle is frozen", warn_only=True)
    return R, info


def _phase(an, bone, n=24):
    """Phase (0..1) of the first harmonic of a bone's x rotation over a loop: when it swings."""
    L = an["animation_length"]
    xs = np.array([K.sample_pose(an, L * k / n).get(bone, {}).get("rot", (0, 0, 0))[0] for k in range(n)])
    c = np.sum(xs * np.exp(-2j * np.pi * np.arange(n) / n))
    return (-np.angle(c) / (2 * np.pi)) % 1.0, float(np.std(xs))


def _pdiff(a, b):
    """a - b as a fraction of a cycle in -0.5..0.5."""
    return (a - b + 0.5) % 1.0 - 0.5


def quadruped_gates(R, info, bones, anims, C, feet, scale):
    """Four-legged checks (0.6, D81): planted feet do not slide (idle, walk, run), the gait's footfall order, ground speed."""
    import quad_kit as Q
    for name, extra in C.get("extra_animations", {}).items():
        if name not in anims:
            R.add("WARN", "anim: " + name, "missing (recommended for this body type)")
        elif anims[name].get("loop", False) != extra:
            R.add("FAIL", "anim: " + name, "loop is %s, must be %s" % (json.dumps(anims[name].get("loop")), json.dumps(extra)))
        else:
            R.add("PASS", "anim: " + name, "present, loop=%s" % json.dumps(extra))
    for name in ("idle", "walk", "run"):
        if name not in anims:
            continue
        v, worst, p90 = Q.foot_slip(bones, anims[name], feet)
        allowed = max(1.0, 0.15 * abs(v))
        R.check(p90 <= allowed, "anim: %s feet planted" % name,
                "grounded feet slip %.2f units/s (90th pct, worst %.2f) against a ground speed of %.2f (allowed %.2f)" % (p90, worst, v, allowed))
        if name in ("walk", "run"):
            info[name + "_blocks_per_s"] = round(abs(v) * K.UNIT * scale, 2)
            R.add("PASS", "anim: %s ground speed" % name, "feet carry the body at %.2f blocks/s at scale %g: the boss JSON's "
                  "animations.%s_speed" % (abs(v) * K.UNIT * scale, scale, name))
    legs = {f: f[:-len("_foot")] + "_leg" for f in feet}
    for name, kind in C.get("gaits", {}).items():
        if name not in anims:
            continue
        ph = {}
        for f, lg in legs.items():
            ph[lg], amp = _phase(anims[name], lg)
        fr, fl, br, bl = (ph[n + "_leg"] for n in ("front_right", "front_left", "back_right", "back_left"))
        if kind == "lateral_sequence":
            # hind leads the fore leg of its side by a quarter cycle (a thigh swings forward when its phase comes)
            lead = [_pdiff(fr, br), _pdiff(fl, bl)]
            ok = all(0.12 <= x <= 0.38 for x in lead) and abs(_pdiff(fr, fl)) > 0.4 and abs(_pdiff(br, bl)) > 0.4
            R.check(ok, "anim: %s gait" % name, "four-beat lateral sequence: fore follows hind by %.2f / %.2f cycle (want 0.12 to "
                    "0.38), left and right %.2f / %.2f apart (want ~0.5)" % (lead[0], lead[1], abs(_pdiff(fr, fl)), abs(_pdiff(br, bl))))
        elif kind == "trot":
            dg = [abs(_pdiff(fr, bl)), abs(_pdiff(fl, br))]
            ok = all(x <= 0.1 for x in dg) and abs(_pdiff(fr, fl)) > 0.4
            R.check(ok, "anim: %s gait" % name, "trot: diagonal pairs %.2f / %.2f cycle apart (want <= 0.1), left and right %.2f apart"
                    % (dg[0], dg[1], abs(_pdiff(fr, fl))))


def pose_gap(a, b):
    g = 0.0
    for bone in set(a) | set(b):
        for ch in ("rot", "pos"):
            va, vb = a.get(bone, {}).get(ch, (0, 0, 0)), b.get(bone, {}).get(ch, (0, 0, 0))
            g = max(g, max(abs(va[k] - vb[k]) for k in range(3)))
    return g


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    ap.add_argument("folder")
    ap.add_argument("id")
    ap.add_argument("--body", default="biped", choices=sorted(RC.CONTRACTS))
    ap.add_argument("--scale", type=float, default=1.0, help="the boss JSON model scale the model is meant for")
    ap.add_argument("--glow-bones", default="", help="bones that must have glowing texels (eyes, weak points)")
    ap.add_argument("--report", default="")
    a = ap.parse_args(argv)
    R, info = run(a.folder, a.id, a.body, a.scale, [g for g in a.glow_bones.split(",") if g])
    txt = R.text()
    verdict = "GATES FAILED" if R.failed() else "ALL GATES PASSED"
    print(txt)
    print("%s  (%s)" % (verdict, ", ".join("%s %s" % kv for kv in info.items())))
    if a.report:
        with open(a.report, "w") as f:
            f.write("# Quality gates: %s (%s, scale %g)\n\n```\n%s\n```\n\n%s  (%s)\n" % (a.id, a.body, a.scale, txt, verdict,
                    ", ".join("%s %s" % kv for kv in info.items())))
    return 1 if R.failed() else 0


if __name__ == "__main__":
    sys.exit(main())
