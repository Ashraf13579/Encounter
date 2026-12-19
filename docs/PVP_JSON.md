# PvP matches: arena and mode files (0.9)

Design and reasons: `docs/VERSION_0.9.md` (D150 to D162). A **match** is one **mode** (the rules) played in one **arena** (the place),
or in a **field dome** raised on the spot when there is no arena. Both are datapack files, reloaded by `/reload`; problems show in
`/encounter errors`.

| Kind | Folder | Id |
|---|---|---|
| Mode | `data/<namespace>/encounter/pvp/mode/<path>.json` | `<namespace>:<path>` |
| Arena | `data/<namespace>/encounter/pvp/arena/<path>.json` | `<namespace>:<path>` |

## Playing

| Command | Does |
|---|---|
| `/pvp challenge <player> [mode] [arena]` | a challenge with [Accept] and [Decline], for 30 s. Default mode `encounter:duel`; arena `field` or none = a free arena that hosts the mode, else a field dome |
| `/pvp accept`, `/pvp decline` | answer a challenge (after a decline the same player waits 30 s to ask again) |
| `/pvp queue [mode]`, `/pvp queue leave` | wait for an opponent of the same size; a free arena is used, or a field dome when both stand within 48 blocks |
| `/pvp leave` | leave your match (you are out) |
| `/pvp list` | modes, arenas and running matches |
| `/pvp stats [player]` | wins, losses and draws per match type |
| `/encounter pvp start <mode> <arena or field> <players> vs <players>` | operators: start a match with these teams |
| `/encounter pvp stop <match>` | operators: stop a match now; nobody wins, it counts for nothing (no stats, no rewards) and everyone is sent back. A server shutting down stops matches the same way |

`/pvp` is a short form of `/encounter pvp`; turn it off in `config/encounter-common.toml` (`pvp.shortCommand`) if another mod owns it.

For team modes each side is a party: its leader challenges or queues, and the party's online members fight (the leader first, then in
join order, up to `team_size`). A player with no party is a team of one.

**What a match does to players:** at the start everything they carry and their health, hunger, effects, experience, game mode and
position are saved; they are healed, fed, put in adventure mode and given the mode's kit (if any) at their spawn. Nobody dies in a
match: a hit that would kill **eliminates** instead (spectate until respawn, or until the end). Containers and dropping items are
blocked. At the end everyone gets back exactly what they brought, where they stood. A player who logs out is out of the match and is
restored when they log in again (also after a crash).

## Mode file

```json
{
  "name": "Party Clash",
  "type": "team",
  "team_size": 6,
  "time_limit": 300,
  "countdown": 5,
  "lives": 1,
  "respawn_seconds": 3,
  "win": "last_standing",
  "friendly_fire": false,
  "rewards": [ { "faction": "encounter:light_and_shadow", "win": 10, "loss": 0, "draw": 0 } ],
  "moments": {
    "last_stand": [ { "effect": "minecraft:strength", "seconds": 15 }, { "effect": "minecraft:resistance", "seconds": 15 } ],
    "overtime": { "seconds": 60, "effects": [ { "effect": "minecraft:glowing", "seconds": 60 } ] },
    "first_blood": [ { "effect": "minecraft:speed", "seconds": 10 } ]
  }
}
```

| Key | Default | Meaning |
|---|---|---|
| `name` | required | shown in the HUD and chat (1 to 48 characters) |
| `type` | required | `duel` (1 vs 1), `team` (party vs party), `boss_assisted` (a team match with a neutral boss; needs `boss`) |
| `team_size` | 1 | most players a side, 1 to 16 (a duel is always 1) |
| `time_limit` | 300 | seconds of fighting, 30 to 3600 |
| `countdown` | 5 | seconds before "Fight!", 0 to 30; nobody moves from their spawn or deals damage meanwhile |
| `lives` | 1 | per player, 1 to 99; 0 = unlimited (only with `win: score`) |
| `respawn_seconds` | 3 | the wait between an elimination and coming back (with lives left), 0 to 60 |
| `win` | `last_standing` | `last_standing`: a team with nobody left loses. `score`: each elimination of an opponent (or one by a fall or the boss) is a point for the other team; first to `score_to_win` |
| `score_to_win` | 0 | needed with `win: score` |
| `friendly_fire` | false | team-mates can hurt each other (the party setting does not apply in matches) |
| `kit` | none = own gear | a list of item stacks (`{ "id": "minecraft:iron_sword", "count": 1 }`, up to 41); armour and a shield are worn. Own gear comes back at the end either way |
| `field_radius` | 16 | the radius of a field dome for this mode, 4 to 64 |
| `rewards` | none | faction points per result (D158): `faction`, `win`, `loss`, `draw` (each -1000 to 1000) |
| `moments` | none | fight moments (D159), below |
| `boss` | none | the boss of a `boss_assisted` mode (D157), below |

**At the end of time** the team with the higher score (score matches), then more players standing, then more lives left wins. If
those are level and the mode has an overtime, overtime starts; after it (or with no overtime) more damage dealt wins; else a draw.

### Fight moments
| Key | When | Gets it |
|---|---|---|
| `last_stand` | a team (of 2 or more) is down to one player not out (not in `score` matches) | that player; everyone is told |
| `overtime` | `seconds` long, at the time limit when the match is level | `effects` to everyone still standing; a dome closes to half its radius over the overtime |
| `first_blood` | the first elimination of an opponent | the player who scored it |

An effect: `{ "effect": "minecraft:strength", "amplifier": 0, "seconds": 15 }` (amplifier 0 = level I, 0 to 9; seconds 1 to 3600;
up to 8 per moment).

### The boss (boss-assisted)
```json
"boss": { "id": "encounter:ash_warg", "boon_by": "last_hit", "respawn": 120,
          "boon": [ { "effect": "minecraft:strength", "seconds": 30 } ] }
```
- `id`: any Encounter boss. It appears at the arena's `boss` point (or a field dome's centre) when the fight starts, fights whoever
  is near or hurts it, and stays in the arena.
- `boon_by`: `last_hit` (the team that lands the killing blow) or `most_damage` (the team that dealt it more damage). That team's
  standing players get `boon`.
- `respawn`: seconds until it returns after dying (0 = once per match).
- A match boss drops no loot or experience and gives no faction points, party XP or quest credit; it is removed at the end.

## Arena file

```json
{
  "name": "The Sunken Ring",
  "dimension": "minecraft:overworld",
  "shape": { "type": "dome", "center": [100, 64, 200], "radius": 20 },
  "spawns": [
    { "team": 0, "pos": [100, 64, 184] }, { "team": 0, "pos": [104, 64, 185] },
    { "team": 1, "pos": [100, 64, 216] }, { "team": 1, "pos": [96, 64, 215], "yaw": 180 }
  ],
  "boss": [100, 64, 200],
  "modes": []
}
```

| Key | Default | Meaning |
|---|---|---|
| `name` | required | 1 to 48 characters |
| `dimension` | `minecraft:overworld` | the world it is in |
| `shape` | required | `{ "type": "dome", "center": [x, y, z], "radius": 4 to 128 }`: a half sphere on the centre's level (and 3 blocks below it for uneven floors); or `{ "type": "box", "min": [x, y, z], "max": [x, y, z] }`, 4 to 256 blocks a side |
| `spawns` | required | `team` 0 or 1, `pos`, optional `yaw` (else facing the centre). Both teams need one; up to 32; all inside the shape. Players of a team are spread over its points |
| `boss` | none | the boss point (needed for boss-assisted modes) |
| `modes` | `[]` = all | the modes this arena hosts |

The edge is drawn in particles: two rings on a dome, two lines round the walls of a box (red in overtime). No block is ever
placed or changed. Only one match uses an arena at a time. Players in a match cannot leave its space (they are put back); other players are pushed
out and cannot hurt match players or be hurt by them.

## The fight HUD
During a match a panel at the top left (moved down below the boss bars and the quest tracker when they would overlap, at any
GUI scale) shows the mode, the time left (red in the last 10 s and in overtime), both teams with how
many are standing (or their score) and your lives; at the end, Victory, Defeat or Draw.

## Shipped modes
| Id | Type | Rules |
|---|---|---|
| `encounter:duel` | duel | own gear, 3 min, 1 life, overtime 60 s with Glowing, +10 Light and Shadow for a win |
| `encounter:duel_kit` | duel | the same with an iron kit (sword, bow, 16 arrows, shield, food, iron armour) |
| `encounter:team` | team | up to 6 a side, 5 min, 1 life, last stand (Strength and Resistance 15 s), overtime |
| `encounter:team_deathmatch` | team | up to 6, unlimited lives, respawn 3 s, first to 10, first blood (Speed 10 s), overtime |
| `encounter:boss_brawl` | boss_assisted | up to 6, 7 min, 3 lives, the Ash Warg (boon to the last hit: Strength, Speed, Regeneration; back after 2 min), field dome 24 |

## Events and saved data
- Stats are saved on the player (`encounter:pvp_stats`): `duel.win`, `team.loss`, `boss_assisted.draw` and so on.
- The snapshot (`encounter:pvp_snapshot`) is saved on the player while they are in a match.
