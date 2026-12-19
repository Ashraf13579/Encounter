"""Biped template: the rig every biped boss uses (rig_contract.BIPED) and a blockout of a 2.5x armoured knight-king.

Shape first: the silhouette must read as "a giant crowned knight with a greatsword" as a black shape (crown spikes, wide pauldrons,
cape behind, the sword forward) before any texture work. The texture here is a simple painted blockout, not the final flagship.
Built for the boss JSON "scale": 1.5 (51 units tall -> 4.8 blocks in game, about 2.5 times a player).

  python tools/blender/make_boss.py biped_template            (export, gates, silhouette and preview renders)

Animations (the full standard set, rig_contract.REQUIRED_ANIMATIONS): idle (guard stance, breathing), walk (heavy stride),
hit, death (kneels, slumps, holds), phase_enter (roar), and the sample ability pair slam_windup (1.0 s = a telegraph of 20 ticks)
and slam_release. Offsets are in the file's convention (encounter_kit docstring): on a hanging limb negative x swings forward;
on an upright bone (torso, head) negative x leans back; positive z lifts the right arm outward.
"""
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import encounter_kit as K  # noqa: E402
from encounter_kit import eo, lerp, ss, wave  # noqa: E402

META = {"body": "biped", "scale": 1.5, "glow_bones": ["head", "core"], "id": "biped_knight"}

STYLES = {
    "steel": K.Style(["#1d2126", "#3a424c", "#5b6672", "#8592a0", "#c6d0da"], "metal"),
    "gold": K.Style(["#3b2508", "#7a4f12", "#b5811f", "#e0b443", "#fff1a8"], "trim"),
    "cloth": K.Style(["#2a0608", "#5a0f14", "#8e1b22", "#b8333a", "#de6a6a"], "cloth"),
    "mail": K.Style(["#121417", "#23272c", "#353b42", "#4a525b", "#666f79"], "dark"),
    "soul": K.Style(["#0e5e78", "#1aa3c4", "#5fe0f5", "#b8f6ff", "#ffffff"], "glow", glow=1.0),
    "grip": K.Style(["#140b06", "#2b1a0e", "#4a2e18", "#6b4527", "#8c623b"], "dark"),
}


# ================================================================ texture details (overlays: (i, j, style, palette index))
def visor(w, h):
    """Helm front: a dark slit with two glowing eyes, a gold nose guard. Symmetric, so face orientation cannot mirror it."""
    o, row, c = [], h * 2 // 5, (w - 1) / 2
    for i in range(1, w - 1):
        o.append((i, row, "mail", 0))
    for i in (int(c) - 2, int(c) - 1, int(math.ceil(c)) + 1, int(math.ceil(c)) + 2):
        o.append((i, row, "soul", 4))
    for j in range(row + 1, h - 1):
        o.append((int(c), j, "gold", 3))
    for i in range(1, w - 1, 2):
        o.append((i, h - 2, "mail", 1))                            # breath holes
    return o


def edge(style, k):
    """A trim line round a side face."""
    def f(w, h):
        return [(i, j, style, k) for i in range(w) for j in range(h) if i in (0, w - 1) or j in (0, h - 1)]
    return f


def tabard_crest(w, h):
    c = (w - 1) / 2
    return [(i, j, "gold", 3) for j in range(2, min(h - 1, 7)) for i in range(w) if abs(i - c) <= (1 if j != 4 else 2)]


# ================================================================ the model
def build_model():
    M = K.Model(META["id"], STYLES, seed=11)
    M.bone("root", None, (0, 0, 0))
    hips = M.bone("hips", "root", (0, 17, 0))
    hips.box("mail", (0, 18, 0), (14, 4, 9))                                    # belt
    hips.box("gold", (0, 18, -5), (4, 4, 1))                                    # buckle
    hips.box("steel", (-4, 14.5, -4.5), (5, 5, 1), rotation=(-12, 0, 0), pivot=(-4, 17, -4.5))   # tassets flare forward
    hips.box("steel", (4, 14.5, -4.5), (5, 5, 1), rotation=(-12, 0, 0), pivot=(4, 17, -4.5))
    hips.box("cloth", (0, 11, -5), (4, 12, 1), paint={"north": [tabard_crest]})  # tabard between the legs

    leg = M.bone("right_leg", "hips", (-4, 17, 0))
    leg.box("steel", (-4, 13, 0), (6, 8, 6))                                   # cuisse
    leg.box("gold", (-4, 9.5, -3.5), (4, 3, 1))                                # knee cop
    shin = M.bone("right_shin", "right_leg", (-4, 9, 0))
    shin.box("steel", (-4, 5.5, 0), (6, 7, 6), tone=-0.2)                      # greave
    shin.box("steel", (-4, 1, -1), (6, 2, 9), tone=-0.4)                       # sabaton, toe forward

    torso = M.bone("torso", "hips", (0, 20, 0))
    torso.box("mail", (0, 22, 0), (12, 4, 8))                                  # waist
    torso.box("steel", (0, 29, 0), (16, 10, 10), paint={"north": [edge("gold", 2)]})   # breastplate
    torso.box("gold", (0, 33, -5.5), (12, 2, 1))                               # collar trim
    torso.box("mail", (0, 35.5, 0), (10, 3, 8))                                # gorget
    core = M.bone("core", "torso", (0, 28, -6))
    core.box("soul", (0, 28, -5.5), (4, 4, 1))                                 # the heart: weak point, glows
    cape = M.bone("cape", "torso", (0, 34, 5))
    cape.box("cloth", (0, 22, 5.5), (14, 24, 1), paint={"south": [edge("gold", 3)]})

    head = M.bone("head", "torso", (0, 37, 0))
    head.box("steel", (0, 41.5, -0.5), (9, 9, 9), paint={"north": [visor]})   # great helm
    head.box("gold", (0, 46.5, -0.5), (11, 2, 11))                             # crown band
    for x, z, hgt in ((0, -5, 5), (-4, -5, 3), (4, -5, 3), (-5, 0, 4), (5, 0, 4), (0, 4, 3)):
        head.box("gold", (x, 47.5 + hgt / 2, z), (2, hgt, 2))                  # crown spikes: the silhouette's "king"

    arm = M.bone("right_arm", "torso", (-9, 33, 0))
    arm.box("steel", (-10.5, 29, 0), (5, 8, 5))                                # upper arm
    arm.box("steel", (-11.5, 34, 0), (9, 4, 10), paint={"side": [edge("gold", 2)]})   # pauldron
    arm.box("steel", (-12, 31, 0), (8, 2, 9), tone=-0.3)                       # lame under it
    fore = M.bone("right_forearm", "right_arm", (-10.5, 25, 0))
    fore.box("steel", (-10.5, 21, 0), (5, 8, 5), tone=-0.15)                   # vambrace
    fore.box("gold", (-10.5, 25, 2.5), (3, 3, 1))                              # elbow cop
    hand = M.bone("right_hand", "right_forearm", (-10.5, 17, 0))
    hand.box("steel", (-10.5, 15, 0), (6, 4, 6), tone=-0.3)                    # gauntlet

    M.mirror("right_")                                                         # left side: same shapes at +x

    sword = M.bone("right_item", "right_hand", (-10.5, 15, 0))                 # held forward, flat vertical
    sword.box("grip", (-10.5, 15, 0), (2, 2, 6))
    sword.box("gold", (-10.5, 15, -4), (2, 8, 2))                              # crossguard
    sword.box("steel", (-10.5, 15, -18), (2, 4, 26), face_style={"up": "gold"})   # blade
    sword.box("steel", (-10.5, 15, -32), (2, 2, 2))                            # tip
    sword.box("gold", (-10.5, 15, 4), (3, 3, 2))                               # pommel
    return M


# ================================================================ poses (offsets from rest) and clips
def pose(**bones):
    return {b: {"rot": tuple(v[:3]), "pos": tuple(v[3:]) if len(v) > 3 else (0, 0, 0)} for b, v in bones.items()}


# Guard: the greatsword stands up beside the head, tip tilted out and toward the enemy, so the blade shows in the FRONT
# silhouette too (held forward it was edge-on and vanished from the front: first silhouette test, C40).
GUARD = pose(right_arm=(-25, 0, 6), right_forearm=(-45, 0, 0), left_arm=(-10, 0, -4), left_forearm=(-14, 0, 0),
             right_item=(-10, 0, -15), cape=(4, 0, 0))
OVERHEAD = pose(torso=(-10, -8, 0), head=(-8, 0, 0), right_arm=(-165, 0, 6), right_forearm=(-15, 0, 0),
                left_arm=(-155, 0, -10), left_forearm=(-20, 0, 0), right_item=(-5, 0, 0), cape=(10, 0, 0),
                right_leg=(-8, 0, 0), right_shin=(6, 0, 0), left_leg=(6, 0, 0), left_shin=(4, 0, 0))
SLAM = pose(torso=(22, 6, 0), head=(8, 0, 0), right_arm=(-50, 0, 4), right_forearm=(-10, 0, 0),
            left_arm=(-45, 0, -8), left_forearm=(-10, 0, 0), right_item=(70, 0, 0), cape=(-6, 0, 0),
            right_leg=(-14, 0, 0), right_shin=(10, 0, 0), left_leg=(10, 0, 0), left_shin=(6, 0, 0), hips=(0, 0, 0, 0, -1.5, 0))


def mix(a, b, x):
    out = {}
    for bone in set(a) | set(b):
        pa, pb = a.get(bone, {}), b.get(bone, {})
        out[bone] = {ch: tuple(lerp(pa.get(ch, (0, 0, 0))[k], pb.get(ch, (0, 0, 0))[k], x) for k in range(3)) for ch in ("rot", "pos")}
    return out


def add(p, **bones):
    """p plus extra offsets per bone: (rx, ry, rz[, px, py, pz])."""
    out = {b: dict(v) for b, v in p.items()}
    for b, v in bones.items():
        cur = out.setdefault(b, {"rot": (0, 0, 0), "pos": (0, 0, 0)})
        cur["rot"] = tuple(cur.get("rot", (0, 0, 0))[k] + v[k] for k in range(3))
        if len(v) > 3:
            cur["pos"] = tuple(cur.get("pos", (0, 0, 0))[k] + v[3 + k] for k in range(3))
    return out


def idle(t, L=2.4):
    w = wave(t, L)
    return add(GUARD, torso=(1.5 * w, 0, 0, 0, 0.35 * w, 0), head=(-1.5 * w, 2 * wave(t, L, 0.25), 0),
               right_arm=(2 * w, 0, 0), left_arm=(1.5 * w, 0, 0), cape=(2.5 * wave(t, L, 0.2), 0, 0))


def walk(t, L=1.0):
    """1.0 s cycle, +-28 deg: the feet cover ~3 blocks/s at scale 1.5, the test boss's measured ground speed in game (C40)."""
    s = wave(t, L)                                         # +1: right leg forward
    thigh = 28 * s
    knee_r = 22 * max(0.0, wave(t, L, 0.5 - 0.15))         # the back leg bends as it lifts
    knee_l = 22 * max(0.0, wave(t, L, -0.15))
    # no hip height here: the clip's ground lock (lock="hips") plants the front foot
    return add(GUARD, hips=(0, 4 * s, 0), right_leg=(-thigh, 0, 0), left_leg=(thigh, 0, 0),
               right_shin=(knee_r, 0, 0), left_shin=(knee_l, 0, 0), torso=(4, -6 * s, 1.5 * s), head=(-4, 5 * s, 0),
               left_arm=(-16 * s, 0, 0), right_arm=(6 * s, 0, 0), cape=(6 + 3 * wave(t, L / 2, 0.1), 0, 0))


def hit(t, L=0.5):
    k = eo(0, 0.08, t) * (1 - ss(0.12, L, t))
    return add(GUARD, torso=(-14 * k, 6 * k, -4 * k), head=(-12 * k, 0, 0), right_arm=(10 * k, 0, 12 * k),
               left_arm=(8 * k, 0, -14 * k), cape=(8 * k, 0, 0))


def death(t, L=2.6):
    stagger = ss(0, 0.5, t) * (1 - ss(0.5, 0.9, t))
    kneel = ss(0.6, 1.3, t)
    slump = ss(1.4, 2.2, t)
    p = mix(GUARD, {}, ss(0.4, 1.2, t))                     # the guard drops
    return add(p, torso=(-12 * stagger + 55 * slump, 0, 4 * slump), head=(-15 * stagger + 25 * slump, 10 * slump, 0),
               hips=(0, 0, 0, 0, -8 * kneel, -1 * kneel), right_leg=(-80 * kneel, 0, 0), right_shin=(80 * kneel, 0, 0),
               left_leg=(-75 * kneel, 0, 0), left_shin=(75 * kneel, 0, 0),
               right_arm=(-35 * slump, 0, 8 * slump), left_arm=(-30 * slump, 0, -8 * slump),
               right_item=(-55 * slump, 0, 10 * slump), cape=(-10 * slump, 0, 0))


def phase_enter(t, L=1.6):
    crouch = ss(0, 0.4, t) * (1 - ss(0.45, 0.6, t))
    roar = ss(0.45, 0.7, t) * (1 - ss(1.15, L, t))
    shake = math.sin(t * 40) * roar * (1 - ss(0.9, 1.15, t))
    return add(GUARD, torso=(15 * crouch - 16 * roar, 0, 0), head=(10 * crouch - 22 * roar + 2 * shake, 3 * shake, 0),
               hips=(0, 0, 0, 0, -1.5 * crouch, 0), right_arm=(10 * crouch + 10 * roar, 0, 55 * roar),
               left_arm=(10 * crouch + 5 * roar, 0, -65 * roar), right_forearm=(15 * roar, 0, 0), cape=(12 * roar, 0, 0))


def slam_windup(t, L=1.0):
    x = ss(0, 0.8, t)
    tremble = math.sin(t * 50) * ss(0.7, 0.85, t) * (1 - ss(0.85, L, t))
    return add(mix(GUARD, OVERHEAD, x), right_arm=(tremble, 0, 0))


def slam_release(t, L=0.7):
    strike = eo(0, 0.15, t)
    back = ss(0.4, L, t)
    return mix(mix(OVERHEAD, SLAM, strike), GUARD, back)


def build():
    clips = [K.Clip("idle", 2.4, True, idle), K.Clip("walk", 1.0, True, walk, lock="hips"), K.Clip("hit", 0.5, False, hit),
             K.Clip("death", 2.6, "hold_on_last_frame", death), K.Clip("phase_enter", 1.6, False, phase_enter),
             K.Clip("slam_windup", 1.0, False, slam_windup), K.Clip("slam_release", 0.7, False, slam_release)]
    return build_model(), clips, META


# ================================================================ 0.6: shared clip builders for any biped (the Gravewarden uses them)
# The knight above keeps its own simple clips (its export is the RigPoseTest's fixture). A new biped builds its clips from these
# instead: give a stance pose (the base: what idle breathes around and every one-shot returns to), a few key poses for each
# ability, and a Params; the builders add breathing, weight shift, planted feet, hip sway, anticipation, overlap and settle.
# Poses are biped_kit's {bone: (rx, ry, rz, px, py, pz)} offsets; bake them with biped_kit.bake (flat feet, head lag, springs, lock).
import biped_kit as B  # noqa: E402


class Params:
    idle_period = 6.4
    breath = 1.0                  # chest and shoulders rise with each breath (two breaths per idle loop)
    shift = 1.0                   # the slow weight shift from foot to foot (the unloaded knee softens)
    glance = 16.0                 # degrees the head turns for one glance per idle loop (0: none)
    free_arm = "left"             # the arm that hangs free (swings, fidgets); None when both hands hold the weapon
    walk_period = 1.2
    walk_thigh = 27.5             # thigh swing in degrees: with the leg length it sets the walk speed (the gates measure it)
    walk_knee = 30.0              # how far the swinging leg folds
    sway = 1.0                    # the hips' sway over the planted foot and the chest's counter-turn
    arm_swing = 18.0              # the free arm's swing
    item_bounce = 4.0             # the held item dips after each footfall
    stance = 5.0                  # the legs' outward splay (degrees)
    dip_gain = 2.0                # knee bend per unit of dip(): short legs need more to show
    item = "right_item"


def dip(P, a, lean=0.45):
    """Knees bend (the foot lock drops the hips), the chest leans to keep the balance, the head stays level."""
    a = a * P.dip_gain
    lean = lean * 0.75
    return B.V({"right_leg": (-a, 0, 0), "left_leg": (-a, 0, 0), "right_shin": (2 * a, 0, 0), "left_shin": (2 * a, 0, 0),
                "torso": (lean * a, 0, 0), "head": (-0.35 * a, 0, 0)})


def idle_act(base, P, name="idle"):
    """Breathing (two breaths a loop), one slow weight shift from foot to foot, one glance aside and back, the item drifting."""
    L = P.idle_period

    def f(t):
        b = wave(t, L / 2)
        sh = math.sin(2 * math.pi * t / L)
        gl = ss(0.45 * L, 0.55 * L, t) * (1 - ss(0.7 * L, 0.83 * L, t))
        k = P.shift
        d = {"hips": (0, 2 * k * sh, 2.2 * k * sh, 0.5 * k * sh, 0, 0),
             "torso": (1.8 * P.breath * b, 1.2 * wave(t, L, 0.3) - 1.5 * k * sh, -1.6 * k * sh),
             "head": (-1.4 * P.breath * b + 0.2 * P.glance * gl, 1.5 * wave(t, L, 0.15) + P.glance * gl, 1.2 * k * sh + 2 * gl),
             "right_arm": (1.6 * P.breath * b, 0, 1.0 * P.breath * b), "left_arm": (2.2 * P.breath * b, 0, -1.4 * P.breath * b),
             "right_leg": (-1.5 * k * max(0, -sh), 0, 0), "right_shin": (5 * k * max(0, -sh), 0, 0),
             "left_leg": (-1.5 * k * max(0, sh), 0, 0), "left_shin": (5 * k * max(0, sh), 0, 0),
             P.item: (1.6 * wave(t, L, 0.1) + 0.8 * b, 0.8 * sh, 0)}
        if P.free_arm:
            d[P.free_arm + "_forearm"] = (-3.5 * wave(t, L / 2, 0.25), 0, 0)
        return B.addp(base, B.V(d))
    return B.Act(name, L, True, f)


def walk_act(base, P, name="walk"):
    """The legs swing from straight (the stance's leg pose is replaced), the hips rise and fall and sway over the planted foot, the
    heel strikes and the back foot rolls off its toes, the chest counter-turns, the free arm swings, the item bounces."""
    L = P.walk_period
    legs = ("right_leg", "left_leg", "right_shin", "left_shin", "right_foot", "left_foot")
    stand = {b: v for b, v in base.items() if b not in legs}

    def f(t):
        s = wave(t, L)                                      # +1: right leg forward
        th = P.walk_thigh * s
        knee_r = P.walk_knee * max(0.0, wave(t, L, 0.5 - 0.12))
        knee_l = P.walk_knee * max(0.0, wave(t, L, -0.12))
        plant = max(0.0, -wave(t, L / 2, 0.05))            # the weight lands twice a cycle
        land = max(0.0, -wave(t, L / 2, 0.14))             # the item's bounce, a little after the step
        heel_r, heel_l = max(0.0, wave(t, L, 0.02)) ** 3, max(0.0, -wave(t, L, 0.02)) ** 3
        toe_r, toe_l = max(0.0, wave(t, L, 0.5 + 0.16)) ** 4, max(0.0, wave(t, L, 0.16)) ** 4
        w = P.sway
        d = {"hips": (0, 7 * w * s, 2.5 * w * s, 0.45 * w * s, 0, 0), "torso": (3 + 3 * plant, -9 * w * s, -2.5 * w * s),
             "head": (-3 - 2 * plant, 6 * w * s, 2 * w * s),
             "right_leg": (-th, 0, -P.stance), "left_leg": (th, 0, P.stance), "right_shin": (knee_r, 0, 0), "left_shin": (knee_l, 0, 0),
             "right_foot": (-10 * heel_r + 16 * toe_r, 0, 0), "left_foot": (-10 * heel_l + 16 * toe_l, 0, 0),
             "right_arm": (1.5 * plant, 0, 0), "left_arm": (1.5 * plant, 0, 0),
             P.item: (-P.item_bounce * (plant + land) + P.item_bounce * s, 0, 0)}
        if P.free_arm:
            sign = -1 if P.free_arm == "left" else 1
            d[P.free_arm + "_arm"] = (sign * P.arm_swing * s, 0, 2 * -sign)
            d[P.free_arm + "_forearm"] = (-8 - 10 * max(0, sign * s), 0, 0)
        return B.addp(stand, B.V(d))
    return B.Act(name, L, True, f)


def flinch(base, s=1.0):
    return B.addp(base, B.V({"torso": (-14 * s, 8 * s, -5 * s), "head": (-16 * s, -6 * s, 0), "right_arm": (10 * s, 0, 14 * s),
                             "left_arm": (10 * s, 0, -16 * s), "left_forearm": (-20 * s, 0, 0), "right_shin": (8 * s, 0, 0),
                             "left_shin": (12 * s, 0, 0), "right_leg": (-4 * s, 0, 0), "left_leg": (-6 * s, 0, 0)}))


def hit_act(base, P, name="hit", length=0.55, scale=1.0):
    """A snap back in 1 frame, a slower recovery that overshoots forward, and settle into the stance."""
    tr = B.track([(0, base, "io"), (0.06, flinch(base, scale), "snap"),
                  (0.22, B.addp(base, B.V({"torso": (4 * scale, 0, 0), "head": (3 * scale, 0, 0)})), "out"), (length, base, "io")])
    return B.Act(name, length, False, tr)


def death_act(base, kneel, slump, P, name="death", length=4.0, step="right"):
    """Recoil, stagger (one foot steps to catch the weight), the knees buckle, the kneel lands and settles, a last look up, the
    slump forward lands with a small bounce and holds. kneel and slump are the model's own (solved) poses."""
    recoil = B.addp(flinch(base, 1.5), B.V({}))
    stagger = B.addp(base, B.V({"torso": (6, -6, 8), "head": (10, 0, 0), "right_leg": (-20, 0, 6), "right_shin": (30, 0, 0),
                                "left_leg": (8, 0, -4), "left_shin": (12, 0, 0), P.item: (14, 0, 0)}))
    buckle = B.addp(stagger, dip(P, 22, 0.5))
    k2 = lambda **o: B.addp(kneel, B.V(o))
    body = B.layered(B.track([(0, base, "io"), (0.12, recoil, "snap"), (0.5, stagger, "io"), (0.85, buckle, "in"), (1.2, kneel, "snap"),
                              (1.32, k2(torso=(6, 0, 0), head=(6, 0, 0)), "out"), (1.6, kneel, "io"), (2.5, k2(head=(8, 0, 0)), "io"),
                              (2.85, k2(head=(-6, 0, 0), torso=(-3, 0, 0)), "io"), (3.5, slump, "in"),
                              (3.68, B.addp(slump, B.V({"torso": (5, 0, 0)})), "out"), (length, slump, "io")]),
                     B.lift(step, 0.3, 0.6, 8))
    return B.Act(name, length, "hold_on_last_frame", body, lock="all")


def strike_acts(name, base, wind, contact, follow, P, wind_len, rel_len, *, anticipation=0.12, load=0.06, hold=0.2,
                contact_in_windup=True, strain=0.6, step=None, recover=None, wind_layers=(), rel_layers=(), strike=()):
    """A windup and its release from three key poses (wind = fully loaded, contact = the moment it lands, follow = the end of the
    swing), with the principles built in:
      anticipation: the windup starts with a small move the other way (`anticipation` of the way back from wind) and a knee dip;
      the load: the wind pose is reached at 60 % and pushed `load` further while it holds (the tell), with a strain tremble;
      contact_in_windup: the strike's first frames are in the windup and it meets the target at the seam (damage lands on the
        release's first frame); else the windup ends loaded and the release strikes (a leap or a dash pushes off there);
      follow-through: the release snaps past contact into follow (ease "snap"), drifts a little further and holds;
      settle: it recovers through `recover` (default: halfway back with a counter-overshoot) into the stance, so it blends into idle;
      overlap: the head and the item trail the body (biped_kit.bake's lags), springs swing on.
    strike = ((fraction, pose, ease), ...): in-between keys on the strike itself, between the held load and the contact (an arc:
    a big weapon's downswing passes through them instead of cutting straight to the contact); the contact key then passes through
    at full speed. step = (side, t0, t1, height): a foot steps in the release (to catch the swing's weight). Wind keys at fractions of wind_len,
    release keys in seconds. The windup's last pose is the release's first: no pop at the seam."""
    ant = B.addp(B.mixp(base, wind, -anticipation), dip(P, 3))
    loaded = B.mixp(base, wind, 1.0 + load)
    if contact_in_windup:
        wk = [(0, base, "io"), (0.15, ant, "io"), (0.6, wind, "out"), (0.6 + hold * 0.4, loaded, "io"),
              (min(0.97, 0.6 + hold * 0.4 + 0.12), B.mixp(loaded, wind, 1.0), "io")]
        wk += [(u, p, e) for u, p, e in strike] + [(1.0, contact, "lin" if strike else "in")]
        first = contact
    else:
        wk = [(0, base, "io"), (0.15, ant, "io"), (0.6, wind, "out"), (1.0, loaded, "io")]
        first = loaded
    sm = lambda u: ss(0.6, 0.62, u) * (1 - ss(0.95, 1.0, u))
    w_layers = [lambda t: B.tremble(t, strain * sm(t / wind_len), loop=None)] + [(lambda ly: (lambda t: ly(t / wind_len)))(ly) for ly in wind_layers]
    w = B.layered(B.track([(u * wind_len, p, e) for u, p, e in wk]), *w_layers)
    over = B.mixp(contact, follow, 1.06)
    back = recover if recover is not None else B.mixp(follow, base, 0.55)
    rk = [(0, first, "io")] if not contact_in_windup else [(0, first, "lin")]
    if not contact_in_windup:
        rk.append((0.12 * rel_len, contact, "in"))
    t1 = (0.3 if contact_in_windup else 0.38) * rel_len
    rk += [(t1, follow, "snap"), (t1 + 0.12 * rel_len, over, "out"), (0.62 * rel_len, back, "io"),
           (0.82 * rel_len, B.mixp(back, base, 1.08), "io"), (rel_len, base, "io")]
    layers = list(rel_layers)
    if step:
        layers.append(B.lift(*step))
    r = B.layered(B.track(rk), *layers)
    return [B.Act(name + "_windup", wind_len, False, w), B.Act(name + "_release", rel_len, False, r)]
