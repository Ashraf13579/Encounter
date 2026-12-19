"""Clips of the Ironhide Behemoth (0.6, D82). Every clip is an Act (body pose over time + feet), baked by quad_kit: feet are IK
targets (planted feet stay put), the tail, jaw, ears, tower, hanging chains and banner are spring chains (they lag and settle by
themselves). Windup lengths = the boss JSON telegraphs (ticks / 20); the hit frame of every release is its first 2 to 3 frames,
because the fight deals the damage when the release starts.

Base: idle, walk, run (the template's builders with the Behemoth's numbers), hit, death (front knees buckle, hind legs fold, it
rolls on its side), phase_enter (= phase_enter_rampage: rears and roars), phase_enter_unbound (bucks, crashes down, roars).
Abilities (windup -> release): charge (30 t), stomp (24 t), tail_sweep (24 t), roar (20 t), shake (30 t), gore (14 t).
"""
import math

import encounter_kit as K
import quad_kit as Q
import quadruped_template as T
from quad_kit import V, addp, track, ss, Foot

WIND = {"charge": 1.5, "stomp": 1.2, "tail_sweep": 1.2, "roar": 1.0, "shake": 1.5, "gore": 0.7}


# ================================================================ feet plans: steps inside one-shot clips
def steps(rig, plan, base=None):
    """plan: [(leg, t0, t1, (dx, dz), lift, tilt)] in time order per leg: the foot steps from where it is to home + (dx, dz) between
    t0 and t1 on an arc, and stays there. base: leg -> (dx, dz) where each foot starts (default home)."""
    def feet(t):
        out = {}
        for n in Q.LEGS:
            h = rig.legs[n].home
            cur = (base or {}).get(n, (0.0, 0.0))
            f = h.moved(dx=cur[0], dz=cur[1])
            for leg, t0, t1, (dx, dz), lift, tilt in plan:
                if leg != n or t < t0:
                    continue
                a = h.moved(dx=cur[0], dz=cur[1])
                b = h.moved(dx=dx, dz=dz, tilt=tilt)
                if t >= t1:
                    cur = (dx, dz)
                    f = b
                    continue
                f = Q.step(a, b, (t - t0) / (t1 - t0), lift)
                break
            out[n] = f
        return out
    return feet


def tail(P, x=0.0, y=0.0, z=0.0, t2=(8, 0, 0), t3=(6, 0, 0), t4=(4, 0, 0), t5=(3, 0, 0), t6=(2, 0, 0)):
    """The Behemoth's 6-segment tail pose (the springs add the lag on top)."""
    return {"tail": (P.tail_rest[0] + x, y, z), "tail_2": t2, "tail_3": t3, "tail_4": t4, "tail_5": t5, "tail_6": t6}


# ================================================================ stomp: rear up, crash down
def stomp_acts(rig, P, wind=WIND["stomp"], rel=1.3):
    """Windup: the head and chest dip, the front knees drop (anticipation), then it rears up on its hind legs, front legs tucked and
    pawing, the tower leaning back; it hangs at the top a moment, quivering (the telegraph you can read from far away). Release: it
    crashes down (contact at 0.14 s, frame 3), everything compresses (knees, chest, the head whips down, the jaw slaps), the tower lurches
    forward and the chains swing, then it heaves back up, shakes its head and settles."""
    top = V({"body": (-30, 0, 0, 0, 3, 0), "chest": (-5, 0, 0), "neck": (-8, 0, 0), "head": (-12, 0, 0), "jaw": (14, 0, 0),
             "right_ear": (-15, 0, 20), "left_ear": (-15, 0, -20)})
    wb = track([(0, V({}), "io"),
                (0.3, V({"body": (3, 0, 0, 0, -3.5, 0), "chest": (7, 0, 0, 0, -2.5, 0), "neck": (9, 0, 0), "head": (10, 0, 0), "jaw": (2, 0, 0)}), "io"),
                (0.85, addp(top, V({"body": (-3, 0, 0, 0, 0.5, 0)})), "out"),
                (wind, top, "io")])

    def wbody(t):
        q = 0.8 * ss(0.85, 1.0, t) * math.sin((t - wind) * 40)            # it quivers at the top (0 on the last frame)
        p = addp(wb(t), V({"chest": (q, 0, 0.5 * q), "head": (0, 2 * q, 0)}))
        return addp(p, V(tail(P, x=18 * ss(0.3, 0.9, t), y=6 * math.sin((t - wind) * 6))))

    wfeet = T._rear_feet(rig, wb, 0.38, 0.8, 99, 100, paw=1.0)
    end_feet = wfeet(wind)
    land = {"front_right": -5, "front_left": -4}                            # it lands a little ahead of where it stood
    rb = track([(0, top, "io"),
                (0.14, V({"body": (3, 0, 0, 0, -3, 0), "chest": (8, 0, 0, 0, -3.5, 0), "neck": (10, 0, 0), "head": (16, 0, 0), "jaw": (22, 0, 0),
                         "right_ear": (20, 0, -10), "left_ear": (20, 0, 10)}), "in"),
                (0.28, V({"body": (4, 0, 0, 0, -4.5, 0), "chest": (10, 0, 0, 0, -4.5, 0), "neck": (12, 0, 0), "head": (14, 0, 0), "jaw": (6, 0, 0)}), "out"),
                (0.65, V({"body": (-1.5, 0, 0, 0, 0.5, 0), "chest": (-2, 0, 0), "neck": (-2, 0, 0), "head": (-4, 0, 0)}), "io"),
                (rel, V({}), "io")])

    def rbody(t):
        shake = V({"head": (0, 8 * math.sin((t - 0.7) * 24) * ss(0.7, 0.76, t) * (1 - ss(0.95, 1.08, t)), 0)})
        p = addp(rb(t), shake)
        return addp(p, V(tail(P, x=18 * (1 - ss(0.05, 0.5, t)) - 8 * ss(0.05, 0.12, t) * (1 - ss(0.2, 0.6, t)))))

    def rfeet(t):
        f = Q.planted(rig)
        for n in ("front_right", "front_left"):
            h = rig.legs[n].home
            tgt = h.moved(dz=land[n] * (1 - ss(0.6, 1.0, t)))
            if t < 0.14:
                e = end_feet[n]
                x = (t / 0.14) ** 2                                         # accelerating into the ground
                f[n] = Foot(e.x + (tgt.x - e.x) * x, e.y + (tgt.y - e.y) * x, e.z + (tgt.z - e.z) * x, e.tilt * (1 - x), False)
            else:
                f[n] = tgt
        return f
    return [Q.Act("stomp_windup", wind, False, wbody, wfeet), Q.Act("stomp_release", rel, False, rbody, rfeet)]


# ================================================================ tail sweep: coil, whip round, slam
def tail_sweep_acts(rig, P, wind=WIND["tail_sweep"], rel=1.1):
    """Windup: a small counter-move first, then it plants its front feet, swings its hindquarters to the right (hind feet step),
    looks back over its shoulder and coils the tail round to the side, high. Release: the rump swings back past centre, the tail
    whips through a wide arc and slams the ground (frame 2: the shockwave), drags, and the rump settles."""
    coil = V({"body": (0, -26, 5, 4, -1.5, 0), "chest": (2, 20, -3), "neck": (2, 12, 0), "head": (0, 30, 8), "jaw": (8, 0, 0),
              "right_ear": (25, 0, -10), "left_ear": (25, 0, 10)})
    wb = track([(0, V({}), "io"),
                (0.25, V({"body": (2, 4, -1, -0.5, -1.5, 0), "chest": (3, -3, 1), "neck": (2, -2, 0), "head": (4, -6, -2)}), "out"),
                (wind, coil, "io")])

    def wbody(t):
        return addp(wb(t), V(tail(P, x=24 * ss(0.2, 0.9, t), y=60 * ss(0.25, 0.95, t), t2=(12, 18 * ss(0.3, 1, t), 0),
                                  t3=(10, 22 * ss(0.3, 1, t), 0), t4=(6, 20 * ss(0.3, 1, t), 0),
                                  t5=(4, 18 * ss(0.35, 1, t), 0), t6=(2, 14 * ss(0.4, 1, t), 0))))
    wfeet = steps(rig, [("back_right", 0.3, 0.6, (-4, 2), 5, 0), ("back_left", 0.45, 0.75, (-4, -1), 5, 0)])
    swing = V({"body": (0, 24, -5, -3.5, -1.5, 0), "chest": (2, -18, 3), "neck": (2, -10, 0), "head": (2, -24, -6), "jaw": (12, 0, 0)})
    rb = track([(0, coil, "io"), (0.12, swing, "in"),
                (0.35, V({"body": (0, 17, -3, -2.5, -1.8, 0), "chest": (3, -13, 2), "neck": (3, -7, 0), "head": (4, -15, -4), "jaw": (5, 0, 0)}), "out"),
                (0.8, V({"body": (0, -2, 0.5), "chest": (0, 2, 0), "head": (0, 3, 0)}), "io"),
                (rel, V({}), "io")])

    def rbody(t):
        whip = ss(0.0, 0.12, t)
        return addp(rb(t), V(tail(P, x=24 - 54 * whip + 30 * ss(0.15, 0.7, t),
                                  y=60 - 135 * whip + 75 * ss(0.2, 0.9, t),
                                  t2=(12 - 14 * whip + 2 * ss(0.2, 0.8, t), 18 - 50 * whip + 32 * ss(0.15, 0.85, t), 0),
                                  t3=(10 - 10 * whip, 22 - 50 * whip + 28 * ss(0.15, 0.9, t), 0),
                                  t4=(6 - 6 * whip, 20 - 40 * whip + 20 * ss(0.2, 0.9, t), 0),
                                  t5=(4 - 4 * whip, 18 - 38 * whip + 20 * ss(0.25, 0.95, t), 0),
                                  t6=(2 - 2 * whip, 14 - 32 * whip + 18 * ss(0.3, 1.0, t), 0))))
    rfeet = steps(rig, [("back_right", 0.45, 0.75, (0, 0), 5, 0), ("back_left", 0.6, 0.9, (0, 0), 5, 0)],
                  base={"back_right": (-4, 2), "back_left": (-4, -1)})
    return [Q.Act("tail_sweep_windup", wind, False, wbody, wfeet), Q.Act("tail_sweep_release", rel, False, rbody, rfeet)]


# ================================================================ roar
def roar_acts(rig, P, wind=WIND["roar"], rel=1.7):
    """Windup: the head and chest dip low, then it draws breath (the chest swells and rises, the head comes up), front feet brace
    wider. Release: the head thrusts up and forward, the jaw opens wide (frame 2), the head thrashes, ears flare, the tail goes
    rigid, then it closes its jaw with a snort and settles."""
    dip = V({"body": (2, 0, 0, 0, -2, 0), "chest": (8, 0, 0, 0, -2, 0), "neck": (14, 0, 0), "head": (18, 0, 0),
             "right_ear": (35, 0, -10), "left_ear": (35, 0, 10)})
    breath = V({"body": (-2, 0, 0, 0, 0.5, 0), "chest": (-4, 0, 0, 0, 1.5, 0), "neck": (6, 0, 0), "head": (12, 0, 0), "jaw": (3, 0, 0),
                "right_ear": (30, 0, -10), "left_ear": (30, 0, 10)})
    wb = track([(0, V({}), "io"), (0.4, dip, "io"), (wind, breath, "io")])

    def wbody(t):
        return addp(wb(t), V(tail(P, x=6 * ss(0.4, 1.0, t))))
    wfeet = steps(rig, [("front_right", 0.15, 0.45, (-2.5, -1), 4, 0), ("front_left", 0.3, 0.6, (2.5, -1), 4, 0)])
    roar = V({"body": (-4, 0, 0, 0, 1.5, -1), "chest": (-8, 0, 0, 0, 2, 0), "neck": (-14, 0, 0), "head": (-22, 0, 0), "jaw": (48, 0, 0),
              "right_ear": (-20, 0, 35), "left_ear": (-20, 0, -35)})
    rb = track([(0, breath, "io"), (0.1, roar, "snap"), (1.0, roar, "lin"),
                (1.2, V({"chest": (2, 0, 0), "neck": (4, 0, 0), "head": (6, 0, 0)}), "out"),
                (rel, V({}), "io")])

    def rbody(t):
        th = ss(0.1, 0.2, t) * (1 - ss(0.85, 1.05, t))
        thrash = V({"head": (3 * th * math.sin(t * 31), 12 * th * math.sin(t * 17), 7 * th * math.sin(t * 17 + 1.2)),
                    "neck": (0, 5 * th * math.sin(t * 17 - 0.6), 0), "jaw": (4 * th * math.sin(t * 43), 0, 0),
                    "chest": (0.8 * th * math.sin(t * 37), 0, 0.8 * th * math.sin(t * 29))})
        snort = V({"head": (4 * math.exp(-((t - 1.25) / 0.05) ** 2), 0, 0)})
        p = addp(addp(rb(t), thrash), snort)
        return addp(p, V(tail(P, x=6 + 20 * ss(0.05, 0.2, t) * (1 - ss(1.0, 1.4, t)), y=4 * th * math.sin(t * 11))))
    rfeet = steps(rig, [("front_right", 1.15, 1.45, (0, 0), 4, 0), ("front_left", 1.3, 1.6, (0, 0), 4, 0)],
                  base={"front_right": (-2.5, -1), "front_left": (2.5, -1)})
    return [Q.Act("roar_windup", wind, False, wbody, wfeet), Q.Act("roar_release", rel, False, rbody, rfeet)]


# ================================================================ shake: throw the climbers off
def shake_acts(rig, P, wind=WIND["shake"], rel=1.5):
    """Windup: it braces (the four feet step outward one by one), drops its body, lowers its head and growls, and a tremble builds
    (the climbers' warning). Release: a violent dog-shake that starts at the head and runs down the body (rolls of up to 12 degrees
    at 3.5 Hz, each part a beat behind the one before it), the tower rocks and the chains fly; it stops, steps back in and settles."""
    braced = {"front_right": (-3, 0), "front_left": (3, 0), "back_right": (-3, 0), "back_left": (3, 0)}
    low = V({"body": (1, 0, 0, 0, -3, 0), "chest": (3, 0, 0, 0, -1.5, 0), "neck": (6, 0, 0), "head": (8, 0, 0), "jaw": (6, 0, 0),
             "right_ear": (35, 0, -15), "left_ear": (35, 0, 15)})
    wb = track([(0, V({}), "io"), (0.6, low, "io"), (wind, low, "io")])

    def wbody(t):
        tr = ss(0.6, wind, t) * math.sin((t - wind) * 44)                  # 0 at the last frame
        p = addp(wb(t), V({"chest": (0, 0, 1.6 * tr), "body": (0, 0, 1.0 * tr), "head": (0, 1.5 * tr, 0)}))
        return addp(p, V(tail(P, x=-6 * ss(0.4, 1, t), y=8 * tr)))
    wfeet = steps(rig, [("front_right", 0.05, 0.3, braced["front_right"], 3, 0), ("back_left", 0.15, 0.4, braced["back_left"], 3, 0),
                        ("front_left", 0.25, 0.5, braced["front_left"], 3, 0), ("back_right", 0.35, 0.6, braced["back_right"], 3, 0)])

    def rbody(t):
        env = ss(0.0, 0.08, t) * (1 - ss(0.95, 1.25, t))
        f = 3.5

        def roll(lag, amp):
            return amp * env * math.sin(2 * math.pi * f * max(0.0, t - lag))
        p = addp(low, V({"head": (0, roll(0.0, 22), roll(0.0, 14)), "neck": (0, roll(0.03, 10), roll(0.03, 8)),
                         "chest": (0, roll(0.06, 4), roll(0.06, 10)), "body": (0, roll(0.1, -3), roll(0.1, 12), 0, 0.6 * abs(roll(0.1, 1)), 0),
                         "jaw": (8 * env, 0, 0)}))
        p = Q.mixp(p, V({}), ss(1.0, rel, t))
        return addp(p, V(tail(P, x=-6 * (1 - ss(1.0, rel, t)), y=roll(0.18, -30), t2=(8, roll(0.24, -20), 0), t3=(6, roll(0.3, -15), 0))))
    rfeet = steps(rig, [("front_right", 1.05, 1.25, (0, 0), 3, 0), ("back_left", 1.1, 1.3, (0, 0), 3, 0),
                        ("front_left", 1.2, 1.4, (0, 0), 3, 0), ("back_right", 1.25, 1.45, (0, 0), 3, 0)], base=braced)
    return [Q.Act("shake_windup", wind, False, wbody, wfeet), Q.Act("shake_release", rel, False, rbody, rfeet)]


# ================================================================ gore: a tusk hook in front
def gore_acts(rig, P, wind=WIND["gore"], rel=1.0):
    """Windup: a small rise first, then the head pulls back and down to its right, the chest coils right and drops, the left front
    foot steps forward to drive. Release: a rising hook of the tusks across to the left and up (frame 2), the shoulders follow,
    the head carries past and shakes once, then settles."""
    cock = V({"body": (1, 11, -3, 1, -2.5, 0), "chest": (8, 18, 5, 0, -2.5, 0), "neck": (10, 16, 0), "head": (20, 30, 14), "jaw": (12, 0, 0),
              "right_ear": (35, 0, -15), "left_ear": (35, 0, 15)})
    wb = track([(0, V({}), "io"), (0.15, V({"chest": (-2, -2, 0), "head": (-4, -4, 0)}), "out"), (wind, cock, "io")])

    def wbody(t):
        return addp(wb(t), V(tail(P, y=-14 * ss(0.1, wind, t))))
    wfeet = steps(rig, [("front_left", 0.15, 0.5, (0, -6), 4, 0)])
    hook = V({"body": (-2, -10, 2, -1, 1, 0), "chest": (-5, -15, -4, 0, 1, 0), "neck": (-8, -18, 0), "head": (-28, -36, -20), "jaw": (18, 0, 0)})
    rb = track([(0, cock, "io"), (0.12, hook, "snap"),
                (0.4, V({"chest": (-1, -5, -1), "neck": (-2, -6, 0), "head": (-6, -10, -4), "jaw": (6, 0, 0)}), "out"),
                (rel, V({}), "io")])

    def rbody(t):
        sh = V({"head": (0, 6 * math.sin((t - 0.45) * 26) * ss(0.45, 0.5, t) * (1 - ss(0.62, 0.75, t)), 0)})
        return addp(addp(rb(t), sh), V(tail(P, y=-14 + 30 * ss(0.05, 0.3, t) - 16 * ss(0.3, 0.9, t))))
    rfeet = steps(rig, [("front_left", 0.5, 0.8, (0, 0), 4, 0)], base={"front_left": (0, -6)})
    return [Q.Act("gore_windup", wind, False, wbody, wfeet), Q.Act("gore_release", rel, False, rbody, rfeet)]


# ================================================================ phase 3 entry: bucks, crashes, roars
def unbound_act(rig, P, length=2.8):
    """phase_enter_unbound: it sits back (anticipation) and bucks (the hind legs kick up and back, the tower lurches forward and its
    chains fly), lands hard on all fours (compress), rears half up with a roar that thrashes the head, and comes down ready."""
    buck = V({"body": (16, 0, 0, 0, 5, 0), "chest": (6, 0, 0), "neck": (10, 0, 0), "head": (14, 0, 0), "jaw": (12, 0, 0)})
    roar = V({"body": (-14, 0, 0, 0, 1.5, 0), "chest": (-6, 0, 0), "neck": (-14, 0, 0), "head": (-24, 0, 0), "jaw": (46, 0, 0),
              "right_ear": (-20, 0, 35), "left_ear": (-20, 0, -35)})
    tr = track([(0, V({}), "io"),
                (0.3, V({"body": (-4, 0, 0, 0, -3, 0), "chest": (-2, 0, 0, 0, -1, 0), "neck": (4, 0, 0), "head": (6, 0, 0)}), "io"),
                (0.62, buck, "out"),
                (0.85, V({"body": (2, 0, 0, 0, -4, 0), "chest": (6, 0, 0, 0, -3, 0), "neck": (8, 0, 0), "head": (10, 0, 0), "jaw": (4, 0, 0)}), "in"),
                (1.0, V({"body": (1, 0, 0, 0, -2.5, 0), "chest": (4, 0, 0, 0, -2, 0), "neck": (6, 0, 0), "head": (8, 0, 0)}), "snap"),
                (1.5, roar, "out"), (2.1, roar, "lin"),
                (2.35, V({"body": (1, 0, 0, 0, -2, 0), "chest": (4, 0, 0, 0, -1, 0), "neck": (4, 0, 0), "head": (4, 0, 0), "jaw": (6, 0, 0)}), "in"),
                (2.45, V({"body": (0.5, 0, 0, 0, -1.2, 0), "chest": (2, 0, 0)}), "snap"),
                (length, V({}), "io")])

    def body(t):
        th = ss(1.5, 1.6, t) * (1 - ss(1.95, 2.1, t))
        p = addp(tr(t), V({"head": (0, 14 * th * math.sin(t * 19), 8 * th * math.sin(t * 19 + 1))}))
        return addp(p, V(tail(P, x=24 * ss(0.4, 0.62, t) * (1 - ss(0.75, 1.0, t)) + 10 * ss(1.3, 1.5, t) * (1 - ss(2.1, 2.4, t)))))

    def feet(t):
        f = Q.planted(rig)
        k = ss(0.35, 0.62, t) * (1 - ss(0.68, 0.95, t))                    # the hind feet kick up and back
        for n in ("back_right", "back_left"):
            h = rig.legs[n].home
            if k > 0:
                f[n] = Foot(h.x, h.y + 14 * k, h.z + 12 * k, 40 * k, False)
        r = ss(1.05, 1.45, t) * (1 - ss(2.15, 2.35, t))                    # half rear: the front feet leave the ground
        for n in ("front_right", "front_left"):
            h = rig.legs[n].home
            if r > 0:
                f[n] = Foot(h.x, h.y + 10 * r, h.z - 3 * r, 30 * r, False)
        return f
    return Q.Act("phase_enter_unbound", length, False, body, feet)


# ================================================================ everything
def all_clips(rig, P):
    idle = T.idle_act(rig, P)
    base = Q.idle_base(rig, idle)
    clips = Q.bake(rig, [idle, T.walk_act(rig, P), T.run_act(rig, P)], base=base)
    rampage = T.rear_act(rig, P, name="phase_enter_rampage", length=2.4)
    clips += Q.bake(rig, [T.hit_act(rig, P), T.death_act(rig, P, length=4.6), rampage, unbound_act(rig, P)], base=base)
    for acts in (T.charge_acts(rig, P, wind=WIND["charge"]), stomp_acts(rig, P), tail_sweep_acts(rig, P), roar_acts(rig, P),
                 shake_acts(rig, P), gore_acts(rig, P)):
        clips += Q.bake(rig, acts, chained=True, base=base)
    r = [c for c in clips if c.name == "phase_enter_rampage"][0]
    clips.append(K.Clip("phase_enter", r.length, False, r.pose))          # the default phase entry is the rampage's
    return clips
