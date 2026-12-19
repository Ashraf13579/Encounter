# Version 0.5: the first flagship, the Hollow King

Decided by Claude as coordinator on 2026-12-19 (Ashraf: "push and continue"; the look and story were left to Claude). Decision numbers: the
coordinator D60 to D69, the model session D70 to D74, the fight session D75 to D79.

## D60. Who he is (story)
**Aldric, the Hollow King.** He swore to guard his kingdom until the end of time, and kept the oath the only way left: he bound his soul into
his armour. The body inside is long gone; ghost-fire burns where his heart was. He still holds court in his ruined throne hall, and he still
duels anyone who walks in, because a king does not refuse a challenge.
**Why this one:** it uses every 0.4 system naturally: armour plates that break (parts with hp), a glowing heart that only shows when the armour
is gone (a part `exposed_in` the last phase, glowmask), a crown you climb up to strike (climb-only weak point), a court he summons (party
pressure), and a duel opening that teaches the moves before the fight gets wild. A fallen king is also the most reusable biped idea: knights,
paladins and undead lords later reuse the same rig and many clips.

## D61. Look (brief for the model session)
- About 5 blocks tall on the biped rig (scale to fit; the gates measure it).
- Silhouette first: very wide pauldrons, a tall jagged crown (bent spikes, one broken), a tattered cape to the ankles, a long two-handed
  greatsword. It must read as "king" in the black silhouette test, from far away.
- Colours: tarnished dark steel, dull old gold trim, a deep purple cape. **Ghost-fire cyan** (glowmask) in the visor slit, in cracks across
  the chest plate, and in the heart. Nothing else glows. This keeps him readable in plain Minecraft at night and in a dark hall.
- Quality bar: the Fantasia study's lessons. Sculpted shapes from many small, turned cubes (not stacked boxes), a hand-painted texture in
  the Minecraft layout (Ashraf can repaint in Blockbench), animation with weight: anticipation, follow-through, the cape trailing.
- In-game judging only: day, night, and in the throne hall, with screenshots, before calling it done.

## D62. The fight (three phases, about 5 to 8 minutes for a party)
1. **The Duel** (100 to 65%). Sword only, readable and fair: a wide **cleave** in front of him (new ability: an arc, not a circle),
   a **lunge** (dash), an overhead **slam** at your spot (leap/aoe at target). He **guards** now and then (shield). The **crown** is a weak
   point (2.5x) that you can reach by climbing his back to his shoulders.
2. **The Court** (65 to 30%). He raises his sword and calls his court: spectral knights (summons). Ghost-fire **beam** from the sword.
   His **pauldrons** are breakable plates; breaking both slows him. He starts to **shake off** climbers.
3. **The Hollow** (30 to 0%). Phase-enter: the armour cracks open with a roar; the chest opens and the **heart** shows (3x, exposed only
   now). He is faster, **teleports** behind a player, and ends combos with **Kingsfall**, a great slam with a shockwave you must jump.
Rule a player can learn: "break the armour, then strike the heart"; the crown is the reward for climbing.

## D63. The throne hall (arena)
A ruined throne hall: a raised throne at one end, two rows of broken pillars (cover from beams), cold braziers that light with ghost-fire
when the fight starts (`on_enter`), banners. About 40 x 30 blocks, roof partly fallen so the sky shows. Shipped as a structure the map maker
can place with a command, with the boss's spawn point on the throne. Placed bosses return by the respawn rules.
**Why:** a flagship is the fight AND the place; map makers get a ready set piece, and the hall's pillars make the beams fair.

## D64. Rewards and alignment
Per-player loot: a unique trophy item ("Crown Shard" for now, a material), plus gold and gear. +150 points in Light and Shadow (freeing the
king's soul). Party XP as for any boss kill.

## D65. Music
A proper theme in three layers (one per phase) plus intro and victory one-shots, through the 0.4 boss music system. Generating real music
costs money on the music tools; the rule is to quote the cost to Ashraf first. Until he approves, the fight uses placeholder tracks.

## D66. Work split
- **Model session:** the Hollow King model, texture, glowmask and every clip the fight needs (idle, walk, hit, death, three phase_enter,
  windup/release pairs for cleave, lunge, slam, guard, summon, beam, teleport, kingsfall), through the Blender pipeline and its gates, judged
  in game. Only `tools/blender/`, model asset files and its docs.
- **Fight session:** the new abilities (an arc cleave), the boss JSON with phases, parts on bones, grips and rewards, the throne hall
  structure and its place command, the trophy item, harness scenes for the whole fight, tests, docs. Starts on the template model (same bone
  names), swaps in the real model when the model session delivers.
- Same rules as before: one game client at a time, commit by path, CHANGE.md numbers C70 to C79 (model) and C80 to C89 (fight).

## D70 to D74. The model, as built (C70 to C74, decided by Claude in the model session; files in `docs/models/hollow_king/`)
- **D70. One model id, `encounter:hollow_king`, on the biped contract at scale 1.5, with fight bones of its own.** 26 bones, 158 cubes,
  5.63 blocks tall. Extra bones: `crown`, `core` (heart), `right_chest_plate` / `left_chest_plate`, `right_pauldron` / `left_pauldron`,
  tassets, a three-bone cape. **Why:** the fight needs the chest to open, the heart to be its own target and the pauldrons to come off
  (`hide_bone`), and those must be bones, not texture; keeping the biped contract means the server rig, grips and gates work unchanged.
- **D71. Key poses are solved, not typed; tracks are splines between them; feet are locked.** Each key lists where the sword grip and
  point go and a solver (`tools/blender/pose_solver.py`) finds the arm angles, keeping the left hand on a two-handed grip; clips are
  Catmull-Rom tracks through keys with eases, anticipation and overshoot, and the shins are pinned to the ground per sample.
  **Why:** a greatsword in two hands is the King's whole read; hand-typed angles left the hand off the grip and the feet sliding.
- **D72. The cape is simulated.** A damped spring chain over the three cape bones with a floor, driven by the body's motion; loops run
  several cycles to settle and close, one-shots start and end in the idle's cape state. **Why:** "the cape trailing" is what sells
  weight at a distance, and keyed by hand it either sticks to the body or pops at clip boundaries.
- **D73. The hollow is a set of clip variants plus phase base loops, not a second model.** `idle_hollow`, `walk_hollow`, `hit_hollow`
  and `*_hollow` abilities carry the chest doors open (75 degrees) and a heartbeat; `phase_enter_hollow` bursts them open. The fight
  picks them by phase `animations` (D77 b). **Why:** one texture and rig for all phases; the open state is data the fight already syncs.
- **D74. Look: palette, glow only where it means something, painters per material.** Tarnished steel brightened until it holds its value
  at night in the real client, dull gold kept for edges (it carries the shape in the dark hall), deep purple cloth; ghost-fire cyan only
  in the visor slit, chest cracks and heart (the fight's weak point, so the glow teaches where to hit). Each material has its own painter
  (brushed steel, gilt, tattered cloth, flame); box UV at 10.67 texels per block so Ashraf can repaint it in Blockbench. **Why:** the
  first in-game run showed a near-black king and a face-like crack pattern; the changes came from the screenshots (C73).

## D75 to D79. The fight, as built (C80 to C89, decided by Claude in the fight session; author docs in `docs/BOSS_JSON.md`)
- **D75. Cleave: a new arc ability, not a cone of circles.** `cleave` hits everything in front of the boss inside `radius` and within
  `angle` degrees (default 120) of the direction locked when the warning starts; a 0.75-block core right at the boss always counts, so you
  cannot hide inside his feet. The warning draws the arc's outline in flame plus a smoke sweep that fills it, and he stands still and faces
  the locked direction while it shows. The maths is pure (`boss/ability/Arc`, JUnit). **Why:** the duel's main swing must read as "get
  out of the front or get behind him"; a circle (aoe) teaches nothing, and a cone built from several circles leaks at the edges. Flame is
  now the one cue for "this is the edge of where it lands" (leap ring, cleave outline, and since C84 the shockwave's reach ring).
- **D76. Combos: `then` on an ability.** An ability may list up to 6 follow-ups that run right after it, in order, each with its own
  warning (no ability delay between them). A follow-up cannot have its own `then`; a phase change or a cut cancels the rest. **Why:**
  "teleports behind you, cleaves, then Kingsfall" is the hollow's signature and needs order the random picker cannot give; one level only
  keeps it simple to read and to validate, and every step still warns, so a combo is a sequence of fair hits, not one long unfair one.
- **D77. State that follows the fight: `on_reset`, a phase's own base clips, `hide_bone`.** (a) `on_reset` commands run from the boss
  (permission 2, output hidden) when a fight is lost, after he walks home and before his summons are removed. **Why:** `on_enter` can
  change the world (the braziers light, he gets faster); without a way to undo it a lost fight left the hall lit and a haste modifier
  on the respawned boss. (b) A phase may name its own `animations` `idle`, `walk` and `hit` (the server syncs the base loops it
  already sent as `idle|walk|speed`; a reset goes back to phase 0's). (c) A part may name a `hide_bone`: while the part is broken
  every client hides that bone (synced, saved with the broken state, shown again on reset). (b) and (c) were asked for by the
  coordinator for the King's model (his chest stays open through the hollow; broken pauldrons fall off). **Why:** general: any boss
  with a last-phase look or armour that comes off wants both, and both are data, not code per boss.
- **D78. The King's numbers and the fairness rules they follow.** 1200 health, armour 8, plain swing 8 (it has no warning, so it is his
  weakest hit; 12 landed six times in eight seconds in the real client), every ability at most 14 damage. Telegraph floors: 0.7 s for a
  swing or lunge, 1.0 s for a beam or a leap at your spot, 1.2 s for a shockwave (a closing ring tells you when to jump). Beams aim at the
  target's feet+1 (`at_target`), because a level beam from a 5-block boss's eyes passed over players' heads; the hall's full-height
  pillars block it (checked in the real client: hit in the open, not behind a pillar). Weak points follow the story: the crown 2.5x only
  while climbing, pauldrons (90 hp, open from the court) break and slow him 15% each, the heart 3x only in the hollow and 0.15x before.
  The pauldrons sit behind his forearm from the front: you break them from his side or his back, and since he turns to face his
  target, that means while a partner holds his attention, from his shoulder grips, or in the moment after he commits to a swing. Phases: duel 100-65 (cleave, lunge,
  slam, guard), court 65-30 (cleave, lunge, two wither skeletons three times at most, beam, shake_off), hollow 30-0 (+25% speed, faster
  cleave, teleport then cleave then Kingsfall, lunge then Kingsfall, beam, a harder shake_off). Checked by `HollowKingDataTest` so a later
  edit cannot quietly break them.
  Vanilla caps max health at 1024, which silently made him 1024 and stopped party scaling for any boss above 1024 / multiplier
  (found by the two-player run, C85); the mod now raises that cap to the boss file's limit (1,000,000) at start (`core/HealthCap`),
  as attribute-fix mods do. **Why not lower his health:** scaling for six players needs 3.5x, so every boss would have to stay under
  about 290 health.
  On his own model (C87) the crown, pauldrons and heart sit on the model's own bones (`crown`, `*_pauldron`, `core`), each
  clip pair is his (C72), and the heart box stands in front of the chest (offset 0.5): inside the torso box a real hit picked the torso.
  He does not stroll off his throne before the fight: new `movement` `"wander": false` (general, any placed boss; default true as before),
  because the real client showed him wandering 2 blocks off the throne within 3 seconds of being placed. The cleave's warning is 1.0 s in
  the duel and 0.9 s in the court (0.75 s in the hollow): at 0.9 s, walking straight back from melee range cleared the 5-block arc in
  only 5 of 7 real-client runs.
- **D79. The hall is a generated structure file, placed by `/encounter arena`.** `tools/structures/throne_hall.py` writes
  `data/encounter/structure/throne_hall.nbt` (31 x 14 x 40, seeded, so the same every time); a DATA structure block with metadata
  `encounter:boss encounter:hollow_king` on the throne marks the spawn, and `/encounter arena <structure> [corner] [rotation]` places any
  structure and turns each such marker into a placed spawner (respawn rules apply). Trophy: the Crown Shard (epic, stacks to 16, a material
  for later recipes). Music: `boss_music/hollow_king.json` with the three layers, intro, phase stings and victory, on placeholder sounds
  (the test warden's) until real tracks are approved (D65). **Why:** a script is reviewable and repeatable where a hand-built NBT is not,
  and still gives map makers a vanilla structure file they can open with a structure block; markers let any map maker's own hall carry
  bosses with no code.

## After 0.5: the King's open items (C91 to C94)

- **D100. `on_death`: a command list that runs the moment a boss dies, positioned at its home.** The braziers his first phase lights
  stayed lit after a kill (`on_reset` only runs after a lost fight). Positioned at home, not where he fell, because the commands tidy the
  arena and he can die up to 1.5 x the reset radius from it (a `fill` around the death spot missed half the hall); `@s` is still the
  boss, so `execute at @s` reaches where he fell. `on_reset` now runs the same way.
- **D101. The teleport marks its landing spot for the whole warning.** A ring of blue fire and rising portal particles 2.5 blocks behind
  the target (the same function picks the landing), following the target as it moves, and a low teleport sound at that spot when the
  warning starts: a player who hears it behind them can turn and step away. Before, the only warning was particles on the boss.
- **D102. Ground warnings are drawn on top of whatever stands there.** Each point of a ring or a cleave arc is raised to the top of the
  highest block within 2 above or below the floor that has open space over it: rubble, slabs and steps no longer hide the slam and
  Kingsfall rings (seen in the real client, C84). Inside a pillar it stays at the floor. The hall keeps its rubble.
- **D103. Walking into his arena starts the fight at once.** Before a fight, the nearest player the boss can see inside its reset radius
  is its target the same tick (vanilla's rules for who may be targeted: no creative or spectator players). Vanilla's target goal looks
  at random intervals and engaged a player standing in the hall 10 or more ticks later, sometimes seconds. Through a wall it still
  waits.
- **D104. The default grip `reach` is 2.5 (was 2.0).** Every boss shipped so far sets it: the King, the Behemoth and the test knight 2.5,
  Vaelith 3.0. 2.0 was the one value nobody used: from the ground it misses a grip at the hip of a 5-high boss once the boss turns. 2.5
  is the value the human-sized bosses were each tuned to, so a new boss climbs as they do without setting it; a winged or larger boss
  whose grips stand further apart raises it as Vaelith does. Not higher: at 3.0 and more a player can grab grips through the body's far
  side on a small boss.

