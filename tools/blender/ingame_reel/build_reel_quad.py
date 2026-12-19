"""Builds a quadruped or biped boss (0.6) with idle AND walk replaced by one 'reel' loop, like build_reel.py does for the Hollow King:
a 1 s hidden marker (root sunk 400 units), then every clip twice ("take 1", "take 2") in fight order (a windup runs straight into
its release, as in the fight), then a slow-motion pass of every attack (windup + release at x0.4). Writes the 4 model files to
OUT and the segment table to OUT/reel.json (with the crop, phases and notes process_quad.py reads).

Usage: python build_reel_quad.py REPO OUT [MODEL]
MODEL: a model script in tools/blender (default ironhide_behemoth). The script may define REEL = {"attacks": [...], "late": [...],
"notes": {...}, "first_phase": ..., "phase_starts": {...}, "crop": [...], "square": [...]}; anything left out is found from the
clips (every <name>_windup is an attack, in file order; phase_enter_* and death play last) or uses the Behemoth's values."""
import importlib
import json
import os
import sys

repo, out = sys.argv[1], sys.argv[2]
sys.path.insert(0, os.path.join(repo, "tools", "blender"))
import encounter_kit as K  # noqa: E402

B = importlib.import_module(sys.argv[3] if len(sys.argv) > 3 else "ironhide_behemoth")
CFG = getattr(B, "REEL", {})

BASE = [("idle", 1), ("walk", 2), ("run", 3), ("hit", 1)]
SLOW = 0.4
MARK, HOLD, BLEND = 1.0, 0.35, 0.35
NOTES = {
    "charge_windup": "front legs dig in, hindquarters drop, head lowers ... (30 ticks)",
    "charge_release": "... then it explodes forward (the dash moves the boss; the clip gallops in place)",
    "stomp_windup": "knees drop, then it rears onto its hind legs (24 ticks)",
    "stomp_release": "crash down: the aoe lands on the release's first frames",
    "tail_sweep_windup": "hindquarters swing, the tail coils (24 ticks)",
    "tail_sweep_release": "the tail whips round: shockwave, jump it",
    "shake_windup": "it braces and trembles: climbers, hold jump (30 ticks)",
    "phase_enter_rampage": "phase 2: rears and roars, then runs",
    "phase_enter_unbound": "phase 3: bucks against the chains",
}
NOTES = CFG.get("notes", NOTES)

model, clips, meta = B.build()
by = {c.name: c for c in clips}
ATTACKS = CFG.get("attacks") or [c.name[:-7] for c in clips if c.name.endswith("_windup")]
LATE = [(n, 1) for n in CFG.get("late") or [c.name for c in clips if c.name.startswith("phase_enter_")] + ["death"]]
home = by["idle"].pose(0.0)
BASE = [(n, r) for n, r in BASE if n in by]       # a biped has no run (the Gravewarden, 0.6): its base clips are idle, walk, hit

order = []   # (name, reps, speed, take)
for take in (1, 2):
    for n, r in BASE:
        order.append((n, r, 1.0, take))
    for a in ATTACKS:
        order += [(a + "_windup", 1, 1.0, take), (a + "_release", 1, 1.0, take)]
    for n, r in LATE:
        order.append((n, r, 1.0, take))
for a in ATTACKS:
    order += [(a + "_windup", 1, SLOW, 0), (a + "_release", 1, SLOW, 0)]
missing = [n for n, *_ in order if n not in by]
assert not missing, missing

segs, plan, t = [], [], MARK
for n, reps, speed, take in order:
    c = by[n]
    L = c.length * reps / speed
    seg = {"name": n, "start": round(t, 4), "length": round(L, 4), "reps": reps}
    if speed != 1.0:
        seg["slow"] = speed
    if take:
        seg["take"] = take
    if n in NOTES:
        seg["note"] = NOTES[n]
    segs.append(seg)
    plan.append((t, L, c, reps, speed))
    t += L
    if not n.endswith("_windup"):
        plan.append((t, (HOLD + BLEND) / speed, ("tail", c), 0, speed))
        t += (HOLD + BLEND) / speed
total = t
HIDDEN = {"root": {"rot": (0, 0, 0), "pos": (0, -400, 0)}}


def pose(t):
    if t < MARK - 1e-6:
        return HIDDEN
    for s, L, c, reps, speed in plan:
        if t <= s + L + 1e-9:
            u = (t - s) * speed
            if isinstance(c, tuple):
                cl = c[1]
                end = cl.pose(cl.length)
                if u <= HOLD:
                    return end
                x = K.ss(0, BLEND, u - HOLD)
                return {b: {ch: tuple(K.lerp(end.get(b, {}).get(ch, (0, 0, 0))[k], home.get(b, {}).get(ch, (0, 0, 0))[k], x)
                                      for k in range(3)) for ch in ("rot", "pos")} for b in set(end) | set(home)}
            return c.pose(u % c.length if reps > 1 and u < c.length * reps - 1e-6 else min(u, c.length))
    return home


reel = K.Clip("reel", total, True, pose, rate=20)
paths = model.export(out, clips, meta["id"], {"idle": reel, "walk": reel, "run": reel})
json.dump({"id": meta["id"], "mark": MARK, "total": total, "hold": HOLD, "blend": BLEND, "first_phase": CFG.get("first_phase", "siege"),
           "phase_starts": CFG.get("phase_starts", {"phase_enter_rampage": "rampage", "phase_enter_unbound": "unbound", "death": "unbound",
                                                    "idle": "siege"}),
           "crop": CFG.get("crop", [115, 170, 1015, 676]), "square": CFG.get("square", [315, 176, 815, 676]), "segments": segs},
          open(os.path.join(out, "reel.json"), "w"), indent=1)
print("reel %.2f s, %d segments" % (total, len(segs)))
print(paths)
