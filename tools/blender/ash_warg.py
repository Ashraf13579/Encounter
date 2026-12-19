"""The Ash Warg (0.6, the quadruped template's second beast, built to prove the template; see docs/TEMPLATES.md): a big lean
wolf of the burnt forests, ash-grey with cinders glowing in its ruff and along its spine. A mini-boss: fast, no armour to break,
no tower; it pounces on you and howls.

Everything here is what a map maker writes for a new quadruped on quadruped_template:
  1. DIMS: the template's skeleton with its own pivots (a lean wolf instead of a heavy beast), 4 tail segments, ears.
  2. STYLES + build_model(): its own cubes and colours.
  3. Params: its own gait numbers (faster, longer strides, more bob, the tail carried low).
  4. Two abilities written as Acts (pounce, howl); idle, walk, run, hit and death are the template's builders as they are.

  python tools/blender/make_boss.py ash_warg [--strips side,front34] [--ship .]

Built for the boss JSON "scale": 1.0 (16 texels per block): about 2.4 blocks nose to rump (3.6 with the tail), 2.3 to the
shoulders' ruff, 2.7 to the ear tips.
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

META = {"body": "quadruped", "scale": 1.0, "id": "ash_warg", "glow_bones": ["head", "chest", "body", "neck", "tail_4"]}

# ================================================================ 1. the skeleton: the template's bones, a wolf's pivots
DIMS = dict(T.DIMS,
            body=(0, 28, 14), chest=(0, 30, -6), neck=(0, 33, -16), head=(0, 36, -24), jaw=(0, 31.5, -31), ear=(4, 41, -26),
            front={"x": 6, "hip": (28, -12), "knee": (15, -13), "ankle": (4, -12)},
            back={"x": 6, "hip": (28, 19), "knee": (16, 17), "ankle": (4, 20)},
            tail=(0, 31, 23), tail_step=8.0, tail_drop=1.0)


# ================================================================ 2. look
def fur(w, h, face, rng):
    """Fur: strands running down the sides (streaks), darker toward the belly line, soft clumps; the top lighter."""
    i, j = grid(w, h)
    v = j / max(h - 1, 1)
    b = blotch(w, h, rng, 3)
    if face in K.SIDE:
        streak = np.sin(i * 2.1 + 3.0 * b + rng.uniform(0, 6))
        idx = 2.6 - 0.7 * v + 0.35 * b + 0.35 * (streak > 0.6) - 0.35 * (streak < -0.75) + 0.12 * rng.uniform(-1, 1, (h, w))
        if h >= 4:
            idx[h - 1, :] -= 0.4 * (rng.uniform(0, 1, w) < 0.6)                      # ragged lower edge
        return idx
    if face == "up":
        return 2.9 + 0.4 * b + 0.15 * rng.uniform(-1, 1, (h, w))
    return 1.4 + 0.3 * b


def cinders(w, h, face, rng):
    """Glowing cracks: hot points on a dark bed (the glowmask makes the bright texels shine at night)."""
    b = blotch(w, h, rng, 2)
    hot = rng.uniform(0, 1, (h, w)) < 0.35
    return 1.0 + 1.6 * b + 1.6 * hot


STYLES = {
    "fur": K.Style(["#3e3a35", "#615a52", "#877e72", "#aba293", "#cfc6b6"], "dark", painter=fur),
    "saddle": K.Style(["#1c1a18", "#2e2b28", "#423e39", "#58534c", "#716b62"], "dark", painter=fur),      # charcoal back
    "pale": K.Style(["#7a7468", "#a0988a", "#c2bbab", "#dcd5c6", "#f0ebe0"], "dark", painter=fur),        # belly, muzzle, chest
    "paw": K.Style(["#121110", "#1e1c1a", "#2e2b28", "#403c37", "#56514a"], "dark"),
    "nose": K.Style(["#070606", "#101010", "#1a1919", "#2a2828", "#3c3a39"], "dark"),
    "teeth": K.Style(["#8a8070", "#b0a690", "#d2c9b0", "#e9e2cc", "#faf6ea"], "trim"),
    "mouth": K.Style(["#140707", "#2c0c0b", "#4c1714", "#702620", "#923a30"], "dark"),
    "eye": K.Style(["#7a2a00", "#d65a00", "#ff9a2a", "#ffd070", "#fff6d8"], "glow", glow=1.0),
    "cinder": K.Style(["#3a0d00", "#8a2600", "#ff5a14", "#ffa040", "#ffe2b0"], "glow", glow=1.0, painter=cinders),
}


def build_model():
    M = K.Model(META["id"], STYLES, seed=23)
    B = T.skeleton(M, DIMS, tail_segments=4, ears=True)
    b, c, n, hd, jw = B["body"], B["chest"], B["neck"], B["head"], B["jaw"]
    # ---- the trunk: a deep chest and a tucked-up waist (the wolf's wedge)
    c.box("fur", (0, 29, -10), (15, 16, 18))
    c.box("pale", (0, 22.5, -11), (11, 3, 14))                                  # chest floor
    c.box("saddle", (0, 37.5, -8), (12, 2, 16))                                 # dark withers
    b.box("fur", (0, 29.5, 10), (13, 11, 22))                                   # loins, tucked up under the belly
    b.box("fur", (0, 30, -2), (12, 11, 8))                                      # the waist reaches into the chest: no gap when the spine bends
    b.box("pale", (0, 24, 8), (9, 1, 14))
    b.box("saddle", (0, 35.5, 10), (10, 2, 20))
    b.box("fur", (0, 29, 20), (14, 12, 6))                                      # haunches
    for k, z in enumerate((-12, -6, 0, 6, 12)):                                 # the ember spine: cinders down the back
        (c if z < 0 else b).box("cinder", (0, (38.6 if z < 0 else 36.6) + 0.2 * (k % 2), z), (2, 1, 3))
    for sx in (-1, 1):                                                          # C138, C139: ember seams along both flanks, so the
        c.box("cinder", (sx * 7.5, 31, -10), (1, 2, 12))                        # body reads at night at default brightness
        b.box("cinder", (sx * 6.5, 31.5, 10), (1, 2, 16))
        b.box("cinder", (sx * 7, 28, 20), (1, 2, 5))                            # down over the haunch
        c.box("cinder", (sx * 7.5, 26, -14), (1, 4, 1))                         # a crack down the shoulder
    # ---- the ruff: a mane of shaggy fur round the neck and shoulders, cinders glowing in it
    n.box("fur", (0, 33, -17), (12, 12, 10))
    n.box("fur", (0, 32, -13), (15, 15, 6))                                     # ruff core
    n.box("saddle", (0, 41, -14), (11, 3, 8))
    for sx in (-1, 1):
        # shaggy tiers instead of one slab: tufts hang from the core and flare out and down at different angles, so the ruff's
        # outline breaks up from the front (C131; it read as a box)
        for (x, y, z), size, ang in (((8, 35, -13), (3, 6, 5), 22), ((8.5, 29.5, -13.5), (3, 7, 5), 12), ((7.5, 25, -14), (3, 5, 4), 30)):
            n.box("fur", (sx * x, y, z), size, rotation=(0, 0, -sx * ang), pivot=(sx * (x - 1.5), y + size[1] / 2, z),
                  tone=0.06 if size[1] == 7 else 0.0)
        n.box("fur", (sx * 4.5, 40, -12), (4, 3, 5), rotation=(0, 0, -sx * 18), pivot=(sx * 2.5, 39.5, -12), tone=0.05)
        n.box("cinder", (sx * 8.7, 33, -12), (1, 3, 2))
        n.box("cinder", (sx * 7.6, 37.5, -15), (1, 2, 2))
    n.box("pale", (0, 26, -15), (9, 5, 6))                                      # throat ruff, pale
    # ---- the head: broad skull, long muzzle, ears up
    hd.box("fur", (0, 36, -27.5), (11, 10, 12))                                 # skull, set into the ruff
    hd.box("saddle", (0, 41.5, -27), (8, 1, 8))
    hd.box("fur", (0, 34, -37), (7, 5, 9))                                      # muzzle
    hd.box("pale", (0, 32, -37.5), (6, 1, 8))
    hd.box("nose", (0, 35, -41.6), (3, 2, 1))
    hd.box("saddle", (0, 38.5, -33.5), (6, 2, 3))                               # brow ridge
    for sx in (-1, 1):
        hd.box("eye", (sx * 3.5, 36.5, -33.7), (2, 2, 1))                      # ember eyes under the brow (C138, C139: 2 x 2, out of its shade)
        hd.box("fur", (sx * 5.5, 33.5, -27), (2, 6, 7), tone=-0.05)             # cheek fur
        hd.box("teeth", (sx * 2.5, 31, -40), (1, 2, 1))                         # upper fangs
    jw.box("fur", (0, 30, -36), (6, 3, 9))
    jw.box("mouth", (0, 31.5, -36), (5, 1, 8))
    jw.box("teeth", (0, 32, -40), (5, 1, 1))
    for sx in (-1, 1):
        jw.box("teeth", (sx * 2, 33, -39.5), (1, 1, 1))                    # lower fangs
    for side, sx in (("right", -1), ("left", 1)):
        e = B[side + "_ear"]
        ex = sx * 4
        e.box("fur", (ex, 43, -26), (3, 5, 2))
        e.box("saddle", (ex, 46, -26), (2, 2, 1))
        e.box("pale", (ex, 43, -27.5), (1, 3, 1))
    # ---- legs: lean, long, dark paws
    for end in ("front", "back"):
        g = DIMS[end]
        for s, sx in (("right", -1), ("left", 1)):
            nm = "%s_%s" % (end, s)
            x = sx * g["x"]
            (hy, hz), (ky, kz), (ay, az) = g["hip"], g["knee"], g["ankle"]
            if end == "front":
                B[nm + "_leg"].box("fur", (x, (hy + ky) / 2, (hz + kz) / 2), (5, hy - ky + 2, 7))
            else:
                B[nm + "_leg"].box("fur", (x, (hy + ky) / 2 + 1, (hz + kz) / 2 + 1), (6, hy - ky + 4, 10))   # thigh
            B[nm + "_shin"].box("fur", (x, (ky + ay) / 2, (kz + az) / 2), (4, ky - ay + 2, 4))
            B[nm + "_shin"].box("saddle", (x, (ky + ay) / 2, (kz + az) / 2 + 2), (4, ky - ay - 2, 1), tone=0.1)
            f = B[nm + "_foot"]
            f.box("paw", (x, 2, az - 1.5), (5, 4, 7))
            for dx in (-2, 0, 2):
                f.box("teeth", (x + dx, 0.5, az - 5.5), (1, 1, 1), tone=-0.2)   # claws
    # ---- tail: bushy, carried low, tipped with embers
    widths = (5, 7, 7, 5)
    for k, nm in enumerate(("tail", "tail_2", "tail_3", "tail_4")):
        bn = B[nm]
        px, py, pz = bn.pivot
        w = widths[k]
        bn.box("fur", (0, py, pz + DIMS["tail_step"] / 2), (w, w, DIMS["tail_step"] + 1))
        bn.box("saddle", (0, py + w / 2, pz + DIMS["tail_step"] / 2), (max(w - 2, 2), 1, DIMS["tail_step"] - 1))
    t4 = B["tail_4"]
    t4.box("cinder", (0, t4.pivot[1], t4.pivot[2] + 8.5), (3, 3, 2))
    return M


# ================================================================ 3. motion numbers
class Params(T.Params):
    walk_period = 1.05
    walk_stride = 22.0
    walk_duty = 0.64
    walk_lift = 6.0
    run_period = 0.5
    run_stride = 30.0
    run_duty = 0.45
    run_lift = 9.0
    idle_period = 3.6
    bob = 0.9
    roll = 0.8
    head = 1.2
    tail_rest = (-38.0, 0.0, 0.0)          # a wolf carries its tail low
    size = 0.68                            # chest height 30 against the template's 42 + leaner


# the in-game reel (tools/blender/ingame_reel/build_reel_quad.py . OUT ash_warg)
REEL = {"late": ["phase_enter", "death"], "first_phase": "hunt", "crop": [180, 150, 1100, 667], "square": [380, 150, 897, 667],
        "phase_starts": {"phase_enter": "frenzy", "death": "frenzy", "idle": "hunt"},
        "notes": {"pounce_windup": "locks on, sinks into a crouch, hind feet gather, two rump waggles (16 ticks)",
                  "pounce_release": "springs (the leap moves the boss), stretches, lands front feet first: the slam",
                  "howl_windup": "head down, a long breath in, the head rises (20 ticks)",
                  "howl_release": "head thrown back: the howl (slowness, or in the frenzy the pack answers)",
                  "phase_enter": "frenzy (40 %): it howls"}}

WIND = {"pounce": 0.8, "howl": 1.0}         # = the boss JSON telegraphs (16 t and 20 t)


# ================================================================ 4. abilities
def tail(P, x=0.0, y=0.0, z=0.0, t2=(8, 0, 0), t3=(6, 0, 0), t4=(4, 0, 0)):
    return {"tail": (P.tail_rest[0] + x, y, z), "tail_2": t2, "tail_3": t3, "tail_4": t4}


def pounce_acts(rig, P, wind=WIND["pounce"], rel=1.3):
    """Windup (0.8 s, the telegraph): it locks on (head and ears forward), sinks low in front (the stalking crouch: elbows bend,
    chest to the ground, head level with the shoulders), the hind feet step up under the belly to load, and the rump waggles twice
    side to side (the cat-like wiggle before a spring), tail low and stiff; the last frame is the deepest point of the crouch.
    Release (the leap moves the boss: up and toward the locked spot, about 0.9 s in the air): the hind legs fire (the rump kicks up,
    the body stretches, nose up), front legs reach forward, the jaw gapes; in the air it tucks; it lands front feet first (0.85 s:
    the slam), the chest compresses and the head snaps down, jaws shut, the hind feet land, and it springs back to stance."""
    crouch = V({"body": (-12, 0, 0, 0, -7, -2.5), "chest": (13, 0, 0, 0, -11, 0), "neck": (-10, 0, 0), "head": (-12, 0, 0), "jaw": (4, 0, 0),
                "right_ear": (-30, 0, 8), "left_ear": (-30, 0, -8)})
    wb = track([(0, V({}), "io"),
                (0.18, V({"neck": (-4, 0, 0), "head": (-6, 0, 0), "right_ear": (-25, 0, 6), "left_ear": (-25, 0, -6)}), "out"),   # locks on
                (0.5, V({"body": (-7, 0, 0, 0, -4.5, -1.5), "chest": (8, 0, 0, 0, -7, 0), "neck": (-7, 0, 0), "head": (-9, 0, 0),
                         "right_ear": (-28, 0, 8), "left_ear": (-28, 0, -8)}), "io"),
                (wind, crouch, "in")])

    def wbody(t):
        wig = math.sin(2 * math.pi * (t - 0.36) / 0.2) * ss(0.36, 0.42, t) * (1 - ss(0.68, 0.76, t))      # two waggles, still at the end
        p = addp(wb(t), V({"body": (0, 4 * wig, 3 * wig, 0.8 * wig, 0, 0), "chest": (0, -2.5 * wig, -1.5 * wig)}))
        return addp(p, V(tail(P, x=-6 * ss(0.1, 0.5, t), y=10 * wig, t2=(4, 0, 0), t3=(3, 0, 0), t4=(2, 0, 0))))

    def wfeet(t):
        f = Q.planted(rig)
        for k, s in enumerate(("back_right", "back_left")):                     # the hind feet step up under the belly
            h = rig.legs[s].home
            t0 = 0.12 + 0.1 * k
            u = (t - t0) / 0.18
            if u >= 1:
                f[s] = h.moved(dz=-4)
            elif u > 0:
                f[s] = Q.step(h, h.moved(dz=-4), u, 2.5)
        return f

    air = V({"body": (-4, 0, 0, 0, 2, -3), "chest": (-2, 0, 0, 0, 1, -1), "neck": (-4, 0, 0), "head": (2, 0, 0), "jaw": (22, 0, 0),
             "right_ear": (-40, 0, 10), "left_ear": (-40, 0, -10)})
    rb = track([(0, crouch, "io"),
                (0.1, V({"body": (-9, 0, 0, 0, 3, -5), "chest": (-4, 0, 0, 0, 1.5, -2), "neck": (-10, 0, 0), "head": (-4, 0, 0), "jaw": (26, 0, 0),
                         "right_ear": (-45, 0, 10), "left_ear": (-45, 0, -10)}), "out"),               # the spring: stretched, nose up
                (0.45, air, "io"),
                (0.78, V({"body": (6, 0, 0, 0, 1, -2), "chest": (4, 0, 0), "neck": (2, 0, 0), "head": (6, 0, 0), "jaw": (30, 0, 0),
                          "right_ear": (-40, 0, 10), "left_ear": (-40, 0, -10)}), "in"),               # reaching down to land
                (0.88, V({"body": (4, 0, 0, 0, -4, 0), "chest": (10, 0, 0, 0, -6, 0), "neck": (10, 0, 0), "head": (14, 0, 0), "jaw": (0, 0, 0),
                          "right_ear": (-20, 0, 6), "left_ear": (-20, 0, -6)}), "snap"),               # impact: compress, jaws snap
                (1.05, V({"body": (-2, 0, 0, 0, 0.5, 0), "chest": (-2, 0, 0, 0, 0.5, 0), "neck": (-3, 0, 0), "head": (-4, 3, 2)}), "io"),
                (rel, V({}), "io")])

    def rbody(t):
        return addp(rb(t), V(tail(P, x=30 * ss(0.0, 0.15, t) * (1 - ss(0.75, 1.1, t)) - 10 * ss(0.85, 0.95, t) * (1 - ss(0.95, 1.2, t)),
                                  t2=(2, 0, 0), t3=(1, 0, 0), t4=(0, 0, 0))))

    def rfeet(t):
        start = wfeet(wind)
        out = {}
        for s in Q.LEGS:
            h = rig.legs[s].home
            a = start[s]
            front = s.startswith("front")
            if front:
                # leave the ground at 0.06, reach forward and up, tuck, reach down, land at 0.82 a little ahead, step back home
                reach = Foot(h.x, h.y + 6, h.z - 13, 30, False)                     # reaching out ahead, low
                tuck = Foot(h.x, h.y + 13, h.z - 2, 60, False)
                land = h.moved(dz=-4)
                if t < 0.06:
                    out[s] = a
                elif t < 0.3:
                    out[s] = _air(Q.step(a, reach, (t - 0.06) / 0.24, 0))
                elif t < 0.55:
                    out[s] = _lerp(reach, tuck, ss(0.3, 0.55, t))
                elif t < 0.82:
                    out[s] = _lerp(tuck, Foot(land.x, land.y + 3, land.z - 3, 20, False), ss(0.55, 0.78, t)) if t < 0.78 else \
                        _lerp(Foot(land.x, land.y + 3, land.z - 3, 20, False), land, ss(0.78, 0.82, t))
                elif t < 1.0:
                    out[s] = land
                else:
                    out[s] = Q.step(land, h, (t - 1.0) / 0.22, 3) if t < 1.22 else h
            else:
                # push off (planted while the rump kicks up), trail back, tuck under, land at 0.95 behind home, step forward home
                trail = Foot(h.x, h.y + 5, h.z + 12, -60, False)                    # kicked out behind
                tuck = Foot(h.x, h.y + 11, h.z + 1, -20, False)
                land = h.moved(dz=3)
                if t < 0.14:
                    out[s] = a
                elif t < 0.36:
                    out[s] = _lerp(a, trail, ss(0.14, 0.36, t))
                elif t < 0.7:
                    out[s] = _lerp(trail, tuck, ss(0.36, 0.7, t))
                elif t < 0.95:
                    out[s] = _lerp(tuck, land, ss(0.7, 0.95, t))
                elif t < 1.08:
                    out[s] = land
                else:
                    out[s] = Q.step(land, h, (t - 1.08) / 0.2, 2.5) if t < 1.28 else h
        return out
    return [Q.Act("pounce_windup", wind, False, wbody, wfeet), Q.Act("pounce_release", rel, False, rbody, rfeet)]


def _air(f):
    return Foot(f.x, f.y, f.z, f.tilt, False)


def _lerp(a, b, x):
    return Foot(a.x + (b.x - a.x) * x, a.y + (b.y - a.y) * x, a.z + (b.z - a.z) * x, a.tilt + (b.tilt - a.tilt) * x, x >= 1 and b.grounded)


def howl_acts(rig, P, wind=WIND["howl"], rel=2.2):
    """Windup (1.0 s): the head drops, it draws a long breath (the chest swells and lifts, the ruff rises), the front feet set
    apart, the ears go back, and the head starts to rise with the mouth opening. Release: the head is thrown back to the sky, jaws
    wide, the howl holds with a quaver in the head and throat and the chest pumping out air; then it breaks off, the head comes
    down, the jaw shuts and the ears come forward again."""
    breath = V({"body": (-2, 0, 0, 0, 0.5, 0), "chest": (-5, 0, 0, 0, 1.5, 0.5), "neck": (-22, 0, 0, 0, 0.5, 0), "head": (-14, 0, 0),
                "jaw": (10, 0, 0), "right_ear": (25, 0, -12), "left_ear": (25, 0, 12)})
    wb = track([(0, V({}), "io"),
                (0.3, V({"chest": (3, 0, 0, 0, -1, 0), "neck": (8, 0, 0), "head": (10, 0, 0), "right_ear": (10, 0, -5), "left_ear": (10, 0, 5)}), "io"),
                (wind, breath, "io")])

    def wbody(t):
        return addp(wb(t), V(tail(P, x=-4 * ss(0.2, 1.0, t))))

    def wfeet(t):
        f = Q.planted(rig)
        for k, s in enumerate(("front_right", "front_left")):
            h = rig.legs[s].home
            sx = -1 if s == "front_right" else 1
            u = (t - 0.35 - 0.15 * k) / 0.25
            goal = h.moved(dx=sx * 2.0, dz=-1.5)
            f[s] = goal if u >= 1 else Q.step(h, goal, u, 2.5) if u > 0 else h
        return f

    sky = V({"body": (-4, 0, 0, 0, 1, 0), "chest": (-8, 0, 0, 0, 2, 0.5), "neck": (-40, 0, 0, 0, 1, 0), "head": (-30, 0, 0), "jaw": (28, 0, 0),
             "right_ear": (35, 0, -15), "left_ear": (35, 0, 15)})
    # the throw-back is led by the neck and the head follows it (overlap: it overshoots to the sky, then settles); through the
    # howl the neck keeps rising (the howl swells) and sways slowly (C131: the head was locked still for 1.4 s and read stiff)
    lead = addp(breath, V({"neck": (-14, 0, 0), "chest": (-2, 0, 0)}))
    whip = addp(sky, V({"head": (-8, 0, 0), "neck": (3, 0, 0)}))
    swell = addp(sky, V({"neck": (-7, 0, 0), "head": (-5, 0, 0), "chest": (-2, 0, 0, 0, 0.5, 0), "jaw": (4, 0, 0)}))
    rb = track([(0, breath, "io"), (0.1, lead, "lin"), (0.22, whip, "out"), (0.4, sky, "io"), (1.45, swell, "io"), (1.55, swell, "lin"),
                (1.85, V({"chest": (2, 0, 0, 0, -0.5, 0), "neck": (6, 0, 0), "head": (8, 0, 0), "jaw": (2, 0, 0)}), "io"),
                (rel, V({}), "io")])

    def rbody(t):
        hold = ss(0.15, 0.3, t) * (1 - ss(1.4, 1.6, t))
        q = hold * (0.8 + 0.2 * math.sin(t * 3.0))
        sway = ss(0.35, 0.6, t) * (1 - ss(1.4, 1.65, t))
        p = addp(rb(t), V({"neck": (0, 6 * sway * math.sin(t * 2.4), 3 * sway * math.sin(t * 1.9)),
                           "head": (1.6 * q * math.sin(t * 31), 1.2 * q * math.sin(t * 23) - 3 * sway * math.sin(t * 2.4 - 0.5), 0),
                            "jaw": (3 * q * math.sin(t * 17), 0, 0),
                            "chest": (0, 0, 0, 0, -0.6 * hold * (t / 1.6), 0)}))             # the chest empties as it howls
        return addp(p, V(tail(P, x=-4 + 2 * hold, y=4 * hold * math.sin(t * 4))))

    def rfeet(t):
        f = wfeet(wind)
        for k, s in enumerate(("front_right", "front_left")):
            u = (t - 1.75 - 0.12 * k) / 0.25
            if u > 0:
                f[s] = Q.step(f[s], rig.legs[s].home, min(u, 1.0), 2.5) if u < 1 else rig.legs[s].home
        return f
    return [Q.Act("howl_windup", wind, False, wbody, wfeet), Q.Act("howl_release", rel, False, rbody, rfeet)]


# ================================================================ build
def build():
    M = build_model()
    rig = T.make_rig(M, stand=-2.0)
    P = Params()
    idle = T.idle_act(rig, P)
    base = Q.idle_base(rig, idle)
    clips = Q.bake(rig, [idle, T.walk_act(rig, P), T.run_act(rig, P)], base=base)
    clips += Q.bake(rig, [T.hit_act(rig, P), T.death_act(rig, P, length=3.6)], base=base)
    for acts in (pounce_acts(rig, P), howl_acts(rig, P)):
        clips += Q.bake(rig, acts, chained=True, base=base)
    h = [c for c in clips if c.name == "howl_release"][0]
    clips.append(K.Clip("phase_enter", h.length, False, h.pose))           # it enters its frenzy with a howl
    return M, clips, META
