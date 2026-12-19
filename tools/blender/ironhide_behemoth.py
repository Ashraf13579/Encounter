"""The Ironhide Behemoth, Encounter 0.6's flagship (D80): a huge armoured siege beast with a ruined watchtower chained to its back.

Story: a siege army caught it young, drove an iron goad into its neck, plated its legs and built a watchtower on its back. The army
is long gone; the beast still carries the tower and the goad, and it hates everything that climbs it. Players free it (or bring it
down) by breaking the four chain anchors that hold the tower, the leg plates that drive it, and the glowing goad wound.

On the quadruped rig contract and the template's skeleton (quadruped_template.skeleton), so its motion is the template's plus its
own abilities. Built for the boss JSON "scale": 1.0: 16 texels per block (vanilla's density, sharp when climbing), about 6.6 blocks
from tusk tip to rump, 9 with the tail, 3.9 to the shoulder hump and 5.9 to the brazier's flame.

  python tools/blender/make_boss.py ironhide_behemoth [--strips side,front34]

Extra bones (allowed by the contract): back (the saddle), tower > tower_top > banner (the tower sways a little on its straps and the
top more, the banner most: spring chains), chain_right / chain_left (+ _2: hanging chains), right_ear / left_ear, four
<leg>_plate bones (the iron greaves the fight breaks; hide them with the bone later), goad.
"""
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import encounter_kit as K  # noqa: E402
import quad_kit as Q  # noqa: E402
import quadruped_template as T  # noqa: E402
from hollow_king import blotch, grid  # noqa: E402  (shared painter noise)
from quad_kit import V, addp, track, ss, wave, Foot  # noqa: E402

DIMS = dict(T.DIMS, tail=(0, 46, 33), tail_step=9.0, tail_drop=1.5)   # the Behemoth's own: a longer tail in 6 segments

META = {"body": "quadruped", "scale": 1.0, "id": "ironhide_behemoth", "glow_bones": ["head", "goad", "tower_top", "back"]}


# ================================================================ painters (palette index 0..4 per texel)
def hide(w, h, face, rng):
    """Thick grey-brown hide: soft shading top to bottom, big folds and wrinkles, a few pale scars."""
    i, j = grid(w, h)
    v = j / max(h - 1, 1)
    b = blotch(w, h, rng, 4)
    if face in K.SIDE:
        idx = 2.55 - 0.9 * v + 0.35 * b + 0.12 * rng.uniform(-1, 1, (h, w))
        wr = np.sin(j * 1.7 + 2.5 * b + i * 0.25)
        idx = idx - 0.6 * (wr > 0.82) + 0.25 * (wr < -0.9)
        idx += 1.1 * (rng.uniform(0, 1, (h, w)) < 0.006)
        return idx
    if face == "up":
        return 2.9 + 0.35 * b + 0.1 * rng.uniform(-1, 1, (h, w))
    return 1.1 + 0.25 * b


def scute(w, h, face, rng):
    """Keratin armour plates: growth ridges parallel to the top edge, lit top rim, dark lower lip, chips."""
    i, j = grid(w, h)
    v = j / max(h - 1, 1)
    if face in K.SIDE or face == "up":
        idx = 2.7 - 1.1 * v + 0.3 * blotch(w, h, rng, 3) + 0.1 * rng.uniform(-1, 1, (h, w))
        idx -= 0.45 * ((j % 3) == 2)
        if h >= 3:
            idx[0, :] = np.maximum(idx[0, :], 3.7)
            idx[h - 1, :] = np.minimum(idx[h - 1, :], 0.7)
        if w >= 4:
            idx[:, 0] -= 0.3
            idx[:, w - 1] -= 0.3
        idx += 1.0 * (rng.uniform(0, 1, (h, w)) < 0.015)
        return idx
    return 1.0 + 0.2 * blotch(w, h, rng)


def iron(w, h, face, rng):
    """Old wrought iron: dark, rust blooming in patches (the warm top of the palette), lit edges, a hammered look."""
    i, j = grid(w, h)
    v = j / max(h - 1, 1)
    rust = np.clip(blotch(w, h, rng, 3) * 1.6 - 0.2, 0, 1)
    idx = 1.7 - 0.6 * v + 1.8 * rust + 0.25 * rng.uniform(-1, 1, (h, w))
    if face in K.SIDE and h >= 3:
        idx[0, :] = np.maximum(idx[0, :], 3.2)
        idx[h - 1, :] = np.minimum(idx[h - 1, :], 0.6)
    return idx + (0.6 if face == "up" else 0)


def stone(w, h, face, rng):
    """Masonry: courses 4 texels high, blocks 5 to 8 wide offset per course, mortar lines, each block its own tone."""
    i, j = grid(w, h)
    idx = np.zeros((h, w))
    for row in range(0, h, 4):
        x, off = -int(rng.integers(0, 6)), 0
        while x < w:
            bw = int(rng.integers(5, 9))
            tone = rng.uniform(-0.5, 0.5)
            idx[row:row + 4, max(0, x):max(0, x + bw)] = 2.5 + tone
            if 0 <= x < w:
                idx[row:row + 4, x] = 0.9
            x += bw
        idx[row, :] = 1.0
    idx += 0.3 * blotch(w, h, rng, 3) + 0.12 * rng.uniform(-1, 1, (h, w))
    if face == "up":
        idx += 0.5
    return idx


def wood(w, h, face, rng):
    """Weathered planks: grain along the long side, dark seams every 4 or 5 texels."""
    i, j = grid(w, h)
    along_x = w >= h
    a, c = (i, j) if along_x else (j, i)
    idx = 2.2 + 0.4 * np.sin(a * 0.9 + 3 * blotch(w, h, rng, 4)) + 0.15 * rng.uniform(-1, 1, (h, w))
    idx -= 1.2 * ((c % 5) == 4)
    return idx + (0.4 if face == "up" else -0.3 if face == "down" else 0)


def strap(w, h, face, rng):
    """Leather straps and girths: stitched edges, worn middle."""
    i, j = grid(w, h)
    idx = 2.3 + 0.3 * blotch(w, h, rng, 2) + 0.1 * rng.uniform(-1, 1, (h, w))
    if w >= 3:
        idx[:, 0] = 1.2
        idx[:, w - 1] = 1.2
    return idx


def chainp(w, h, face, rng):
    """Chain links: alternating bright link edges and dark gaps."""
    i, j = grid(w, h)
    return 1.6 + 1.6 * (((j + (i % 2)) % 2) == 0) + 0.2 * rng.uniform(-1, 1, (h, w))


def ivory(w, h, face, rng):
    """Tusk ivory: growth rings across the length, darker at the root, small cracks."""
    i, j = grid(w, h)
    along = i if w >= h else j
    idx = 2.8 + 0.45 * np.sin(along * 1.3 + rng.uniform(0, 6)) + 0.12 * rng.uniform(-1, 1, (h, w))
    idx -= 0.8 * (rng.uniform(0, 1, (h, w)) < 0.02)
    return idx


def cloth(w, h, face, rng):
    """The tattered siege banner: vertical folds, faded patches, a frayed lower edge."""
    i, j = grid(w, h)
    v = j / max(h - 1, 1)
    idx = 2.4 - 0.6 * v + 0.5 * np.sin(i * 1.2 + rng.uniform(0, 6)) + 0.3 * blotch(w, h, rng)
    if h >= 3:
        idx[h - 1, :] = np.minimum(idx[h - 1, :], 0.5 + rng.uniform(0, 1.5, w))
    return idx


def flame(w, h, face, rng):
    i, j = grid(w, h)
    c = 1.0 - np.maximum(np.abs(i - (w - 1) / 2) / max(w / 2, 1), np.abs(j - (h - 1) * 0.65) / max(h / 2, 1))
    return 0.5 + 3.4 * np.clip(c, 0, 1) + 0.35 * rng.uniform(-1, 1, (h, w))


STYLES = {
    "hide": K.Style(["#3a302a", "#625246", "#8a7868", "#b09c8a", "#d6c4b0"], "dark", painter=hide),
    "scute": K.Style(["#1c1f21", "#363c3f", "#535c60", "#78848a", "#c08452"], "dark", painter=scute),   # top index: the rusted rim
    "iron": K.Style(["#1e1a1a", "#3e3330", "#6a4a34", "#a8602a", "#e08a3c"], "metal", painter=iron),
    "stone": K.Style(["#38383b", "#545457", "#727276", "#909094", "#b2b2b4"], "dark", painter=stone),
    "wood": K.Style(["#24170c", "#432b16", "#644121", "#85592d", "#a3733c"], "dark", painter=wood),
    "strap": K.Style(["#3a1c0a", "#64320f", "#8e4c1c", "#b4682a", "#d88c44"], "dark", painter=strap),
    "chain": K.Style(["#141416", "#2a2a2e", "#46464b", "#6a6a70", "#9a9aa0"], "metal", painter=chainp),
    "ivory": K.Style(["#857a64", "#aea284", "#d0c6a6", "#e8e0c6", "#faf5e6"], "trim", painter=ivory),
    "hoof": K.Style(["#4e4334", "#766650", "#9c8a6c", "#bfae8e", "#dccfb2"], "trim", painter=ivory),
    "banner": K.Style(["#260908", "#4a110d", "#761b15", "#9c2c20", "#c04833"], "cloth", painter=cloth),
    "moss": K.Style(["#1b2410", "#2e3d18", "#435a22", "#5b762c", "#76913a"], "dark"),
    "mouth": K.Style(["#120806", "#2a0e0b", "#4a1712", "#6e2a20", "#8f4433"], "dark"),
    "fire": K.Style(["#6a1e00", "#c04a00", "#ff8c1a", "#ffc85a", "#fff3c8"], "glow", glow=1.0, painter=flame),
    "eye": K.Style(["#7a2a00", "#d65a00", "#ff9a2a", "#ffd070", "#fff6d8"], "glow", glow=1.0),
    "brand": K.Style(["#5a0c00", "#a82200", "#ff5a14", "#ffa040", "#ffe2b0"], "glow", glow=1.0),
}


# ================================================================ painted details
def rivets(step=3, style="iron", k=4):
    def f(w, h):
        if w < 3 or h < 3:
            return []
        o = []
        for i in range(1, w - 1, step):
            o += [(i, 1, style, k), (i, h - 2, style, k - 1)]
        return o
    return f


def moss(seed, amount=0.25):
    """Moss growing up from the bottom of old stone."""
    def f(w, h):
        rng = np.random.default_rng(seed)
        o = []
        for i in range(w):
            top = int(h * (1 - amount * rng.uniform(0.2, 1.0)))
            for j in range(top, h):
                if rng.uniform() < 0.75:
                    o.append((i, j, "moss", int(rng.integers(1, 4))))
        for _ in range(w * h // 40):
            o.append((int(rng.integers(0, w)), int(rng.integers(0, h)), "moss", int(rng.integers(2, 5))))
        return o
    return f


def slit(w, h):
    """An arrow slit in a tower wall."""
    c = w // 2
    return [(c, j, "mouth", 0) for j in range(max(1, h // 4), max(2, h // 4 + 6))] + [(c - 1, h // 4 + 2, "mouth", 1), (c + 1, h // 4 + 2, "mouth", 1)]


def mouth_line(w, h):
    return [(i, h - 1, "mouth", 0) for i in range(w)] + [(i, h - 2, "mouth", 2) for i in range(1, w - 1, 2)]


def nostrils(w, h):
    c = (w - 1) / 2
    return [(int(c - 3), 2, "mouth", 0), (int(c - 2), 2, "mouth", 0), (int(c + 2), 2, "mouth", 0), (int(c + 3), 2, "mouth", 0),
            (int(c - 3), 3, "mouth", 1), (int(c + 3), 3, "mouth", 1)]


def ember_crack(w, h):
    """C140: a glowing crack across the ramming plate's face (texture and glowmask only): the front had no glow at night."""
    if w < 6 or h < 4:
        return []
    o, y = [], h // 2
    for i in range(1, w - 1):
        y = max(1, min(h - 2, y + (1 if i % 5 == 2 else -1 if i % 5 == 4 else 0)))
        o.append((i, y, "brand", 3 if i % 3 else 4))
    o += [(w // 3, y2, "brand", 2) for y2 in range(1, h // 2)]                 # a branch up toward the band
    return o


def ember_nostrils(w, h):
    """C140: the nostrils glow like a forge's mouth, so the charge has a face at night."""
    return [(x, y, "brand", k) for x, y, _, k in nostrils(w, h)]


def scars(seed):
    """Old pale weapon scars across the hide (it has been a siege engine for a long time)."""
    def f(w, h):
        rng = np.random.default_rng(seed)
        o = []
        for _ in range(max(1, w * h // 120)):
            x, y = int(rng.integers(0, w)), int(rng.integers(0, h))
            dx, dy = (1, 1) if rng.uniform() < 0.5 else (1, -1)
            for k in range(int(rng.integers(3, 7))):
                o.append((x + k * dx, y + k * dy, "hide", 4))
        return o
    return f


# ================================================================ geometry helpers
def rod(bone, style, p0, p1, t=1, **kw):
    """A cube of thickness t from p0 to p1 (file coordinates): ropes, chains, beams, tusks."""
    p0, p1 = np.array(p0, float), np.array(p1, float)
    d = p1 - p0
    L = max(1, int(round(np.linalg.norm(d))))
    g = np.array([-d[0], d[1], d[2]]) / np.linalg.norm(d)
    a = -math.degrees(math.asin(max(-1, min(1, g[2]))))
    c = math.degrees(math.atan2(-g[0], g[1]))
    mid = (p0 + p1) / 2
    bone.box(style, tuple(mid), (t, L, t), rotation=(a, 0, c), pivot=tuple(mid), **kw)


def shingles(bone, sx, x, ys, zs, size, tilt, style="scute", seed=0, paint=None):
    """Rows of overlapping armour plates on a flank: each row tilts out at the bottom, rows overlap like roof tiles."""
    for r, y in enumerate(ys):
        for c, z in enumerate(zs):
            zz = z + (size[2] / 2 if r % 2 else 0)
            bone.box(style, (sx * x, y, zz), size, rotation=(0, 0, -sx * tilt), pivot=(sx * (x - size[0] / 2), y + size[1] / 2, zz),
                     paint=paint or {}, tone=0.15 * ((r + c + seed) % 3 - 1))


# ================================================================ the model
def build_model():
    M = K.Model(META["id"], STYLES, seed=31)
    B = T.skeleton(M, DIMS, tail_segments=6, ears=True, back=True)
    body, chest, neck, head, jaw = B["body"], B["chest"], B["neck"], B["head"], B["jaw"]

    # ---- rump (body bone)
    body.box("hide", (0, 39.5, 15), (32, 25, 38), paint={"side": [scars(3)]})
    for sx in (-1, 1):
        body.box("hide", (sx * 16.5, 39, 15), (3, 20, 32))
    body.box("hide", (0, 52, 15), (26, 2, 32))
    body.box("hide", (0, 26, 14), (26, 2, 30))
    body.box("hide", (0, 39, 34.5), (26, 20, 3))
    body.box("scute", (0, 46, 33.5), (20, 10, 3), rotation=(-12, 0, 0), pivot=(0, 51, 33.5))          # rump plate
    for k, x in enumerate((-8, 0, 8)):
        body.box("scute", (x, 53.5, 30), (7, 2, 8), rotation=(12, 0, 0), pivot=(x, 53, 26), tone=0.1 * k)
    for sx in (-1, 1):
        shingles(body, sx, 18.5, (47, 41, 35), (0, 8, 16, 24), (2, 7, 9), 8, seed=1)
        # girth straps over the shingles (they hold the saddle and the tower)
        for z in (0, 21):
            body.box("strap", (sx * 20, 39, z), (1, 26, 3))
            body.box("iron", (sx * 20.5, 33, z), (1, 3, 4), paint={"side": [rivets(2)]})                  # buckle
    for z in (0, 21):
        body.box("strap", (0, 24.5, z), (38, 1, 3))
    # rounding (0.6 polish): the rump's long edges bevelled, a sagging belly, so it reads as a body and not a crate
    for sx in (-1, 1):
        body.box("hide", (sx * 14.5, 51, 15), (5, 5, 34), rotation=(0, 0, sx * 45), pivot=(sx * 14.5, 51, 15), tone=0.06)
        body.box("hide", (sx * 13.5, 28.5, 14), (5, 5, 30), rotation=(0, 0, sx * 45), pivot=(sx * 13.5, 28.5, 14), tone=-0.08)
        body.box("hide", (sx * 13, 40, 33), (5, 18, 5), rotation=(0, sx * 45, 0), pivot=(sx * 13, 40, 33), tone=-0.04)
    body.box("hide", (0, 25.5, 16), (20, 3, 24), tone=0.12)                                           # belly sag
    body.box("hide", (0, 24, 16), (12, 2, 16), tone=0.16)

    # ---- chest and shoulders (chest bone)
    chest.box("hide", (0, 40, -20), (36, 28, 28), paint={"side": [scars(7)]})
    for sx in (-1, 1):
        chest.box("hide", (sx * 18.5, 41, -21), (3, 20, 24))
    chest.box("hide", (0, 57, -19), (30, 6, 22))
    chest.box("hide", (0, 61, -19), (22, 2, 16))
    chest.box("hide", (0, 33, -35), (28, 14, 2))
    chest.box("hide", (0, 25, -20), (28, 2, 24))
    for k, z in enumerate((-27, -21, -15, -9)):                                                       # the hump's crest of spikes
        chest.box("scute", (0, 64, z), (3, 4, 3), rotation=(-25, 0, 0), pivot=(0, 62, z))
        chest.box("scute", (0, 67.5, z + 1.2), (2, 3, 2), rotation=(-35, 0, 0), pivot=(0, 62, z))
    for k, z in enumerate((-26, -18, -10)):                                                           # hump plates, overlapping
        for sx in (-1, 1):
            chest.box("scute", (sx * 7, 61.5, z), (8, 2, 7), rotation=(0, 0, sx * -10), pivot=(sx * 3, 61, z), tone=0.12 * (k - 1))
    chest.box("iron", (0, 48, -34.5), (30, 8, 3), paint={"north": [rivets(3)], "side": [rivets(4)]})   # iron collar
    for sx in (-1, 1):
        chest.box("iron", (sx * 15.5, 44, -34.5), (3, 4, 3), rotation=(0, 0, sx * 20), pivot=(sx * 14, 46, -34.5))
        chest.box("scute", (sx * 20.5, 46, -21), (2, 10, 16), rotation=(0, 0, -sx * 14), pivot=(sx * 19.5, 51, -21))   # pauldron scute
        chest.box("scute", (sx * 21.5, 39, -21), (2, 7, 14), rotation=(0, 0, -sx * 10), pivot=(sx * 20.5, 42, -21))
        shingles(chest, sx, 19.5, (36, 30), (-30, -22, -14), (2, 6, 8), 6, seed=2)
    for sx in (-1, 1):                                                                                # rounding: shoulder and brisket bevels
        chest.box("hide", (sx * 16, 54, -20), (5, 5, 26), rotation=(0, 0, sx * 45), pivot=(sx * 16, 54, -20), tone=0.06)
        chest.box("hide", (sx * 14.5, 28, -20), (5, 5, 24), rotation=(0, 0, sx * 45), pivot=(sx * 14.5, 28, -20), tone=-0.08)
        chest.box("hide", (sx * 14, 40, -33.5), (5, 20, 5), rotation=(0, sx * 45, 0), pivot=(sx * 14, 40, -33.5), tone=-0.04)
    chest.box("hide", (0, 27, -30), (22, 6, 6), rotation=(45, 0, 0), pivot=(0, 27, -30), tone=0.1)  # brisket
    chest.box("hide", (0, 24.5, -20), (18, 2, 18), tone=0.14)

    # ---- neck, the goad
    neck.box("hide", (0, 41, -39), (24, 22, 12))
    neck.box("hide", (0, 29, -40), (16, 4, 8))                                                       # dewlap
    for sx in (-1, 1):                                                                                # skin folds where neck meets shoulder
        neck.box("hide", (sx * 11.5, 34, -37), (3, 3, 9), rotation=(0, 0, sx * 30), pivot=(sx * 11.5, 34, -37), tone=-0.12)
        neck.box("hide", (sx * 12, 39, -38), (2, 2, 10), rotation=(0, 0, sx * 20), pivot=(sx * 12, 39, -38), tone=-0.1)
    neck.box("hide", (0, 27, -42), (12, 3, 6), tone=0.1)                                            # dewlap hang
    for k, z in enumerate((-36, -41)):
        neck.box("scute", (0, 52.5, z), (16, 3, 5), rotation=(-8, 0, 0), pivot=(0, 51, z), tone=0.1 * k)
        for sx in (-1, 1):
            neck.box("scute", (sx * 12.5, 45, z), (2, 8, 5), rotation=(0, 0, -sx * 8), pivot=(sx * 12, 49, z))
    goad = M.bone("goad", "neck", (2, 52, -38))
    goad.box("iron", (2, 54, -38), (3, 7, 3), rotation=(-30, 0, -12), pivot=(2, 51, -38))
    goad.box("iron", (3.5, 60, -40.5), (2, 6, 2), rotation=(-30, 0, -12), pivot=(2, 51, -38))
    goad.box("iron", (5, 64.5, -43), (1, 4, 1), rotation=(-30, 0, -12), pivot=(2, 51, -38))
    goad.box("iron", (3, 58, -38), (6, 1, 2), rotation=(-30, 0, -12), pivot=(2, 51, -38))           # crossbar
    goad.box("brand", (2, 52.5, -38), (7, 1, 7))                                                     # the glowing wound
    goad.box("brand", (2, 53.5, -38), (5, 1, 5))
    for k in range(3):                                                                                # a broken chain off the crossbar
        goad.box("chain", (6.5, 56 - 2 * k, -36.5 - 0.4 * k), (1, 2, 1) if k % 2 == 0 else (1, 2, 1))

    # ---- head
    head.box("hide", (0, 37, -53), (22, 16, 18))
    head.box("hide", (0, 44.5, -52), (20, 4, 16), tone=0.05)                                         # cranium dome (0.6: heavier head)
    head.box("hide", (0, 47, -50), (14, 2, 10), tone=0.08)
    for sx in (-1, 1):
        head.box("hide", (sx * 11, 30.5, -55), (4, 8, 13), tone=0.08)                                  # jowls
        head.box("hide", (sx * 7.5, 34, -66), (3, 10, 8), rotation=(0, sx * 12, 0), pivot=(sx * 7.5, 34, -62), tone=0.12)   # muzzle cheeks
        head.box("hide", (sx * 10.5, 41, -46), (3, 6, 6), tone=-0.05)                                  # temple
    head.box("hide", (0, 32, -66), (16, 12, 8), paint={"north": [ember_nostrils]}, tone=0.12)
    head.box("hide", (0, 30, -71), (12, 6, 2), paint={"north": [nostrils]})
    head.box("scute", (0, 46.5, -56), (24, 3, 14))                                                   # brow armour
    head.box("scute", (0, 42, -63.5), (18, 8, 3), paint={"north": [rivets(4, "scute", 4), ember_crack]})   # the ramming plate
    head.box("iron", (0, 45.5, -64), (20, 2, 3), paint={"side": [rivets(3)]})                         # an iron band over it
    rod(head, "scute", (0, 37, -69), (0, 44, -72), t=5)                                              # nasal horn, curving forward
    rod(head, "scute", (0, 43, -71.5), (0, 49, -76), t=3)
    rod(head, "ivory", (0, 48, -75.5), (0, 52, -80), t=2)
    for sx in (-1, 1):
        head.box("eye", (sx * 11.5, 38, -58), (1, 2, 3))
        head.box("scute", (sx * 11.5, 40.5, -57.5), (2, 2, 7), rotation=(0, 0, sx * 12), pivot=(sx * 11, 41, -57.5))   # brow ridge
        head.box("scute", (sx * 11.5, 33.5, -51), (2, 6, 10), rotation=(0, 0, sx * -8), pivot=(sx * 11, 36, -51))       # cheek plate
        head.box("hide", (sx * 8.5, 27.5, -64), (4, 3, 4))                                            # tusk socket
        rod(head, "ivory", (sx * 9, 27, -63), (sx * 10, 21, -74), t=4)                                # the tusks: down and forward,
        rod(head, "ivory", (sx * 10, 21.5, -73), (sx * 11, 22, -82), t=3)                             # then out,
        rod(head, "ivory", (sx * 11, 21.5, -81), (sx * 11.5, 29, -87), t=2)                           # then up to a point
        head.box("iron", (sx * 9.7, 24, -69), (5, 2, 5), rotation=(-30, 0, 0), pivot=(sx * 9.7, 24, -69), paint={"side": [rivets(2)]})  # tusk ring
        for k in range(2):
            head.box("scute", (sx * 6, 46.5 + k, -48 - 3 * k), (3, 3, 3), rotation=(-20, 0, sx * 25), pivot=(sx * 6, 46, -48))  # brow horns
    jaw.box("hide", (0, 26.5, -58), (14, 5, 18), paint={"up": [mouth_line]})
    jaw.box("scute", (0, 24, -63), (12, 2, 8))                                                       # chin plate
    for k, x in enumerate((-5, -2, 2, 5)):
        jaw.box("ivory", (x, 29.5, -65), (1, 2, 1))
    for sx in (-1, 1):
        jaw.box("ivory", (sx * 6.5, 31, -62), (1, 4, 1), rotation=(10, 0, 0), pivot=(sx * 6.5, 29, -62))   # lower fangs
        ear = B["right_ear" if sx < 0 else "left_ear"]
        ear.box("hide", (sx * 13.5, 43, -48), (5, 8, 2), rotation=(0, 0, -sx * 25), pivot=(sx * 11, 43, -48))
        ear.box("iron", (sx * 15, 39.5, -48), (1, 2, 2), rotation=(0, 0, -sx * 25), pivot=(sx * 11, 43, -48))

    # ---- legs: hide, scutes, the iron greaves (their own bones), toenails
    for end in ("front", "back"):
        g = DIMS[end]
        for side, sx in (("right", -1), ("left", 1)):
            n = "%s_%s" % (end, side)
            x = sx * g["x"]
            hz, kz, az = g["hip"][1], g["knee"][1], g["ankle"][1]
            leg, shin, foot = B[n + "_leg"], B[n + "_shin"], B[n + "_foot"]
            fat = 14 if end == "back" else 12
            leg.box("hide", (x, (g["hip"][0] + g["knee"][0]) / 2 + 0.5, (hz + kz) / 2), (fat, g["hip"][0] - g["knee"][0] + 1, fat + 2))
            leg.box("scute", (x + sx * (fat / 2 + 0.5), 33, hz), (1, 12, fat), rotation=(0, 0, -sx * 6), pivot=(x + sx * fat / 2, 39, hz), paint={"side": [rivets(4, "scute", 4)]})
            if end == "front":
                leg.box("hide", (x, 25, hz + 7.5), (10, 8, 2))                                       # elbow
            else:
                leg.box("hide", (x, 36, hz + 8.5), (12, 8, 3))                                       # haunch
            shin.box("hide", (x, (g["knee"][0] + g["ankle"][0]) / 2, (kz + az) / 2), (10, g["knee"][0] - g["ankle"][0] + 1, 11))
            shin.box("hide", (x, 6.5, az), (12, 1, 12))
            plate = M.bone(n + "_plate", n + "_shin", (x, 14, kz - 6))
            plate.box("iron", (x, 13.5, kz - 6), (12, 13, 2), paint={"north": [rivets(3)]})
            plate.box("iron", (x, 21, kz - 5.5), (11, 4, 3))                                         # knee cop
            plate.box("iron", (x, 16, kz - 7.5), (2, 2, 2))                                          # boss
            plate.box("iron", (x, 16, kz - 9.5), (1, 1, 3))                                          # its spike
            for y in (9, 18):
                plate.box("strap", (x, y, kz - 0.5), (12, 2, 10))
            foot.box("hoof", (x, 3, az - 1), (14, 6, 14))
            for dx in (-4, 0, 4):
                foot.box("ivory", (x + dx, 1.5, az - 8.5), (3, 3, 1))

    # ---- tail and its club
    tail_w = (13, 11, 9, 8, 6)                                                                       # a long tapering tail, 6 segments (0.6 review)
    step = DIMS["tail_step"]
    for k, n in enumerate(("tail", "tail_2", "tail_3", "tail_4", "tail_5")):
        bn = B[n]
        px, py, pz = bn.pivot
        w = tail_w[k]
        bn.box("hide", (0, py, pz + step / 2), (w, w - 1, step + 1))
        bn.box("scute", (0, py + (w - 1) / 2 + 0.5, pz + step / 2), (max(w - 4, 2), 2, step - 1), tone=0.05 * (k % 2))
        if w >= 8:
            bn.box("scute", (0, py + (w - 1) / 2 + 2.5, pz + 3), (2, 3, 3), rotation=(-30, 0, 0), pivot=(0, py + (w - 1) / 2 + 1.5, pz + 3))
        bn.box("hide", (0, py - (w - 1) / 2 + 0.5, pz + step / 2), (w - 3, 1, step - 1), tone=0.12)      # paler underside
    t4 = B["tail_6"]
    px, py, pz = t4.pivot
    t4.box("hide", (0, py, pz + 3), (6, 6, 6))
    t4.box("scute", (0, py, pz + 9), (11, 9, 8))                                                     # the club
    t4.box("iron", (0, py, pz + 7), (12, 10, 2), paint={"side": [rivets(3)]})                         # iron band round it
    for sx in (-1, 1):
        t4.box("iron", (sx * 7, py, pz + 10), (3, 2, 2), rotation=(0, sx * 20, 0), pivot=(sx * 5.5, py, pz + 10))
        t4.box("iron", (sx * 4, py + 5.5, pz + 10), (2, 3, 2), rotation=(0, 0, -sx * 25), pivot=(sx * 4, py + 4.5, pz + 10))
    t4.box("iron", (0, py + 5.5, pz + 9), (2, 3, 2))
    t4.box("scute", (0, py, pz + 13.5), (7, 5, 1))

    # ---- the saddle (back bone)
    back = B["back"]
    back.box("wood", (0, 54.5, 10), (30, 3, 32))
    for sx in (-1, 1):
        back.box("wood", (sx * 15.5, 48.5, 10), (1, 9, 30))
        back.box("wood", (sx * 16, 53.5, 10), (2, 2, 33))                                            # rail
        for z in (-4, 24):                                                                           # the four chain anchors
            back.box("iron", (sx * 13, 56.5, z), (5, 1, 5), paint={"up": [rivets(2)]})
            back.box("iron", (sx * 13, 58.5, z), (1, 3, 3))
            back.box("iron", (sx * 13, 60.5, z), (1, 1, 3))
            back.box("brand", (sx * 13, 57.5, z), (4, 1, 4))                                        # the anchor's ember-hot seat: hit here
            back.box("brand", (sx * 13, 59, z), (2, 2, 2))
    back.box("strap", (0, 56.5, -5), (24, 1, 2))
    for sx in (-1, 1):                                                                                # the saddle blanket's ragged fringe
        for k in range(6):
            back.box("banner", (sx * 16.8, 44.5 - (k % 2), -3 + 5.2 * k), (1, 3 + (k % 3), 3), tone=0.08 * ((k % 3) - 1))
    back.box("strap", (0, 56.5, 25), (24, 1, 2))

    # ---- the tower
    tw = M.bone("tower", "back", (0, 56, 10))
    tw.box("stone", (0, 57.5, 10), (22, 3, 22), paint={"side": [moss(1, 0.5)]})
    tw.box("stone", (0, 69, 0.5), (20, 20, 3), paint={"north": [slit, moss(2)], "south": [moss(3)]})
    tw.box("stone", (0, 64.5, 19.5), (20, 11, 3), paint={"south": [moss(4)]})
    tw.box("stone", (-5, 72, 19.5), (8, 4, 3))                                                       # the broken south wall's stub
    for sx in (-1, 1):
        tw.box("stone", (sx * 8.5, 67, 10), (3, 17, 16), paint={"side": [slit, moss(5 + sx)]})
        tw.box("stone", (sx * 10, 63, 0.5), (3, 9, 4))                                               # buttresses
        tw.box("stone", (sx * 10, 63, 19.5), (3, 7, 4))
        tw.box("wood", (sx * 12, 75, 6), (6, 2, 2))                                                  # hoarding beams
        tw.box("wood", (sx * 12, 75, 14), (6, 2, 2))
        for z in (-4, 24):                                                                           # taut chains: anchor -> wall
            rod(tw, "chain", (sx * 13, 61, z), (sx * 10, 70, 2 if z < 0 else 18), t=1)
    for k, (x, y, z, w, h) in enumerate(((-6, 64, -1.5, 3, 2), (4, 68, -1.5, 4, 2), (-2, 73, -1.5, 3, 2), (7, 62, -1.5, 2, 3),
                                          (-5, 61, 21.5, 4, 2), (3, 66, 21.5, 3, 2))):                 # proud stones, the masonry's relief
        tw.box("stone", (x, y, z), (w, h, 1), tone=0.08 * ((k % 3) - 1))
    for sx in (-1, 1):
        for k, (y, z) in enumerate(((70, 4), (64, 13), (72, 16))):
            tw.box("stone", (sx * 10.5, y, z), (1, 2, 3), tone=0.07 * (k - 1))
        tw.box("moss", (sx * 10.2, 71, 8), (1, 5, 2))                                                 # moss drips down the wall
        tw.box("moss", (sx * 10.2, 68, 12), (1, 3, 1))
    tw.box("stone", (-7, 81, 0.5), (5, 4, 3))                                                        # merlons, one broken
    tw.box("stone", (2, 82, 0.5), (5, 6, 3))
    tw.box("stone", (8.5, 80.5, 0.5), (3, 3, 3), rotation=(0, 0, 18), pivot=(8.5, 79, 0.5))
    tw.box("stone", (-8.5, 77, 10), (3, 3, 6))
    tw.box("stone", (8.5, 77, 6), (3, 3, 6))
    for k in range(5):                                                                               # a ladder up the right side
        tw.box("wood", (-11, 60 + 3.2 * k, 12), (1, 1, 6))
    for z in (9, 15):
        tw.box("wood", (-11, 66, z), (1, 16, 1))
    top = M.bone("tower_top", "tower", (0, 79, 10))
    top.box("wood", (0, 79.5, 10), (18, 2, 17), paint={"up": [rivets(5, "wood", 0)]})
    top.box("iron", (-3, 82, 6), (7, 3, 7), paint={"side": [rivets(2)]})                             # the brazier
    top.box("iron", (-3, 80.5, 6), (3, 1, 3))
    top.box("fire", (-3, 85, 6), (5, 3, 5))
    top.box("fire", (-3, 87.5, 6), (3, 2, 3))
    top.box("fire", (-2.5, 89.5, 5.5), (1, 2, 1))
    top.box("wood", (6, 88, 14), (2, 16, 2))                                                         # banner pole
    top.box("iron", (6, 96.5, 14), (1, 1, 1))
    top.box("wood", (6, 94.5, 17.5), (1, 1, 6))                                                      # crossbar
    top.box("wood", (7, 81, 3), (2, 2, 2))
    banner = M.bone("banner", "tower_top", (6, 94, 17.5))
    banner.box("banner", (6, 89.5, 18), (1, 9, 6))
    banner.box("banner", (6, 84.5, 17), (1, 1, 4))
    for side, sx in (("right", -1), ("left", 1)):
        c1 = M.bone("chain_" + side, "tower", (sx * 14.5, 74, 10))
        for k in range(4):
            c1.box("chain", (sx * 14.5, 72 - 2 * k, 10), (1, 2, 1 + (k % 2)))
        c2 = M.bone("chain_%s_2" % side, "chain_" + side, (sx * 14.5, 66, 10))
        for k in range(3):
            c2.box("chain", (sx * 14.5, 64 - 2 * k, 10), (1, 2, 1 + (k % 2)))
        c2.box("iron", (sx * 14.5, 57.5, 10), (3, 3, 3))                                             # a broken shackle
    return M


# ================================================================ motion
class Params(T.Params):
    walk_period = 1.5
    walk_stride = 26.0
    walk_duty = 0.68
    walk_lift = 8.0
    run_period = 0.74
    run_stride = 28.0
    run_duty = 0.54
    run_lift = 11.0
    idle_period = 4.4
    bob = 1.25
    roll = 1.2


def chains_extra():
    """The tower rocks a little on its straps, its top more, the banner most; the hanging chains swing from the tower."""
    return [Q.Chain([Q.Seg("tower", 1.6, 0.32, "xz", push=0.0025, limit=5)], level=0),
            Q.Chain([Q.Seg("tower_top", 2.0, 0.28, "xz", push=0.003, limit=7)], level=1),
            Q.Chain([Q.Seg("chain_right", 1.3, 0.18, "xz", push=0.02, limit=45), Q.Seg("chain_right_2", 1.6, 0.16, "xz", push=0.02, limit=45)], level=1),
            Q.Chain([Q.Seg("chain_left", 1.3, 0.18, "xz", push=0.02, limit=45), Q.Seg("chain_left_2", 1.6, 0.16, "xz", push=0.02, limit=45)], level=1),
            Q.Chain([Q.Seg("banner", 1.1, 0.2, "xz", push=0.015, limit=40)], level=2)]


def build():
    M = build_model()
    rig = T.make_rig(M, chains_extra())
    P = Params()
    import behemoth_clips as C
    return M, C.all_clips(rig, P), META
