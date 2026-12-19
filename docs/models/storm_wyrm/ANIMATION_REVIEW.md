# Vaelith: animation review in the real client (0.7, C157)

**How it was judged:** every clip played by GeckoLib in the real client (NeoForge 1.21.1). The model was built with `idle` and `walk`
replaced by one 216 s "reel" loop (`tools/blender/ingame_reel/storm_wyrm_reel.py`). Each clip plays twice; the air clips are raised 3
blocks, and take-off, landing, dive, crash and the air death move that height the way the entity does. A slow-motion pass of the attacks
at 0.25x follows. The camera is a fixed three-quarter front-right side view, 21 blocks out. The recording was cut with
`storm_wyrm_process.py`: title cards, captions, and a contact sheet with start, key pose and end per clip. Seven frames per clip were
then judged frame by frame.

Files:
- `storm_wyrm_clips_ingame.mp4`: take 2, 4.4 min.
- `storm_wyrm_clips_contact_sheet.jpg`
- `review_before_after.jpg`: take 1 against take 2 for the clips that changed.

## Take 1: what was wrong (honest list)
1. **Wings swung down through the body and the ground whenever they opened or folded.** This is the worst problem, and it shows in
   phase_enter, gust, shake, takeoff, crash and land. The fold was a straight blend of Euler angles from the open wing to the folded one,
   and the key tracks blended Euler angles too. Halfway through, the forearm hung straight down: the wing dropped 87 units (5.4 blocks)
   below the shoulder. In game the membrane flashed under the body like a dropped sheet.
2. **Ground downbeats went into the ground.** The gust's downbeat sent the tips 6 blocks deep, the crash slam 7, and the landing brake
   2. With a 24.7-block span and the shoulder only about 3 blocks up, a wing standing on the ground can't beat much below -15 degrees.
   On top of that, the springs on the wing hand overshot every fast stroke by another 1 to 4 blocks.
3. **Both deaths lay on the side with mirrored wings.** One wing stood 11 blocks up like a pole. The other went 7 blocks into the
   ground, which propped the whole body up off it.
4. **Head and tail went into the ground**:
   - the head in phase_enter's crouch, the bite and the crash slam (up to 3 blocks deep);
   - the tail tip after the landing touch (4.5 blocks);
   - in takeoff's first frame the tail started from the hover's spring state, so it was bent down into the ground.
5. **The crash's feet-on-ground blend started too early**, while she was still nose-down in the dive. The foot lock planted her feet,
   so her head and wings went under.
6. **The hover downstroke hung the wings almost straight down** (-50 degrees, with the body pitched up 22). From the side it read as
   limp, not as a power stroke.
7. The camera cut off the raised wing tips in the air clips.
8. Gates passed throughout. Their ground check only covers the feet, so none of 1 to 5 showed up in the gates.

## The fixes
- **The fold path** (`winged_template.wing`):
  - The humerus turns from open to folded along the shortest rotation (a quaternion slerp, stepped so the Euler branch stays continuous).
  - It rises 30 degrees halfway, so folding lifts the wing over the back.
  - The forearm and hand fold about their single hinge.
  - The worst dip is now 20 units below the shoulder, against 13 for the folded wing at rest (it was 87).
- **Tracks blend wing parameters, not angles**:
  - `wings()` carries its parameters and pure angles as pseudo-bones (`~wing_right`, `~wing_left`, `~<bone>`).
  - `motion_kit` blends them in tracks and mixes, then rebuilds the wing with any small deltas kept.
  - So every key-to-key transition follows the fold path. A pose with no wings counts as open wings, which matches what all-zero
    angles meant before.
  - Wings can now differ per side: `wings(right=..., left=...)`.
- **Floors on standing frames** (`motion_kit.FLOORS`, `winged_template.wing_floor` / `body_floor`). On any frame that stands on the
  ground, a wing, the head or the tail that would go below the ground is lifted at its root until it clears. This catches spring
  overshoot that no key shows.
- **Clips**:
  - The ground gust beat cups the air with the leading edge down (lift -10, pitch 22), not swinging the tips through the ground.
  - The crash slams the wings flat with the tips just touching (-13).
  - The landing brake, touch, squash and absorb keep the wings off the ground and lift the tail before the touch.
  - phase_enter's crouch and the crash slam lower the neck less.
  - The deaths lie on the left side: the lower wing nearly flat on the ground, the upper one draped over the body.
  - The crash's ground blend now runs from 0.3 to 0.4 s (impact).
  - The take-off's first beats are shallow (-16) and deepen to the hover's as she climbs.
  - The hover's downstroke ends at -34 (was -50); the fly beat ends at -40.
- **Acts can start from a different spring state** (`Act.start`): takeoff starts from the ground state, land from the air state.
- **Camera**: 21 blocks out and aimed 1 block higher.
- **New check** (worth making a gate later): the lowest cube of every bone, on every frame that stands on the ground, in all 19
  ground clips. It now stays within 1 unit of the ground everywhere; before, it was up to 117 units below.

## Take 2: verdict
- **Good**:
  - The folds read: wings rise and tuck instead of dropping. Before and after is in `review_before_after.jpg`.
  - Take-off reads as crouch, spring, first beats, climb.
  - Landing reads as flare, brake, touch, absorb, fold.
  - The dive reads as rear, tuck, line, flare, climb.
  - The crash reads as tuck, slam, compress, rise, roar.
  - In the tail strike, the tail tip clearly arrives last.
  - The hover beats with weight (fast open downstroke, folded upstroke).
  - The breath windup has the neck drawn back and the chest swelling, and the release drives the head forward.
- **Acceptable but not great**:
  - Both deaths now lie believably. The draped upper wing still rises about 4 blocks over the body, as a real wing over a 3-block body
    would.
  - In land, the wing passes upright for a few frames as it folds. That is the new path (over the back), seen edge-on.
- **Still weak (not fixed in 0.7)**:
  - **walk**: 0.59 blocks per second and a short stride. From 20 blocks away the legs barely read. The fight file matches this speed,
    so the feet don't slide, but she looks slow on the ground. Next: a longer stride with more body roll and a walk_speed near 1.5.
  - **idle**: correct but quiet from fight distance. The breathing and the neck sway are small at 4.5 blocks tall.
  - **hit**: a head toss only, which is fine on the ground. hit_air throws the wings into a downbeat that is a little too big for a flinch.
  - The air clips start from the hover's top-of-stroke pose, so in the reel every air clip begins with the same frame. In the fight the
    animator blends from wherever the hover is, so this only shows in the reel.
- **Not judged here**: sounds (there are none yet, see `docs/sounds/storm_wyrm_SOUNDS.md`), the clips under the fight's own control
  (those are in `storm_wyrm_fight.mp4`, C158), night.

## Take 3 (after the coordinator's notes, C160)
The coordinator's checklist, checked against the clip data and the real client:
1. **Value contrast, day and night: was failing, now fixed.** Take 2 read as one dark mass: a navy back, near-black membranes
   and a mid-grey belly, and at night she nearly vanished. The changes:
   - The down face of every scale cube from head to tail tip and on the legs now uses a pale storm-grey "under" scale (110 cubes).
   - The flanks lighten toward the belly (countershading).
   - The membranes are lighter slate-blue, with lighter still undersides (172 cubes). Every membrane strip has glowing veins, and
     the veins are brighter.
   - The horns and claws are lighter ivory.
   - The tip of every dorsal spine is storm-lit (emissive blue-white): a dotted line of light from the neck to the tail.
   - The core and eyes glow as before.

   Stills: `storm_wyrm_from_below.png` (from the ground, looking up at her hovering: a pale belly and legs under slate wings) and
   `storm_wyrm_night.png` (night: the vein-lit wings draw her shape, the spine dots and the core mark the body). Still true: at
   night her body between the lights stays dark. That is by design (a storm-dark wyrm lit by her own lightning), but worth judging.
2. **Wing beats with weight: already in, checked in the data.** In the hover, the body rises 6 units (0.4 blocks) through the
   downstroke and peaks at its bottom. The upstroke folds. The hand trails the arm by up to 10° (14° in the fly beat).
3. **Anticipation: already in.** The take-off crouch is the first third on the ground. The breath windup draws the neck back and
   swells the chest. The dive windup rears up and tucks. The tail windup coils the tail to the far side and turns the body away.
4. **Landing: already in.** The flare and leg reach, touchdown at a third (the impact frame the server lands on), a squash of -10,
   then the absorb and settle.

The shot from below is in the fight video too (`storm_wyrm_fight.mp4`, "From below, as players see her"), along with a night stretch
(grounded and taking off). The reel (`storm_wyrm_clips_ingame.mp4`, contact sheet) was re-recorded with the new palette.

## Take 4: the weak clips closed, closer cameras (C161)
The three clips Take 2 marked as weak were rebuilt. A new focus reel was then recorded in the real client (`storm_wyrm_focus_ingame.mp4`,
contact sheet `storm_wyrm_focus_contact_sheet.jpg`). Each clip plays from its own close camera:
- three-quarter;
- side, square to her left flank;
- from below: on the ground just ahead of her, looking up.

On the ground she fills about 60-70% of the frame width; in the air, about 60%. Takeoff, land, dive and breath each have all three
passes. It was made with `storm_wyrm_reel.py ... --focus` and processed with `storm_wyrm_process.py ... --full`, both my own variant
(the King's `process.py` and the Behemoth's `process_quad.py` are unchanged).

- **walk: fixed.**
  - Before: +-24° steps over 1.4 s, 0.59 blocks/s.
  - Now: +-40° steps with a high knee lift over 1.1 s, 1.8 blocks/s.
  - The body turns 8° and rolls 5° over the planted leg and dips 2 units each time the weight lands.
  - The neck counters the turn and bobs, the folded wings shift with the roll, and the tail swings against the hips.
  - `walk_speed` in `storm_wyrm.json` is now 1.8, the gate's measurement, so the feet don't slide at her real 0.14 speed.
- **idle: fixed.** Now an 8 s loop (was 4 s):
  - two deep breaths that lift the chest (+-4°) and the neck (+-5° at the base), with the core brightening on each inhale;
  - a slow head scan: to her right, hold, to her left, hold, back (+-24°, the head dipping a little as it turns);
  - one wing resettle: the right wing lifts 16°, the hand opens, then it folds back down and settles;
  - two flicks of the tail tip (22° at the last segment).

  See `storm_wyrm_idle_walk_hitair.jpg`, rows 1-2, side view.
- **hit_air: fixed.**
  - Before: the wings threw a full extra downbeat.
  - Now: the body pitches back 30° and the head tosses back with the jaw open; the legs kick up and the tail curls.
  - The hover beat carries on at 55% amplitude while the wings check (lift a little, tips swept back), then the beat recovers.

  See `storm_wyrm_idle_walk_hitair.jpg`, row 4, from below.
- **The body bob on every downstroke: confirmed on screen.** `storm_wyrm_bob_side.jpg` shows hover and fly from the side, sampled
  every 0.1 s and 0.2 s against a fixed red line. The shoulders sit on the line at the top of the stroke and rise above it through
  the downstroke. I also doubled the bob, from +-3.2 to +-6 units (0.75 blocks peak to peak), with a matching 3° body pitch, so it
  reads from fight distance.
- **The ground check, for the record.** My offline check flags takeoff and crash_release for a wing tip below the model's feet for
  about 0.1 s. That is the blend from the air pose to the ground lock. In game the entity is still about 2 blocks up at that moment,
  so it never shows in the reel or the fight video. No change.
- **Not changed (a decision):** the finger-bone darkening and the membrane-edge gradient. After C160's lighter membranes, the dark
  finger bones already stand out against them (see the focus contact sheet, hover and dive from below). The throat veins are left
  for the next model pass.
