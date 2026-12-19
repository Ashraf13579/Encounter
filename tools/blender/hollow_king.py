"""The Hollow King (Aldric), Encounter 0.5's first flagship boss (D60, D61; model decisions D70 to D74 in docs/VERSION_0.5.md).

On the biped rig contract (rig_contract.BIPED), so the fight's bone parts and grips keep their names. Built for the boss JSON
"scale": 1.5, the template's scale: about 58 units to the crown's tallest spike -> about 5.4 blocks in game, 10.7 texels per block.

  python tools/blender/make_boss.py hollow_king                         (export, gates, silhouette and preview renders)
  python tools/blender/make_boss.py hollow_king --install runs/client --as encounter:hollow_king

Silhouette first (D61): very wide pauldrons with standing guards, a tall jagged crown (bent spikes, one broken), a tattered cape to
the ankles, a long greatsword held low and out so the blade shows from the front. Colours: tarnished dark steel, dull old gold,
deep purple cape; ghost-fire cyan (glowmask) ONLY in the visor slit, the cracks of the two chest plates and the heart.

Extra bones (allowed by the contract): crown (head), right_/left_pauldron (arms: breakable plates), right_/left_chest_plate (torso:
they swing open like doors in phase 3 and show the heart, `core`), right_/left_tasset (hips), cape > cape_mid > cape_low (the cape
trails behind every move through a damped spring, see cape()).

Clips: the standard set (idle, walk, hit, death, phase_enter), the three phase entries (phase_enter_duel, _court, _hollow), the
ability pairs cleave, lunge, slam, guard, summon, beam, teleport, kingsfall, and the chest-open variants for phase 3 (idle_hollow,
walk_hollow, hit_hollow, cleave_hollow, lunge_hollow, slam_hollow). Offsets are in the file's convention (encounter_kit docstring).
"""
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import encounter_kit as K  # noqa: E402
from encounter_kit import eo, lerp, ss, wave  # noqa: E402

META = {"body": "biped", "scale": 1.5, "id": "hollow_king",
        "glow_bones": ["head", "core", "right_chest_plate", "left_chest_plate"]}


# ================================================================ materials: hand-painted per face (palette index 0..4)
def blotch(w, h, rng, cell=3):
    """Low-frequency noise in -1..1 (tarnish, wear): big soft patches, so the texture stays calm far away (no shimmer)."""
    gh, gw = h // cell + 2, w // cell + 2
    g = rng.uniform(-1, 1, (gh, gw))
    y = np.arange(h)[:, None] / cell
    x = np.arange(w)[None, :] / cell
    y0, x0 = np.floor(y).astype(int), np.floor(x).astype(int)
    fy, fx = y - y0, x - x0
    a, b = g[y0, x0], g[y0, x0 + 1]
    c, d = g[y0 + 1, x0], g[y0 + 1, x0 + 1]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def grid(w, h):
    j = np.arange(h)[:, None] * np.ones((1, w))
    i = np.ones((h, 1)) * np.arange(w)[None, :]
    return i, j


def plate(w, h, face, rng):
    """Tarnished dark steel: lit top bevel, dark lower edge, soft tarnish patches, a few bright scratches."""
    i, j = grid(w, h)
    v = j / max(h - 1, 1)
    if face in K.SIDE:
        idx = 2.55 - 1.25 * v + 0.45 * blotch(w, h, rng) + 0.1 * rng.uniform(-1, 1, (h, w))
        if h >= 3:
            idx[0, :] = np.maximum(idx[0, :], 3.5)
            idx[h - 1, :] = np.minimum(idx[h - 1, :], 0.9)
        if w >= 4:
            idx[:, 0] += 0.35
            idx[:, w - 1] -= 0.35
        idx += (rng.uniform(0, 1, (h, w)) < 0.025) * 1.3      # scratches
        return idx
    if face == "up":
        return 3.05 + 0.35 * blotch(w, h, rng) + 0.1 * rng.uniform(-1, 1, (h, w))
    return 1.0 + 0.2 * blotch(w, h, rng)


def gilt(w, h, face, rng):
    """Dull old gold: worn (dark patches where the gilt rubbed off), a bright top edge."""
    i, j = grid(w, h)
    v = j / max(h - 1, 1)
    if face in K.SIDE:
        idx = 2.7 - 1.0 * v + 0.5 * blotch(w, h, rng, 2) + 0.12 * rng.uniform(-1, 1, (h, w))
        if h >= 2:
            idx[0, :] = np.maximum(idx[0, :], 3.6)
        if h >= 3:
            idx[h - 1, :] = np.minimum(idx[h - 1, :], 1.2)
        return idx
    return (3.2 if face == "up" else 1.3) + 0.3 * blotch(w, h, rng, 2)


def robe(w, h, face, rng):
    """Deep purple cloth: vertical folds, a darker frayed hem, faded patches."""
    i, j = grid(w, h)
    v = j / max(h - 1, 1)
    if face in K.SIDE:
        ph = rng.uniform(0, 6.3)
        folds = 0.55 * np.sin(i * 1.15 + ph) * (w >= 4)
        idx = 2.35 - 0.7 * v + folds + 0.3 * blotch(w, h, rng) + 0.1 * rng.uniform(-1, 1, (h, w))
        if h >= 3:
            idx[h - 1, :] = np.minimum(idx[h - 1, :], 0.7 + rng.uniform(0, 0.6, w))
        return idx
    return (2.4 if face == "up" else 1.0) + 0.2 * blotch(w, h, rng)


def pelt(w, h, face, rng):
    """Dark grey fur of the mantle: streaky, lighter tips."""
    i, j = grid(w, h)
    streak = np.sin(i * 2.1 + rng.uniform(0, 6)) * 0.4
    return 2.0 + streak + 0.45 * rng.uniform(-1, 1, (h, w)) - 0.5 * (j / max(h - 1, 1)) + (0.6 if face == "up" else 0)


def void(w, h, face, rng):
    """The inside of the hollow armour: near black with a faint cold sheen in the middle (lit by the heart, not glowing)."""
    i, j = grid(w, h)
    c = 1.0 - np.maximum(np.abs(i - (w - 1) / 2) / max(w / 2, 1), np.abs(j - (h - 1) / 2) / max(h / 2, 1))
    return 0.6 + 1.6 * c + 0.2 * rng.uniform(-1, 1, (h, w))


def wrap(w, h, face, rng):
    """Leather grip: diagonal wraps."""
    i, j = grid(w, h)
    return 1.8 + 1.0 * (((i + j) % 3) == 0) - 0.4 * (((i + j) % 3) == 2)


def blade(w, h, face, rng):
    """The greatsword: brighter, cleaner steel than the armour (the eye follows the blade), a dark fuller down the middle."""
    i, j = grid(w, h)
    if face in ("east", "west"):          # the flats of the blade (it lies in the y-z plane)
        mid = (h - 1) / 2
        idx = 3.0 + 0.25 * blotch(w, h, rng, 4)
        idx = np.where(np.abs(j - mid) < 0.6, 1.3, idx)          # fuller
        if h >= 3:
            idx[0, :] = 4.0
            idx[h - 1, :] = 3.6                                  # both edges honed bright
        return idx
    return 3.4 + 0.2 * rng.uniform(-1, 1, (h, w))


def flame(w, h, face, rng):
    """Ghost-fire: deep cyan at the edges, white-hot in the middle and low down. Glowing texels draw full-bright in game, so the
    shape has to be in the colours (a pale palette reads as one blank block, seen in the real client)."""
    i, j = grid(w, h)
    c = 1.0 - np.maximum(np.abs(i - (w - 1) / 2) / max(w / 2, 1), np.abs(j - (h - 1) * 0.6) / max(h / 2, 1))
    return 0.4 + 3.4 * np.clip(c, 0, 1) + 0.35 * rng.uniform(-1, 1, (h, w))


STYLES = {
    "steel": K.Style(["#15181c", "#2b3138", "#434b55", "#66717d", "#a2adb8"], "metal", painter=plate),
    "gold": K.Style(["#2a1c08", "#5e4416", "#93712c", "#c49a42", "#ecd07a"], "trim", painter=gilt),
    "cloth": K.Style(["#12071a", "#26102f", "#3e1a52", "#5b2a75", "#7f4a9c"], "cloth", painter=robe),
    "fur": K.Style(["#141414", "#262626", "#3a3a3a", "#525252", "#707070"], "dark", painter=pelt),
    "mail": K.Style(["#0c0d10", "#181a1e", "#25282d", "#34383e", "#474c53"], "dark"),
    "void": K.Style(["#050608", "#0a0e12", "#0f171c", "#16252b", "#1f363d"], "dark", painter=void),
    "grip": K.Style(["#120a06", "#24160c", "#3a2414", "#55361e", "#73502e"], "dark", painter=wrap),
    "blade": K.Style(["#1d2228", "#3d454e", "#66717c", "#98a3ad", "#d2dae0"], "metal", painter=blade),
    "gem": K.Style(["#16051a", "#3a0b3d", "#6a1a5e", "#9a3a7c", "#c97aa8"], "trim"),
    "soul": K.Style(["#06606e", "#10b6cf", "#2ee6ff", "#8ff5ff", "#e8ffff"], "glow", glow=1.0),
    "fire": K.Style(["#03424f", "#0a8ca6", "#22d4f0", "#8ff5ff", "#f4ffff"], "glow", glow=1.0, painter=flame),
}


# ================================================================ painted details (overlays: (i, j, style, palette index))
def visor(w, h):
    """The great helm's face: a T-shaped slit that burns with ghost-fire (the only glow on the head), a dark brow, breath holes.
    Symmetric, so the face orientation cannot mirror it."""
    o, row, c = [], 3, (w - 1) / 2
    for i in range(w):
        o.append((i, row - 1, "steel", 0))                         # the brow's shadow over the slit
    for i in range(1, w - 1):
        o.append((i, row, "soul", 3 if abs(i - c) > 1.5 else 4))
    for j in (row + 1, row + 2, row + 3):
        o.append((int(c), j, "soul", 3 if j < row + 3 else 2))     # the T's stem
    for i in range(1, w - 1):
        if i != int(c) and i % 2 == 1:
            o.append((i, h - 2, "steel", 0))                       # breath holes
    return o


def rivets(w, h):
    """Gold rivets in the corners of a big plate."""
    if w < 5 or h < 4:
        return []
    return [(1, 1, "gold", 4), (w - 2, 1, "gold", 4), (1, h - 2, "gold", 3), (w - 2, h - 2, "gold", 3)]


def rim(style, k, sides="tb"):
    """A trim line along the top (t), bottom (b), left (l) and/or right (r) edge of a face."""
    def f(w, h):
        o = []
        for i in range(w):
            if "t" in sides:
                o.append((i, 0, style, k))
            if "b" in sides:
                o.append((i, h - 1, style, k))
        for j in range(h):
            if "l" in sides:
                o.append((0, j, style, k))
            if "r" in sides:
                o.append((w - 1, j, style, k))
        return o
    return f


def cracks(seed, n=3):
    """Ghost-fire cracks across a chest plate: jagged lines from one inner edge, bright core, dark lips. The armour is breaking
    from the inside (the only glow on the body besides the visor and the heart)."""
    def f(w, h):
        rng = np.random.default_rng(seed)
        o, lit = [], set()
        for k in range(n):
            x, y = (w - 1, rng.integers(1, h - 1)) if k % 2 == 0 else (rng.integers(1, w - 1), h - 1)
            for _step in range(rng.integers(7, 11)):
                lit.add((int(x), int(y)))
                x += rng.choice([-1, -1, 0]) if k % 2 == 0 else rng.choice([-1, 0, 1])
                y += rng.choice([-1, 0, 1]) if k % 2 == 0 else -1
                if not (0 <= x < w and 0 <= y < h):
                    break
        for (x, y) in lit:
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                if (x + dx, y + dy) not in lit:
                    o.append((x + dx, y + dy, "steel", 0))
        for (x, y) in lit:
            o.append((x, y, "soul", 2 + int(rng.uniform() < 0.3)))
        return o
    return f


def engraving(w, h):
    """A thin gold line inset from the edge: the old royal finish on the breastplate and the greaves."""
    if w < 5 or h < 5:
        return []
    o = [(i, 1, "gold", 2) for i in range(1, w - 1)] + [(i, h - 2, "gold", 2) for i in range(1, w - 1)]
    return o + [(1, j, "gold", 2) for j in range(1, h - 1)] + [(w - 2, j, "gold", 2) for j in range(1, h - 1)]


def tatter(seed):
    """A torn hem: darker, uneven bottom rows."""
    def f(w, h):
        rng = np.random.default_rng(seed)
        o = []
        for i in range(w):
            for j in range(max(0, h - rng.integers(1, 4)), h):
                o.append((i, j, "cloth", int(rng.integers(0, 2))))
        return o
    return f


def heraldry(w, h):
    """A faded gold crown on the purple tabard."""
    c = (w - 1) / 2
    o = []
    for j in range(2, 4):
        for i in range(w):
            if abs(i - c) <= 1.6:
                o.append((i, j, "gold", 3))
    for i in (int(c - 1.5), int(round(c)), int(c + 1.5)):
        o.append((i, 1, "gold", 2))
    return o


# ================================================================ the model
def spike(bone, x, z, height, base_y, lean=(0, 0, 0), broken=False):
    """A crown spike: a 2-wide base, a 1-wide upper part and a tip, all turned together about its foot (bent spikes)."""
    piv = (x, base_y, z)
    lo = max(1, int(round(height * 0.55)))
    hi = max(1, height - lo)
    bone.box("gold", (x, base_y + lo / 2, z), (2, lo, 1), rotation=lean, pivot=piv)
    if broken:
        # snapped off: a short jagged stub leaning the other way
        bone.box("gold", (x + 0.5, base_y + lo + 0.5, z), (1, 1, 1), rotation=(lean[0], lean[1], lean[2] - 35), pivot=piv)
        return
    bone.box("gold", (x, base_y + lo + hi / 2, z), (1, hi, 1), rotation=lean, pivot=piv)


def build_model():
    M = K.Model(META["id"], STYLES, seed=23)
    M.bone("root", None, (0, 0, 0))

    # ---- hips: belt, skirt of plates, the tabard between the legs
    hips = M.bone("hips", "root", (0, 20, 0))
    hips.box("mail", (0, 21, 0), (14, 3, 9))
    hips.box("gold", (0, 21, -4.5), (4, 3, 1), paint={"north": [rim("gold", 4, "tb")]})          # buckle
    hips.box("steel", (0, 18.5, 0), (15, 2, 10))                                                  # fauld
    hips.box("cloth", (0, 12, -5), (6, 12, 1), paint={"north": [heraldry, tatter(5)]})          # tabard
    hips.box("cloth", (-1.5, 5, -5), (2, 2, 1), rotation=(0, 0, 9), pivot=(-1.5, 6, -5))          # its torn end
    hips.box("cloth", (1.5, 4.5, -5), (2, 3, 1), rotation=(0, 0, -6), pivot=(1.5, 6, -5))
    hips.box("steel", (0, 15.5, 4.5), (12, 5, 1), rotation=(14, 0, 0), pivot=(0, 18, 4.5))       # rear fauld
    for k in range(3):
        hips.box("gold", (5.5 + 0.8 * k, 18.5 - 1.6 * k, -5.2), (1, 2, 1), rotation=(0, 0, 25 * (-1) ** k), pivot=(5.5 + 0.8 * k, 18.5 - 1.6 * k, -5.2))

    tas = M.bone("right_tasset", "hips", (-6.5, 19, -1))
    tas.box("steel", (-7.5, 15.5, -1), (2, 6, 8), rotation=(0, 0, -10), pivot=(-6.5, 19, -1), paint={"side": [rivets]})
    tas.box("steel", (-8, 11.5, -1), (2, 3, 7), rotation=(0, 0, -16), pivot=(-6.5, 19, -1))
    tas.box("gold", (-8.5, 9.5, -1), (1, 1, 7), rotation=(0, 0, -16), pivot=(-6.5, 19, -1))

    # ---- legs
    leg = M.bone("right_leg", "hips", (-4, 19, 0))
    leg.box("steel", (-4, 15, 0), (6, 8, 6), paint={"north": [engraving]})                     # cuisse
    leg.box("gold", (-4, 11, -3.5), (4, 3, 2))                                                   # poleyn
    leg.box("steel", (-6.5, 11, -2.5), (1, 3, 3), rotation=(0, -25, 0), pivot=(-6, 11, -3))     # its fan wing
    shin = M.bone("right_shin", "right_leg", (-4, 11, 0))
    shin.box("steel", (-4, 6.5, 0), (6, 9, 6), tone=-0.15, paint={"north": [engraving]})        # greave
    shin.box("steel", (-4, 7, -3.5), (2, 7, 1), tone=0.2)                                        # shin ridge
    shin.box("steel", (-4, 1.5, -1), (7, 3, 8), tone=-0.3)                                       # sabaton
    shin.box("steel", (-4, 1, -5.5), (5, 2, 1), tone=-0.2)                                       # toe lames
    shin.box("steel", (-4, 1, -6.5), (3, 2, 1), tone=-0.1)
    shin.box("gold", (-4, 3, -4.5), (5, 1, 1))                                                   # instep strap

    # ---- torso: waist, back plate, the hollow inside, the plackart; the chest plates are their own bones
    torso = M.bone("torso", "hips", (0, 22, 0))
    torso.box("mail", (0, 24, 0), (12, 4, 8))                                                    # waist
    torso.box("steel", (0, 31.5, 2.5), (16, 11, 5), face_style={"north": "void"})               # back plate (its front is the cavity)
    torso.box("steel", (-7.5, 31.5, -3), (1, 11, 6), tone=-0.1)                                  # side walls the doors hinge on
    torso.box("steel", (7.5, 31.5, -3), (1, 11, 6), tone=-0.1)
    torso.box("steel", (0, 27.5, -4.5), (14, 3, 3), paint={"north": [rim("gold", 3, "b")]})    # plackart
    torso.box("void", (0, 27.5, -1.5), (12, 3, 3))                                               # the cavity floor
    torso.box("void", (0, 37, -3), (14, 1, 6))                                                   # and roof
    torso.box("mail", (0, 38.5, 0), (10, 3, 8))                                                  # gorget
    torso.box("gold", (0, 37.5, -5), (14, 1, 2))                                                 # collar trim
    torso.box("fur", (0, 38.5, 4), (20, 3, 4))                                                   # mantle across the back
    torso.box("fur", (-8.5, 38, 1), (4, 2, 6), rotation=(0, 0, -12), pivot=(-6.5, 38, 1))
    torso.box("fur", (8.5, 38, 1), (4, 2, 6), rotation=(0, 0, 12), pivot=(6.5, 38, 1))

    chest = M.bone("right_chest_plate", "torso", (-7, 33, -6))                                  # hinged at the outer edge
    chest.box("steel", (-3.5, 33, -4.5), (7, 8, 3), face_style={"south": "void"},
              paint={"north": [cracks(41, 4)], "south": [cracks(43, 2)]})
    chest.box("steel", (-3.5, 36.5, -5.5), (7, 2, 2), rotation=(38, 0, 0), pivot=(-3.5, 37, -5), tone=0.25)   # rounded top
    chest.box("gold", (-3.5, 29.5, -6), (7, 1, 1))                                               # lower rim
    chest.box("steel", (-0.5, 33, -6.4), (1, 8, 1), tone=0.35)                                   # half of the centre ridge
    chest.box("steel", (-5.5, 34.5, -6.2), (3, 3, 1), rotation=(0, 0, 45), pivot=(-5.5, 34.5, -6.2), tone=-0.1)   # a dent

    core = M.bone("core", "torso", (0, 32, -1.5))                                                # the heart
    core.box("fire", (0, 32, -1.5), (4, 5, 3))
    core.box("fire", (-2.5, 33, -1.5), (1, 3, 2))                                               # lobes: a heart, not a block
    core.box("fire", (2.5, 33, -1.5), (1, 3, 2))
    core.box("fire", (0, 29, -1.5), (2, 1, 2))                                                  # its point
    core.box("fire", (-1.2, 35, -1.5), (2, 1, 2))
    core.box("fire", (1.2, 35, -1.5), (2, 1, 2))
    core.box("fire", (-0.8, 36.5, -1.5), (1, 2, 1), rotation=(0, 0, 18), pivot=(-0.8, 35.5, -1.5))   # licks of flame
    core.box("fire", (0.9, 36.2, -1.5), (1, 1, 1), rotation=(0, 0, -25), pivot=(0.9, 35.5, -1.5))

    # ---- cape: three bones so it can trail and fold (cape -> cape_mid -> cape_low), torn into strips at the hem
    cape = M.bone("cape", "torso", (0, 38, 5.5))
    cape.box("cloth", (0, 31.5, 5.5), (20, 13, 1), paint={"south": [rim("gold", 2, "t")]})
    mid = M.bone("cape_mid", "cape", (0, 25, 5.5))
    x = -11
    for k, (wd, dz, ry) in enumerate(((5, 0.0, 6), (4, 0.6, -5), (5, 0.1, 4), (4, 0.6, -6), (4, 0.0, 5))):
        mid.box("cloth", (x + wd / 2, 18.5, 5.5 + dz), (wd, 13, 1), rotation=(0, ry, 0), pivot=(x + wd / 2, 18.5, 5.5 + dz))
        x += wd
    low = M.bone("cape_low", "cape_mid", (0, 12, 5.5))
    x = -11
    for k, (wd, dz, ry) in enumerate(((5, 0.0, 6), (4, 0.6, -5), (5, 0.1, 4), (4, 0.6, -6), (4, 0.0, 5))):
        low.box("cloth", (x + wd / 2, 9, 5.5 + dz), (wd, 6, 1), rotation=(0, ry, 0), pivot=(x + wd / 2, 9, 5.5 + dz))
        x += wd
    x = -11
    for k, (wd, ln, rz) in enumerate(((3, 4, 4), (2, 2, -3), (3, 5, 2), (2, 3, -5), (3, 4, 3), (2, 2, -2), (3, 5, -4), (4, 3, 2))):
        cx = x + wd / 2
        low.box("cloth", (cx, 6 - ln / 2, 5.5), (wd, ln, 1), rotation=(0, 0, rz), pivot=(cx, 6, 5.5),
                paint={"*": [tatter(100 + k)]})
        x += wd

    # ---- head: great helm and the crown
    head = M.bone("head", "torso", (0, 39, 0))
    head.box("steel", (0, 44, -0.5), (9, 10, 9), paint={"north": [visor]})
    head.box("steel", (0, 41.5, -5.5), (1, 3, 1), tone=0.3)                                      # face ridge, below the slit
    head.box("steel", (0, 46.6, -5.6), (9, 1, 1), tone=0.35)                                     # brow over the slit
    head.box("steel", (0, 47.8, -5.3), (7, 1, 1), rotation=(30, 0, 0), pivot=(0, 47.5, -5), tone=0.1)
    head.box("steel", (0, 40, -5.3), (5, 2, 1), rotation=(-20, 0, 0), pivot=(0, 41, -5), tone=-0.2)      # chin
    head.box("steel", (-4.5, 41.5, -3.5), (1, 5, 4), rotation=(0, 18, 0), pivot=(-4.5, 41.5, -1.5))   # cheek guards
    head.box("steel", (4.5, 41.5, -3.5), (1, 5, 4), rotation=(0, -18, 0), pivot=(4.5, 41.5, -1.5))
    head.box("mail", (0, 40, 0.5), (10, 2, 9))                                                    # aventail
    crown = M.bone("crown", "head", (0, 49, 0))
    crown.box("gold", (0, 49.5, -0.5), (11, 3, 11), paint={"side": [rim("gold", 4, "t")]})
    crown.box("gem", (0, 49.5, -6.2), (2, 2, 1))
    crown.box("gem", (-6.2, 49.5, -0.5), (1, 2, 2))
    crown.box("gem", (6.2, 49.5, -0.5), (1, 2, 2))
    crown.box("gem", (0, 49.5, 5.2), (2, 2, 1))
    crown.box("gold", (0, 51.3, -0.5), (9, 1, 9))                                                 # inner cap under the spikes
    spike(crown, 0, -5.5, 9, 51, (-6, 0, 0))                     # the tall front spike, leaning forward a little
    spike(crown, -3.5, -5.5, 7, 51, (-4, 0, 12))                 # bent outward
    spike(crown, 3.5, -5.5, 4, 51, (-4, 0, -12), broken=True)    # the broken one
    spike(crown, -5.5, -2, 6, 51, (0, 0, 22))
    spike(crown, 5.5, -2, 6, 51, (0, 0, -18))
    spike(crown, -5.5, 2.5, 5, 51, (8, 0, 18))
    spike(crown, 5.5, 2.5, 5, 51, (8, 0, -24))
    spike(crown, 0, 4.5, 6, 51, (10, 0, 0))

    # ---- arms (right, then mirrored)
    arm = M.bone("right_arm", "torso", (-10, 36, 0))
    arm.box("steel", (-11.5, 31.5, 0), (5, 7, 5))                                               # rerebrace
    pau = M.bone("right_pauldron", "right_arm", (-11, 37, 0))
    dome_piv = (-14, 36.5, 0)
    pau.box("steel", (-14, 36.5, 0), (10, 5, 12), rotation=(0, 0, -14), pivot=dome_piv, paint={"side": [rivets]})
    pau.box("gold", (-14, 36.5, -6.5), (10, 1, 1), rotation=(0, 0, -14), pivot=dome_piv)
    pau.box("gold", (-14, 36.5, 6.5), (10, 1, 1), rotation=(0, 0, -14), pivot=dome_piv)
    pau.box("steel", (-13, 39.2, 0), (7, 1, 10), rotation=(0, 0, -14), pivot=dome_piv, tone=0.3)                # the dome's crown
    pau.box("steel", (-15, 33.8, 0), (10, 3, 11), rotation=(0, 0, -18), pivot=(-10, 35, 0), tone=-0.15)       # lames, nested
    pau.box("steel", (-15.5, 31.3, 0), (8, 3, 10), rotation=(0, 0, -22), pivot=(-11, 33, 0), tone=-0.3)
    pau.box("gold", (-19.5, 35, 0), (1, 5, 13), rotation=(0, 0, 20), pivot=(-19, 37, 0))       # the flared outer rim
    pau.box("steel", (-9.5, 41, 0), (1, 5, 10), rotation=(0, 0, 12), pivot=(-9.5, 38.5, 0))     # standing guard by the neck
    pau.box("gold", (-10.3, 44, 0), (1, 1, 10), rotation=(0, 0, 12), pivot=(-9.5, 38.5, 0))
    fore = M.bone("right_forearm", "right_arm", (-11.5, 27, 0))
    fore.box("steel", (-11.5, 23, 0), (5, 8, 5), tone=-0.1, paint={"side": [rim("gold", 2, "b")]})   # vambrace
    fore.box("gold", (-11.5, 27, 2.5), (4, 4, 2))                                                # couter
    fore.box("steel", (-13.5, 27, 2.5), (1, 4, 3), rotation=(0, 20, 0), pivot=(-13, 27, 2))     # its wing
    hand = M.bone("right_hand", "right_forearm", (-11.5, 19, 0))
    hand.box("steel", (-11.5, 19.5, 0), (6, 3, 6), tone=0.1)                                     # flared cuff
    hand.box("steel", (-11.5, 16, -0.5), (5, 4, 5), tone=-0.25)                                  # fist
    hand.box("gold", (-11.5, 15.5, -3.5), (5, 2, 1))                                             # knuckle plate
    hand.box("steel", (-9, 16.5, -2), (1, 2, 2), rotation=(0, 0, -15), pivot=(-9, 17.5, -2), tone=-0.1)    # thumb

    M.mirror("right_")
    # the mirrored plate would copy the right plate's cracks and the two would read as a face: its own, different cracks
    lp = M.bones["left_chest_plate"].cubes[0]
    lp.paint = {"north": [cracks(77, 3)], "south": [cracks(79, 2)]}

    # ---- the greatsword on right_item: it lies along -z from the fist, its flat in the y-z plane
    sw = M.bone("right_item", "right_hand", (-11.5, 16, -0.5))
    X = -11.5
    sw.box("grip", (X, 16, 1.5), (2, 2, 9))                                                       # two-handed grip
    sw.box("gold", (X, 16, 7), (3, 3, 2))                                                         # pommel
    sw.box("gem", (X, 16, 8.5), (1, 1, 1))
    sw.box("gold", (X, 16, -3.5), (2, 3, 2))                                                      # guard block
    sw.box("gold", (X, 20, -3.5), (2, 5, 1), rotation=(-22, 0, 0), pivot=(X, 17.5, -3.5))       # quillons, swept toward the blade
    sw.box("gold", (X, 12, -3.5), (2, 5, 1), rotation=(22, 0, 0), pivot=(X, 14.5, -3.5))
    sw.box("blade", (X, 16, -6), (1, 3, 2))                                                       # ricasso
    sw.box("blade", (X, 16, -17), (1, 4, 20))                                                     # blade
    sw.box("blade", (X, 16, -28.5), (1, 3, 3))
    sw.box("blade", (X, 16, -31), (1, 2, 2))
    sw.box("blade", (X, 16, -32.5), (1, 1, 1))                                                    # point
    return M


# ================================================================ poses
# A pose is {bone: (rx, ry, rz, px, py, pz)}: offsets from the rest pose in the file's convention. Checked with the kit's FK:
# on the sword (right_item) +x lowers the point and +y swings it to his right; torso +x leans forward, +y turns him to his right;
# right_chest_plate +y swings the door open (outward and forward); cape +x swings its hem back.
# The key poses below were solved with tools/blender/pose_solver.py (hand and sword-point targets, see KEY_TARGETS) and pasted.
# ---- what the key poses must do: (body, sword hand at, sword point at, roll of the blade, two-handed, left hand at)
# Points in model units, file coordinates (front is -z, his right is -x). The sword is 38 units: grip to point 32.5.
ITEM_GRIP, ITEM_POINT, ITEM_LEFT_GRIP, LEFT_HAND = (-11.5, 16, -0.5), (-11.5, 16, -33), (-11.5, 16, 4.5), (11.5, 16, -0.5)
L = dict
KEY_TARGETS = {
 "BASE": (L(torso=(4,10,0), head=(-4,-8,0), right_leg=(-6,0,5), right_shin=(8,0,0), left_leg=(6,0,-5), left_shin=(4,0,0), left_arm=(-8,0,-8), left_forearm=(-25,0,0)), (-17,21,-8), (-26,3,-34), 0, False, None),
 "CLEAVE_WIND": (L(hips=(0,18,0), torso=(4,28,0), head=(0,-30,0), right_leg=(8,0,6), right_shin=(18,0,0), left_leg=(-14,0,-4), left_shin=(14,0,0)), (-18,38,8), (-36,50,32), 0, True, None),
 "CLEAVE_MID": (L(torso=(14,-5,0), head=(-10,5,0), right_leg=(6,0,4), right_shin=(10,0,0), left_leg=(-24,0,-4), left_shin=(24,0,0)), (-6,26,-16), (-12,22,-48), 0, True, None),
 "CLEAVE_END": (L(hips=(0,-20,0), torso=(14,-30,0), head=(-8,35,0), right_leg=(10,0,4), right_shin=(8,0,0), left_leg=(-20,0,-4), left_shin=(20,0,0)), (12,24,-10), (40,18,4), 0, True, None),
 "LUNGE_WIND": (L(hips=(0,25,0), torso=(8,20,0), head=(0,-35,0), right_leg=(14,0,4), right_shin=(20,0,0), left_leg=(-30,0,-4), left_shin=(34,0,0), left_arm=(-75,0,-10), left_forearm=(-10,0,0)), (-14,26,10), (-10,28,-22), 0, False, None),
 "LUNGE_HIT": (L(hips=(0,-10,0), torso=(22,-8,0), head=(-18,6,0), right_leg=(40,0,4), right_shin=(12,0,0), left_leg=(-60,0,-4), left_shin=(64,0,0), left_arm=(35,0,-25), left_forearm=(-20,0,0)), (-8,26,-22), (-6,24,-55), 0, False, None),
 "SLAM_WIND": (L(torso=(-14,0,0), head=(-12,0,0), right_leg=(-4,0,4), right_shin=(14,0,0), left_leg=(-14,0,-4), left_shin=(18,0,0)), (-4,56,6), (-4,40,34), 0, True, None),
 "SLAM_HIT": (L(torso=(32,0,0), head=(-10,0,0), right_leg=(22,0,4), right_shin=(20,0,0), left_leg=(-40,0,-4), left_shin=(46,0,0)), (-4,16,-20), (-4,-1,-47), 0, True, None),
 "GUARD": (L(torso=(10,0,0), head=(-8,0,0), right_leg=(10,0,6), right_shin=(20,0,0), left_leg=(-16,0,-6), left_shin=(22,0,0)), (-3,26,-14), (-3,58,-18), 90, False, (2,44,-13)),
 "SKY": (L(torso=(-12,8,0), head=(-25,0,0), right_leg=(-4,0,5), right_shin=(6,0,0), left_leg=(4,0,-5), left_shin=(4,0,0), left_arm=(-30,0,-75), left_forearm=(-10,0,0)), (-16,58,-4), (-18,90,-10), 90, False, None),
 "PLANT": (L(torso=(28,0,0), head=(10,0,0), right_leg=(10,0,4), right_shin=(85,0,0), left_leg=(-85,0,-4), left_shin=(85,0,0)), (-4,24,-16), (-4,-5,-20), 90, True, None),
 "CROUCH": (L(torso=(34,0,0), head=(14,0,0), right_leg=(-40,0,6), right_shin=(70,0,0), left_leg=(-30,0,-6), left_shin=(60,0,0), left_arm=(-70,0,30), left_forearm=(-70,0,0)), (-13,20,-4), (-18,6,26), 0, False, None),
 "BEAM_AIM": (L(hips=(0,20,0), torso=(2,10,0), head=(0,-25,0), right_leg=(10,0,6), right_shin=(14,0,0), left_leg=(-20,0,-6), left_shin=(18,0,0)), (-4,32,-14), (-2,33,-47), 0, True, None),
 "BEAM_FIRE": (L(hips=(0,20,0), torso=(-6,10,0), head=(-6,-25,0), right_leg=(10,0,6), right_shin=(14,0,0), left_leg=(-20,0,-6), left_shin=(18,0,0)), (-4,36,-11), (-2,44,-43), 0, True, None),
 "KF_WIND": (L(torso=(-24,0,0), head=(-20,0,0), right_leg=(-6,0,5), right_shin=(10,0,0), left_leg=(-10,0,-5), left_shin=(14,0,0)), (-3,60,8), (-3,54,40), 0, True, None),
 "KF_HIT": (L(torso=(45,0,0), head=(-15,0,0), right_leg=(-55,0,8), right_shin=(85,0,0), left_leg=(-60,0,-8), left_shin=(85,0,0)), (-3,12,-20), (-3,-2,-51), 0, True, None),
 "SALUTE": (L(head=(6,0,0), right_leg=(-3,0,3), left_leg=(3,0,-3), left_arm=(0,0,-5), left_forearm=(-10,0,0)), (-3,36,-13), (-3,68,-16), 90, False, None),
 "HUNCH": (L(torso=(30,0,8), head=(20,0,0), right_leg=(-20,0,6), right_shin=(30,0,0), left_leg=(-10,0,-6), left_shin=(25,0,0)), (-14,16,-8), (-21,0,-36), 0, False, (4,32,-8)),
 "ROAR": (L(torso=(-26,0,0), head=(-28,0,0), right_leg=(-6,0,8), right_shin=(8,0,0), left_leg=(6,0,-8), left_shin=(6,0,0), left_arm=(-10,0,-80), left_forearm=(-10,0,0)), (-30,42,-2), (-52,66,-6), 90, False, None),
 "KNEEL": (L(torso=(18,0,0), head=(30,0,0), right_leg=(10,0,4), right_shin=(85,0,0), left_leg=(-85,0,-4), left_shin=(85,0,0)), (-1,26,-12), (-1,-6,-15), 90, True, None),
 "SLUMP": (L(torso=(42,0,10), head=(40,0,0), right_leg=(10,0,4), right_shin=(85,0,0), left_leg=(-85,0,-4), left_shin=(85,0,0), left_arm=(-20,0,-10), left_forearm=(-20,0,0)), (-14,4,-10), (-20,1,-42), 0, False, None),
}

KEY = {  # solved by: python tools/blender/pose_solver.py hollow_king (from KEY_TARGETS above)
    "BASE": {"torso": (4, 10, 0), "head": (-4, -8, 0), "right_leg": (-6, 0, 5), "right_shin": (8, 0, 0), "left_leg": (6, 0, -5), "left_shin": (4, 0, 0), "left_arm": (-8, 0, -8), "left_forearm": (-25, 0, 0), "hips": (0, 0, 0, 0, 1.06, 0), "right_arm": (-33, 4, 11), "right_forearm": (0, 0, 0), "right_hand": (3, 0, 0), "right_item": (59, -3, 0)},
    "CLEAVE_WIND": {"hips": (0, 18, 0, 0, 1.92, 0), "torso": (4, 28, 0), "head": (0, -30, 0), "right_leg": (8, 0, 6), "right_shin": (18, 0, 0), "left_leg": (-14, 0, -4), "left_shin": (14, 0, 0), "right_arm": (-30, 40, -8), "right_forearm": (-116, 0, 0), "right_hand": (4, 0, 0), "right_item": (40, 92, 0), "left_arm": (-84, 75, 2), "left_forearm": (0, 0, 0)},
    "CLEAVE_MID": {"torso": (14, -5, 0), "head": (-10, 5, 0), "right_leg": (6, 0, 4), "right_shin": (10, 0, 0), "left_leg": (-24, 0, -4), "left_shin": (24, 0, 0), "hips": (0, 0, 0, 0, 1.51, 0), "right_arm": (-23, -6, -17), "right_forearm": (-64, 0, 0), "right_hand": (5, 0, 0), "right_item": (62, 43, 0), "left_arm": (-30, 33, 45), "left_forearm": (0, 0, 0)},
    "CLEAVE_END": {"hips": (0, -20, 0, 0, 1.56, 0), "torso": (14, -30, 0), "head": (-8, 35, 0), "right_leg": (10, 0, 4), "right_shin": (8, 0, 0), "left_leg": (-20, 0, -4), "left_shin": (20, 0, 0), "right_arm": (-57, -36, -5), "right_forearm": (0, 0, 0), "right_hand": (5, 0, 0), "right_item": (52, -49, 0), "left_arm": (-41, 37, 32), "left_forearm": (0, 0, 0)},
    "LUNGE_WIND": {"hips": (0, 25, 0, 0, 1.85, 0), "torso": (8, 20, 0), "head": (0, -35, 0), "right_leg": (14, 0, 4), "right_shin": (20, 0, 0), "left_leg": (-30, 0, -4), "left_shin": (34, 0, 0), "left_arm": (-75, 0, -10), "left_forearm": (-10, 0, 0), "right_arm": (44, -4, 25), "right_forearm": (-92, 0, 0), "right_hand": (1, 0, 0), "right_item": (9, -37, 0)},
    "LUNGE_HIT": {"hips": (0, -10, 0, 0, -0.52, 0), "torso": (22, -8, 0), "head": (-18, 6, 0), "right_leg": (40, 0, 4), "right_shin": (12, 0, 0), "left_leg": (-60, 0, -4), "left_shin": (64, 0, 0), "left_arm": (35, 0, -25), "left_forearm": (-20, 0, 0), "right_arm": (-43, 12, -5), "right_forearm": (-66, 0, 0), "right_hand": (5, 0, 0), "right_item": (84, 10, 0)},
    "SLAM_WIND": {"torso": (-14, 0, 0), "head": (-12, 0, 0), "right_leg": (-4, 0, 4), "right_shin": (14, 0, 0), "left_leg": (-14, 0, -4), "left_shin": (18, 0, 0), "hips": (0, 0, 0, 0, 1.08, 0), "right_arm": (-162, 0, 21), "right_forearm": (-17, 0, 0), "right_hand": (0, 0, 0), "right_item": (-14, -6, 0), "left_arm": (-163, 11, -37), "left_forearm": (0, 0, 0)},
    "SLAM_HIT": {"torso": (32, 0, 0), "head": (-10, 0, 0), "right_leg": (22, 0, 4), "right_shin": (20, 0, 0), "left_leg": (-40, 0, -4), "left_shin": (46, 0, 0), "hips": (0, 0, 0, 0, 1.33, 0), "right_arm": (-64, -14, -13), "right_forearm": (0, 0, 0), "right_hand": (6, 0, 0), "right_item": (59, 24, 0), "left_arm": (-50, 44, 25), "left_forearm": (0, 0, 0)},
    "GUARD": {"torso": (10, 0, 0), "head": (-8, 0, 0), "right_leg": (10, 0, 6), "right_shin": (20, 0, 0), "left_leg": (-16, 0, -6), "left_shin": (22, 0, 0), "hips": (0, 0, 0, 0, 1.95, 0), "right_arm": (-22, -24, -14), "right_forearm": (-51, 0, 0), "right_hand": (-1, 0, 0), "right_item": (-14, 13, 90), "left_arm": (-89, 28, -27), "left_forearm": (-84, 0, 0)},
    "SKY": {"torso": (-12, 8, 0), "head": (-25, 0, 0), "right_leg": (-4, 0, 5), "right_shin": (6, 0, 0), "left_leg": (4, 0, -5), "left_shin": (4, 0, 0), "left_arm": (-30, 0, -75), "left_forearm": (-10, 0, 0), "hips": (0, 0, 0, 0, 0.9, 0), "right_arm": (-145, 8, -3), "right_forearm": (0, 0, 0), "right_hand": (6, 0, 0), "right_item": (-3, -73, 90)},
    "PLANT": {"torso": (28, 0, 0), "head": (10, 0, 0), "right_leg": (10, 0, 4), "right_shin": (85, 0, 0), "left_leg": (-85, 0, -4), "left_shin": (85, 0, 0), "hips": (0, 0, 0, 0, -4.86, 0), "right_arm": (-36, -36, 6), "right_forearm": (-105, 0, 0), "right_hand": (-9, 0, 0), "right_item": (16, 153, 90), "left_arm": (-113, 40, -52), "left_forearm": (-63, 0, 0)},
    "CROUCH": {"torso": (34, 0, 0), "head": (14, 0, 0), "right_leg": (-40, 0, 6), "right_shin": (70, 0, 0), "left_leg": (-30, 0, -6), "left_shin": (60, 0, 0), "left_arm": (-70, 0, 30), "left_forearm": (-70, 0, 0), "hips": (0, 0, 0, 0, 1, 0), "right_arm": (18, 32, -8), "right_forearm": (-74, 0, 0), "right_hand": (0, 0, 0), "right_item": (12, 148, 0)},
    "BEAM_AIM": {"hips": (0, 20, 0, 0, 1.82, 0), "torso": (2, 10, 0), "head": (0, -25, 0), "right_leg": (10, 0, 6), "right_shin": (14, 0, 0), "left_leg": (-20, 0, -6), "left_shin": (18, 0, 0), "right_arm": (-58, -40, -25), "right_forearm": (0, 0, 0), "right_hand": (4, 0, 0), "right_item": (62, 15, 0), "left_arm": (-5, 39, 23), "left_forearm": (-82, 0, 0)},
    "BEAM_FIRE": {"hips": (0, 20, 0, 0, 1.82, 0), "torso": (-6, 10, 0), "head": (-6, -25, 0), "right_leg": (10, 0, 6), "right_shin": (14, 0, 0), "left_leg": (-20, 0, -6), "left_shin": (18, 0, 0), "right_arm": (-34, -39, -28), "right_forearm": (-47, 0, 0), "right_hand": (7, 0, 0), "right_item": (79, 25, 0), "left_arm": (-9, 47, 21), "left_forearm": (-83, 0, 0)},
    "KF_WIND": {"torso": (-24, 0, 0), "head": (-20, 0, 0), "right_leg": (-6, 0, 5), "right_shin": (10, 0, 0), "left_leg": (-10, 0, -5), "left_shin": (14, 0, 0), "hips": (0, 0, 0, 0, 0.51, 0), "right_arm": (-161, -5, 19), "right_forearm": (0, 0, 0), "right_hand": (3, 0, 0), "right_item": (1, 0, 0), "left_arm": (-152, 19, -37), "left_forearm": (0, 0, 0)},
    "KF_HIT": {"torso": (45, 0, 0), "head": (-15, 0, 0), "right_leg": (-55, 0, 8), "right_shin": (85, 0, 0), "left_leg": (-60, 0, -8), "left_shin": (85, 0, 0), "hips": (0, 0, 0, 0, -1.35, 0), "right_arm": (-73, -19, -11), "right_forearm": (0, 0, 0), "right_hand": (5, 0, 0), "right_item": (49, 20, 0), "left_arm": (-60, 45, 17), "left_forearm": (0, 0, 0)},
    "SALUTE": {"head": (6, 0, 0), "right_leg": (-3, 0, 3), "left_leg": (3, 0, -3), "left_arm": (0, 0, -5), "left_forearm": (-10, 0, 0), "hips": (0, 0, 0, 0, 0.39, 0), "right_arm": (-38, -33, -3), "right_forearm": (-83, 0, 0), "right_hand": (2, 0, 0), "right_item": (0, -35, 90)},
    "HUNCH": {"torso": (30, 0, 8), "head": (20, 0, 0), "right_leg": (-20, 0, 6), "right_shin": (30, 0, 0), "left_leg": (-10, 0, -6), "left_shin": (25, 0, 0), "hips": (0, 0, 0, 0, 1.36, 0), "right_arm": (-33, 3, 2), "right_forearm": (0, 0, 0), "right_hand": (3, 0, 0), "right_item": (34, 7, 0), "left_arm": (16, 73, 10), "left_forearm": (-132, 0, 0)},
    "ROAR": {"torso": (-26, 0, 0), "head": (-28, 0, 0), "right_leg": (-6, 0, 8), "right_shin": (8, 0, 0), "left_leg": (6, 0, -8), "left_shin": (6, 0, 0), "left_arm": (-10, 0, -80), "left_forearm": (-10, 0, 0), "hips": (0, 0, 0, 0, 1.18, 0), "right_arm": (-89, 58, 8), "right_forearm": (0, 0, 0), "right_hand": (5, 0, 0), "right_item": (3, -57, 90)},
    "KNEEL": {"torso": (18, 0, 0), "head": (30, 0, 0), "right_leg": (10, 0, 4), "right_shin": (85, 0, 0), "left_leg": (-85, 0, -4), "left_shin": (85, 0, 0), "hips": (0, 0, 0, 0, -4.86, 0), "right_arm": (12, -29, -58), "right_forearm": (-101, 0, 0), "right_hand": (0, 0, 0), "right_item": (119, -3, 90), "left_arm": (-56, 61, -12), "left_forearm": (-96, 0, 0)},
    "SLUMP": {"torso": (42, 0, 10), "head": (40, 0, 0), "right_leg": (10, 0, 4), "right_shin": (85, 0, 0), "left_leg": (-85, 0, -4), "left_shin": (85, 0, 0), "left_arm": (-20, 0, -10), "left_forearm": (-20, 0, 0), "hips": (0, 0, 0, 0, -4.86, 0), "right_arm": (-45, 1, -2), "right_forearm": (0, 0, 0), "right_hand": (4, 0, 0), "right_item": (15, 8, 0)},
}

BODY = ("hips", "torso", "head", "right_arm", "right_forearm", "right_hand", "right_item", "left_arm", "left_forearm",
        "left_hand", "right_leg", "right_shin", "left_leg", "left_shin")


def V(d):
    return {b: tuple(list(v) + [0, 0, 0])[:6] if len(v) < 6 else tuple(v) for b, v in d.items()}


def mixp(a, b, x):
    out = {}
    for bone in set(a) | set(b):
        va, vb = a.get(bone, (0,) * 6), b.get(bone, (0,) * 6)
        out[bone] = tuple(va[k] + (vb[k] - va[k]) * x for k in range(6))
    return out


def addp(a, b, s=1.0):
    out = dict(a)
    for bone, v in b.items():
        va = out.get(bone, (0,) * 6)
        v = tuple(list(v) + [0] * 6)[:6]
        out[bone] = tuple(va[k] + s * v[k] for k in range(6))
    return out


EASE = {"io": lambda u: u * u * (3 - 2 * u), "in": lambda u: u ** 2.2, "out": lambda u: 1 - (1 - u) ** 2.4,
        "lin": lambda u: u, "snap": lambda u: 1 - (1 - u) ** 4}


def track(keys):
    """keys: [(time, pose, ease of the segment that ends here)]. Catmull-Rom through the key poses on the eased segment time: a
    pass-through key keeps its speed (the swing flows), "io" keys stop (holds), "in" accelerates into a strike, "out" brakes."""
    ts = [k[0] for k in keys]
    ps = [k[1] for k in keys]
    bones = sorted({b for p in ps for b in p})

    def f(t):
        if t <= ts[0]:
            return dict(ps[0])
        if t >= ts[-1]:
            return dict(ps[-1])
        n = max(i for i in range(len(ts) - 1) if ts[i] <= t)
        u = EASE[keys[n + 1][2]]((t - ts[n]) / (ts[n + 1] - ts[n]))
        p0, p1, p2, p3 = ps[max(n - 1, 0)], ps[n], ps[n + 1], ps[min(n + 2, len(ps) - 1)]
        # a stopping key ("io" into it, or the next segment starting from rest) gets zero tangent: no overshoot at holds
        stop1 = keys[n][2] == "io" or n == 0
        stop2 = keys[n + 1][2] in ("io", "out", "snap") or n + 2 >= len(ps)
        out = {}
        for b in bones:
            a0, a1, a2, a3 = (p.get(b, (0,) * 6) for p in (p0, p1, p2, p3))
            v = []
            for k in range(6):
                m1 = 0.0 if stop1 else 0.5 * (a2[k] - a0[k])
                m2 = 0.0 if stop2 else 0.5 * (a3[k] - a1[k])
                h00, h10, h01, h11 = 2 * u ** 3 - 3 * u ** 2 + 1, u ** 3 - 2 * u ** 2 + u, -2 * u ** 3 + 3 * u ** 2, u ** 3 - u ** 2
                v.append(h00 * a1[k] + h10 * m1 + h01 * a2[k] + h11 * m2)
            out[b] = tuple(v)
        return out
    return f


def counter_rotation(deg, f):
    """File-convention Euler angles of the rotation that undoes the fraction f of the rotation deg (GeckoLib's Z * Y * X order with
    x and y negated, encounter_kit._rot)."""
    R = K._rot(deg)[:3, :3].T
    ang = math.acos(max(-1.0, min(1.0, (np.trace(R) - 1) / 2)))
    if ang < 1e-6:
        return (0.0, 0.0, 0.0)
    axis = np.array([R[2, 1] - R[1, 2], R[0, 2] - R[2, 0], R[1, 0] - R[0, 1]]) / (2 * math.sin(ang))
    a = ang * f
    x, y, z = axis
    c, s_, t = math.cos(a), math.sin(a), 1 - math.cos(a)
    Q = np.array([[t * x * x + c, t * x * y - s_ * z, t * x * z + s_ * y],
                  [t * x * y + s_ * z, t * y * y + c, t * y * z - s_ * x],
                  [t * x * z - s_ * y, t * y * z + s_ * x, t * z * z + c]])
    b_ = -math.asin(max(-1.0, min(1.0, Q[2, 0])))
    a_ = math.atan2(Q[1, 0], Q[0, 0])
    c_ = math.atan2(Q[2, 1], Q[2, 2])
    return (-math.degrees(c_), -math.degrees(b_), math.degrees(a_))


def extras(p):
    """Bones that follow others: the tassets ride the thighs, the pauldrons stay on the shoulders when the arm lifts."""
    p = dict(p)
    for s, sz in (("right", 1), ("left", -1)):
        leg = p.get(s + "_leg", (0,) * 6)
        p[s + "_tasset"] = (0.75 * leg[0] if leg[0] < 0 else 0.25 * leg[0], 0, 0.3 * leg[2], 0, 0, 0)
        arm = p.get(s + "_arm", (0,) * 6)
        # the plate rides the shoulder, not the arm: it undoes 80% of the arm's rotation (with Euler offsets alone it still stood
        # up like a shield when the arm went high, seen in the guard and the cleave windup)
        p[s + "_pauldron"] = tuple(counter_rotation(arm[:3], 0.8)) + (0, 0, 0)
    return p


# ================================================================ the cape: a damped spring chain (follow-through for free)
CAPE_SEGS = ("cape", "cape_mid", "cape_low")
CAPE_SPRING = ((1.1, 0.5), (1.5, 0.42), (2.0, 0.36))       # (frequency Hz, damping ratio) per segment: the hem lags most
SIM_DT = 1.0 / 240


def _cape_floor(p):
    """The smallest world angle (degrees, + = hem back) the cape may hang at without passing through his back and legs."""
    h, tor = p.get("hips", (0,) * 6), p.get("torso", (0,) * 6)
    th = math.radians(h[0] + tor[0])
    pz, py = 5.5 * math.cos(th) - 16 * math.sin(th), 22 + 16 * math.cos(th) + 5.5 * math.sin(th)
    obst = [(19.0, 6.0)]
    for s in ("right", "left"):
        a = math.radians(p.get(s + "_leg", (0,) * 6)[0])
        k = math.radians(p.get(s + "_leg", (0,) * 6)[0] + p.get(s + "_shin", (0,) * 6)[0])
        ky, kz = 19 - 8 * math.cos(a), 8 * math.sin(a) + 3.5
        obst += [(ky, kz), (ky - 9 * math.cos(k), kz + 9 * math.sin(k) + 1)]
    return max(math.degrees(math.atan2(oz - pz, max(py - oy, 1.0))) for oy, oz in obst)


def cape_sim(body, length, wind, state=None, loop=False):
    """Simulates the three cape segments under the body's motion. body(t) -> pose, wind(t) -> (degrees hem back, degrees to the
    side). Returns (times, local rotations [n, 3, 2] (x, z per segment), end state). A loop runs four cycles and keeps the last,
    with the tiny remaining drift spread over the cycle so the first and last keys match."""
    cycles = 4 if loop else 1
    n = int(round(length / SIM_DT))
    W = np.zeros((3, 2)) if state is None else state[0].copy()
    Wv = np.zeros((3, 2)) if state is None else state[1].copy()
    if state is None:
        p0, (w0, s0) = body(0.0), wind(0.0)
        W[:, 0] = max(_cape_floor(p0) + 2, w0)
        W[:, 1] = s0
    out = np.zeros((n + 1, 3, 2))
    for c in range(cycles):
        for k in range(n + 1):
            t = k * SIM_DT
            if c > 0 and k == 0:
                continue
            p = body(t)
            h, tor = p.get("hips", (0,) * 6), p.get("torso", (0,) * 6)
            theta, roll = h[0] + tor[0], h[2] + tor[2]
            floor = _cape_floor(p)
            w, side = wind(t)
            tgt = np.array([[max(floor + 2, w), side - roll], [0, 0], [0, 0]], float)
            for i, (f, z) in enumerate(CAPE_SPRING):
                if i > 0:
                    tgt[i] = W[i - 1] + np.array([0.35 * (w - tgt[0, 0]) if w > tgt[0, 0] else 0, 0.4 * side])
                om = 2 * math.pi * f
                acc = om * om * (tgt[i] - W[i]) - 2 * z * om * Wv[i]
                Wv[i] += acc * SIM_DT
                W[i] += Wv[i] * SIM_DT
                lo = floor - (0 if i == 0 else 3 * i)
                if W[i, 0] < lo:
                    W[i, 0], Wv[i, 0] = lo, max(Wv[i, 0], 0)
            loc = np.zeros((3, 2))
            loc[0] = W[0] - np.array([theta, roll])
            loc[1] = W[1] - W[0]
            loc[2] = W[2] - W[1]
            out[k] = loc
    if loop:
        drift = out[-1] - out[0]
        out = out - drift[None] * (np.arange(n + 1) / n)[:, None, None]
    return np.arange(n + 1) * SIM_DT, out, (W.copy(), Wv.copy())


# ================================================================ clips from tracks, layers, cape and foot lock
def foot_lock(geo, p, all_cubes=False):
    """Moves the hips up or down so the lowest point of the shins (or of everything) touches y = 0: planted feet."""
    kp = to_kit(p)
    pc = K.posed_cubes(geo, kp)
    low = min(c[:, 1].min() for b, _k, c in pc if all_cubes or b in ("right_shin", "left_shin"))
    h = list(p.get("hips", (0,) * 6))
    h[4] -= low
    p = dict(p)
    p["hips"] = tuple(h)
    return p


def to_kit(p):
    return {b: {"rot": tuple(v[:3]), "pos": tuple(v[3:6])} for b, v in p.items()}


class Act:
    """One clip being made: a body pose function, its wind on the cape, and whether it locks the feet."""

    def __init__(self, name, length, loop, body, wind=None, lock="feet", chest=None):
        self.name, self.length, self.loop, self.body = name, length, loop, body
        self.wind = wind or (lambda t: (4.0, 0.0))
        self.lock, self.chest = lock, chest


def bake(acts, geo, chained=False, base_cape=None, base_state=None):
    """Turns Acts into kit Clips. chained: the acts play one after another (a windup and its release, or a phase entry), so the
    cape carries over. Every one-shot that is not held ends in the idle's cape pose (base_cape) over its last 0.35 s."""
    clips, state = [], base_state
    for a in acts:
        body = a.body
        ts, cap, end = cape_sim(lambda t: extras(body(t)), a.length, a.wind, state, a.loop)
        state = end if chained else base_state

        def pose(t, a=a, ts=ts, cap=cap):
            p = extras(a.body(t))
            k = min(int(round(t / SIM_DT)), len(ts) - 1)
            c = cap[k].copy()
            if base_cape is not None and not a.loop and a.loop != "hold_on_last_frame" and not a.name.endswith("_windup"):
                c = c + (base_cape - c) * ss(a.length - 0.35, a.length, t)
            for i, seg in enumerate(CAPE_SEGS):
                p[seg] = (c[i, 0], 0, c[i, 1], 0, 0, 0)
            if a.chest is not None:
                p = addp(p, a.chest(t))
            if a.lock:
                p = foot_lock(geo, p, all_cubes=(a.lock == "all"))
            return to_kit(p)
        clips.append(K.Clip(a.name, a.length, a.loop, pose))
    return clips


# ================================================================ the clips
def key(name, **over):
    """A solved key pose, with the idle's free left arm where the key leaves it alone, plus extra offsets."""
    p = V(KEY[name])
    if "left_arm" not in p:
        for b in ("left_arm", "left_forearm"):
            p[b] = V(KEY["BASE"])[b]
    return addp(p, V(over)) if over else p


OPEN = 75.0                   # the chest doors' open angle (degrees about their hinges)


def chest_open(x, flutter=0.0):
    a = OPEN * x + flutter
    return V({"right_chest_plate": (0, a, 0), "left_chest_plate": (0, -a, 0)})


def tremble(t, amp, freq=31.0, bones=("torso", "right_arm", "left_arm", "head")):
    """A shaking strain layer (charging, holding a heavy weight, rage): different phase per bone."""
    out = {}
    for k, b in enumerate(bones):
        out[b] = (amp * math.sin(t * freq + 1.7 * k), amp * 0.6 * math.sin(t * freq * 1.3 + k), amp * 0.5 * math.sin(t * freq * 0.7 + 2 * k), 0, 0, 0)
    return out


def layered(tr, *layers):
    def f(t):
        p = tr(t)
        for ly in layers:
            p = addp(p, ly(t))
        return p
    return f


def breath(L):
    def f(t):
        w = wave(t, L)
        return V({"torso": (1.6 * w, 0.8 * wave(t, L, 0.3), 0), "head": (-1.2 * w, 2.5 * wave(t, L, 0.15), 1.0 * wave(t, L, 0.6)),
                  "right_arm": (1.5 * w, 0, 0.8 * w), "left_arm": (2.0 * w, 0, -1.2 * w), "left_forearm": (-3 * wave(t, L, 0.25), 0, 0),
                  "right_item": (1.0 * wave(t, L, 0.1), 0, 0)})
    return f


def idle_body(L):
    base = key("BASE")
    return layered(lambda t: dict(base), breath(L))


def walk_body(L):
    base = key("BASE")

    def f(t):
        s = wave(t, L)                                      # +1: right leg forward
        thigh = 26 * s
        knee_r = 30 * max(0.0, wave(t, L, 0.5 - 0.12))      # the back leg folds as it swings through
        knee_l = 30 * max(0.0, wave(t, L, -0.12))
        plant = max(0.0, -wave(t, L / 2, 0.05))            # the weight lands twice a cycle: a heavy dip
        return addp(base, V({"hips": (0, 7 * s, 2 * s), "torso": (3 + 3 * plant, -9 * s, -2 * s), "head": (-3 - 2 * plant, 8 * s, 1.5 * s),
                             "right_leg": (-thigh, 0, -5), "left_leg": (thigh, 0, 5), "right_shin": (knee_r - 8, 0, 0),
                             "left_shin": (knee_l - 4, 0, 0), "left_arm": (-18 * s, 0, 2), "left_forearm": (-8 - 8 * max(0, -s), 0, 0),
                             "right_arm": (7 * s - 6, 0, 0), "right_item": (-16 - 6 * plant + 4 * s, 0, 0)}))
    return f


def flinch():
    return key("BASE", torso=(-14, 8, -5), head=(-16, -6, 0), right_arm=(10, 0, 14), left_arm=(10, 0, -16), left_forearm=(-20, 0, 0),
               right_item=(-10, 0, 0))


def acts_base(hollow=False):
    """idle, walk and hit (the phase-3 variants keep the chest open and the heart beating)."""
    sfx = "_hollow" if hollow else ""
    def chest_for(L, beats):
        if not hollow:
            return None
        return lambda t: addp(chest_open(1.0, 2.0 * wave(t, L / beats, 0.3)), heart(L, beats)(t))
    hit = track([(0, key("BASE"), "io"), (0.08, flinch(), "snap"), (0.55, key("BASE"), "io")])
    return [Act("idle" + sfx, 3.2, True, idle_body(3.2), chest=chest_for(3.2, 4)),
            Act("walk" + sfx, 1.2, True, walk_body(1.2), wind=lambda t: (12 + 3 * wave(t, 0.6, 0.2), 2 * wave(t, 1.2)), chest=chest_for(1.2, 1)),
            Act("hit" + sfx, 0.55, False, hit, wind=lambda t: (4 + 10 * ss(0.05, 0.15, t) * (1 - ss(0.15, 0.4, t)), 0),
                chest=(lambda t: chest_open(1.0, 14 * math.sin(t * 30) * (1 - ss(0, 0.4, t)))) if hollow else None)]


def heart(L, beats):
    """The heart's double beat (it pushes forward a little): `beats` per L seconds so a loop closes."""
    def f(t):
        ph = (t / L * beats) % 1.0
        pulse = math.exp(-((ph - 0.1) / 0.05) ** 2) + 0.6 * math.exp(-((ph - 0.28) / 0.05) ** 2)
        return V({"core": (0, 0, 0, 0, 0.2 * pulse, -0.7 * pulse)})
    return f


def ability(name, wind_len, rel_len, wind_keys, rel_keys, wind_layers=(), rel_layers=(), wind_wind=None, rel_wind=None, hollow=False):
    """A windup and its release. Their keys share the pose at the seam (the windup's last key is the release's first)."""
    ch = (lambda t: chest_open(1.0)) if hollow else None
    sfx = "_hollow" if hollow else ""
    w = layered(track(wind_keys), *wind_layers)
    r = layered(track(rel_keys), *rel_layers)
    return [Act(name + sfx + "_windup", wind_len, False, w, wind=wind_wind, chest=ch),
            Act(name + sfx + "_release", rel_len, False, r, wind=rel_wind, chest=ch)]


def env(a, b, c, d):
    """0 before a, rising to 1 at b, 1 until c, falling to 0 at d."""
    return lambda t: ss(a, b, t) * (1 - ss(c, d, t))


def shake(amp, a, b, c, d, freq=31.0, bones=("torso", "right_arm", "left_arm", "head")):
    e = env(a, b, c, d)
    return lambda t: {k: tuple(x * e(t) for x in v) for k, v in tremble(t, amp, freq, bones).items()}


def ability_acts(hollow=False, only=None):
    B = key("BASE")
    A = []
    want = lambda n: only is None or n in only
    if want("cleave"):
        A += ability("cleave", 0.9, 0.9,
                     [(0, B, "io"), (0.7, key("CLEAVE_WIND"), "io"), (0.9, key("CLEAVE_WIND"), "io")],
                     [(0, key("CLEAVE_WIND"), "io"), (0.16, key("CLEAVE_MID"), "in"), (0.36, key("CLEAVE_END"), "out"),
                      (0.55, key("CLEAVE_END", torso=(3, -4, 0)), "io"), (0.9, B, "io")],
                     wind_layers=[shake(0.8, 0.6, 0.7, 0.85, 0.9)],
                     rel_wind=lambda t: (6 + 25 * env(0.05, 0.2, 0.3, 0.6)(t), -20 * env(0.08, 0.25, 0.35, 0.7)(t)), hollow=hollow)
    if want("lunge"):
        A += ability("lunge", 0.8, 0.8,
                     [(0, B, "io"), (0.6, key("LUNGE_WIND"), "io"), (0.8, key("LUNGE_WIND"), "io")],
                     [(0, key("LUNGE_WIND"), "io"), (0.12, key("LUNGE_HIT"), "in"), (0.42, key("LUNGE_HIT", torso=(4, 0, 0)), "out"),
                      (0.8, B, "io")],
                     wind_layers=[shake(0.6, 0.5, 0.6, 0.75, 0.8)],
                     rel_wind=lambda t: (6 + 45 * env(0.0, 0.12, 0.3, 0.7)(t), 0), hollow=hollow)
    if want("slam"):
        dip = key("BASE", torso=(10, 0, 0), right_leg=(-12, 0, 0), right_shin=(20, 0, 0), left_leg=(-12, 0, 0), left_shin=(20, 0, 0),
                  right_item=(8, 0, 0))
        A += ability("slam", 1.0, 0.9,
                     [(0, B, "io"), (0.25, dip, "io"), (0.8, key("SLAM_WIND"), "out"), (1.0, key("SLAM_WIND"), "io")],
                     [(0, key("SLAM_WIND"), "io"), (0.14, key("SLAM_HIT"), "in"), (0.5, key("SLAM_HIT", torso=(3, 0, 0)), "io"), (0.9, B, "io")],
                     wind_layers=[shake(0.8, 0.75, 0.85, 0.95, 1.0)], rel_layers=[shake(1.6, 0.13, 0.15, 0.2, 0.35, 45)],
                     wind_wind=lambda t: (4 - 6 * env(0.25, 0.7, 0.9, 1.0)(t), 0),
                     rel_wind=lambda t: (-2 + 30 * env(0.0, 0.12, 0.15, 0.5)(t), 0), hollow=hollow)
    if want("shake"):
        # shake_off: he braces (shoulders up, arms in), then wrenches his whole body left, right, left to throw climbers
        brace = key("BASE", torso=(14, 0, 0), head=(12, 0, 0), right_arm=(-10, 0, -8), left_arm=(-25, 0, 18), left_forearm=(-40, 0, 0),
                    right_leg=(-14, 0, 0), right_shin=(24, 0, 0), left_leg=(-14, 0, 0), left_shin=(24, 0, 0))
        twist = lambda d: key("BASE", hips=(0, 10 * d, 0), torso=(-4, 32 * d, -10 * d), head=(-10, -12 * d, 6 * d),
                              right_arm=(-20, 0, 30), left_arm=(-20, 0, -35), right_leg=(-6, 0, 0), left_leg=(-6, 0, 0))
        A += ability("shake", 0.8, 1.1,
                     [(0, B, "io"), (0.6, brace, "io"), (0.8, brace, "io")],
                     [(0, brace, "io"), (0.16, twist(-1), "snap"), (0.38, twist(1), "lin"), (0.6, twist(-0.8), "lin"),
                      (0.78, twist(0.3), "out"), (1.1, B, "io")],
                     wind_layers=[shake(0.9, 0.4, 0.6, 0.75, 0.8)],
                     rel_wind=lambda t: (6 + 30 * env(0.05, 0.2, 0.6, 0.9)(t), 35 * math.sin(t * 14) * env(0.05, 0.15, 0.6, 0.9)(t)),
                     hollow=hollow)
    if want("beam"):
        A += ability("beam", 1.0, 1.2,
                     [(0, B, "io"), (0.5, key("BEAM_AIM"), "io"), (1.0, key("BEAM_AIM"), "io")],
                     [(0, key("BEAM_AIM"), "io"), (0.08, key("BEAM_FIRE"), "snap"), (0.8, key("BEAM_FIRE", torso=(2, 0, 0)), "io"), (1.2, B, "io")],
                     wind_layers=[lambda t: {k: tuple(x * ss(0.4, 1.0, t) * (1 - ss(0.95, 1.0, t)) for x in v)
                                             for k, v in tremble(t, 1.2, 40).items()}],
                     rel_layers=[shake(1.0, 0.05, 0.1, 0.7, 0.85, 37)],
                     wind_wind=lambda t: (4 + 6 * ss(0.4, 1.0, t), 3 * math.sin(t * 13) * ss(0.4, 1.0, t)),
                     rel_wind=lambda t: (4 + 20 * env(0.0, 0.1, 0.7, 1.1)(t), 4 * math.sin(t * 11) * env(0.0, 0.1, 0.7, 1.1)(t)),
                     hollow=hollow)
    if hollow:
        return A
    if want("guard"):
        A += ability("guard", 0.5, 1.4,
                     [(0, B, "io"), (0.35, key("GUARD"), "snap"), (0.5, key("GUARD"), "io")],
                     [(0, key("GUARD"), "io"), (0.9, key("GUARD", torso=(3, 0, 0)), "io"), (1.4, B, "io")],
                     rel_layers=[shake(0.7, 0.1, 0.2, 0.7, 0.9, 24)], rel_wind=lambda t: (6, 0))
    if want("summon"):
        A += ability("summon", 1.2, 1.2,
                     [(0, B, "io"), (0.8, key("SKY"), "io"), (1.2, key("SKY", head=(-5, 0, 0)), "io")],
                     [(0, key("SKY", head=(-5, 0, 0)), "io"), (0.2, key("PLANT"), "in"), (0.75, key("PLANT", head=(5, 0, 0)), "io"), (1.2, B, "io")],
                     wind_layers=[shake(0.9, 0.8, 1.0, 1.15, 1.2)], rel_layers=[shake(1.4, 0.18, 0.2, 0.25, 0.45, 45)],
                     wind_wind=lambda t: (4 + 8 * env(0.5, 1.0, 1.1, 1.2)(t), 6 * math.sin(t * 5) * ss(0.6, 1.0, t)),
                     rel_wind=lambda t: (4 + 25 * env(0.15, 0.22, 0.3, 0.8)(t), 0))
    return A


def hollow_only_acts():
    """Phase 3 only, so the chest is open in the plain names: teleport and kingsfall."""
    B = addp(key("BASE"), {})
    ch = lambda t: chest_open(1.0)
    rise = key("BASE", torso=(-8, 0, 0), head=(-10, 0, 0), right_arm=(0, 0, 10), left_arm=(-10, 0, -20))
    dip = key("BASE", torso=(14, 0, 0), right_leg=(-18, 0, 0), right_shin=(30, 0, 0), left_leg=(-18, 0, 0), left_shin=(30, 0, 0), right_item=(10, 0, 0))
    A = ability("teleport", 0.6, 0.7,
                [(0, B, "io"), (0.45, key("CROUCH"), "io"), (0.6, key("CROUCH"), "io")],
                [(0, key("CROUCH"), "io"), (0.3, rise, "out"), (0.7, B, "io")],
                wind_wind=lambda t: (4 + 55 * ss(0.2, 0.55, t), 10 * math.sin(t * 9) * ss(0.2, 0.6, t)),
                rel_wind=lambda t: (59 * (1 - ss(0.0, 0.5, t)) + 4, 0))
    A += ability("kingsfall", 1.4, 1.5,
                 [(0, B, "io"), (0.3, dip, "io"), (1.1, key("KF_WIND"), "out"), (1.4, key("KF_WIND"), "io")],
                 [(0, key("KF_WIND"), "io"), (0.15, key("KF_HIT"), "in"), (0.8, key("KF_HIT", torso=(4, 0, 0)), "io"), (1.5, B, "io")],
                 wind_layers=[shake(1.2, 1.05, 1.2, 1.35, 1.4)], rel_layers=[shake(2.2, 0.14, 0.16, 0.24, 0.55, 45)],
                 wind_wind=lambda t: (4 - 8 * env(0.3, 1.0, 1.3, 1.4)(t), 0),
                 rel_wind=lambda t: (-4 + 45 * env(0.0, 0.14, 0.2, 0.9)(t), 0))
    for a in A:
        a.chest = ch
    return A


def phase_acts():
    B = key("BASE")
    sweep = key("BASE", right_arm=(0, 0, 14), right_item=(-6, 8, 0), torso=(0, 6, 0))
    duel = track([(0, B, "io"), (0.6, key("SALUTE"), "io"), (0.95, key("SALUTE", head=(14, 0, 0)), "io"),
                  (1.4, key("SALUTE"), "io"), (1.75, sweep, "in"), (2.6, B, "io")])
    dip = key("BASE", torso=(12, 0, 0), head=(10, 0, 0), right_leg=(-14, 0, 0), right_shin=(24, 0, 0), left_leg=(-14, 0, 0), left_shin=(24, 0, 0))
    court = layered(track([(0, B, "io"), (0.45, dip, "io"), (1.0, key("SKY"), "out"), (2.0, key("SKY", head=(-6, 0, 0)), "io"), (2.8, B, "io")]),
                    shake(1.4, 1.0, 1.15, 1.8, 2.0, 27, ("head", "torso", "left_arm")))
    hollow = layered(track([(0, B, "io"), (0.3, key("HUNCH"), "snap"), (1.35, key("HUNCH", torso=(6, 0, -6)), "io"),
                            (1.7, key("ROAR"), "out"), (2.5, key("ROAR", head=(-4, 0, 0)), "io"), (3.2, B, "io")]),
                     shake(2.4, 0.3, 0.5, 1.2, 1.35, 23), shake(1.6, 1.7, 1.8, 2.3, 2.5, 33, ("head", "torso")))

    def hollow_chest(t):
        rattle = 9 * math.sin(t * 47) * env(0.4, 0.6, 1.2, 1.4)(t)          # the doors strain against the fire inside
        burst = eo(1.42, 1.62, t)                                            # they burst open with the roar...
        over = 22 * math.sin((t - 1.62) * 14) * math.exp(-(t - 1.62) * 5) if t > 1.62 else 0   # ...swing past and settle
        return addp(chest_open(burst, rattle * (1 - burst) + over), heart(3.2, 4)(t) if t > 1.6 else {})
    return [Act("phase_enter_duel", 2.6, False, duel, wind=lambda t: (4, 0)),
            Act("phase_enter_court", 2.8, False, court, wind=lambda t: (4 + 10 * env(0.5, 1.0, 1.9, 2.4)(t), 8 * math.sin(t * 6) * env(1.0, 1.2, 1.8, 2.2)(t))),
            Act("phase_enter_hollow", 3.2, False, hollow, chest=hollow_chest,
                wind=lambda t: (4 + 38 * env(1.4, 1.65, 1.9, 2.8)(t), 0))]


def death_act():
    B = key("BASE")
    recoil = key("BASE", torso=(-22, 10, -6), head=(-24, -8, 0), right_arm=(14, 0, 22), left_arm=(14, 0, -26), left_forearm=(-30, 0, 0),
                 right_item=(-14, 0, 0))
    stagger = key("BASE", torso=(6, -6, 8), head=(10, 0, 0), right_leg=(-20, 0, 6), right_shin=(30, 0, 0), left_leg=(8, 0, -4),
                  left_shin=(12, 0, 0), right_item=(14, 0, 0))
    body = track([(0, B, "io"), (0.18, recoil, "snap"), (0.65, stagger, "io"), (1.35, key("KNEEL"), "in"),
                  (2.5, key("KNEEL", head=(6, 0, 0)), "io"), (2.85, key("KNEEL", head=(10, 0, 0), torso=(4, 0, 0)), "io"),
                  (3.6, key("SLUMP"), "in"), (4.0, key("SLUMP"), "io")])

    def chest(t):
        beat = heart(1.0, 1)(t) if t < 2.4 else addp({}, heart(1.6, 1)(t), 1 - ss(2.6, 3.4, t))      # the heartbeat slows and stops
        droop = ss(2.9, 3.7, t)
        return addp(chest_open(1.0 - 0.18 * droop), addp(beat, V({"core": (0, 0, 0, 0, -1.0 * droop, 0.6 * droop)})))
    return Act("death", 4.0, "hold_on_last_frame", body, chest=chest, lock="all",
               wind=lambda t: (4 - 8 * env(0.0, 0.2, 0.4, 0.7)(t) + 20 * env(1.2, 1.4, 1.5, 2.2)(t), 0))


def build():
    M = build_model()
    M.paint()
    geo = M.to_geo_bones()
    idle_a = acts_base()[0]
    # the cape's state at the idle's first frame: every one-shot starts from it and ends in it
    ts, cap, _st = cape_sim(lambda t: extras(idle_a.body(t)), idle_a.length, idle_a.wind, None, True)
    base_cape = cap[0]
    base_state = _cape_state_at_start(idle_a)
    clips = []
    clips += bake(acts_base(), geo, base_cape=base_cape, base_state=base_state)
    clips += bake(acts_base(True), geo, base_cape=base_cape, base_state=base_state)
    pa = phase_acts()
    clips += bake(pa, geo, base_cape=base_cape, base_state=base_state)
    clips += bake([death_act()], geo, base_cape=base_cape, base_state=base_state)
    for group in ([a for a in ability_acts()], ability_acts(True), hollow_only_acts()):
        for k in range(0, len(group), 2):
            clips += bake(group[k:k + 2], geo, chained=True, base_cape=base_cape, base_state=base_state)
    court = [c for c in clips if c.name == "phase_enter_court"][0]
    clips.append(K.Clip("phase_enter", court.length, False, court.pose))       # the default phase entry is the court's
    return M, clips, META


def _cape_state_at_start(act):
    """(W, Wv) of the idle loop at t = 0 after it has settled: the world angles the cape hangs at when nothing happens."""
    body = lambda t: extras(act.body(t))
    _ts, _cap, st = cape_sim(body, act.length * 4, act.wind, None, False)
    return st
