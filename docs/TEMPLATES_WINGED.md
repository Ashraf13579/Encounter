# The winged template (flyer), for docs/TEMPLATES.md

This is the winged section, written by the 0.7 dragon branch (Vaelith). docs/TEMPLATES.md is being written on another branch; paste
this in as its winged section when the two meet, then delete this file.

## Winged (flyer): `tools/blender/winged_template.py`
A wyvern on the flyer rig contract (`rig_contract.FLYER`, D90 to D92). It walks on two legs, uses its wings as arms on the ground, and
flies on the server-driven flight state (`movement.mode: "flyer"`, see BOSS_JSON.md). Vaelith (`storm_wyrm.py`, with its clips in
`storm_wyrm_clips.py`) is the first boss made from it.

```
python tools/blender/make_boss.py winged_template                    # a plain slate wyvern: export, gates, silhouette, preview
python tools/blender/make_boss.py storm_wyrm --ship . --as encounter:storm_wyrm
```

### The rig (rig_contract.FLYER)
- **Required bones:**
  - root, body (the pelvis), chest, neck, head, tail;
  - per side: wing (the humerus), wing_fore, wing_tip (the wrist, with a thumb claw), leg, shin, foot.
- **Optional bones:**
  - jaw, core (a glow point on the chest);
  - neck_2 and neck_3 (the head hangs on the last neck bone);
  - tail_2 to tail_6;
  - per side, fingers 1 to 4 and five membrane bones: one per finger, one on the forearm, one on the upper arm.
- **The contract's checks** (on top of the usual idle / walk / hit / death / phase_enter set):
  - `air_loops`: `hover` and `fly` must exist and loop;
  - `flap_pairs`: the hover must beat both wings together;
  - `walk_pairs` and `feet`: as for the biped, the walk gate measures the stride and reports blocks/s.
- **Axes:** the creature faces -z; its right is -x; 16 units = 1 block at model scale 1.0. Wing signs: +z lifts, +y sweeps back,
  +x pitches the leading edge down.

### What a new winged boss reuses
- `build_wyvern(M, roles, dims=DIMS, hooks)` builds every contract bone with its geometry:
  - a pelvis and chest from bevelled tubes, the neck chain, head and jaw;
  - digitigrade legs, the tail chain;
  - wings whose membranes are rows of 1-unit strips with a scalloped edge, each membrane on its own bone, so a clip folds it by
    scaling its depth while the fingers close.
  - The boss's look comes from:
    - `roles` (which style paints scale / belly / membrane / bone / eye);
    - `DIMS` (every proportion in one dict);
    - `hooks` (a function per bone that adds horns, frills, plates or a tail blade).
- Wing pose builders: `wing(spread, lift, sweep, pitch, elbow, wrist, fan, twist)` and `wings(right=..., left=..., **both)`. They
  move every finger and membrane of a wing as one; `mirror_pose`; `slerp_euler` for blends without flips.
- Floors: `wing_floor` and `body_floor` keep the wings and body above the ground in the ground clips.
- `plain_styles()` gives a neutral palette to start from.

### Clips a flyer needs (how Vaelith does them; copy `storm_wyrm_clips.py` as the start)
- **Ground loops:** `idle` and `walk`, with the feet locked.
  - Set the JSON's `animations.walk_speed` to the gate's blocks/s, or the feet slide.
- **Air loops:**
  - `hover`: a fast open downstroke and a slower, folded upstroke (`flap()`), plus `bob()`, which lifts the body on each
    downstroke;
  - `fly`: one deep beat, a glide on raised wings, the wings rising again.
  - Air clips float at the hover height (`ground=AIRW`), with the dangling legs on springs.
- **Transitions:**
  - `takeoff`: crouch, spring, first beats, climb;
  - `land`: flare, reach, touchdown at a third (the server's impact frame), absorb, fold.
  - Their lengths must match the JSON's `movement.takeoff_ticks` / `landing_ticks`.
- **Air variants (D95):** an ability clip X made for the air is named `X_air` (and `X_air_windup` / `X_air_release` for a pair).
  - The fight plays `X_air` instead of `X` while the boss flies.
  - Hits, deaths and phase entries need `hit_air`, `death_air` and `phase_enter_air` (the air death falls and lies on the ground).
- **Springs:** the neck to the jaw, the tail, the wing tip and the fingers (and the legs in the air) give overlap for free;
  `MK.base_state` makes every clip start from its base loop's settled springs.

### Checks before shipping
- `make_boss.py` runs the gates: rig contract, loops close, feet on the ground, air loops, flap pairs, walk speed.
- Look at her in the real client, not only in Blender stills:
  - `tools/blender/ingame_reel/storm_wyrm_reel.py . OUT [--focus]` builds the reel datapack. `--focus` gives each clip its own close
    three-quarter, side and below cameras.
  - `storm_wyrm_process.py frames reel.json final FFMPEG [--full]` makes the video and contact sheet.
- Watch for:
  - a wing tip under the ground in the ground clips;
  - a beat that has no weight (check `bob` from the side);
  - value contrast from below and at night. Players mostly see a flyer from underneath: give her a pale belly, lighter membranes and
    something that glows.
