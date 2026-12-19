"""Quadruped motion kit (0.6, D81): planted feet by leg IK, gaits, and spring chains for overlap. Used by quadruped_template.py
and ironhide_behemoth.py; pure Python + numpy like encounter_kit.

A clip is written as an Act: a body function body(t) -> {bone: (rx, ry, rz, px, py, pz)} (file convention, offsets from rest) for
the bones that are not legs, and a feet function feet(t) -> {leg: Foot} that says where each foot is (a point on the ground in
model space, or lifted) and how the sole is tilted. bake() then, for every sample:
  1. poses the body, finds each leg's parent (chest or body) in model space (encounter_kit.fk: GeckoLib's own math),
  2. solves the leg's thigh, shin and foot angles so the ankle reaches the foot point and the sole lies at its tilt (two-bone IK
     in the leg's plane, knee forward, a sideways splay; the foot bone counter-rotates) -> a planted foot does not slide or sink,
  3. adds the spring chains (tail, jaw, ears, chains, the tower): each segment's world angle chases its parent's world angle plus
     the authored offset through a damped spring, pushed by the parent's acceleration -> lag, overshoot and settle (overlap and
     follow-through) without keying them by hand. Loops run several cycles and keep the last (first frame = last frame).
Leg names: front_right, front_left, back_right, back_left; bones <leg>_leg, <leg>_shin, <leg>_foot (rig_contract.QUADRUPED).
Coordinates in this module are GAME model space (x mirrored from the file, see encounter_kit.fk) unless a name says "file".
"""
import math

import numpy as np

import encounter_kit as K
from encounter_kit import ss, wave  # noqa: F401  (re-exported for the model scripts)

LEGS = ("front_right", "front_left", "back_right", "back_left")
SIM_DT = 1.0 / 240
DRIVE_RATE = 60


# ================================================================ pose helpers (6-tuples: rot x, y, z, pos x, y, z; file convention)
def V(d):
    return {b: tuple((list(v) + [0, 0, 0, 0, 0, 0])[:6]) for b, v in d.items()}


def addp(a, b, s=1.0):
    out = dict(a)
    for bone, v in b.items():
        va = out.get(bone, (0,) * 6)
        v = tuple((list(v) + [0] * 6)[:6])
        out[bone] = tuple(va[k] + s * v[k] for k in range(6))
    return out


def mixp(a, b, x):
    out = {}
    for bone in set(a) | set(b):
        va, vb = a.get(bone, (0,) * 6), b.get(bone, (0,) * 6)
        out[bone] = tuple(va[k] + (vb[k] - va[k]) * x for k in range(6))
    return out


def scalep(a, s):
    return {b: tuple(x * s for x in v) for b, v in a.items()}


EASE = {"io": lambda u: u * u * (3 - 2 * u), "in": lambda u: u ** 2.2, "out": lambda u: 1 - (1 - u) ** 2.4,
        "lin": lambda u: u, "snap": lambda u: 1 - (1 - u) ** 4, "hold": lambda u: 0.0}


def track(keys):
    """keys: [(time, pose, ease of the segment that ends here)]. Hermite (Catmull-Rom tangents) through the key poses on the eased
    segment time. A key reached with "io" stops (zero tangent: a hold), "in" accelerates into it (a strike), "out"/"snap" brake;
    a key reached with "lin" or passed through keeps its speed (the move flows on an arc). Same idea as hollow_king.track."""
    ts = [k[0] for k in keys]
    ps = [V(k[1]) for k in keys]
    bones = sorted({b for p in ps for b in p})
    ps = [{b: p.get(b, (0.0,) * 6) for b in bones} for p in ps]

    def f(t):
        if t <= ts[0]:
            return dict(ps[0])
        if t >= ts[-1]:
            return dict(ps[-1])
        n = max(i for i in range(len(ts) - 1) if ts[i] <= t)
        u = EASE[keys[n + 1][2]]((t - ts[n]) / (ts[n + 1] - ts[n]))
        p0, p1, p2, p3 = ps[max(n - 1, 0)], ps[n], ps[n + 1], ps[min(n + 2, len(ps) - 1)]
        stop1 = keys[n][2] in ("io", "hold") or n == 0
        stop2 = keys[n + 1][2] in ("io", "out", "snap", "hold") or n + 2 >= len(ps)
        h00, h10, h01, h11 = 2 * u ** 3 - 3 * u ** 2 + 1, u ** 3 - 2 * u ** 2 + u, -2 * u ** 3 + 3 * u ** 2, u ** 3 - u ** 2
        out = {}
        for b in bones:
            a0, a1, a2, a3 = (p.get(b, (0,) * 6) for p in (p0, p1, p2, p3))
            v = []
            for k in range(6):
                m1 = 0.0 if stop1 else 0.5 * (a2[k] - a0[k])
                m2 = 0.0 if stop2 else 0.5 * (a3[k] - a1[k])
                v.append(h00 * a1[k] + h10 * m1 + h01 * a2[k] + h11 * m2)
            out[b] = tuple(v)
        return out
    return f


def layered(base, *layers):
    def f(t):
        p = base(t)
        for ly in layers:
            p = addp(p, ly(t))
        return p
    return f


def to_kit(p):
    return {b: {"rot": tuple(v[:3]), "pos": tuple(v[3:6])} for b, v in p.items()}


def euler_file(R):
    """File-convention degrees (x, y, z) of a world rotation (inverse of encounter_kit._rot: Rz(z) Ry(-y) Rx(-x))."""
    b = -math.asin(max(-1.0, min(1.0, R[2, 0])))
    a = math.atan2(R[2, 1], R[2, 2])
    c = math.atan2(R[1, 0], R[0, 0])
    return np.array([-math.degrees(a), -math.degrees(b), math.degrees(c)])


# ================================================================ feet and legs
class Foot:
    """Where a foot is: ankle point (game model space, units) and the sole's tilt in degrees (file x: + = toes down / heel up).
    grounded: True while it carries weight (the gate and the dust markers use it)."""
    __slots__ = ("x", "y", "z", "tilt", "grounded")

    def __init__(self, x, y, z, tilt=0.0, grounded=True):
        self.x, self.y, self.z, self.tilt, self.grounded = x, y, z, tilt, grounded

    def moved(self, dx=0.0, dy=0.0, dz=0.0, tilt=None, grounded=None):
        return Foot(self.x + dx, self.y + dy, self.z + dz, self.tilt if tilt is None else tilt,
                    self.grounded if grounded is None else grounded)


def gpiv(b):
    p = b["pivot"]
    return np.array([-p[0], p[1], p[2]], float)


class Leg:
    """One leg's geometry from the geo bones: thigh and shin lengths in the leg plane, rest angles, the ankle's height over the sole."""

    def __init__(self, by, name):
        self.name = name
        self.leg, self.shin, self.foot = name + "_leg", name + "_shin", name + "_foot"
        self.parent = by[self.leg]["parent"]
        p0, p1, p2 = gpiv(by[self.leg]), gpiv(by[self.shin]), gpiv(by[self.foot])
        self.piv = p0
        v1, v2 = p1 - p0, p2 - p1
        self.L1, self.L2 = math.hypot(v1[1], v1[2]), math.hypot(v2[1], v2[2])
        self.th1 = math.atan2(v1[2], -v1[1])                 # rest direction from straight down, + = toward +z (back)
        self.th2 = math.atan2(v2[2], -v2[1])
        sole = min(K.cube_corners(c)[:, 1].min() for c in by[self.foot].get("cubes", [])) if by[self.foot].get("cubes") else 0.0
        self.ankle_h = p2[1] - sole
        self.home = Foot(p2[0], self.ankle_h, p2[2])        # where the ankle is at rest, standing
        zs = np.concatenate([K.cube_corners(c)[:, 2] for c in by[self.foot].get("cubes", [])]) if by[self.foot].get("cubes") else np.zeros(1)
        self.toe, self.heel = max(0.0, p2[2] - zs.min()), max(0.0, zs.max() - p2[2])   # sole length ahead of / behind the ankle

    def solve(self, Mp, foot):
        """File angles (leg x, leg z, shin x, foot x) putting the ankle at foot (game space) with the sole at foot.tilt, given the
        parent bone's world matrix Mp."""
        # a tilted sole turns about its toe (heel up, + tilt) or its heel (toes up, - tilt), not about the ankle: the toes or the heel
        # stay where a flat foot had them
        tr = math.radians(foot.tilt)
        lift = self.toe * math.sin(tr) if tr > 0 else self.heel * math.sin(-tr)
        tgt = np.linalg.solve(Mp, np.array([foot.x, foot.y + lift, foot.z, 1.0]))[:3]
        r = tgt - self.piv
        splay = math.atan2(r[0], -r[1])                    # file +z moves a hanging limb toward game +x
        h = math.hypot(r[0], r[1])
        d = math.hypot(h, r[2])
        lo, hi = abs(self.L1 - self.L2) + 0.05, self.L1 + self.L2 - 0.02
        d = min(max(d, lo), hi)
        phi = math.atan2(r[2], h)
        beta = math.acos(max(-1.0, min(1.0, (self.L1 ** 2 + d * d - self.L2 ** 2) / (2 * self.L1 * d))))
        gamma = math.acos(max(-1.0, min(1.0, (self.L1 ** 2 + self.L2 ** 2 - d * d) / (2 * self.L1 * self.L2))))
        A1 = phi - beta                                     # knee forward
        A2 = A1 + (math.pi - gamma)
        leg_x = math.degrees(A1 - self.th1)
        shin_x = math.degrees((A2 - A1) - (self.th2 - self.th1))
        R = Mp[:3, :3]
        P = math.degrees(math.atan2(-R[2, 1], R[1, 1]))   # the parent's pitch (file x)
        foot_x = foot.tilt - P - leg_x - shin_x
        return leg_x, math.degrees(splay), shin_x, foot_x


class Rig:
    """The model's geo bones plus its four legs and its spring chains."""

    def __init__(self, geo, chains=(), stand=0.0):
        self.geo = geo
        self.stand = stand              # standing height offset of the body (units): < 0 keeps the knees a little bent, so a
                                        # planted foot can reach forward and back without the leg running out of length
        self.by = {b["name"]: b for b in geo}
        self.legs = {n: Leg(self.by, n) for n in LEGS}
        self.chains = list(chains)
        self.chain_bones = {s.bone for c in self.chains for s in c.segs}

    def home(self):
        return {n: self.legs[n].home for n in LEGS}

    def solve(self, body, feet):
        """Full pose (6-tuples) = body + legs solved for feet. Leg bones in body are added on top of the IK (small offsets) unless the
        foot entry is None (then body's leg angles are used as they are: kneeling, a lifted kick)."""
        if self.stand:
            body = dict(body)
            b = body.get("body", (0,) * 6)
            body["body"] = (b[0], b[1], b[2], b[3], b[4] + self.stand, b[5])
        mats = K.fk(self.geo, to_kit(body))
        out = dict(body)
        for n, lg in self.legs.items():
            f = feet.get(n)
            if f is None:
                continue
            lx, lz, sx, fx = lg.solve(mats[lg.parent], f)
            for bone, v in ((lg.leg, (lx, 0, lz)), (lg.shin, (sx, 0, 0)), (lg.foot, (fx, 0, 0))):
                extra = body.get(bone, (0,) * 6)
                out[bone] = (v[0] + extra[0], v[1] + extra[1], v[2] + extra[2], extra[3], extra[4], extra[5])
        return out


# ================================================================ gaits
def gait_feet(rig, t, period, offsets, duty, stride, lift, tilt=18.0, lateral=0.0):
    """Feet for a cyclic gait. offsets: leg -> phase at which it touches down (0..1). duty: stance fraction. stride: how far the
    foot travels under the body during stance (units). In stance the foot moves back at exactly stride / (duty * period) units
    per second (the ground speed: no slide); in swing it lifts (heel first, toes curl back) and reaches forward on an arc."""
    out = {}
    for n in LEGS:
        h = rig.legs[n].home
        u = (t / period - offsets[n]) % 1.0
        if u < duty:                                    # stance: forward -> back, flat
            s = u / duty
            z = h.z - stride / 2 + stride * s
            roll_in = 1 - ss(0.0, 0.12, s)              # the sole lands toes up a little and rolls flat
            out[n] = Foot(h.x, h.y, z, -3 * roll_in + tilt * 0.4 * ss(0.88, 1.0, s), True)
        else:                                           # swing: back -> forward, lifted
            s = (u - duty) / (1 - duty)
            # Hermite in z: leaves and lands moving back at the stance speed (relative to the body), i.e. standing still on the
            # ground at lift-off and touchdown: no skid when the foot lands
            vb = stride / duty * (1 - duty)              # backward speed in units per swing-time
            h00, h10, h01, h11 = 2 * s ** 3 - 3 * s ** 2 + 1, s ** 3 - 2 * s ** 2 + s, -2 * s ** 3 + 3 * s ** 2, s ** 3 - s ** 2
            z = h00 * (h.z + stride / 2) + h10 * vb + h01 * (h.z - stride / 2) + h11 * vb
            y = h.y + lift * math.sin(math.pi * min(1.0, s * 1.08)) ** 1.2
            tl = tilt * math.sin(math.pi * min(1.0, s * 1.4)) - 6 * ss(0.8, 1.0, s)
            out[n] = Foot(h.x + lateral * math.sin(math.pi * s), y, z, tl, False)
    return out


def planted(rig, shift=None):
    """Every foot on its home spot (standing). shift: leg -> (dx, dz) to stand wider or staggered."""
    out = {}
    for n, f in rig.home().items():
        dx, dz = (shift or {}).get(n, (0.0, 0.0))
        out[n] = f.moved(dx=dx, dz=dz)
    return out


def step(a, b, s, lift):
    """A foot moving from a to b over s in 0..1 on an arc (a stepping foot inside a one-shot clip)."""
    e = s * s * (3 - 2 * s)
    y = a.y + (b.y - a.y) * e + lift * math.sin(math.pi * min(max(s, 0), 1))
    tl = a.tilt + (b.tilt - a.tilt) * e + 14 * math.sin(math.pi * min(max(s, 0), 1))
    return Foot(a.x + (b.x - a.x) * e, y, a.z + (b.z - a.z) * e, tl, s <= 0 or s >= 1)


# ================================================================ spring chains (overlap, follow-through)
class Seg:
    """One bone of a chain: spring frequency (Hz), damping ratio, which axes it swings on (subset of 'xyz'), and how much the
    parent's acceleration pushes it (degrees per unit/s^2, per axis: x <- -az (hangs back), z <- -ax, y <- +ax (a tail))."""

    def __init__(self, bone, freq, zeta, axes="xz", push=0.0, limit=60.0):
        self.bone, self.freq, self.zeta, self.axes, self.push, self.limit = bone, freq, zeta, axes, push, limit


class Chain:
    """Segments in order from the root of the chain. level: chains are simulated level by level (a chain on the tower is
    simulated after the tower's own wobble, so it swings from the moving tower)."""

    def __init__(self, segs, level=0):
        self.segs, self.level = segs, level


def _drive(rig, body_full, length, bones):
    """World euler angles and pivot positions of the given bones, sampled at DRIVE_RATE over [0, length]."""
    n = max(2, int(math.ceil(length * DRIVE_RATE)))
    ts = np.linspace(0, length, n + 1)
    ang = {b: np.zeros((n + 1, 3)) for b in bones}
    pos = {b: np.zeros((n + 1, 3)) for b in bones}
    for k, t in enumerate(ts):
        mats = K.fk(rig.geo, to_kit(body_full(t)))
        for b in bones:
            M = mats[b]
            ang[b][k] = euler_file(M[:3, :3])
            pos[b][k] = (M @ np.append(gpiv(rig.by[b]), 1.0))[:3]
    return ts, ang, pos


def simulate(rig, pose_fn, length, loop, state=None, cycles=3, body_fn=None):
    """Runs every chain over the clip. pose_fn(t): the full pose (legs solved) WITHOUT chain motion, but with the authored local
    offsets of chain bones (they become the springs' targets). Returns (sampler(t) -> {bone: local 6-tuple}, end state).
    state: {bone: (W, Wv)} world angle and velocity per segment to start from (else settled on the first frame's target)."""
    if not rig.chains:
        return (lambda t: {}), {}
    body_fn = body_fn or pose_fn          # only the chain bones' authored offsets are read from it, 240 times a second
    levels = sorted({c.level for c in rig.chains})
    results = {}                                     # bone -> (ts, local[n, 3])
    end_state = {}
    reps = cycles if loop else 1
    for lv in levels:
        chains = [c for c in rig.chains if c.level == lv]

        def full(t, results=dict(results)):
            p = dict(pose_fn(t % length if loop and t > length else t))
            for bone, (ts_, loc) in results.items():
                v = _interp(ts_, loc, t)
                o = p.get(bone, (0,) * 6)
                p[bone] = (v[0], v[1], v[2], o[3], o[4], o[5])
            return p
        parents = sorted({rig.by[c.segs[0].bone]["parent"] for c in chains})
        ts, ang, pos = _drive(rig, full, length, parents)
        dt_d = ts[1] - ts[0]
        acc = {}
        for b in parents:
            v = np.gradient(pos[b], dt_d, axis=0)
            a = np.gradient(v, dt_d, axis=0)
            if loop:                                 # wrap the ends of a loop
                a[0] = a[-1] = 0.5 * (a[1] + a[-2])
            acc[b] = a
        n = int(round(length / SIM_DT))
        for c in chains:
            par = rig.by[c.segs[0].bone]["parent"]
            m = len(c.segs)
            W = np.zeros((m, 3))
            Wv = np.zeros((m, 3))
            tgt0 = _targets(c, body_fn(0.0), _interp(ts, ang[par], 0.0), None, np.zeros(3))
            for i, s in enumerate(c.segs):
                if state and s.bone in state:
                    W[i], Wv[i] = state[s.bone]
                else:
                    W[i] = tgt0[i]
            out = np.zeros((n + 1, m, 3))
            for cyc in range(reps):
                for k in range(n + 1):
                    if cyc > 0 and k == 0:
                        out[0] = out[n].copy()      # t = 0 of this cycle is t = length of the last: keep the settled value
                        continue
                    t = k * SIM_DT
                    pa = _interp(ts, ang[par], t)
                    a = _interp(ts, acc[par], t)
                    bp = body_fn(t)
                    tg = _targets(c, bp, pa, W, a)
                    off_now = np.array([bp.get(sg.bone, (0,) * 6)[:3] for sg in c.segs], float)
                    for i, s in enumerate(c.segs):
                        om = 2 * math.pi * s.freq
                        for ax in range(3):
                            if "xyz"[ax] not in s.axes:       # a stiff axis follows the pose exactly (no push, no lag)
                                W[i, ax] = (pa if i == 0 else W[i - 1])[ax] + off_now[i, ax]
                                Wv[i, ax] = 0.0
                                continue
                            accel = om * om * (tg[i, ax] - W[i, ax]) - 2 * s.zeta * om * Wv[i, ax]
                            Wv[i, ax] += accel * SIM_DT
                            W[i, ax] += Wv[i, ax] * SIM_DT
                            ref = (pa if i == 0 else W[i - 1])[ax] + off_now[i, ax]     # clamp around the pose, not the push
                            lo = ref - s.limit
                            hi = ref + s.limit
                            if W[i, ax] < lo or W[i, ax] > hi:
                                W[i, ax] = min(max(W[i, ax], lo), hi)
                                Wv[i, ax] *= 0.3
                    loc = np.zeros((m, 3))
                    loc[0] = W[0] - pa
                    for i in range(1, m):
                        loc[i] = W[i] - W[i - 1]
                    out[k] = loc
            for i, s in enumerate(c.segs):
                end_state[s.bone] = (W[i].copy(), Wv[i].copy())
            if loop:
                drift = out[-1] - out[0]
                out = out - drift[None] * (np.arange(n + 1) / n)[:, None, None]
            tsim = np.arange(n + 1) * SIM_DT
            for i, s in enumerate(c.segs):
                results[s.bone] = (tsim, out[:, i, :])

    def sampler(t):
        return {b: tuple(_interp(ts_, loc, t)) + (0.0, 0.0, 0.0) for b, (ts_, loc) in results.items()}
    return sampler, end_state


def _targets(chain, pose, parent_ang, W, a):
    """World target angle per segment: the previous segment's world angle (or the parent's) plus this bone's authored offset,
    plus the push of the parent's acceleration."""
    m = len(chain.segs)
    tg = np.zeros((m, 3))
    for i, s in enumerate(chain.segs):
        base = parent_ang if i == 0 else (W[i - 1] if W is not None else tg[i - 1])
        off = np.array(pose.get(s.bone, (0,) * 6)[:3], float)
        push = np.clip(np.array([-a[2], a[0], -a[0]]) * s.push * (1.0 + 0.35 * i), -0.6 * s.limit, 0.6 * s.limit)
        tg[i] = base + off + push
    return tg


def _interp(ts, arr, t):
    if t <= ts[0]:
        return arr[0]
    if t >= ts[-1]:
        return arr[-1]
    k = int(np.searchsorted(ts, t) - 1)
    k = max(0, min(k, len(ts) - 2))
    x = (t - ts[k]) / (ts[k + 1] - ts[k])
    return arr[k] * (1 - x) + arr[k + 1] * x


# ================================================================ acts and baking
class Act:
    """One clip being made. body(t): pose of the non-leg bones (6-tuples), plus optional offsets on leg bones. feet(t): leg ->
    Foot or None (None = the body's own leg angles, no IK). loop: True / False / "hold_on_last_frame"."""

    def __init__(self, name, length, loop, body, feet, floor=False):
        self.name, self.length, self.loop, self.body, self.feet = name, float(length), loop, body, feet
        self.floor = floor              # lift the whole model (root) so nothing goes under the ground (lying down, dying)


def bake(rig, acts, chained=False, base=None, settle=0.4):
    """Acts -> encounter_kit Clips. chained: acts play one after another (windup then release): chain state carries over.
    base: (state, first-frame chain locals) of the idle; one-shots start from the idle's chain state and, unless held or a
    windup, blend their chain bones back to the idle's first frame over the last `settle` seconds (no pop into idle)."""
    clips, state = [], (base[0] if base else None)
    for a in acts:
        def pose_fn(t, a=a):
            return rig.solve(a.body(t), a.feet(t))
        loop = a.loop is True
        sampler, end = simulate(rig, pose_fn, a.length, loop, None if loop else state, body_fn=a.body)
        if chained:
            state = end
        elif base:
            state = base[0]
        blend = base is not None and not loop and a.loop != "hold_on_last_frame" and not a.name.endswith("_windup")
        base_loc = base[1] if base else None

        def pose(t, a=a, pose_fn=pose_fn, sampler=sampler, blend=blend, base_loc=base_loc):
            p = dict(pose_fn(t))
            ch = sampler(t)
            if blend and base_loc:
                x = ss(a.length - settle, a.length, t)
                ch = {b: tuple(v[k] + (base_loc.get(b, v)[k] - v[k]) * x for k in range(6)) for b, v in ch.items()}
            for b, v in ch.items():
                o = p.get(b, (0,) * 6)
                p[b] = (v[0], v[1], v[2], o[3], o[4], o[5])
            if not a.floor:
                p = clear_floor(rig, p)
            if a.floor:
                low = min(c[:, 1].min() for _b, _k, c in K.posed_cubes(rig.geo, to_kit(p)))
                if low < 0:
                    r = p.get("root", (0,) * 6)
                    p["root"] = (r[0], r[1], r[2], r[3], r[4] - low, r[5])
            return to_kit(p)
        clips.append(K.Clip(a.name, a.length, a.loop, pose))
    return clips


# groups that may be lifted off the floor: (bones that turn, share of the lift each, sign of a lift in file x, the bones they carry)
CLEAR = [(("neck", "head"), (0.35, 0.65), -1.0), (("tail_2", "tail_3", "tail_4", "tail_5", "tail_6"), (0.3, 0.25, 0.2, 0.15, 0.1), 1.0),
         (("tail_2", "tail_3", "tail_4"), (0.4, 0.35, 0.25), 1.0)]


def _below(rig, p, bones, margin):
    lows = [c[:, 1].min() for b, _k, c in K.posed_cubes(rig.geo, to_kit(p)) if b in bones]
    return (min(lows) if lows else 99.0) < margin


def clear_floor(rig, p, margin=-0.5, most=70.0):
    """A head swung down or a tail swung low must not sink into the floor: when one does, the neck and head (or the tail tip) turn
    up just enough that the lowest corner touches the floor (found by bisection, so the lift changes smoothly frame to frame).
    Feet are left alone (the IK puts them on the floor)."""
    if not hasattr(rig, "_clear_sets"):
        kids = {}
        for b in rig.geo:
            kids.setdefault(b.get("parent"), []).append(b["name"])
        def below(n):
            out, st = set(), [n]
            while st:
                x = st.pop()
                out.add(x)
                st += kids.get(x, [])
            return out
        rig._clear_sets = [(g, w, sg, below(g[0])) for g, w, sg in CLEAR if all(x in {b["name"] for b in rig.geo} for x in g)]
    for g, w, sg, carried in rig._clear_sets:
        if not _below(rig, p, carried, margin):
            continue
        def lifted(s):
            q = dict(p)
            for bone, share in zip(g, w):
                o = q.get(bone, (0,) * 6)
                q[bone] = (o[0] + sg * most * share * s,) + tuple(o[1:])
            return q
        lo, hi = 0.0, 1.0
        for _ in range(7):
            mid = (lo + hi) / 2
            if _below(rig, lifted(mid), carried, margin):
                lo = mid
            else:
                hi = mid
        p = lifted(hi)
    return p


def idle_base(rig, idle_act):
    """(settled chain state at the idle's first frame, chain locals at that frame): what one-shots start from and end in."""
    pose_fn = lambda t: rig.solve(idle_act.body(t), idle_act.feet(t))
    sampler, _ = simulate(rig, pose_fn, idle_act.length, True, body_fn=idle_act.body)
    _s2, st = simulate(rig, lambda t: pose_fn(t % idle_act.length), idle_act.length * 3, False,
                       body_fn=lambda t: idle_act.body(t % idle_act.length))
    return st, sampler(0.0)


# ================================================================ checks used by the scripts and the gates
def foot_slip(geo, anim, feet_bones, rate=40):
    """For an exported clip: the ground speed (units/s, median over every foot flat on the ground) and how fast a flat, grounded
    foot moves against it (worst and 90th percentile, units/s). Measured at the ankle (the foot bone's pivot) while the sole is
    flat (within 2.5 degrees) and touching the floor: a heel rolling up or a toe landing is not a slide."""
    L = anim["animation_length"]
    n = max(4, int(L * rate))
    by = {b["name"]: b for b in geo}
    lows, zs, xs, flat = [], [], [], []
    for k in range(n + 1):
        pose = K.sample_pose(anim, L * k / n)
        mats = K.fk(geo, pose)
        pc = K.posed_cubes(geo, pose)
        rl, rz, rx, rf = [], [], [], []
        for fb in feet_bones:
            pts = np.concatenate([p for b, _k, p in pc if b == fb])
            a = (mats[fb] @ np.append(gpiv(by[fb]), 1.0))[:3]
            e = euler_file(mats[fb][:3, :3])
            rl.append(pts[:, 1].min())
            rz.append(a[2])
            rx.append(a[0])
            rf.append(abs(e[0]) < 2.5)
        lows.append(rl)
        zs.append(rz)
        xs.append(rx)
        flat.append(rf)
    lows, zs, xs, flat = np.array(lows), np.array(zs), np.array(xs), np.array(flat)
    dt = L / n
    vz = np.diff(zs, axis=0) / dt
    vx = np.diff(xs, axis=0) / dt
    on = (lows[:-1] < 0.8) & (lows[1:] < 0.8) & flat[:-1] & flat[1:]
    if not on.any():
        return 0.0, 0.0, 0.0
    v_ground = float(np.median(vz[on]))
    slip = np.sqrt((vz - v_ground) ** 2 + vx ** 2)[on]
    return v_ground, float(slip.max()), float(np.percentile(slip, 90))
