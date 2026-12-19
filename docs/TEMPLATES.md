# Boss templates: a new boss from a template

Encounter ships three body templates. A template is four things that work together:

1. **A rig contract** (`tools/blender/rig_contract.py`): the bone names and parents every boss of that body type uses. Hitbox
   parts, climb grips and the fight's clips find bones by these names, so a boss built on the contract works with the fight code
   as it is.
2. **A template script**: the skeleton, a blockout model and the standard clips. You copy it or import it.
3. **The quality gates** (`tools/blender/gates.py`, run by `make_boss.py`): about 50 checks covering the rig, texture, ground
   contact, foot slip, gait, loops and the windup-to-release seam. A model that fails a gate is not installed or shipped.
4. **The fight file** (`data/<ns>/encounter/boss/<id>.json`, see `docs/BOSS_JSON.md`): the clips are named after the
   abilities that play them.

| Body | Contract | Script to start from | Finished examples |
|---|---|---|---|
| Biped (knights, giants, golems) | `BIPED` | `biped_template.py` (+ `biped_kit.py`) | `hollow_king.py` (0.5, large), `gravewarden.py` (0.6, small) |
| Quadruped (beasts, wolves, mounts) | `QUADRUPED` | `quadruped_template.py` | `ironhide_behemoth.py` (0.6, large), `ash_warg.py` (0.6, small) |
| Winged (dragons, wyverns) | `FLYER` | `winged_template.py` | `storm_wyrm.py` (0.7, Vaelith) |

Everything runs with plain Python 3 and numpy. The renders need Blender 4.5, and nothing needs Blender to be open.

---

## The steps (all three bodies)

1. **Copy a script.** Copy the template or the finished example nearest to your idea to `tools/blender/<your_id>.py` and set
   `META["id"]`. The id becomes the model id (`encounter:<your_id>`) and the file names.
2. **Change the shape, the colours and the motion numbers.** The sections below say where each one lives.
3. **Run the gates and look at the result:**

   ```
   python tools/blender/make_boss.py <your_id> --strips side,front34
   ```

   This writes `tools/blender/out/<your_id>/`:
   - the 4 model files;
   - `<id>_gates.md`, every check with PASS or FAIL;
   - `<id>_silhouette.png`, the black-shape test;
   - `<id>_preview.png`, a key pose of every clip;
   - `<id>_strips_side.jpg` and `<id>_strips_front34.jpg`, every clip every 0.1 s.

   Read the strips, not just the gates. The gates catch broken things; the strips show weak motion.
4. **See it in the game while you work:**

   ```
   python tools/blender/make_boss.py <your_id> --install runs/client
   ```

   This copies the files into the client's `encounter_models` folder. Then run `/encounter_models reload` in game: GeckoLib
   reloads them, so no restart is needed.
5. **Ship it:**

   ```
   python tools/blender/make_boss.py <your_id> --ship .
   ```

   This copies the model, animation and textures into `src/main/resources/assets/encounter/...`, and the geo and animation
   files into `data/encounter/encounter/rig/`. The rig copy is how the server knows where the bones are for hitbox parts and
   climb grips. Shipping is refused while a gate fails.
6. **Write the boss JSON.** See "The boss JSON" below.
7. **Test it:**
   - a JUnit data test: the JSON parses, every clip it names is shipped, and every windup is as long as its telegraph;
   - a GameTest: it spawns with its rig, and its phases do what they say.

   `WargDataTest` and `WargGameTests` are about 120 lines together; copy them.
8. **Prove it in the real client:**
   - The in-game reel plays every clip, twice, plus a slow-motion pass of the attacks:
     `tools/blender/ingame_reel/build_reel_quad.py REPO OUT <your_id>` for a quadruped, `build_reel.py` for the King. The
     reel README describes the recording.
   - Write a sounds list, `docs/sounds/<id>_SOUNDS.md`, with the frames from
     `python tools/blender/sound_cues.py tools/blender/out/<id> <id> jaw tail head`.

The bar every clip must meet is `docs/ANIMATION_QUALITY.md`: anticipation, weight, overlap, arcs, settle, and readable
telegraphs.

---

## Quadruped: `quadruped_template.py`

### What the template gives you

- **The skeleton.** `skeleton(M, DIMS, tail_segments=4, ears=True, back=False)` creates all 18 required bones plus the
  optional ones: up to 6 tail segments, ears, and a `back` bone for a saddle or tower.
- **Motion that stays on the ground.** Every foot is an IK target: a planted foot does not slide or sink, and the gates measure
  it. The tail, jaw, ears and anything hanging are spring chains that lag, overshoot and settle on their own. You never key
  them.
- **Clip builders**, each taking your `Params`:
  - `idle_act`: breathing, a weight shift, looking round, ear flicks, one hind foot shifted;
  - `walk_act`: a four-beat lateral walk;
  - `run_act`: a trot;
  - `hit_act`;
  - `death_act`: the front knees buckle, the hind legs fold, it rolls on its side;
  - `rear_act`: a phase entry that rears and roars;
  - `charge_acts`: the full charge pair, with dig-in, rocking pre-load and gallop.
- **Abilities as Acts.** An ability is a pair of `Act`s, each a body function plus a feet function. `Q.bake(rig, acts,
  chained=True, base=base)` bakes them so that the windup's last frame is the release's first frame. The gates check that seam.

### What to change

| You want | Change | Where |
|---|---|---|
| **Proportions** (long legs, a deep chest, a short neck) | the pivots in `DIMS`: `body` (hips), `chest`, `neck`, `head`, `jaw`, `ear`; per end, `front` and `back` each have `x` (half the track width), `hip`, `knee` and `ankle` as (height, z); `tail`, `tail_step`, `tail_drop` | `DIMS = dict(T.DIMS, ...)` |
| More or fewer tail segments | `tail_segments=` (1 to 6) | `T.skeleton(...)` |
| **The shape** | the cubes in `build_model()`: `bone.box(style, centre, size)`. Sizes must be whole units, and every cube must touch another (both are gates). | `build_model()` |
| **Armour** you can break | cubes on their own bone (`M.bone("front_right_plate", "front_right_shin", pivot)`), plus a `parts` entry with `hp` on that bone in the JSON. A broken part can hide its bone (`hide_bone`). | model + JSON |
| **Colours** | `STYLES`: each style is 5 tones, dark to light (index 0 to 4), plus a kind (`dark`, `metal`, `trim`, `cloth`, `glow`) and an optional painter `f(w, h, face, rng) -> tone index per texel`. `glow` styles go into the glowmask (they shine at night). Keep the value contrast high: the lightest tone of hide or fur near `#c0b8a8`, not near black. | `STYLES` |
| **Gait timing** | `Params`: `walk_period`, `walk_stride`, `walk_duty`, `walk_lift`; the same `run_*` set; `idle_period`, `bob`, `roll`, `head`, `tail_rest` | `class Params(T.Params)` |
| **Size** of a smaller or bigger beast | `Params.size`: the template beast is 1.0 (chest pivot at height 42). It scales how far parts move in the template's clips (how far the chest drops in death), so a small beast's body does not come apart. | `Params` |
| **Ability timing** | the windup's length in seconds = the JSON telegraph / 20. Keep one table, `WIND = {"pounce": 0.8}`, and use it in both places. | your Acts + JSON |
| The phase entry | alias a clip: `K.Clip("phase_enter", c.length, False, c.pose)`, or use `T.rear_act` | `build()` |

### Worked example 1: the Ash Warg (`ash_warg.py`, small and fast)

The Warg was built to prove the template: a big lean wolf mini-boss with no tower and no armour to break, a pounce and a
howl. `ash_warg.py` is the whole of it. Model, colours, numbers, reel settings and two abilities come to 363 lines (351 when first built), a quarter of them docstrings and comments.

- **Skeleton.** It overrides only the pivots: a lean body (hips at 28, chest 30, track width ±6, legs 28 tall), 4 tail
  segments of 8 units, ears. It uses `T.skeleton` and `T.make_rig(M, stand=-2.0)` unchanged.
- **Look.** 89 cubes in 9 styles (83 when first built; the ruff got its tufts in C131):
  - fur, a charcoal saddle, pale belly and muzzle, paws, nose, teeth, mouth;
  - two glow styles: ember eyes and cinders down the spine, in the ruff and at the tail tip.
- **Numbers.** `Params`: walk 1.05 s, stride 22; run 0.5 s, stride 30; tail carried low (-38°); `size = 0.68`. The gates
  measured 2.05 blocks/s walking and 8.36 running, and those numbers go into the JSON.
- **Clips.**
  - Unchanged from the template: `idle`, `walk`, `run`, `hit`, and `death` (3.6 s).
  - New: `pounce_windup`/`_release` and `howl_windup`/`_release`, each pair about 60 lines.
  - `phase_enter` is an alias of `howl_release`.
- **Fight.** `data/encounter/encounter/boss/ash_warg.json` has 360 health and two phases.
  - **hunt:** a pounce (`leap` at the target, telegraph 16) and a howl (`effect`: slowness in 12 blocks).
  - **frenzy (40 %):** 30 % faster; the howl now summons two wolves (`summon`).
- **Tests.** `WargDataTest` (2 JUnit) and `WargGameTests` (2 GameTests).
- **Proof.** `docs/models/ash_warg/`: reel, contact sheet, strips, preview, gates, and `docs/sounds/ash_warg_SOUNDS.md`.
- **What the Warg taught the template:**
  - `Params.size` was added. The template's death clip moved the chest a fixed 13 units, which pulled a wolf's chest off its
    loins.
  - `build_reel_quad.py` was generalised to take the model as an argument and read the model's own `REEL` settings.

  Both changes keep the Behemoth's output byte-identical.

### Worked example 2: the Ironhide Behemoth (`ironhide_behemoth.py` + `behemoth_clips.py`, large and climbable)

- **Model.**
  - Its own `DIMS`: a 6-segment tail and a `back` bone for the tower.
  - 39 bones and 372 cubes, with spring chains on the tower, the hanging chains and the banner
    (`T.make_rig(M, chains_extra())`).
  - Breakable greaves on their own bones.
- **Clips.**
  - Six abilities: charge (the template's `charge_acts`), stomp, tail sweep, roar, shake and gore.
  - Two phase entries.
- **Fight.** 12 parts, 13 climb grips and three phases (`docs/VERSION_0.6.md`, D80 to D86). Read it when your beast is meant
  to be climbed or to have armour that breaks.

---

## Biped: `biped_template.py`

- **Bones.** The contract's 15 required bones: `root`, `hips`, `torso`, `head`; each arm has `arm`, `forearm`, `hand`;
  each leg has `leg`, `shin`. Optional bones: `neck`, `jaw`, `*_foot`, `*_item` (the weapon or shield: swap the item and keep
  the clips), `cape`, `core` (the usual weak point).
- **Start from** `gravewarden.py` (about 320 lines, every part labelled 1 to 7). Copy it and change it. `biped_template.py`
  also keeps the blockout knight (the rig tests' fixture) with its own simple clips; do not start from those.
- **The motion kit** (`biped_kit.py`, 0.6): what the Hollow King's clips are made with, moved out of his script so every biped
  shares it:
  - poses as `{bone: (rx, ry, rz, px, py, pz)}` offsets (`V`, `addp`, `mixp`), eased key tracks (`track`), layers (`tremble`,
    `twitch`, `hitch`, `lift`, `env`);
  - `bake()`: flat feet, the foot lock, the head lagging the body (and any other bone you name: the halberd's head trails the
    arms), hanging parts on damped springs (`Spring`: a loincloth, rags, a jaw), chained across a windup and its release and
    blended back into the idle's at the end of every one-shot.
- **The clip builders** (`biped_template.py`, 0.6): give a stance pose and a `Params`, get the clips:
  - `idle_act`: two breaths a loop, a slow weight shift from foot to foot, one glance aside, the item drifting;
  - `walk_act`: planted feet, heel strike and toe-off, hip sway and rise, the chest's counter-turn, the free arm swinging, the
    item bouncing after each step;
  - `hit_act`, and `death_act` (recoil, a catching step, the knees buckle, kneel, a last look up, slump: give it the model's own
    kneel and slump poses);
  - `strike_acts(name, base, wind, contact, follow, ...)`: a windup and release from three key poses, with anticipation (a small
    move the other way and a knee dip), the load held as the tell with a strain tremble, contact on the seam (or a loaded
    windup for a leap or a dash), follow-through, and a settle that overshoots and returns to the stance. Options: a catching
    step, a custom recovery, extra layers.
- **Key poses.** Holding a weapon means the hand and the weapon's point must land where you want them. Do not hand-tune 7 arm
  angles: give `KEY_TARGETS` (body angles, hand point, weapon point, roll, two-handed) and run `pose_solver.py <model>`; paste
  the `KEY` it prints.
- **Proportions and shape.** The pivots and cubes are in `build_model()`. The gates' walk-speed and ground checks tell you if the
  walk slides.
- **Colours.** `STYLES`, as for the quadruped. The King adds painters per style (`plate`, `gilt`, `robe`, ...) and a 2x
  texture (`Model(..., tex_scale=2)`) for a sharper look at its 1.5 scale.
- **Timing.** Every windup clip's length is the telegraph / 20, the same rule as for the quadruped.

### What to change (a biped)

| You want | Change |
|---|---|
| Taller, thinner, bulkier | `build_model()` pivots and cubes; `HIP_Y`. Longer legs need a smaller `Params.dip_gain` (the knee bend that reads) |
| A walk with character | `Params`: `walk_period`, `walk_thigh` (sets the speed: copy the gates' `walk_blocks_per_s` into the JSON's `walk_speed`), `walk_knee`, `sway`, `item_bounce` |
| One-handed or two-handed | `Params.free_arm` (`"left"` swings it; `None` keeps both hands on the weapon); `KEY_TARGETS`' two-handed flag |
| Hanging cloth, chains, a loose jaw | `SPRINGS`: one `B.Spring(bone, parents, Hz, damping, lim=, lo=)` each; lower Hz swings slower |
| An ability | Three solved key poses (wind, contact, follow) and one `T.strike_acts(...)` line; the windup's length is `WIND[name]` = telegraph / 20 |
| A different tell | `strike_acts(hold=, load=, strain=, wind_layers=...)`: how long and how hard the held pose strains (the Gravewarden adds a bone rattle) |
| A heavy weapon's arc | `strike_acts(strike=((0.91, ARC_POSE, "in"),))`: in-between keys on the strike, so the swing passes through them instead of cutting straight to the contact |
| Colours | `STYLES` and their painters |

### Worked example 1: the Gravewarden (`gravewarden.py`, small, two-handed)

- A skeletal halberd-bearer, 4.2 blocks tall and thin, at scale 1.0: 22 bones and 66 cubes in 7 styles; `gravewarden.py` is
  320 lines including the solved poses. Its warden look (crown of nails, grave-cloak, rusted scraps, soul-lit eyes, a crescent
  halberd) came in a second pass (C134): 19 cubes and 40 lines.
- Every clip comes from the builders: `idle_act`, `walk_act` and `hit_act` from the stance, `death_act` from its kneel and
  slump, and two `strike_acts`:
  - the sweep (`cleave`, 180°, telegraph 20): coil with the halberd high over the right shoulder, cut across, the left foot
    steps;
  - the chop (`shockwave`, telegraph 24): raised behind the head and held, down into the ground on the seam, the blade sticks,
    then is wrenched out.
- Its own code is a bone rattle layer (the tell) and a short phase entry. Springs: the grave-cloak, the two loincloths and the
  jaw.
- The chop's downswing has an in-between key (`strike_acts(strike=...)`): overhead, the halberd out ahead at head height, the
  ground, so it arcs over 4 frames instead of cutting in 2.
- Fight file `gravewarden.json`: phases `watch`, then `risen` at 50 % (20 % faster; the chop also raises 2 skeletons, at most
  twice).
- What it taught the kit:
  - a spring behind the legs needs a lower limit (`Spring.lo`): with only an upper one, the back cloth hung dead still;
  - a polearm needs two grips: the left hand cannot reach a forward grip when the shaft swings across the body, so the attacks
    hold it near the butt.

### Worked example 2: the Hollow King (`hollow_king.py`, large)

- 32 bones and 260 cubes, scale 1.5.
- 41 clips: the standard set, three phase entries, eight ability pairs, and chest-open variants for phase 3 (a phase's own
  `animations` swap its idle, walk and hit).
- A cape on a damped spring, pendulums on the tabard and chains, and solved key poses for the sword grip (`pose_solver.py`).
- Fight file `hollow_king.json`; the decisions are D60 to D79 in `docs/VERSION_0.5.md`.
- He imports `biped_kit` (the kit was cut out of his script in 0.6; his export stayed byte-identical). His idle, walk and
  abilities are his own versions of what the template's builders now do (hollow variants, hitches, a chest that opens), so he
  is the example of going past the builders, not of using them.

---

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

---

## The boss JSON (all bodies)

Full reference: `docs/BOSS_JSON.md`. The parts a template boss always needs:

```json
{
  "name": "The Ash Warg", "health": 360, "armor": 4, "speed": 0.3,
  "model": { "type": "geckolib", "id": "encounter:ash_warg", "scale": 1.0 },
  "body": { "width": 1.3, "height": 1.9 },
  "animations": { "walk_speed": 2.05, "run": "run", "run_speed": 8.36 },
  "phases": [
    { "id": "hunt", "hp_below": 100, "abilities": [
        { "type": "leap", "animation": "pounce", "at_target": true, "telegraph": 16, "radius": 3, "damage": 9, "weight": 30 } ] },
    { "id": "frenzy", "hp_below": 40, "enter_animation": "phase_enter", "enter_invulnerable": 44,
      "on_enter": [ "attribute @s minecraft:generic.movement_speed modifier add encounter:warg_frenzy 0.3 add_multiplied_base" ],
      "abilities": [ ... ] }
  ],
  "on_reset": [ "attribute @s minecraft:generic.movement_speed modifier remove encounter:warg_frenzy" ]
}
```

- **`model.scale`** is the template's: 1.0 for quadrupeds (16 texels per block), 1.5 for the biped knight.
- **`animations.walk_speed` and `run_speed`** come from the gates' last line (`walk_blocks_per_s`, `run_blocks_per_s`). The
  game plays the walk faster or slower by the boss's real ground speed, so the feet never skate. Run takes over above a speed
  with hysteresis.
- **`"animation": "pounce"`** plays `pounce_windup` for the telegraph ticks, then `pounce_release`. The damage lands when the
  release starts, so the release's first frames are the hit.
- **`enter_invulnerable`** is the phase-entry clip's length in ticks: 2.2 s is 44.
- **`on_reset`** undoes what each phase's `on_enter` changed: speed modifiers, lit blocks. Otherwise a reset boss keeps them.
- **Body size.** `body.width` and `height` are the hitbox. Climbable bosses with hitbox parts on bones need `parts` and
  `climb` (see the Behemoth). A simple beast leaves them out and is hit on its body.

---

## How long it takes

The selling point of a template is how fast a new boss gets from idea to proven in game.

### The Ash Warg (quadruped), from an empty worktree to the reel, by one session

| clock (19 Dec 2026) | step |
|---|---|
| 04:10 | Worktree created from main; read `quadruped_template.py`, the Behemoth's script and its tests |
| 04:11 to 04:13 | `ash_warg.py` written: DIMS, 9 styles, about 80 cubes, `Params`, pounce and howl Acts |
| 04:13 to 04:17 | First gates. Fixed: fractional cube sizes, a head floating 1 unit off the neck. Strips judged: too dark, the death split the body (`Params.size` added to the template), the pounce launch flattened. All gates pass. |
| 04:18 | Shipped (`--ship .`) |
| 04:19 to 04:23 | Boss JSON, `WargDataTest`, `WargGameTests`; `cleanTest test runGameTestServer` green |
| 04:23 to 04:30 | The reel builder generalised to any quadruped; a reel world. Waiting for the client lock (another session's client): TEMPLATES.md and the sounds list written meanwhile. |
| 04:30 to 04:34 | In-game reel, take 1 (lock held 3.5 min) |
| 04:35 to 04:41 | Review: the crouch reads shallow in game. Deepened, re-shipped, `ANIMATION_REVIEW.md` written. |
| 04:41 to 04:45 | Take 2 (lock held 3.4 min); cut, captioned, contact sheet |
| 04:48 | Docs, media, final tests, commit |

**About 40 minutes from an empty worktree to a gated, shipped, tested boss with an in-game reel**, against a 2-hour time box.
About 6 of those minutes were spent waiting for another session's client to free the lock. Of the rest, the machine's own time
is a floor of about 15 minutes:
- each gate and render run takes 1 to 2 minutes;
- the test suite takes about 2.5 minutes;
- each reel recording takes about 3 minutes.

**Honest caveats:**
- The session that built the Warg had built the template and the Behemoth the same night. A map maker new to the kit should
  allow an afternoon the first time, mostly for reading this page and for judging the strips. After that, a beast of this
  size takes an hour or two.
- The Warg is small: 2 abilities, no armour parts, no climbing. Every extra ability pair is roughly 60 lines and one more
  review loop. Breakable parts and climb grips add JSON tuning and their own GameTests (see the Behemoth).

### The Gravewarden (biped), by the same session

This run also built the biped kit and the clip builders it uses, so it covers more than the boss. The clock:

| clock (19 Dec 2026) | step |
|---|---|
| 04:50 | Task received. The King's script read (1413 lines) to find what every biped shares |
| 04:51 to 04:53 | `biped_kit.py`: 19 helpers moved out of `hollow_king.py` by a script (not retyped) plus springs, overlap and `bake()`. The King's export is byte-identical. |
| 04:53 to 04:55 | The clip builders in `biped_template.py` (`Params`, idle, walk, hit, death, `strike_acts`); the knight's export unchanged |
| 04:55 to 04:58 | `gravewarden.py`: model, styles, key targets, Params, clips |
| 04:58 to 05:04 | Poses solved twice (the left grip moved to the butt for the attacks); the first gates (a floating skull) |
| 05:04 to 05:07 | Strips judged: the sweep's tell hid behind his back, so the pose was lifted and re-solved. Boss JSON, `GravewardenDataTest`, `GravewardenGameTests`. Shipped. |
| 05:07 | Tests: the data test caught the back loincloth hanging dead still; `Spring.lo` added. Then green. |
| 05:08 to 05:10 | Reel take 1 (lock held 2.4 min): started after the loop's first marker, unusable |
| 05:15 to 05:18 | Take 2 (lock held 3 min, 140 s recording): loop measured 64.15 s against 64.15 s |
| 05:19 to 05:23 | Media, sounds list, review, this page |

**33 minutes from the task to a documented boss (04:50 to 05:23), and that includes building the kit and the builders it
stands on** (about 5 minutes), a second solver run and a wasted reel take (about 7 minutes). The boss alone, on a kit that
exists, is about 20 minutes of work plus the machine's floor (gates, tests, one recording). The Gravewarden has 2 abilities and
no armour parts, like the Warg; the same caveats apply.

(The same session then fixed the Warg's stiff howl and boxy ruff and re-recorded it: 05:23 to 05:31. Final tests and the
commit: 05:35.)
