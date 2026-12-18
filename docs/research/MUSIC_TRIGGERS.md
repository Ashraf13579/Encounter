# Music Triggers: study for Encounter (18 Dec 2026, Claude as coordinator)

Ashraf asked for this study before pushing 0.3. Music Triggers is Ashraf's own mod (`C:\Users\Ashraf\Desktop\MusicTriggers`, mod id
`musictriggers`, NeoForge 1.21.1, v0.1.0, GitHub Ashraf13579/musictriggers; its notes: `docs/PROJECT_NOTES.md`). WMD already talks to it.

## What it is
A server-configured music system: admins upload songs (ogg or mp3, or from links) in an in-game GUI. The songs sync to every client once,
cached by hash. **Triggers** in `config/musictriggers/triggers.json` (also edited in the GUI) decide what plays: priority wins, per player or
shared ("everyone hears the same moment"), loop, fade, linger, delay, cooldown, once.
**Conditions** include:
- world: time, weather, moon, dimension, biome, named 3D areas (with a selection wand);
- the player: health below a value, underwater, in the air, dead;
- fighting: fighting mobs, PvP, a raid;
- nearby entities: **boss** (ids or entity tags such as `#c:bosses`, within a radius), any entity within a radius;
- **named events** (`"event": [...]`, active for `event_seconds`, optional `event_radius`, or only for the players it was fired for);
- **server flags**; who (player, team, tag, admin); OR rules with NOT.
Triggers can also act: stingers, titles, set or clear flags, fire events.

## The integration door
- `com.ashraf.musictriggers.api.MusicTriggersApi`:
  - `registerEvent(name)`: shows the event in the GUI picker before it ever fires;
  - `fireEvent(level, name, pos)` and `fireEventFor(level, name, pos, players)`;
  - `setFlag(name, on)` and `isFlagOn(name)`.
  - Server thread only.
- WMD uses it through **reflection** (`MusicTriggersHook`): no build dependency either way, every call does nothing when Music Triggers is
  absent, all names are registered at server start, names are a "player contract" (add, never rename), flags are switched off at server start.
- WMD's Warden fires `wmd:boss_intro`, `wmd:boss_stage_1..3`, `wmd:boss_enrage`, `wmd:boss_defeated` and re-fires the current stage every
  few seconds so the trigger stays on during the fight, only for the players in the fight.
- **But WMD also plays its own Warden music** (`ClientWardenMusic`: looping stage tracks, fades, one-shots, vanilla music held off), so
  the fight has music without any other mod. A client setting turns it off for players who score the fight with Music Triggers.
- WMD's dev game loads Music Triggers from `../MusicTriggers/build/libs/musictriggers-0.1.0.jar` (built 18 Nov) via a gradle switch.

## State of Music Triggers (from its own notes)
Most slices say "compiles, NOT tested in game". Ashraf tested YouTube import on his AMP server (works). It fights other mods' music managers
by stopping the MUSIC sound channel every tick while it owns the music. That is something to keep in mind if Encounter plays its own music
at the same time, because the two would fight.

## My opinion: what Encounter should do (decision D39, written into VERSION_0.4.md)
1. **Built-in boss music, like WMD's Warden.** A boss fight without music feels empty, and most players will not have Music Triggers.
   - A boss can name its tracks per phase in a separate file `data/<ns>/encounter/boss_music/<boss>.json` (the boss JSON codec is at its field limit).
   - Each phase gets a looping track, and intro, phase_enter and defeated get one-shots. The tracks are sound events from resource packs.
   - Only the players in the arena hear it. Vanilla music is held off and fades between phases.
   - A client setting turns it off.
2. **A Music Triggers bridge, the WMD way.** Reflection, no dependency, names registered at server start, a player contract.
   - Boss events: `encounter:<boss>_start`, `encounter:<boss>_phase_<phase id>`, `encounter:<boss>_defeated`, `encounter:<boss>_wiped`.
   - Generic boss events: `encounter:boss_start`, `encounter:boss_defeated`, `encounter:boss_wiped`.
   - Party and alignment events: `encounter:party_level_up`, `encounter:tier_<faction>_<tier>`.
   - All fired only for the players in the fight, or the party, or the player, and the phase event is re-fired every 10 s while the fight lasts.
   - This lets admins score Encounter fights in the Music Triggers GUI with their own songs.
3. **Tag Encounter's boss as `#c:bosses`.** Music Triggers' `boss` condition, and other mods that respect the common tag, then see Encounter bosses as bosses with no code at all.
4. **No double music.** When a boss has built-in tracks and Music Triggers also scores it, they fight over the channel. Rule:
   - the built-in music steps aside while Music Triggers is playing a song for that player (checked through the bridge);
   - or the admin leaves the built-in `boss_music` out.
   - Documented for map makers.
5. **Testing:** the dev game can load the Music Triggers jar the way WMD does (a gradle switch), and the harness checks that the events fire
   and the built-in tracks play. Music Triggers itself is not changed from Encounter. That is a separate project with its own rules (Ashraf commits it himself).
