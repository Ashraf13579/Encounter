"""Rig contracts: the bone names (and parents) every boss of a body type must use, so animations, hitbox parts on bones (D32),
climb points (D31) and later the in-game animation editor can rely on the same names. Also the standard animation set (D33)
and the per-body limits the quality gates check. Read by gates.py; documented in README.md.

Conventions for all body types: lower-case snake_case; a side prefix right_ / left_ (the creature's own right, which is -x in
the model file); the model faces -z; one bone named root at the feet (0, 0, 0) that owns everything.
"""

# ---------------------------------------------------------------- biped (in use: knight-king template, D34)
BIPED = {
    "status": "in use",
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

# ---------------------------------------------------------------- quadruped (slot for flagship 2, the siege beast; draft)
QUADRUPED = {
    "status": "draft: names reserved, not yet used by a model; confirm when the siege beast is built (0.7)",
    "required": {
        "root": None, "body": "root", "chest": "body", "neck": "chest", "head": "neck",
        "front_right_leg": "chest", "front_right_shin": "front_right_leg",
        "front_left_leg": "chest", "front_left_shin": "front_left_leg",
        "back_right_leg": "body", "back_right_shin": "back_right_leg",
        "back_left_leg": "body", "back_left_shin": "back_left_leg",
        "tail": "body",
    },
    "optional": {"jaw": "head", "tail_2": "tail", "tail_3": "tail_2", "back": "body", "core": "body",
                 "front_right_foot": "front_right_shin", "front_left_foot": "front_left_shin",
                 "back_right_foot": "back_right_shin", "back_left_foot": "back_left_shin"},
    "sides": [("front_right_leg", "front_left_leg"), ("back_right_leg", "back_left_leg")],
    "walk_pairs": [("front_right_leg", "front_left_leg"), ("back_right_leg", "back_left_leg")],
    "limits": {"max_bones": 80, "max_cubes": 500, "height_blocks": (2.0, 8.0)},
}

# ---------------------------------------------------------------- flyer (in use: the winged template / Vaelith, 0.7, D91)
# A wing is three bones (upper arm, forearm, hand) with fingers on the hand; every finger carries its own membrane bone, and
# the inner membrane hangs on the forearm and upper arm. Membrane bones fold by SCALE (GeckoLib scale keys about the bone's
# pivot): a closed wing scales its membranes to ~10 % deep, so they tuck under the arm instead of passing through the body.
_WING = {}
for _s in ("right", "left"):
    _WING.update({_s + "_wing": "chest", _s + "_wing_fore": _s + "_wing", _s + "_wing_tip": _s + "_wing_fore",
                  _s + "_membrane_arm": _s + "_wing", _s + "_membrane_fore": _s + "_wing_fore",
                  _s + "_finger_1": _s + "_wing_tip", _s + "_membrane_1": _s + "_finger_1",
                  _s + "_leg": "body", _s + "_shin": _s + "_leg", _s + "_foot": _s + "_shin"})
_FINGERS = {}
for _s in ("right", "left"):
    for _k in (2, 3, 4):
        _FINGERS.update({"%s_finger_%d" % (_s, _k): _s + "_wing_tip", "%s_membrane_%d" % (_s, _k): "%s_finger_%d" % (_s, _k)})

FLYER = {
    "status": "in use",
    "required": dict({"root": None, "body": "root", "chest": "body", "neck": "chest", "head": "neck", "tail": "body"}, **_WING),
    "optional": dict({"jaw": "head", "core": "chest",
                      "neck_2": "neck", "neck_3": "neck_2",                     # head then hangs on the last neck bone
                      "tail_2": "tail", "tail_3": "tail_2", "tail_4": "tail_3", "tail_5": "tail_4", "tail_6": "tail_5"},
                     **_FINGERS),
    "parent_any": {"head": ("neck", "neck_2", "neck_3")},                       # the neck chain may be 1 to 3 bones long
    "sides": [("right_wing", "left_wing"), ("right_leg", "left_leg")],
    "walk_pairs": [("right_leg", "left_leg")],
    "feet": ["right_foot", "left_foot"],
    "flap_pairs": [("right_wing", "left_wing")],                               # the hover loop must beat both wings together
    "air_loops": ["hover", "fly"],                                              # required loops besides idle / walk
    # Bones and cubes: a dragon is a big, detailed creature; membranes are many thin strips (cheap: 2 faces seen each).
    "limits": {"max_bones": 80, "max_cubes": 700, "height_blocks": (2.0, 8.0)},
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

# Flyers: an "X_air" clip (X_air_windup / _release for an ability) is the version the server plays while airborne (D95).
AIR_SUFFIX = "_air"

# How far the lowest point may go from the ground (model units) while a clip plays: feet must not sink or float.
GROUND_TOLERANCE = {"idle": (-1.5, 2.0), "walk": (-1.5, 4.0), "death": (-6.0, 60.0)}
