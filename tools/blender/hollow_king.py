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


TS = 2          # texels per box-UV unit (HD texture, 21.3 texels per block in game at scale 1.5)


def bevel(idx, h, w, top=3.7, bottom=0.8, edge=0.3):
    """Lit top bevel (two texels), a dark lower lip, slightly darker vertical edges: plates read as thick metal up close."""
    if h >= 4:
        idx[0, :] = np.maximum(idx[0, :], top)
        idx[1, :] = np.maximum(idx[1, :], top - 0.6)
        idx[h - 1, :] = np.minimum(idx[h - 1, :], bottom)
        idx[h - 2, :] = np.minimum(idx[h - 2, :], bottom + 0.7)
    if w >= 6:
        idx[:, 0] += edge
        idx[:, w - 1] -= edge
    return idx


def plate(w, h, face, rng):
    """Tarnished dark steel: lit bevel, dark lower lip, a soft light-to-shadow gradient, tarnish patches, fine vertical brushing
    and a few bright scratches."""
    i, j = grid(w, h)
    v = j / max(h - 1, 1)
    brush = 0.12 * np.sin(i * 2.3 + rng.uniform(0, 6)) * np.sin(i * 0.7 + rng.uniform(0, 6))
    if face in K.SIDE:
        idx = 2.65 - 1.35 * v + 0.45 * blotch(w, h, rng, 3 * TS) + brush + 0.08 * rng.uniform(-1, 1, (h, w))
        idx = bevel(idx, h, w)
        scr = rng.uniform(0, 1, (h, w)) < 0.012
        idx += scr * 1.3 + np.roll(scr, 1, axis=1) * 0.6            # short diagonal-ish scratches
        return idx
    if face == "up":
        return 3.05 + 0.35 * blotch(w, h, rng, 3 * TS) + brush + 0.08 * rng.uniform(-1, 1, (h, w))
    return 1.0 + 0.2 * blotch(w, h, rng, 2 * TS)


def gilt(w, h, face, rng):
    """Dull old gold: worn (dark patches where the gilt rubbed off), a bright bevel, warm shadow at the bottom."""
    i, j = grid(w, h)
    v = j / max(h - 1, 1)
    if face in K.SIDE:
        idx = 2.8 - 1.1 * v + 0.5 * blotch(w, h, rng, 2 * TS) + 0.1 * rng.uniform(-1, 1, (h, w))
        return bevel(idx, h, w, 3.9, 1.1, 0.25)
    return (3.2 if face == "up" else 1.3) + 0.3 * blotch(w, h, rng, 2 * TS)


def robe(w, h, face, rng):
    """Deep purple cloth: soft vertical folds (light ridge, dark valley), a darker frayed hem, faded patches."""
    i, j = grid(w, h)
    v = j / max(h - 1, 1)
    if face in K.SIDE:
        ph = rng.uniform(0, 6.3)
        f = np.sin(i * 0.6 + ph)
        folds = (0.6 * f + 0.25 * np.sin(i * 1.7 + 2 * ph)) * (w >= 6)
        idx = 2.35 - 0.75 * v + folds + 0.3 * blotch(w, h, rng, 3 * TS) + 0.08 * rng.uniform(-1, 1, (h, w))
        if h >= 4:
            hem = rng.integers(1, 4, w)
            for x in range(w):
                idx[h - hem[x]:, x] = np.minimum(idx[h - hem[x]:, x], 0.6 + rng.uniform(0, 0.5))
        return idx
    return (2.4 if face == "up" else 1.0) + 0.2 * blotch(w, h, rng, 2 * TS)


def pelt(w, h, face, rng):
    """Dark grey fur of the mantle: streaky clumps, lighter tips."""
    i, j = grid(w, h)
    streak = np.sin(i * 1.3 + rng.uniform(0, 6)) * 0.4 + np.sin(i * 3.1 + rng.uniform(0, 6)) * 0.2
    tips = ((j + (i * 7) % 3) % 4 == 0) * 0.5
    return 2.0 + streak + tips + 0.35 * rng.uniform(-1, 1, (h, w)) - 0.6 * (j / max(h - 1, 1)) + (0.6 if face == "up" else 0)


def mailp(w, h, face, rng):
    """Dark mail: rows of rings (a lit ring top, a dark gap)."""
    i, j = grid(w, h)
    ring = ((i + (j // 2) % 2) % 2 == 0) * 0.7 - ((j % 2) == 1) * 0.5
    return 1.9 + ring + 0.15 * rng.uniform(-1, 1, (h, w)) - 0.6 * (j / max(h - 1, 1))


def void(w, h, face, rng):
    """The inside of the hollow armour: near black with a faint cold sheen in the middle (lit by the heart, not glowing)."""
    i, j = grid(w, h)
    c = 1.0 - np.maximum(np.abs(i - (w - 1) / 2) / max(w / 2, 1), np.abs(j - (h - 1) / 2) / max(h / 2, 1))
    return 0.6 + 1.6 * c + 0.2 * rng.uniform(-1, 1, (h, w))


def wrap(w, h, face, rng):
    """Leather grip: diagonal wraps."""
    i, j = grid(w, h)
    return 1.8 + 1.0 * (((i + j) % 4) == 0) - 0.4 * (((i + j) % 4) == 2)


def blade(w, h, face, rng):
    """The greatsword: brighter, cleaner steel than the armour (the eye follows the blade), a dark fuller down the middle,
    honed bright edges."""
    i, j = grid(w, h)
    if face in ("east", "west"):          # the flats of the blade (it lies in the y-z plane)
        mid = (h - 1) / 2
        idx = 3.0 + 0.25 * blotch(w, h, rng, 4 * TS) - 0.25 * (np.abs(j - mid) / max(mid, 1))
        idx = np.where(np.abs(j - mid) < 0.7, 1.3, idx)          # fuller
        idx = np.where(np.abs(np.abs(j - mid) - 1.2) < 0.5, 2.1, idx)   # its lips
        if h >= 3:
            idx[0, :] = 4.0
            idx[h - 1, :] = 3.8                                  # both edges honed bright
        return idx
    return 3.4 + 0.2 * rng.uniform(-1, 1, (h, w))


def flame(w, h, face, rng):
    """Ghost-fire: deep cyan at the edges, white-hot in the middle and low down. Glowing texels draw full-bright in game, so the
    shape has to be in the colours (a pale palette reads as one blank block, seen in the real client)."""
    i, j = grid(w, h)
    c = 1.0 - np.maximum(np.abs(i - (w - 1) / 2) / max(w / 2, 1), np.abs(j - (h - 1) * 0.6) / max(h / 2, 1))
    return 0.4 + 3.4 * np.clip(c, 0, 1) + 0.35 * rng.uniform(-1, 1, (h, w))


STYLES = {
    "steel": K.Style(["#15181c", "#2b3138", "#434b55", "#66717d", "#a2adb8"], "metal", painter=plate, steps=2),
    "gold": K.Style(["#2a1c08", "#5e4416", "#93712c", "#c49a42", "#ecd07a"], "trim", painter=gilt, steps=2),
    "cloth": K.Style(["#12071a", "#26102f", "#3e1a52", "#5b2a75", "#7f4a9c"], "cloth", painter=robe, steps=2),
    "fur": K.Style(["#141414", "#262626", "#3a3a3a", "#525252", "#707070"], "dark", painter=pelt, steps=2),
    "mail": K.Style(["#0c0d10", "#181a1e", "#25282d", "#34383e", "#474c53"], "dark", painter=mailp),
    "void": K.Style(["#050608", "#0a0e12", "#0f171c", "#16252b", "#1f363d"], "dark", painter=void),
    "grip": K.Style(["#120a06", "#24160c", "#3a2414", "#55361e", "#73502e"], "dark", painter=wrap),
    "blade": K.Style(["#1d2228", "#3d454e", "#66717c", "#98a3ad", "#d2dae0"], "metal", painter=blade, steps=2),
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
def spike(bone, x, z, height, base_y, lean=(0, 0, 0), broken=False, gem=False):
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
    if gem:
        bone.box("gem", (x, base_y + lo + hi + 0.5, z), (1, 1, 1), rotation=lean, pivot=piv)


def build_model():
    M = K.Model(META["id"], STYLES, seed=23, tex_scale=TS)
    M.bone("root", None, (0, 0, 0))

    # ---- hips: belt, layered skirt of plates; the tabard and the belt chain hang on their own bones (they swing)
    hips = M.bone("hips", "root", (0, 20, 0))
    hips.box("mail", (0, 21, 0), (14, 3, 9))
    hips.box("gold", (0, 21, -4.5), (4, 3, 1), paint={"north": [rim("gold", 4, "tb")]})          # buckle
    hips.box("gem", (0, 21, -5.5), (2, 1, 1))                                                      # its stone
    for x in (-5.5, -3, 3, 5.5):
        hips.box("gold", (x, 21, -5), (1, 1, 1))                                                  # belt studs
    hips.box("steel", (0, 18.5, 0), (15, 2, 10), paint={"side": [rim("gold", 2, "b")]})          # fauld
    for sx in (-1, 1):                                                                             # two lames each side of the tabard
        hips.box("steel", (sx * 5.5, 16.5, -5), (5, 2, 1), tone=-0.05, paint={"north": [rim("gold", 2, "b")]})
        hips.box("steel", (sx * 5.75, 14.5, -5), (4, 2, 1), tone=-0.2, rotation=(0, 0, sx * 4), pivot=(sx * 5.75, 15.5, -5))
    hips.box("steel", (0, 15.5, 4.5), (12, 5, 1), rotation=(14, 0, 0), pivot=(0, 18, 4.5), paint={"south": [rim("gold", 2, "b")]})   # rear fauld
    hips.box("steel", (0, 12.5, 5.5), (10, 3, 1), rotation=(18, 0, 0), pivot=(0, 18, 4.5), tone=-0.2)                                 # its second lame

    tab = M.bone("tabard", "hips", (0, 18, -5.5))
    tab.box("cloth", (0, 12, -5), (6, 12, 1), paint={"north": [heraldry, tatter(5)]})            # tabard
    tab.box("gold", (0, 17.5, -5.6), (6, 1, 1))                                                    # its gold hem at the belt
    tab.box("cloth", (-1.5, 5, -5), (2, 2, 1), rotation=(0, 0, 9), pivot=(-1.5, 6, -5))          # its torn end
    tab.box("cloth", (1.5, 4.5, -5), (2, 3, 1), rotation=(0, 0, -6), pivot=(1.5, 6, -5))
    chain = M.bone("belt_chain", "hips", (5.5, 19.5, -5.2))
    for k in range(3):
        chain.box("gold", (5.5 + 0.8 * k, 18.5 - 1.6 * k, -5.2), (1, 2, 1), rotation=(0, 0, 25 * (-1) ** k), pivot=(5.5 + 0.8 * k, 18.5 - 1.6 * k, -5.2))
    chain.box("gold", (7.1, 13.5, -5.2), (2, 2, 1))                                                # the royal seal
    chain.box("gem", (7.1, 13.5, -5.9), (1, 1, 1))

    tas = M.bone("right_tasset", "hips", (-6.5, 19, -1))
    tas.box("steel", (-7.5, 15.5, -1), (2, 6, 8), rotation=(0, 0, -10), pivot=(-6.5, 19, -1), paint={"side": [rivets]})
    tas.box("steel", (-8, 11.5, -1), (2, 3, 7), rotation=(0, 0, -16), pivot=(-6.5, 19, -1))
    tas.box("gold", (-8.5, 9.5, -1), (1, 1, 7), rotation=(0, 0, -16), pivot=(-6.5, 19, -1))
    tas.box("steel", (-8.3, 13.5, -1), (1, 2, 8), rotation=(0, 0, -13), pivot=(-6.5, 19, -1), tone=0.25)    # the lame's raised edge

    # ---- legs (right; mirrored below): cuisse, knee cop with fans, greave with a calf plate, the foot on its own bone
    leg = M.bone("right_leg", "hips", (-4, 19, 0))
    leg.box("steel", (-4, 15, 0), (6, 8, 6), paint={"north": [engraving]})                     # cuisse
    leg.box("gold", (-4, 11, -3.5), (4, 3, 2))                                                   # poleyn
    leg.box("steel", (-4, 11, -4.6), (2, 2, 1), tone=0.3)                                        # its boss
    leg.box("steel", (-6.5, 11, -2.5), (1, 3, 3), rotation=(0, -25, 0), pivot=(-6, 11, -3))     # outer fan
    leg.box("steel", (-1.5, 11, -2.5), (1, 3, 3), rotation=(0, 25, 0), pivot=(-2, 11, -3))      # inner fan
    leg.box("mail", (-4, 11, 2), (5, 2, 2))                                                      # mail behind the knee
    shin = M.bone("right_shin", "right_leg", (-4, 11, 0))
    shin.box("steel", (-4, 6.5, 0), (6, 9, 6), tone=-0.15, paint={"north": [engraving]})        # greave
    shin.box("steel", (-4, 7, -3.5), (2, 7, 1), tone=0.2)                                        # shin ridge
    shin.box("gold", (-4, 10, 0), (7, 1, 7))                                                     # gold band under the knee
    shin.box("steel", (-4, 6.5, 3.5), (4, 7, 1), tone=-0.3)                                      # calf plate
    foot = M.bone("right_foot", "right_shin", (-4, 2.5, -0.5))
    foot.box("steel", (-4, 1.5, -1), (7, 3, 8), tone=-0.3)                                       # sabaton
    foot.box("steel", (-4, 3.3, -2.5), (6, 1, 4), tone=-0.05)                                    # its top lame
    foot.box("steel", (-4, 1, -5.5), (5, 2, 1), tone=-0.2)                                       # toe lames
    foot.box("steel", (-4, 1, -6.5), (3, 2, 1), tone=-0.1)
    foot.box("gold", (-4, 0.5, -7.5), (1, 1, 1))                                                 # gilt toe tip
    foot.box("gold", (-4, 3, -4.5), (5, 1, 1))                                                   # instep strap
    foot.box("steel", (-4, 1, 3.5), (5, 2, 1), tone=-0.35)                                       # heel plate

    # ---- torso: waist, back plate, the hollow inside, the plackart; the chest plates are their own bones
    torso = M.bone("torso", "hips", (0, 22, 0))
    torso.box("mail", (0, 24, 0), (12, 4, 8))                                                    # waist
    torso.box("steel", (0, 25.5, -4.5), (12, 2, 1), tone=-0.1, paint={"north": [rim("gold", 2, "b")]})      # lower plackart lame
    torso.box("steel", (0, 31.5, 2.5), (16, 11, 5), face_style={"north": "void"})               # back plate (its front is the cavity)
    torso.box("steel", (0, 25.5, 4.5), (14, 2, 1), tone=-0.2)                                    # its lower lame
    torso.box("steel", (-7.5, 31.5, -3), (1, 11, 6), tone=-0.1)                                  # side walls the doors hinge on
    torso.box("steel", (7.5, 31.5, -3), (1, 11, 6), tone=-0.1)
    torso.box("gold", (-8.5, 31.5, -2), (1, 7, 1))                                               # side straps
    torso.box("gold", (8.5, 31.5, -2), (1, 7, 1))
    torso.box("steel", (0, 27.5, -4.5), (14, 3, 3), paint={"north": [rim("gold", 3, "b")]})    # plackart
    torso.box("void", (0, 27.5, -1.5), (12, 3, 3))                                               # the cavity floor
    torso.box("void", (0, 37, -3), (14, 1, 6))                                                   # and roof
    torso.box("mail", (0, 38.5, 0), (10, 3, 8))                                                  # gorget
    torso.box("steel", (0, 38.3, -4.5), (10, 2, 1), tone=0.15)                                   # its front plate
    torso.box("gold", (0, 37.5, -5), (14, 1, 2))                                                 # collar trim
    torso.box("fur", (0, 38.5, 4), (20, 3, 4))                                                   # mantle across the back
    torso.box("fur", (-8.5, 38, 1), (4, 2, 6), rotation=(0, 0, -12), pivot=(-6.5, 38, 1))
    torso.box("fur", (8.5, 38, 1), (4, 2, 6), rotation=(0, 0, 12), pivot=(6.5, 38, 1))
    torso.box("fur", (0, 40, 4.5), (16, 1, 3), tone=0.3)                                         # the mantle's top tufts
    torso.box("gold", (-5, 37.5, 6.3), (2, 2, 1))                                                # cape clasps
    torso.box("gold", (5, 37.5, 6.3), (2, 2, 1))

    chest = M.bone("right_chest_plate", "torso", (-7, 33, -6))                                  # hinged at the outer edge
    chest.box("steel", (-3.5, 33, -4.5), (7, 8, 3), face_style={"south": "void"},
              paint={"north": [cracks(41, 4)], "south": [cracks(43, 2)]})
    chest.box("steel", (-3.5, 36.5, -5.5), (7, 2, 2), rotation=(38, 0, 0), pivot=(-3.5, 37, -5), tone=0.25)   # rounded top
    chest.box("gold", (-3.5, 29.5, -6), (7, 1, 1))                                               # lower rim
    chest.box("gold", (-6.5, 33, -6.2), (1, 7, 1))                                               # outer rim
    chest.box("steel", (-0.5, 33, -6.4), (1, 8, 1), tone=0.35)                                   # half of the centre ridge
    chest.box("steel", (-5.5, 34.5, -6.2), (3, 3, 1), rotation=(0, 0, 45), pivot=(-5.5, 34.5, -6.2), tone=-0.1)   # a dent
    chest.box("gold", (-6.4, 30.6, -6.3), (1, 1, 1))                                             # hinge rivets
    chest.box("gold", (-6.4, 35.4, -6.3), (1, 1, 1))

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
    for x, wd in ((-6.5, 2), (1, 2), (7, 2)):                                                     # raised folds
        cape.box("cloth", (x, 31, 6.5), (wd, 12, 1), tone=0.25)
    mid = M.bone("cape_mid", "cape", (0, 25, 5.5))
    x = -11
    for k, (wd, dz, ry) in enumerate(((5, 0.0, 6), (4, 0.6, -5), (5, 0.1, 4), (4, 0.6, -6), (4, 0.0, 5))):
        mid.box("cloth", (x + wd / 2, 18.5, 5.5 + dz), (wd, 13, 1), rotation=(0, ry, 0), pivot=(x + wd / 2, 18.5, 5.5 + dz))
        x += wd
    for x in (-6.5, 1, 7):
        mid.box("cloth", (x, 19, 6.5), (2, 11, 1), tone=0.2)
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
    for k, (cx, ln, rz) in enumerate(((-8, 3, 7), (-3.5, 2, -8), (2.5, 3, 6), (8, 2, -7))):      # loose threads hanging lower
        low.box("cloth", (cx, 6 - ln - 0.5 - (1 if k % 2 == 0 else 0), 5.5), (1, 2, 1), rotation=(0, 0, rz), pivot=(cx, 6, 5.5), tone=-0.3)

    # ---- head: great helm and the crown
    head = M.bone("head", "torso", (0, 39, 0))
    head.box("steel", (0, 44, -0.5), (9, 10, 9), paint={"north": [visor]})
    head.box("steel", (0, 41.5, -5.5), (1, 3, 1), tone=0.3)                                      # face ridge, below the slit
    head.box("steel", (0, 46.6, -5.6), (9, 1, 1), tone=0.35)                                     # brow over the slit
    head.box("steel", (0, 47.8, -5.3), (7, 1, 1), rotation=(30, 0, 0), pivot=(0, 47.5, -5), tone=0.1)
    head.box("steel", (0, 40, -5.3), (5, 2, 1), rotation=(-20, 0, 0), pivot=(0, 41, -5), tone=-0.2)      # chin
    head.box("steel", (-4.5, 41.5, -3.5), (1, 5, 4), rotation=(0, 18, 0), pivot=(-4.5, 41.5, -1.5))   # cheek guards
    head.box("steel", (4.5, 41.5, -3.5), (1, 5, 4), rotation=(0, -18, 0), pivot=(4.5, 41.5, -1.5))
    head.box("gold", (-5, 44, -0.5), (1, 2, 2))                                                   # visor hinge bosses
    head.box("gold", (5, 44, -0.5), (1, 2, 2))
    head.box("steel", (0, 41, 4.5), (9, 2, 1), rotation=(20, 0, 0), pivot=(0, 42, 4), tone=-0.1)     # neck guard lames
    head.box("steel", (0, 39.5, 5.2), (8, 2, 1), rotation=(30, 0, 0), pivot=(0, 42, 4), tone=-0.25)
    head.box("mail", (0, 40, 0.5), (10, 2, 9))                                                    # aventail
    crown = M.bone("crown", "head", (0, 49, 0))
    crown.box("gold", (0, 49.5, -0.5), (11, 3, 11), paint={"side": [rim("gold", 4, "t")]})
    crown.box("gold", (0, 48.5, -0.5), (12, 1, 12), tone=-0.2)                                    # the band's lower lip
    crown.box("gem", (0, 49.5, -6.2), (2, 2, 1))
    crown.box("gem", (-6.2, 49.5, -0.5), (1, 2, 2))
    crown.box("gem", (6.2, 49.5, -0.5), (1, 2, 2))
    crown.box("gem", (0, 49.5, 5.2), (2, 2, 1))
    crown.box("gold", (0, 51.3, -0.5), (9, 1, 9))                                                 # inner cap under the spikes
    crown.box("gem", (0, 52, -0.5), (3, 1, 3))                                                    # the purple velvet top
    spike(crown, 0, -5.5, 9, 51, (-6, 0, 0), gem=True)           # the tall front spike, leaning forward a little
    spike(crown, -3.5, -5.5, 7, 51, (-4, 0, 12), gem=True)       # bent outward
    spike(crown, 3.5, -5.5, 4, 51, (-4, 0, -12), broken=True)    # the broken one
    spike(crown, -5.5, -2, 6, 51, (0, 0, 22))
    spike(crown, 5.5, -2, 6, 51, (0, 0, -18))
    spike(crown, -5.5, 2.5, 5, 51, (8, 0, 18))
    spike(crown, 5.5, 2.5, 5, 51, (8, 0, -24))
    spike(crown, 0, 4.5, 6, 51, (10, 0, 0), gem=True)
    pen = M.bone("right_pendant", "crown", (-5.8, 48.5, -2.5))                                  # jewelled pendants at the temples
    pen.box("gold", (-5.8, 47, -2.5), (1, 3, 1))
    pen.box("gold", (-5.8, 45, -2.5), (1, 1, 1), tone=-0.2)
    pen.box("gem", (-5.8, 43.5, -2.5), (1, 2, 1))

    # ---- arms (right, then mirrored)
    arm = M.bone("right_arm", "torso", (-10, 36, 0))
    arm.box("steel", (-11.5, 31.5, 0), (5, 7, 5))                                               # rerebrace
    arm.box("gold", (-11.5, 29, 0), (6, 1, 6))                                                  # its gold band
    pau = M.bone("right_pauldron", "right_arm", (-11, 37, 0))
    dome_piv = (-14, 36.5, 0)
    pau.box("steel", (-14, 36.5, 0), (10, 5, 12), rotation=(0, 0, -14), pivot=dome_piv, paint={"side": [rivets]})
    pau.box("gold", (-14, 36.5, -6.5), (10, 1, 1), rotation=(0, 0, -14), pivot=dome_piv)
    pau.box("gold", (-14, 36.5, 6.5), (10, 1, 1), rotation=(0, 0, -14), pivot=dome_piv)
    pau.box("steel", (-13, 39.2, 0), (7, 1, 10), rotation=(0, 0, -14), pivot=dome_piv, tone=0.3)                # the dome's crown
    pau.box("gold", (-13, 39.9, 0), (1, 1, 11), rotation=(0, 0, -14), pivot=dome_piv)                         # its gilt ridge
    pau.box("steel", (-15, 33.8, 0), (10, 3, 11), rotation=(0, 0, -18), pivot=(-10, 35, 0), tone=-0.15)       # lames, nested
    pau.box("steel", (-15.5, 31.3, 0), (8, 3, 10), rotation=(0, 0, -22), pivot=(-11, 33, 0), tone=-0.3)
    pau.box("steel", (-15.8, 29.3, 0), (6, 2, 9), rotation=(0, 0, -26), pivot=(-11.5, 31, 0), tone=-0.4)      # the lowest lame
    pau.box("gold", (-19.5, 35, 0), (1, 5, 13), rotation=(0, 0, 20), pivot=(-19, 37, 0))       # the flared outer rim
    pau.box("steel", (-9.5, 41, 0), (1, 5, 10), rotation=(0, 0, 12), pivot=(-9.5, 38.5, 0))     # standing guard by the neck
    pau.box("gold", (-10.3, 44, 0), (1, 1, 10), rotation=(0, 0, 12), pivot=(-9.5, 38.5, 0))
    for z in (-4, 0, 4):
        pau.box("gold", (-15.5, 38.8, z), (1, 1, 1), rotation=(0, 0, -14), pivot=dome_piv)    # studs along the dome
    fore = M.bone("right_forearm", "right_arm", (-11.5, 27, 0))
    fore.box("steel", (-11.5, 23, 0), (5, 8, 5), tone=-0.1, paint={"side": [rim("gold", 2, "b")]})   # vambrace
    fore.box("steel", (-14.5, 23, 0), (1, 6, 2), tone=0.25)                                     # its outer ridge
    fore.box("gold", (-11.5, 26.5, 0), (6, 1, 6))                                               # cuff band
    fore.box("gold", (-11.5, 27, 2.5), (4, 4, 2))                                                # couter
    fore.box("steel", (-13.5, 27, 2.5), (1, 4, 3), rotation=(0, 20, 0), pivot=(-13, 27, 2))     # its wings
    fore.box("steel", (-9.5, 27, 2.5), (1, 4, 3), rotation=(0, -20, 0), pivot=(-10, 27, 2))
    hand = M.bone("right_hand", "right_forearm", (-11.5, 19, 0))
    hand.box("steel", (-11.5, 19.5, 0), (6, 3, 6), tone=0.1)                                     # flared cuff
    hand.box("steel", (-11.5, 16, -0.5), (5, 4, 5), tone=-0.25)                                  # fist
    hand.box("gold", (-11.5, 15.5, -3.5), (5, 2, 1))                                             # knuckle plate
    for x in (-13, -11.5, -10):
        hand.box("steel", (x, 15.5, -4.5), (1, 1, 1), tone=0.3)                                  # knuckle spikes
    hand.box("steel", (-9, 16.5, -2), (1, 2, 2), rotation=(0, 0, -15), pivot=(-9, 17.5, -2), tone=-0.1)    # thumb
    hand.box("steel", (-14, 15, -0.5), (1, 3, 4), tone=-0.35)                                    # curled fingers

    M.mirror("right_")
    # the mirrored plate would copy the right plate's cracks and the two would read as a face: its own, different cracks
    lp = M.bones["left_chest_plate"].cubes[0]
    lp.paint = {"north": [cracks(77, 3)], "south": [cracks(79, 2)]}

    # ---- the greatsword on right_item: it lies along -z from the fist, its flat in the y-z plane
    sw = M.bone("right_item", "right_hand", (-11.5, 16, -0.5))
    X = -11.5
    sw.box("grip", (X, 16, 1.5), (2, 2, 9))                                                       # two-handed grip
    sw.box("gold", (X, 16, 3.5), (3, 3, 1), tone=-0.2)                                            # grip ring
    sw.box("gold", (X, 16, 7), (3, 3, 2))                                                         # pommel
    sw.box("gold", (X, 16, 8.5), (2, 2, 1), tone=0.2)
    sw.box("gem", (X, 16, 9.5), (1, 1, 1))
    sw.box("gold", (X, 16, -3.5), (2, 3, 2))                                                      # guard block
    sw.box("gem", (X - 1.5, 16, -3.5), (1, 1, 1))                                                 # its stones
    sw.box("gem", (X + 1.5, 16, -3.5), (1, 1, 1))
    sw.box("gold", (X, 20, -3.5), (2, 5, 1), rotation=(-22, 0, 0), pivot=(X, 17.5, -3.5))       # quillons, swept toward the blade
    sw.box("gold", (X, 12, -3.5), (2, 5, 1), rotation=(22, 0, 0), pivot=(X, 14.5, -3.5))
    sw.box("gold", (X, 22.8, -4.6), (1, 1, 1), rotation=(-22, 0, 0), pivot=(X, 17.5, -3.5))     # their curled tips
    sw.box("gold", (X, 9.2, -4.6), (1, 1, 1), rotation=(22, 0, 0), pivot=(X, 14.5, -3.5))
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


def foot_flat(world):
    """The foot's local x that keeps the sole flat on the ground for a shin at `world` degrees (file convention, + = shin back).
    A kneeling shin (lying back on the ground) keeps its toes tucked under (local 0)."""
    flat = -max(-45.0, min(45.0, world))
    k = ss(45.0, 75.0, abs(world))
    return flat * (1 - k)


def extras(p):
    """Bones that follow others: the tassets ride the thighs, the pauldrons stay on the shoulders when the arm lifts, the feet keep
    their soles flat (plus whatever the clip adds on top: toe-off, heel strike)."""
    p = dict(p)
    hx = p.get("hips", (0,) * 6)[0]
    for s, sz in (("right", 1), ("left", -1)):
        leg = p.get(s + "_leg", (0,) * 6)
        p[s + "_tasset"] = (0.75 * leg[0] if leg[0] < 0 else 0.25 * leg[0], 0, 0.3 * leg[2], 0, 0, 0)
        arm = p.get(s + "_arm", (0,) * 6)
        # the plate rides the shoulder, not the arm: it undoes 80% of the arm's rotation (with Euler offsets alone it still stood
        # up like a shield when the arm went high, seen in the guard and the cleave windup)
        p[s + "_pauldron"] = tuple(counter_rotation(arm[:3], 0.8)) + (0, 0, 0)
        shin = p.get(s + "_shin", (0,) * 6)
        extra = p.get(s + "_foot", (0,) * 6)
        p[s + "_foot"] = (foot_flat(hx + leg[0] + shin[0]) + extra[0], extra[1], -0.6 * leg[2] + extra[2], 0, 0, 0)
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


# ================================================================ secondary motion: pendulums (tabard, belt chain, crown pendants)
def _world(p, *bones):
    """Summed x and z rotation of a chain of bones (a planar approximation of the bone's world tilt, good for hanging parts)."""
    x = sum(p.get(b, (0,) * 6)[0] for b in bones)
    z = sum(p.get(b, (0,) * 6)[2] for b in bones)
    return np.array([x, z], float)


def _tabard_lim(p):
    """The tabard hangs in front of the thighs: a thigh swinging forward pushes it forward (more negative x)."""
    legs = min(p.get("right_leg", (0,) * 6)[0], p.get("left_leg", (0,) * 6)[0])
    return p.get("hips", (0,) * 6)[0] + min(0.0, legs) + 2.0


def _chain_lim(p):
    return p.get("hips", (0,) * 6)[0] + min(0.0, p.get("left_leg", (0,) * 6)[0]) + 6.0


# (bone, parent chain, frequency Hz, damping ratio, upper limit on its world x (it cannot swing back through the leg))
PENDULUMS = (("tabard", ("hips",), 1.6, 0.35, _tabard_lim),
             ("belt_chain", ("hips",), 2.2, 0.22, _chain_lim),
             ("right_pendant", ("hips", "torso", "head", "crown"), 2.6, 0.18, None),
             ("left_pendant", ("hips", "torso", "head", "crown"), 2.4, 0.2, None))


def pendulum_sim(body, length, state=None, loop=False):
    """Each pendulum's world angle W follows straight down (gravity) through a damped spring, held back where it would pass
    through the leg; its local rotation is W minus its parent's tilt. Its pivot is carried by the parent, so a parent's turn
    swings it (the lag is the overlap). Returns (local angles [n+1, k, 2], end state)."""
    cycles = 4 if loop else 1
    n = int(round(length / SIM_DT))
    k = len(PENDULUMS)
    if state is None:
        W = np.zeros((k, 2))
        Wv = np.zeros((k, 2))
    else:
        W, Wv = state[0].copy(), state[1].copy()
    out = np.zeros((n + 1, k, 2))
    for c in range(cycles):
        for st in range(n + 1):
            if c > 0 and st == 0:
                continue
            p = body(st * SIM_DT)
            par = np.array([_world(p, *pd[1]) for pd in PENDULUMS])
            for i, (bone, chain, f, z, lim) in enumerate(PENDULUMS):
                om = 2 * math.pi * f
                acc = -om * om * W[i] - 2 * z * om * Wv[i]
                Wv[i] += acc * SIM_DT
                W[i] += Wv[i] * SIM_DT
                if lim is not None:
                    hi = lim(p)
                    if W[i, 0] > hi:
                        W[i, 0], Wv[i, 0] = hi, min(Wv[i, 0], 0.0)
                out[st, i] = W[i] - par[i]
    if loop:
        drift = out[-1] - out[0]
        out = out - drift[None] * (np.arange(n + 1) / n)[:, None, None]
    return out, (W.copy(), Wv.copy())


HEAD_LAG, HEAD_GAIN = 0.09, 0.5        # the head lags the body's turns and dips by about 2 frames, then catches up


def head_overlap(raw, length, loop, prev=None):
    """The head's overlap: it trails the body's rotation (hips + torso) by HEAD_LAG seconds, half as much. prev = (body, length)
    of the clip played just before (a release's windup), so the lag carries across the seam."""
    def f(t, p):
        tb = t - HEAD_LAG
        if loop:
            q = raw(tb % length)
        elif tb < 0 and prev is not None:
            q = prev[0](max(0.0, prev[1] + tb))
        else:
            q = raw(max(0.0, tb))
        d = _world(q, "hips", "torso") - _world(p, "hips", "torso")
        dy = sum(q.get(b, (0,) * 6)[1] - p.get(b, (0,) * 6)[1] for b in ("hips", "torso"))
        return {"head": (HEAD_GAIN * d[0], HEAD_GAIN * dy, HEAD_GAIN * d[1], 0, 0, 0)}
    return f


# ================================================================ clips from tracks, layers, cape, pendulums and foot lock
LOCK_BONES = ("right_shin", "left_shin", "right_foot", "left_foot")


def foot_lock(geo, p, all_cubes=False):
    """Moves the hips up or down so the lowest point of the legs (or of everything) touches y = 0: planted feet."""
    kp = to_kit(p)
    pc = K.posed_cubes(geo, kp)
    low = min(c[:, 1].min() for b, _k, c in pc if all_cubes or b in LOCK_BONES)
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


def _full(raw, length, loop, prev=None):
    lag = head_overlap(raw, length, loop, prev)

    def f(t):
        p = raw(t)
        return extras(addp(p, lag(t, p)))
    return f


def bake(acts, geo, chained=False, base_cape=None, base_state=None, base_pend=None, pend_state=None):
    """Turns Acts into kit Clips. chained: the acts play one after another (a windup and its release), so the cape and the
    pendulums carry over. Every one-shot that is not held or a windup ends in the idle's secondary pose over its last 0.35 s
    (so it blends into idle without a pop)."""
    clips, state, pstate, prev = [], base_state, pend_state, None
    for a in acts:
        loop = a.loop is True
        full = _full(a.body, a.length, loop, prev if chained else None)
        prev = (a.body, a.length)
        ts, cap, end = cape_sim(full, a.length, a.wind, state, loop)
        pend, pend_end = pendulum_sim(full, a.length, pstate, loop)
        state = end if chained else base_state
        pstate = pend_end if chained else pend_state

        def pose(t, a=a, ts=ts, cap=cap, pend=pend, full=full):
            p = full(t)
            k = min(int(round(t / SIM_DT)), len(ts) - 1)
            c = cap[k].copy()
            q = pend[k].copy()
            if not a.loop and a.loop != "hold_on_last_frame" and not a.name.endswith("_windup"):
                x = ss(a.length - 0.35, a.length, t)
                if base_cape is not None:
                    c = c + (base_cape - c) * x
                if base_pend is not None:
                    q = q + (base_pend - q) * x
            for i, seg in enumerate(CAPE_SEGS):
                p[seg] = (c[i, 0], 0, c[i, 1], 0, 0, 0)
            for i, pd in enumerate(PENDULUMS):
                p[pd[0]] = (q[i, 0], 0, q[i, 1], 0, 0, 0)
            if a.chest is not None:
                p = addp(p, a.chest(t))
            if a.lock:
                p = foot_lock(geo, p, all_cubes=(a.lock == "all"))
            return to_kit(p)
        clips.append(K.Clip(a.name, a.length, a.loop, pose))
    return clips


# ================================================================ pose helpers
def key(name, **over):
    """A solved key pose, with the idle's free left arm where the key leaves it alone, plus extra offsets."""
    p = V(KEY[name])
    if "left_arm" not in p:
        for b in ("left_arm", "left_forearm"):
            p[b] = V(KEY["BASE"])[b]
    return addp(p, V(over)) if over else p


DIP_GAIN = 2.0     # the legs are short (17 units hip to sole): a knee drop players can see needs 25-40 degrees, so dip(12) bends 24


def dip(a, lean=0.45):
    """Knees bend (the hips drop through the foot lock), the chest leans to keep the balance, the head stays level."""
    a = a * DIP_GAIN
    lean = lean * 0.75
    return V({"right_leg": (-a, 0, 0), "left_leg": (-a, 0, 0), "right_shin": (2 * a, 0, 0), "left_shin": (2 * a, 0, 0),
              "torso": (lean * a, 0, 0), "head": (-0.35 * a, 0, 0)})


def K2(name, *adds, **over):
    """A key pose plus offset dicts (dip(...), etc.) plus keyword offsets."""
    p = key(name, **over)
    for a in adds:
        p = addp(p, a)
    return p


def lift(side, t0, t1, h):
    """A step: the foot leaves the ground and comes down again between t0 and t1 (instead of sliding to its new place)."""
    def f(t):
        if t <= t0 or t >= t1:
            return {}
        e = math.sin(math.pi * (t - t0) / (t1 - t0)) ** 2
        return V({side + "_leg": (-h * e, 0, 0), side + "_shin": (1.8 * h * e, 0, 0), side + "_foot": (-0.4 * h * e, 0, 0)})
    return f


def twitch(t0, amps, dur=0.28):
    """A hollow twitch: a snap in about 2 frames, then a fast decay (zero before t0, zero again by t0 + 1.6 dur + 0.1)."""
    def f(t):
        if t <= t0:
            return {}
        x = t - t0
        e = (1 - math.exp(-x / 0.025)) * math.exp(-3.2 * x / dur)
        if x > dur * 1.6:
            e *= max(0.0, 1 - (x - dur * 1.6) / 0.1)
        return {b: tuple(e * a for a in (list(v) + [0] * 6)[:6]) for b, v in amps.items()}
    return f


def hitch(c, w, a):
    """A time warp with a stall: around c (fraction of the clip) the motion catches and slips back by a, then goes on. 0 and 1
    stay fixed, so the seams do not move."""
    def g(u):
        if abs(u - c) >= w:
            return u
        return u - a * math.sin(math.pi * (u - c + w) / (2 * w)) ** 2
    return g


OPEN = 75.0                   # the chest doors' open angle (degrees about their hinges)


def chest_open(x, flutter=0.0):
    a = OPEN * x + flutter
    return V({"right_chest_plate": (0, a, 0), "left_chest_plate": (0, -a, 0)})


def tremble(t, amp, freq=31.0, bones=("torso", "right_arm", "left_arm", "head"), loop=None):
    """A shaking strain layer (charging, holding a heavy weight, rage): different phase per bone. loop = a loop's length: the
    frequencies are rounded to whole cycles per loop so it closes."""
    q = (lambda f: 2 * math.pi * max(1, round(f * loop / (2 * math.pi))) / loop) if loop else (lambda f: f)
    f1, f2, f3 = q(freq), q(freq * 1.3), q(freq * 0.7)
    out = {}
    for k, b in enumerate(bones):
        out[b] = (amp * math.sin(t * f1 + 1.7 * k), amp * 0.6 * math.sin(t * f2 + k), amp * 0.5 * math.sin(t * f3 + 2 * k), 0, 0, 0)
    return out


def layered(tr, *layers):
    def f(t):
        p = tr(t)
        for ly in layers:
            p = addp(p, ly(t))
        return p
    return f


def env(a, b, c, d):
    """0 before a, rising to 1 at b, 1 until c, falling to 0 at d."""
    return lambda t: ss(a, b, t) * (1 - ss(c, d, t))


def shake(amp, a, b, c, d, freq=31.0, bones=("torso", "right_arm", "left_arm", "head")):
    e = env(a, b, c, d)
    return lambda t: {k: tuple(x * e(t) for x in v) for k, v in tremble(t, amp, freq, bones).items()}


def heart(L, beats, strength=1.0):
    """The heart's double beat (it pushes forward a little): `beats` per L seconds so a loop closes."""
    def f(t):
        ph = (t / L * beats) % 1.0
        pulse = math.exp(-((ph - 0.1) / 0.05) ** 2) + 0.6 * math.exp(-((ph - 0.28) / 0.05) ** 2)
        return V({"core": (0, 0, 0, 0, 0.2 * pulse * strength, -0.7 * pulse * strength)})
    return f


HUNCH_POSTURE = V({"torso": (6, 0, 3), "head": (10, 0, 7), "right_item": (5, 0, 0), "left_arm": (6, 0, 4)})


def with_layers(f, *layers):
    def g(t):
        p = f(t)
        for ly in layers:
            p = addp(p, ly(t))
        return p
    return g


# ================================================================ base loops: idle, walk, hit (and the hollow's)
IDLE_L = 6.4


def idle_body(L=IDLE_L):
    """Breathing (two breaths), one slow weight shift from foot to foot (the unloaded knee softens), one glance to his left and
    back, the sword's point drifting a little."""
    base = key("BASE")

    def f(t):
        b = wave(t, L / 2)                           # breath: chest and shoulders rise
        sh = math.sin(2 * math.pi * t / L)           # weight shift: + = onto the right foot
        glance = ss(2.9, 3.5, t) * (1 - ss(4.5, 5.3, t))
        return addp(base, V({
            "hips": (0, 2 * sh, 2.2 * sh, 0.5 * sh, 0, 0),
            "torso": (1.8 * b, 1.2 * wave(t, L, 0.3) - 1.5 * sh, -1.6 * sh),
            "head": (-1.4 * b + 3 * glance, 1.5 * wave(t, L, 0.15) + 16 * glance, 1.2 * sh + 2 * glance),
            "right_arm": (1.6 * b, 0, 1.0 * b), "left_arm": (2.2 * b, 0, -1.4 * b),
            "left_forearm": (-3.5 * wave(t, L / 2, 0.25), 0, 0),
            "right_leg": (-1.5 * max(0, -sh), 0, 0), "right_shin": (5 * max(0, -sh), 0, 0),
            "left_leg": (-1.5 * max(0, sh), 0, 0), "left_shin": (5 * max(0, sh), 0, 0),
            "right_item": (1.6 * wave(t, L, 0.1) + 0.8 * b, 0.8 * sh, 0)}))
    return f


def idle_hollow_body(L=IDLE_L):
    """The hollow: hunched, ragged breathing that never settles into a rhythm, a constant fine tremble, and twitches: the head
    snaps aside, a shoulder jerks, the body lurches and a knee gives, the head ticks twice."""
    calm = idle_body(L)
    tw = [twitch(0.9, {"head": (-12, 20, 12)}), twitch(2.3, {"right_arm": (-6, 0, 10), "torso": (0, -5, -5)}, 0.35),
          twitch(3.7, {"head": (8, -24, -8)}, 0.22),
          twitch(4.55, {"torso": (14, 6, 5), "left_shin": (22, 0, 0), "left_leg": (-9, 0, 0), "head": (8, 0, -6), "right_item": (12, 0, 0)}, 0.5),
          twitch(5.6, {"head": (-6, 10, 6)}, 0.12), twitch(5.78, {"head": (6, -8, -4)}, 0.12)]

    def f(t):
        p = addp(calm(t), HUNCH_POSTURE)
        rag = 1.0 + 0.6 * math.sin(2 * math.pi * t / L * 3 + 0.7) * math.sin(2 * math.pi * t / L)
        p = addp(p, V({"torso": (1.2 * rag * wave(t, L / 3), 0, 0)}))
        p = addp(p, tremble(t, 0.45, 23.0, loop=L))
        for w in tw:
            p = addp(p, w(t))
        return p
    return f


WALK_L = 1.2


def walk_body(L=WALK_L, hollow=False):
    """A heavy armoured walk: the hips rise and fall and sway over the planted foot, the heel strikes (toes up) and the back foot
    rolls off its toes, the chest counter-turns, the free arm swings, the sword rides low and bounces after each footfall."""
    base = key("BASE")

    def f(t):
        s = wave(t, L)                                      # +1: right leg forward
        thigh = 27.5 * s                                   # its stride matches walk_speed 2.74 blocks/s (no sliding)
        knee_r = 30 * max(0.0, wave(t, L, 0.5 - 0.12))      # the back leg folds as it swings through
        knee_l = 30 * max(0.0, wave(t, L, -0.12))
        plant = max(0.0, -wave(t, L / 2, 0.05))            # the weight lands twice a cycle: a heavy dip
        land = max(0.0, -wave(t, L / 2, 0.14))             # the sword's bounce, a little after the step
        heel_r = max(0.0, wave(t, L, 0.02)) ** 3            # right heel strike as the leg reaches forward
        heel_l = max(0.0, -wave(t, L, 0.02)) ** 3
        toe_r = max(0.0, wave(t, L, 0.5 + 0.16)) ** 4       # the trailing foot rolls off its toes
        toe_l = max(0.0, wave(t, L, 0.16)) ** 4
        p = addp(base, V({"hips": (0, 7 * s, 2.5 * s, 0.45 * s, 0, 0), "torso": (3 + 3 * plant, -9 * s, -2.5 * s),
                          "head": (-3 - 2 * plant, 6 * s, 2 * s),
                          "right_leg": (-thigh, 0, -5), "left_leg": (thigh, 0, 5), "right_shin": (knee_r - 8, 0, 0),
                          "left_shin": (knee_l - 4, 0, 0), "right_foot": (-10 * heel_r + 16 * toe_r, 0, 0),
                          "left_foot": (-10 * heel_l + 16 * toe_l, 0, 0),
                          "left_arm": (-18 * s, 0, 2), "left_forearm": (-8 - 10 * max(0, -s), 0, 0),
                          "right_arm": (7 * s - 6, 0, 0), "right_item": (-16 - 4 * plant - 4 * land + 4 * s, 0, 0)}))
        if hollow:
            # a dragging limp: the left step lands hard and the body lurches over it, the head lolls
            lurch = max(0.0, wave(t, L, 0.62)) ** 6
            p = addp(p, addp(HUNCH_POSTURE, V({"torso": (6 * lurch, 4 * lurch, 6 * lurch), "head": (8 * lurch, -6 * lurch, 9 * lurch),
                                               "left_shin": (10 * lurch, 0, 0), "right_item": (6 * lurch, 0, 0)})))
            p = addp(p, tremble(t, 0.4, 23.0, loop=L))
        return p
    return f


def flinch(scale=1.0):
    s = scale
    return key("BASE", torso=(-14 * s, 8 * s, -5 * s), head=(-16 * s, -6 * s, 0), right_arm=(10 * s, 0, 14 * s),
               left_arm=(10 * s, 0, -16 * s), left_forearm=(-20 * s, 0, 0), right_item=(-10 * s, 0, 0),
               right_shin=(8 * s, 0, 0), left_shin=(12 * s, 0, 0), right_leg=(-4 * s, 0, 0), left_leg=(-6 * s, 0, 0))


def acts_base(hollow=False):
    """idle, walk and hit (the phase-3 variants: hunched, twitching, the chest open and the heart beating fast)."""
    sfx = "_hollow" if hollow else ""

    def chest_for(L, beats):
        if not hollow:
            return None
        return lambda t: addp(chest_open(1.0, 2.0 * wave(t, L / beats, 0.3)), heart(L, beats, 1.3)(t))
    B = key("BASE")
    if hollow:
        H = addp(B, HUNCH_POSTURE)
        hit = layered(track([(0, H, "io"), (0.05, addp(flinch(1.4), HUNCH_POSTURE), "snap"), (0.2, addp(flinch(0.5), HUNCH_POSTURE), "out"),
                             (0.3, addp(H, V({"torso": (5, 0, 0)})), "io"), (0.55, H, "io")]),
                      twitch(0.28, {"head": (-10, 18, 10)}, 0.1))
        idle, walk = idle_hollow_body(), walk_body(WALK_L, True)
    else:
        hit = track([(0, B, "io"), (0.06, flinch(), "snap"), (0.22, addp(B, V({"torso": (4, 0, 0), "head": (3, 0, 0)})), "out"),
                     (0.55, B, "io")])
        idle, walk = idle_body(), walk_body()
    return [Act("idle" + sfx, IDLE_L, True, idle, chest=chest_for(IDLE_L, 9 if hollow else 4)),
            Act("walk" + sfx, WALK_L, True, walk, wind=lambda t: (12 + 3 * wave(t, 0.6, 0.2), 2 * wave(t, 1.2)), chest=chest_for(WALK_L, 2)),
            Act("hit" + sfx, 0.55, False, hit, wind=lambda t: (4 + 10 * ss(0.05, 0.15, t) * (1 - ss(0.15, 0.4, t)), 0),
                chest=(lambda t: chest_open(1.0, 16 * math.sin(t * 30) * (1 - ss(0, 0.4, t)))) if hollow else None)]


# ================================================================ abilities
# Windup lengths are the abilities' telegraphs in hollow_king.json (ticks / 20); the fight's animator stretches a windup to its
# telegraph anyway, but at its own length every frame plays as authored. The damage of cleave, beam, summon and the shockwave lands
# on the release's first frame, so those windups END at the contact (the strike's last frames are in the windup) and the release
# is the follow-through. Dash and leap push off on the release's first frame, so their windups end fully loaded.
WIND = {"cleave": 0.9, "cleave_hollow": 0.75, "lunge": 0.8, "lunge_hollow": 0.7, "slam": 1.2, "slam_hollow": 1.2, "guard": 0.5,
        "summon": 1.5, "beam": 1.3, "beam_hollow": 1.1, "shake": 1.5, "shake_hollow": 1.2, "teleport": 0.8, "kingsfall": 1.3}


def _hollow_w(w0, wl, tws):
    g = hitch(0.52, 0.12, 0.07)

    def f(t):
        p = addp(w0(wl * g(t / wl)), HUNCH_POSTURE)
        for tw in tws:
            p = addp(p, tw(t))
        return addp(p, tremble(t, 0.35, 23.0))
    return f


def _hollow_r(r0, tws):
    def f(t):
        p = addp(r0(t), HUNCH_POSTURE)
        for tw in tws:
            p = addp(p, tw(t))
        return p
    return f


def ability(name, rel_len, wind_keys, rel_keys, wind_layers=(), rel_layers=(), wind_wind=None, rel_wind=None, hollow=False,
            chest_always=False):
    """A windup and its release. Their keys share the pose at the seam (the windup's last key is the release's first). Wind keys
    are given at fractions 0..1 of the windup (scaled to the telegraph), wind layers in the same fractions; release keys in
    seconds. The hollow variant is hunched, stalls once in its windup (a hitch: the motion catches and slips back) and twitches;
    its chest is open."""
    sfx = "_hollow" if hollow else ""
    wl = WIND.get(name + sfx, WIND[name])
    w = layered(track([(u * wl, p, e) for u, p, e in wind_keys]), *[(lambda ly: (lambda t: ly(t / wl)))(ly) for ly in wind_layers])
    r = layered(track(rel_keys), *rel_layers)
    if hollow:
        side = -1 if len(name) % 2 else 1
        w = _hollow_w(w, wl, [twitch(wl * 0.3, {"head": (-8, 14 * side, 8)}, 0.12),
                              twitch(wl * 0.62, {"right_arm": (-5, 0, 6), "torso": (3, -4, 0)}, 0.14)])
        r = _hollow_r(r, [twitch(min(rel_len * 0.55, rel_len - 0.5), {"head": (8, -16 * side, -8), "left_arm": (8, 0, -8)}, 0.12)])
    ch = (lambda t: chest_open(1.0)) if (hollow or chest_always) else None
    return [Act(name + sfx + "_windup", wl, False, w, wind=wind_wind, chest=ch),
            Act(name + sfx + "_release", rel_len, False, r, wind=rel_wind, chest=ch)]


def ability_acts(hollow=False, only=None):
    B = key("BASE")
    A = []
    want = lambda n: only is None or n in only
    if want("cleave"):
        # anticipation: a small forward settle, then the shoulder and arm pull back as the knees drop and the hips coil; the strike
        # starts in the windup's last frames and meets the target at the seam; the release carries past, the left foot steps
        # to catch the weight, and he recovers
        wind = K2("CLEAVE_WIND", dip(12))
        contact = addp(mixp(key("CLEAVE_WIND"), key("CLEAVE_MID"), 0.6), dip(9))
        A += ability("cleave", 0.9,
                     [(0, B, "io"), (0.13, key("BASE", torso=(4, 0, 0), right_item=(6, 0, 0)), "io"), (0.5, wind, "out"),
                      (0.8, addp(wind, V({"torso": (2, 6, 0), "hips": (0, 4, 0)})), "io"), (1.0, contact, "in")],
                     [(0, contact, "io"), (0.07, K2("CLEAVE_MID", dip(11)), "lin"), (0.22, K2("CLEAVE_END", dip(9), torso=(4, -8, 0)), "out"),
                      (0.42, K2("CLEAVE_END", dip(6), torso=(2, 4, 0)), "io"), (0.9, B, "io")],
                     wind_layers=[shake(0.8, 0.62, 0.72, 0.84, 0.88)], rel_layers=[lift("left", 0.0, 0.2, 6)],
                     rel_wind=lambda t: (6 + 25 * env(0.0, 0.15, 0.3, 0.6)(t), -20 * env(0.03, 0.2, 0.35, 0.7)(t)), hollow=hollow)
    if want("lunge"):
        # the dash: the body rises a hair, then sinks: knees drop, weight back, sword drawn back; boom: the back leg drives, the body
        # flies forward in the thrust, lands on the front knee (compress), overshoots and comes back
        # the chamber: sword drawn back low at his right hip, its point toward the target (it stays in view), shoulders turned
        # 20 degrees (not the solved key's 45: from the side that hid the blade behind his back for the whole windup)
        load = K2("LUNGE_WIND", dip(20))
        load.update(V({"hips": (0, 10, 0, 0, load["hips"][4], 0), "torso": (12, 10, 0), "right_arm": (34, 0, 12), "right_forearm": (-62, 0, 0),
                       "right_item": (30, 0, 0)}))
        A += ability("lunge", 0.9,
                     [(0, B, "io"), (0.12, key("BASE", torso=(-4, 0, 0), right_leg=(3, 0, 0), left_leg=(3, 0, 0)), "io"),
                      (0.55, load, "out"), (0.85, addp(load, dip(6)), "io"), (1.0, addp(load, dip(9)), "io")],
                     [(0, addp(load, dip(9)), "io"), (0.05, addp(mixp(addp(load, dip(9)), key("LUNGE_HIT"), 0.4), V({"right_foot": (20, 0, 0)})), "in"),
                      (0.13, K2("LUNGE_HIT", right_shin=(-8, 0, 0)), "out"),
                      (0.3, K2("LUNGE_HIT", torso=(5, 0, 0), left_shin=(8, 0, 0)), "lin"),
                      (0.42, K2("LUNGE_HIT", dip(8), torso=(9, 0, 0)), "out"), (0.6, K2("LUNGE_HIT", torso=(-2, 0, 0)), "io"),
                      (0.9, B, "io")],
                     wind_layers=[shake(0.6, 0.6, 0.72, 0.92, 1.0)],
                     rel_wind=lambda t: (6 + 45 * env(0.0, 0.1, 0.3, 0.7)(t), 0), hollow=hollow)
    if want("slam"):
        # the leap: a rise, a dip to bring the sword up, then the deep crouch; boom: legs drive (release frame 0, toes last off the
        # ground), the body tucks in the air with the sword high, the sword comes down as he falls, impact at about 1 s (when the
        # leap lands): a hard compress, a shudder, and he rises
        load = K2("SLAM_WIND", dip(18))
        A += ability("slam", 1.7,
                     [(0, B, "io"), (0.12, key("BASE", torso=(-3, 0, 0)), "io"), (0.4, K2("BASE", dip(14), right_item=(10, 0, 0)), "io"),
                      (0.72, K2("SLAM_WIND", dip(10)), "out"), (0.9, load, "io"), (1.0, addp(load, dip(3)), "io")],
                     [(0, addp(load, dip(3)), "io"), (0.08, K2("SLAM_WIND", torso=(-6, 0, 0), right_foot=(28, 0, 0), left_foot=(28, 0, 0)), "snap"),
                      (0.3, K2("SLAM_WIND", torso=(-10, 0, 0), right_leg=(-40, 0, 0), right_shin=(70, 0, 0), left_leg=(-35, 0, 0),
                               left_shin=(60, 0, 0)), "out"),
                      (0.62, K2("SLAM_WIND", torso=(-14, 0, 0), right_arm=(-12, 0, 0), right_item=(-10, 0, 0), right_leg=(-12, 0, 0),
                                right_shin=(22, 0, 0), left_leg=(-18, 0, 0), left_shin=(26, 0, 0)), "io"),
                      (0.97, K2("SLAM_HIT", dip(16)), "in"), (1.12, K2("SLAM_HIT", dip(18), torso=(5, 0, 0)), "io"),
                      (1.35, K2("SLAM_HIT", dip(6)), "io"), (1.7, B, "io")],
                     wind_layers=[shake(0.8, 0.88, 0.94, 0.98, 1.0)], rel_layers=[shake(1.8, 0.94, 0.96, 1.02, 1.2, 45)],
                     wind_wind=lambda t: (4 - 6 * env(0.25, 0.7, 1.0, 1.2)(t), 0),
                     rel_wind=lambda t: (-8 + 22 * env(0.0, 0.1, 0.25, 0.4)(t) + 40 * env(0.9, 0.97, 1.0, 1.4)(t), 0), hollow=hollow)
    if want("shake"):
        # shake_off: he braces (knees down, shoulders up, arms in), the strain builds, he coils a little to the right; then
        # wrenches his whole body left, right, left (stepping to keep his feet) and settles
        brace = addp(key("BASE", torso=(14, 0, 0), head=(12, 0, 0), right_arm=(-10, 0, -8), left_arm=(-25, 0, 18), left_forearm=(-40, 0, 0)),
                     dip(14, 0.2))
        coil = addp(brace, V({"torso": (0, 12, 0), "hips": (0, 5, 0)}))
        twist = lambda d: addp(key("BASE", hips=(0, 10 * d, 0), torso=(-4, 32 * d, -10 * d), head=(-10, -12 * d, 6 * d),
                                   right_arm=(-20, 0, 30), left_arm=(-20, 0, -35)), dip(6, 0.1))
        A += ability("shake", 1.1,
                     [(0, B, "io"), (0.2, K2("BASE", dip(6)), "io"), (0.55, brace, "out"), (0.85, brace, "io"), (1.0, coil, "in")],
                     [(0, coil, "io"), (0.1, twist(-1), "snap"), (0.32, twist(1), "lin"), (0.55, twist(-0.8), "lin"),
                      (0.75, twist(0.3), "out"), (1.1, B, "io")],
                     wind_layers=[shake(1.0, 0.45, 0.7, 0.92, 1.0)], rel_layers=[lift("right", 0.12, 0.3, 5), lift("left", 0.36, 0.55, 5)],
                     rel_wind=lambda t: (6 + 30 * env(0.05, 0.2, 0.6, 0.9)(t), 35 * math.sin(t * 14) * env(0.05, 0.15, 0.6, 0.9)(t)),
                     hollow=hollow)
    if want("beam"):
        # beam: the feet set wide (a step), the sword comes up to aim, the strain builds; on the release's first frame the beam fires:
        # the body kicks back against it, braced, shaking, then lowers
        aim = K2("BEAM_AIM", dip(10))
        A += ability("beam", 1.2,
                     [(0, B, "io"), (0.15, K2("BASE", dip(6)), "io"), (0.5, aim, "out"), (0.85, addp(aim, V({"head": (4, 0, 0)})), "io"),
                      (1.0, addp(aim, dip(3)), "io")],
                     [(0, addp(aim, dip(3)), "io"),
                      (0.06, K2("BEAM_FIRE", dip(15), torso=(-12, 0, 0), head=(-10, 0, 0), right_arm=(-10, 0, 0), right_item=(-8, 0, 0),
                                hips=(-4, 0, 0)), "snap"),
                      (0.3, K2("BEAM_FIRE", dip(14)), "io"), (0.8, K2("BEAM_FIRE", dip(12), torso=(2, 0, 0)), "io"),
                      (1.2, B, "io")],
                     wind_layers=[lambda u: {k: tuple(x * ss(0.4, 0.9, u) * (1 - ss(0.96, 1.0, u)) for x in v)
                                             for k, v in tremble(u * 1.3, 1.2, 40).items()}, lift("left", 0.12, 0.42, 6)],
                     rel_layers=[shake(1.0, 0.04, 0.1, 0.7, 0.85, 37)],
                     wind_wind=lambda t: (4 + 6 * ss(0.4, 1.0, t), 3 * math.sin(t * 13) * ss(0.4, 1.0, t)),
                     rel_wind=lambda t: (4 + 20 * env(0.0, 0.08, 0.7, 1.1)(t), 4 * math.sin(t * 11) * env(0.0, 0.1, 0.7, 1.1)(t)),
                     hollow=hollow)
    if hollow:
        return A
    if want("guard"):
        guard = K2("GUARD", dip(10))
        A += ability("guard", 1.2,
                     [(0, B, "io"), (0.16, K2("BASE", dip(6)), "io"), (0.62, guard, "snap"), (1.0, addp(guard, dip(2)), "io")],
                     [(0, addp(guard, dip(2)), "io"), (0.1, addp(guard, V({"torso": (-3, 0, 0)})), "out"), (0.8, addp(guard, dip(3)), "io"),
                      (1.2, B, "io")],
                     rel_layers=[shake(0.7, 0.1, 0.2, 0.7, 0.9, 24)], rel_wind=lambda t: (6, 0))
    if want("summon"):
        # summon: the head bows and the knees drop, then he rises with the sword to the sky (the call, straining); the last frames
        # drive it down onto one knee and into the stone (the plant is the release's first frame: the court answers)
        sky = key("SKY", head=(-5, 0, 0))
        A += ability("summon", 1.2,
                     [(0, B, "io"), (0.17, K2("BASE", dip(12), head=(10, 0, 0)), "io"), (0.5, sky, "out"),
                      (0.8, addp(sky, V({"torso": (-4, 0, 0), "head": (-4, 0, 0)})), "io"),
                      (0.88, addp(mixp(key("SKY"), key("PLANT"), 0.25), V({"torso": (-3, 0, 0)})), "io"), (1.0, key("PLANT"), "in")],
                     [(0, key("PLANT"), "io"), (0.08, key("PLANT", torso=(6, 0, 0), head=(8, 0, 0)), "snap"), (0.7, key("PLANT", head=(4, 0, 0)), "io"),
                      (1.2, B, "io")],
                     wind_layers=[shake(0.9, 0.55, 0.65, 0.8, 0.86)], rel_layers=[shake(1.6, 0.0, 0.04, 0.1, 0.35, 45)],
                     wind_wind=lambda t: (4 + 8 * env(0.5, 1.0, 1.1, 1.5)(t), 6 * math.sin(t * 5) * ss(0.6, 1.2, t)),
                     rel_wind=lambda t: (4 + 25 * env(0.0, 0.08, 0.2, 0.8)(t), 0))
    return A


def hollow_only_acts():
    """Phase 3 only, so the chest is open in the plain names: teleport and kingsfall. Both hunched, both twitch."""
    B = addp(key("BASE"), HUNCH_POSTURE)
    A = []
    # teleport: a rise (counter-move), then the knees drop deep into a crouch, the ghost-fire gathering (tremble); the release starts
    # where he lands behind you: a hard compress on landing, then he rises with the sword ready (the cleave follows)
    crouch = addp(key("CROUCH"), dip(4, 0.1))
    A += ability("teleport", 0.8,
                 [(0, B, "io"), (0.18, key("BASE", torso=(-6, 0, 0), head=(-6, 0, 0)), "io"), (0.65, crouch, "out"),
                  (1.0, addp(crouch, dip(4, 0.1)), "io")],
                 [(0, addp(crouch, dip(4, 0.1)), "io"), (0.06, addp(crouch, dip(9, 0.3)), "snap"),
                  (0.35, addp(key("BASE", torso=(10, 0, 0), right_item=(-8, 0, 0)), dip(6)), "out"), (0.8, B, "io")],
                 wind_layers=[shake(1.0, 0.55, 0.8, 0.95, 1.0)], chest_always=True,
                 wind_wind=lambda t: (4 + 30 * ss(0.2, 0.7, t), 10 * math.sin(t * 9) * ss(0.2, 0.7, t)),
                 rel_wind=lambda t: (30 * (1 - ss(0.0, 0.45, t)) + 4, 0))
    # kingsfall: the knees drop, then he rises tall with the sword overhead (arched back, up on his toes), holds, and brings it
    # down: the impact is the release's first frame (the shockwave); he compresses into it, shudders and rises
    top = addp(key("KF_WIND"), V({"right_foot": (18, 0, 0), "left_foot": (18, 0, 0)}))
    hitp = addp(key("KF_HIT"), dip(2, 0.1))
    A += ability("kingsfall", 1.4,
                 [(0, B, "io"), (0.15, K2("BASE", dip(14)), "io"), (0.55, top, "out"), (0.8, addp(top, V({"torso": (-3, 0, 0)})), "io"),
                  (0.9, mixp(key("KF_WIND"), key("KF_HIT"), 0.35), "in"), (1.0, hitp, "snap")],
                 [(0, hitp, "io"), (0.07, addp(hitp, V({"torso": (7, 0, 0), "head": (6, 0, 0)})), "snap"),
                  (0.6, addp(hitp, V({"torso": (4, 0, 0)})), "io"), (1.4, B, "io")],
                 wind_layers=[shake(1.2, 0.62, 0.72, 0.8, 0.86)], rel_layers=[shake(2.2, 0.0, 0.03, 0.1, 0.45, 45)], chest_always=True,
                 wind_wind=lambda t: (4 - 8 * env(0.3, 1.0, 1.15, 1.3)(t), 0),
                 rel_wind=lambda t: (-4 + 45 * env(0.0, 0.06, 0.12, 0.9)(t), 0))
    for a in A:
        tws = ([twitch(0.32, {"head": (-8, 16, 8)}, 0.12)] if a.name.endswith("_windup") else [twitch(0.6, {"head": (6, -14, -6)}, 0.12)])
        a.body = with_layers(a.body, *tws)
    return A


# ================================================================ phase entries and death
def phase_acts():
    B = key("BASE")
    sweep = key("BASE", right_arm=(0, 0, 14), right_item=(-6, 8, 0), torso=(0, 6, 0))
    # the duel: a small dip, the sword raised before the visor (salute), the head bows, rises, the sword sweeps down and out to the
    # side, carries past and settles
    duel = track([(0, B, "io"), (0.25, K2("BASE", dip(6)), "io"), (0.7, key("SALUTE"), "out"), (0.95, key("SALUTE", head=(16, 0, 0)), "io"),
                   (1.35, key("SALUTE", head=(-2, 0, 0)), "io"), (1.7, addp(sweep, V({"right_item": (-4, 6, 0), "torso": (0, 3, 0)})), "in"),
                   (1.95, sweep, "out"), (2.6, B, "io")])
    # the court: the head bows and the knees drop, he rises with the sword to the sky (the call, shaking), lowers
    court = layered(track([(0, B, "io"), (0.42, K2("BASE", dip(14), head=(14, 0, 0)), "io"), (0.95, key("SKY", torso=(-4, 0, 0)), "out"),
                           (1.15, key("SKY"), "io"), (2.0, key("SKY", head=(-6, 0, 0)), "io"), (2.8, B, "io")]),
                    shake(1.4, 1.0, 1.15, 1.8, 2.0, 27, ("head", "torso", "left_arm")))
    # the hollow: struck from inside (a hunch), convulsions, the chest and head drop low (anticipation), then the roar explodes up and
    # the doors burst open, swing past and settle
    hollow = layered(track([(0, B, "io"), (0.25, key("HUNCH"), "snap"), (1.0, key("HUNCH", torso=(6, 0, -6)), "io"),
                            (1.4, K2("HUNCH", dip(10), torso=(10, 0, -4), head=(10, 0, 0)), "io"),
                            (1.62, key("ROAR", torso=(-6, 0, 0)), "out"), (1.85, key("ROAR"), "io"), (2.5, key("ROAR", head=(-4, 0, 0)), "io"),
                            (3.2, B, "io")]),
                     shake(2.4, 0.25, 0.45, 1.1, 1.3, 23), shake(1.6, 1.7, 1.8, 2.3, 2.5, 33, ("head", "torso")),
                     twitch(0.6, {"head": (-10, 20, 12)}, 0.18), twitch(0.95, {"right_arm": (-8, 0, 10)}, 0.2))

    def hollow_chest(t):
        rattle = 9 * math.sin(t * 47) * env(0.35, 0.55, 1.3, 1.45)(t)        # the doors strain against the fire inside
        burst = eo(1.45, 1.62, t)                                            # they burst open with the roar...
        over = 22 * math.sin((t - 1.62) * 14) * math.exp(-(t - 1.62) * 5) if t > 1.62 else 0   # ...swing past and settle
        return addp(chest_open(burst, rattle * (1 - burst) + over), heart(3.2, 4)(t) if t > 1.6 else {})
    return [Act("phase_enter_duel", 2.6, False, duel, wind=lambda t: (4, 0)),
            Act("phase_enter_court", 2.8, False, court, wind=lambda t: (4 + 10 * env(0.5, 1.0, 1.9, 2.4)(t), 8 * math.sin(t * 6) * env(1.0, 1.2, 1.8, 2.2)(t))),
            Act("phase_enter_hollow", 3.2, False, hollow, chest=hollow_chest,
                wind=lambda t: (4 + 38 * env(1.45, 1.65, 1.9, 2.8)(t), 0))]


def death_act():
    B = key("BASE")
    recoil = key("BASE", torso=(-22, 10, -6), head=(-24, -8, 0), right_arm=(14, 0, 22), left_arm=(14, 0, -26), left_forearm=(-30, 0, 0),
                 right_item=(-14, 0, 0))
    stagger = key("BASE", torso=(6, -6, 8), head=(10, 0, 0), right_leg=(-20, 0, 6), right_shin=(30, 0, 0), left_leg=(8, 0, -4),
                  left_shin=(12, 0, 0), right_item=(14, 0, 0))
    buckle = addp(stagger, dip(22, 0.5))
    body = layered(track([(0, B, "io"), (0.12, recoil, "snap"), (0.5, stagger, "io"), (0.85, buckle, "in"), (1.2, key("KNEEL"), "snap"),
                          (1.32, key("KNEEL", torso=(6, 0, 0), head=(6, 0, 0)), "out"), (1.6, key("KNEEL"), "io"),
                          (2.5, key("KNEEL", head=(8, 0, 0)), "io"), (2.85, key("KNEEL", head=(2, 0, 0), torso=(-3, 0, 0)), "io"),
                          (3.5, key("SLUMP"), "in"), (3.68, key("SLUMP", torso=(5, 0, 0)), "out"), (4.0, key("SLUMP"), "io")]),
                   lift("right", 0.3, 0.6, 8))

    def chest(t):
        beat = heart(1.0, 1)(t) if t < 2.4 else addp({}, heart(1.6, 1)(t), 1 - ss(2.6, 3.4, t))      # the heartbeat slows and stops
        droop = ss(2.9, 3.7, t)
        return addp(chest_open(1.0 - 0.18 * droop), addp(beat, V({"core": (0, 0, 0, 0, -1.0 * droop, 0.6 * droop)})))
    return Act("death", 4.0, "hold_on_last_frame", body, chest=chest, lock="all",
               wind=lambda t: (4 - 8 * env(0.0, 0.2, 0.4, 0.7)(t) + 20 * env(1.1, 1.25, 1.4, 2.2)(t), 0))


def build():
    M = build_model()
    M.paint()
    geo = M.to_geo_bones()
    idle_a = acts_base()[0]
    full = _full(idle_a.body, idle_a.length, True)
    # the cape's and the pendulums' state at the idle's first frame: every one-shot starts from it and ends in it
    _ts, cap, _st = cape_sim(full, idle_a.length, idle_a.wind, None, True)
    base_cape = cap[0]
    _ts, _cap, base_state = cape_sim(full, idle_a.length * 4, idle_a.wind, None, False)
    pend, _pe = pendulum_sim(full, idle_a.length, None, True)
    base_pend = pend[0]
    _pend, pend_state = pendulum_sim(full, idle_a.length * 2, None, False)
    kw = dict(base_cape=base_cape, base_state=base_state, base_pend=base_pend, pend_state=pend_state)
    clips = []
    clips += bake(acts_base(), geo, **kw)
    clips += bake(acts_base(True), geo, **kw)
    clips += bake(phase_acts(), geo, **kw)
    clips += bake([death_act()], geo, **kw)
    for group in (ability_acts(), ability_acts(True), hollow_only_acts()):
        for k in range(0, len(group), 2):
            clips += bake(group[k:k + 2], geo, chained=True, **kw)
    court = [c for c in clips if c.name == "phase_enter_court"][0]
    clips.append(K.Clip("phase_enter", court.length, False, court.pose))       # the default phase entry is the court's
    return M, clips, META
