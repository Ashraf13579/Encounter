"""Vaelith, the Storm Wyrm: Encounter 0.7's flyer flagship (decisions D90 to D99 in docs/VERSION_0.7.md).

On the winged template (winged_template.py, rig_contract.FLYER). Built for the boss JSON "scale": 1.0: 16 units a block, so 16 texels
a block like vanilla mobs; about 21 blocks of wingspan, 15 from snout to tail blade, 4.6 blocks to the horn tips standing.

  python tools/blender/make_boss.py storm_wyrm                        (export, gates, silhouette and preview)
  python tools/blender/make_boss.py storm_wyrm --ship . --as encounter:storm_wyrm

Look (D93): storm-slate scales in staggered rows, pale storm-grey belly plates, deep indigo wing membranes with a fine network of
lightning veins, ivory horns, spines and claws darkening to their tips. Glow ONLY where it means something: the eyes, the storm core in
the chest (the weak point that opens when it lands) and the membrane veins (the wings are the second weak point). Silhouette: two
great swept-back horns and a crown of smaller ones, a spine ridge from the skull to the tail, and a forked lightning blade on the tail.
Clips: storm_wyrm_clips.py (kept apart so each file stays readable).
"""
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import encounter_kit as K  # noqa: E402
import winged_template as W  # noqa: E402

META = {"body": "flyer", "scale": 1.0, "id": "storm_wyrm",
        "glow_bones": ["head", "core", "right_membrane_1", "left_membrane_1"]}


# ================================================================ painters (palette index 0..4 per texel)
def grid(w, h):
    j = np.arange(h)[:, None] * np.ones((1, w))
    i = np.ones((h, 1)) * np.arange(w)[None, :]
    return i, j


def soft(w, h, rng, cell=4):
    gh, gw = h // cell + 2, w // cell + 2
    g = rng.uniform(-1, 1, (gh, gw))
    y = np.arange(h)[:, None] / cell
    x = np.arange(w)[None, :] / cell
    y0, x0 = np.floor(y).astype(int), np.floor(x).astype(int)
    fy, fx = y - y0, x - x0
    a, b, c, d = g[y0, x0], g[y0, x0 + 1], g[y0 + 1, x0], g[y0 + 1, x0 + 1]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def scales(w, h, face, rng):
    """Staggered rows of scales: each scale lit on its upper part, a dark rim at its lower edge (they overlap like roof tiles)."""
    i, j = grid(w, h)
    off = rng.integers(0, 3)
    row = (j + off) // 3
    col = (i + (row % 2) * 1.5) / 3.0
    fy = ((j + off) % 3) / 2.0
    fx = np.abs((col % 1.0) - 0.5) * 2
    idx = 2.55 - 0.9 * fy + 0.35 * (1 - fx) + 0.35 * soft(w, h, rng, 5)
    idx = np.where((fy > 0.9) | (fx > 0.92), idx - 1.0, idx)
    if face == "up":
        idx = idx + 0.4
    elif face == "down":
        idx = idx - 0.9
    if face in K.SIDE and h >= 4:
        idx[0, :] += 0.5
    if face in K.SIDE:
        idx = idx + 0.9 * (j / max(h - 1, 1)) ** 2   # countershading: the flanks lighten toward the belly (C160)
    return idx + (rng.uniform(0, 1, (h, w)) < 0.02) * 0.9


def plates(w, h, face, rng):
    """Belly plates: wide horizontal bands with a dark seam, lighter in the middle."""
    i, j = grid(w, h)
    band = (j % 3 == 2)
    c = 1.0 - np.abs(i - (w - 1) / 2) / max(w / 2, 1)
    idx = 2.2 + 0.9 * c + 0.25 * soft(w, h, rng, 3)
    return np.where(band, idx - 1.2, idx)


def web(w, h, face, rng):
    """Wing membrane: deep indigo, darker toward the trailing edge, faint ridges (lit veins are painted by veins())."""
    i, j = grid(w, h)
    idx = 2.0 + 0.45 * soft(w, h, rng, 6) - 0.5 * (j / max(h - 1, 1) if face in K.SIDE else 0)
    idx = idx + 0.35 * ((i % 7) == 3)
    if face in ("up", "down"):
        # C165: thin toward the trailing edge. Each strip runs from its bone (low z) to the edge (high z); GeckoLib's box UV puts the
        # up face's first row at low z and flips the down face, so the edge is the last row up and the first row down.
        e = j / max(h - 1, 1)
        idx = idx - 0.35 + 0.8 * (e if face == "up" else 1 - e)
    return idx if face in ("up", "down", "north", "south") else idx - 0.6


def horn(w, h, face, rng):
    """Ivory horn: ridged rings, lighter at the root side."""
    i, j = grid(w, h)
    return 2.6 + 0.6 * ((j % 3) == 0) - 0.4 * ((i + j) % 4 == 0) + 0.25 * rng.uniform(-1, 1, (h, w)) + (0.4 if face == "up" else 0)


def crystal(w, h, face, rng):
    """The storm core: jagged lightning lines, white-hot where they cross, deep blue between."""
    i, j = grid(w, h)
    a = np.abs(((i + 2 * j + rng.integers(0, 5)) % 6) - 3)
    b = np.abs(((2 * i - j + rng.integers(0, 5)) % 7) - 3)
    return 4.2 - 0.9 * np.minimum(a, b) + 0.2 * rng.uniform(-1, 1, (h, w))


def maw(w, h, face, rng):
    i, j = grid(w, h)
    return 1.2 + 0.8 * ((i + j) % 5 == 0) + 0.3 * rng.uniform(-1, 1, (h, w))


STYLES = {
    "scale": K.Style(["#0c1016", "#19212c", "#28354a", "#3d5070", "#6a80a3"], "metal", painter=scales),
    "scale_dark": K.Style(["#07090d", "#10151c", "#1a2230", "#283447", "#3e4f69"], "metal", painter=scales),
    "belly": K.Style(["#3c4552", "#66717f", "#939eab", "#bcc5cf", "#e4e9ef"], "metal", painter=plates),
    "under": K.Style(["#4a5462", "#76818f", "#a3aebb", "#c8d0da", "#eef2f6"], "metal", painter=plates),
    "membrane_under": K.Style(["#2c3a64", "#43568a", "#6378ae", "#889ccc", "#b4c4ea"], "cloth", painter=web),
    "spine": K.Style(["#3a8ad8", "#6cc0ff", "#a8e0ff", "#e0f6ff", "#ffffff"], "glow", glow=1.0),
    "membrane": K.Style(["#1a2246", "#2c3a6c", "#435694", "#6278b6", "#90a6da"], "cloth", painter=web),
    "vein": K.Style(["#0a3a6e", "#1a72c9", "#3fa8ff", "#9fdcff", "#f0fbff"], "glow", glow=1.0),
    "horn": K.Style(["#3a3428", "#6e6550", "#a09478", "#cdc2a4", "#f2ead4"], "trim", painter=horn),
    "horn_tip": K.Style(["#1c1915", "#35302a", "#544c42", "#7a6f60", "#a39684"], "dark"),
    "eye": K.Style(["#2a6fc0", "#5fb4ff", "#a6e1ff", "#dff5ff", "#ffffff"], "glow", glow=1.0),
    "core": K.Style(["#06306a", "#1062c4", "#3aa4ff", "#a8e4ff", "#ffffff"], "glow", glow=1.0, painter=crystal),
    "maw": K.Style(["#070406", "#14080c", "#230d13", "#34121b", "#4a1a26"], "dark", painter=maw),
}

ROLES = {"scale": "scale", "scale_dark": "scale_dark", "belly": "belly", "membrane": "membrane", "bone": "horn", "eye": "eye",
         "glow": "core", "mouth": "maw"}


def veins(seed, n=3):
    """Lightning veins across a membrane strip's faces: a few jagged lines (glowing) along the strip's length."""
    def f(w, h):
        rng = np.random.default_rng(seed)
        o = []
        if w < 3 or h < 3:
            return o
        for _k in range(n if h > 6 else 1):
            x = int(rng.integers(1, w - 1))
            for y in range(h):
                if rng.uniform() < 0.85:
                    o.append((x, y, "vein", 3 if rng.uniform() < 0.6 else 4))
                x = int(min(w - 1, max(0, x + rng.choice([-1, 0, 0, 1]))))
        return o
    return f


# ================================================================ detail on top of the template
def horn_chain(bone, base, segs, side, style_root="horn"):
    """A curved horn: segments (length, thickness, pitch, yaw), each turned more than the last (pitch + is up, yaw + is outward),
    chained tip to tip. The direction of each segment comes from the same rotation the game applies, so the pieces meet."""
    x, y, z = base
    pitch = yaw = 0.0
    for k, (ln, th, dp, dy) in enumerate(segs):
        pitch += dp
        yaw += dy
        rot = (pitch, yaw * side, 0)
        R = K._rot(rot)[:3, :3]
        dm = R @ np.array([0.0, 0.0, 1.0])
        d = np.array([-dm[0], dm[1], dm[2]])                     # GeckoLib model space -> file space (x mirrored)
        c = np.array([x, y, z]) + d * ln / 2
        st = style_root if k < len(segs) - 1 else "horn_tip"
        bone.box(st, tuple(c), (th, th, ln), rotation=rot, pivot=tuple(c))
        x, y, z = (np.array([x, y, z]) + d * (ln - 1.0))


def head_detail(b):
    w, h, z0, z1, cy = W.DIMS["head"]
    for side in (-1, 1):
        sx = side
        # the great horns: from the back of the skull, back and up, curving down at the end
        horn_chain(b, (sx * 5.5, cy + 5, z1 - 4), [(9, 4, 20, 14), (9, 3, -4, 6), (8, 3, -12, 4), (7, 2, -16, 2), (5, 1, -14, 0)], sx)
        # a second, smaller pair below them
        horn_chain(b, (sx * 7.5, cy + 1, z1 - 2), [(6, 3, 8, 30), (6, 2, -6, 10), (5, 1, -10, 4)], sx)
        # cheek frills: three thin spines fanning back from the jaw hinge
        for k, (dy, ln) in enumerate(((-2, 7), (0, 9), (2, 6))):
            px, py, pz = sx * (w / 2 + 0.5), cy - 2 + dy * 1.6, z1 - 3
            b.box("horn", (px + sx * 1.5, py, pz + ln / 2), (1, 1, ln), rotation=(dy * 8, -sx * 28, 0), pivot=(px, py, pz))
        # brow horns over the eyes
        b.box("horn", (sx * (w / 2 - 1), cy + 6.5, z0 + 6), (2, 2, 5), rotation=(25, -sx * 15, 0), pivot=(sx * (w / 2 - 1), cy + 6, z0 + 4))
        # the eye socket ridge and the glowing slit
        b.box("scale_dark", (sx * (w / 2 - 0.2), cy + 3.2, z0 + 4), (1, 1, 6))
    # crest spines down the back of the skull
    for k in range(3):
        b.box("horn", (0, cy + h / 2 + 1.5, z0 + 6 + 4 * k), (1, 3, 2), rotation=(-30, 0, 0), pivot=(0, cy + h / 2, z0 + 6 + 4 * k))
    sw, sh, sz0, sz1, scy = W.DIMS["snout"]
    b.box("horn", (0, scy + sh / 2 + 1.5, sz0 + 4), (2, 3, 3), rotation=(-20, 0, 0), pivot=(0, scy + sh / 2, sz0 + 4))   # nose horn
    b.box("scale_dark", (0, scy + sh / 2 + 0.5, sz0 + 12), (5, 1, 6), tone=0.2)
    for sx in (-1, 1):
        b.box("horn", (sx * (sw / 2 - 1), scy - sh / 2 - 1.5, sz0 + 1.5), (1, 3, 1))     # the long front fangs


def jaw_detail(b):
    jw, jh, jz0, jz1, jcy = W.DIMS["jaw"]
    b.box("horn", (0, jcy - jh / 2 - 1, jz0 + 3), (2, 2, 3), rotation=(-25, 0, 0), pivot=(0, jcy - jh / 2, jz0 + 3))
    for sx in (-1, 1):
        b.box("horn", (sx * (jw / 2 - 1), jcy + jh / 2 + 1.5, jz0 + 1.5), (1, 3, 1))
        for k in range(3):
            b.box("horn", (sx * (jw / 2 + 0.5), jcy - 1, jz1 - 4 - 4 * k), (1, 1, 4), rotation=(0, sx * 20, 0), pivot=(sx * (jw / 2), jcy - 1, jz1 - 4 - 4 * k))


def neck_frill(i):
    def f(b):
        w, h, z0, z1, cy = W.DIMS["neck"][i]
        for sx in (-1, 1):
            b.box("scale_dark", (sx * (w / 2 + 0.5), cy + 1, (z0 + z1) / 2), (1, h - 5, int(z1 - z0) - 6), tone=0.15)
    return f


def chest_detail(b):
    w, h, z0, z1, cy = W.DIMS["chest"]
    # the storm core sits in a split between two heavy breast plates
    for sx in (-1, 1):
        b.box("belly", (sx * 5, cy - 2, z0 - 0.5), (8, 16, 1), rotation=(0, sx * 10, 0), pivot=(sx * 1.5, cy - 2, z0), tone=0.1)
        b.box("scale_dark", (sx * 2, cy - 2, z0 - 1.2), (1, 14, 1))
    b.box("scale", (0, cy + 8, z0 - 1), (14, 4, 2), tone=0.2)                             # the collar over the core
    for sx in (-1, 1):
        for k in range(3):
            b.box("scale_dark", (sx * (w / 2 + 0.5), cy - 4 + 4 * k, z0 + 8 + 7 * k), (1, 3, 8), tone=0.1 * k)   # flank ribs


def core_detail(b):
    b.box("core", (0, 44, -35.5), (2, 4, 1))
    b.box("core", (0, 49, -34.5), (2, 2, 1), rotation=(0, 0, 30), pivot=(0, 49, -34.5))
    b.box("core", (0, 39, -34.5), (2, 2, 1), rotation=(0, 0, -30), pivot=(0, 39, -34.5))


def tail_blade(b):
    w, h, z0, z1, cy = W.DIMS["tail"][-1]
    # a forked blade like a lightning bolt: a flat main fin, a zig, and two prongs
    b.box("horn", (0, cy, z1 + 4), (1, 7, 9), tone=0.1)
    b.box("horn", (0, cy + 4, z1 + 9), (1, 4, 6), rotation=(-25, 0, 0), pivot=(0, cy + 3, z1 + 7))
    b.box("horn", (0, cy - 4, z1 + 9), (1, 4, 6), rotation=(25, 0, 0), pivot=(0, cy - 3, z1 + 7))
    b.box("horn_tip", (0, cy + 7, z1 + 13), (1, 3, 5), rotation=(-40, 0, 0), pivot=(0, cy + 6, z1 + 11))
    b.box("horn_tip", (0, cy - 6.5, z1 + 12.5), (1, 2, 5), rotation=(35, 0, 0), pivot=(0, cy - 6, z1 + 11))
    b.box("scale_dark", (0, cy, z1 + 0.5), (3, 3, 2))


def leg_detail(b):
    hx, hy, hz = W.DIMS["leg"]["hip"]
    b.box("horn", (hx - 6.5, hy - 12, hz + 4), (1, 2, 5), rotation=(20, 0, 0), pivot=(hx - 6.5, hy - 12, hz + 2))   # thigh spur
    b.box("scale_dark", (hx - 1, hy - 2, hz + 8.5), (10, 6, 1), tone=0.1)


def wing_detail(b):
    sx_, sy_, sz_ = W.DIMS["wing"]["shoulder"]
    ex = W.DIMS["wing"]["elbow"][0]
    for k in range(3):                                                    # spikes along the leading edge of the upper arm
        x = sx_ - 8 - 7 * k
        b.box("horn", (x, sy_ + 3.5, sz_ - 2), (1, 3, 2), rotation=(-20, 0, 15), pivot=(x, sy_ + 3, sz_ - 2))
    fore = b.model.bones["right_wing_fore"]
    wx = W.DIMS["wing"]["wrist"][0]
    for k in range(5):
        x = ex - 6 - 9 * k
        fore.box("horn", (x, 58 + 2.5, -18 - 2), (1, 2, 2), rotation=(-25, 0, 10), pivot=(x, 58 + 2, -18 - 2))
    fore.box("scale_dark", (ex + 1, 58 + 3, -18 + 2), (3, 3, 4), rotation=(0, 0, 0))     # elbow spur
    fore.box("horn", (ex + 1, 58 + 5.5, -18 + 4), (1, 3, 1), rotation=(-30, 0, 0), pivot=(ex + 1, 58 + 4, -18 + 4))


def paint_veins(M):
    """Lightning veins on the outer membranes (1 and 2) and a few on the inner ones: the wings are the second weak point."""
    for side in ("right", "left"):
        for k, n in ((1, 2), (2, 2), (3, 1), (4, 1)):
            for i, c in enumerate(M.bones["%s_membrane_%d" % (side, k)].cubes):
                if c.size[2] >= 6:
                    c.paint = {"up": [veins(1000 * k + 17 * i + (0 if side == "right" else 7), n)],
                               "down": [veins(2000 * k + 17 * i, n)]}
        for name in ("%s_membrane_fore" % side, "%s_membrane_arm" % side):
            for i, c in enumerate(M.bones[name].cubes):
                if c.size[2] >= 10 and i % 3 == 0:
                    c.paint = {"up": [veins(3000 + 31 * i + len(name), 1)], "down": [veins(4000 + 31 * i, 1)]}


THROAT_BONES = ("neck", "neck_2", "neck_3", "jaw")


def throat_veins(M):
    """C165: a glowing vein down the throat (the underside of each neck bone and the jaw), so the breath's charge has a path to
    show and the neck reads from below at night. One line on the down face of the widest cube of each bone."""
    for k, name in enumerate(THROAT_BONES):
        cubes = [c for c in M.bones[name].cubes if c.size[0] >= 4 and c.size[2] >= 6]
        if not cubes:
            continue
        c = max(cubes, key=lambda c: c.size[0] * c.size[2])
        paint = dict(c.paint or {})
        paint["down"] = list(paint.get("down", [])) + [veins(5000 + 37 * k, 1)]
        c.paint = paint


BODY_CHAIN = ("head", "jaw", "neck", "neck_2", "neck_3", "chest", "body", "tail", "tail_2", "tail_3", "tail_4", "tail_5", "tail_6",
              "right_thigh", "left_thigh", "right_shin", "left_shin", "right_leg", "left_leg")


SPINE_BONES = ("neck", "neck_2", "neck_3", "chest", "body", "tail", "tail_2", "tail_3", "tail_4", "tail_5")


def storm_spines(M):
    """The tip of every dorsal spine (the 1-wide cube on top of its 2-wide base) is storm-lit: a dotted line of light from the
    head to the tail blade that draws her back at night and from the side by day (C160)."""
    for name in SPINE_BONES:
        for c in M.bones[name].cubes:
            if c.style == "horn" and c.size[0] == 1 and abs(c.origin[0] + 0.5) < 1e-6:
                c.style = "spine"


def light_undersides(M):
    """The down face of every scale cube along the body (head to tail tip, the legs) takes the pale under-scale: from below, the way
    players see a flyer, and on the ground in side view, she reads as a dark back over a light belly (C160)."""
    for name in BODY_CHAIN:
        b = M.bones.get(name)
        if b is None:
            continue
        for c in b.cubes:
            if c.style in ("scale", "scale_dark") and "down" not in c.face_style:
                c.face_style["down"] = "under"
    for b in M.order:   # the membranes' undersides, as seen from below against the sky
        for c in b.cubes:
            if c.style == "membrane" and "down" not in c.face_style:
                c.face_style["down"] = "membrane_under"


def build_model():
    M = K.Model(META["id"], STYLES, seed=31)
    hooks = {"head": head_detail, "jaw": jaw_detail, "chest": chest_detail, "core": core_detail, "tail_6": tail_blade,
             "right_leg": leg_detail, "right_wing": wing_detail}
    for i in range(3):
        hooks["neck" if i == 0 else "neck_%d" % (i + 1)] = neck_frill(i)
    W.build_wyvern(M, ROLES, hooks=hooks)
    paint_veins(M)
    light_undersides(M)
    storm_spines(M)
    throat_veins(M)
    return M


def build():
    import storm_wyrm_clips as C
    M = build_model()
    M.paint()
    return M, C.clips(M), META
