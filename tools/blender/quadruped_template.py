"""Quadruped template (0.6, D81): the rig every four-legged boss uses (rig_contract.QUADRUPED), a blockout of a heavy armoured
beast, and the clip builders a quadruped boss reuses (idle, walk, run, hit, death, phase_enter, and a sample charge pair).

  python tools/blender/make_boss.py quadruped_template            (export, gates, silhouette and preview renders)

Reuse: a new quadruped calls skeleton(M, DIMS) with its own sizes (or the same), adds its own cubes and extra bones, and builds its
clips with the act builders below (idle_act, walk_act, run_act, hit_act, death_act, rear_act, charge_acts), passing its own
numbers in a Params object. Motion is made by quad_kit: feet are IK targets (planted feet never slide), tail, jaw and ears are
spring chains (they lag and settle by themselves). ironhide_behemoth.py is built this way.

Built for the boss JSON "scale": 1.0 (16 texels per block, vanilla's density): about 4.3 blocks long, 3.5 tall.
"""
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import encounter_kit as K  # noqa: E402
import quad_kit as Q  # noqa: E402
from quad_kit import V, addp, track, layered, ss, wave, Foot  # noqa: E402

META = {"body": "quadruped", "scale": 1.0, "glow_bones": ["head"], "id": "quadruped_beast"}

# ================================================================ the skeleton (shared by every quadruped built on this template)
DIMS = {
    "body": (0, 40, 22),          # pelvis: the hips; the whole beast pitches about it when it rears
    "chest": (0, 42, -6),         # the spine joint between rump and shoulders
    "neck": (0, 46, -33), "head": (0, 40, -44), "jaw": (0, 30, -48), "ear": (10, 43, -48),
    "front": {"x": 13, "hip": (40, -22), "knee": (20, -23), "ankle": (6, -22)},
    "back": {"x": 12, "hip": (42, 24), "knee": (21, 26), "ankle": (6, 25)},
    "tail": (0, 46, 33), "tail_step": 11.0, "tail_drop": 2.0,
    "back_bone": (0, 54, 10),     # optional "back" (saddle, tower base)
}


def skeleton(M, D=DIMS, tail_segments=4, ears=True, back=False):
    """Creates the contract's bones (and the optional ones asked for) at D's pivots; returns {name: Bone}."""
    B = {}
    B["root"] = M.bone("root", None, (0, 0, 0))
    B["body"] = M.bone("body", "root", D["body"])
    B["chest"] = M.bone("chest", "body", D["chest"])
    B["neck"] = M.bone("neck", "chest", D["neck"])
    B["head"] = M.bone("head", "neck", D["head"])
    B["jaw"] = M.bone("jaw", "head", D["jaw"])
    if ears:
        ex, ey, ez = D["ear"]
        B["right_ear"] = M.bone("right_ear", "head", (-ex, ey, ez))
        B["left_ear"] = M.bone("left_ear", "head", (ex, ey, ez))
    for end, parent in (("front", "chest"), ("back", "body")):
        g = D[end]
        for side, sx in (("right", -1), ("left", 1)):
            n = "%s_%s" % (end, side)
            x = sx * g["x"]
            B[n + "_leg"] = M.bone(n + "_leg", parent, (x, g["hip"][0], g["hip"][1]))
            B[n + "_shin"] = M.bone(n + "_shin", n + "_leg", (x, g["knee"][0], g["knee"][1]))
            B[n + "_foot"] = M.bone(n + "_foot", n + "_shin", (x, g["ankle"][0], g["ankle"][1]))
    tx, ty, tz = D["tail"]
    names = ["tail", "tail_2", "tail_3", "tail_4", "tail_5", "tail_6"][:tail_segments]
    for k, n in enumerate(names):
        B[n] = M.bone(n, names[k - 1] if k else "body", (tx, ty - D["tail_drop"] * k, tz + D["tail_step"] * k))
    if back:
        B["back"] = M.bone("back", "body", D["back_bone"])
    return B


def chains(names, tail_segments=4, ears=True, extra=()):
    """Spring chains for the template's soft parts: the tail (lags and whips), the jaw (flaps on impacts), the ears (flick)."""
    tail = [Q.Seg(n, f, z, "xy", push=p, limit=50) for n, f, z, p in
            (("tail", 1.4, 0.45, 0.012), ("tail_2", 1.7, 0.38, 0.015), ("tail_3", 2.1, 0.33, 0.018), ("tail_4", 2.4, 0.3, 0.02),
             ("tail_5", 2.7, 0.28, 0.022), ("tail_6", 3.0, 0.26, 0.024))[:tail_segments]]
    out = [Q.Chain(tail), Q.Chain([Q.Seg("jaw", 3.2, 0.42, "x", push=0.004, limit=20)])]
    if ears:
        out += [Q.Chain([Q.Seg("right_ear", 3.0, 0.3, "xz", push=0.01, limit=35)]),
                Q.Chain([Q.Seg("left_ear", 3.0, 0.3, "xz", push=0.01, limit=35)])]
    return out + list(extra)


# ================================================================ the blockout
STYLES = {
    "hide": K.Style(["#1c1814", "#2f2822", "#463c32", "#605244", "#7d6b58"], "dark"),
    "plate": K.Style(["#16181b", "#2c3136", "#454c54", "#66707a", "#98a2ac"], "metal"),
    "horn": K.Style(["#3a3326", "#6b604a", "#9c8f70", "#c7bb98", "#ebe2c4"], "trim"),
    "eye": K.Style(["#5a2a00", "#a85200", "#ff8a1a", "#ffc266", "#fff2cc"], "glow", glow=1.0),
}


def build_model():
    M = K.Model(META["id"], STYLES, seed=11)
    B = skeleton(M)
    b, c = B["body"], B["chest"]
    b.box("hide", (0, 37, 14), (32, 28, 40))                    # rump barrel
    b.box("plate", (0, 52, 14), (26, 3, 30))                    # back plate
    c.box("hide", (0, 38, -20), (36, 32, 30))                   # chest
    c.box("plate", (0, 56, -19), (28, 6, 20))                   # shoulder hump plate
    B["neck"].box("hide", (0, 40, -38), (24, 22, 12))
    B["head"].box("hide", (0, 37, -53), (20, 14, 18))
    B["head"].box("hide", (0, 31, -65), (14, 10, 8))            # snout
    B["head"].box("plate", (0, 44, -58), (22, 4, 8))            # brow plate
    for sx in (-1, 1):
        B["head"].box("eye", (sx * 10.5, 38, -59), (1, 2, 2))
        B["head"].box("horn", (sx * 8, 28, -71), (3, 3, 8), rotation=(-25, 0, 0), pivot=(sx * 8, 28, -67))   # tusks
    B["jaw"].box("hide", (0, 26, -57), (12, 5, 16))
    for s, sx in (("right", -1), ("left", 1)):
        B[s + "_ear"].box("hide", (sx * 12.5, 43, -48), (5, 6, 1))
    for end in ("front", "back"):
        g = DIMS[end]
        for s, sx in (("right", -1), ("left", 1)):
            n = "%s_%s" % (end, s)
            x = sx * g["x"]
            # sized from the skeleton, one unit of overlap at each joint
            B[n + "_leg"].box("hide", (x, (g["hip"][0] + g["knee"][0]) / 2, (g["hip"][1] + g["knee"][1]) / 2), (11, g["hip"][0] - g["knee"][0] + 2, 12))
            B[n + "_shin"].box("hide", (x, (g["knee"][0] + g["ankle"][0]) / 2, (g["knee"][1] + g["ankle"][1]) / 2), (9, g["knee"][0] - g["ankle"][0] + 2, 10))
            B[n + "_shin"].box("plate", (x, (g["knee"][0] + g["ankle"][0]) / 2 + 1, g["knee"][1] - 5.5), (10, 12, 1))
            B[n + "_foot"].box("hide", (x, 3, g["ankle"][1] - 1), (12, 6, 13))
    for k, n in enumerate(("tail", "tail_2", "tail_3", "tail_4")):
        bn = M.bones[n]
        w = 9 - 2 * k
        bn.box("hide", (0, bn.pivot[1], bn.pivot[2] + 5.5), (w, w, 11))
    B["tail_4"].box("plate", (0, M.bones["tail_4"].pivot[1], M.bones["tail_4"].pivot[2] + 8), (7, 6, 6))
    return M


# ================================================================ motion parameters (a model passes its own)
class Params:
    walk_period = 1.4
    walk_stride = 28.0            # units the foot travels under the body per stance
    walk_duty = 0.68
    walk_lift = 7.0
    run_period = 0.8
    run_stride = 32.0
    run_duty = 0.52
    run_lift = 10.0
    idle_period = 4.0
    bob = 1.0                     # how much the body rises and falls (scale of the template's amounts)
    roll = 1.0
    head = 1.0
    tail_rest = (-28.0, 0.0, 0.0)  # the tail's authored hang (file degrees on "tail"): it droops behind
    size = 1.0                    # body size against this template's beast (chest height 42): scales the moves' position offsets
                                  # (how far the chest drops when it dies, ...), so a smaller beast's parts do not come apart


LATERAL = {"back_left": 0.0, "front_left": 0.25, "back_right": 0.5, "front_right": 0.75}   # touchdown phases: LH, LF, RH, RF
TROT = {"front_right": 0.0, "back_left": 0.0, "front_left": 0.5, "back_right": 0.5}


def tail_hang(P, extra=(0, 0, 0)):
    return {"tail": (P.tail_rest[0] + extra[0], extra[1], extra[2]), "tail_2": (8, 0, 0), "tail_3": (6, 0, 0), "tail_4": (4, 0, 0)}


def idle_act(rig, P, name="idle", tail_segments=4):
    """Breathing (chest and shoulders rise), a slow weight shift side to side, the head looking round and back, an ear flick each
    side, a lazy tail sway, and one hind foot lifted and set down again (shifting its weight)."""
    L = P.idle_period
    look = track([(0, V({}), "io"), (0.9, V({"neck": (0, 0, 0), "head": (2, -9, -2)}), "io"), (1.7, V({"head": (2, -9, -2)}), "hold"),
                  (2.4, V({"head": (-1, 7, 1.5)}), "io"), (3.2, V({"head": (-1, 7, 1.5)}), "hold"), (L, V({}), "io")])

    def body(t):
        br = wave(t, L / 2)                                  # two breaths per loop
        sh = wave(t, L, 0.1)                                 # one weight shift per loop
        p = V({"body": (0.4 * br, 0, 1.2 * sh * P.roll, 0.6 * sh, 0.3 * br * P.bob, 0),
               "chest": (-0.9 * br, 0, -0.5 * sh * P.roll, 0, 0.35 * br * P.bob, 0),
               "neck": (1.2 * br, 0, 0), "head": (-1.0 * wave(t, L / 2, 0.15), 0, 0),
               "jaw": (1.5 + 1.5 * max(0.0, wave(t, L / 2, 0.05)), 0, 0)})
        p = addp(p, look(t), P.head)
        flick_r = math.exp(-((t - 1.25) / 0.06) ** 2)
        flick_l = math.exp(-((t - 2.95) / 0.06) ** 2)
        p = addp(p, V({"right_ear": (-25 * flick_r, 0, 18 * flick_r), "left_ear": (-25 * flick_l, 0, -18 * flick_l)}))
        sway = 10 * wave(t, L, 0.3) + 5 * math.exp(-((t - 3.4) / 0.12) ** 2)        # a lazy sway and one flick near the end
        p = addp(p, V(tail_hang(P, (2 * wave(t, L / 2, 0.4), sway, 0))))
        return p

    def feet(t):
        f = Q.planted(rig)
        s = (t - 1.9) / 0.5                                 # back_left lifts, eases its weight and sets down on the same spot
        if 0 < s < 1:
            h = rig.legs["back_left"].home
            f["back_left"] = Q.step(h, h.moved(dz=-1.5), s, 3.5)
        return f
    return Q.Act(name, L, True, body, feet)


def walk_act(rig, P, name="walk"):
    """Four-beat lateral-sequence walk: hind foot, then the fore foot of the same side a quarter cycle later. The hips drop over
    each landing hind foot and roll toward the leg that swings; the shoulders do the same a quarter later; the head nods after
    every front footfall (it lags); the tail swings against the hips."""
    L, D = P.walk_period, P.walk_duty

    def body(t):
        u = t / L
        hb = -0.9 * P.bob * (0.5 + 0.5 * math.cos(2 * math.pi * (2 * u - 0.08)))         # hind landings at 0 and 0.5
        cb = -0.9 * P.bob * (0.5 + 0.5 * math.cos(2 * math.pi * (2 * u - 0.58)))         # front landings at 0.25 and 0.75
        roll_h = 2.6 * P.roll * math.sin(2 * math.pi * (u - 0.1))
        roll_c = 2.2 * P.roll * math.sin(2 * math.pi * (u - 0.35))
        yaw = 2.0 * math.sin(2 * math.pi * (u - 0.2))
        nod = 2.4 * P.head * math.cos(2 * math.pi * (2 * u - 0.68))                     # head dips just after a front footfall
        p = V({"body": (0.6 * math.cos(2 * math.pi * (2 * u - 0.1)), yaw, roll_h, 0, hb, 0),
               "chest": (0.8 * math.cos(2 * math.pi * (2 * u - 0.6)), -1.4 * yaw, roll_c - roll_h, 0, cb - hb, 0),
               "neck": (2 + 0.5 * nod, -0.6 * yaw, -0.5 * roll_c, 0, 0, 0),
               "head": (nod, 0.5 * yaw, -0.4 * roll_c), "jaw": (2, 0, 0)})
        return addp(p, V(tail_hang(P, (3 * math.cos(2 * math.pi * (2 * u)), -9 * math.sin(2 * math.pi * (u - 0.3)), 0))))

    def feet(t):
        return Q.gait_feet(rig, t, L, LATERAL, D, P.walk_stride, P.walk_lift)
    return Q.Act(name, L, True, body, feet)


def run_act(rig, P, name="run"):
    """Heavy trot: diagonal pairs together, the body bounces on every footfall and leans into the run, head low and forward,
    the tail up and streaming."""
    L, D = P.run_period, P.run_duty

    def body(t):
        u = t / L
        bounce = -1.8 * P.bob * (0.5 + 0.5 * math.cos(2 * math.pi * (2 * u - 0.12)))
        roll = 2.5 * P.roll * math.sin(2 * math.pi * (u - 0.15))
        p = V({"body": (-1.5 + 1.2 * math.cos(2 * math.pi * (2 * u - 0.2)), 1.5 * math.sin(2 * math.pi * u), roll, 0, bounce - 1.0, 0),
               "chest": (2.5 + 1.0 * math.cos(2 * math.pi * (2 * u - 0.35)), -2 * math.sin(2 * math.pi * u), -0.6 * roll, 0, -0.6, 0),
               "neck": (6, 0, 0), "head": (4 + 3 * math.cos(2 * math.pi * (2 * u - 0.55)), 0, 0),
               "jaw": (5 + 2 * math.cos(2 * math.pi * (2 * u - 0.6)), 0, 0),
               "right_ear": (25, 0, -10), "left_ear": (25, 0, 10)})
        return addp(p, V(tail_hang(P, (22 + 3 * math.cos(4 * math.pi * u), -6 * math.sin(2 * math.pi * (u - 0.3)), 0))))

    def feet(t):
        return Q.gait_feet(rig, t, L, TROT, D, P.run_stride, P.run_lift, tilt=24)
    return Q.Act(name, L, True, body, feet)


def hit_act(rig, P, name="hit", length=0.6):
    """Flinch: the head jerks up and away, the shoulders recoil back, the near ear pins, the tail lashes; the feet stay."""
    hit = track([(0, V({}), "io"), (0.07, V({"chest": (-5, 6, 3, 0, 0.5, 2.5), "body": (-1, 2, 2), "neck": (-6, 8, 0), "head": (-10, 12, 6),
                                            "jaw": (10, 0, 0), "right_ear": (40, 0, -20), "left_ear": (30, 0, 15)}), "snap"),
                 (0.3, V({"chest": (1, -1, -0.5), "head": (2, -2, -1), "jaw": (3, 0, 0)}), "io"), (length, V({}), "io")])

    def body(t):
        return addp(hit(t), V(tail_hang(P, (12 * math.exp(-((t - 0.1) / 0.08) ** 2), 18 * math.exp(-((t - 0.12) / 0.1) ** 2), 0))))
    return Q.Act(name, length, False, body, lambda t: Q.planted(rig))


def death_act(rig, P, name="death", length=4.4):
    """Hurt roar, a stagger, the front knees buckle first (the chest drops to the ground), then the hind legs fold under, it
    rolls onto its side, the head comes down last, the jaw falls slack, one last flick of the tail."""
    F, Bk = rig.legs["front_right"].home, rig.legs["back_right"].home
    body = track([
        (0.0, V({}), "io"),
        (0.35, V({"chest": (-6, 0, 0, 0, 1, 0), "neck": (-10, 0, 0), "head": (-14, 0, 0), "jaw": (30, 0, 0)}), "out"),       # hurt roar
        (0.9, V({"body": (0, -3, 4, 1.5, 0, 0), "chest": (2, -4, 5), "neck": (4, 6, 0), "head": (6, 10, 4), "jaw": (12, 0, 0)}), "io"),
        (1.6, V({"body": (-8, -2, 3, 0, -2, 0), "chest": (10, -3, 4, 0, -12, -2), "neck": (10, 4, 0), "head": (8, 6, 3), "jaw": (8, 0, 0)}), "in"),
        (1.75, V({"body": (-9, -2, 3, 0, -2.5, 0), "chest": (11, -3, 4, 0, -13, -2), "neck": (12, 4, 0), "head": (10, 6, 3)}), "snap"),
        (2.6, V({"body": (0, -2, 4, 0, -15, 0), "chest": (6, -2, 3, 0, -10, -2), "neck": (8, 4, 0), "head": (6, 6, 3), "jaw": (6, 0, 0)}), "in"),
        (2.75, V({"body": (0, -2, 4, 0, -16, 0), "chest": (6, -2, 3, 0, -10.5, -2), "neck": (9, 4, 0)}), "snap"),
        (3.5, V({"body": (0, -3, 18, 0, -15, 0), "chest": (4, -2, 4, 0, -10, -2), "neck": (14, 6, 6), "head": (18, 10, 10), "jaw": (22, 0, 0)}), "io"),
        (length, V({"body": (0, -3, 19, 0, -15.5, 0), "chest": (4, -2, 4, 0, -10, -2), "neck": (16, 6, 6), "head": (20, 10, 11), "jaw": (24, 0, 0)}), "io"),
    ])
    knee_f = track([(0, V({}), "io"), (1.0, V({}), "io"), (1.7, V({"x": (1, 0, 0)}), "in"), (length, V({"x": (1, 0, 0)}), "io")])
    knee_b = track([(0, V({}), "io"), (1.9, V({}), "io"), (2.7, V({"x": (1, 0, 0)}), "in"), (length, V({"x": (1, 0, 0)}), "io")])

    def b(t):
        p = {k: (v[0], v[1], v[2], v[3] * P.size, v[4] * P.size, v[5] * P.size) for k, v in body(t).items()}
        flick = 20 * math.exp(-((t - 3.9) / 0.1) ** 2)
        droop = -10 * ss(2.6, 3.5, t)
        return addp(p, V(tail_hang(P, (droop, 10 * ss(2.6, 3.5, t) + flick, 0))))

    def feet(t):
        f = Q.planted(rig)
        kf, kb = knee_f(t)["x"][0], knee_b(t)["x"][0]
        for s in ("front_right", "front_left"):
            h = rig.legs[s].home
            f[s] = Foot(h.x, h.y - 1.0 * kf, h.z + 10 * kf, 70 * kf, True)              # the foot folds back: kneeling
        for s in ("back_right", "back_left"):
            h = rig.legs[s].home
            f[s] = Foot(h.x, h.y - 1.0 * kb, h.z - 8 * kb, -55 * kb, True)               # hind legs fold forward under the belly
        return f
    return Q.Act(name, length, "hold_on_last_frame", b, feet, floor=True)


def rear_act(rig, P, name="phase_enter", length=2.4, roar=True):
    """Phase change: dips (anticipation), rears up on the hind legs with the front legs pawing the air, roars at the top with the
    head thrashing, crashes down (compress) and settles."""
    lift = track([(0, V({}), "io"),
                  (0.35, V({"body": (2, 0, 0, 0, -3, 0), "chest": (5, 0, 0, 0, -2, 0), "neck": (8, 0, 0), "head": (8, 0, 0)}), "io"),
                  (0.9, V({"body": (-34, 0, 0, 0, 2, 0), "chest": (-6, 0, 0), "neck": (-10, 0, 0), "head": (-18, 0, 0), "jaw": (20, 0, 0)}), "out"),
                  (1.45, V({"body": (-36, 0, 0, 0, 2.5, 0), "chest": (-4, 0, 0), "neck": (-16, 0, 0), "head": (-30, 0, 0), "jaw": (42, 0, 0)}), "io"),
                  (1.7, V({"body": (2, 0, 0, 0, -3.5, 0), "chest": (7, 0, 0, 0, -2, 0), "neck": (10, 0, 0), "head": (10, 0, 0), "jaw": (10, 0, 0)}), "in"),
                  (1.85, V({"body": (1.2, 0, 0, 0, -2.5, 0), "chest": (4, 0, 0, 0, -1, 0), "neck": (5, 0, 0), "head": (5, 0, 0)}), "snap"),
                  (length, V({}), "io")])
    thrash = lambda t: V({"head": (0, 16 * math.sin((t - 0.95) * 18) * ss(0.95, 1.05, t) * (1 - ss(1.35, 1.5, t)), 6 * math.sin((t - 0.95) * 18)
                                   * ss(0.95, 1.05, t) * (1 - ss(1.35, 1.5, t)))}) if roar else V({})

    def body(t):
        p = addp(lift(t), thrash(t))
        return addp(p, V(tail_hang(P, (10 * ss(0.4, 0.9, t) * (1 - ss(1.6, 1.9, t)), 0, 0))))

    return Q.Act(name, length, False, body, _rear_feet(rig, lift, 0.45, 0.85, 1.55, 1.7))


def _rear_feet(rig, lift, up0, up1, down0, down1, paw=1.0):
    """Feet for a rearing move: hind feet planted; front feet planted until up0, then tucked under the chest and pawing in the air
    (expressed relative to the lifted chest), back on their home spots at down1."""
    import numpy as np

    def feet(t):
        f = Q.planted(rig)
        up = ss(up0, up1, t) * (1 - ss(down0, down1, t))
        if up <= 0:
            return f
        mats = K.fk(rig.geo, Q.to_kit(lift(t)))
        for k, s in enumerate(("front_right", "front_left")):
            lg = rig.legs[s]
            h = lg.home
            # a tucked paw: under the shoulder, a bit forward, knee bent; pawing cycles forward and back
            pw = paw * math.sin((t - up0) * 10 + k * 2.2)
            loc = np.array([h.x, lg.piv[1] - 22 + 4 * pw, lg.piv[2] - 6 - 5 * pw, 1.0])
            air = (mats["chest"] @ loc)[:3]
            ground = np.array([h.x, h.y, h.z])
            p = ground + (air - ground) * up
            f[s] = Foot(p[0], p[1], p[2], 35 * up + 20 * pw * up, False)
        return f
    return feet


def charge_acts(rig, P, name="charge", wind=1.5, rel=1.4):
    """The charge (the quality bar's own example): the head drops, a front foot scrapes the ground twice, the front legs dig in,
    the hindquarters drop and the whole body coils and trembles; then it explodes forward: hind legs drive, the first leaping
    strides (a gallop in place: the dash itself moves the boss), a braced skid with the front feet planted ahead, and a settle."""
    coil = V({"body": (-16, 0, 0, 0, -12, 4), "chest": (10, 0, 0, 0, -2, 0), "neck": (30, 0, 0), "head": (34, 0, 0), "jaw": (8, 0, 0),
              "right_ear": (40, 0, -15), "left_ear": (40, 0, 15)})
    wb = track([(0, V({}), "io"),
                (0.22, V({"chest": (6, 0, 0, 0, -1, 0), "neck": (10, 0, 0), "head": (14, 0, 0), "jaw": (4, 0, 0), "right_ear": (30, 0, -10), "left_ear": (30, 0, 10)}), "out"),
                (0.9, V({"body": (-5, 2, 0, 0, -4.5, 1.5), "chest": (10, -2, 0, 0, -0.8, 0), "neck": (16, 0, 0), "head": (20, 0, 0), "jaw": (6, 0, 0),
                         "right_ear": (35, 0, -12), "left_ear": (35, 0, 12)}), "io"),
                (wind, coil, "io")])

    def wbody(t):
        p = wb(t)
        strain = ss(wind - 0.45, wind, t)
        e = t - wind                                                        # every tremble and lash is 0 at the last frame
        rk = math.sin(2 * math.pi * (t - 0.45) / 0.42) * ss(0.45, 0.6, t) * (1 - ss(1.12, 1.29, t))   # the pre-load: two rocks back and forth
        p = addp(p, V({"body": (2.5 * rk, 0, 0, 0, -1.2 * abs(rk), 3.0 * rk), "chest": (-1.5 * rk, 0, 0), "head": (2 * rk, 0, 0)}))
        p = addp(p, V({"chest": (0.8 * strain * math.sin(e * 47), 0, 0.6 * strain * math.sin(e * 39)),
                       "head": (0.6 * strain * math.sin(e * 53), 0.5 * strain * math.sin(e * 31), 0)}))
        return addp(p, V(tail_hang(P, (42 * ss(0.5, 1.2, t) + 6 * math.sin(e * 9) * ss(0.6, 1.0, t), 12 * math.sin(e * 7), 0))))

    def wfeet(t):
        f = Q.planted(rig)
        h = rig.legs["front_right"].home
        for k, t0 in enumerate((0.3, 0.68)):                                # two scrapes: lift forward, drag back along the ground
            s = (t - t0) / 0.36
            if 0 < s < 1:
                a = h.moved(dz=-1)
                if s < 0.4:
                    f["front_right"] = Q.step(a, h.moved(dz=-9), s / 0.4, 4)
                else:
                    x = (s - 0.4) / 0.6
                    f["front_right"] = Foot(h.x, h.y, h.z - 9 + 10 * x * x * (3 - 2 * x), -4, True)
        dig = ss(0.95, 1.35, t)                                             # the front feet dig in ahead and splay out, toes down
        for s in ("front_right", "front_left"):
            if dig > 0 and not (s == "front_right" and t < 1.04):
                sx = -1.0 if s == "front_right" else 1.0
                f[s] = f[s].moved(dx=sx * 3.5 * dig, dz=-4 * dig, tilt=f[s].tilt + 10 * dig)
        return f

    gp = 0.34                                                               # gallop stride period
    GALLOP = {"back_left": 0.0, "back_right": 0.1, "front_left": 0.45, "front_right": 0.56}
    rb = track([(0, coil, "io"),
                (0.12, V({"body": (9, 0, 0, 0, 5, -8), "chest": (-3, 0, 0, 0, 1.5, -2), "neck": (-2, 0, 0), "head": (4, 0, 0), "jaw": (16, 0, 0),
                          "right_ear": (45, 0, -15), "left_ear": (45, 0, 15)}), "out"),
                (0.7, V({"body": (-4, 0, 0, 0, 0, 0), "chest": (2, 0, 0), "neck": (8, 0, 0), "head": (12, 0, 0), "jaw": (10, 0, 0),
                         "right_ear": (45, 0, -15), "left_ear": (45, 0, 15)}), "lin"),
                (0.92, V({"body": (6, 0, 0, 0, -2, 0), "chest": (6, 0, 0, 0, -1.5, 0), "neck": (2, 0, 0), "head": (-4, 0, 0), "jaw": (2, 0, 0)}), "out"),
                (1.12, V({"body": (-1, 0, 0), "chest": (-1, 0, 0), "head": (2, 6, 3)}), "io"),
                (rel, V({}), "io")])

    def rbody(t):
        g = ss(0.1, 0.18, t) * (1 - ss(0.62, 0.75, t))
        rock = V({"body": (5 * g * math.sin(2 * math.pi * t / gp), 0, 0, 0, 2 * g * math.sin(2 * math.pi * t / gp + 1), 0),
                  "chest": (-4 * g * math.sin(2 * math.pi * t / gp + 0.8), 0, 0)})
        shake = V({"head": (0, 10 * math.sin((t - 1.0) * 26) * ss(1.0, 1.06, t) * (1 - ss(1.2, 1.32, t)), 0)})
        p = addp(addp(rb(t), rock), shake)
        return addp(p, V(tail_hang(P, (30 * (1 - ss(0.7, 1.2, t)), 0, 0))))

    def rfeet(t):
        f = Q.planted(rig)
        coiled = wfeet(wind)
        if t < 0.06:
            return {k: coiled[k] if k.startswith("front") else f[k] for k in f}
        g = ss(0.04, 0.2, t) * (1 - ss(0.62, 0.72, t))
        run = Q.gait_feet(rig, t, gp, GALLOP, 0.38, 34, 12, tilt=30)
        out = {}
        for k in f:
            a = coiled[k] if k.startswith("front") else f[k]
            r = run[k]
            if t < 0.72:
                out[k] = Foot(a.x + (r.x - a.x) * g, a.y + (r.y - a.y) * g, a.z + (r.z - a.z) * g, a.tilt + (r.tilt - a.tilt) * g, r.grounded)
            else:
                brace = ss(0.72, 0.82, t) * (1 - ss(1.0, 1.25, t))          # front feet planted ahead, braced: the skid
                dz = -8 * brace if k.startswith("front") else 3 * brace
                out[k] = f[k].moved(dz=dz, tilt=-10 * brace if k.startswith("front") else 0)
        return out
    return [Q.Act(name + "_windup", wind, False, wbody, wfeet), Q.Act(name + "_release", rel, False, rbody, rfeet)]


# ================================================================ build
def make_rig(M, extra_chains=(), stand=-3.0):
    M.paint()
    geo = M.to_geo_bones()
    names = {b["name"] for b in geo}
    tail_n = sum(1 for n in ("tail", "tail_2", "tail_3", "tail_4", "tail_5", "tail_6") if n in names)
    return Q.Rig(geo, chains(names, tail_n, "right_ear" in names, extra_chains), stand=stand)


def build():
    M = build_model()
    rig = make_rig(M)
    P = Params()
    idle = idle_act(rig, P)
    base = Q.idle_base(rig, idle)
    clips = Q.bake(rig, [idle, walk_act(rig, P), run_act(rig, P)], base=base)
    clips += Q.bake(rig, [hit_act(rig, P), death_act(rig, P), rear_act(rig, P)], base=base)
    clips += Q.bake(rig, charge_acts(rig, P), chained=True, base=base)
    return M, clips, META
