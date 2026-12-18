"""Creature kit for bosses and summons (D109: Mowzie's-Mobs quality bar): painted cubes on bones, one texture + glowmask, and
export to GeckoLib (Bedrock geometry + animation JSON). Used by boss_maren.py; every later boss / summon builds on it.

What a creature is here, and in the game:
  * bones: empties with a pivot and a rest rotation, in a tree; the game model's bones are the same tree (same names, pivots).
  * cubes: in model pixels (MODEL_PX blocks each), each with its own rotation about its own pivot, on one bone.
  * texture: every cube face gets its own hand-painted pixel tile (light from above, picked-out edges, the material's own marks:
    ripples and foam for water, sheen for metal, a hot centre for glow), packed into ONE atlas; glowing pixels also go into a
    second atlas of the same size: the GeckoLib glowmask. 1 texel = 1 model pixel, so what the render shows is what the game shows.
The export maps Blender (x right, y back, z up, front -y) to Bedrock (front -z, y up): bedrock = (-x, z, y). NOT yet opened in
Blockbench or the game: check the mirroring of x and the face UV orientation there before the model is wired (docs/deps/GECKOLIB.md).
"""
import json
import math
import os

import bpy
import numpy as np
from mathutils import Euler, Matrix, Vector

MODEL_PX = 1.0 / 8.0              # one model pixel = 1/8 block: 8 texels per block (a 14-block boss stays crisp from 20 blocks)
ATLAS_W, ATLAS_MAX_H = 512, 2048
F = Matrix(((-1, 0, 0), (0, 0, 1), (0, 1, 0)))          # Blender -> Bedrock axes


def rgb(h):
    h = h.lstrip("#")
    return np.array([int(h[i:i + 2], 16) / 255.0 for i in (0, 2, 4)])


class Style:
    """A material: 5 colours (outline, shadow, base, light, highlight), a painter kind, and how it renders."""

    def __init__(self, pal, kind, metal=0.0, rough=0.5, glow=0.0, alpha=1.0, transmission=0.0, coat=0.0):
        self.pal = np.array([rgb(p) for p in pal])
        self.kind, self.metal, self.rough, self.glow = kind, metal, rough, glow
        self.alpha, self.transmission, self.coat = alpha, transmission, coat


# ================================================================ painter: one tile per face
class Tile:
    def __init__(self, w, h):
        self.w, self.h = w, h
        self.idx = np.zeros((h, w))
        self.extra = []                                    # (i, j, style, idx) overlays from other styles

    def set(self, i, j, style, idx):
        if 0 <= i < self.w and 0 <= j < self.h:
            self.extra.append((i, j, style, idx))


def paint_index(t, style, face, rng, tone=0.0):
    """Palette indices (0..4, float) for one face: rows j top-down, columns i left-right as seen from outside."""
    w, h, kind = t.w, t.h, style.kind
    j = np.arange(h)[:, None] * np.ones((1, w))
    i = np.ones((h, 1)) * np.arange(w)[None, :]
    v = j / max(h - 1, 1)
    noise = rng.uniform(-1, 1, (h, w))
    side = face in "nswe"
    if kind == "water":
        if side:
            ph = rng.uniform(0, 6.3)
            wave = np.sin(0.8 * (j + 0.7 * np.sin(0.3 * i + ph)))         # long light bands: currents running across the body
            blot = np.kron(rng.uniform(-1, 1, ((h + 1) // 2, (w + 1) // 2)), np.ones((2, 2)))[:h, :w]   # painterly 2x2 clusters
            idx = 2.25 - 1.3 * v + 0.05 * noise + 0.04 * blot + np.where(wave > 0.88, 0.95, 0.0)
            idx += np.where(rng.random((h, w)) < 0.015, 1.6, 0.0)        # glints
            if h >= 6:
                idx[0, :] = np.maximum(idx[0, :], 2.7)                   # a soft light on big plates only, no outlines
            if h >= 3:
                idx[h - 1, :] = np.minimum(idx[h - 1, :], 1.0)
            if w >= 4:
                idx[:, 0] += 0.25
                idx[:, w - 1] -= 0.25
        elif face == "u":
            idx = 3.0 + 0.45 * noise + np.where(rng.random((h, w)) < 0.06, 1.2, 0.0)
        else:
            idx = 0.9 + 0.3 * noise
    elif kind == "foam":
        lump = rng.uniform(-1, 1, (h, w)) + np.roll(rng.uniform(-1, 1, (h, w)), 1, axis=1)
        idx = (3.1 if face != "d" else 1.6) + 0.45 * lump - (0.5 * v if side else 0)
        if side and h >= 2:
            idx[h - 1, :] = np.minimum(idx[h - 1, :], 1.4)
    elif kind == "metal":
        if side:
            idx = 2.7 - 1.3 * v + 0.2 * noise
            if w >= 4 and h >= 4:
                idx = idx + (np.abs(((i - 0.8 * j + rng.integers(0, 9)) % 11) - 1.0) < 0.6) * 0.8
            if h >= 3:
                idx[0, :] = np.maximum(idx[0, :], 3.6)
                idx[h - 1, :] = np.minimum(idx[h - 1, :], 0.7)
        else:
            idx = (3.3 if face == "u" else 1.0) + 0.3 * noise
    elif kind == "stone":
        blot = np.kron(rng.uniform(-1, 1, ((h + 1) // 2, (w + 1) // 2)), np.ones((2, 2)))[:h, :w]
        if side:
            idx = 2.3 - 0.9 * v + 0.32 * blot + 0.1 * noise
            for _ in range(max(1, w * h // 70)):                     # cracks: short dark runs down the rock
                x, y = int(rng.integers(0, w)), int(rng.integers(0, h))
                for _k in range(int(rng.integers(2, 6))):
                    if 0 <= x < w and 0 <= y < h:
                        idx[y, x] = 0.5
                    y += 1
                    x += int(rng.integers(-1, 2))
            if h >= 3:
                idx[h - 1, :] = np.minimum(idx[h - 1, :], 1.2)
        elif face == "u":
            idx = 2.8 + 0.32 * blot + 0.1 * noise
        else:
            idx = 1.0 + 0.2 * noise
    elif kind == "glow":
        c = 1.0 - np.maximum(np.abs(i - (w - 1) / 2) / max(w / 2, 1), np.abs(j - (h - 1) / 2) / max(h / 2, 1))
        idx = 1.4 + 2.6 * c + 0.2 * noise
    else:
        idx = 2.0 - 0.5 * v + 0.3 * noise
    t.idx = idx + tone


def finish(t, style, styles):
    q = np.clip(np.rint(t.idx), 0, 4).astype(int)
    col = style.pal[q].copy()
    if style.kind == "glow":
        emit = col * style.glow
    else:
        base = 0.12 if style.kind == "water" else 0.0
        emit = np.where((q >= 4)[..., None], col * style.glow,
                        np.where((q == 3)[..., None], col * style.glow * 0.3, col * style.glow * base))
    for i, j, sname, k in t.extra:
        s = styles[sname]
        col[j, i] = s.pal[k]
        emit[j, i] = s.pal[k] * (s.glow if s.kind == "glow" else (s.glow if k >= 4 else 0.0))
    return col, emit


def art(rows, legend, anchor=(0, 0)):
    """Pixel art over a tile: rows read top-down, legend char -> (style, palette index)."""
    def f(t):
        ox, oy = anchor
        if ox == "c":
            ox = (t.w - max(len(r) for r in rows)) // 2
        if oy == "c":
            oy = (t.h - len(rows)) // 2
        for r, row in enumerate(rows):
            for c, ch in enumerate(row):
                if ch in legend:
                    t.set(ox + c, oy + r, *legend[ch])
    return f


def streaks(style, idx, n, seed):
    """Thin vertical runs of a brighter colour: water running down a limb."""
    def f(t):
        rng = np.random.default_rng(seed)
        for _ in range(n):
            i, j = int(rng.integers(0, t.w)), int(rng.integers(0, max(1, t.h // 2)))
            for _k in range(int(rng.integers(2, max(3, t.h - j)))):
                t.set(i, j, style, idx)
                j += 1
    return f


# ================================================================ atlas
class Atlas:
    def __init__(self, name):
        self.name = name
        self.col = np.zeros((ATLAS_MAX_H, ATLAS_W, 3), np.float32)
        self.emit = np.zeros((ATLAS_MAX_H, ATLAS_W, 3), np.float32)
        self.alpha = np.zeros((ATLAS_MAX_H, ATLAS_W), np.float32)
        self.x = self.y = self.row_h = 0
        self.h = 64

    def place(self, col, emit, alpha):
        h, w = col.shape[:2]
        if self.x + w > ATLAS_W:
            self.x, self.y, self.row_h = 0, self.y + self.row_h, 0
        if self.y + h > ATLAS_MAX_H:
            raise RuntimeError("atlas full")
        x, y = self.x, self.y
        self.col[y:y + h, x:x + w], self.emit[y:y + h, x:x + w], self.alpha[y:y + h, x:x + w] = col, emit, alpha
        self.x += w
        self.row_h = max(self.row_h, h)
        return x, y

    def finish(self):
        used = self.y + self.row_h
        self.h = 64
        while self.h < used:
            self.h *= 2

    def uv(self, x, y, w, h):
        e = 0.02
        u0, u1 = (x + e) / ATLAS_W, (x + w - e) / ATLAS_W
        v0, v1 = 1 - (y + h - e) / self.h, 1 - (y + e) / self.h
        return [(u0, v0), (u1, v0), (u1, v1), (u0, v1)]

    def images(self):
        if getattr(self, "_imgs", None):
            return self._imgs
        out = []
        for kind, arr, a in (("tex", self.col, self.alpha), ("glow", self.emit, (self.emit.max(axis=2) > 0).astype(np.float32))):
            img = bpy.data.images.new("%s_%s" % (self.name, kind), ATLAS_W, self.h, alpha=True)
            rgba = np.concatenate([arr[:self.h], a[:self.h, :, None]], axis=2)
            img.pixels.foreach_set(np.flipud(rgba).astype(np.float32).ravel())
            img.pack()
            out.append(img)
        self._imgs = out
        return out

    def save(self, folder, name):
        """<name>.png and <name>_glowmask.png: GeckoLib 4's AutoGlowingGeoLayer finds the glowmask by that suffix."""
        os.makedirs(folder, exist_ok=True)
        paths = []
        for img, fname in zip(self.images(), (name, name + "_glowmask")):
            img.filepath_raw = os.path.join(folder, fname + ".png")
            img.file_format = "PNG"
            img.save()
            paths.append(img.filepath_raw)
        return paths


# ================================================================ bones and cubes
FACES = {  # face: (normal axis, sign, u axis, u sign, v axis, v sign); u = right, v = up as seen from outside
    "n": (1, -1, 0, 1, 2, 1), "s": (1, 1, 0, -1, 2, 1), "w": (0, -1, 1, -1, 2, 1), "e": (0, 1, 1, 1, 2, 1),
    "u": (2, 1, 0, 1, 1, 1), "d": (2, -1, 0, 1, 1, -1),
}
BEDROCK_FACE = {"n": "north", "s": "south", "e": "west", "w": "east", "u": "up", "d": "down"}


class Creature:
    def __init__(self, name, styles, seed=7):
        self.name, self.styles = name, styles
        self.atlas = Atlas(name)
        self.bones = {}
        self.order = []
        self.seed = seed
        self.scale_root = bpy.data.objects.new(name + "_px", None)
        self.scale_root.scale = (MODEL_PX,) * 3
        bpy.context.collection.objects.link(self.scale_root)

    def bone(self, name, parent, pivot, rest=(0, 0, 0)):
        b = Bone(self, name, self.bones[parent] if parent else None, pivot, rest)
        self.bones[name] = b
        self.order.append(b)
        return b

    def ncubes(self, prefix=""):
        return sum(len(b.cubes) for b in self.order if b.name.startswith(prefix))

    def build(self):
        meshes = []
        for b in self.order:
            for c in b.cubes:
                c["faces"] = {}
                for face in FACES:
                    sty = self.styles[c["style"] if face not in c["face_style"] else c["face_style"][face]]
                    na, ns, ua, us, va, vs = FACES[face]
                    w, h = max(1, int(round(c["size"][ua]))), max(1, int(round(c["size"][va])))
                    t = Tile(w, h)
                    paint_index(t, sty, face, np.random.default_rng(c["seed"] * 7 + "nsweud".index(face)), c["tone"])
                    for ov in c["paint"].get(face, []) + c["paint"].get("*" if face in "nswe" else "", []):
                        ov(t)
                    col, emit = finish(t, sty, self.styles)
                    x, y = self.atlas.place(col, emit, np.full((h, w), sty.alpha, np.float32))
                    c["faces"][face] = (x, y, w, h, c["style"] if face not in c["face_style"] else c["face_style"][face])
        self.atlas.finish()
        imgs = self.atlas.images()
        mats = {}
        for b in self.order:
            if not b.cubes:
                continue
            verts, faces, uvs, mat = [], [], [], []
            for c in b.cubes:
                a = [c["centre"][k] - c["size"][k] / 2 for k in range(3)]
                z = [c["centre"][k] + c["size"][k] / 2 for k in range(3)]
                R = Euler([math.radians(r) for r in c["rot"]], "XYZ").to_matrix()
                pv = Vector(c["pivot"])
                for face, (na, ns, ua, us, va, vs) in FACES.items():
                    corners = []
                    for cu, cv in ((0, 0), (1, 0), (1, 1), (0, 1)):
                        p = [0.0, 0.0, 0.0]
                        p[na] = z[na] if ns > 0 else a[na]
                        p[ua] = (a[ua] if us > 0 else z[ua]) if cu == 0 else (z[ua] if us > 0 else a[ua])
                        p[va] = (a[va] if vs > 0 else z[va]) if cv == 0 else (z[va] if vs > 0 else a[va])
                        corners.append(tuple(R @ (Vector(p) - pv) + pv))
                    n0 = len(verts)
                    verts += corners
                    faces.append((n0, n0 + 1, n0 + 2, n0 + 3))
                    x, y, w, h, sname = c["faces"][face]
                    uvs.append(self.atlas.uv(x, y, w, h))
                    mat.append(sname)
            me = bpy.data.meshes.new(b.name + "_mesh")
            me.from_pydata(verts, [], faces)
            uv = me.uv_layers.new(name="UV")
            for f, quad in zip(me.polygons, uvs):
                for li, (u, v) in zip(f.loop_indices, quad):
                    uv.data[li].uv = (u, v)
            names = sorted(set(mat))
            for nm in names:
                if nm not in mats:
                    mats[nm] = material("%s_%s" % (self.name, nm), self.styles[nm], imgs)
                me.materials.append(mats[nm])
            for f, nm in zip(me.polygons, mat):
                f.material_index = names.index(nm)
                f.use_smooth = False
            o = bpy.data.objects.new(b.name + "_cubes", me)
            o.parent = b.ob
            bpy.context.collection.objects.link(o)
            meshes.append(o)
        self.materials = mats
        return meshes

    # ---------------------------------------------------------------- GeckoLib export
    def export_geo(self, path, texture_name):
        def conv(v):
            return F @ Vector(v)

        def rot_conv(deg):
            R = Euler([math.radians(r) for r in deg], "XYZ").to_matrix()
            e = (F @ R @ F.transposed()).to_euler("XYZ")
            return [round(math.degrees(a), 3) for a in e]
        bones = []
        absp = {}
        for b in self.order:
            p = Vector(b.pivot) + (absp[b.parent.name] if b.parent else Vector((0, 0, 0)))
            absp[b.name] = p
            entry = {"name": b.name, "pivot": [round(x, 3) for x in conv(p)]}
            if b.parent:
                entry["parent"] = b.parent.name
            if any(abs(r) > 1e-6 for r in b.rest):
                entry["rotation"] = rot_conv(b.rest)
            cubes = []
            for c in b.cubes:
                lo = Vector([c["centre"][k] - c["size"][k] / 2 for k in range(3)]) + p
                hi = Vector([c["centre"][k] + c["size"][k] / 2 for k in range(3)]) + p
                a, z = conv(lo), conv(hi)
                origin = [round(min(a[k], z[k]), 3) for k in range(3)]
                size = [round(abs(z[k] - a[k]), 3) for k in range(3)]
                cube = {"origin": origin, "size": size,
                        "uv": {BEDROCK_FACE[f]: {"uv": [x, y], "uv_size": [w, h]} for f, (x, y, w, h, _s) in c["faces"].items()}}
                if any(abs(r) > 1e-6 for r in c["rot"]):
                    cube["pivot"] = [round(x, 3) for x in conv(Vector(c["pivot"]) + p)]
                    cube["rotation"] = rot_conv(c["rot"])
                cubes.append(cube)
            if cubes:
                entry["cubes"] = cubes
            bones.append(entry)
        geo = {"format_version": "1.12.0", "minecraft:geometry": [{
            "description": {"identifier": "geometry.fantasia.%s" % self.name, "texture_width": ATLAS_W,
                            "texture_height": self.atlas.h, "visible_bounds_width": 12, "visible_bounds_height": 20,
                            "visible_bounds_offset": [0, 8, 0]},
            "bones": bones}]}
        with open(path, "w") as f:
            json.dump(geo, f, indent=1)
        return path

    def export_anims(self, path, clips, frames, fps):
        """clips: name -> (t0, t1, loop). frames: list of {bone: (loc px, rot deg offsets, scale)} per frame."""
        def rot_conv(rest, off):
            R0 = Euler([math.radians(r) for r in rest], "XYZ").to_matrix()
            R1 = Euler([math.radians(r) for r in Vector(rest) + Vector(off)], "XYZ").to_matrix()
            e0 = (F @ R0 @ F.transposed()).to_euler("XYZ")
            e1 = (F @ R1 @ F.transposed()).to_euler("XYZ", e0)
            return [round(math.degrees(e1[k] - e0[k]), 2) for k in range(3)]
        anims = {}
        for name, (t0, t1, loop) in clips.items():
            f0, f1 = int(round(t0 * fps)), min(len(frames) - 1, int(round(t1 * fps)))
            bones = {}
            for b in self.order:
                rot, pos, scl = {}, {}, {}
                for f in range(f0, f1 + 1, 2):
                    loc, r, s = frames[f][b.name]
                    key = "%.4g" % ((f - f0) / fps)
                    rr = rot_conv(b.rest, r)
                    if any(abs(x) > 0.01 for x in rr):
                        rot[key] = rr
                    pp = F @ Vector(loc)
                    if pp.length > 0.01:
                        pos[key] = [round(x, 3) for x in pp]
                    if abs(s - 1) > 0.002:
                        scl[key] = [round(s, 4)] * 3
                entry = {k: v for k, v in (("rotation", rot), ("position", pos), ("scale", scl)) if v}
                if entry:
                    bones[b.name] = entry
            anims["animation.%s.%s" % (self.name, name)] = {"loop": loop, "animation_length": round(t1 - t0, 3), "bones": bones}
        with open(path, "w") as f:
            json.dump({"format_version": "1.8.0", "animations": anims}, f, indent=1)
        return path


class Bone:
    def __init__(self, creature, name, parent, pivot, rest):
        self.creature, self.name, self.parent = creature, name, parent
        self.pivot, self.rest = Vector(pivot), Vector(rest)
        self.cubes = []
        self.ob = bpy.data.objects.new(creature.name + "_" + name, None)
        self.ob.empty_display_size = 2
        bpy.context.collection.objects.link(self.ob)
        self.ob.parent = parent.ob if parent else creature.scale_root
        self.reset()

    def cube(self, style, centre, size, rot=(0, 0, 0), pivot=None, paint=None, face_style=None, tone=0.0):
        """A cube centred at centre (model px, bone-local), size (px), turned by rot (deg, XYZ) round pivot (default centre)."""
        c = self.creature
        c.seed += 1
        self.cubes.append({"style": style, "centre": tuple(centre), "size": tuple(size), "rot": tuple(rot),
                           "pivot": tuple(pivot or centre), "paint": paint or {}, "face_style": face_style or {},
                           "tone": tone, "seed": c.seed})
        return self

    def reset(self):
        self.loc, self.rot, self.scale = Vector((0, 0, 0)), Vector((0, 0, 0)), 1.0

    def local(self):
        e = Euler([math.radians(a) for a in self.rest + self.rot], "XYZ")
        return Matrix.LocRotScale(self.pivot + self.loc, e, (self.scale,) * 3)

    def world(self):
        if self.parent:
            return self.parent.world() @ self.local()
        return self.creature.scale_root.matrix_basis @ self.local()

    def key(self, f):
        self.ob.location = self.pivot + self.loc
        self.ob.rotation_euler = [math.radians(a) for a in self.rest + self.rot]
        self.ob.scale = (max(self.scale, 1e-4),) * 3
        for p in ("location", "rotation_euler", "scale"):
            self.ob.keyframe_insert(p, frame=f)


def leg_ik(parent, upper, lower, end, target, bend=1, level=True):
    """Two-bone IK in the parent's y-z plane (turns about x only): puts end's pivot on target (world, blocks).
    bend +1 puts the joint toward +y (behind), -1 toward -y. With level, end is turned to stay level with the ground."""
    pm = parent.world()
    t = pm.inverted() @ Vector(target)
    d = t - (upper.pivot + upper.loc)
    l1, l2 = math.hypot(lower.pivot.y, lower.pivot.z), math.hypot(end.pivot.y, end.pivot.z)
    dist = min(max(math.hypot(d.y, d.z), abs(l1 - l2) + 0.01), l1 + l2 - 0.01)
    base = math.atan2(d.y, -d.z)
    a1 = math.acos(max(-1.0, min(1.0, (l1 * l1 + dist * dist - l2 * l2) / (2 * l1 * dist))))
    g = math.acos(max(-1.0, min(1.0, (l1 * l1 + l2 * l2 - dist * dist) / (2 * l1 * l2))))
    th1, th2 = base + bend * a1, -bend * (math.pi - g)
    upper.rot.x = math.degrees(th1) - upper.rest.x
    lower.rot.x = math.degrees(th2) - lower.rest.x
    if level:
        end.rot.x = -math.degrees(pm.to_euler("XYZ").x + th1 + th2) - end.rest.x


def material(name, st, imgs):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt = m.node_tree
    b = nt.nodes["Principled BSDF"]
    uv = nt.nodes.new("ShaderNodeUVMap")
    uv.uv_map = "UV"
    tc, te = nt.nodes.new("ShaderNodeTexImage"), nt.nodes.new("ShaderNodeTexImage")
    tc.image, te.image = imgs
    for t in (tc, te):
        t.interpolation = "Closest"
        nt.links.new(uv.outputs["UV"], t.inputs["Vector"])
    nt.links.new(tc.outputs["Color"], b.inputs["Base Color"])
    nt.links.new(te.outputs["Color"], b.inputs["Emission Color"])
    b.inputs["Metallic"].default_value = st.metal
    b.inputs["Roughness"].default_value = st.rough
    b.inputs["Coat Weight"].default_value = st.coat
    b.inputs["Transmission Weight"].default_value = st.transmission
    b.inputs["IOR"].default_value = 1.1
    b.inputs["Alpha"].default_value = st.alpha
    b.inputs["Emission Strength"].default_value = 1.0
    b.name = "Principled BSDF"
    return m
