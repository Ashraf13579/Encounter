"""Rig contracts: the bone names (and parents) every boss of a body type must use, so animations, hitbox parts on bones (D32),
climb points (D31) and later the in-game animation editor can rely on the same names. Also the standard animation set (D33)
and the per-body limits the quality gates check. Read by gates.py; documented in README.md.

Conventions for all body types: lower-case snake_case; a side prefix right_ / left_ (the creature's own right, which is -x in
the model file); the model faces -z; one bone named root at the feet (0, 0, 0) that owns everything.
"""

# ---------------------------------------------------------------- biped (in use: knight-king template, D34)
BIPED = {
    "status": "in use: biped_template (+ biped_kit), hollow_king, gravewarden",
    "required": {                       # bone: parent
        "root": None,
        "hips": "root",
        "torso": "hips",
        "head": "torso",
        "right_arm": "torso", "right_forearm": "right_arm", "right_hand": "right_forearm",
        "left_arm": "torso", "left_forearm": "left_arm", "left_hand": "left_forearm",
        "right_leg": "hips", "right_shin": "right_leg",
        "left_leg": "hips", "left_shin": "left_leg",
    },
    "optional": {                       # bone: parent (if present it must hang here)
        "neck": "torso", "jaw": "head",
        "right_foot": "right_shin", "left_foot": "left_shin",
        "right_item": "right_hand", "left_item": "left_hand",   # weapon / shield: swap the item, keep the animations
        "cape": "torso", "core": "torso",                         # core: the usual weak point (glowmask required)
    },
    "sides": [("right_arm", "left_arm"), ("right_leg", "left_leg")],   # right must be at -x, left at +x
    "walk_pairs": [("right_leg", "left_leg")],                         # must swing, in opposite phase
    "feet": ["right_shin", "left_shin"],                               # lowest bones of each leg: walk speed estimate
    "limits": {"max_bones": 64, "max_cubes": 400, "height_blocks": (2.5, 8.0)},
}

# ---------------------------------------------------------------- quadruped (in use: the quadruped template and the Ironhide Behemoth, 0.6, D81)
# body = the pelvis / rear barrel (pivot at the hips), chest = the front half (pivot at the spine joint), so the spine can bend.
# Every leg has thigh, shin and foot: quad_kit solves them by IK so planted feet stay put (the foot bone keeps the sole flat).
QUADRUPED = {
    "status": "in use (0.6): quadruped_template, ironhide_behemoth, ash_warg",
    "required": {
        "root": None, "body": "root", "chest": "body", "neck": "chest", "head": "neck",
        "front_right_leg": "chest", "front_right_shin": "front_right_leg", "front_right_foot": "front_right_shin",
        "front_left_leg": "chest", "front_left_shin": "front_left_leg", "front_left_foot": "front_left_shin",
        "back_right_leg": "body", "back_right_shin": "back_right_leg", "back_right_foot": "back_right_shin",
        "back_left_leg": "body", "back_left_shin": "back_left_leg", "back_left_foot": "back_left_shin",
        "tail": "body",
    },
    "optional": {"jaw": "head", "right_ear": "head", "left_ear": "head",
                 "tail_2": "tail", "tail_3": "tail_2", "tail_4": "tail_3", "tail_5": "tail_4", "tail_6": "tail_5",
                 "back": "body", "core": "body"},     # back: a saddle, howdah or tower base that rides the hips
    "sides": [("front_right_leg", "front_left_leg"), ("back_right_leg", "back_left_leg")],
    "walk_pairs": [("front_right_leg", "front_left_leg"), ("back_right_leg", "back_left_leg")],
    "feet": ["front_right_foot", "front_left_foot", "back_right_foot", "back_left_foot"],
    # gait checks (gates.py): walk = four-beat lateral sequence (hind foot, then the fore foot of the same side a quarter cycle
    # later, as elephants, rhinos and horses walk); run = trot (diagonal pairs together: front_right with back_left)
    "gaits": {"walk": "lateral_sequence", "run": "trot"},
    "extra_animations": {"run": True},  # recommended: the base loop when the boss moves fast (AnimationsDef run / run_speed)
    "limits": {"max_bones": 80, "max_cubes": 800, "height_blocks": (2.0, 8.0)},
}

# ---------------------------------------------------------------- flyer (slot for flagship 3, the wyvern; draft)
FLYER = {
    "status": "draft: names reserved, not yet used by a model; confirm when the flyer is built (0.7)",
    "required": {
        "root": None, "body": "root", "chest": "body", "neck": "chest", "head": "neck",
        "right_wing": "chest", "right_wing_tip": "right_wing",
        "left_wing": "chest", "left_wing_tip": "left_wing",
        "right_leg": "body", "left_leg": "body", "tail": "body",
    },
    "optional": {"jaw": "head", "tail_2": "tail", "tail_3": "tail_2", "core": "chest",
                 "right_shin": "right_leg", "left_shin": "left_leg"},
    "sides": [("right_wing", "left_wing"), ("right_leg", "left_leg")],
    "walk_pairs": [],                   # a flyer's "walk" is its flight loop: wings must move instead (checked below)
    "flap_pairs": [("right_wing", "left_wing")],
    "limits": {"max_bones": 80, "max_cubes": 500, "height_blocks": (2.0, 8.0)},
}

CONTRACTS = {"biped": BIPED, "quadruped": QUADRUPED, "flyer": FLYER}

# ---------------------------------------------------------------- the standard animation set (D33), same for every body type
# name: loop mode GeckoLib must get. "idle" and "walk" are what Encounter plays today (BossEntity: thenLoop("idle"/"walk")).
REQUIRED_ANIMATIONS = {
    "idle": True,
    "walk": True,
    "hit": False,
    "death": "hold_on_last_frame",
    "phase_enter": False,
}
# Abilities: "<ability>_windup" (plays for the ability's telegraph ticks) and "<ability>_release", always as a pair, at least one
# pair per boss. The windup's last pose must equal the release's first pose (no pop at the moment the attack lands).
WINDUP, RELEASE = "_windup", "_release"
MIN_ABILITY_PAIRS = 1

# How far the lowest point may go from the ground (model units) while a clip plays: feet must not sink or float.
GROUND_TOLERANCE = {"idle": (-1.5, 2.0), "walk": (-1.5, 4.0), "run": (-1.5, 4.0), "death": (-6.0, 60.0)}
