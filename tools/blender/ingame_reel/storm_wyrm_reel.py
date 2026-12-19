"""Vaelith's in-game reel (0.7): builds the Storm Wyrm with idle AND walk replaced by one 'reel' loop, so the real client plays every
clip with GeckoLib and no Java changes, and writes the reel's datapack. Usage: python storm_wyrm_reel.py REPO OUT

The loop: a 1 s hidden marker (root sunk 400 units), then every clip TWICE in fight order (a windup runs straight into its release),
then a slow-motion pass of the attacks at 0.25x (sampled slowly in the model itself, so GeckoLib still draws 20+ fps of real motion).
Air clips are raised AIR_Y units (the entity flies in the fight; in the reel the model lifts itself) and the take-off, landing, dive,
crash and air death move that height the way the entity would, so the reel shows what the fight shows. Between segments the pose
holds, then blends to the next segment's first pose. OUT gets the 4 model files, reel.json (segments) and datapack/ (spawn, pin,
camera at a three-quarter side view)."""
import json
import os
import sys

repo, out = sys.argv[1], sys.argv[2]
FOCUS = "--focus" in sys.argv[3:]   # C161: a short reel of chosen clips, each from close three-quarter, side and below cameras
sys.path.insert(0, os.path.join(repo, "tools", "blender"))
import encounter_kit as K  # noqa: E402
import storm_wyrm as SW  # noqa: E402

AIR_Y = 48.0
MARK, HOLD, BLEND = 1.0, 0.35, 0.45
ss = K.ss

GROUND1 = ["idle", "walk", "hit", "phase_enter", "phase_enter_storm", "bite", "tail", "gust", "shake", "roar"]
AIR1 = ["takeoff", "hover", "fly", "hit_air", "phase_enter_air", "phase_enter_storm_air", "breath", "dive", "gust_air", "roar_air", "land"]
END1 = ["death", "crash", "death_air"]
SLOW = ["breath", "dive", "crash", "gust_air", "tail", "bite"]

model, clips, meta = SW.build()
by = {c.name: c for c in clips}
AIRY = {"hover", "fly", "hit_air", "phase_enter_air", "phase_enter_storm_air", "breath_windup", "breath_release", "gust_air_windup",
        "gust_air_release", "roar_air_windup", "roar_air_release", "dive_windup", "crash_windup"}


def lift(name, t):
    """Root height (units) for clip `name` at its time t: what the flying entity's height does during it."""
    if name in AIRY:
        return AIR_Y
    if name == "takeoff":
        return AIR_Y * ss(0.65, 1.6, t)
    if name == "land":
        return AIR_Y * (1 - ss(0.0, 0.55, t))
    if name == "dive_release":
        return AIR_Y - 36 * ss(0.0, 0.4, t) + 36 * ss(0.55, 1.4, t)
    if name == "crash_release":
        return AIR_Y * (1 - ss(0.0, 0.4, t))
    if name == "death_air":
        return AIR_Y * (1 - ss(0.25, 1.4, t))
    return 0.0


def at(name, t):
    c = by[name]
    p = dict(c.pose(min(max(t, 0.0), c.length)))
    r = dict(p.get("root", {}))
    pos = r.get("pos", (0, 0, 0))
    p["root"] = {"rot": r.get("rot", (0, 0, 0)), "pos": (pos[0], pos[1] + lift(name, t), pos[2])}
    return p


def units(n):
    """A clip name -> the clips it plays (a pair is its windup then its release)."""
    return [n + "_windup", n + "_release"] if n + "_windup" in by else [n]


plan, segs = [], []   # plan: (start, length, kind, data)
t = MARK


def add_unit(n, reps, speed=1.0, tag="", cam="q"):
    global t
    names = units(n)
    unit_start = t
    for r in range(reps):
        for k, cn in enumerate(names):
            c = by[cn]
            L = c.length / speed
            if r == 0:
                segs.append({"name": cn + tag, "clip": cn, "start": round(t, 4), "length": round(L * reps if len(names) == 1 else L, 4),
                             "reps": reps, "speed": speed, "air": lift(cn, 0) > 0 or lift(cn, c.length) > 0})
            plan.append((t, L, "clip", (cn, speed)))
            t += L
        last = names[-1]
        hold = 1.0 if last.startswith("death") else HOLD
        plan.append((t, hold + BLEND, "tail", (last, hold)))
        t += hold + BLEND
    cams.append((unit_start, t, cam, any(lift(cn, 0) > 0 or lift(cn, by[cn].length) > 0 or cn in AIRY for cn in names)))


cams = []   # (start, end, camera, airborne) per unit, for the focus reel's camera track
CAM_TAG = {"q": "", "s": " (side)", "b": " (from below)"}
if FOCUS:
    FOCUS_UNITS = [("idle", 1, "qs"), ("walk", 2, "qs"), ("hit", 2, "q"), ("hover", 2, "sb"), ("fly", 1, "s"), ("hit_air", 2, "qb"),
                   ("takeoff", 1, "qsb"), ("land", 1, "qsb"), ("dive", 1, "qsb"), ("breath", 1, "qsb")]
    for n, reps, views in FOCUS_UNITS:
        for v in views:
            add_unit(n, reps, tag=CAM_TAG[v], cam=v)
else:
    for n in GROUND1 + AIR1 + END1:
        add_unit(n, 2)
    for n in SLOW:
        add_unit(n, 1, 0.25, " (0.25x)")
total = t

# each tail blends to the first pose of what comes next (or the reel's first pose)
starts = [i for i, p in enumerate(plan) if p[2] == "clip"]
nxt = {}
for i, p in enumerate(plan):
    if p[2] == "tail":
        j = next((k for k in starts if k > i), starts[0])
        nxt[i] = plan[j][3][0]
HIDDEN = {"root": {"rot": (0, 0, 0), "pos": (0, -400, 0)}}


def mix(a, b, x):
    out = {}
    for bone in set(a) | set(b):
        e = {}
        for ch in ("rot", "pos", "scl"):
            d = (1, 1, 1) if ch == "scl" else (0, 0, 0)
            va, vb = a.get(bone, {}).get(ch, d), b.get(bone, {}).get(ch, d)
            if ch == "scl" and va == d and vb == d:
                continue
            e[ch] = tuple(K.lerp(va[k], vb[k], x) for k in range(3))
        out[bone] = e
    return out


def pose(tt):
    if tt < MARK - 1e-6:
        return HIDDEN
    for i, (s, L, kind, data) in enumerate(plan):
        if tt <= s + L + 1e-9:
            u = tt - s
            if kind == "clip":
                cn, speed = data
                return at(cn, u * speed)
            last, hold = data
            end = at(last, by[last].length)
            if u <= hold:
                return end
            return mix(end, at(nxt[i], 0.0), ss(0, BLEND, u - hold))
    return at(plan[starts[0]][3][0], 0.0)


reel = K.Clip("reel", total, True, pose, rate=20)
paths = model.export(out, clips, "storm_wyrm", {"idle": reel, "walk": reel})
json.dump({"mark": MARK, "total": total, "hold": HOLD, "blend": BLEND, "segments": segs, "id": "storm_wyrm",
           "title": "encounter:storm_wyrm  -  Vaelith, the Storm Wyrm  -  played in game (Minecraft 1.21.1, GeckoLib)"},
          open(os.path.join(out, "reel.json"), "w"), indent=1)

# ---- the focus reel's cameras (C161): the loop clock #c = (#t - 71) mod the loop's ticks (the model's loop starts when the boss is
# spawned at #t 70 and first drawn a tick later); each unit gets its camera. Closer than the full reel: ground clips about 10 blocks
# out, air clips 15; side views square to her left flank; the below view from the ground just ahead and to the side, looking up.
BX, BY, BZ = 2000.5, -60.0, 2000.5
AIR_UP = AIR_Y / 16.0
VIEWS = {("q", False): ((BX + 7.5, BY + 4.0, BZ + 7.0), (BX, BY + 2.2, BZ + 1.0)),
         ("q", True): ((BX + 11.0, BY + 5.5 + AIR_UP, BZ + 10.0), (BX, BY + 2.4 + AIR_UP, BZ + 0.5)),
         ("s", False): ((BX + 11.0, BY + 2.6, BZ + 0.5), (BX, BY + 2.2, BZ + 0.5)),
         ("s", True): ((BX + 16.0, BY + 2.6 + AIR_UP, BZ + 0.5), (BX, BY + 2.4 + AIR_UP, BZ + 0.5)),
         ("b", True): ((BX + 3.0, BY + 0.2, BZ + 5.0), (BX, BY + 2.0 + AIR_UP, BZ + 0.5)),
         ("b", False): ((BX + 3.0, BY + 0.2, BZ + 5.0), (BX, BY + 2.0 + AIR_UP, BZ + 0.5))}
LOOP_T = int(round(total * 20))
lines = ["scoreboard players operation #c reel = #t reel", "scoreboard players remove #c reel 71",
         "scoreboard players operation #c reel %= #L reel"]
for a, b, cam, airy in cams:
    (ex, ey, ez), (fx, fy, fz) = VIEWS[(cam, airy)]
    lines.append("execute if score #t reel matches 80.. if score #c reel matches %d..%d run tp @a %.2f %.2f %.2f facing %.2f %.2f %.2f"
                 % (int(round(a * 20)), int(round(b * 20)) - 1, ex, ey, ez, fx, fy, fz))
(ex, ey, ez), (fx, fy, fz) = VIEWS[("q", False)]
lines.append("execute if score #t reel matches 80.. if score #c reel matches 0..%d run tp @a %.2f %.2f %.2f facing %.2f %.2f %.2f"
             % (int(round(MARK * 20)) - 1, ex, ey, ez, fx, fy, fz))
CAMERA_TRACK = "\n".join(lines) + "\n"

# ---- the datapack: flat world, boss at (2000.5, -60, 2000.5) facing south (+z), camera at a three-quarter side view
dp = os.path.join(out, "datapack")
for d in ("data/minecraft/tags/function", "data/reel/function"):
    os.makedirs(os.path.join(dp, d), exist_ok=True)
json.dump({"pack": {"pack_format": 48, "description": "Encounter reel"}}, open(os.path.join(dp, "pack.mcmeta"), "w"))
json.dump({"values": ["reel:load"]}, open(os.path.join(dp, "data/minecraft/tags/function/load.json"), "w"))
json.dump({"values": ["reel:tick"]}, open(os.path.join(dp, "data/minecraft/tags/function/tick.json"), "w"))
open(os.path.join(dp, "data/reel/function/load.mcfunction"), "w").write("""scoreboard objectives add reel dummy
gamerule sendCommandFeedback false
gamerule commandBlockOutput false
gamerule doDaylightCycle false
gamerule doWeatherCycle false
gamerule doMobSpawning false
gamerule doImmediateRespawn true
time set 6000
weather clear
scoreboard players set #t reel 0
scoreboard players set #L reel %d
""" % int(round(total * 20)))
# camera: front-right three-quarter, 21 blocks out, 7 up, aimed 4.5 blocks above the feet (air clips fly 3 blocks; the wings reach 12)
open(os.path.join(dp, "data/reel/function/tick.mcfunction"), "w").write("""execute if entity @a run scoreboard players add #t reel 1
execute if score #t reel matches 1 run gamemode spectator @a
execute if score #t reel matches 1..79 run tp @a 2016 -54 2016
execute if score #t reel matches 60 run kill @e[type=encounter:boss,distance=..64,x=2000,y=-60,z=2000]
execute if score #t reel matches 70 positioned 2000.5 -60 2000.5 rotated 0 0 run encounter spawn "encounter:storm_wyrm"
execute if score #t reel matches 71.. as @e[type=encounter:boss,distance=..12,x=2000.5,y=-60,z=2000.5] run attribute @s minecraft:generic.movement_speed base set 0
execute if score #t reel matches 71.. as @e[type=encounter:boss,distance=..12,x=2000.5,y=-60,z=2000.5] run tp @s 2000.5 -60 2000.5 0 0
""" + (CAMERA_TRACK if FOCUS else "execute if score #t reel matches 80.. run tp @a 2019.5 -53.0 2011.0 facing 2000.5 -55.5 2001.5\n") + """execute if score #t reel matches 80 run say reel camera ready
time set 6000
""")
print("reel %.2f s, %d segments" % (total, len(segs)))
print(paths)
