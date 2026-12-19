"""Biped motion kit (0.6): the machinery every biped boss's clips are made with, as quad_kit is for quadrupeds.

Moved here unchanged from hollow_king.py (the Hollow King imports it, and its export is byte-identical):
  poses as {bone: (rx, ry, rz, px, py, pz)} offsets from rest (file convention): V, addp, mixp;
  track(keys): eased Catmull-Rom through key poses (holds stop, "in" accelerates into a strike, "out" brakes, "snap" lands);
  layers: layered, env, tremble (strain), twitch (a snap and decay), hitch (a stall in time), lift (a foot steps);
  foot_flat / foot_lock (soles flat, the lowest foot on the ground), head_overlap (the head trails the body's turns),
  counter_rotation, to_kit.
New in 0.6 (for any biped; the clip builders that use them are in biped_template.py):
  Spring + spring_sim: hanging parts (a loincloth, rags, a jaw, a chain) on damped springs, as data (the King's pendulums are
  the same idea written for his four parts);
  overlap(): any bone trailing its drivers (the head, a weapon's head behind the arm);
  Act + bake(): turns clips (a body function) into encounter_kit Clips: overlap, flat feet, springs (chained across a windup
  and its release, blended back into the idle's at the end of a one-shot), and the foot lock.
"""
import math

import numpy as np

import encounter_kit as K
from encounter_kit import ss, wave  # noqa: F401  (re-exported for the model scripts)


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


def _world(p, *bones):
    """Summed x and z rotation of a chain of bones (a planar approximation of the bone's world tilt, good for hanging parts)."""
    x = sum(p.get(b, (0,) * 6)[0] for b in bones)
    z = sum(p.get(b, (0,) * 6)[2] for b in bones)
    return np.array([x, z], float)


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


# ================================================================ 0.6: generic secondary motion and the bake
SIM_DT = 1.0 / 240


class Spring:
    """A hanging part on a damped spring: its world angle (x: forward/back, z: sideways) follows straight down through a spring of
    `freq` Hz and damping `zeta`, carried by the bones in `chain` (its parents: their turns swing it, the lag is the overlap).
    `lim(p)`: optional upper limit on its world x (a cloth in front cannot swing back through a leg); `lo(p)`: optional lower
    limit (a cloth behind is pushed back by a thigh swinging back). `rest`: its authored hang (x, z)."""

    def __init__(self, bone, chain, freq, zeta, lim=None, rest=(0.0, 0.0), lo=None):
        self.bone, self.chain, self.freq, self.zeta, self.lim, self.rest, self.lo = bone, tuple(chain), freq, zeta, lim, rest, lo


def spring_sim(body, springs, length, state=None, loop=False):
    """Local angles [n+1, k, 2] of every spring over the clip, and the end state (to chain a windup into its release)."""
    cycles = 4 if loop else 1
    n = int(round(length / SIM_DT))
    k = len(springs)
    if state is None:
        W, Wv = np.zeros((k, 2)), np.zeros((k, 2))
    else:
        W, Wv = state[0].copy(), state[1].copy()
    rest = np.array([s.rest for s in springs], float).reshape(k, 2)
    out = np.zeros((n + 1, k, 2))
    for c in range(cycles):
        for st in range(n + 1):
            if c > 0 and st == 0:
                continue
            p = body(st * SIM_DT)
            par = np.array([_world(p, *s.chain) for s in springs]).reshape(k, 2)
            for i, s in enumerate(springs):
                om = 2 * math.pi * s.freq
                acc = -om * om * (W[i] - rest[i]) - 2 * s.zeta * om * Wv[i]
                Wv[i] += acc * SIM_DT
                W[i] += Wv[i] * SIM_DT
                if s.lim is not None:
                    hi = s.lim(p)
                    if W[i, 0] > hi:
                        W[i, 0], Wv[i, 0] = hi, min(Wv[i, 0], 0.0)
                if s.lo is not None:
                    low = s.lo(p)
                    if W[i, 0] < low:
                        W[i, 0], Wv[i, 0] = low, max(Wv[i, 0], 0.0)
                out[st, i] = W[i] - par[i]
    if loop:
        drift = out[-1] - out[0]
        out = out - drift[None] * (np.arange(n + 1) / n)[:, None, None]
    return out, (W.copy(), Wv.copy())


def overlap(raw, length, loop, bone, drivers, lag, gain, prev=None):
    """`bone` trails the summed rotation of `drivers` by `lag` seconds, `gain` as much (head_overlap for any bone: a weapon's
    head behind the swinging arm, a skull behind the spine). prev = (body, length) of the clip just before (a release's windup)."""
    def f(t, p):
        tb = t - lag
        if loop:
            q = raw(tb % length)
        elif tb < 0 and prev is not None:
            q = prev[0](max(0.0, prev[1] + tb))
        else:
            q = raw(max(0.0, tb))
        d = _world(q, *drivers) - _world(p, *drivers)
        dy = sum(q.get(b, (0,) * 6)[1] - p.get(b, (0,) * 6)[1] for b in drivers)
        return {bone: (gain * d[0], gain * dy, gain * d[1], 0, 0, 0)}
    return f


def flat_feet(p, sides=("right", "left")):
    """The feet keep their soles flat on the ground under the hips, thigh and shin (plus what the clip adds: heel strike, toe-off)."""
    p = dict(p)
    hx = p.get("hips", (0,) * 6)[0]
    for s in sides:
        leg, shin = p.get(s + "_leg", (0,) * 6), p.get(s + "_shin", (0,) * 6)
        extra = p.get(s + "_foot", (0,) * 6)
        p[s + "_foot"] = (foot_flat(hx + leg[0] + shin[0]) + extra[0], extra[1], -0.6 * leg[2] + extra[2], 0, 0, 0)
    return p


class Act:
    """One clip being made: a body function t -> pose, and how its feet meet the ground (lock "feet": the lowest foot on the floor;
    "all": the lowest point of anything, for kneeling and lying; None: as authored)."""

    def __init__(self, name, length, loop, body, lock="feet"):
        self.name, self.length, self.loop, self.body, self.lock = name, length, loop, body, lock


HEAD = ("head", ("hips", "torso"), 0.09, 0.5)      # the King's head lag, the default for every biped


def bake(acts, geo, chained=False, springs=(), lags=(HEAD,), base=None, feet=True, settle=0.35):
    """Acts -> Clips. chained: a windup and its release (springs and lags carry across the seam). base = spring_base(...): one-shots
    start from the idle's spring state and blend their springs back into the idle's first frame over the last `settle` s."""
    clips, state, prev = [], (base[1] if base else None), None
    for a in acts:
        loop = a.loop is True
        lg = [overlap(a.body, a.length, loop, b, d, l, g, prev if chained else None) for b, d, l, g in lags]

        def full(t, a=a, lg=lg):
            p = a.body(t)
            for f in lg:
                p = addp(p, f(t, p))
            return flat_feet(p) if feet else p
        prev = (a.body, a.length)
        if springs:
            loc, end = spring_sim(full, springs, a.length, state if not loop else None, loop)
            state = end if chained else (base[1] if base else None)
        else:
            loc = None

        def pose(t, a=a, full=full, loc=loc):
            p = full(t)
            if loc is not None:
                q = loc[min(int(round(t / SIM_DT)), len(loc) - 1)].copy()
                if base is not None and a.loop is False and not a.name.endswith("_windup"):
                    q = q + (base[0] - q) * ss(a.length - settle, a.length, t)
                for i, s in enumerate(springs):
                    o = p.get(s.bone, (0,) * 6)
                    p[s.bone] = (q[i, 0], o[1], q[i, 1], o[3], o[4], o[5])
            if a.lock:
                p = foot_lock(geo, p, all_cubes=(a.lock == "all"))
            return to_kit(p)
        clips.append(K.Clip(a.name, a.length, a.loop, pose))
    return clips


def spring_base(idle_act, springs, lags=(HEAD,), feet=True):
    """(the springs' locals at the idle's first frame, their settled state there): what one-shots start from and end in."""
    if not springs:
        return None
    lg = [overlap(idle_act.body, idle_act.length, True, b, d, l, g) for b, d, l, g in lags]

    def full(t):
        p = idle_act.body(t % idle_act.length)
        for f in lg:
            p = addp(p, f(t % idle_act.length, p))
        return flat_feet(p) if feet else p
    loc, _ = spring_sim(full, springs, idle_act.length, None, True)
    _l, st = spring_sim(full, springs, idle_act.length * 3, None, False)
    return loc[0], st
