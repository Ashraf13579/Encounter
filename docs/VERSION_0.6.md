# Version 0.6: the quadruped flagship, the Ironhide Behemoth

Asked by Ashraf (through the coordinator, 2026-12-19, overnight): a huge armoured siege beast with a ruined watchtower strapped to
its back, fightable and polished, plus a reusable quadruped template in the Blender pipeline. The details were left to Claude
("decide yourself and write the reason down"). Decision numbers D80 to D89; changes C100 to C149. Branch `v0.6-beast`.

## D80. Who it is (story) and the run base loop
**The Ironhide Behemoth.** An old war beast the siege lords bred to carry a watchtower into battle. The war ended; the lords did not
come back; the beast still carries the tower, chained to an iron harness, and still marches the old siege road. Its keepers drove it
with a glowing branding goad, which is still stuck in its neck. It hates the tower and anything that climbs it.
**Rule a player learns:** "climb it, tear the anchors that strap the tower on (they are its armour harness), break the greaves on its
legs to slow it, and stay out of the line of its charge".

**Java:** `animations.run` and `animations.run_speed` (`AnimationsDef`, `BossAnimator`, `BossEntity`). A third base loop. With
`run_speed` above 0 and the clip in the model, the boss runs once its ground speed passes halfway between `walk_speed` and
`run_speed` (+10 %), and walks again below that (-15 %, so it does not flicker), the run playing at ground speed / `run_speed`.
The client and the server make the same choice (the synced base string is now `idle|walk|walkSpeed|run|runSpeed`).
**Why:** a quadruped's walk (lateral sequence) and run (trot) are different gaits. Playing a walk at 3x looks like a wind-up toy,
and the beast runs in its later phases.

## D81. The quadruped kit: IK feet, a gait generator, spring chains (`tools/blender/quad_kit.py`)
- **Feet are targets, legs are solved.** Each leg is two bones (thigh and shin) plus a foot, solved analytically every frame. The knee
  is forward, the thigh splays sideways to reach a foot off-line, and the foot bone counter-rotates for the sole's tilt. A tilted sole
  turns about its toe (heel up) or its heel (toes up), so the toes stay planted while the heel lifts.
- **The gait generator:**
  - in stance, a foot moves back at stride / (duty x period), i.e. it stands still on the ground while the body moves;
  - in swing, it moves on an arc; z is a Hermite curve that leaves and lands at the stance speed, so there is no skid at touchdown;
  - walk is a lateral sequence (back-left, front-left, back-right, front-right a quarter cycle apart);
  - run is a trot (diagonal pairs together).
- **Spring chains:** the tail, jaw, ears, tower, tower top, hanging chains and banner are damped springs. They follow their parent's
  world angle plus the authored offset, pushed by its acceleration, and are simulated level by level at 240 Hz. Loops run three cycles
  and spread the drift; one-shots start from the idle's settled state and blend back over the last 0.4 s; a windup's state carries
  into its release.
- **Floor clearance:** a head swung down or a tail swung low turns up (bisection, smooth frame to frame) until its lowest corner
  touches the floor. Death lifts the whole body instead (`Act.floor`).
- **Why:** hand-keyed quadruped legs slide. Here the gates measure a walk foot slip of 0.2 units/s against a ground speed of 25.5
  (p90; the bar is 15 %).

## D82. The template and the Behemoth (rig contract `quadruped`)
- `tools/blender/quadruped_template.py`: the skeleton (root, body, chest, neck, head, jaw, ears, four legs of thigh/shin/foot, a
  4-segment tail, `back`), a 36-cube blockout, `Params` and the clip builders.
  - **Base clips:** idle (breathing, weight shift, look, ear flicks, tail sway, a foot shuffle), walk, run, hit, death (front knees
    buckle, then the hind legs, it rolls) and a rear.
  - **Charge pair:** front legs dig in, hindquarters drop, head lowers, then it explodes forward into a gallop, skids and shakes its head.
  - A new beast is a model plus `Params`.
- **The rig contract** (`rig_contract.QUADRUPED`) names the required and optional bones, the gaits (walk lateral sequence, run trot),
  the `run` clip and the limits.
- **New gates** (`gates.quadruped_gates`):
  - all four feet planted in idle, walk and run;
  - the ground speeds;
  - the gait phase from each thigh's first harmonic: lateral means fore follows hind by 0.12 to 0.38 of a cycle; trot means diagonals
    within 0.1.
- **The Behemoth** (`tools/blender/ironhide_behemoth.py`, clips in `behemoth_clips.py`):
  - **Size:** 39 bones, 372 cubes (297 at first; C110 and C113 added sculpt, ember anchors and a 6-segment tail), 16 texels per block, 6.06 blocks tall to the banner, 2.98 wide, about 6.5 long with the tusks and
    tail.
  - **Body:** layered armour (flank shingles, hump spikes, collar, scutes on every leg), iron greaves on the shins (`<leg>_plate`
    bones, the breakable parts), tusks built from aligned rods, a club tail, and the glowing goad in its neck.
  - **On its back:** a saddle with four iron anchors, and a stone tower (moss, arrow slits, a ladder, hoarding beams) with a brazier
    and a banner on its platform.
  - **Glow:** only the eyes, the goad's brand and the brazier.
- **Its clips** (22):
  - idle, walk, run, hit, death;
  - phase_enter (= rampage), phase_enter_rampage (rears and roars), phase_enter_unbound (bucks, crashes, half-rears roaring);
  - windup and release of charge (30 ticks), stomp (24), tail_sweep (24), roar (20), shake (30) and gore (14).
  - Windups are authored at their telegraph's length, so the server's stretch is 1.0.
- **Why the size:** at scale 1.0 the texels stay at 16 per block (Minecraft's own density); 6 blocks to the banner is a siege beast
  that still fits a 3-block body box and a normal arena. Climbing the tower reaches 5 blocks up.

## D83. The fight (`data/encounter/encounter/boss/ironhide_behemoth.json`)
- **Stats:** 2400 health, armour 12, speed 0.2, body 3 x 3.6, `body_hittable: false` (aiming goes to the 12 parts).
- **The 12 parts:**
  - head 1.2x; chest and rump 0.8x;
  - four greaves 0.6x, which break at 120 (raw hits), break_slow 0.1 each and are 1.4x once broken;
  - the goad 3x, climbers only;
  - four tower anchors 2.5x, climbers only; each breaks at 70 and strips 3 armour (all four: 12 to 0).
- **Phases:**
  1. **Siege** (100 %): gore (cleave), stomp (aoe), tail sweep (shockwave you jump), charge (dash), shake_off.
  2. **Rampage** (60 %): rears and roars (48 invulnerable ticks), +60 % speed (it runs), faster charges, and a roar that slows.
  3. **Unbound** (25 %): bucks against its chains (56 ticks), +40 % more, a charge that ends in a stomp, a roar that weakens,
     harder shakes.
- **Grips (13):** flanks (low and high), shoulders, saddle, a 3-rung ladder up the tower, the tower top, and the goad.
- **Telegraphs:** shockwaves 24 ticks (a ring to time the jump), the charge 30 (a long dig-in you can read from far away), the
  rest at least 14. Tested in `BehemothDataTest`.
- **Why anchors strip armour instead of dealing a damage burst:** vanilla hurt cooldown frames swallow a second hit in the same
  tick. `damage @s` in `on_break_command` landed but the triggering hit then only counted its difference, so the "bonus" was lost
  (found by the GameTest). An armour modifier is reliable, visible in the damage numbers, and `on_reset` removes it.

## D84. Part hp counts the raw hit
Found while testing: `BossParts` subtracts the hit's amount before the multiplier from a part's hp. So a 2.5x anchor with hp 70 takes
70 raw damage, not 28. Kept as it is (the Hollow King's numbers rely on it) and written into the Behemoth's numbers and tests.

## D85. Proof in the real client
- **The in-game reel** (`tools/blender/ingame_reel/build_reel_quad.py`; `process_quad.py`, a copy of the King's `process.py` that reads the boss id, phases, crop and
  slow-motion flags from `reel.json`):
  - every clip twice, from a three-quarter side view, each with a title card;
  - then every attack at x0.4.
  - Outputs: `docs/models/ironhide_behemoth/ironhide_behemoth_clips_ingame.mp4` and `..._contact_sheet.jpg`.
- **The fight lab** (`-DencounterScenes=behemoth`, `DevBehemothLab`): the real fight with its own choice turned off, so the video
  shows each attack, a climb with the player's keys, real sword clicks tearing an anchor, both phase entries and the death.
  RESULT lines are in the log.
- **Reviews:** `docs/models/ironhide_behemoth/ANIMATION_REVIEW.md`. Sounds: `docs/sounds/ironhide_behemoth_SOUNDS.md`.
- **Results (run 6, 2026-12-19 03:48, after the coordinator's review):** 17 of 17 RESULT lines pass (run 4 had 14; the side
  pass adds 3).
  - The 8 forced attacks play their windups.
  - Jump + use grabs `left_flank_high`, and forward hops reach `tower_top`.
  - Six real clicks tear `back_left_anchor`, taking armour from 12 to 9.
  - Rampage and unbound play their enter clips.
  - The body stays for the death clip.
  - Video: `docs/models/ironhide_behemoth/ironhide_behemoth_fight.mp4` (67 s, captioned; a long lens, fov 30, so the beast fills
    most of the frame; a pure side pass for charge, stomp and tail sweep; a night beat), with
    `..._fight_contact_sheet.jpg` and the `ingame_fight_*.jpg` stills.
- **Lab lessons, kept in the code's comments:**
  - Vanilla feeds movement keys (jump, forward) only to the camera entity, so the climb runs on the player's own third-person
    camera, not on the Marker camera used for the wide shots.
  - The crosshair picks from the camera entity, so the clicks stay in third person; in first person on the tower the screen is a
    wall of hide.
  - The player is placed under the grip just before the jump, because the beast turns to face the player.
  - The player's home is well in front of the beast, so the beast turns toward the player and shows its three-quarter side to the
    camera.

## D86. The Ash Warg: the quadruped template proved by a second beast (coordinator's task after 0.6 shipped)
- **What:**
  - `encounter:ash_warg`, a lean wolf mini-boss (360 hp, 2 phases, pounce and howl), built only from the template:
    `ash_warg.py`, a boss JSON, 2 JUnit tests and 2 GameTests, an in-game reel and a sounds list;
  - `docs/TEMPLATES.md`, the map maker's guide to all three templates.
- **Why a wolf:** it is as unlike the Behemoth as a quadruped gets: lean, fast, small, no tower, no armour. If the template
  serves both, it is a template. The Warg needed no new code in `quad_kit`.
- **What the Warg changed in the template, and why:**
  - `Params.size`: the template's clips moved parts by fixed units sized for a big beast.
  - `build_reel_quad.py MODEL` with a per-model `REEL`: the reel builder named the Behemoth.

  Both keep the Behemoth's export byte-identical.
- **Pounce = `leap` at the target, telegraph 16.** The leap physics carry the boss (about 0.9 s in the air), so the release
  clip springs, stretches and tucks in place and lands its front feet at 0.85 s, when the slam hits. 16 ticks is the floor
  for a readable tell on a fast beast; the crouch and the rump waggles are that tell.
- **Howl = `effect` (slowness) in the hunt and `summon` (2 vanilla wolves, at most twice) in the frenzy.** One clip with two
  meanings: the frenzy's howl is the one that calls the pack. The frenzy enters with the same howl (`phase_enter` is an
  alias of `howl_release`).
- **Time:** about 40 minutes of one session, against a 2-hour time box; the timeline is in `docs/TEMPLATES.md`.

## D87. The biped template gets shared clip builders, proved by the Gravewarden (coordinator's task after D86)
- **The gap:** the biped template had a contract and a blockout knight, but every finished biped's motion was the Hollow King's
  own code. A second biped would have meant writing everything he has again.
- **`biped_kit.py` is cut out of the King, not written beside him.** The 19 helpers every biped needs (poses, eased tracks,
  layers, flat feet, foot lock, head overlap) were moved by a script, not retyped, and the King imports them. His export is
  byte-identical (geo, animation, texture, glowmask), so the kit is exactly what shipped in 0.5. The new parts are generic:
  - springs as data (`Spring`, with an upper and a lower limit), where the King's pendulums are written for his four parts;
  - overlap for any bone;
  - one `bake()`.
- **The builders live in `biped_template.py`.** The knight's own simple clips stay as they are: its export is the fixture of
  `RigPoseTest`, and changing it would change a test for no gain. The builders:
  - `idle_act`, `walk_act`, `hit_act` and `death_act`, generalised from the King's (same numbers at `Params` defaults);
  - `strike_acts`, the generic windup and release: anticipation, the held load as the tell, contact on the seam,
    follow-through, settle.
- **The King does not switch to the builders.** His clips have hollow variants, hitches and a chest that opens, and his export
  must not change. He stays the example of going past the builders.
- **The Gravewarden** (`encounter:gravewarden`): a skeletal halberd-bearer, 300 hp, 2 phases, built only from the builders.
  - The sweep is a `cleave` (180 degrees, telegraph 20).
  - The chop is a `shockwave` (telegraph 24; its windup ends at the contact, so the wave starts on the release's first frame).
  - Risen at 50 %: 20 % faster, and the chop also raises 2 skeletons, at most twice. The chop opening the ground reads as the
    dead stirring; a separate summon clip would be another review loop for no new information.
- **Two grips.** The solver could not reach a forward left-hand grip when the shaft swings across the body. The attacks hold
  the shaft near the butt, the guard forward.
- **Time:** 33 minutes from the task to a documented boss, the kit and the builders included. The timeline is in
  `docs/TEMPLATES.md`.
- **Then a second pass on the coordinator's review** (C134): an arc on the chop (in-between strike keys, a template option) and
  a warden's look (helm and nails, a grave-cloak on a spring, scraps, soul-lit eyes, a crescent halberd). He is the template's
  proof, not a flagship, so it stayed at 66 cubes.
- **Then the Warg's two weak points** (C131): the howl's neck now leads, the head overlaps and settles, and the howl swells and
  sways; the ruff is tufts instead of slabs. The Warg was re-recorded in game.
