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
