# Version 0.7: the flyer flagship, Vaelith the Storm Wyrm

Built overnight on 2026-12-19 by the dragon session (branch `v0.7-dragon`), on the coordinator's brief: a polished flying boss in game,
a reusable winged template in the Blender pipeline, high-fidelity model and clips, sounds as a list only. Ashraf was not asked; the
choices below are Claude's, written down so they can be overruled. Change log: `CHANGE.md` C150 on.

## D90. Who she is (story)
**Vaelith, the Storm Wyrm.** A wyvern as old as the mountain weather. She sleeps on the high peaks with the thunderheads; the
storm in her chest (a glowing core between two breast plates) is what keeps the sky alive above her valley. Climbers who reach her
perch find her resting, and she rises the moment anyone draws steel.
**Why a wyvern (two legs, wings as arms) and not a four-legged dragon:** it is the shape every flyer reuses (wyverns, giant bats,
rocs, gargoyles, harpies): one rig, the wing is the arm. A four-legged dragon would need a second rig for a single boss.

## D91. The flyer contract and the winged template
- The `FLYER` rig contract (`tools/blender/rig_contract.py`) is now in use: wing as upper arm (`*_wing`), forearm (`*_wing_fore`),
  hand (`*_wing_tip`), four fingers each with a membrane bone, inner membranes on the arm and forearm, a neck chain (1 to 3), the
  head on any neck bone, a jaw, a tail chain (1 to 6), legs with shins and feet, an optional `core`. At most 80 bones, 700 cubes.
- Membranes fold by **scale keys** (GeckoLib supports them; the kit now writes them): a membrane bone squashes to a sliver when its
  fingers close, so a folded wing has no membrane sticking out.
- `tools/blender/winged_template.py`: the whole flyer from a `DIMS` table and per-bone detail hooks. A new flyer is new numbers and
  hooks, not a new rig. Its `wing()` gives a wing from readable parameters (spread, lift, sweep, pitch, elbow, wrist, fan, twist).
- The gates check what a flyer must have: `hover` and `fly` loops present and closed, the hover beat with both wings together
  (amplitude >= 20 degrees, mirrored correlation > 0.8), plus the usual loops, ground, windup to release gaps, texel density.

## D92. Her clips (34)
Base loops `idle`, `walk`, `hover`, `fly`; moves `takeoff`, `land`; `hit`, `hit_air`, `death`, `death_air`, `phase_enter(_air)`,
`phase_enter_storm(_air)`; pairs `breath`, `dive`, `crash`, `gust`, `gust_air`, `tail`, `bite`, `shake`, `roar`, `roar_air`. Every
attack clip has its air version where she uses it in the air. Built with `motion_kit` (key tracks with eases, layers, spring chains
for the neck, tail, wing hand, fingers and hanging legs), so overlap and follow-through come from the springs, not hand keys.
Every beat lifts the body (0.75 blocks peak to peak in the hover). The walk is a long, rolling stride at 1.8 blocks/s. The idle
(8 s) breathes through the chest and neck, scans slowly, resettles a wing and flicks the tail tip (C162). Reviewed in the real client
from close three-quarter, side and below cameras: `docs/models/storm_wyrm/ANIMATION_REVIEW.md`.

## D93. Look
Storm-slate scales in overlapping rows, countershaded to a pale storm-grey underside (what players see from below), slate-blue
membranes, lighter underneath, with jagged lightning veins, ivory horns
darkening to black tips (two great swept horns, a second pair, brow and nose horns), frills, spikes on the wing's leading edge, a
forked lightning blade on the tail. **Glow means something:** eyes, the storm core (the grounded weak point), the membrane veins
(the wings are the second weak point), and the storm-lit tips of her dorsal spines, which draw her outline at night (C160). 16 texels per block, like vanilla mobs.

## D94. Flight as moves, not a switch
Before 0.7 a flyer switched between walking and flying in one tick. Now (when the file asks for it):
- **Take-off** (`movement.takeoff_ticks`): it crouches on the ground for the first third (the `takeoff` clip's crouch), then launches
  with an upward push; the first wingbeat throws back everything within `takeoff_blast` blocks (no damage) with a flap sound.
- **Landing** (`landing_ticks`): it glides down to touch the ground a third of the way in (the `land` clip's impact frame), then
  absorbs the landing on the ground.
- **Perch** (`perch`): it rests on the ground until a fight starts, and after a lost fight, instead of circling over its home.
- In the air the base loops are `hover` (still) and `fly` (moving faster than 2.5 blocks per second); the client blends them.
- Old files behave exactly as before (every new field defaults to the 0.4 behaviour).

## D95. Air clips by name
Any clip X the boss plays (an ability's windup and release, hit, death, phase enter) plays as `X_air` while it flies, if the rig has
that clip. A file names one clip (`"animation": "breath"`) and the right one plays in the air and on the ground. The air death falls
out of the sky in its clip; the entity drops to the ground after it.

## D96. Abilities know where they work
`"when": "air" | "ground" | "any"` on an ability: picked only while the flyer is in the air, only while it stands, or always.
A flyer starts no ability (and no combo follow-up) while it takes off, lands or dives. While an air ability warns, it hovers in place.

## D97. Four sky abilities (`boss/ability/SkyAbilities.java`)
- `dive`: it hovers and draws a line of particles to the locked spot (the target's or the boss's front), then flies the line in
  `duration` ticks (default 8), hurting what it passes, and pulls up. With `"land": true` it **crashes** there (damage in `radius`,
  knockback) and stays down `movement.land_ticks`: the window to climb her and hit the core.
- `gust`: one huge wingbeat throws everything within `radius` away (plus damage).
- `tail_strike`: it turns its back on the target and sweeps the arc behind it (`angle`, `radius`).
- `lightning`: marks the ground under each player (and up to `count` spots around them), then strikes there: visual-only bolts with
  our own damage in a 2.5-block radius, so no fires and no charged creepers.
Beams now start at the `head` part when the boss has one (a dragon breathes from its mouth, not its eyes).

## D98. Weak points that depend on flight
- `exposed_in` takes `@grounded` and `@airborne` next to phase ids: the core is open (3x) only while she stands, 0.2x in the air.
- A breakable part with `break_slow` on a flyer **grounds** it for `land_ticks` when it breaks (break a wing, she falls and must land).
**Why:** the fight's rhythm is "bring her down, then punish": crash dives and broken wings are the two ways down.

## D99. The fight (three phases)
1. **Skyborne** (100 to 65%). In the air: breath (a beam at the target that sweeps in four steps), dive, crash dive, air gust. On the
   ground (after a crash): bite, tail strike, ground gust. The core is the grounded weak point; the crest a climb-only one.
2. **Tempest** (65 to 30%). The wings open as weak points (140 hp each; breaking one grounds her). She starts to shake off climbers.
3. **Storm** (30 to 0%). Phase enter with the core flaring; lightning from anywhere (roar in the air, roar on the ground), longer
   breath sweeps, shorter pauses.
Rule a player can learn: "dodge the dive, and when she crashes, climb or hit the core; break a wing to keep her down."

## What 0.7 does not have (see CHANGE.md "Open work")
- Sounds are a list (`docs/sounds/storm_wyrm_SOUNDS.md`); the fight uses vanilla sounds until real ones are made.
- No arena structure for her perch yet (the King has his throne hall); she fights wherever she is placed.
- Steering in the air is the 0.4 flyer movement (circle, approach, keep distance); no banking turns on the entity (the `fly` clip banks).
