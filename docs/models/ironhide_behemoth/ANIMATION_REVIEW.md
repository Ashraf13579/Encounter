# Ironhide Behemoth: animation review (honest)

Judged in the real client: GeckoLib 4.9.6, Minecraft 1.21.1, 1280x720, a 3/4 front-left view about 11 blocks away. All 22 clips
played twice in a reel loop, then every attack at x0.4 (`tools/blender/ingame_reel/build_reel_quad.py`). The loop measured
137.70 s in the recording against 137.69 s authored, so in-game timing is the authored timing. Blender filmstrips (side and 3/4,
every 0.1 s) were judged before that.

Files:
- round 1: `ingame_strips_round1_*.jpg` (10 frames per clip from the recording), `ironhide_behemoth_clips_contact_sheet_round1.jpg`;
- round 2 (after the fixes): `ironhide_behemoth_clips_ingame.mp4`, `ironhide_behemoth_clips_contact_sheet.jpg`.

## Numbers the gates measured (every build)
- **Feet planted:** walk slip 0.20 units/s (p90) against a ground speed of 25.5; run 1.25 against 70.2; idle 0.19 against 0.
  The bar is 15 % of ground speed.
- **Gaits:** walk is a lateral sequence (fore follows hind by a quarter cycle); run is a trot (diagonal pairs within 0.01 cycle).
  Footfalls from the exported clips: walk at frames 7, 15, 22 and 30 in the order front left, back right, front right, back left;
  run in diagonal pairs at 7 and 15.
- **Seams:** every windup's last pose equals its release's first; every loop's first equals its last; no part goes below the floor
  (`clear_floor`, death lifted by `Act.floor`).

## Round 1 (first in-game recording, 02:31)
**Good, kept as it is:**
- **stomp:**
  - the windup dips (knees drop, head down), then heaves up onto the hind legs, front legs tucked and pawing, and quivers at the top;
  - the tower leans back on its spring and the chains swing;
  - it reads from across the arena. This is the "knees dropping and then boom" the brief asks for.
- **phase_enter_rampage:** the biggest silhouette change in the fight, a full rear with a thrashing roar.
- **phase_enter_unbound:** it sits back, bucks with the hind legs kicking out, lands hard, then half-rears and roars.
- **roar:**
  - the windup draws breath (the chest rises, the head comes up);
  - the release thrusts the head forward with the jaw at 48 degrees and thrashes;
  - it closes with a snort.
- **death:** the front knees buckle first, then the hind legs; it rolls onto its side; the tower comes down with it.
- **walk and run:**
  - the gait reads as a heavy animal: the shoulders and hips roll, the head nods, the tail swings with a lag, and the chains and
    banner keep moving after the body;
  - the run's trot visibly bounces the tower.

**Weak, fixed:**
1. **charge_windup:** from the 3/4 front the dig-in barely read. The body sank only 5 units and the head only 18 degrees.
   - **Fix (template):** the coil is now a body pitch of -11 with the rump down 8, a chest counter-pitch of 14 (the front stays
     planted), and neck plus head at 20 and 26.
   - The release's first surge is doubled.
2. **tail_sweep:** nearly invisible from the front 3/4: the hindquarters swung 16 degrees and the tail stayed behind the body.
   - **Fix:** the coil swings the hindquarters 26 degrees with a 5 degree roll; the chest counters 20; the head looks back 30; the
     tail lifts 24 more.
   - The release swings 24 degrees past centre with a bigger tail arc.
3. **gore:** the hook was small at fight distance.
   - **Fix:** the cock is up to 30 degrees of head yaw with 14 of roll, and the hook goes to -36 / -20, with the chest following 15.
4. **stomp_release:** the crash from the full rear to the ground took 2 frames (0.10 s) and read as a pop.
   - **Fix:** it now falls in 0.14 s, accelerating (ease-in), so contact is at frame 3. The aoe lands on the release's first frame,
     0.14 s before the feet. Under 3 ticks, and it keeps the damage honest to the telegraph.

**Weak, NOT fixed (known):**
- **hit:** a small flinch. At fight distance it is hard to see under the tower's mass. A bigger hit would fight the attack clips,
  which it can interrupt. Kept.
- **The run plays in place:** in the reel the boss is pinned, so the trot looks like a treadmill. In the fight it moves at the
  ground speed (the run's speed is matched to `run_speed`, D80). The fight lab shows the charge, not a long run.
- **The reel's frame map is about 2 frames late around fast changes** (gdigrab latency). This is a measurement effect, not a clip
  one: the loop length matches to 0.01 s.
- **The model's head is small for the body** and the hide reads as boxes up close. Sculpting more cubes (aiming at 400 or more) is
  open work. The silhouette (tower, tusks, tail club) reads well from far away.

## Round 2 (after the fixes, recorded 02:58; the model also gained 57 sculpt cubes, 354 in all)
The loop measured 137.70 s against 137.69 s. The fixed clips are in `ingame_strips_round2_fixed.jpg`: take 1, 10 frames each,
from the recording.
- **tail_sweep:** fixed. The windup turns the whole rear half away and the tower leans with it; the release swings it back through
  the centre. It now reads from the front.
- **gore:** fixed. The windup cocks the head over to one side with the tusks high; the release hooks across and the chest follows.
- **stomp_release:** fixed. Two in-between frames now show the fall (a forward drop with the head and tusks leading), then the
  impact squash and the tower's late bounce.
- **charge_windup:** better, still the weakest silhouette from the front 3/4. The head now drops well below the shoulder line and
  the hind end sinks. But a body pitch seen nearly head-on is mostly foreshortened. From the side strip
  (`ironhide_behemoth_strips_side.jpg`) the coil is strong. In the fight lab the camera is wider and further round, and the
  release's surge plus the dash sells it. Left as it is: making it bigger would put the chin through the floor (`clear_floor` already
  lifts it).
- **Model:**
  - the rump and shoulders are bevelled, so it no longer reads as a crate;
  - the belly sags, and there is a brisket;
  - the head is heavier (cranium dome, jowls, temples);
  - the tower has proud stones and moss;
  - the saddle blanket has a fringe.
  - Gates pass with 354 cubes. Upright, it is unchanged: 6.06 blocks tall, 2.98 wide.

## Round 3 (coordinator review, 03:35): contrast, anticipation, tail
The coordinator reviewed the preview and the side strips and asked for three things.
1. **Value contrast.** The beast read as one dark brown-grey mass, which becomes a blob at 15 blocks and at night. Changes:
   - bone and ivory lighter;
   - new pale horn hooves;
   - warmer leather straps and more orange rust on iron;
   - the plates' lit top rim is now rust orange;
   - lighter belly, brisket, dewlap, muzzle and jowls;
   - each of the four anchors has an ember-hot seat (`brand` cubes, glowmask on `back`), so the weak points read as "hit here" by
     day and by night.
2. **Anticipation.** In the side strip the charge windup changed too little over 1.5 s. Changes:
   - charge windup: the front feet dig in 4 units ahead, splay out 3.5 each side and tilt toes-down; the rump sinks (body pitch -16,
     down 12); the head drops low with the tusks forward (neck 30, head 34); there is a two-rock pre-load (0.45 to 1.3 s); the tail
     lifts to 42;
   - charge release: the first frame is stretched forward (body forward 8, neck and head extended, jaw open).
   - gore: the hips now twist away with the shoulders (body yaw 11, then -10 on the hook).
   - tail sweep: it already coiled the rump away; the tail arc now runs through all six segments.
3. **Tail.** It read as a short stick with a club. It now has 6 segments of 9 units (it was 4 of 11), tapers from 13 to 6, has a
   paler underside and the club on `tail_6`. Each segment is a spring, so it lags in idle and walk and whips in the sweep.
   - The template takes up to 6 tail segments; the rig contract gains optional `tail_5` and `tail_6`; floor clearance has a
     6-segment group.

Gates pass: 39 bones, 372 cubes; feet planted (walk slip 0.20, run 1.25 units/s). The side strip
(`ironhide_behemoth_strips_side.jpg`) now shows the coil clearly.

The fight video was re-shot:
- with a long lens (fov 30), the beast fills most of the frame instead of a third;
- a pure side pass shows the charge, stomp and tail sweep (the side is where the coil reads);
- a night beat (`ingame_fight_night.jpg`) shows the brazier, the goad brand and the four ember anchors in the dark.

The white sparks on the body are the grip glints (end-rod particles at every handhold, shared by all climbable bosses), not the
anchors. They are left white on purpose: they say "grab here", and the ember seats say "hit here".

## Still open after round 2
- hit stays small (see round 1).
- The run is only seen pinned in the reel.
- A night or dusk check of the brand glow in game has not been done (the King's glowmask note in the kit README applies).
