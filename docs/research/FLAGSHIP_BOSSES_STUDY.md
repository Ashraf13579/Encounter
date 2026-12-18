# Flagship bosses: a study of the Fantasia bosses, and a proposal for Encounter

Written by Claude (coordinator) on 2026-12-18 for the talk with Ashraf. Fantasia is independent of Encounter (Ashraf, 18 Dec): nothing here
makes Encounter depend on Fantasia; it only asks what worked there.

## What was studied
`Fantasia/docs/BOSSES.md`, decisions D108 to D113 and D122, the four model passes (stills and game files in `docs/previews/boss_*`),
and the Blender kit (`tools/blender/boss_kit.py`, `boss_stage.py`, one script per boss and arena).

| Boss | Bones | Cubes | Texture | Clips | State |
|---|---|---|---|---|---|
| Maren (Water) | 96 | 586 | 512 x 512 + glowmask | rise, roar, charge, throw, recover, hit | approved as the quality bar (D110) |
| Orogen (Earth) | 53 | 462 | 512 x 1024 | wake, roar, dig, throw, recover, hit | second pass after "a bit too weak" (D113) |
| Aurel (Light) | 104 | 347 | 512 x 256 | arrive, dawn, aim, sunray, glare, volley, hit, idle | model clip only |
| Vesper (Darkness) | 129 | 312 | 512 x 128 | emerge, drift, bolts, glyphs, nightcloak, hollow star, hit, idle | model clip only |

None of the four has been in the game yet: D110 lists "the GeckoLib export in runClient and a looping idle" as still to check.

## What Fantasia got right (worth keeping as rules)
1. **One clear rule a player can learn** ("crack the body, then hit the core"), the same for every boss of a family.
2. **Every attack has a tell and a counter**: a warning at least 0.6 s ahead, no stun longer than 2 s, nothing unanswerable.
3. **The arena is part of the fight**: walls of water close in, pillars break, lamps must be lit.
4. **You learn by surviving**: the boss uses the thing it teaches.
5. **Music in layers per phase**, one theme per boss.
6. **One model to a high bar first** (Maren) before making the rest: a quality reference (Mowzie's Mobs level: sculpted shapes from many small turned cubes, a face with character, hand-painted texture and glowmask, animation with anticipation and follow-through).

## What the pictures show (my opinion)
- **Maren** is the strongest: a clear silhouette (a body rising out of a whirlpool), a glowing core you want to hit, a crown that reads from far away. The texture is very busy (many light pixels), which may shimmer at a distance in game.
- **Orogen** has a silhouette problem, not a detail problem: from the front it reads as a pile of blocks with lights. You cannot tell where the head and legs are. More detail would not fix that; a stronger shape would (a clear head, a raised back, legs that read as legs).
- **Aurel** is the best-looking render, but it relies on bloom: white light on a white-gold figure in a bright desert. In plain Minecraft, without shaders, it will likely become a white blob. It needs dark contrast in its own shape.
- **Vesper** is atmospheric but nearly invisible: a thin dark figure in a dark room. That is the point of the fight (light the lamps), but in a real game the player must still read where it is. It needs a strong emissive outline even in the dark.
- **Pipeline:** the kit is good and fast (one script per boss), but every model was judged in Blender renders, not in the game. Render lighting (bloom, soft shadows, coloured fog) hides problems the game will show.
- **They do not transfer to Encounter as they are.** Each is built around Fantasia's magic: marks, reactions, Ward, Blink, elements. Encounter players fight with swords, bows and whatever other mods give them.

## Lessons for Encounter's flagship bosses
1. **Silhouette first:** a black-shape test (the model filled black on a light background) must read as the creature before any texture work.
2. **Judge in the game, not in Blender:** Encounter already has what Fantasia lacked: GeckoLib rendering in game, the `encounter_models` hot-reload folder (about 1 s per change) and a screenshot harness. Every pass is screenshotted in game, with and without shaders, by day and by night.
3. **Readable in plain Minecraft:** glowmask on the parts that matter (weak points, eyes, the attack's charging part), contrast against its arena.
4. **A full animation set, tied to the fight:** idle (looping), walk, one wind-up and one release per ability (the wind-up length equals the ability's `telegraph`), hit, phase change, death. Fantasia's sets have no walk and no death.
5. **Use Encounter's systems:** hitbox parts that open and break, party mechanics, alignment, map-maker reuse.

## Technical gaps to close before the first flagship (my recommendation: a "boss tech" step)
- **Hitbox parts that follow animated bones.** Today parts are fixed offsets that turn with the body. A swinging tail or a raised head must carry its hitbox, or weak points lie.
- **Animations triggered by abilities and phases.** Today GeckoLib plays only idle and walk. Abilities need to name their wind-up and release animations in the boss JSON.
- **Death and phase-change animations**, and a short invulnerable window while a phase change plays.
- **Movement types:** walking only today. A flyer (wyvern or dragon) needs a flying movement mode.
- **Boss music and sounds** from the boss JSON (sound events per phase and per ability).

## Proposal: three flagships, three body plans
Three different skeletons, so most of the other 20 or so bosses reuse one of the three rigs and its animation set.

1. **Biped (a humanoid knight-king):** a 2.5x undead or fallen knight. It starts as a duel, then calls its court, then shatters its armour. Armour plates are breakable parts; the heart opens only in the last phase.
   - Proves: armour plates as parts, wind-up animations tied to telegraphs, phase-change animation.
   - Template for knights, giants, golems and cultists.
2. **Quadruped (a siege beast):** a heavy four-legged beast with weak points on its back and legs that break to slow it. It has a tail sweep (shockwave) and a charge (dash).
   - Party mechanic: it turns to face whoever hurt it most, so a second player can reach the back.
   - Proves: hitboxes following bones (legs and tail), threat targeting.
   - Template for wolves, drakes and beasts.
3. **Flyer (a wyvern or storm dragon):** it fights in the air and lands to slam, which exposes a weak point. It uses a breath beam, and a dive that is a telegraphed dash.
   - Proves: flying movement, aerial telegraphs.
   - The type players ask for most.

Order: biped first, because it is the cheapest rig and proves the animation and part tech. Then the quadruped, then the flyer.
