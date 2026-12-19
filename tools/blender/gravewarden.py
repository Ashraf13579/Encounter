"""The Gravewarden (0.6): a skeletal halberd-bearer mini-boss, built from the biped template (biped_template's clip builders and
biped_kit) to prove it, as the Ash Warg proved the quadruped one. Tall and thin, no cape: a rusted half-helm, a rag loincloth, a
green soul-fire in the ribs (the weak point), a long two-handed halberd. Two abilities: a sweep (a wide horizontal cut) and a chop
(an overhead blow into the ground).

  python tools/blender/pose_solver.py gravewarden          solves the key poses (paste the KEY it prints below)
  python tools/blender/make_boss.py gravewarden --strips side,front34     gates, strips; --ship . to ship

Its parts: 1. META + DIMS, 2. look (STYLES), 3. the model, 4. key poses (solved), 5. Params, 6. clips, 7. build. About 320 lines.
"""
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import encounter_kit as K  # noqa: E402
from encounter_kit import ss, wave  # noqa: E402
import biped_kit as B  # noqa: E402
import biped_template as T  # noqa: E402
from hollow_king import blotch, grid  # noqa: E402  (shared painter noise)

# ================================================================ 1. what it is
META = {"body": "biped", "scale": 1.0, "id": "gravewarden", "glow_bones": ["head", "core", "cape", "right_item"]}

# ================================================================ 2. look
def bone_paint(w, h, face, rng):
    """Old bone: ivory with soft brown stains, darker toward the ends, a few hairline cracks."""
    i, j = grid(w, h)
    b = blotch(w, h, rng, 3)
    v = j / max(h - 1, 1)
    idx = 2.8 + 0.45 * b - 0.5 * np.abs(v - 0.5) + 0.1 * rng.uniform(-1, 1, (h, w))
    crack = rng.uniform(0, 1, (h, w)) < 0.04
    return idx - 1.4 * crack


def rust(w, h, face, rng):
    b = blotch(w, h, rng, 2)
    pit = rng.uniform(0, 1, (h, w)) < 0.12
    return 2.0 + 0.9 * b - 0.8 * pit + 0.15 * rng.uniform(-1, 1, (h, w))


def rag(w, h, face, rng):
    i, j = grid(w, h)
    b = blotch(w, h, rng, 2)
    idx = 2.0 + 0.6 * b + 0.3 * np.sin(i * 1.7 + rng.uniform(0, 6)) - 0.5 * (j / max(h - 1, 1))
    if h >= 4 and face in K.SIDE:
        idx[h - 1, :] -= 2.0 * (rng.uniform(0, 1, w) < 0.45)                       # torn hem
    return idx


def wood(w, h, face, rng):
    i, j = grid(w, h)
    return 2.0 + 0.5 * np.sin(j * 0.9 + 2 * blotch(w, h, rng, 3)) + 0.1 * rng.uniform(-1, 1, (h, w))


STYLES = {
    "bone": K.Style(["#4a4234", "#7d725c", "#b3a888", "#d9d0b4", "#f4efdc"], "trim", painter=bone_paint),
    "dark": K.Style(["#0d0c0a", "#1c1a16", "#2e2a23", "#433d33", "#5a5345"], "dark"),
    "iron": K.Style(["#24140c", "#4a2a16", "#6e4325", "#8f6a4c", "#b49880"], "metal", painter=rust),
    "rag": K.Style(["#141612", "#262b22", "#384031", "#4c5642", "#667058"], "cloth", painter=rag),
    "wood": K.Style(["#1c120a", "#33210f", "#4d3319", "#664627", "#82603a"], "dark", painter=wood),
    "edge": K.Style(["#2c3134", "#545c61", "#7d878d", "#aab4ba", "#dfe6ea"], "metal"),
    "soul": K.Style(["#0f4a1c", "#1f8a33", "#4fd35f", "#a8f5a0", "#f0fff0"], "glow", glow=1.0),
    "soulrim": K.Style(["#0c3216", "#134a22", "#1d6630", "#2a8040", "#38994f"], "glow", glow=1.0),   # C139: a faint glow, the rim
}

# ================================================================ 3. the model (file coordinates: front is -z, his right is -x)
HIP_Y, SHOULDER_Y = 31, 51


def build_model():
    M = K.Model(META["id"], STYLES, seed=23)
    M.bone("root", None, (0, 0, 0))
    hips = M.bone("hips", "root", (0, HIP_Y, 0))
    hips.box("bone", (0, 31, 0), (9, 4, 5))                                       # pelvis
    hips.box("iron", (0, 33.5, 0), (10, 1, 6))                                    # a rusted belt
    hips.box("iron", (-4.5, 30.5, -3), (4, 5, 1), rotation=(-10, 0, 8), pivot=(-4.5, 33, -3))   # one tasset left on the belt
    front = M.bone("loincloth", "hips", (0, 33, -3))
    front.box("rag", (0, 27, -3.5), (6, 12, 1))
    back = M.bone("loincloth_back", "hips", (0, 33, 3))
    back.box("rag", (0, 26, 3.5), (8, 14, 1))

    leg = M.bone("right_leg", "hips", (-3, 30, 0))
    leg.box("bone", (-3, 23, 0), (2, 14, 2))                                     # femur
    leg.box("bone", (-3, 29.5, 0), (3, 3, 3))                                    # hip joint
    leg.box("bone", (-3, 16, -0.5), (3, 2, 3))                                   # knee
    shin = M.bone("right_shin", "right_leg", (-3, 16, 0))
    shin.box("bone", (-3, 9, 0), (2, 14, 2))
    shin.box("iron", (-3, 11, -1.5), (3, 6, 1))                                  # a greave scrap
    foot = M.bone("right_foot", "right_shin", (-3, 2, 0))
    foot.box("bone", (-3, 1, -1), (3, 2, 6))

    torso = M.bone("torso", "hips", (0, 33, 0))
    torso.box("bone", (0, 41, 1), (2, 16, 2))                                    # spine
    for y, wdt in ((40, 8), (42.5, 10), (45, 11), (47.5, 11)):
        torso.box("bone", (0, y, 0), (wdt, 1, 6))                                # ribs
    torso.box("bone", (0, 45, -3), (2, 8, 1))                                    # sternum
    torso.box("bone", (0, 50, 0.5), (14, 2, 3))                                  # collarbones
    torso.box("iron", (7, 51.5, 0.5), (5, 2, 6))                                 # a rusted pauldron (his left) ...
    torso.box("iron", (7.5, 49.5, 0.5), (4, 2, 5), tone=-0.2)                    # ... with a lame under it
    torso.box("iron", (-7, 51.5, 0.5), (4, 1, 5), tone=-0.3)                     # and a broken one on the right
    cloak = M.bone("cape", "torso", (0, 50, 3))                                  # the grave-cloak: tattered, on a spring
    cloak.box("rag", (0, 39, 3.5), (13, 22, 1), paint={"south": [cloak_tears]}, face_style={"north": "dark"})
    cloak.box("rag", (0, 50, 2.5), (14, 2, 3))                                   # its gathered top on the shoulders
    cloak.box("soul", (0, 27, 3.5), (13, 2, 1))                                  # C138, C139: a soul-lit hem, so the cloak reads at night
    for sx in (-1, 1):
        cloak.box("soulrim", (sx * 6.5, 39, 3.5), (1, 20, 1))                    # and faint edges down both sides
    core = M.bone("core", "torso", (0, 44, 0))
    core.box("soul", (0, 44, 0), (4, 5, 3))                                      # the soul-fire: the weak point

    head = M.bone("head", "torso", (0, 52, 0))
    head.box("bone", (0, 53, 0.5), (2, 5, 2))                                    # neck
    head.box("bone", (0, 58.5, 0), (7, 7, 7), paint={"north": [eyes]})          # skull
    head.box("iron", (0, 62.5, 0), (8, 2, 8))                                    # an open helm, battered ...
    head.box("iron", (0, 61, -4.5), (2, 3, 1))                                   # ... its nose guard
    for sx in (-1, 1):
        head.box("iron", (sx * 4, 59.5, -1), (1, 5, 5), tone=-0.15)              # cheek guards
    for k, (x, z, hgt, lean) in enumerate(((0, -4, 4, -8), (-3, -3.5, 3, -6), (3, -3.5, 3, 6), (-4, 0, 4, -10), (4, 0, 4, 10),
                                           (-2.5, 3.5, 3, -4), (2.5, 3.5, 3, 4))):
        head.box("iron", (x, 63.5 + hgt / 2, z), (1, hgt, 1), rotation=(0, 0, -lean), pivot=(x, 63.5, z),
                 tone=0.15 if k % 2 else 0.0)                                    # a crown of nails, driven through the helm
    head.box("soulrim", (0, 61, 0), (8, 1, 8))                                   # C139: a faint soul rim under the helm, round the skull
    jaw = M.bone("jaw", "head", (0, 56, 0))
    jaw.box("bone", (0, 55, -1), (5, 2, 5))

    arm = M.bone("right_arm", "torso", (-7, 50, 0))
    arm.box("bone", (-7, 50, 0.5), (3, 3, 3))                                    # shoulder
    arm.box("bone", (-7, 44, 0.5), (2, 11, 2))                                   # humerus
    fore = M.bone("right_forearm", "right_arm", (-7, 39, 0.5))
    fore.box("bone", (-7, 39, 0.5), (3, 2, 3))                                   # elbow
    fore.box("bone", (-7, 33.5, 0.5), (2, 10, 2))
    hand = M.bone("right_hand", "right_forearm", (-7, 28.5, 0.5))
    hand.box("bone", (-7, 27, 0), (3, 3, 3))
    M.mirror("right_")
    M.bones["left_forearm"].box("iron", (7, 33, 0.5), (3, 5, 3), tone=-0.1)      # a rusted vambrace (left only)

    item = M.bone("right_item", "right_hand", (-7, 27, 0))                       # the halberd, held forward at rest
    item.box("wood", (-7, 27, -14), (2, 2, 48))                                  # shaft: z +10 .. -38
    item.box("iron", (-7, 27, 10.5), (3, 3, 1))                                  # butt cap
    item.box("edge", (-7, 22.5, -33), (1, 7, 8))                                 # a long crescent blade (below the shaft at rest)
    item.box("edge", (-7, 18.5, -33), (1, 1, 10))                                # its edge, wider than the blade
    item.box("edge", (-7, 19, -38.5), (1, 2, 1))                                 # the crescent's upper horn
    item.box("edge", (-7, 19, -27.5), (1, 2, 1))                                 # ... and lower horn
    item.box("iron", (-7, 31, -33), (1, 6, 2))                                   # back spike ...
    item.box("iron", (-7, 34, -34.5), (1, 1, 2))                                 # ... hooked forward
    item.box("edge", (-7, 27, -41), (1, 2, 6))                                   # a long spear point
    item.box("iron", (-7, 27, -27.5), (2, 2, 1))                                 # binding below the head
    item.box("iron", (-7, 27, -36.5), (3, 3, 3))                                 # the socket
    item.box("soul", (-7, 27, 8), (3, 3, 2))                                     # C138, C139: soul-lit bands at both ends of the shaft,
    item.box("soul", (-7, 27, -25.5), (3, 3, 2))                                 # so its length reads at night
    return M


def cloak_tears(w, h):
    """The cloak's back: holes and a torn, ragged hem (dark texels read as tears at a distance)."""
    rng = np.random.default_rng(5)
    o = []
    for i in range(w):
        cut = int(rng.integers(0, 6))
        for j in range(h - cut, h):
            o.append((i, j, "dark", 0))
    for _ in range(5):
        i, j = int(rng.integers(1, w - 1)), int(rng.integers(3, h - 8))
        o += [(i, j, "dark", 0), (i, j + 1, "dark", 1)]
    return o


def eyes(w, h):
    """Two dark sockets with a green ember each, a dark nose hole."""
    c = (w - 1) / 2
    o = []
    for x0 in (int(c) - 2, int(math.ceil(c)) + 1):
        for i in (x0, x0 + (1 if x0 > c else -1)):
            for j in (h // 2 - 1, h // 2):
                if 0 <= i < w:
                    o.append((i, j, "dark", 0))
        o.append((x0, h // 2 - 1, "soul", 4))
        o.append((x0, h // 2, "soul", 3))                                        # the soul-glow fills the socket (glowmask)
    o.append((int(c), h // 2 + 1, "dark", 0))
    for i in range(1, w - 1):
        o.append((i, h - 1, "dark", 1 if i % 2 else 3))                         # teeth line
    return o


# ================================================================ 4. key poses (solved: python tools/blender/pose_solver.py gravewarden)
ITEM_GRIP, ITEM_POINT, ITEM_LEFT_GRIP, LEFT_HAND = (-7, 27, 0), (-7, 27, -42), (-7, 27, 8), (7, 27, 0)
L = dict
KEY_TARGETS = {   # name: (body, right hand, spear point, item roll, two-handed, left hand target)
 "BASE": (L(torso=(6, 12, 0), head=(-6, -10, 0), right_leg=(-6, 0, 4), right_shin=(6, 0, 0), left_leg=(8, 0, -4), left_shin=(4, 0, 0)),
          (-6, 30, -8), (-4, 66, -30), 0, True, None),
 "SWEEP_WIND": (L(hips=(0, 22, 0), torso=(6, 34, 0), head=(0, -38, 0), right_leg=(10, 0, 6), right_shin=(16, 0, 0), left_leg=(-16, 0, -4), left_shin=(18, 0, 0)),
                (-14, 42, 6), (-40, 62, 30), -90, True, None),   # high behind the right shoulder: the blade shows from the front
 "SWEEP_HIT": (L(hips=(0, -4, 0), torso=(12, -8, 0), head=(-8, 6, 0), right_leg=(8, 0, 4), right_shin=(12, 0, 0), left_leg=(-26, 0, -4), left_shin=(26, 0, 0)),
               (-4, 31, -14), (4, 29, -55), -90, True, None),
 "SWEEP_END": (L(hips=(0, -22, 0), torso=(12, -32, 0), head=(-6, 36, 0), right_leg=(10, 0, 4), right_shin=(8, 0, 0), left_leg=(-22, 0, -4), left_shin=(22, 0, 0)),
               (8, 31, -8), (40, 29, -26), -90, True, None),
 "CHOP_WIND": (L(torso=(-16, 0, 0), head=(-12, 0, 0), right_leg=(-4, 0, 4), right_shin=(12, 0, 0), left_leg=(-14, 0, -4), left_shin=(16, 0, 0)),
               (-4, 62, 4), (-4, 78, 44), 0, True, None),
 "CHOP_HIT": (L(torso=(34, 0, 0), head=(-12, 0, 0), right_leg=(24, 0, 4), right_shin=(20, 0, 0), left_leg=(-42, 0, -4), left_shin=(48, 0, 0)),
              (-4, 18, -18), (-4, 1, -56), 0, True, None),
 "CHOP_ARC": (L(torso=(14, 0, 0), head=(-14, 0, 0), right_leg=(10, 0, 4), right_shin=(16, 0, 0), left_leg=(-28, 0, -4), left_shin=(32, 0, 0)),
              (-4, 46, -16), (-4, 64, -56), 0, True, None),       # the downswing: the halberd out ahead at head height, coming down
 "RISE": (L(torso=(-22, 0, 0), head=(-26, 0, 0), right_leg=(-4, 0, 6), right_shin=(6, 0, 0), left_leg=(4, 0, -6), left_shin=(4, 0, 0)),
          (-14, 46, -6), (-12, 86, -18), 0, False, None),
 "KNEEL": (L(torso=(20, 0, 0), head=(28, 0, 0), right_leg=(10, 0, 4), right_shin=(85, 0, 0), left_leg=(-85, 0, -4), left_shin=(85, 0, 0)),
           (-6, 22, -10), (-8, 1, -40), 0, False, None),
 "SLUMP": (L(torso=(46, 0, 10), head=(42, 0, 0), right_leg=(10, 0, 4), right_shin=(85, 0, 0), left_leg=(-85, 0, -4), left_shin=(85, 0, 0),
             left_arm=(-20, 0, -10), left_forearm=(-20, 0, 0)), (-12, 6, -14), (-26, 1, -54), 0, False, None),
}
KEY = {  # solved by pose_solver.py (BASE with the left hand forward on the shaft, ITEM_LEFT_GRIP (-7, 27, -13); the attacks with it
         # back near the butt, (-7, 27, 8): the rear hand slides down the shaft as he swings, as a polearm is held)
    "BASE": {'torso': (6.0, 12.0, 0.0), 'head': (-6.0, -10.0, 0.0), 'right_leg': (-6.0, 0.0, 4.0), 'right_shin': (6.0, 0.0, 0.0), 'left_leg': (8.0, 0.0, -4.0), 'left_shin': (4.0, 0.0, 0.0), 'hips': (0.0, 0.0, 0.0, 0.0, -2.1, 0.0), 'right_arm': (3.2, -6.6, -5.8), 'right_forearm': (-60.3, 0.0, 0.0), 'right_hand': (-0.4, 0.0, 0.0), 'right_item': (-6.2, -11.4, 0.0), 'left_arm': (-29.7, 28.7, 10.2), 'left_forearm': (-72.9, 0.0, 0.0)},
    "SWEEP_WIND": {'hips': (0.0, 22.0, 0.0, 0.0, -2.5, 0.0), 'torso': (6.0, 34.0, 0.0), 'head': (0.0, -38.0, 0.0), 'right_leg': (10.0, 0.0, 6.0), 'right_shin': (16.0, 0.0, 0.0), 'left_leg': (-16.0, 0.0, -4.0), 'left_shin': (18.0, 0.0, 0.0), 'right_arm': (7.8, 34.5, 1.0), 'right_forearm': (-123.1, 0.0, 0.0), 'right_hand': (4.7, 0.0, 0.0), 'right_item': (-38.7, 70.9, -90.0), 'left_arm': (20.4, 19.8, 43.1), 'left_forearm': (-82.9, 0.0, 0.0)},
    "SWEEP_HIT": {'hips': (0.0, -4.0, 0.0, 0.0, -2.6, 0.0), 'torso': (12.0, -8.0, 0.0), 'head': (-8.0, 6.0, 0.0), 'right_leg': (8.0, 0.0, 4.0), 'right_shin': (12.0, 0.0, 0.0), 'left_leg': (-26.0, 0.0, -4.0), 'left_shin': (26.0, 0.0, 0.0), 'right_arm': (-6.3, -0.1, -0.7), 'right_forearm': (-67.5, 0.0, 0.0), 'right_hand': (3.9, 0.0, 0.0), 'right_item': (-0.9, 60.3, -90.0), 'left_arm': (10.1, 8.9, 39.3), 'left_forearm': (-43.4, 0.0, 0.0)},
    "SWEEP_END": {'hips': (0.0, -22.0, 0.0, 0.0, -2.6, 0.0), 'torso': (12.0, -32.0, 0.0), 'head': (-6.0, 36.0, 0.0), 'right_leg': (10.0, 0.0, 4.0), 'right_shin': (8.0, 0.0, 0.0), 'left_leg': (-22.0, 0.0, -4.0), 'left_shin': (22.0, 0.0, 0.0), 'right_arm': (11.5, -8.0, -14.0), 'right_forearm': (-76.1, 0.0, 0.0), 'right_hand': (3.5, 0.0, 0.0), 'right_item': (0.8, 53.8, -90.0), 'left_arm': (32.6, 0.7, 31.5), 'left_forearm': (-64.6, 0.0, 0.0)},
    "CHOP_WIND": {'torso': (-16.0, 0.0, 0.0), 'head': (-12.0, 0.0, 0.0), 'right_leg': (-4.0, 0.0, 4.0), 'right_shin': (12.0, 0.0, 0.0), 'left_leg': (-14.0, 0.0, -4.0), 'left_shin': (16.0, 0.0, 0.0), 'hips': (0.0, 0.0, 0.0, 0.0, -2.0, 0.0), 'right_arm': (-114.2, -4.9, 10.1), 'right_forearm': (-92.5, 0.0, 0.0), 'right_hand': (4.0, 0.0, 0.0), 'right_item': (59.6, 4.1, 0.0), 'left_arm': (-100.1, 26.9, -26.2), 'left_forearm': (-71.2, 0.0, 0.0)},
    "CHOP_HIT": {'torso': (34.0, 0.0, 0.0), 'head': (-12.0, 0.0, 0.0), 'right_leg': (24.0, 0.0, 4.0), 'right_shin': (20.0, 0.0, 0.0), 'left_leg': (-42.0, 0.0, -4.0), 'left_shin': (48.0, 0.0, 0.0), 'hips': (0.0, 0.0, 0.0, 0.0, -5.6, 0.0), 'right_arm': (-54.9, -4.4, -5.2), 'right_forearm': (0.0, 0.0, 0.0), 'right_hand': (5.2, 0.0, 0.0), 'right_item': (42.3, 4.4, 0.0), 'left_arm': (-11.0, 18.2, 27.0), 'left_forearm': (-41.3, 0.0, 0.0)},
    "CHOP_ARC": {'torso': (14.0, 0.0, 0.0), 'head': (-14.0, 0.0, 0.0), 'right_leg': (10.0, 0.0, 4.0), 'right_shin': (16.0, 0.0, 0.0), 'left_leg': (-28.0, 0.0, -4.0), 'left_shin': (32.0, 0.0, 0.0), 'hips': (0.0, 0.0, 0.0, 0.0, -3.2, 0.0), 'right_arm': (-43.4, -14.6, -11.4), 'right_forearm': (-106.0, 0.0, 0.0), 'right_hand': (5.9, 0.0, 0.0), 'right_item': (105.9, -14.9, 0.0), 'left_arm': (-14.7, 56.6, 10.7), 'left_forearm': (-105.6, 0.0, 0.0)},
    "RISE": {'torso': (-22.0, 0.0, 0.0), 'head': (-26.0, 0.0, 0.0), 'right_leg': (-4.0, 0.0, 6.0), 'right_shin': (6.0, 0.0, 0.0), 'left_leg': (4.0, 0.0, -6.0), 'left_shin': (4.0, 0.0, 0.0), 'hips': (0.0, 0.0, 0.0, 0.0, -2.1, 0.0), 'right_arm': (-7.6, 24.2, 16.0), 'right_forearm': (-98.6, 0.0, 0.0), 'right_hand': (3.5, 0.0, 0.0), 'right_item': (52.0, -9.0, 0.0)},
    "KNEEL": {'torso': (20.0, 0.0, 0.0), 'head': (28.0, 0.0, 0.0), 'right_leg': (10.0, 0.0, 4.0), 'right_shin': (85.0, 0.0, 0.0), 'left_leg': (-85.0, 0.0, -4.0), 'left_shin': (85.0, 0.0, 0.0), 'hips': (0.0, 0.0, 0.0, 0.0, -14.3, 0.0), 'right_arm': (33.0, 5.2, -8.7), 'right_forearm': (-115.5, 0.0, 0.0), 'right_hand': (6.0, 0.0, 0.0), 'right_item': (90.2, -0.1, 0.0)},
    "SLUMP": {'torso': (46.0, 0.0, 10.0), 'head': (42.0, 0.0, 0.0), 'right_leg': (10.0, 0.0, 4.0), 'right_shin': (85.0, 0.0, 0.0), 'left_leg': (-85.0, 0.0, -4.0), 'left_shin': (85.0, 0.0, 0.0), 'left_arm': (-20.0, 0.0, -10.0), 'left_forearm': (-20.0, 0.0, 0.0), 'hips': (0.0, 0.0, 0.0, 0.0, -14.3, 0.0), 'right_arm': (-52.1, 6.9, 1.2), 'right_forearm': (0.0, 0.0, 0.0), 'right_hand': (4.5, 0.0, 0.0), 'right_item': (17.9, 12.9, 0.0)},
}

# ================================================================ 5. how it moves
class Params(T.Params):
    idle_period = 5.6
    breath = 0.8
    shift = 0.8
    glance = 22.0
    free_arm = None               # both hands on the halberd
    walk_period = 1.3
    walk_thigh = 26.0
    walk_knee = 34.0
    sway = 1.15                   # a loose-jointed walk: more sway than the King
    item_bounce = 3.0
    dip_gain = 1.6                # long legs (28 units hip to sole): a smaller bend reads


P = Params()
WIND = {"sweep": 1.0, "chop": 1.2}          # = the telegraphs in gravewarden.json (ticks / 20)
SPRINGS = (B.Spring("loincloth", ("hips",), 1.7, 0.3, lim=lambda p: p.get("hips", (0,) * 6)[0] + min(0.0, p.get("right_leg", (0,) * 6)[0], p.get("left_leg", (0,) * 6)[0]) + 2.0),
           B.Spring("loincloth_back", ("hips",), 1.4, 0.32,
                    lo=lambda p: p.get("hips", (0,) * 6)[0] + max(0.0, p.get("right_leg", (0,) * 6)[0], p.get("left_leg", (0,) * 6)[0]) - 2.0),
           B.Spring("jaw", ("hips", "torso", "head"), 3.2, 0.25, rest=(4.0, 0.0)),
           # the cloak hangs behind him: held off his back and pushed back by a thigh swinging back
           B.Spring("cape", ("hips", "torso"), 1.2, 0.38,
                    lo=lambda p: max(p.get("hips", (0,) * 6)[0] + p.get("torso", (0,) * 6)[0] + 4.0,
                                     p.get("hips", (0,) * 6)[0] + max(p.get("right_leg", (0,) * 6)[0], p.get("left_leg", (0,) * 6)[0]) + 6.0)))
LAGS = (B.HEAD, ("right_item", ("right_arm", "right_forearm"), 0.05, 0.12))


def key(name, **over):
    p = B.V(KEY[name])
    return B.addp(p, B.V(over)) if over else p


def rattle(t0, t1, amp=1.0):
    """The bones rattle: a fast fine shake on the jaw, the head and the arms (a skeleton's tell)."""
    return lambda t: B.addp(B.tremble(t, amp * ss(t0, t0 + 0.08, t) * (1 - ss(t1 - 0.1, t1, t)), 37.0,
                                      bones=("head", "right_arm", "left_arm", "torso")),
                            {"jaw": (6 * amp * ss(t0, t0 + 0.08, t) * (1 - ss(t1 - 0.1, t1, t)) * abs(math.sin(t * 45)), 0, 0, 0, 0, 0)})


# ================================================================ 6. clips
def acts_base():
    base = key("BASE")
    return [T.idle_act(base, P), T.walk_act(base, P), T.hit_act(base, P)]


def ability_acts():
    base = key("BASE")
    # the sweep: coil to his right (the head stays on the target), cut across the front, carry through to his left; the left
    # foot steps to catch the swing
    sweep = T.strike_acts("sweep", base, T.dip(P, 0, 0) and B.addp(key("SWEEP_WIND"), T.dip(P, 8)), key("SWEEP_HIT"),
                          B.addp(key("SWEEP_END"), T.dip(P, 4)), P, WIND["sweep"], 1.1, step=("left", 0.08, 0.32, 6),
                          wind_layers=(lambda u: rattle(0.55, 0.95, 0.6)(u),))
    # the chop: rise onto the toes with the halberd high behind the head, hold (the rattle is the tell), then down into the ground;
    # the blade sticks for a beat and is wrenched out
    stuck = B.addp(key("CHOP_HIT"), B.V({"torso": (4, 0, 0)}))
    # the downswing gets an in-between (C134): overhead -> the halberd out ahead at head height -> the ground, an arc over 4 frames
    # instead of a straight cut in 2
    chop = T.strike_acts("chop", base, key("CHOP_WIND"), key("CHOP_HIT"), stuck, P, WIND["chop"], 1.4, hold=0.25,
                         strike=((0.91, key("CHOP_ARC"), "in"),),
                         recover=B.addp(key("CHOP_HIT"), B.V({"torso": (-10, 0, 0), "right_arm": (-25, 0, 0), "left_arm": (-25, 0, 0)})),
                         wind_layers=(lambda u: rattle(0.6, 0.96, 0.8)(u),))
    return sweep + chop


def phase_act():
    """The soul-fire flares: he straightens, throws his head back, the jaw drops and rattles, the halberd lifts; then back to guard."""
    base = key("BASE")
    rise = key("RISE")
    tr = B.track([(0, base, "io"), (0.25, B.addp(base, T.dip(P, 6)), "io"), (0.6, rise, "snap"), (1.3, B.addp(rise, B.V({"head": (-4, 0, 0)})), "io"),
                  (1.8, base, "io")])
    return B.Act("phase_enter", 1.8, False, B.layered(tr, rattle(0.55, 1.4, 1.4),
                                                      lambda t: {"jaw": (18 * ss(0.5, 0.65, t) * (1 - ss(1.3, 1.6, t)), 0, 0, 0, 0, 0)}))


def death_act():
    return T.death_act(key("BASE"), key("KNEEL"), key("SLUMP"), P, length=3.8)


REEL = {"late": ["phase_enter", "death"], "first_phase": "watch", "phase_starts": {"phase_enter": "risen", "death": "risen", "idle": "watch"},
        "crop": [180, 60, 1100, 700], "square": [330, 60, 970, 700],
        "notes": {"sweep_windup": "coils to his right, the halberd high over the shoulder; the bones rattle (20 ticks)",
                  "sweep_release": "cuts across the front (cleave, 180 degrees): the left foot steps to catch it",
                  "chop_windup": "the halberd rises behind his head and holds, rattling (24 ticks) ...",
                  "chop_release": "... down into the ground (shockwave: jump it); the blade sticks, then is wrenched out",
                  "phase_enter": "risen: the soul-fire flares, he throws his head back, the jaw drops",
                  "death": "kneels, looks up once, slumps over the halberd"}}


# ================================================================ 7. build
def build():
    M = build_model()
    M.paint()
    geo = M.to_geo_bones()
    acts = acts_base()
    base = B.spring_base(acts[0], SPRINGS, LAGS)
    kw = dict(springs=SPRINGS, lags=LAGS, base=base)
    clips = B.bake(acts, geo, **kw) + B.bake([phase_act()], geo, **kw) + B.bake([death_act()], geo, **kw)
    ab = ability_acts()
    for k in range(0, len(ab), 2):
        clips += B.bake(ab[k:k + 2], geo, chained=True, **kw)
    return M, clips, META
