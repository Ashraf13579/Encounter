"""Encounter boss kit: build a GeckoLib boss from cubes on bones, paint its texture and glowmask, author its animations, export.

Improved copy of Fantasia's tools/blender/boss_kit.py (the original is kept in fantasia_original/ for reference; Encounter never
depends on Fantasia). Pure Python + numpy, no bpy: it runs under any Python with numpy, including Blender's own. Blender is used
only by blender_view.py for the silhouette test and the preview renders, and it reads the EXPORTED files, so what it shows is what
the game loads.

Coordinates are Blockbench / Bedrock model units, the same numbers that go into the .geo.json:
  * 16 units = 1 block (before the boss JSON's model "scale"); y up; the creature faces -z (north);
  * the creature's RIGHT side is -x (right_arm has a negative x pivot), its left is +x;
  * cube origins and bone pivots are absolute model coordinates (not relative to the parent bone), as in Blockbench;
  * rotations in degrees; on a limb hanging down, a NEGATIVE x rotation swings it forward (toward -z).
These conventions are checked against GeckoLib 4.9.6's own loader (BakedModelFactory, RenderUtil: it mirrors x and negates the x
and y rotations), and by the forward kinematics below, which repeats exactly what GeckoLib does when it renders.

What changed against Fantasia's kit (each reason is in tools/blender/README.md):
  * animation names are bare ("idle", "walk"), the names Encounter's BossEntity asks GeckoLib for ("animation.x.idle" never plays);
  * model units are exported 1:1 (Fantasia built at 8 px/block and wrote them as 16 px/block: the game model was half size);
  * box UV (one [u, v] per cube, the Minecraft / Blockbench layout) instead of hand-packed per-face UV: Blockbench can repaint it;
  * each clip is a function of time sampled into keys, so a loop's last key equals its first by construction (checked by gates.py);
  * one forward-kinematics routine (fk) used by the gates (ground contact, floating parts, poses) and by the Blender view.
"""
import json
import math
import os
import struct
import zlib

import numpy as np

UNIT = 1.0 / 16.0            # blocks per model unit


def rgb(h):
    h = h.lstrip("#")
    return np.array([int(h[i:i + 2], 16) / 255.0 for i in (0, 2, 4)])


class Style:
    """A material: 5 colours (outline, shadow, base, light, highlight) and a painter kind (metal, cloth, trim, dark, glow).
    glow > 0 puts the style's lit pixels (or, for kind glow, all of them) into the glowmask."""

    def __init__(self, pal, kind, glow=0.0, painter=None, steps=1):
        self.pal = np.array([rgb(p) for p in pal])
        self.kind, self.glow = kind, glow
        self.painter = painter               # optional painter(w, h, face, rng) -> palette indices: a model's own material
        self.steps = steps                   # 2: half steps between palette colours (blended), for finer shading on HD textures


# ================================================================ painter: one tile per face (ported from Fantasia, fewer kinds)
SIDE = ("north", "south", "east", "west")


def paint_index(w, h, style, face, rng, tone=0.0):
    """Palette indices (0..4, float) for one face, rows top-down as seen from outside."""
    j = np.arange(h)[:, None] * np.ones((1, w))
    i = np.ones((h, 1)) * np.arange(w)[None, :]
    v = j / max(h - 1, 1)
    noise = rng.uniform(-1, 1, (h, w))
    side, kind = face in SIDE, style.kind
    if getattr(style, "painter", None):
        return style.painter(w, h, face, rng) + tone
    if kind in ("metal", "trim"):
        if side:
            idx = (2.9 if kind == "trim" else 2.6) - 1.2 * v + 0.18 * noise
            if w >= 4 and h >= 4:                                       # a diagonal sheen band across big plates
                idx = idx + (np.abs(((i - 0.8 * j + rng.integers(0, 9)) % 11) - 1.0) < 0.6) * 0.7
            if h >= 3:
                idx[0, :] = np.maximum(idx[0, :], 3.6)                  # lit top edge
                idx[h - 1, :] = np.minimum(idx[h - 1, :], 0.8)          # dark lower edge: plates read as plates
        else:
            idx = (3.3 if face == "up" else 1.0) + 0.25 * noise
    elif kind == "cloth":
        fold = (((i + rng.integers(0, 3)) % 3) == 0) * -0.6 if side else 0.0
        idx = (2.3 - 0.8 * v if side else (2.6 if face == "up" else 1.2)) + fold + 0.15 * noise
        if side and h >= 3:
            idx[h - 1, :] = np.minimum(idx[h - 1, :], 1.0)              # hem
    elif kind == "dark":
        chk = ((i + j) % 2) * 0.5
        idx = (1.6 if face != "down" else 0.9) + chk + 0.2 * noise
    elif kind == "glow":
        c = 1.0 - np.maximum(np.abs(i - (w - 1) / 2) / max(w / 2, 1), np.abs(j - (h - 1) / 2) / max(h / 2, 1))
        idx = 2.2 + 2.0 * c + 0.15 * noise
    else:
        idx = 2.0 - 0.5 * v + 0.3 * noise
    return idx + tone


def finish(idx, style, overlays, styles):
    """Colour and glow arrays for one tile. overlays: list of (i, j, style name, palette index)."""
    st = max(1, int(getattr(style, "steps", 1)))
    if st == 1:
        q = np.clip(np.rint(idx), 0, 4).astype(int)
        col = style.pal[q].copy()
    else:                                   # quantised to 1/steps of a palette step, colours blended between neighbours
        qf = np.clip(np.rint(idx * st) / st, 0, 4)
        lo = np.floor(qf).astype(int)
        hi = np.minimum(lo + 1, 4)
        f = (qf - lo)[..., None]
        col = style.pal[lo] * (1 - f) + style.pal[hi] * f
        q = np.clip(np.rint(idx), 0, 4).astype(int)
    glow = np.zeros(q.shape, bool)
    if style.kind == "glow":
        glow[:] = style.glow > 0
    elif style.glow > 0:
        glow = q >= 4
    h, w = q.shape
    for i, j, sname, k in overlays:
        if 0 <= i < w and 0 <= j < h:
            s = styles[sname]
            col[j, i] = s.pal[k]
            glow[j, i] = s.glow > 0 and (s.kind == "glow" or k >= 4)
    return col, glow


# ================================================================ model: bones and cubes
class Cube:
    def __init__(self, bone, origin, size, style, rotation=(0, 0, 0), pivot=None, paint=None, face_style=None, tone=0.0):
        self.bone, self.origin, self.size = bone, tuple(float(x) for x in origin), tuple(int(round(s)) for s in size)
        if any(abs(s - round(s)) > 1e-6 for s in size):
            raise ValueError("box UV needs whole-unit cube sizes, got %s on %s" % (size, bone.name))
        self.style, self.rotation, self.tone = style, tuple(rotation), tone
        self.pivot = tuple(pivot) if pivot else tuple(self.origin[k] + self.size[k] / 2 for k in range(3))
        self.paint = paint or {}             # face name or "side" / "*" -> list of callables(w, h) -> overlays
        self.face_style = face_style or {}   # face name -> style name
        self.uv = (0, 0)


class Bone:
    def __init__(self, model, name, parent, pivot, rotation=(0, 0, 0)):
        self.model, self.name, self.parent = model, name, parent
        self.pivot, self.rotation = tuple(float(x) for x in pivot), tuple(float(x) for x in rotation)
        self.cubes = []

    def box(self, style, center, size, **kw):
        """A cube centred at center (absolute model units) of whole-unit size."""
        origin = [center[k] - size[k] / 2 for k in range(3)]
        self.cubes.append(Cube(self, origin, size, style, **kw))
        return self

    def block(self, style, origin, size, **kw):
        self.cubes.append(Cube(self, origin, size, style, **kw))
        return self


def mirror_name(name):
    for a, b in (("right", "left"), ("left", "right")):
        if name.startswith(a + "_"):
            return b + name[len(a):]
    return name


class Model:
    def __init__(self, name, styles, seed=7, tex_scale=1):
        self.name, self.styles, self.seed = name, styles, seed
        self.bones, self.order = {}, []
        # tex_scale 2: the PNG has 2 x 2 texels per box-UV unit (the geo keeps 1-unit UVs; GeckoLib and Blockbench scale by the
        # image size), so in-game texel density doubles. Overlays are drawn at unit resolution and enlarged, unless the overlay
        # function has an attribute hd = True (then it gets the full-resolution w, h).
        self.tex_scale = int(tex_scale)

    def bone(self, name, parent, pivot, rotation=(0, 0, 0)):
        b = Bone(self, name, self.bones[parent] if parent else None, pivot, rotation)
        self.bones[name] = b
        self.order.append(b)
        return b

    def mirror(self, prefix="right_"):
        """Adds the left-side copy of every right_ bone and its cubes (x -> -x, y and z rotations flip sign)."""
        for b in [b for b in self.order if b.name.startswith(prefix)]:
            nb = self.bone(mirror_name(b.name), mirror_name(b.parent.name) if b.parent else None,
                           (-b.pivot[0], b.pivot[1], b.pivot[2]), (b.rotation[0], -b.rotation[1], -b.rotation[2]))
            for c in b.cubes:
                o = (-(c.origin[0] + c.size[0]), c.origin[1], c.origin[2])
                nb.cubes.append(Cube(nb, o, c.size, c.style, (c.rotation[0], -c.rotation[1], -c.rotation[2]),
                                     (-c.pivot[0], c.pivot[1], c.pivot[2]), c.paint, c.face_style, c.tone))

    def cubes(self):
        return [c for b in self.order for c in b.cubes]

    # ---------------------------------------------------------------- texture
    def paint(self):
        """Packs every cube's box-UV net into one atlas, paints each face, returns (colour RGBA, glowmask RGBA) uint8 arrays."""
        cubes = self.cubes()
        nets = [(2 * (c.size[2] + c.size[0]), c.size[2] + c.size[1], c) for c in cubes]
        tex_w = 64
        while True:
            placed = shelf_pack(nets, tex_w)
            if placed is not None and placed[1] <= tex_w * 2:
                break
            tex_w *= 2
            if tex_w > 2048:
                raise RuntimeError("texture would exceed 2048 px")
        pos, used_h = placed
        tex_h = 16
        while tex_h < used_h:
            tex_h *= 2
        S = self.tex_scale
        col = np.zeros((tex_h * S, tex_w * S, 4), np.float32)
        glow = np.zeros((tex_h * S, tex_w * S, 4), np.float32)
        seed = self.seed
        for c, (u, v) in zip(cubes, pos):
            c.uv = (u, v)
            for face, (fx, fy, fw, fh) in box_faces(u, v, c.size).items():
                if fw <= 0 or fh <= 0:
                    continue
                fx, fy, fw, fh = fx * S, fy * S, fw * S, fh * S
                seed += 1
                sname = c.face_style.get(face, c.style)
                st = self.styles[sname]
                idx = paint_index(fw, fh, st, face, np.random.default_rng(seed), c.tone)
                overlays = []
                for key in (face, "side" if face in SIDE else "", "*"):
                    for fn in c.paint.get(key, []):
                        if S == 1 or getattr(fn, "hd", False):
                            overlays += fn(fw, fh)
                        else:
                            overlays += [(i * S + a, j * S + b, sn, k) for i, j, sn, k in fn(fw // S, fh // S)
                                         for a in range(S) for b in range(S)]
                rgbf, g = finish(idx, st, overlays, self.styles)
                col[fy:fy + fh, fx:fx + fw, :3] = rgbf
                col[fy:fy + fh, fx:fx + fw, 3] = 1.0
                glow[fy:fy + fh, fx:fx + fw, :3] = np.where(g[..., None], rgbf, 0)
                glow[fy:fy + fh, fx:fx + fw, 3] = g
        self.tex_size = (tex_w, tex_h)
        return (np.clip(col, 0, 1) * 255).astype(np.uint8), (np.clip(glow, 0, 1) * 255).astype(np.uint8)

    # ---------------------------------------------------------------- export
    def geo_json(self):
        lo, hi = rest_bounds(self.to_geo_bones())
        half_w = max(abs(lo[0]), abs(hi[0]), abs(lo[2]), abs(hi[2])) * UNIT
        bones = self.to_geo_bones()
        return {"format_version": "1.12.0", "minecraft:geometry": [{
            "description": {"identifier": "geometry.encounter.%s" % self.name, "texture_width": self.tex_size[0],
                            "texture_height": self.tex_size[1], "visible_bounds_width": round(2 * half_w + 1, 2),
                            "visible_bounds_height": round(hi[1] * UNIT + 1, 2),
                            "visible_bounds_offset": [0, round(hi[1] * UNIT / 2, 2), 0]},
            "bones": bones}]}

    def to_geo_bones(self):
        out = []
        for b in self.order:
            e = {"name": b.name, "pivot": [r3(x) for x in b.pivot]}
            if b.parent:
                e["parent"] = b.parent.name
            if any(abs(x) > 1e-6 for x in b.rotation):
                e["rotation"] = [r3(x) for x in b.rotation]
            cubes = []
            for c in b.cubes:
                ce = {"origin": [r3(x) for x in c.origin], "size": list(c.size), "uv": list(c.uv)}
                if any(abs(x) > 1e-6 for x in c.rotation):
                    ce["pivot"] = [r3(x) for x in c.pivot]
                    ce["rotation"] = [r3(x) for x in c.rotation]
                cubes.append(ce)
            if cubes:
                e["cubes"] = cubes
            out.append(e)
        return out

    def export(self, folder, clips, file_id=None, extra_anims=None):
        """Writes <id>.geo.json, <id>.animation.json, <id>.png and <id>_glowmask.png into folder; returns the paths."""
        fid = file_id or self.name
        os.makedirs(folder, exist_ok=True)
        col, glow = self.paint()
        paths = {"geo": os.path.join(folder, fid + ".geo.json"), "anim": os.path.join(folder, fid + ".animation.json"),
                 "tex": os.path.join(folder, fid + ".png"), "glow": os.path.join(folder, fid + "_glowmask.png")}
        with open(paths["geo"], "w") as f:
            json.dump(self.geo_json(), f, indent=1)
        with open(paths["anim"], "w") as f:
            aj = anim_json(clips, self.to_geo_bones())
            for name, src in (extra_anims or {}).items():          # e.g. {"idle": showcase, "walk": showcase}
                aj["animations"][name] = dict(anim_json([src], self.to_geo_bones())["animations"][src.name])
            json.dump(aj, f, separators=(",", ":"))      # compact: dense sampled keys would make it large
        write_png(paths["tex"], col)
        write_png(paths["glow"], glow)
        return paths


def r3(x):
    x = round(float(x), 3)
    return int(x) if x == int(x) else x


def box_faces(u, v, size):
    """Box-UV net of a cube (GeckoLib BakedModelFactory.buildQuad): face -> (x, y, w, h) in texels."""
    w, h, d = size
    return {"up": (u + d, v, w, d), "down": (u + d + w, v, w, d),
            "east": (u, v + d, d, h), "north": (u + d, v + d, w, h),
            "west": (u + d + w, v + d, d, h), "south": (u + 2 * d + w, v + d, w, h)}


def shelf_pack(items, width):
    """items: (w, h, payload). Returns ([(x, y)] in item order, used height) or None if one item is wider than width."""
    order = sorted(range(len(items)), key=lambda k: (-items[k][1], -items[k][0]))
    pos = [None] * len(items)
    x = y = row_h = 0
    for k in order:
        w, h = items[k][0], items[k][1]
        if w > width:
            return None
        if x + w > width:
            x, y, row_h = 0, y + row_h, 0
        pos[k] = (x, y)
        x += w
        row_h = max(row_h, h)
    return pos, y + row_h


# ================================================================ animations
class Clip:
    """One animation: pose(t) -> {bone: {"rot": (x, y, z), "pos": (x, y, z), optional "scl": factors}} offsets from the rest pose, sampled `rate` times
    a second (always including t = 0 and t = length). loop: True, False or "hold_on_last_frame". With lock="hips" every
    sampled pose is moved up or down by that bone so the lowest point of the model touches y = 0 (the planted foot): stride
    geometry then never sinks or floats, whatever the leg angles."""

    def __init__(self, name, length, loop, pose, rate=20, lock=None):
        self.name, self.length, self.loop, self.pose, self.rate = name, float(length), loop, pose, rate
        self.lock = lock                     # a bone name: shift it up/down so the lowest point stays on the ground (foot lock)

    def times(self):
        n = max(2, int(round(self.length * self.rate)))
        return [self.length * k / n for k in range(n + 1)]


def ground_locked(geo_bones, pose, bone):
    """pose with bone's y position offset so the model's lowest point is at y = 0."""
    low = min(p[:, 1].min() for _b, _k, p in posed_cubes(geo_bones, pose))
    out = {b: dict(v) for b, v in pose.items()}
    cur = out.setdefault(bone, {"rot": (0, 0, 0), "pos": (0, 0, 0)})
    px, py, pz = cur.get("pos", (0, 0, 0))
    cur["pos"] = (px, py - low, pz)
    return out


def showcase(clips, names, gap=0.3):
    """One looping clip that plays the named clips one after another, each followed by `gap` seconds blending back to the first
    clip's start pose. For judging in game: install it as both idle and walk (make_boss.py --showcase) and every screenshot
    catches another moment. Not for release files."""
    parts = [c for n in names for c in clips if c.name == n]
    total = sum(c.length + gap for c in parts)
    home = parts[0].pose(0.0)

    def pose(t):
        for c in parts:
            if t <= c.length:
                return c.pose(t)
            t -= c.length
            if t <= gap:
                end, x = c.pose(c.length), ss(0, gap, t)
                return {b: {ch: tuple(lerp(end.get(b, {}).get(ch, (0, 0, 0))[k], home.get(b, {}).get(ch, (0, 0, 0))[k], x)
                                      for k in range(3)) for ch in ("rot", "pos")} for b in set(end) | set(home)}
            t -= gap
        return home
    return Clip("showcase", total, True, pose, lock=None)


def anim_json(clips, geo_bones=None):
    anims = {}
    for c in clips:
        samples = [(t, c.pose(t)) for t in c.times()]
        if c.lock:
            samples = [(t, ground_locked(geo_bones, p, c.lock)) for t, p in samples]
        bones = {}
        names = sorted({b for _t, p in samples for b in p})
        for b in names:
            entry = {}
            for ch, key in (("rot", "rotation"), ("pos", "position"), ("scl", "scale")):
                keys = {}
                rest = 1.0 if ch == "scl" else 0.0
                for t, p in samples:
                    val = p.get(b, {}).get(ch, (rest, rest, rest))
                    keys["%.4g" % t] = [round(float(x), 3 if ch == "scl" else 2) for x in val]
                if any(abs(x - rest) > (0.004 if ch == "scl" else 0.01) for k in keys.values() for x in k):
                    entry[key] = keys
            if entry:
                bones[b] = entry
        anims[c.name] = {"loop": c.loop, "animation_length": round(c.length, 4), "bones": bones}
    return {"format_version": "1.8.0", "animations": anims}


# ---- easing helpers for pose functions
def c01(x):
    return 0.0 if x < 0 else 1.0 if x > 1 else x


def ss(a, b, t):
    """smoothstep from 0 at a to 1 at b"""
    x = c01((t - a) / (b - a)) if b != a else float(t >= a)
    return x * x * (3 - 2 * x)


def eo(a, b, t):
    """ease out: fast start, soft stop (snaps, strikes)"""
    x = c01((t - a) / (b - a))
    return 1 - (1 - x) ** 3


def lerp(a, b, x):
    return a + (b - a) * x


def wave(t, length, phase=0.0):
    """sin over one loop: exactly equal at t = 0 and t = length"""
    return math.sin(2 * math.pi * (t / length + phase))


# ================================================================ forward kinematics, exactly as GeckoLib renders
def _rx(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[1, 0, 0, 0], [0, c, -s, 0], [0, s, c, 0], [0, 0, 0, 1]])


def _ry(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, 0, s, 0], [0, 1, 0, 0], [-s, 0, c, 0], [0, 0, 0, 1]])


def _rz(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, -s, 0, 0], [s, c, 0, 0], [0, 0, 1, 0], [0, 0, 0, 1]])


def _t(v):
    m = np.eye(4)
    m[:3, 3] = v
    return m


def _rot(file_deg):
    """GeckoLib: x and y negated, then Z * Y * X (RenderUtil.optionalRotateZYX)."""
    x, y, z = (math.radians(a) for a in file_deg)
    return _rz(z) @ _ry(-y) @ _rx(-x)


def fk(geo_bones, pose=None):
    """World matrices (GeckoLib model space: x mirrored from the file, units) of every bone for a pose
    {bone: {"rot": deg offsets, "pos": unit offsets}}. Same order of operations as RenderUtil.prepMatrixForBone."""
    pose = pose or {}
    mats = {}
    by_name = {b["name"]: b for b in geo_bones}

    def world(name):
        if name in mats:
            return mats[name]
        b = by_name[name]
        p = b["pivot"]
        piv = np.array([-p[0], p[1], p[2]], float)
        rest = b.get("rotation", [0, 0, 0])
        an = pose.get(name, {})
        r = [rest[k] + an.get("rot", (0, 0, 0))[k] for k in range(3)]
        d = an.get("pos", (0, 0, 0))
        sc = an.get("scl")
        sm = np.diag([sc[0], sc[1], sc[2], 1.0]) if sc is not None else np.eye(4)   # GeckoLib scales about the pivot, after rotating
        local = _t([-d[0], d[1], d[2]]) @ _t(piv) @ _rot(r) @ sm @ _t(-piv)
        m = (world(b["parent"]) if b.get("parent") else np.eye(4)) @ local
        mats[name] = m
        return m

    for b in geo_bones:
        world(b["name"])
    return mats


def cube_corners(cube):
    """8 corners of a geo cube in GeckoLib model space (before the bone matrix), cube rotation applied."""
    o, s = cube["origin"], cube["size"]
    x0, x1 = -(o[0] + s[0]), -o[0]
    pts = np.array([[x, y, z, 1.0] for x in (x0, x1) for y in (o[1], o[1] + s[1]) for z in (o[2], o[2] + s[2])])
    if "rotation" in cube:
        p = cube.get("pivot", [0, 0, 0])
        piv = np.array([-p[0], p[1], p[2]], float)
        m = _t(piv) @ _rot(cube["rotation"]) @ _t(-piv)
        pts = (m @ pts.T).T
    return pts


def posed_cubes(geo_bones, pose=None):
    """[(bone name, cube index, corners (8, 3) in model space)] for a pose."""
    mats = fk(geo_bones, pose)
    out = []
    for b in geo_bones:
        for k, c in enumerate(b.get("cubes", [])):
            out.append((b["name"], k, (mats[b["name"]] @ cube_corners(c).T).T[:, :3]))
    return out


def rest_bounds(geo_bones, pose=None):
    pts = np.concatenate([c for _b, _k, c in posed_cubes(geo_bones, pose)]) if any(b.get("cubes") for b in geo_bones) \
        else np.zeros((1, 3))
    return pts.min(axis=0), pts.max(axis=0)


def sample_pose(anim, t):
    """The pose of an exported animation (animation.json entry) at time t, linear between keys like GeckoLib's default."""
    pose = {}
    for bone, chans in anim.get("bones", {}).items():
        p = {}
        for ch, key in (("rotation", "rot"), ("position", "pos"), ("scale", "scl")):
            if ch not in chans:
                continue
            ks = chans[ch]
            if isinstance(ks, list):
                p[key] = tuple(ks)
                continue
            items = sorted((float(k), v if isinstance(v, list) else v.get("post", v.get("vector"))) for k, v in ks.items())
            if t <= items[0][0]:
                p[key] = tuple(items[0][1])
            elif t >= items[-1][0]:
                p[key] = tuple(items[-1][1])
            else:
                for (t0, v0), (t1, v1) in zip(items, items[1:]):
                    if t0 <= t <= t1:
                        x = (t - t0) / (t1 - t0) if t1 > t0 else 0
                        p[key] = tuple(v0[k] + (v1[k] - v0[k]) * x for k in range(3))
                        break
        pose[bone] = p
    return pose


# ================================================================ PNG without dependencies
def write_png(path, rgba):
    h, w = rgba.shape[:2]
    raw = b"".join(b"\x00" + rgba[y].astype(np.uint8).tobytes() for y in range(h))

    def chunk(tag, data):
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xffffffff)
    with open(path, "wb") as f:
        f.write(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
                + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def read_png(path):
    """8-bit RGBA / RGB / grey / grey+alpha / palette PNG, not interlaced -> (h, w, 4) uint8."""
    with open(path, "rb") as f:
        data = f.read()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError("not a PNG: " + path)
    pos, idat, plte, trns = 8, b"", None, None
    while pos < len(data):
        n = struct.unpack(">I", data[pos:pos + 4])[0]
        tag, body = data[pos + 4:pos + 8], data[pos + 8:pos + 8 + n]
        if tag == b"IHDR":
            w, h, depth, ctype, _c, _f, inter = struct.unpack(">IIBBBBB", body)
        elif tag == b"IDAT":
            idat += body
        elif tag == b"PLTE":
            plte = np.frombuffer(body, np.uint8).reshape(-1, 3)
        elif tag == b"tRNS":
            trns = np.frombuffer(body, np.uint8)
        pos += 12 + n
    if depth != 8 or inter:
        raise ValueError("only 8-bit, non-interlaced PNGs are read here: " + path)
    ch = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4}[ctype]
    raw = zlib.decompress(idat)
    stride = w * ch
    out = np.zeros((h, stride), np.int32)
    prev = np.zeros(stride, np.int32)
    p = 0
    for y in range(h):
        ft = raw[p]
        line = np.frombuffer(raw[p + 1:p + 1 + stride], np.uint8).astype(np.int32)
        p += 1 + stride
        cur = np.zeros(stride, np.int32)
        if ft == 0:
            cur = line
        elif ft == 2:
            cur = (line + prev) & 255
        else:
            for x in range(stride):
                a = cur[x - ch] if x >= ch else 0
                b, c = prev[x], prev[x - ch] if x >= ch else 0
                if ft == 1:
                    pr = a
                elif ft == 3:
                    pr = (a + b) // 2
                else:
                    pa, pb, pc = abs(b - c), abs(a - c), abs(a + b - 2 * c)
                    pr = a if pa <= pb and pa <= pc else b if pb <= pc else c
                cur[x] = (line[x] + pr) & 255
        out[y] = cur
        prev = cur
    px = out.reshape(h, w, ch).astype(np.uint8)
    if ctype == 6:
        return px
    if ctype == 2:
        return np.concatenate([px, np.full((h, w, 1), 255, np.uint8)], axis=2)
    if ctype == 0:
        return np.concatenate([px.repeat(3, axis=2), np.full((h, w, 1), 255, np.uint8)], axis=2)
    if ctype == 4:
        return np.concatenate([px[..., :1].repeat(3, axis=2), px[..., 1:]], axis=2)
    rgbp = plte[px[..., 0]]
    a = np.full((h, w, 1), 255, np.uint8)
    if trns is not None:
        al = np.full(256, 255, np.uint8)
        al[:len(trns)] = trns
        a = al[px[..., 0]][..., None]
    return np.concatenate([rgbp, a], axis=2)
