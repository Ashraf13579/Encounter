# Ash Warg: animation review (0.6)

The Ash Warg was judged against `docs/ANIMATION_QUALITY.md` in three ways:
- the Blender strips (`ash_warg_strips_side.jpg`, `ash_warg_strips_front34.jpg`: every clip every 0.1 s);
- the in-game reel (`ash_warg_clips_ingame.mp4`: every clip twice, then the attacks at x0.4, played by GeckoLib in the real
  client);
- its contact sheet.

## Round 1 (first build, strips only)

| clip | finding | fix |
|---|---|---|
| all | Too dark: ash fur came out near black and would read as a blob (the Behemoth's round-3 lesson) | Fur, saddle and pale palettes raised by about a third; the cinders kept hot. In game in daylight it now reads ash-grey with the cinders showing. |
| death | The template's death drops the chest a fixed 13 units, which pulled the wolf's chest off its loins (a visible gap) | A template fix, not a warg patch: `Params.size` (the warg is 0.68) scales the template clips' position offsets. A waist cube bridges the spine joint. The Behemoth's export is byte-identical. |
| pounce_release | In the thumbnail it looked like it reared upright | Read at full size: the whole wolf springs about 8 units out of the crouch in 2 frames, then stretches. The launch pitch was still flattened (-26° to -9°), the forelegs now reach out ahead and the hind legs kick back. |

## Round 2 (in-game reel, take 1)

| clip | finding | fix |
|---|---|---|
| pounce_windup | From the reel camera (three-quarter front) the crouch read as a small dip, so the 16-tick tell was weak | Deeper crouch: chest -11 units and pitched 13°, rump -7, elbows clearly bent, the head held level on the target. Re-recorded. |
| frame | The pounce stretch put the head out of the crop, and the howl put the ears above it | Wider crop in `REEL`. |

## What holds up

- **idle:** two breaths a loop, a weight shift, a look round, ear flicks, one hind foot shifted. The tail sways on its springs.
- **walk, run:** feet planted (slip 0.22 units/s walking; the gates allow 4.9), lateral-sequence walk, trot. The head nods
  after each front footfall, and the tail streams in the run.
- **pounce:**
  - Anticipation: it locks on (ears forward), the hind feet step up under the belly, two rump waggles, and the deepest
    crouch is on the last frame.
  - Release: the spring, the stretch, the tuck in the air, front feet landing at f17 (0.85 s, when the leap lands and the
    slam hits), the chest compressing as the jaws snap shut, the hind feet at f19, a step back to stance.
- **howl:**
  - Windup: the head dips, a breath in (the chest rises), the front feet set apart, the head starts up.
  - Release: the head thrown back, jaws wide, a quaver while the howl holds, the chest emptying, then the head comes down
    and the feet step back in.
- **death:** the template's. The front knees fold, then the hind legs; it rolls onto its side, and the cinders keep glowing.

## Round 3 (after the Gravewarden, C131: the two weak points below were fixed and re-recorded in game)

| clip / part | finding | fix |
|---|---|---|
| howl_release | The head was locked still for 1.4 s while the howl held: stiff | The neck leads the throw-back and the head follows it, overshoots to the sky and settles (overlap). Through the howl the neck keeps rising (the howl swells) and sways slowly side to side, the head countering. See `ash_warg_howl_ingame.jpg` (the slow pass, every 0.55 s). |
| ruff | The 17x17 ruff slab and its 2-wide side flaps read as a box from the front | The core shrank to 15x15; three fur tufts a side hang from it and flare out and down at 12 to 30 degrees, plus a tuft each side on top. The outline breaks up (89 cubes, was 83). |

The reel was re-recorded (lock held 05:27:06 to 05:30:11; the loop measured 66.75 s against 66.75 s).

## Still weak

- No night check of the cinders in game. The glowmask is on 240 texels, but nobody has looked at it at night.
