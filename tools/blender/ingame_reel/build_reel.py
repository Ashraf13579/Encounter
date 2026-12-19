"""Builds the Hollow King with idle AND walk replaced by one 'reel' loop: a 1 s hidden marker (root sunk 400 units), then every
clip in fight order, each followed by a short hold and a blend back to the idle start pose. Writes the 4 files to OUT and the
segment table (name, start, length) to OUT/reel.json. Usage: python build_reel.py REPO OUT"""
import json, os, sys
repo, out = sys.argv[1], sys.argv[2]
sys.path.insert(0, os.path.join(repo, "tools", "blender"))
import encounter_kit as K
import hollow_king as H

ORDER = [("idle", 1), ("walk", 2), ("hit", 1),
         ("phase_enter_duel", 1), ("cleave_windup", 1), ("cleave_release", 1), ("lunge_windup", 1), ("lunge_release", 1),
         ("slam_windup", 1), ("slam_release", 1), ("guard_windup", 1), ("guard_release", 1),
         ("phase_enter_court", 1), ("phase_enter", 1), ("summon_windup", 1), ("summon_release", 1), ("beam_windup", 1), ("beam_release", 1),
         ("shake_windup", 1), ("shake_release", 1),
         ("phase_enter_hollow", 1), ("idle_hollow", 1), ("walk_hollow", 2), ("hit_hollow", 1),
         ("cleave_hollow_windup", 1), ("cleave_hollow_release", 1), ("lunge_hollow_windup", 1), ("lunge_hollow_release", 1),
         ("slam_hollow_windup", 1), ("slam_hollow_release", 1), ("beam_hollow_windup", 1), ("beam_hollow_release", 1),
         ("shake_hollow_windup", 1), ("shake_hollow_release", 1), ("teleport_windup", 1), ("teleport_release", 1),
         ("kingsfall_windup", 1), ("kingsfall_release", 1), ("death", 1)]
MARK, HOLD, BLEND = 1.0, 0.35, 0.35

model, clips, meta = H.build()
by = {c.name: c for c in clips}
missing = [n for n, _ in ORDER if n not in by]
assert not missing, missing
assert set(by) <= {n for n, _ in ORDER}, set(by) - {n for n, _ in ORDER}
home = by["idle"].pose(0.0)

segs, t = [], MARK
plan = []   # (kind, start, length, clip, reps)
for n, reps in ORDER:
    c = by[n]
    L = c.length * reps
    segs.append({"name": n, "start": round(t, 4), "length": round(L, 4), "reps": reps})
    plan.append((t, L, c, reps))
    t += L
    windup = n.endswith("_windup")
    if not windup:            # a windup runs straight into its release, as in the fight
        plan.append((t, HOLD + BLEND, ("tail", c), 0))
        t += HOLD + BLEND
total = t
HIDDEN = {"root": {"rot": (0, 0, 0), "pos": (0, -400, 0)}}


def pose(t):
    if t < MARK - 1e-6:
        return HIDDEN
    for s, L, c, reps in plan:
        if t <= s + L + 1e-9:
            u = t - s
            if isinstance(c, tuple):
                cl = c[1]
                end = cl.pose(cl.length)
                if u <= HOLD:
                    return end
                x = K.ss(0, BLEND, u - HOLD)
                return {b: {ch: tuple(K.lerp(end.get(b, {}).get(ch, (0, 0, 0))[k], home.get(b, {}).get(ch, (0, 0, 0))[k], x)
                                      for k in range(3)) for ch in ("rot", "pos")} for b in set(end) | set(home)}
            return c.pose(u % c.length if reps > 1 and u < L - 1e-6 else min(u, c.length))
    return home


reel = K.Clip("reel", total, True, pose, rate=20)
paths = model.export(out, clips, "hollow_king", {"idle": reel, "walk": reel})
json.dump({"mark": MARK, "total": total, "hold": HOLD, "blend": BLEND, "segments": segs}, open(os.path.join(out, "reel.json"), "w"), indent=1)
print("reel %.2f s, %d segments" % (total, len(segs)))
print(paths)
