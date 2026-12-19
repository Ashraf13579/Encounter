"""Builds the Hollow King with idle AND walk replaced by one 'reel' loop: a 1 s hidden marker (root sunk 400 units), then every
clip in fight order, each followed by a short hold and a blend back to the idle start pose. Writes the 4 files to OUT and the
segment table (name, start, length) to OUT/reel.json. Usage: python build_reel.py REPO OUT"""
import json, os, sys
repo, out = sys.argv[1], sys.argv[2]
sys.path.insert(0, os.path.join(repo, "tools", "blender"))
import encounter_kit as K
import hollow_king as H

# groups play back to back (a windup runs straight into its release, as in the fight); every group plays twice at full speed,
# then the attack groups play once more at quarter speed (the slow-motion pass, to judge anticipation and contact frame by frame)
GROUPS = [["idle"], ["walk"], ["hit"],
          ["phase_enter_duel"], ["cleave_windup", "cleave_release"], ["lunge_windup", "lunge_release"], ["slam_windup", "slam_release"],
          ["guard_windup", "guard_release"],
          ["phase_enter_court"], ["phase_enter"], ["summon_windup", "summon_release"], ["beam_windup", "beam_release"],
          ["shake_windup", "shake_release"],
          ["phase_enter_hollow"], ["idle_hollow"], ["walk_hollow"], ["hit_hollow"],
          ["cleave_hollow_windup", "cleave_hollow_release"], ["lunge_hollow_windup", "lunge_hollow_release"],
          ["slam_hollow_windup", "slam_hollow_release"], ["beam_hollow_windup", "beam_hollow_release"],
          ["shake_hollow_windup", "shake_hollow_release"], ["teleport_windup", "teleport_release"],
          ["kingsfall_windup", "kingsfall_release"], ["death"]]
REPS = {"walk": 4, "walk_hollow": 4}          # short loops: more cycles so the gait can be judged
SLOW = 0.25
ATTACKS = [g for g in GROUPS if g[0].endswith("_windup")]
MARK, HOLD, BLEND = 1.0, 0.35, 0.35

model, clips, meta = H.build()
by = {c.name: c for c in clips}
names = [n for g in GROUPS for n in g]
missing = [n for n in names if n not in by]
assert not missing, missing
assert set(by) <= set(names), set(by) - set(names)
home = by["idle"].pose(0.0)

segs, t = [], MARK
plan = []   # (start, length, clip or ("tail", clip), speed)


def add_group(g, speed, rep):
    global t
    for n in g:
        c = by[n]
        L = c.length * REPS.get(n, 1) / speed
        segs.append({"name": n, "start": round(t, 4), "length": round(L, 4), "speed": speed, "rep": rep})
        plan.append((t, L, c, speed))
        t += L
    plan.append((t, (HOLD + BLEND) / (1 if speed == 1 else 2), ("tail", by[g[-1]]), 1))
    t += (HOLD + BLEND) / (1 if speed == 1 else 2)


for g in GROUPS:
    for rep in (1, 2):
        add_group(g, 1.0, rep)
for g in ATTACKS:
    add_group(g, SLOW, 1)
total = t
HIDDEN = {"root": {"rot": (0, 0, 0), "pos": (0, -400, 0)}}


def pose(t):
    if t < MARK - 1e-6:
        return HIDDEN
    for s, L, c, speed in plan:
        if t <= s + L + 1e-9:
            u = t - s
            if isinstance(c, tuple):
                cl = c[1]
                end = cl.pose(cl.length)
                h, b_ = HOLD * L / (HOLD + BLEND), BLEND * L / (HOLD + BLEND)
                if u <= h:
                    return end
                x = K.ss(0, b_, u - h)
                return {b: {ch: tuple(K.lerp(end.get(b, {}).get(ch, (0, 0, 0))[k], home.get(b, {}).get(ch, (0, 0, 0))[k], x)
                                      for k in range(3)) for ch in ("rot", "pos")} for b in set(end) | set(home)}
            v = u * speed
            looping = c.loop is True
            return c.pose(v % c.length if looping and v < L * speed - 1e-6 else min(v, c.length))
    return home


reel = K.Clip("reel", total, True, pose, rate=20)
paths = model.export(out, clips, "hollow_king", {"idle": reel, "walk": reel})
json.dump({"mark": MARK, "total": total, "hold": HOLD, "blend": BLEND, "slow": SLOW, "segments": segs}, open(os.path.join(out, "reel.json"), "w"), indent=1)
print("reel %.2f s, %d segments" % (total, len(segs)))
print(paths)
