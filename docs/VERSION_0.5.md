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
