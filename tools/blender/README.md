# Encounter boss pipeline (Blender kit, D34)

Scripts that build a GeckoLib boss model from code, check it against quality gates, render a silhouette test in Blender and put
it in the game for judging. It is the improved copy of Fantasia's Blender kit (Ashraf's own code; the originals are kept, unchanged,
in `fantasia_original/` for reference). Encounter never depends on Fantasia: nothing here is used at runtime.

## Quick start

```powershell
# export + gates + silhouette + preview (about 6 s); files go to tools/blender/out/biped_knight/ (git-ignored)
python tools/blender/make_boss.py biped_template

# the same, then copy the 4 files into the game's hot-reload folder as the test_geo boss's model
python tools/blender/make_boss.py biped_template --install runs/client --as encounter:sample_geo
./gradlew runClient -I tools/shots.init.gradle -DencounterScenes=bosses --console=plain   # look at screenshots/encounter_golem_*.png
python tools/blender/make_boss.py biped_template --uninstall runs/client --as encounter:sample_geo

# judging the clips the game cannot trigger yet: idle AND walk become one loop through windup, release, phase_enter, hit, death
python tools/blender/make_boss.py biped_template --showcase --install runs/client --as encounter:sample_geo

# gates alone, on any exported model (also one made by hand in Blockbench)
python tools/blender/gates.py <folder> <id> --body biped --scale 1.5 --glow-bones head,core
```

Needs Python 3 with numpy (Blender's bundled one works: `"C:/Program Files/Blender Foundation/Blender 4.5/4.5/python/bin/python.exe"`)
and Blender 4.5 for the renders (`BLENDER` environment variable if it is elsewhere). In a running game, `/encounter_models reload`
picks up a new install in about a second (C18).

## Files

| File | What |
|---|---|
| `encounter_kit.py` | Model (bones, cubes, styles), box-UV atlas and painter, clips (pose functions sampled into keys, optional ground lock), GeckoLib export, forward kinematics identical to GeckoLib's renderer, PNG read/write. Pure Python + numpy. |
| `rig_contract.py` | Bone names per body type (biped and quadruped in use; flyer reserved), the standard animation set, limits, the quadruped's gaits. |
| `gates.py` | Quality gates on the exported files. Exit 1 on a FAIL. |
| `blender_view.py` | Blender: silhouette sheet and textured pose preview, built from the exported files. |
| `make_boss.py` | One command: export, gates (writes `<id>_gates.md`), renders, install / uninstall, and `--ship REPO [--as ns:id]` (copies the four files into `assets/` and geo + animation into `data/<ns>/encounter/rig/`; refuses on a gate FAIL or with `--showcase`). `--strips side,front34` renders filmstrips (every 0.1 s) of each clip, `--clips a,b` limits them (0.6). |
| `biped_template.py` | The biped rig and a blockout of the 2.5x armoured knight-king, with the full animation set. |
| `hollow_king.py` | The Hollow King (`encounter:hollow_king`, 0.5 flagship): 260 cubes on 32 bones, its own painters (`Style(..., painter=f, steps=2)`) on a 2x texture (`Model(..., tex_scale=2)`), solved key poses, cape spring, pendulums (tabard, belt chain, crown pendants), head overlap, hollow variants, 41 clips (C76). |
| `quad_kit.py` | Quadruped motion (0.6, D81): two-bone leg IK with sole tilt about toe or heel, a gait generator (stance at ground speed, Hermite swing), spring chains (tail, jaw, ears, anything hanging), floor clearance, `Act`s baked into clips, `foot_slip`. |
| `quadruped_template.py` | The quadruped rig (`skeleton`), a 36-cube blockout, `Params`, and clip builders (idle, walk lateral sequence, run trot, hit, death, rear, the charge pair). A new beast = a model + `Params`. |
| `ironhide_behemoth.py`, `behemoth_clips.py` | The Ironhide Behemoth (`encounter:ironhide_behemoth`, 0.6 flagship): 39 bones, 372 cubes, a 6-segment tail, a tower on its back with spring-driven tower, chains and banner, and 22 clips. |
| `ash_warg.py` | The Ash Warg (`encounter:ash_warg`, 0.6): the quadruped template's second beast, a lean wolf mini-boss in one file (24 bones, 89 cubes, pounce and howl). The worked example in `docs/TEMPLATES.md`. |
| `biped_kit.py` | The biped motion kit (0.6): poses, eased tracks, layers, flat feet and foot lock, overlap, springs, `bake()`. Cut out of `hollow_king.py` (his export is byte-identical); `biped_template.py`'s clip builders (`idle_act`, `walk_act`, `hit_act`, `death_act`, `strike_acts`) stand on it. |
| `gravewarden.py` | The Gravewarden (`encounter:gravewarden`, 0.6): the biped template's second boss, a skeletal halberd-bearer built from the clip builders (22 bones, 66 cubes, sweep and chop). The biped worked example in `docs/TEMPLATES.md`. |
| `blender_strip.py`, `strip_sheet.py` | Filmstrip renders and the labelled sheet (used by `--strips`). |
| `seam.py` | `python seam.py OUT_DIR ID ABILITY`: which bones break a windup -> release seam. |
| `sound_cues.py` | `python sound_cues.py OUT_DIR ID [bone...]`: per clip, the frame each foot lands and where a bone moves fastest (for the sounds list). |
| `ingame_reel/` | Every clip played in the real client, recorded and cut into a captioned video and a contact sheet (`build_reel.py` + `process.py` for the King, `build_reel_quad.py REPO OUT [model]` (quadruped or biped) + `process_quad.py` for any quadruped). |
| `pose_solver.py` | `python pose_solver.py MODEL [KEY...]`: solves arm/forearm/item rotations so the sword grip and point (and the left hand on a two-handed grip) reach the targets a model lists in `KEY_TARGETS`; prints a `KEY = {...}` block. |
| `fantasia_original/` | Fantasia's `boss_kit.py` and `boss_stage.py` as they were (reference only; they import bpy and Fantasia's staff kit). |
| `../../docs/models/biped_knight/` | The template's exported files, gate report, silhouette and preview, kept in git. |
| `../../docs/models/hollow_king/` | The King's exported files, gates, silhouette, preview and in-game shots. |
| `../../docs/models/ironhide_behemoth/` | The Behemoth's gates, silhouette, preview, filmstrips, the in-game reel, contact sheets and `ANIMATION_REVIEW.md`. |

A new boss is a new script with `build()` returning `(model, clips, META)`; copy `biped_template.py` and keep the bone names.

## Conventions (checked against GeckoLib 4.9.6's loader and renderer)

- Units are Blockbench/Bedrock model units, written 1:1 into the `.geo.json`: **16 units = 1 block** before the boss JSON's
  `model.scale`. y up, the creature **faces -z**, its **right side is -x** (`right_arm` pivot x < 0). Cube origins and bone pivots
  are absolute model coordinates, as in Blockbench.
- Rotations in degrees, in the file's convention: on a hanging limb **negative x swings it forward**; on an upright bone (torso,
  head) negative x leans back; positive z lifts the right arm outward (the left arm needs negative z). GeckoLib itself mirrors x and
  negates the x and y rotations when it loads (`BakedModelFactory`), then rotates Z, Y, X about the pivot (`RenderUtil`);
  `encounter_kit.fk` repeats that exactly.
- Animation names are **bare**: `idle`, `walk`, `slam_windup`. Encounter's `BossEntity` asks GeckoLib for `idle` and `walk`.
- Texture: box UV (one `uv: [u, v]` per cube, the Minecraft layout), one texel per model unit, whole-unit cube sizes. The
  glowmask is `<id>_glowmask.png`, the name GeckoLib's `AutoGlowingTexture` looks for.

## Rig contract

Every model of a body type uses these bone names and parents, so animations, hitbox parts on bones (D32), climb points (D31) and
the later animation editor can rely on them. Extra bones are allowed (armour plates, crown, cape); renaming contract bones is not.

**Biped (in use).** `root` (at the feet, owns everything) > `hips` > `torso` > `head`; `torso` > `right_arm` > `right_forearm` >
`right_hand`, the same for `left_`; `hips` > `right_leg` > `right_shin`, the same for `left_`.
Optional, with fixed parents if present: `neck` (torso), `jaw` (head), `right_foot`/`left_foot` (shin), `right_item`/`left_item`
(hand: the weapon or shield, so a boss can swap weapons and keep its animations), `cape` (torso), `core` (torso: the usual weak
point; give it glowing texels).

**Quadruped (in use, 0.6).** `root` > `body` > `chest` > `neck` > `head`; `chest` > `front_right_leg` > `front_right_shin` >
`front_right_foot` (and `front_left_`); `body` > `back_right_leg` > `back_right_shin` > `back_right_foot` (and `back_left_`);
`body` > `tail`. Optional: `jaw`, `right_ear`/`left_ear` (head), `tail_2` to `tail_6`, `back` (on `body`: saddles, towers, climb
points), `core`. Extra clip: `run` (a trot; the boss JSON's `animations.run_speed` turns it on). Gates: four feet planted in idle,
walk and run; walk is a lateral sequence, run a trot.

**Flyer (slot, draft, for the wyvern in 0.7).** `root` > `body` > `chest` > `neck` > `head`; `chest` > `right_wing` >
`right_wing_tip` (and `left_`); `body` > `right_leg`, `left_leg`, `tail`. Optional: `jaw`, `tail_2`, `tail_3`, `core`, `*_shin`.

The flyer draft is names only: it is confirmed (or changed, then fixed here) when that boss is built.

## Standard animation set (D33)

| Name | Loop | Notes |
|---|---|---|
| `idle` | `true` | must move (breathing) and loop seamlessly; feet stay on the ground |
| `walk` | `true` | legs swing in opposite phase (at least +-10 deg); the planted foot stays on the ground (use `lock="hips"`) |
| `hit` | `false` | short flinch, returns to the idle stance |
| `death` | `"hold_on_last_frame"` | the body stays above the ground (no sinking more than 6 units) |
| `phase_enter` | `false` | the phase-change roar; returns to the idle stance |
| `<ability>_windup` / `<ability>_release` | `false` | always a pair, at least one per boss. The windup lasts the ability's `telegraph`; its last pose equals the release's first pose (no pop when the attack lands). |

The template's pair is `slam_windup` (1.0 s = telegraph 20 ticks) and `slam_release` (0.7 s). Encounter does not play anything but
`idle` and `walk` yet: triggering the others from abilities, phases and death is the 0.4 code work (D33; note in `docs/VERSION_0.4.md`).

## Quality gates (`gates.py`)

| Gate | Why |
|---|---|
| rig: required bones, parents, unique names, right is -x | the contract; a mirrored build swaps every left/right animation |
| count: bones, cubes | per body type (biped 64 / 400): render cost with several bosses in view |
| texture: size matches geo, powers of two, at most 1024 | a mismatch stretches the texture in game |
| texture: UVs inside, no shared texels, faces painted | box-UV nets must not overlap or fall off the sheet |
| texture: texel density | 8 to 32 texels per block **in game** (after the model scale), the same everywhere: crisp, no mixed resolutions. `Model(tex_scale=2)` paints 2 texels per box-UV unit (the PNG is 2x the geo's texture size, which GeckoLib accepts) and counts as 2x density |
| glowmask: present, same size, on the model, on the named bones | weak points and eyes must glow (`--glow-bones head,core`) |
| geometry: no zero-size cubes, whole-unit sizes | box UV floors fractional sizes; zero-size cubes are invisible or flicker |
| geometry: no floating parts | every cube touches the rest of the body in the rest pose (0.25 unit tolerance) |
| pose: feet on the ground, height in game | lowest point at y 0; height at the given scale within the body type's range |
| geo: visible bounds | cover the model |
| anim: the standard set, loop modes, bare names | a missing or wrongly named clip silently never plays |
| anim: loops cleanly, windup -> release continuity | the first and last keys of a loop match; no pop between the pair |
| anim: ground during idle / walk / death | the lowest point stays in range while it plays (forward kinematics) |
| anim: walk swing, idle breathes, rotation sanity | the legs really move, idle is not frozen, no 360-degree slips |
| anim: walk ground speed (info) | blocks per second the feet cover; match it to the boss's real speed or the feet slide (the template: 3.0, measured boss 2.9) |

## Silhouette test (`<id>_silhouette.png`)

The idle pose filled black on light grey, orthographic: front, right side, back three-quarter and a "far" view (the front shape
shrunk to about 40 pixels tall, roughly 30 blocks away, then enlarged). It must read as the creature with no texture: head, weapon,
limbs. `blender_view.py` also prints the front fill ratio (area / bounding box): near 1.0 is "a pile of blocks" (Orogen's problem
in the Fantasia study); 0.35 to 0.75 is typical. This is judged before texture work; the final judge is the game.

## Improvements over Fantasia's kit, and why

1. **Silhouette test for every model**, in the idle pose, with a far view and a fill ratio (study lesson 1: Orogen read as a pile of
   blocks, and more detail would not fix a shape problem).
2. **Judge in the game**: `--install` writes straight into `encounter_models` (hot reload) and the harness screenshots it; the
   Fantasia bosses were judged only in Blender renders with bloom (lesson 2) and none ever reached the game.
3. **Rig contract per body type**, so 20 or so bosses reuse three rigs and their animations (Fantasia: every boss had its own names).
4. **The standard animation set, checked**: Fantasia's sets had no walk and no death, and their clips were cut out of one long
   showcase timeline, so loops did not close. Here every clip is a function of time; a loop's last key equals its first by
   construction and the gates check it, plus windup/release continuity and ground contact.
5. **Quality gates before export**, on the exported files: counts, texture size and texel density, glowmask, floating and zero-size
   parts, required animations.
6. **Bugs fixed that would have shown in game**: Fantasia exported clips as `animation.<boss>.<clip>`, a name Encounter never asks
   for (nothing would animate); it built at 8 model pixels per block but wrote them as 16 per block (the game model would be half
   the Blender size); its face-UV orientation and x mirroring were marked "not yet checked". Here units are 1:1, names are bare, the
   axis conventions come from GeckoLib's source and are confirmed in game (CHANGE.md C40).
7. **Box UV** (the Minecraft / Blockbench layout), so a model can be repainted by hand in Blockbench; Fantasia's hand-packed per-face
   UV could only be repainted by re-running the script.
8. **Ground lock** for clips (`lock="hips"`): the planted foot stays on the ground whatever the leg angles (caught by the gates on
   the first try: the hand-tuned walk sank 2 units).
9. Pure Python core (no bpy) so gates and export run anywhere; Blender only renders.

Kept from Fantasia: cubes on bones described in code, the 5-colour palette styles and the per-face painter (metal sheen, lit top
edge, dark lower edge; fewer kinds), pixel-art overlays for faces (the visor), easing helpers (`ss`, `eo`, `lerp`).

## Not covered yet

- The glowmask is exported and checked, but Encounter's `GeoBossRenderer` has no `AutoGlowingGeoLayer`, so it does not glow in game
  yet (one line of client code; note in `docs/VERSION_0.4.md`).
- Per-face texture orientation inside a face (which way u runs) is not confirmed: the template's face details are symmetric on purpose.
- Animations other than `idle` and `walk` cannot be seen in game until 0.4 plays them; they are checked by the gates and the preview only.
- Silhouettes are judged in Blender's flat render; the in-game check is by day only so far (the harness has no night scene yet).
