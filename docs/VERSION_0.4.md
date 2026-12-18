# Version 0.4: Boss tech (climbing, animated hitboxes, ability animations) and the improved Blender pipeline

Decided by Claude as coordinator on 2026-12-18 after Ashraf's answers: the three flagship body types (biped knight-king, quadruped
siege beast, flyer) and their order are approved; "copy the [Fantasia Blender] scripts but improve them"; and his idea: "a climb
ability to be able to jump on certain body types to have access to weak points". Decision numbers start at D30 (D17 to D29 are left
for 0.3, which is being built in parallel).

## Roadmap change (D30)
| Version | Name | Content |
|---|---|---|
| 0.3 | Party II | party screen, party XP, levels, perks (building) |
| **0.4** | **Boss tech** | bone-following hitboxes, ability/phase/death animations, climbing, flying movement, boss music and sounds; the improved Blender pipeline |
| 0.5 | First flagship | the biped knight-king, end to end: model, animations, fight, arena, music, judged in game |
| 0.6 | Quests | quest JSON, objectives, quest board, dialogue, party quests and party XP |
| 0.7 | Flagships 2 and 3 | quadruped siege beast (climbing showcase), flyer |
| 0.8 | PvP | arenas, team modes, alignment PvP |
| 0.9 | Editors | boss editor GUI, quest/dialogue editors, animation timeline |
| 1.0 | Release | polish, balance, more bosses on the three rigs |
**Why bosses before quests:** Ashraf's energy is on the bosses, and one real flagship proves the whole chain (Blender, GeckoLib, animations
tied to telegraphs, parts on bones, climbing, music) early. That is the project rule "a vertical slice before breadth" (WMD paid for late
pivots). Quests do not depend on any of it, so moving them later costs nothing.

## D31. Climbing: grip points, not free climbing
**What:** a boss can list **climb points** (in its JSON, attached to bones): handholds on its body. A player who jumps against a climb
point and presses the use key grabs it and is held there (moving with the bone). From a grip the player can hop to a neighbouring grip
(direction keys) or let go (sneak). Weak points can be marked **reachable only while climbing** (for example a crystal on the beast's back).
A **stamina** bar drains while holding on (faster when the boss shakes); at zero the player falls. Bosses get a new ability, **shake_off**,
with a telegraph: hold on (costs stamina) or be thrown.
**Why grips and not free climbing:** a boss moves and animates every tick; free climbing on a moving, rotating shape means fighting
Minecraft's collision and the server's movement checks, and it desyncs between players. Holding the player at a fixed point on a bone uses
the same mechanism as riding (smooth on every client, server-checked) and is easy to read: the grip glows. It is the Shadow of the Colossus
idea in a form Minecraft handles well.
**Why it fits Encounter:** it is a party mechanic (one player climbs, the others keep the boss busy so it does not shake), it gives weak
points a reason to exist out of reach, and it makes big bosses feel big.
**Risks, tested early:** camera clipping inside the model (third-person and first-person), fall damage when thrown (the boss decides it),
other mods that change riding, two players on one grip (one per grip).

## D32. Hitbox parts follow animated bones
Parts get an optional `bone`: the part's position comes from that bone's animated position every tick (server side, from the animation
data, not the client's render), so a raised head or a swinging tail carries its weak point. Without `bone`, parts keep today's fixed offset.

## D33. Animations driven by the fight
Each ability may name a `windup` and a `release` animation (the wind-up plays for the ability's `telegraph` ticks), phases may name an
`enter` animation (with a short invulnerable window), and the boss names `idle`, `walk`, `hit` and `death`. GeckoLib plays them on every client.

## D34. The Blender pipeline, copied from Fantasia and improved
Fantasia's `boss_kit.py` and `boss_stage.py` are copied into `tools/blender/` (Ashraf's own code; Encounter still never depends on
Fantasia at runtime). Improvements, each from a lesson of the Fantasia study (`docs/research/FLAGSHIP_BOSSES_STUDY.md`):
- a **silhouette test** (black shape on light) rendered for every model, judged before texture work;
- export straight into the game's `encounter_models` folder and **judge in game** with the screenshot harness (day, night), not in Blender renders;
- a **standard rig contract** per body type (bone names for the biped, quadruped and flyer), so animations, parts on bones and climb points use the same names;
- a **standard animation set** (idle, walk, hit, death, phase enter, and windup/release per ability) checked by a script;
- **quality gates** before export: bone and cube counts, texture size and texel density, glowmask present for weak points, no floating parts.
The first use is a biped template rig with a blockout model, shown walking and idling in game.

## Notes from building the pipeline (C40, 2026-12-18): code changes the pipeline needs
The pipeline (`tools/blender/`, README there) is built and the biped template passes its gates; these need Java, so they are left
for the 0.4 code work (the pipeline session does not touch `src/`):
1. **Glowmask:** `GeoBossRenderer` should add `addRenderLayer(new AutoGlowingGeoLayer<>(this))`. The pipeline exports and checks
   `<id>_glowmask.png` (GeckoLib's naming), but without that layer nothing glows in game: weak points and eyes stay dark at night.
2. **Animations beyond idle/walk (D33):** today `BossEntity` loops `idle`/`walk` only. The models already carry the standard set
   (`hit`, `death` with `hold_on_last_frame`, `phase_enter`, `<ability>_windup` / `<ability>_release`, bare names). Suggested JSON:
   ability `"animation": "slam"` -> plays `slam_windup` for the telegraph ticks, then `slam_release`; a missing clip is skipped,
   never an error. A second GeckoLib controller (or triggerable animations) so the action clips override the idle/walk loop.
3. **Walk speed:** GeckoLib plays `walk` at a fixed speed. Scale the controller's animation speed by the boss's ground speed (a
   `walk_speed` in blocks per second per cycle, written by the pipeline into a small sidecar or the boss JSON) so feet do not slide.
4. **Harness:** a night shot and a close side view of the GeckoLib boss (today: one day scene, camera behind the player) would let
   the pipeline judge silhouettes in game by day and night, as D34 asks.

## D39. Boss music: built-in tracks plus a Music Triggers bridge (after the study in `docs/research/MUSIC_TRIGGERS.md`)
**What:** (1) built-in boss music from a separate file per boss, `data/<ns>/encounter/boss_music/<boss>.json`: a looping track per phase,
one-shots for intro, phase enter and defeated, sound events from resource packs, heard only by the players in the arena, vanilla music held off,
fades between phases, a client setting to turn it off; (2) an optional bridge to Ashraf's Music Triggers mod by reflection (no dependency, as WMD
does): events `encounter:<boss>_start / _phase_<id> / _defeated / _wiped`, generic `encounter:boss_start / _defeated / _wiped`,
`encounter:party_level_up`, `encounter:tier_<faction>_<tier>`, registered at server start, fired only for the players concerned, the phase
event re-fired every 10 s during a fight; (3) Encounter's boss entity in the `#c:bosses` tag; (4) the built-in music steps aside while Music
Triggers plays a song for that player.
**Why:** a boss fight needs music out of the box (most players will not have Music Triggers), and servers that do use Music Triggers should be
able to score Encounter fights with their own songs in its GUI. WMD solved the same problem the same way, so the names and habits match.

