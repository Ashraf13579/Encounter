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

## D40 to D49. Boss tech, as built (C43 to C55, decided by Claude while building D31 to D33; author docs in `docs/BOSS_JSON.md`)
- **D40. The server owns the clock, GeckoLib only plays.** One server `AnimClock` per boss holds the base loop (`idle`/`walk`) and one
  action clip (windup, release, hit, phase enter, death); it syncs `clip|seq|durationTicks|hold` in one entity data string, and every
  client's single GeckoLib controller restarts on a new `seq` and plays the clip stretched to `durationTicks` (so a windup lasts exactly
  the telegraph, whatever the clip's own length). **Why:** a telegraph is a promise to the player; if the clip came from client timers it
  could end before or after the hit. One controller (not two layered ones) because the biped clips key the same bones and GeckoLib has no
  per-bone blending, so a second layer would fight the first. A missing clip is skipped (the boss keeps its base loop), never an error.
- **D41. Bone positions come from a server copy of the rig.** Parts with `bone` and climb points are posed on the server by forward
  kinematics (`boss/anim/Rig`, `RigPose`) over `data/<ns>/encounter/rig/<model>.geo.json` + `.animation.json`, a copy of the model's
  client files (servers have no assets, and the geo file can't be read from a resource pack on a dedicated server). The server sends the
  posed part and grip offsets (`Pose` payload, ~36 floats) to trackers each tick they change, so hitboxes and grips match the server
  exactly instead of being guessed by each client. The FK is tested against Blender kit numbers (`RigPoseTest`). Molang expressions in
  a clip are read as 0 with a warning (server cannot evaluate them); `rig` in `animations` names another rig if the files differ.
- **D42. Phase enter: clip plus a window.** A phase's `enter_animation` (default the boss's `phase_enter`) plays when the phase starts
  (not for the first phase), and `enter_invulnerable` ticks (0 to 600) of no damage go with it, unless the source bypasses invulnerability
  (`/kill`). Abilities wait until the window ends. **Why:** the "the boss changes" moment should be seen, not cut short by burst damage.
- **D43. `body` sets the collision box in world blocks.** `"body": {"width", "height"}` is the real box (not multiplied by `scale`);
  without it the old box (1.95 x scale) stays. `body_hittable: false` with parts covering the model remains the way to make only the
  parts hittable. **Why:** the model scale is a render choice; authors measure the box they see.
- **D44. Climbing is riding on a grip.** Grabbing = `startRiding(boss, force)` and the boss places each rider at its grip every tick
  (`positionRider`), so it is as smooth as a horse on every client and the server checks it. Grab: use key in the air with a grip within
  `reach` (2) of the hands; the client only asks (`Grab` payload), the server picks the nearest free grip, rate-limits (5 ticks) and needs
  `min_grab` stamina. One player per grip. Hop: forward/back = up/down, strafe = left/right, to the best-aligned grip within `hop` (4)
  blocks. Sneak lets go (vanilla dismount). Stamina (100) drains `drain`/s holding, `drain` times `shake_drain` while the boss shakes, regains
  `regen`/s off the boss; 0 = fall ("You lost your grip!"). With the defaults a grip holds for 10 s (the knight: 12.5 s). `climb_only` parts can only be hurt by
  a player who is climbing this boss. Fall damage when thrown is the boss's choice (`safe_fall`, default false). The vanilla vehicle
  health bar is hidden; the HUD shows the grip bar instead.
- **D45. shake_off: brace by holding jump.** The new ability's telegraph shakes the boss (`phase_enter` or any `windup` clip) and drains
  stamina faster; when it fires, climbers holding jump pay `amount` (fraction) of their bar and stay, the others take `damage` and are
  thrown out from the boss at `speed`. **Why:** jump is already held by a passenger without other meaning, and the bar's "Hold on!
  (jump to brace)" says what to do; a choice between paying stamina and being thrown keeps the climber thinking.
- **D46. Glow only with a glowmask.** `GeoBossRenderer` adds GeckoLib's glowing layer only when `<texture>_glowmask.png` exists
  (checked once per texture, cleared on resource reload), so bosses without one render as before (no missing-texture spam).
- **D47. Flying: vanilla flying move control.** `"movement": {"mode": "fly"}` switches to `FlyingMoveControl` with no gravity, aiming
  `fly_height` above and `fly_distance` back from the target (above home when it has none), speed `fly_speed`. It lands in the phases of
  `land_in`, for abilities with `"land": true` (from the telegraph to `land_ticks` after), and to die. **Why:** the bee/allay control is
  tested by Mojang and syncs like any mob; a custom path-finder for 3D is not worth it before a real flying boss exists.
- **D48. Walk clip speed follows the ground speed.** `walk_speed` (blocks per second the walk clip covers at speed 1, from the
  pipeline) scales the walk clip (0.25x to 3x) so feet do not slide; `walk` plays above 0.4 blocks/s. The base loops are not
  phase-locked between server and clients (only action clips are), which is fine: part positions come from the server anyway.
- **D49. Death waits for the clip.** The body stays for `death_ticks` (default: the death clip's length + 10, 20 to 600) instead of
  vanilla's 20, without the red tint or the tip-over, and climbers are dropped at once. Codec: `BossDefinition` reached DFU's 16-field
  limit, so the four new blocks (`animations`, `body`, `movement`, `climb`) are a second map merged with `Codec.mapPair`; every old file
  still loads (tested on every shipped and example boss).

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


## D50 to D59. Boss music, as built (C60 to C64, decided by Claude while building D39; player docs in `docs/MUSIC.md`)
- **D50. The music file.** `data/<ns>/encounter/boss_music/<boss path>.json`, same id as the boss: `loop` (for every phase without its own),
  `intro`, `defeated`, `fade_in`, `fade_out`, `volume`, and `phases.<id>.loop / .enter`. Tracks are sound event ids from resource packs.
  A phase with no loop at all is silence. Any parse error means the file is not used (as D20 for progression files).
  **Why:** a separate file keeps the boss codec (at its field limit) untouched and lets a map maker add music to someone else's boss; a default
  `loop` makes the common case one line; sound events reuse Minecraft's own sound packs (streaming, `/reload` of resources, other formats later).
- **D51. Music Triggers names.** Exactly D39's events. `<boss>` and `<faction>` are the path for the `encounter` namespace and
  `<namespace>_<path>` for others (`/` -> `_`); phase ids and tier names lower case, other characters `_`. **No flags:** D39 names none, and Music
  Triggers' flags are server-wide, so a flag could not be "only for the players concerned". **Why:** short names for Encounter's own bosses (what
  D39 shows) and no clash between two packs' `dragon`.
- **D52. The server drives, the client follows.** The server sends cues (LOOP, ONESHOT, FINAL, STOP) and sends the current LOOP and the phase
  event again every 10 s; a client fades out after 30 s with no word. A one-shot cuts the loop (0.5 s) and the loop fades back in after it; a loop
  waits for a one-shot that is playing (the intro is never cut). **Why:** the same proven shape as WMD's Warden music; a lost packet, a late
  join or a server stop can never leave music stuck on.
- **D53. Who hears a fight.** Living non-spectators within the boss's `reset.radius` of its home (the area that keeps the fight alive), plus the
  participants (D9) within 128 blocks of the boss, checked every second: newcomers get the loop and the phase event (no intro), leavers a fade out.
  `defeated` goes to those plus every participant in the world. **Why:** it reuses the fight's own idea of "the arena", so music and fight agree.
- **D54. Stepping aside for Music Triggers: detected on the client.** The client sees Music Triggers' songs start (NeoForge `PlaySoundEvent`,
  sound ids `musictriggers:song/<hash>`), fades the boss music out while one plays and waits 20 s more (Music Triggers clears the MUSIC channel
  that long after its song); the loop then comes back. A loop stopped by anything else (a Music Triggers silence trigger, another mod) is retried
  after 5 s, not every tick. **Why:** Music Triggers' API has no "is a song playing for this player" call and Music Triggers decides on the
  client what plays; looking at its private fields would break on any change, the sound event is public behaviour. Client setting
  `music.yieldToMusicTriggers` (default on).
- **D55. How it sounds.** MUSIC slider, not placed in the world, vanilla music held off (`SelectMusicEvent` and the music manager) while a boss
  track plays or is due. The sound engine drops sounds while the Music or Master slider is at 0, so a loop is not counted as "stopped from
  outside" then (review C63; the first version wrongly relied on `canStartSilent`). A paused singleplayer game does not count as silence.
- **D56. Client config** `config/encounter-client.toml`: `music.bossMusic` (default on), `music.yieldToMusicTriggers` (default on). Each player
  decides; the server cannot force music on anyone.
- **D57. Errors in `/encounter music errors`** (and `/encounter music list`), registered from the music package instead of being added to
  `/encounter errors`. Boss and phase ids are checked when the command runs (the boss files reload in the same pass). **Why:** another session
  was editing the shared command class at the same time; a one-line merge into `/encounter errors` is easy later.
- **D58. Dev switch opt-in:** `-Pdev_musictriggers=true` loads `../MusicTriggers/build/libs/musictriggers-0.1.0.jar` into the dev game
  (`localRuntime`, never a dependency). WMD's switch is on by default; here it is off because `runs/client` is shared by the screenshot and
  two-player harnesses, whose results must not change.
- **D59. Sample music and the tag.** `test_warden` ships four short tracks (8 s siege loop, 6 s overdrive loop, 2 s sting, 4.5 s victory; 86 KB)
  synthesised by `tools/music/make_sample_music.py` from sine and saw maths: no samples, licence-clean (CC0). `#c:bosses` lists only
  `encounter:boss` (not its projectiles or summons).
- **Known limits (review C63, accepted):** Music Triggers also holds the music channel while a song downloads and during a Silence trigger;
  Encounter cannot see those, so its loop is stopped and retried every ~7 s there (inaudible: the channel is held). A player in two fights at
  once hears one fight's end silence the other until its next 10 s refire. A phase with no loop (and an intro-only file) lets the one-shot
  finish and then is silent.
