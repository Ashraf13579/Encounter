# Boss music (0.4, D39, D50 to D59)

Two ways to score a boss fight, usable together:
1. **Built-in music**: a file per boss in your datapack, tracks from a resource pack. Works with no other mod.
2. **Music Triggers** (Ashraf's music mod, optional): Encounter fires named events; admins pick them in Music Triggers' GUI and give them songs.

Encounter's boss entity is also in the common tag **`#c:bosses`**, so Music Triggers' `boss` condition (and other mods that use the tag) see
Encounter bosses with no setup.

## 1. Built-in music

File: `data/<namespace>/encounter/boss_music/<boss path>.json`, the **same id as the boss file** (`data/encounter/encounter/boss/test_warden.json`
-> `data/encounter/encounter/boss_music/test_warden.json`). Reloaded with `/reload`.

```json
{
  "loop": "encounter:music.test_warden.siege",
  "intro": "encounter:music.test_warden.sting",
  "defeated": "encounter:music.test_warden.defeated",
  "fade_in": 40,
  "fade_out": 60,
  "volume": 1.0,
  "phases": {
    "overdrive": { "loop": "encounter:music.test_warden.overdrive", "enter": "encounter:music.test_warden.sting" },
    "meltdown":  { "loop": "encounter:music.test_warden.overdrive", "enter": "encounter:music.test_warden.sting" }
  }
}
```

| Field | Meaning | Default |
|---|---|---|
| `loop` | looping track for every phase that has no `loop` of its own | none |
| `intro` | played once when the fight starts; the first loop waits for it to end | none |
| `defeated` | played once when the boss dies; then the music ends | none |
| `fade_in` / `fade_out` | ticks (20 = 1 s), 0 to 1200 | 40 / 60 |
| `volume` | 0 to 1 (on top of the player's Music slider) | 1.0 |
| `phases.<phase id>.loop` | this phase's own loop | the boss's `loop` |
| `phases.<phase id>.enter` | played once on entering this phase (cuts the loop, which comes back after it) | none |

- Every track is a **sound event id** from a resource pack: `assets/<namespace>/sounds.json`, for example
  `"music.test_warden.siege": { "sounds": [ { "name": "encounter:music/test_warden_siege", "stream": true } ] }` with the file at
  `assets/encounter/sounds/music/test_warden_siege.ogg` (Ogg Vorbis). Use `"stream": true` for music. Cut loops to loop seamlessly.
- A phase with no loop at all (no own `loop`, no boss `loop`) is **silence**: a loop still playing fades out, an intro or `enter` one-shot
  plays to its end.
- Who hears it: players in the arena (within the boss's `reset.radius` of its home) and the fight's participants within 128 blocks. A player who walks
  in during the fight gets the loop at once (no intro); one who walks out hears it fade. Everyone who took part hears `defeated`.
- The server repeats the current phase every 10 s, so a client that missed something catches up; with no word from the server for 30 s the
  music fades out by itself.
- Vanilla music is held off while a boss track plays. Boss music plays on the **Music** volume slider.
- **Mistakes:** `/encounter errors` (op; music problems are listed with the boss, faction and party files since 0.7) or `/encounter music errors` (music only) lists files that failed to load (bad JSON, a sound id that is not one, no track at all) and files whose
  boss or phase ids do not exist. `/encounter music list` lists the loaded files. A sound id missing from every resource pack shows as a warning in the
  client log (`Boss music: sound '...' is in no resource pack`), and that track is silence.
- **Players** can turn it off in `config/encounter-client.toml`: `music.bossMusic = false`.
- **The Hollow King (0.5)** has `boss_music/hollow_king.json` with ids `music.hollow_king.{duel,court,hollow,intro,sting,victory}`; for now
  those ids play the test warden's placeholder files (D65: real tracks wait for Ashraf's approval of the cost). Real tracks replace only the
  `name` entries in `sounds.json`, nothing else.

## 2. Music Triggers events

When Music Triggers is installed (any 18 Nov 2026 or newer jar), Encounter sends these events, **only to the players concerned**, and lists them
all in Music Triggers' Event picker at server start and after `/reload`. The names are a contract: they are only ever added to, never renamed.

| Event | When | Who |
|---|---|---|
| `encounter:<boss>_start` and `encounter:boss_start` | the fight starts | players in the arena |
| `encounter:<boss>_phase_<phase id>` | the fight starts (first phase), each phase change, and **again every 10 s** while the phase lasts | players in the arena (newcomers at once) |
| `encounter:<boss>_defeated` and `encounter:boss_defeated` | the boss dies | arena players and everyone who took part |
| `encounter:<boss>_wiped` and `encounter:boss_wiped` | the fight is lost or reset | the players who were in the arena |
| `encounter:party_level_up` | a party reaches a new level | its online members |
| `encounter:tier_<faction>_<tier>` | a player's tier in a faction changes (the new tier) | that player |

- `<boss>` / `<faction>` is the file's path for the `encounter` namespace (`test_warden`) and `<namespace>_<path>` for any other
  (`mypack_dragon` for `mypack:dragon`); `/` becomes `_`. Phase ids and tier names are lower case, with anything but `a-z 0-9 _ - .` turned into `_`
  (`Great Hero` -> `great_hero`).
- Because the phase event is repeated every 10 s, a trigger with `"event": ["encounter:test_warden_phase_overdrive"], "event_seconds": 12` stays on
  exactly as long as the phase lasts. Example trigger:
  `{ "id": "warden_overdrive", "songs": ["my_song"], "priority": 50, "scope": "player", "loop": true, "when": { "event": ["encounter:test_warden_phase_overdrive"], "event_seconds": 12 } }`
- **No double music (D54):** while Music Triggers plays a song for a player, that player's built-in boss music fades out and waits; it comes back
  20 s after Music Triggers' song ends (Music Triggers keeps the music channel that long). If you score a boss fully with Music Triggers, you can also
  leave its `boss_music` file out. A player can turn the stepping aside off with `music.yieldToMusicTriggers = false` (then both play).

## Dev testing

- `./gradlew test` (names, timing, track choice, the client's music state machine), `./gradlew runGameTestServer` (`MusicGameTests`: which events
  and cues reach which players).
- Real client: `./gradlew runClient -I tools/music.init.gradle --console=plain` runs a scripted fight and logs `[Music]` lines (every decision and a
  status line per second). Add `-Pdev_musictriggers=true` to load `../MusicTriggers/build/libs/musictriggers-0.1.0.jar` (built there with `gradlew jar`);
  the harness then writes a song and a trigger on `encounter:test_warden_phase_overdrive` into the run's `config/musictriggers/` and checks that the
  built-in music steps aside. Music Triggers logs each event it receives at debug level: `Music event encounter:... for N player(s)`.
- The sample tracks of `test_warden` are synthesised by `tools/music/make_sample_music.py` (no samples: licence-clean, CC0).
