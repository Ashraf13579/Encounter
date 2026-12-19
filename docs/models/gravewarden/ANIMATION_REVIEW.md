# The Gravewarden: animation review (0.6)

The Gravewarden was judged against `docs/ANIMATION_QUALITY.md` in three ways:
- the Blender strips (`gravewarden_strips_side.jpg`, `gravewarden_strips_front34.jpg`: every clip every 0.1 s);
- the in-game reel (`gravewarden_clips_ingame.mp4`: every clip twice, then the attacks at x0.4, played by GeckoLib in the real
  client);
- its contact sheet.

Every clip comes from the biped template's builders (`biped_template.idle_act`, `walk_act`, `hit_act`, `death_act`, `strike_acts`)
baked by `biped_kit.bake`. Only the key poses and two small layers (the rattle, the phase entry) are the Gravewarden's own.

## Round 1 (first build, strips and preview)

| clip | finding | fix |
|---|---|---|
| geometry | Gate "no floating parts": the skull and the jaw floated 1 unit above the collarbones | The neck vertebra was lengthened to bridge them |
| key poses | The pose solver could not put the left hand on the shaft in the sweep and the chop (up to 14 units off): a forward grip is out of reach when the halberd swings across | Two grips: the guard holds the shaft forward, and the attacks hold it near the butt (left hand error 2 to 4 units). The rear hand slides down the shaft as he swings, as a polearm is held. |
| sweep_windup | Wound to his right with the halberd low, the blade hid behind his back from the front three-quarter view: no tell for the player in front | The wind pose lifts the halberd high over the right shoulder (re-solved); the blade now shows during the whole hold |
| all one-shots | The back loincloth hung dead still (the spring had nothing to push it: the hips barely pitch), so the export dropped the bone and the data test caught it | `biped_kit.Spring` gained a lower limit (`lo`): a thigh swinging back pushes the back cloth. Every clip now moves the loincloths and the jaw. |

## Round 2 (in-game reel)

Take 1 started after the reel's first marker had passed (the spawn comes 1 tick before "camera ready"), so only half a loop was
recorded; take 2 recorded 140 s. Loop measured 64.15 s against 64.15 s expected.

| clip | finding |
|---|---|
| idle | Breathing, the weight shift and the glance aside all read; the loincloths sway with the shift |
| walk | A loose, swaying walk with planted feet (no slide at walk_speed 2.78); the halberd clinks down after each step |
| hit | A sharp jerk back in one frame, recovers with a small forward overshoot |
| sweep | Coil, held high with the rattle, the cut across the front, the left foot steps, he settles back to guard |
| chop | Raised, held, the blade bites the ground on the seam, sticks for a beat, and is wrenched out: the best clip of the set |
| phase_enter | The head thrown back and the halberd lifted one-handed read as a skeleton "rising" |
| death | Kneels over the halberd, looks up once, slumps |

## What holds up

- The template carried the whole clip set: no clip needed hand-written motion code beyond its key poses.
- The secondary motion (head lag, the halberd's head trailing the arms, the loincloths and the jaw on springs) comes from the kit
  and makes a small model look alive.

## Round 3 (coordinator's review, C134)

| clip / part | finding | fix |
|---|---|---|
| chop_windup | The strike went from overhead to the ground in 2 frames: a cut, not an arc | `strike_acts` gained in-between strike keys; the chop passes through a solved downswing pose (the halberd out ahead at head height) at 0.91 of the windup. 4 frames from the held pose to the ground. In game: `gravewarden_chop_ingame.jpg` (the slow pass). |
| look | At 47 cubes he read as a vanilla skeleton holding an axe | A warden's identity: a battered open helm with cheek guards and a crown of 7 nails driven through it; a tattered grave-cloak on a spring (held off his back, pushed back by the thighs); a broken right pauldron and a lame under the left; a tasset; a vambrace; soul-glow filling the eye sockets; a long crescent blade with horns, a hooked back spike and a longer point. 66 cubes, 22 bones. |

Re-recorded in game (lock 05:39:20 to 05:42:19; loop 64.15 s against 64.15 s).

## Still weak

- The rear-hand slide between the guard grip and the attack grip happens within the windup's anticipation: visible at x0.4.
- From the front the skeleton is thin (1.1 blocks wide with the halberd). In a dark crypt the soul-fire and the eyes carry it, but
  this was only checked in daylight.
