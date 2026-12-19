"""Vaelith's clips (D92): key poses and every clip the fight plays. Poses are motion_kit 9-tuples in the file convention; signs in
winged_template.py ("poses"): body / neck / head (pointing -z): +x pitches down; tail (+z): +x lifts; hanging legs: -x swings
forward; jaw +x opens; wings: +z lifts, +y sweeps back, +x pitches the leading edge down.

Overlap comes from the springs (neck > head > jaw, the tail, the wing tip and fingers, the dangling legs in the air); feet are locked
on the ground clips; the flap cycles put the power in a fast downstroke and fold the wing on the slower way up.
Names: a clip X made for the air is X_air (X_air_windup for a pair), which the fight plays instead of X while Vaelith flies (D95).
"""
import math

import encounter_kit as K
import motion_kit as MK
import winged_template as W
from motion_kit import Act, P, addp, env, layered, mixp, track

wave = K.wave
ss = K.ss

NECK = ("neck", "neck_2", "neck_3", "head", "jaw")
TAIL = ("tail", "tail_2", "tail_3", "tail_4", "tail_5", "tail_6")
FEET = ("right_foot", "left_foot")
WING_BONES = ("right_wing", "right_wing_fore", "right_wing_tip")


# ================================================================ pose parts
def legs(thigh, knee, ankle, spread=0.0, rt=None):
    """Both legs alike (rt: a different (thigh, knee, ankle) for the right leg)."""
    r = rt or (thigh, knee, ankle)
    p = P({"right_leg": (r[0], 0, -spread), "right_shin": (r[1], 0, 0), "right_foot": (r[2], 0, 0)})
    l = P({"left_leg": (thigh, 0, spread), "left_shin": (knee, 0, 0), "left_foot": (ankle, 0, 0)})
    return Part(addp(p, l))


def neck_s(base, mid, top, head, jaw=0.0, turn=0.0):
    """The neck as an S: base lifts (negative x), the top curls forward, the head levels out; turn looks to its right (+)."""
    return Part(P({"neck": (base, turn * 0.3, 0), "neck_2": (mid, turn * 0.3, 0), "neck_3": (top, turn * 0.25, 0),
                   "head": (head, turn * 0.15, 0), "jaw": (jaw, 0, 0)}))


def tail_curve(lift=0.0, curl=0.0, swing=0.0, ph=0.0, whip=0.0):
    """lift: the whole tail up (+); curl: the tip rises more; swing: to its left (+), growing down the chain, with a travelling
    phase ph (a wave runs down the tail); whip: an extra bend at the tip in the swing direction."""
    out = {}
    for i, b in enumerate(TAIL):
        k = i / (len(TAIL) - 1)
        out[b] = (lift * (1 - k) * 0.6 + curl * k, swing * (0.35 + 0.65 * k) * math.cos(ph - 0.7 * i) + whip * k * k, 0)
    return Part(P(out))


def body(pitch=0.0, turn=0.0, roll=0.0, up=0.0, chest=0.0, chest_turn=0.0, chest_roll=0.0, fwd=0.0):
    return Part(P({"body": (pitch, turn, roll, 0, up, fwd), "chest": (chest, chest_turn, chest_roll)}))


def core(swell):
    return P({"core": (0, 0, 0, 0, 0, -0.6 * swell, swell, swell, swell * 0.5)})


class WingPose(dict):
    """A whole wing pose: in S() it replaces the wings of what came before instead of adding to them."""


class Part(dict):
    """A whole body part (body+chest, neck chain, tail chain, legs): ON(base, ...) replaces the base's bones with it."""


def wings(**kw):
    return WingPose(W.wings(**kw))


def ON(base, *parts):
    """A pose built on a base pose (STAND, HOVER_BODY) from absolute parts: each Part / WingPose replaces the base's bones;
    plain P() dicts add on top (small deltas)."""
    p = dict(base)
    for x in parts:
        if isinstance(x, (Part, WingPose)):
            p = {k: v for k, v in p.items() if k not in x}
            p.update(x)
        else:
            p = addp(p, x)
    return p


def S(*parts):
    p = {}
    for x in parts:
        if isinstance(x, WingPose):
            p = {k: v for k, v in p.items() if k not in x}
            p.update(x)
        else:
            p = addp(p, x)
    return p


# ================================================================ base poses
STAND = S(body(-10, chest=-6), neck_s(-38, -12, 22, 34), tail_curve(lift=6, curl=9), legs(-32, 62, -30), wings(spread=0.0))
HOVER_BODY = S(body(-22, chest=-6), neck_s(-30, -8, 16, 36), tail_curve(lift=-20, curl=12), legs(-14, 46, 38))
FLY_BODY = S(body(-6, chest=-2), neck_s(-12, -4, 6, 14), tail_curve(lift=-4, curl=3), legs(58, 34, 46))


def flap(u, amp=1.0, top=58.0, bottom=-34.0, sweep=0.0, down_frac=0.42, fold=1.0, spread=1.0):
    """One wingbeat at phase u (0 = wings at the top, about to drive down). The downstroke is fast and open (power); the upstroke
    is slower, with the elbow and wrist flexed and the fingers half closed, so the wing slips up through the air."""
    u = u % 1.0
    mid = (top + bottom) / 2
    half = (top - bottom) / 2 * amp
    if u < down_frac:
        x = u / down_frac
        lift = mid + half * math.cos(math.pi * x)
        f = 0.0
        pitch = 10 * math.sin(math.pi * x)
        sw = sweep - 8 * math.sin(math.pi * x)
    else:
        x = (u - down_frac) / (1 - down_frac)
        lift = mid - half * math.cos(math.pi * x)
        f = math.sin(math.pi * x) * fold
        pitch = -14 * math.sin(math.pi * x)
        sw = sweep + 12 * math.sin(math.pi * x)
    p = wings(spread=spread, lift=lift, sweep=sw, pitch=pitch, elbow=-38 * f, wrist=-34 * f, fan=1.0 - 0.55 * f)
    return p


def bob(u, amp=1.0, down_frac=0.42):
    """The body rises on the downstroke and sinks on the upstroke, a beat behind the wings; the chest pitches with it."""
    s = math.sin(2 * math.pi * (u - 0.18))
    # C161: +-6 units (0.75 blocks peak to peak; was +-3.2) so the lift of every downstroke reads from fight distance
    return P({"body": (3.0 * amp * s, 0, 0, 0, 6.0 * amp * s, 0), "chest": (-3.0 * amp * s, 0, 0)})


# ================================================================ springs
def chains(air=False):
    c = [MK.Chain(NECK, ["body", "chest"], [(4.2, 0.55), (3.4, 0.5), (2.8, 0.45), (2.4, 0.42), (3.2, 0.32)], gain=(1, 1, 0.4)),
         MK.Chain(TAIL, ["body"], [(3.6, 0.5), (3.0, 0.45), (2.5, 0.42), (2.1, 0.4), (1.8, 0.36), (1.6, 0.32)], gain=(1, 1, 0.3))]
    for s in ("right", "left"):
        c.append(MK.Chain((s + "_wing_fore", s + "_wing_tip"), [s + "_wing"], [(5.0, 0.5), (3.8, 0.42)], gain=(0, 0.15, 1)))
        for k in range(1, 5):
            c.append(MK.Chain((s + "_finger_%d" % k,), [s + "_wing", s + "_wing_fore", s + "_wing_tip"], [(4.5 - 0.4 * k, 0.38)],
                              gain=(0, 0.1, 1)))
        if air:
            c.append(MK.Chain((s + "_leg", s + "_shin", s + "_foot"), ["body"], [(3.0, 0.45), (2.6, 0.4), (2.4, 0.38)], gain=(1, 0.2, 0.2)))
    return MK.Springs(c)


GROUND, AIR = chains(False), chains(True)
AIR_LIFT = 0.0                # model units the air pose floats above the entity's feet position (the entity itself flies)
AIRW = lambda t: 0.0          # air clips: the body floats at the hover height (bake's air_low)


# ================================================================ loops
def idle_body(L=8.0):
    """At rest but alive (C161, the coordinator's notes): two deep breaths a loop that lift the chest and the neck, a slow head scan
    to her left and right with holds, one wing resettle (the right wing lifts, the fingers spread, then it folds back down and
    settles), and two flicks of the tail tip."""
    def f(t):
        br = wave(t, L / 2, -0.25)                           # breath: -1 out, +1 in
        inhale = 0.5 + 0.5 * br
        scan = 24 * (ss(0.6, 2.0, t) - ss(3.0, 4.6, t) * 2 + ss(5.4, 6.8, t))   # look right, hold, left, hold, back
        settle = env(4.4, 4.9, 5.3, 6.2)(t)                 # the right wing lifts and refolds
        jolt = math.sin(math.pi * ss(4.4, 5.3, t)) * (1 - ss(5.3, 6.4, t))
        flick = math.sin(2 * math.pi * ss(1.4, 1.8, t)) + math.sin(2 * math.pi * ss(6.6, 7.0, t))
        return S(STAND,
                 P({"chest": (-4.0 * br, 0, 0), "body": (1.2 * br, 0, 0.8 * wave(t, L, 0.25), 0, 1.0 * inhale, 0)}),
                 neck_s(-5.0 * br, 2.0 * br, 0.5 * br, 3.0 * br - 2.5 * abs(scan) / 24, 0.0, turn=scan),
                 tail_curve(swing=4, ph=2 * math.pi * t / L * 2, curl=2 * wave(t, L / 2)),
                 P({"tail_5": (0, 10 * flick, 0), "tail_6": (4 * abs(flick), 22 * flick, 0)}),
                 core(0.06 + 0.12 * inhale),
                 P({"right_wing": (0, -4 * jolt, 2.0 * br + 16 * settle), "left_wing": (0, 0, -2.0 * br),
                    "right_wing_fore": (0, 10 * settle, 0), "right_wing_tip": (0, -18 * settle, 0),
                    "jaw": (3.0 * max(0.0, wave(t, L, 0.55)), 0, 0)}))
    return f


def walk_body(L=1.1):
    """A heavy, long stride (C161: was +-24 degrees over 1.4 s, 0.6 blocks/s, and read as shuffling from fight distance): the legs
    swing +-40 with a high knee lift, the body rolls and turns over the planted leg and dips when the weight lands, the neck counters
    the turn and bobs, the folded wings shift with the roll, the tail swings against the hips."""
    def f(t):
        s = wave(t, L)                                       # +1: right leg forward
        c = wave(t, L, 0.25)
        lift_r = max(0.0, c)                                 # the swinging leg folds as it comes through
        lift_l = max(0.0, -c)
        plant = max(0.0, -wave(t, L / 2, 0.08))             # the weight lands twice a cycle
        return S(STAND,
                 P({"body": (2.5 * plant, 8 * s, -5 * s, 0, -2.2 * plant, 0), "chest": (-2.5 * plant, -6 * s, 3 * s)}),
                 legs(-34 + 40 * s, 60 + 52 * lift_l, -26 - 22 * lift_l, rt=(-34 - 40 * s, 60 + 52 * lift_r, -26 - 22 * lift_r)),
                 neck_s(4 * plant, -2.5 * plant, 0, 4 * plant, turn=-8 * s),
                 tail_curve(swing=-13, ph=2 * math.pi * t / L, lift=3 * plant),
                 P({"right_wing": (0, 2 * s, 4 * plant + 4 * s), "left_wing": (0, -2 * s, -4 * plant + 4 * s)}))
    return f


def hover_body(L=1.2):
    def f(t):
        u = t / L
        return S(HOVER_BODY, flap(u), bob(u), tail_curve(swing=4, ph=2 * math.pi * u, curl=3 * math.sin(2 * math.pi * (u - 0.3))),
                 neck_s(0, 0, 0, 0, turn=6 * wave(t, L * 2 if False else L, 0.1)), core(0.08))
    return f


def fly_body(L=2.4):
    """One deep flap, a glide on raised wings, then the wings rise again for the next beat (the loop closes at the top)."""
    def wingf(t):
        if t <= 1.0:
            return flap(t / 1.0, top=58, bottom=-40, down_frac=0.42)
        if t <= 1.9:
            x = ss(1.0, 1.3, t)
            g = wings(spread=1.0, lift=8 + 2 * math.sin(t * 9), sweep=6)
            return mixp(flap(1.0 - 1e-6), g, x) if x < 1 else g
        x = ss(1.9, 2.4, t)
        return mixp(wings(spread=1.0, lift=8, sweep=6), flap(0.0), x)

    def f(t):
        glide = env(1.05, 1.35, 1.85, 2.2)(t)
        return S(FLY_BODY, wingf(t), bob(min(t, 1.0) / 1.0, amp=1.0 - glide),
                 P({"body": (0, 0, 4 * glide * math.sin(2 * math.pi * t / L))}),
                 tail_curve(swing=6, ph=2 * math.pi * t / L), neck_s(0, 0, 0, 0, turn=-4 * wave(t, L)))
    return f


# ================================================================ helpers for one-shots
def T(*keys):
    return track(list(keys))


def air(body_keys, wing_fn, extra=()):
    """An air clip: a keyed body track plus a wing function (flaps or keyed wings) and extra layers."""
    bt = T(*body_keys)
    return layered(lambda t: addp(bt(t), wing_fn(t)), *extra)


def flaps_from(t0, u0, period):
    """Wingbeats starting at time t0 at phase u0."""
    return lambda t: flap(u0 + (t - t0) / period)


def hover_wings_at(u):
    return flap(u)


# ================================================================ transitions
def takeoff():
    L, launch = 2.0, 0.65
    rise = S(STAND, neck_s(-8, -2, 0, -6), body(0, chest=-3))
    crouch = S(body(-16, chest=-4, up=-2), neck_s(-20, 10, 30, 20), tail_curve(lift=10, curl=6), legs(-56, 108, -46),
               wings(spread=1.0, lift=60, sweep=25, fan=0.6))
    spring_ = S(body(-28, chest=-6), neck_s(-35, -10, 15, 30), tail_curve(lift=-28, curl=14), legs(-8, 22, 24),
                wings(spread=1.0, lift=66, sweep=14))
    bottom = S(body(-24, chest=-6), neck_s(-30, -6, 16, 34), tail_curve(lift=-24, curl=12), legs(-10, 40, 30), flap(0.42, bottom=-16))
    keyed = T((0, STAND, "io"), (0.15, rise, "io"), (0.55, crouch, "out"), (launch, spring_, "in"), (0.95, bottom, "in"))
    # near the ground the first beats are shallow (a full downstroke would strike it), deepening to the hover's as it climbs
    after = layered(lambda t: S(HOVER_BODY, flap(0.42 + (t - 0.95) / 0.665, bottom=-16 - 18 * ss(1.0, 1.9, t))),
                    lambda t: bob(0.42 + (t - 0.95) / 0.665))

    def f(t):
        if t <= 0.95:
            return keyed(t)
        x = ss(0.95, 1.35, t)
        return mixp(addp(bottom, P({})), after(t), x) if x < 1 else after(t)
    return Act("takeoff", L, False, f, lock=FEET, ground=lambda t: 1 - ss(launch, launch + 0.5, t), base="air", springs=AIR, end="base",
               start="ground")


def land():
    L, impact = 1.6, 0.55
    flare = S(body(-30, chest=-6), neck_s(-14, -16, 10, 40), legs(-35, 20, -25), tail_curve(lift=-30, curl=15),
              wings(spread=1.0, lift=40, sweep=-22, pitch=-25))
    brake = S(body(-34, chest=-8), neck_s(-14, -14, 12, 40), legs(-34, 26, -24), tail_curve(lift=-30, curl=15),
              wings(spread=1.0, lift=2, sweep=-10, pitch=-10))
    touch = S(body(-26, chest=-6), neck_s(-20, -8, 14, 36), legs(-30, 45, -30), tail_curve(lift=6, curl=10),
              wings(spread=1.0, lift=-4, sweep=4, pitch=0))
    squash = S(body(-10, chest=6, up=-1.5), neck_s(-18, 10, 26, 30), legs(-58, 116, -50), tail_curve(lift=8, curl=4),
               wings(spread=1.0, lift=-10, sweep=14))
    absorb = S(body(-12, chest=0), neck_s(-26, -2, 22, 34), legs(-48, 96, -42), tail_curve(lift=8, curl=8),
               wings(spread=0.6, lift=-8, sweep=24))
    f = T((0, S(HOVER_BODY, flap(0.0)), "io"), (0.3, flare, "out"), (0.48, brake, "in"), (impact, touch, "in"),
          (0.68, squash, "snap"), (0.88, absorb, "out"), (1.6, STAND, "io"))
    return Act("land", L, False, f, lock=FEET, ground=lambda t: ss(0.1, impact, t), base="ground", springs=GROUND,
               start="air")


# ================================================================ hit and death
def hits():
    flinch = ON(STAND, body(-8, chest=-6), neck_s(-14, -6, -4, -16), legs(-6, 10, 6), wings(spread=0.0, lift=6), tail_curve(lift=6))
    flinch = S(flinch, P({"right_wing_tip": (0, -20, 0), "left_wing_tip": (0, 20, 0), "jaw": (14, 0, 0)}))
    g = T((0, STAND, "io"), (0.08, flinch, "snap"), (0.5, STAND, "io"))
    # in the air (C161: the wings used to throw a full extra downbeat, too big for a flinch): the body and neck recoil, the head
    # tosses back, the legs kick, while the hover's beat carries on at a damped amplitude and the wings check (lift a little, tips back)
    recoil = ON(HOVER_BODY, body(-30, up=2, fwd=2), neck_s(-20, -10, -10, -24, jaw=16), tail_curve(lift=4, curl=18), legs(4, 60, 50))
    damp = env(0.0, 0.06, 0.18, 0.45)
    ga = air([(0, HOVER_BODY, "io"), (0.07, recoil, "snap"), (0.5, HOVER_BODY, "io")],
             lambda t: addp(flap(t / 1.2, amp=1.0 - 0.45 * damp(t)),
                            P({"right_wing": (0, 8 * damp(t), 6 * damp(t)), "left_wing": (0, -8 * damp(t), -6 * damp(t)),
                               "right_wing_tip": (0, 16 * damp(t), 0), "left_wing_tip": (0, -16 * damp(t), 0)})))
    return [Act("hit", 0.5, False, g, lock=FEET, base="ground", springs=GROUND),
            Act("hit_air", 0.5, False, ga, base="air", springs=AIR, lock=FEET, ground=AIRW)]


# On its side (roll ~70, left side down): the lower wing lies nearly flat on the ground, the upper one drapes over the body. A
# mirrored pose stood one wing 11 blocks up and drove the other 7 blocks into the ground (seen in the first in-game reel, C157).
LYING_WINGS = WingPose(W.wings(left=dict(spread=0.85, lift=84, sweep=30), right=dict(spread=0.8, lift=-95, sweep=30)))


def death():
    recoil = ON(STAND, body(-16, chest=-8), neck_s(-30, -18, -10, -20, jaw=30), wings(spread=0.35, lift=10), tail_curve(lift=8))
    stagger = S(body(2, turn=8, roll=6, chest=4), neck_s(-10, 10, 20, 30, jaw=10, turn=-15), legs(-40, 90, -40, rt=(-20, 60, -30)),
                wings(spread=0.25, lift=-10), tail_curve(lift=-10, swing=10))
    buckle = S(body(8, turn=10, roll=14, up=-6, chest=8), neck_s(10, 20, 20, 30, jaw=8, turn=-20), legs(-70, 135, -60),
               wings(spread=0.45, lift=-25), tail_curve(lift=-12, swing=14))
    side = S(body(6, turn=12, roll=72, up=-10, chest=6), neck_s(30, 15, 10, 25, jaw=20, turn=-30), legs(-50, 110, -40, rt=(-80, 130, -50)),
             LYING_WINGS, tail_curve(lift=-6, swing=20, whip=10))
    still = S(side, neck_s(4, 2, 0, 4, jaw=-12), core(-0.6))
    f = T((0, STAND, "io"), (0.2, recoil, "snap"), (0.8, stagger, "io"), (1.3, buckle, "in"), (1.85, side, "in"),
          (2.3, S(side, neck_s(-6, 0, 0, -8, jaw=6)), "io"), (3.0, still, "io"))
    return Act("death", 3.0, "hold_on_last_frame", f, lock="all", base="ground", springs=GROUND, end="keep")


def death_air():
    struck = ON(HOVER_BODY, body(-30, chest=-8), neck_s(-40, -20, -12, -24, jaw=34), wings(spread=1.0, lift=60, sweep=-10), tail_curve(lift=12))
    fall = S(body(30, turn=10, roll=40, chest=4), neck_s(-30, -20, -10, -10, jaw=20, turn=-20), legs(-10, 30, 40),
             wings(spread=0.55, lift=70, sweep=40, fan=0.5), tail_curve(lift=30, curl=10, swing=12))
    fall2 = S(fall, body(10, roll=20), wings(spread=0.0, lift=10, sweep=-10))
    crash = S(body(10, turn=12, roll=70, up=-10, chest=8), neck_s(40, 20, 20, 30, jaw=10, turn=-30), legs(-60, 120, -45),
              LYING_WINGS, tail_curve(lift=-12, swing=24, whip=12))
    lie = S(crash, neck_s(-10, -6, -4, -6, jaw=-6), core(-0.6), body(0, up=1.5))
    f = T((0, HOVER_BODY, "io"), (0.15, struck, "snap"), (0.75, fall, "in"), (1.25, fall2, "io"), (1.4, crash, "in"),
          (1.62, S(crash, body(-4, up=2)), "out"), (1.9, crash, "io"), (3.2, lie, "io"))
    wingdrop = lambda t: flap(t / 0.4) if t < 0.15 else {}
    return Act("death_air", 3.2, "hold_on_last_frame", f, lock="all", ground=lambda t: ss(0.9, 1.4, t), base="air", springs=AIR, end="keep")


# ================================================================ phase entries
def phase_entries():
    crouch = ON(STAND, body(2, chest=6), neck_s(-12, 12, 22, 16), legs(-46, 92, -40), wings(spread=0.2, lift=-6))
    rear = S(body(-34, chest=-12), neck_s(-62, -24, -8, -18, jaw=44), legs(-16, 40, -18), wings(spread=0.9, lift=45, sweep=5),
             tail_curve(lift=16, curl=10))
    shake = MK.tremble(1.8, ("head", "neck_3", "chest"), 29, env(0.9, 1.1, 1.8, 2.0))
    ground = layered(T((0, STAND, "io"), (0.7, crouch, "io"), (1.05, rear, "out"), (1.9, S(rear, neck_s(-4, 0, 0, -4)), "io"),
                       (2.4, STAND, "io")), shake)
    hover_rear = ON(HOVER_BODY, body(-26, chest=-10), neck_s(-58, -24, -8, -20, jaw=44), tail_curve(lift=-30, curl=20))
    airc = air([(0, HOVER_BODY, "io"), (0.6, ON(HOVER_BODY, neck_s(-6, 16, 26, 16), body(-10)), "io"), (1.0, hover_rear, "out"),
                (1.9, hover_rear, "io"), (2.4, HOVER_BODY, "io")],
               lambda t: flap(t / 0.6) if t < 0.9 else mixp(wings(spread=1.0, lift=45, sweep=-6), flap(2.4 / 0.6), ss(1.9, 2.4, t)) if t > 1.9
               else wings(spread=1.0, lift=45 + 3 * math.sin(t * 20), sweep=-6), (shake,))
    flare = lambda t: core(1.0 * env(0.95, 1.15, 1.9, 2.5)(t))
    storm_shake = MK.tremble(2.6, ("head", "neck_3", "neck_2", "chest", "right_wing", "left_wing"), 33, env(0.95, 1.15, 2.1, 2.4))
    ground_s = layered(T((0, STAND, "io"), (0.8, crouch, "io"), (1.15, S(rear, wings(spread=1.0, lift=60)), "out"),
                         (2.2, S(rear, wings(spread=1.0, lift=60), neck_s(-4, 0, 0, -4)), "io"), (2.8, STAND, "io")), storm_shake, flare)
    air_s = air([(0, HOVER_BODY, "io"), (0.7, ON(HOVER_BODY, neck_s(-6, 16, 26, 16), body(-10)), "io"), (1.1, hover_rear, "out"),
                 (2.2, hover_rear, "io"), (2.8, HOVER_BODY, "io")],
                lambda t: flap(t / 0.7) if t < 1.0 else mixp(wings(spread=1.0, lift=55, sweep=-10), flap(2.8 / 0.7), ss(2.2, 2.8, t)) if t > 2.2
                else wings(spread=1.0, lift=55 + 3 * math.sin(t * 22), sweep=-10), (storm_shake, flare))
    return [Act("phase_enter", 2.4, False, ground, lock=FEET, base="ground", springs=GROUND),
            Act("phase_enter_air", 2.4, False, airc, base="air", springs=AIR, lock=FEET, ground=AIRW),
            Act("phase_enter_storm", 2.8, False, ground_s, lock=FEET, base="ground", springs=GROUND),
            Act("phase_enter_storm_air", 2.8, False, air_s, base="air", springs=AIR, lock=FEET, ground=AIRW)]


# ================================================================ abilities (windup, release) pairs
def pair(name, wl, rl, wf, rf, base, springs, lock=FEET, ground=None, rbase=None):
    return [Act(name + "_windup", wl, False, wf, lock=lock, ground=ground, base=base, springs=springs, end="keep"),
            Act(name + "_release", rl, False, rf, lock=lock, ground=ground, base=rbase or base, springs=springs)]


def breath():
    """Lightning breath (air): inhale (the neck draws back and up, the chest and core swell, the jaw parts and crackles), then the
    head drives forward and down at the target, jaw wide, and holds the stream while the wings keep it aloft."""
    inhale = ON(HOVER_BODY, body(-30, chest=-10), neck_s(-48, -22, 10, 18, jaw=8), tail_curve(lift=-26, curl=16), core(0.35))
    full = ON(HOVER_BODY, body(-26, chest=-10), neck_s(-56, -28, 14, 8, jaw=16), tail_curve(lift=-28, curl=18), core(0.5))
    thrust = ON(HOVER_BODY, body(-12, chest=2), neck_s(-6, 6, 12, 30, jaw=42), tail_curve(lift=-14, curl=8), core(0.2))
    crackle = MK.tremble(1.4, ("head", "jaw", "neck_3"), 41, lambda t: ss(0.8, 1.5, t))
    w = air([(0, HOVER_BODY, "io"), (0.55, inhale, "io"), (1.35, full, "out"), (1.5, full, "io")], lambda t: flap(t / 0.75), (crackle,))
    stream = MK.tremble(2.2, ("head", "jaw", "neck_3", "neck_2"), 47, env(0.08, 0.15, 0.95, 1.1))
    r = air([(0, full, "io"), (0.12, thrust, "snap"), (0.95, S(thrust, neck_s(-4, 0, 0, 4)), "io"), (1.4, HOVER_BODY, "io")],
            lambda t: flap(2.0 + t / 0.7), (stream,))
    return pair("breath", 1.5, 1.4, w, r, "air", AIR, ground=AIRW)


def dive(name="dive", wl=1.25):
    """The dive (air): it rears back, wings high, eyes on the spot (the telegraph), tucks and drops along the line (0.4 s of
    travel), then flares out of it: wings snap open, talons swing forward, the neck whips, two beats back to the hover."""
    rear = ON(HOVER_BODY, body(-20, chest=-6), neck_s(-34, -16, 6, 32), legs(30, 40, 40), tail_curve(lift=-8, curl=12),
             wings(spread=1.0, lift=76, sweep=-14))
    tuck0 = ON(HOVER_BODY, body(-8, chest=0), neck_s(-20, -6, 4, 24), legs(50, 34, 46), tail_curve(lift=-6),
              wings(spread=0.6, lift=34, sweep=42, fan=0.5))
    w = T((0, S(HOVER_BODY, flap(0.0)), "io"), (0.65, rear, "out"), (1.0, S(rear, wings(spread=1.0, lift=80, sweep=-10)), "io"), (wl, tuck0, "in"))
    tuck = ON(HOVER_BODY, body(52, chest=4), neck_s(6, 2, 0, -6), legs(64, 30, 50), tail_curve(lift=24),
             wings(spread=0.32, lift=14, sweep=56, fan=0.25))
    flare = ON(HOVER_BODY, body(-30, chest=-8), neck_s(-26, -16, 6, 40), legs(-46, 34, -24), tail_curve(lift=-34, curl=16),
              wings(spread=1.0, lift=30, sweep=-16, pitch=-22))
    keyed = T((0, tuck0, "io"), (0.12, tuck, "in"), (0.4, S(tuck, body(4)), "io"), (0.55, flare, "snap"),
              (0.8, ON(HOVER_BODY, legs(-20, 40, 10), flap(0.42)), "in"))
    after = lambda t: S(HOVER_BODY, flap(0.42 + (t - 0.8) / 0.67), bob(0.42 + (t - 0.8) / 0.67))

    def r(t):
        return keyed(t) if t <= 0.8 else after(t)
    return pair(name, wl, 1.6, w, r, "air", AIR, lock=FEET, ground=AIRW)


def crash():
    """The crash (air to ground): the dive's rear and tuck, then it drives into the ground at the target (0.4 s): a heavy
    compress (knees, spine, neck whipping down), wings slam flat on the ground, then it rises and roars on the ground."""
    acts = dive("crash", 1.5)
    tuck = ON(HOVER_BODY, body(52, chest=4), neck_s(6, 2, 0, -6), legs(64, 30, 50), tail_curve(lift=24),
             wings(spread=0.32, lift=14, sweep=56, fan=0.25))
    reach = S(body(-6, chest=2), neck_s(-14, 0, 10, 20), legs(-30, 45, -30), tail_curve(lift=-6),
              wings(spread=1.0, lift=26, sweep=-12, pitch=-10))
    slam = S(body(12, chest=10, up=-2), neck_s(4, 10, 14, 10, jaw=12), legs(-62, 120, -54), tail_curve(lift=-16, curl=-4),
             wings(spread=1.0, lift=-13, sweep=6, pitch=8))
    roar = S(body(-22, chest=-10), neck_s(-58, -22, -6, -16, jaw=40), legs(-36, 70, -32), tail_curve(lift=12, curl=10),
             wings(spread=0.6, lift=30, sweep=12))
    r = layered(T((0, acts[0].body(1.5), "io"), (0.3, tuck, "in"), (0.38, reach, "in"), (0.48, slam, "snap"),
                  (0.8, S(slam, body(-2), neck_s(-6, -4, 0, 0)), "out"), (1.25, roar, "out"), (1.65, S(roar, neck_s(-4, 0, 0, -2)), "io"),
                  (2.2, STAND, "io")),
                MK.tremble(1.6, ("head", "jaw", "neck_3"), 31, env(1.25, 1.35, 1.6, 1.75)))
    acts[0].springs = GROUND           # one spring set for the pair (the state carries from windup to release); no leg chains:
    return [acts[0], Act("crash_release", 2.2, False, r, lock=FEET, ground=lambda t: ss(0.3, 0.4, t), base="ground", springs=GROUND)]


def gusts():
    """Wing gust: ground (it rears onto its hind legs, opens the wings high, one huge downbeat) and air (the same beat from the
    hover, with the body thrown up by it)."""
    raise_ = ON(STAND, body(-30, chest=-8), neck_s(-40, -10, 20, 24), legs(-40, 80, -36), tail_curve(lift=14, curl=8),
               wings(spread=1.0, lift=72, sweep=-4))
    beat = ON(STAND, body(-14, chest=4, up=1), neck_s(-20, 6, 24, 28), legs(-26, 50, -20), tail_curve(lift=8, curl=4),
             wings(spread=1.0, lift=-10, sweep=-6, pitch=22, fan=0.85))
    gw = T((0, STAND, "io"), (0.75, raise_, "out"), (1.0, S(raise_, wings(spread=1.0, lift=78, sweep=-8)), "io"))
    gr = T((0, S(raise_, wings(spread=1.0, lift=78, sweep=-8)), "io"), (0.15, beat, "in"), (0.45, S(beat, wings(spread=0.9, lift=-6, sweep=14)), "out"),
           (1.2, STAND, "io"))
    high = ON(HOVER_BODY, body(-24, chest=-6), neck_s(-36, -12, 14, 30), tail_curve(lift=-28, curl=16), wings(spread=1.0, lift=78, sweep=-10))
    low = ON(HOVER_BODY, body(-16, chest=2, up=4), neck_s(-20, 4, 20, 34), tail_curve(lift=-10, curl=6), wings(spread=1.0, lift=-55, sweep=8, pitch=12))
    aw = T((0, S(HOVER_BODY, flap(0.0)), "io"), (0.75, high, "out"), (1.0, high, "io"))
    ar_k = T((0, high, "io"), (0.15, low, "in"), (0.42, S(low, body(0, up=-1)), "out"))
    ar = lambda t: ar_k(t) if t <= 0.42 else mixp(ar_k(0.42), S(HOVER_BODY, flap(0.42 + (t - 0.42) / 0.78), bob(0.42 + (t - 0.42) / 0.78)), ss(0.42, 0.7, t))
    return pair("gust", 1.0, 1.2, gw, gr, "ground", GROUND) + pair("gust_air", 1.0, 1.2, aw, ar, "air", AIR, ground=AIRW)


def tail_strike():
    """Tail strike (ground): it turns its head over its shoulder at the target behind it, coils its tail to one side (weight on
    the other leg), then the hips snap round and the tail whips across the back arc, the tip arriving last; it settles."""
    coil = ON(STAND, body(-8, turn=-22, roll=-4, chest_turn=-8), neck_s(-30, -10, 20, 30, turn=34), legs(-38, 72, -34, rt=(-26, 54, -26)),
             tail_curve(lift=4, swing=-30, whip=-14), wings(spread=0.15, lift=8))
    whip = ON(STAND, body(-6, turn=26, roll=5, chest_turn=12), neck_s(-30, -10, 20, 30, turn=-20), legs(-26, 54, -26, rt=(-38, 72, -34)),
             tail_curve(lift=8, swing=42, whip=22), wings(spread=0.2, lift=10))
    w = T((0, STAND, "io"), (0.6, coil, "out"), (0.8, coil, "io"))
    r = T((0, coil, "io"), (0.16, whip, "in"), (0.45, S(whip, body(0, turn=-4), tail_curve(swing=-8)), "out"), (1.0, STAND, "io"))
    return pair("tail", 0.8, 1.0, w, r, "ground", GROUND)


def bite():
    """Bite (ground): the neck coils back and up, the jaw parts; then the head strikes forward and down and the jaw snaps shut."""
    coil = ON(STAND, body(-16, chest=-6), neck_s(-52, -26, 4, 32, jaw=12), legs(-40, 80, -36), tail_curve(lift=6, curl=10))
    strike = ON(STAND, body(2, chest=6), neck_s(6, 12, 8, 14, jaw=36), legs(-22, 46, -20), tail_curve(lift=2))
    snap = S(strike, neck_s(2, 2, 0, 4, jaw=-34))
    w = T((0, STAND, "io"), (0.45, coil, "out"), (0.6, coil, "io"))
    r = T((0, coil, "io"), (0.12, strike, "in"), (0.18, snap, "snap"), (0.4, S(snap, neck_s(-6, 0, 0, 0)), "io"), (0.8, STAND, "io"))
    return pair("bite", 0.6, 0.8, w, r, "ground", GROUND)


def shake():
    """Shake off (ground): it braces low with the wings half open, then wrenches its whole body left, right, left; the wings flail
    and the tail whips; climbers who do not brace are thrown."""
    brace = ON(STAND, body(-4, chest=4), neck_s(-20, 10, 20, 20), legs(-46, 96, -40), wings(spread=0.35, lift=6), tail_curve(lift=4))
    tw = lambda d: ON(STAND, body(-6, turn=22 * d, roll=-12 * d, chest_turn=14 * d, chest_roll=-6 * d), neck_s(-26, -4, 18, 26, turn=-26 * d),
                     legs(-38, 76, -34), wings(spread=0.55, lift=20 * d, sweep=-8), tail_curve(lift=6, swing=-26 * d, whip=-10 * d))
    w = layered(T((0, STAND, "io"), (0.6, brace, "io"), (0.8, brace, "io")), MK.tremble(1.0, ("chest", "body", "neck"), 27, env(0.3, 0.5, 0.7, 0.8)))
    r = T((0, brace, "io"), (0.16, tw(-1), "snap"), (0.38, tw(1), "lin"), (0.6, tw(-0.8), "lin"), (0.78, tw(0.3), "out"), (1.1, STAND, "io"))
    return pair("shake", 0.8, 1.1, w, r, "ground", GROUND)


def roars():
    """The storm call (lightning strikes): the head dips and the chest heaves (anticipation), then the head is thrown up to the
    sky, jaw wide, wings opening, the whole body shaking with it. Ground and air versions."""
    dip = ON(STAND, body(-2, chest=4), neck_s(-8, 16, 30, 22), legs(-40, 80, -36), core(0.3))
    up = S(body(-24, chest=-12), neck_s(-62, -26, -10, -16, jaw=46), legs(-24, 50, -22), wings(spread=0.7, lift=36, sweep=10),
           tail_curve(lift=12, curl=10), core(0.8))
    sh = MK.tremble(2.2, ("head", "jaw", "neck_3", "chest"), 35, env(0.15, 0.3, 1.3, 1.6))
    gw = T((0, STAND, "io"), (0.8, dip, "io"), (1.0, dip, "io"))
    gr = layered(T((0, dip, "io"), (0.22, up, "out"), (1.3, S(up, neck_s(-4, 0, 0, -4)), "io"), (1.8, STAND, "io")), sh)
    hdip = ON(HOVER_BODY, body(-12), neck_s(-6, 16, 28, 18), core(0.3))
    hup = ON(HOVER_BODY, body(-26, chest=-10), neck_s(-60, -26, -10, -18, jaw=46), tail_curve(lift=-30, curl=20), core(0.8))
    aw = air([(0, HOVER_BODY, "io"), (0.8, hdip, "io"), (1.0, hdip, "io")], lambda t: flap(t / 0.5))
    ar = air([(0, hdip, "io"), (0.22, hup, "out"), (1.3, hup, "io"), (1.8, HOVER_BODY, "io")],
             lambda t: mixp(flap(2.0), wings(spread=1.0, lift=48 + 4 * math.sin(t * 18), sweep=-8), ss(0.0, 0.25, t)) if t < 1.3
             else mixp(wings(spread=1.0, lift=48, sweep=-8), flap(3.0), ss(1.3, 1.8, t)), (sh,))
    return pair("roar", 1.0, 1.8, gw, gr, "ground", GROUND) + pair("roar_air", 1.0, 1.8, aw, ar, "air", AIR, ground=AIRW)


# ================================================================ everything
def clips(M):
    geo = M.to_geo_bones()
    idle_f, hover_f = idle_body(8.0), hover_body(1.2)
    # settled spring states of the two base loops, for each spring set (a clip starts from and returns to its base's)
    bases = {id(sp): {"ground": MK.base_state(sp, idle_f, 8.0), "air": MK.base_state(sp, hover_f, 1.2)} for sp in (GROUND, AIR)}
    air_low = MK.lowest(geo, hover_f(0.0), FEET) - AIR_LIFT
    bake = lambda acts, sp, chained=False: MK.bake(acts, geo, sp, bases[id(sp)], chained=chained, air_low=air_low)
    out = []
    out += bake([Act("idle", 8.0, True, idle_f, lock=FEET, base="ground")], GROUND)
    out += bake([Act("walk", 1.1, True, walk_body(1.1), lock=FEET, base="ground")], GROUND)
    out += bake([Act("hover", 1.2, True, hover_f, lock=FEET, ground=AIRW, base="air")], AIR)
    out += bake([Act("fly", 2.4, True, fly_body(2.4), lock=FEET, ground=AIRW, base="air")], AIR)
    out += bake([takeoff()], AIR)
    out += bake([land()], GROUND)
    for a in hits() + [death(), death_air()] + phase_entries():
        out += bake([a], a.springs)
    for group in (breath(), dive(), crash(), gusts()[:2], gusts()[2:], tail_strike(), bite(), shake(), roars()[:2], roars()[2:]):
        out += bake(group, group[0].springs, chained=True)
    return out
