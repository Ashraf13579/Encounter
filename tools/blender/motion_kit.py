"""Motion tools for flagship clips (0.7, D92): key-pose tracks, layers, and spring chains for overlap.

Poses here are {bone: 9-tuple} offsets from the rest pose in the file's convention (encounter_kit docstring): rotation x, y, z in
degrees, position x, y, z in model units, and scale DELTAS x, y, z (0 = unscaled; exported as 1 + delta, GeckoLib scales about the
pivot). Tuples shorter than 9 are padded with zeros, so a pose can be written as {"neck": (-20, 0, 0)}.

  track(keys)        Catmull-Rom through key poses with an ease per segment (from hollow_king.py: holds stop, strikes accelerate).
  layered(f, *ls)    adds layers (breathing, tremble, flap cycles) on top of a track.
  Springs(...)       follow-through and overlap: chains (neck > head > jaw, tail segments, wing fingers) lag their parents through
                     damped springs on their world angles, so a fast move of the body is followed 1 to 3 frames later by the neck,
                     then the head, then the jaw, and they overshoot and settle (ANIMATION_QUALITY.md rule 3). Loops simulate several
                     cycles and close exactly; one-shots start from the base loop's spring state and blend back to it at the end.
  bake(...)          turns pose functions into encounter_kit Clips (springs applied, optional foot lock).
"""
import math

import numpy as np

import encounter_kit as K

Z9 = (0.0,) * 9


def P(d):
    """Pads every value of a pose dict to 9 floats."""
    return {b: tuple((list(v) + [0.0] * 9)[:9]) for b, v in d.items()}


# Pseudo-bones (names starting with "~") carry the parameters of a whole pose that is rebuilt after interpolation (the winged
# template's wing: tracks blend its parameters, not its Euler angles, so a fold never swings the wing through the body). They may be
# blended (mixp, track) only with poses that have them too, never added to each other; RESOLVERS turn them into real bones.
RESOLVERS = []
FILLERS = []
FLOORS = []      # f(geo, pose) -> pose: run on frames that stand on the ground (after the foot lock), e.g. lift a wing out of it     # f(pose) -> the pose with its pseudo-bones at their neutral value (a pose without wings = open wings, angle 0)


def resolve(p):
    for r in RESOLVERS:
        p = r(p)
    return {b: v for b, v in p.items() if not b.startswith("~")}


def _pseudo_fill(poses):
    """Poses about to be blended: if some carry pseudo-bones and some do not, the others get the neutral ones."""
    keys = [frozenset(b for b in p if b.startswith("~")) for p in poses]
    if all(k == keys[0] for k in keys):
        return list(poses)
    out = []
    for p in poses:
        for f in FILLERS:
            p = f(p)
        out.append(p)
    return out


def addp(a, b, s=1.0):
    out = dict(a)
    for bone, v in b.items():
        if bone.startswith("~") and bone in out:
            raise ValueError("two whole wing poses added (%s): use S()/ON() to replace one with the other" % bone)
        va = out.get(bone, Z9)
        v = tuple((list(v) + [0.0] * 9)[:9])
        out[bone] = tuple(va[k] + s * v[k] for k in range(9))
    return out


def mixp(a, b, x):
    a, b = _pseudo_fill((a, b))
    out = {}
    for bone in set(a) | set(b):
        va, vb = a.get(bone, Z9), b.get(bone, Z9)
        out[bone] = tuple(va[k] + (vb[k] - va[k]) * x for k in range(9))
    return out


def scalep(a, s):
    return {b: tuple(x * s for x in v) for b, v in a.items()}


EASE = {"io": lambda u: u * u * (3 - 2 * u), "in": lambda u: u ** 2.2, "out": lambda u: 1 - (1 - u) ** 2.4,
        "lin": lambda u: u, "snap": lambda u: 1 - (1 - u) ** 4}


def track(keys):
    """keys: [(time, pose, ease of the segment that ends here)]. Catmull-Rom through the key poses on the eased segment time: a
    pass-through key keeps its speed (an arc flows through it), "io" keys stop (holds), "in" accelerates into a strike, "out" and
    "snap" brake. Same rules as the Hollow King's tracks."""
    keys = [(t, P(p), e) for t, p, e in keys]
    ts = [k[0] for k in keys]
    ps = [k[1] for k in keys]
    ps = _pseudo_fill(ps)
    bones = sorted({b for p in ps for b in p})

    def f(t):
        if t <= ts[0]:
            return dict(ps[0])
        if t >= ts[-1]:
            return dict(ps[-1])
        n = max(i for i in range(len(ts) - 1) if ts[i] <= t)
        u = EASE[keys[n + 1][2]]((t - ts[n]) / (ts[n + 1] - ts[n]))
        p0, p1, p2, p3 = ps[max(n - 1, 0)], ps[n], ps[n + 1], ps[min(n + 2, len(ps) - 1)]
        stop1 = keys[n][2] == "io" or n == 0
        stop2 = keys[n + 1][2] in ("io", "out", "snap") or n + 2 >= len(ps)
        h00, h10, h01, h11 = 2 * u ** 3 - 3 * u ** 2 + 1, u ** 3 - 2 * u ** 2 + u, -2 * u ** 3 + 3 * u ** 2, u ** 3 - u ** 2
        out = {}
        for b in bones:
            a0, a1, a2, a3 = (p.get(b, Z9) for p in (p0, p1, p2, p3))
            v = []
            for k in range(9):
                m1 = 0.0 if stop1 else 0.5 * (a2[k] - a0[k])
                m2 = 0.0 if stop2 else 0.5 * (a3[k] - a1[k])
                v.append(h00 * a1[k] + h10 * m1 + h01 * a2[k] + h11 * m2)
            out[b] = tuple(v)
        return out
    return f


def layered(f, *layers):
    def g(t):
        p = f(t)
        for ly in layers:
            p = addp(p, ly(t))
        return p
    return g


def env(a, b, c, d):
    """0 before a, rising to 1 at b, 1 until c, falling to 0 at d."""
    return lambda t: K.ss(a, b, t) * (1 - K.ss(c, d, t))


def tremble(amp, bones, freq=31.0, e=None):
    """A shaking strain layer (charging breath, rage), different phase per bone, scaled by the envelope e(t)."""
    def f(t):
        s = e(t) if e else 1.0
        return {b: (amp * s * math.sin(t * freq + 1.7 * k), amp * 0.6 * s * math.sin(t * freq * 1.3 + k),
                    amp * 0.5 * s * math.sin(t * freq * 0.7 + 2 * k)) for k, b in enumerate(bones)}
    return lambda t: P(f(t))


# ================================================================ springs: overlap and follow-through
class Chain:
    """One spring chain: bones from the base outward. driver: authored bones whose rotations add up to the chain base's parent
    world angle. springs: (frequency Hz, damping ratio) per bone, stiff at the base, looser outward (the tip lags most).
    gain: how much of the lag each axis keeps (x, y, z): a wing finger lags in the flap axis but should not twist."""

    def __init__(self, bones, driver, springs, gain=(1.0, 1.0, 1.0)):
        self.bones, self.driver, self.springs, self.gain = list(bones), list(driver), list(springs), np.array(gain, float)


class Springs:
    DT = 1.0 / 240

    def __init__(self, chains):
        self.chains = chains

    def _targets(self, pose):
        """For each chain: driver world angle (3) and the authored local rotation of each bone (n, 3)."""
        out = []
        for c in self.chains:
            d = np.zeros(3)
            for b in c.driver:
                d += np.array(pose.get(b, Z9)[:3])
            a = np.array([pose.get(b, Z9)[:3] for b in c.bones], float)
            out.append((d, a))
        return out

    def rest_state(self, pose):
        st = []
        for (d, a), c in zip(self._targets(pose), self.chains):
            W = d + np.cumsum(a, axis=0)
            st.append((W, np.zeros_like(W)))
        return st

    def simulate(self, body, length, state=None, loop=False, cycles=4):
        """Runs the springs under body(t). Returns (n+1 samples of [per chain (n, 3) local rotations], end state)."""
        n = max(2, int(round(length / self.DT)))
        carried = state is not None
        st = [(w.copy(), v.copy()) for w, v in state] if carried else self.rest_state(body(0.0))
        reps = cycles if loop else 1
        out = [None] * (n + 1)
        for r in range(reps):
            for k in range(n + 1):
                if r > 0 and k == 0:
                    continue
                t = k * self.DT if k < n else length
                tg = self._targets(body(t))
                locs = []
                for ci, (c, (d, a)) in enumerate(zip(self.chains, tg)):
                    W, V = st[ci]
                    prev = d
                    loc = np.zeros_like(a)
                    for i in range(len(c.bones)):
                        f, z = c.springs[min(i, len(c.springs) - 1)]
                        om = 2 * math.pi * f
                        target = prev + a[i]
                        if k > 0 or not carried:       # a carried state already holds this instant (no double step)
                            acc = om * om * (target - W[i]) - 2 * z * om * V[i]
                            V[i] += acc * self.DT
                            W[i] += V[i] * self.DT
                        lag = (W[i] - target) * c.gain
                        loc[i] = a[i] + lag
                        prev = prev + loc[i]
                    locs.append(loc)
                out[k] = locs
        if loop:
            for ci in range(len(self.chains)):
                drift = out[n][ci] - out[0][ci]
                for k in range(n + 1):
                    out[k][ci] = out[k][ci] - drift * (k / n)
        return out, [(w.copy(), v.copy()) for w, v in st]

    def apply(self, pose, locs):
        p = dict(pose)
        for c, loc in zip(self.chains, locs):
            for i, b in enumerate(c.bones):
                v = list(p.get(b, Z9))
                v[0:3] = [float(x) for x in loc[i]]
                p[b] = tuple(v)
        return p


class Act:
    """One clip in the making: a body pose function and how to finish it. lock: None, or a list of bones whose lowest point must
    touch y = 0 (planted feet; the hips move up or down). end: "base" blends the springs back to the base loop's start state over
    the last 0.3 s (one-shots that return to idle), "keep" leaves them (windups, held clips)."""

    def __init__(self, name, length, loop, body, lock=None, end="base", base=None, ground=None, springs=None, start=None):
        self.name, self.length, self.loop, self.body = name, float(length), loop, body
        self.lock, self.end, self.base = lock, end, base
        # ground(t) in 0..1: how much the `lock` bones are held on the ground (1) versus the body floating at bake's air
        # height (0). None: always on the ground when lock is set. Flyers blend it in take-off and landing.
        self.ground = ground
        self.springs = springs              # a Springs set for this act (else bake's)
        self.start = start                  # the base whose settled spring state it starts from, if not `base` (take-off: ground)


def lowest(geo, pose, bones):
    pc = K.posed_cubes(geo, to_kit(pose))
    return min(c[:, 1].min() for b, _k, c in pc if bones is None or b in bones)


def foot_lock(geo, pose, bones, root="body", low=None):
    """Moves `root` up or down so the lowest point of `bones` (None: of everything) is at y = 0, or by -low if given."""
    if low is None:
        low = lowest(geo, pose, bones)
    v = list(pose.get(root, Z9))
    v[4] -= low
    p = dict(pose)
    p[root] = tuple(v)
    return p


def to_kit(p):
    out = {}
    for b, v in resolve(p).items():
        e = {"rot": tuple(v[:3]), "pos": tuple(v[3:6])}
        if any(abs(x) > 1e-6 for x in v[6:9]):
            e["scl"] = tuple(1.0 + x for x in v[6:9])
        out[b] = e
    return out


def bake(acts, geo, springs, bases, chained=False, lock_root="body", air_low=0.0):
    """Acts -> encounter_kit Clips. bases: {base name: (start locals per chain, settled state)} from base_state(); an act's
    `base` names the loop it starts from and returns to. chained: the acts play one after another (windup -> release, takeoff
    -> its rise), so the spring state carries over."""
    clips, carry = [], None
    for a in acts:
        a = resolved(a)
        sp = a.springs or springs
        b0 = bases.get(a.base) if a.base else None
        bs = bases.get(a.start) if a.start else b0
        start = carry if (chained and carry is not None) else (bs[1] if bs else None)
        samples, end = sp.simulate(a.body, a.length, start, a.loop)
        carry = end
        n = len(samples) - 1

        def raw(t, a=a, samples=samples, n=n, b0=b0, sp=sp):
            p = a.body(t)
            k = min(int(round(t / a.length * n)), n)
            locs = samples[k]
            if a.end == "base" and b0 is not None and not a.loop:
                x = K.ss(a.length - 0.3, a.length, t)
                locs = [lo + (bl - lo) * x for lo, bl in zip(locs, b0[0])]
            return sp.apply(p, locs)
        def pose(t, a=a, raw=raw):
            p = raw(t)
            if a.lock:
                w = 1.0 if a.ground is None else a.ground(t)
                low = air_low
                if w > 0:
                    low = w * lowest(geo, p, None if a.lock == "all" else a.lock) + (1 - w) * air_low
                p = foot_lock(geo, p, None, lock_root, low)
                if w >= 0.5:
                    for fl in FLOORS:
                        p = fl(geo, p)
            return to_kit(p)
        clips.append(K.Clip(a.name, a.length, a.loop, pose))
    return clips


def resolved(a):
    """The act with its pseudo-bones resolved before springs and foot lock see the pose."""
    body = a.body
    return Act(a.name, a.length, a.loop, lambda t: resolve(body(t)), a.lock, a.end, a.base, a.ground, a.springs, a.start)


def base_state(springs, body, length):
    """The settled spring state at the start of a base loop and its local rotations there: one-shots start from it and end in it."""
    body = (lambda f: lambda t: resolve(f(t)))(body)
    samples, _ = springs.simulate(body, length, None, True)
    pre, st = springs.simulate(body, length * 3, None, False)   # settled state after three cycles ~ the loop's start
    return samples[0], st
