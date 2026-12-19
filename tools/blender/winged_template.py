"""The winged template (0.7, D90 to D92): a wyvern on the flyer rig contract (rig_contract.FLYER), reusable for every winged boss.

  python tools/blender/make_boss.py winged_template            (a plain slate wyvern: export, gates, silhouette, preview)

What a new winged boss reuses (storm_wyrm.py is the first):
  * build_wyvern(M, S, dims, hooks): every contract bone with its geometry: a pelvis and chest built from bevelled tubes (an
    octagonal cross-section from 1 core and 4 turned edge cubes), a three-bone neck, head and jaw, digitigrade legs with feet and
    toes, a six-bone tail, and two wings: humerus, forearm, wrist with a thumb claw, three fingers fanned out, and five membrane
    bones per wing (one per finger, one on the forearm, one on the upper arm). Membranes are rows of 1-unit-thick strips laid
    along each bone out to the next finger or to the trailing edge, with a scalloped edge. Each membrane is its own bone, pivoted
    on the bone it hangs from, so a clip can fold it by scaling its depth (GeckoLib scale keys) while the fingers close.
  * the key poses of a flyer (STAND, HOVER_UP / HOVER_DOWN, GLIDE, TUCK, FLARE, CROUCH) and pose builders for the wings
    (wing(spread, sweep, lift, ...)), flap cycles, and the flight clips (idle, walk, hover, fly, takeoff, land, hit, hit_air,
    death, death_air, phase_enter, phase_enter_air) as functions a boss can call with its own timing.
  * spring chains (motion_kit.Springs) for the neck to the jaw, the tail and the wing fingers: overlap for free.
Sizes are model units (16 = 1 block at the boss JSON's model scale 1.0). The creature faces -z; its right is -x.
"""
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import encounter_kit as K  # noqa: E402
import motion_kit as MK  # noqa: E402
from motion_kit import Act, P, addp, env, layered, mixp, track  # noqa: E402

META = {"body": "flyer", "scale": 1.0, "id": "winged_template", "glow_bones": ["head", "core"]}

# ================================================================ proportions (units)
DIMS = {
    "hip": (0.0, 42.0, 10.0),          # body (pelvis) pivot
    "pelvis": (26, 22, -2, 24, 45),    # width, height, z front, z back, centre y
    "chest": (32, 28, -34, -2, 48),
    "neck": [(16, 15, -50, -32, 53), (14, 13, -68, -48, 54), (12, 12, -86, -66, 55)],
    "head": (17, 13, -102, -84, 57),    # cranium
    "snout": (11, 8, -122, -101, 56),
    "jaw": (11, 4, -121, -88, 51),
    "tail": [(17, 16, 22, 42, 46), (14, 13, 41, 62, 45), (11, 11, 61, 80, 44), (9, 9, 79, 96, 43), (7, 7, 95, 110, 42),
             (5, 5, 109, 122, 41)],
    "leg": {"hip": (-15, 42, 12), "knee": (-16, 27, 12), "ankle": (-16, 12, 14)},
    "wing": {"shoulder": (-15, 58, -18), "elbow": (-43, 58, -18), "wrist": (-93, 58, -18),
             "fingers": [(2, 100), (26, 92), (52, 80), (78, 66)],   # (sweep back in degrees, length): leading edge to inner
             "body_edge": (-17, 26)},                                 # where the inner membrane meets the flank (x, z)
}

# The folded wing at rest on the ground (solved by aim: humerus up and back, forearm forward and down, fingers back along the
# flank, membranes folded by scale). Right side; mirror_pose() makes the left.
FOLD = {"right_wing": (-89.3, 64.9, -18.6), "right_wing_fore": (8.7, -15.7, -146.2), "right_wing_tip": (-11.8, -168.8, -16.0)}


# ================================================================ geometry helpers
def tube(bone, style, w, h, z0, z1, cy, cx=0.0, bevel=None, tone=0.0, belly=None, top=None):
    """A bevelled tube along z: one core cube and four cubes turned 45 degrees along its long edges (an octagonal section). Also
    a belly plate row (style `belly`) and a top ridge (style `top`) if given. Returns the number of cubes."""
    L = int(round(z1 - z0))
    zc = (z0 + z1) / 2
    b = bevel if bevel is not None else max(2, int(min(w, h) * 0.35))
    bone.box(style, (cx, cy, zc), (int(w) - 2, int(h), L), tone=tone)
    bone.box(style, (cx, cy, zc), (int(w), int(h) - 2, L), tone=tone - 0.05)
    n = 2
    for sx in (-1, 1):
        for sy in (-1, 1):
            px, py = cx + sx * (w / 2 - 1.2), cy + sy * (h / 2 - 1.2)
            bone.box(style, (px, py, zc), (b, b, L - 1), rotation=(0, 0, 45), pivot=(px, py, zc), tone=tone + (0.25 if sy > 0 else -0.25))
            n += 1
    if belly:
        k = 0
        z = z0 + 1
        while z + 4 <= z1:
            bone.box(belly, (cx, cy - h / 2 - 0.5, z + 2), (max(2, int(w) - 4), 1, 4), tone=0.15 * (k % 2))
            z += 4
            k += 1
            n += 1
    if top:
        bone.box(top, (cx, cy + h / 2 + 0.5, zc), (max(2, int(w * 0.35)), 1, L - 2))
        n += 1
    return n


def spike(bone, style, base, height, lean=25.0, width=2, depth=3, side=0.0):
    """A dorsal spike: a wide base and a thin tip, leaning back (+x rotation leans a spike standing on a body toward +z)."""
    x, y, z = base
    lo = max(1, int(round(height * 0.55)))
    hi = max(1, int(round(height - lo)))
    bone.box(style, (x, y + lo / 2, z), (width, lo, depth), rotation=(-lean, 0, side), pivot=(x, y, z))
    bone.box(style, (x, y + lo + hi / 2, z), (1, hi, max(1, depth - 1)), rotation=(-lean, 0, side), pivot=(x, y, z), tone=0.3)


def membrane(bone, style, x0, x1, depth_fn, y, z_start=1.5, step=4, sign=1):
    """Membrane strips along a bone running toward -x from x0 to x1 (x0 > x1), each `step` wide, reaching from z_start out to
    depth_fn(s) (s = distance from x0) toward +z (sign 1) behind the bone. 1 unit thick, centred on y."""
    s = 0.0
    n = 0
    while x0 - s - step >= x1 - 0.01:
        d = depth_fn(s + step / 2)
        if d >= 2:
            dz = int(round(d))
            bone.box(style, (x0 - s - step / 2, y, sign * (z_start + dz / 2)), (step, 1, dz), tone=0.12 * ((n % 3) - 1))
            n += 1
        s += step
    return n


def scallop(u, amount):
    """Trailing-edge curve: 0 at both ends of an edge, -amount in the middle (a membrane pulls in between two finger tips)."""
    return -amount * math.sin(math.pi * max(0.0, min(1.0, u)))


# ================================================================ the wyvern
def build_wyvern(M, S, D=DIMS, hooks=None):
    """Adds every bone and its base geometry to model M. S maps roles to style names: scale, scale_dark, belly, membrane,
    bone (horns, claws, spikes), eye, glow, mouth. hooks: {bone name: f(bone)} adds a boss's own detail after the base."""
    hooks = hooks or {}

    def hook(name):
        if name in hooks:
            hooks[name](M.bones[name])

    M.bone("root", None, (0, 0, 0))
    body = M.bone("body", "root", D["hip"])
    w, h, z0, z1, cy = D["pelvis"]
    tube(body, S["scale"], w, h, z0, z1, cy, belly=S["belly"], top=S["scale_dark"])
    for sx in (-1, 1):                                                       # haunches: the hind legs' muscle
        body.box(S["scale"], (sx * (w / 2 + 1), cy - 2, 13), (4, 14, 16), tone=-0.1)
    for k, z in enumerate((2, 10, 18)):
        spike(body, S["bone"], (0, cy + h / 2 + 1, z), 7 - k, lean=30)
    hook("body")

    chest = M.bone("chest", "body", (0, 46, -4))
    w, h, z0, z1, cy = D["chest"]
    tube(chest, S["scale"], w, h, z0, z1, cy, belly=S["belly"], top=S["scale_dark"])
    for sx in (-1, 1):                                                       # wing roots: the flight muscle
        chest.box(S["scale"], (sx * (w / 2 - 1), cy + 6, -18), (6, 10, 16), tone=0.1)
        chest.box(S["scale_dark"], (sx * (w / 2 - 3), cy + h / 2 + 1, -17), (8, 3, 12), rotation=(0, 0, -sx * 18), pivot=(sx * (w / 2 - 3), cy + h / 2, -17))
    for k, z in enumerate((-28, -20, -12, -5)):
        spike(chest, S["bone"], (0, cy + h / 2 + 1, z), 8 + (k % 2), lean=28)
    core = M.bone("core", "chest", (0, 44, -33))
    core.box(S["glow"], (0, 44, -32.5), (6, 8, 2))
    core.box(S["glow"], (0, 44, -33.5), (4, 6, 1))
    hook("chest")
    hook("core")

    parent = "chest"
    for i, (w, h, z0, z1, cy) in enumerate(D["neck"]):
        name = "neck" if i == 0 else "neck_%d" % (i + 1)
        b = M.bone(name, parent, (0, cy, z1 - 2))
        tube(b, S["scale"], w, h, z0, z1, cy, belly=S["belly"])
        spike(b, S["bone"], (0, cy + h / 2, (z0 + z1) / 2), 6 - i, lean=32)
        hook(name)
        parent = name
    w, h, z0, z1, cy = D["head"]
    head = M.bone("head", parent, (0, cy - 1, z1 - 1))
    head.box(S["scale"], (0, cy, (z0 + z1) / 2), (w, h, int(z1 - z0)))
    head.box(S["scale_dark"], (0, cy + h / 2 + 0.5, (z0 + z1) / 2 - 1), (w - 4, 1, int(z1 - z0) - 4))
    for sx in (-1, 1):                                                       # brows over the eyes and the eyes
        head.box(S["scale_dark"], (sx * (w / 2 - 1.5), cy + 4, z0 + 4), (4, 2, 8), rotation=(0, sx * 12, 0), pivot=(sx * (w / 2 - 1.5), cy + 4, z0 + 4))
        head.box(S["eye"], (sx * (w / 2 + 0.01 - 0.5), cy + 1.5, z0 + 4), (1, 2, 3))
    sw, sh, sz0, sz1, scy = D["snout"]
    head.box(S["scale"], (0, scy, (sz0 + sz1) / 2), (sw, sh, int(sz1 - sz0)), tone=0.05)
    head.box(S["scale_dark"], (0, scy + sh / 2 + 0.5, (sz0 + sz1) / 2), (sw - 4, 1, int(sz1 - sz0) - 2))
    for sx in (-1, 1):
        head.box(S["mouth"], (sx * 2, scy + 1, sz0 + 1), (2, 1, 1))           # nostrils
        for k in range(4):                                                    # upper teeth
            head.box(S["bone"], (sx * (sw / 2 - 1), scy - sh / 2 - 1, sz0 + 3 + 4 * k), (1, 2, 1))
    hook("head")
    jw, jh, jz0, jz1, jcy = D["jaw"]
    jaw = M.bone("jaw", "head", (0, jcy + 1, jz1 - 2))
    jaw.box(S["scale"], (0, jcy, (jz0 + jz1) / 2), (jw, jh, int(jz1 - jz0)), tone=-0.1)
    jaw.box(S["mouth"], (0, jcy + jh / 2 + 0.5, (jz0 + jz1) / 2 - 2), (jw - 4, 1, int(jz1 - jz0) - 6))
    for sx in (-1, 1):
        for k in range(4):
            jaw.box(S["bone"], (sx * (jw / 2 - 1), jcy + jh / 2 + 1, jz0 + 5 + 4 * k), (1, 2, 1))
    hook("jaw")

    parent = "body"
    for i, (w, h, z0, z1, cy) in enumerate(D["tail"]):
        name = "tail" if i == 0 else "tail_%d" % (i + 1)
        b = M.bone(name, parent, (0, cy, z0 + 1))
        tube(b, S["scale"], w, h, z0, z1, cy, bevel=max(2, int(min(w, h) * 0.3)), belly=S["belly"] if w >= 8 else None)
        if i < 5:
            spike(b, S["bone"], (0, cy + h / 2, (z0 + z1) / 2), max(3, 6 - i), lean=40)
        hook(name)
        parent = name

    # ---- legs (right, then mirrored)
    L = D["leg"]
    hx, hy, hz = L["hip"]
    leg = M.bone("right_leg", "body", L["hip"])
    leg.box(S["scale"], (hx - 1, hy - 7, hz), (12, 18, 16))
    leg.box(S["scale"], (hx - 1, hy - 8, hz - 8), (9, 12, 2), tone=0.15)
    kx, ky, kz = L["knee"]
    shin = M.bone("right_shin", "right_leg", L["knee"])
    shin.box(S["scale"], (kx, (ky + L["ankle"][1]) / 2, kz + 1), (7, int(ky - L["ankle"][1]) + 1, 8))
    shin.box(S["scale_dark"], (kx, ky - 2, kz + 4.5), (4, 5, 2))
    ax, ay, az = L["ankle"]
    foot = M.bone("right_foot", "right_shin", L["ankle"])
    foot.box(S["scale"], (ax, ay / 2 + 1.5, az), (5, int(ay) - 1, 6))
    for k, dx in enumerate((-2.5, 0, 2.5)):
        ln = 9 if k == 1 else 7
        foot.box(S["scale"], (ax + dx, 1.5, az - 2 - ln / 2), (2, 3, ln), rotation=(0, -dx * 4, 0), pivot=(ax + dx, 1.5, az - 2))
        foot.box(S["bone"], (ax + dx * (1 + 0.15 * ln / 4), 1, az - 2 - ln - 1), (1, 2, 3), rotation=(-20, -dx * 4, 0), pivot=(ax + dx, 1.5, az - 2))
    foot.box(S["bone"], (ax, 1.5, az + 4.5), (2, 2, 3))
    hook("right_leg")

    # ---- wings (right, then mirrored)
    W = D["wing"]
    sx_, sy_, sz_ = W["shoulder"]
    ex, ey, ez = W["elbow"]
    wx, wy, wz = W["wrist"]
    wing = M.bone("right_wing", "chest", W["shoulder"])
    wing.box(S["scale"], ((sx_ + ex) / 2, sy_, sz_), (int(sx_ - ex), 6, 7))
    wing.box(S["scale"], (sx_ - 5, sy_ + 1, sz_), (10, 8, 10), tone=0.1)
    fore = M.bone("right_wing_fore", "right_wing", W["elbow"])
    fore.box(S["scale"], ((ex + wx) / 2, ey, ez), (int(ex - wx), 4, 5))
    fore.box(S["scale_dark"], (ex, ey, ez), (5, 6, 6))
    tip = M.bone("right_wing_tip", "right_wing_fore", W["wrist"])
    tip.box(S["scale_dark"], (wx, wy, wz), (7, 7, 7))
    tip.box(S["scale"], (wx - 1, wy, wz - 6), (3, 3, 6))                    # the thumb
    tip.box(S["bone"], (wx - 1, wy - 0.5, wz - 10.5), (2, 2, 3), rotation=(15, 0, 0), pivot=(wx - 1, wy, wz - 9))
    tip.box(S["bone"], (wx - 2, wy + 4, wz), (2, 3, 2), rotation=(0, 0, -20), pivot=(wx - 2, wy + 3, wz))   # wrist spur
    te_x, te_z = W["body_edge"]
    fingers = W["fingers"]
    # inner membrane on the forearm and upper arm: from the bone back to the line from the inner finger's tip to the flank
    a3, l3 = fingers[-1]
    tip3 = (wx - l3 * math.cos(math.radians(a3)), wz + l3 * math.sin(math.radians(a3)))

    def edge_z(x):
        u = (x - tip3[0]) / (te_x - tip3[0])
        return tip3[1] + (te_z - tip3[1]) * u + scallop(u, 7)
    mem_f = M.bone("right_membrane_fore", "right_wing_fore", W["elbow"])
    membrane(mem_f, S["membrane"], ex, wx + 1, lambda s: edge_z(ex - s) - ez - 3, wy, z_start=ez + 3 + 0.0 * ez)
    mem_a = M.bone("right_membrane_arm", "right_wing", W["shoulder"])
    membrane(mem_a, S["membrane"], sx_ - 4, ex, lambda s: edge_z(sx_ - 4 - s) - sz_ - 4, sy_, z_start=sz_ + 4)
    for i, (ang, ln) in enumerate(fingers):
        name = "right_finger_%d" % (i + 1)
        f = M.bone(name, "right_wing_tip", (wx - 1, wy, wz + 1), rotation=(0, ang, 0))
        segs = (int(ln * 0.42), int(ln * 0.33), ln - int(ln * 0.42) - int(ln * 0.33))
        x = wx - 1
        for k, sl in enumerate(segs):
            th = (3, 2, 2)[k]
            f.box(S["scale_dark"] if k == 0 else S["scale"], (x - sl / 2, wy, wz + 1), (sl, th, (3, 2, 1)[k]))
            x -= sl
        f.box(S["bone"], (x - 2, wy, wz + 1), (4, 1, 1))                    # the finger's claw at the tip
        # membrane to the next finger (more swept, on local +z), or for the inner finger, to the line straight back
        nxt = fingers[i + 1] if i + 1 < len(fingers) else (90.0, ln * 0.98)
        dang = math.radians(nxt[0] - ang)
        reach = nxt[1] * math.cos(dang)

        def depth(s, dang=dang, reach=reach, ln=ln, nl=nxt[1]):
            full = s * math.tan(dang) - 2.0
            if s <= reach:
                return full
            u = (s - reach) / max(1.0, ln - reach)
            far = nl * math.sin(dang) * (1 - u) - 2.0
            return min(full, far + scallop(u, 6))
        mb = M.bone("right_membrane_%d" % (i + 1), name, (wx - 1, wy, wz + 1))
        membrane(mb, S["membrane"], wx - 4, wx - 1 - ln, depth, wy, z_start=wz + 1 + 1.5)
    hook("right_wing")
    M.mirror("right_")
    return M


# ================================================================ a plain look for the template itself
def plain_styles():
    return {
        "slate": K.Style(["#121519", "#22282f", "#353e48", "#4f5a66", "#75828f"], "metal"),
        "slate_dark": K.Style(["#0b0d10", "#171b20", "#242a31", "#343c45", "#4a545f"], "dark"),
        "hide": K.Style(["#231f19", "#3d362b", "#5a5040", "#7a6d58", "#9e8f75"], "cloth"),
        "web": K.Style(["#140f12", "#241b20", "#36282f", "#4a3841", "#624b55"], "cloth"),
        "ivory": K.Style(["#2a241a", "#4c4332", "#74684f", "#a0927a", "#cfc2a6"], "trim"),
        "ember": K.Style(["#5a1a02", "#a8380a", "#e86a12", "#ffa640", "#ffe2a0"], "glow", glow=1.0),
        "maw": K.Style(["#090304", "#170709", "#260c10", "#361217", "#4a1a20"], "dark"),
    }


ROLES = {"scale": "slate", "scale_dark": "slate_dark", "belly": "hide", "membrane": "web", "bone": "ivory", "eye": "ember",
         "glow": "ember", "mouth": "maw"}


# ================================================================ poses (file convention; see the sign notes)
# Signs, checked with encounter_kit.fk: right wing (points -x): +z raises it, +y sweeps it back, +x pitches its leading edge down.
# Neck, head, body (point -z): +x pitches down, +y turns to the creature's right. Tail (points +z): +x lifts it, +y swings it to its
# left. Hanging legs: -x swings forward. The left side mirrors: (x, -y, -z).
SIDES = ("right", "left")


def mirror_pose(p):
    """Copies every right_* entry to left_* with y and z rotations (and x position) flipped."""
    out = dict(p)
    for b, v in p.items():
        if b.startswith("right_"):
            v = tuple((list(v) + [0.0] * 9)[:9])
            out["left_" + b[6:]] = (v[0], -v[1], -v[2], -v[3], v[4], v[5], v[6], v[7], v[8])
    return out


# The fold path: the humerus turns from its open rotation to FOLD along the shortest rotation (quaternion slerp) and rises FOLD_LIFT degrees halfway, so folding lifts the wing over the back instead of swinging it down through the flank
# and the ground (a straight Euler blend dropped the wing 5 blocks below the shoulder halfway; C157).
FOLD_LIFT = 30.0
WING_PARAMS = ("spread", "lift", "sweep", "pitch", "elbow", "wrist", "fan", "twist")


def _e2m(e):
    return np.asarray(K._rot(e))[:3, :3]


def _m2e(m, near):
    """File Euler angles of a rotation matrix (GeckoLib's Z*Y*X with x, y negated), the solution nearest `near`."""
    b = math.asin(max(-1.0, min(1.0, -m[2, 0])))
    a = math.atan2(m[2, 1], m[2, 2])
    g = math.atan2(m[1, 0], m[0, 0])
    best = None
    for sol in ((-a, -b, g), (-(a + math.pi), -(math.pi - b), g + math.pi)):
        d = [math.degrees(v) for v in sol]
        d = [v + 360.0 * round((n - v) / 360.0) for v, n in zip(d, near)]
        c = sum((v - n) ** 2 for v, n in zip(d, near))
        if best is None or c < best[0]:
            best = (c, d)
    return tuple(best[1])


def _m2q(m):
    t = np.trace(m)
    if t > 0:
        r = math.sqrt(t + 1) * 2
        return np.array([0.25 * r, (m[2, 1] - m[1, 2]) / r, (m[0, 2] - m[2, 0]) / r, (m[1, 0] - m[0, 1]) / r])
    i = int(np.argmax([m[0, 0], m[1, 1], m[2, 2]]))
    j, k = (i + 1) % 3, (i + 2) % 3
    r = math.sqrt(1 + m[i, i] - m[j, j] - m[k, k]) * 2
    q = np.zeros(4)
    q[0] = (m[k, j] - m[j, k]) / r
    q[1 + i] = 0.25 * r
    q[1 + j] = (m[j, i] + m[i, j]) / r
    q[1 + k] = (m[k, i] + m[i, k]) / r
    return q


def _q2m(q):
    w, x, y, z = q / np.linalg.norm(q)
    return np.array([[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
                     [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
                     [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]])


def slerp_euler(a, b, t):
    """File Euler angles a -> b along the shortest rotation, t in 0..1 (continuous with the straight blend's branch)."""
    if t <= 1e-9:
        return tuple(a)
    q0, q1 = _m2q(_e2m(a)), _m2q(_e2m(b))
    d = float(np.dot(q0, q1))
    if d < 0:
        q1, d = -q1, -d
    th = math.acos(min(d, 1.0))
    e = tuple(a)
    n = max(1, int(math.ceil(abs(t) * 32)))
    for k in range(1, n + 1):         # step along the arc so the Euler branch stays continuous (GeckoLib blends Euler keys)
        u = t * k / n
        q = q0 + (q1 - q0) * u if d > 0.9995 else (math.sin((1 - u) * th) * q0 + math.sin(u * th) * q1) / math.sin(th)
        e = _m2e(_q2m(q), e)
    return e


def wing(spread=1.0, lift=0.0, sweep=0.0, pitch=0.0, elbow=0.0, wrist=0.0, fan=1.0, twist=0.0, side="right"):
    """One wing pose. spread 1 = open (rest), 0 = folded at the side. lift: degrees up (+) or down at the shoulder. sweep: degrees
    back at the shoulder. pitch: leading edge down (+). elbow / wrist: extra bend (forward +) at the elbow and wrist. fan: finger
    spread 1 = open, 0 = closed together (their membranes fold by scale). twist: forearm roll."""
    spread = min(max(spread, 0.0), 1.0)
    fan = min(max(fan, 0.0), 1.0)
    f = 1.0 - spread
    p = {
        "right_wing": (pitch, sweep, lift),
        "right_wing_fore": (twist, -elbow, 0),
        "right_wing_tip": (0, wrist, 0),
    }
    # the humerus's fold turns about all three axes: slerp; the forearm and the hand fold about one hinge each, where the straight
    # blend already is the shortest turn (and the hand's 169-degree hinge crosses the Euler gimbal, which a slerp would spin through)
    p = {k: (slerp_euler(v, FOLD[k], f) if k == "right_wing" else tuple(v[i] + (FOLD[k][i] - v[i]) * f for i in range(3)))
         for k, v in p.items()}
    h = p["right_wing"]
    p["right_wing"] = (h[0], h[1], h[2] + FOLD_LIFT * math.sin(math.pi * f))
    p["right_membrane_arm"] = (0, 0, 0, 0, 0, 0, 0, 0, -0.7 * f)
    p["right_membrane_fore"] = (0, 0, 0, 0, 0, 0, 0, 0, -0.8 * f)
    closed = max(1.0 - fan, f)
    a0 = DIMS["wing"]["fingers"][0][0]
    for i, (ang, _ln) in enumerate(DIMS["wing"]["fingers"]):
        p["right_finger_%d" % (i + 1)] = (0, -(ang - a0) * closed, 0)
        p["right_membrane_%d" % (i + 1)] = (0, 0, 0, 0, 0, 0, 0, 0, -0.9 * closed)
    p = P(p)
    return p if side == "right" else {("left_" + b[6:]): (v[0], -v[1], -v[2], -v[3], v[4], v[5], v[6], v[7], v[8]) for b, v in p.items()}


def _params(kw):
    return tuple(float(kw.get(n, d)) for n, d in zip(WING_PARAMS, (1.0, 0, 0, 0, 0, 0, 1.0, 0))) + (0.0,)


def wings(right=None, left=None, **kw):
    """Both wings as a whole wing pose: mirrored from kw, or each side its own (right=dict(...), left=dict(...); a missing side
    takes kw). Besides the bones it carries each side's parameters ("~wing_right", "~wing_left") and its pure bone values
    ("~<bone>"), so tracks and blends move the parameters (the wing folds along wing()'s path) and keep any deltas added on top
    (motion_kit.resolve -> _resolve_wings)."""
    r, l = (right if right is not None else kw), (left if left is not None else kw)
    p = dict(wing(side="right", **r))
    p.update(wing(side="left", **l))
    out = dict(p)
    out["~wing_right"], out["~wing_left"] = _params(r), _params(l)
    for b, v in p.items():
        out["~" + b] = v
    return out


def _resolve_wings(p):
    if "~wing_right" not in p:
        return p
    new = {}
    for side in SIDES:
        new.update(wing(side=side, **dict(zip(WING_PARAMS, p["~wing_" + side][:8]))))
    out = dict(p)
    z9 = (0.0,) * 9
    for b, nv in new.items():
        cur, pure = p.get(b, z9), p.get("~" + b, z9)
        out[b] = tuple(nv[k] + cur[k] - pure[k] for k in range(9))
    return out


_OPEN = None


def _fill_wings(p):
    """A pose without a whole wing pose means open wings (wing() at spread 1 is all zero), its wing values deltas on them."""
    global _OPEN
    if "~wing_right" in p:
        return p
    if _OPEN is None:
        _OPEN = {b: v for b, v in wings().items() if b.startswith("~")}
    out = dict(p)
    out.update(_OPEN)
    return out


def wing_floor(geo, p, floor=-1.0):
    """A wing on a standing flyer never goes through the ground: if a side's lowest wing cube is below `floor` (model units, the
    feet at 0), its humerus is lifted until it clears (springs overshooting a fast downbeat or unfold drove the tips 2 to 4 blocks
    into the ground; C157)."""
    for side, sgn in (("right", 1.0), ("left", -1.0)):
        bones = {b for b in p if b.startswith(side + "_") and ("wing" in b or "finger" in b or "membrane" in b)}
        for _ in range(5):
            low = min(c[:, 1].min() for b, _k, c in K.posed_cubes(geo, MK.to_kit(p)) if b in bones)
            if low >= floor:
                break
            v = list(p[side + "_wing"])
            v[2] += sgn * (math.degrees(math.asin(min(1.0, (floor - low) / 160.0))) + 0.5)
            p = dict(p)
            p[side + "_wing"] = tuple(v)
    return p


def _chain_floor(geo, p, test, base, sgn, reach, floor):
    """Turns `base` (its x: pitch) by sgn degrees until no cube of the bones in `test` is below `floor`."""
    for _ in range(5):
        low = min((c[:, 1].min() for b, _k, c in K.posed_cubes(geo, MK.to_kit(p)) if b in test), default=floor)
        if low >= floor:
            break
        v = list(p.get(base, (0.0,) * 9))
        v[0] += sgn * (math.degrees(math.asin(min(1.0, (floor - low) / reach))) + 0.5)
        p = dict(p)
        p[base] = tuple(v)
    return p


def body_floor(geo, p, floor=-1.0):
    """The head and the tail of a standing flyer stay above the ground: a bite, a roar's dip or a landing's tail swing that would
    go into it is lifted at the neck's or the tail's root (the first in-game reel showed the head 3 blocks deep in the crash and
    the tail tip 4 blocks deep on landing; C157)."""
    neck = {b for b in p if b.startswith("neck") or b in ("head", "jaw")}
    tail = {b for b in p if b.startswith("tail")}
    p = _chain_floor(geo, p, neck, "neck", -1.0, 70.0, floor)
    return _chain_floor(geo, p, tail, "tail", 1.0, 110.0, floor)


MK.RESOLVERS.append(_resolve_wings)
MK.FLOORS.append(wing_floor)
MK.FLOORS.append(body_floor)
MK.FILLERS.append(_fill_wings)


# ================================================================ quick build for the template (rest pose + a fold test)
def build():
    M = K.Model(META["id"], plain_styles(), seed=11)
    build_wyvern(M, ROLES)
    M.paint()
    geo = M.to_geo_bones()
    stand = P({})
    stand = addp(stand, wings(spread=0.0))
    idle = K.Clip("idle", 2.0, True, lambda t: MK.to_kit(addp(stand, P({"body": (0, 0, 0, 0, 0.5 * K.wave(t, 2.0))}))))
    clips = [idle]
    return M, clips, META
