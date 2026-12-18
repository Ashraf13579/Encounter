# Parties, boss scaling and alignment (0.2)

Design and reasons: `docs/VERSION_0.2.md` (decisions D5 to D11).

## Parties (every player can use these)

`/party` and `/encounter party` are the same (the short form can be turned off in the server config if another mod uses `/party`).

| Command | Who | Does |
|---|---|---|
| `/party` or `/party list` | anyone | your party, its leader (*), everyone's health, friendly fire on or off |
| `/party create` | anyone not in a party | makes a party with you as leader |
| `/party invite <player>` | leader (or anyone, which makes a party) | sends a clickable [Accept]; it lasts 60 s |
| `/party accept` | invited player | joins |
| `/party leave` | member | leaves; a leaving leader hands over to the next member; the last one out ends the party |
| `/party kick <name>`, `promote <name>`, `disband` | leader | remove someone (works for offline members too), hand over leadership, end the party |
| `/party ff on` / `off` | leader | friendly fire between members (off by default) |

- At most 6 players (server config `party.maxSize`, `serverconfig/encounter-server.toml` in the world).
- The short `/party` can be turned off in `config/encounter-common.toml` (`party.shortCommand`), read at startup.
- When the leader logs out, the first member still online becomes leader.
- Parties are saved with the world and survive restarts. Invites are not saved.
- Mods can listen to `PartyEvent.Joined` and `PartyEvent.Left`.

## Boss scaling (boss JSON `scaling`)

```json
"scaling": { "health_per_player": 0.5, "damage_per_player": 0.1, "max_players": 6 }
```
When the fight starts the boss counts living players within `reset.radius` of its home (spectators and creative-mode players do not count). Max health becomes x(1 + health_per_player x (players - 1)) and all its damage (melee and abilities) the same with `damage_per_player`, capped at `max_players`. The health percentage is kept. The count is locked until the fight ends; a lost fight removes it. Defaults: +50% health per extra player, no damage scaling, 6 players. Without a `scaling` block a boss still scales with the defaults; set `"health_per_player": 0` to turn it off.

## Who took part in a boss kill

Every player who damaged the boss, plus their party members who were in the same world and within 128 blocks when it died. These players get `per_player` loot, `kill_boss` faction points and are listed in the `BossFightEvent.Defeated` event. So a healer or a part-breaker in the party never misses out.

## Alignment (factions)

A faction file, `data/<namespace>/encounter/faction/<name>.json`, defines a side and how players gain or lose standing with it. Players can be in every faction at once (points are per faction); "good and evil" is one faction from negative to positive. Example shipped with the mod: `encounter:light_and_shadow`.

```json
{
  "name": "Light and Shadow", "color": "gold", "min": -1000, "max": 1000, "start": 0,
  "tiers": [ { "name": "Fallen", "from": -1000 }, { "name": "Shadowed", "from": -300 }, { "name": "Neutral", "from": -50 },
             { "name": "Trusted", "from": 50 }, { "name": "Hero", "from": 300 } ],
  "rules": [
    { "kill": "minecraft:villager", "points": -25 },
    { "kill_tag": "minecraft:raiders", "points": 10 },
    { "kill_boss": "encounter:test_warden", "points": 100 },
    { "kill_player": true, "victim_min": 50, "points": -60 },
    { "kill_player": true, "victim_max": -300, "points": 40 }
  ]
}
```

- **Tiers**: listed from the lowest `from` to the highest; a tier applies from its `from` up to the next one. Crossing into a new tier shows "You are now <tier> of <faction>." Every change shows on the action bar.
- **Rules** (exactly one target each; several rules can match one kill and add up):
  - `kill`: an entity id. `kill_tag`: an entity type tag (with or without `#`).
  - `kill_boss`: a boss id; the points go to everyone who took part, not only the killer.
  - `kill_player`: killing a player, optionally only when the VICTIM's points in this faction are between `victim_min` and `victim_max`. The example makes killing Trusted or Hero players cost 60 and killing Shadowed or Fallen players give 40.
- `color` is a chat colour: black, dark_blue, dark_green, dark_aqua, dark_red, dark_purple, gold, gray, dark_gray, blue, green, aqua, red, light_purple, yellow, white.
- Points are kept through death and saved with the player. They are clamped to `min` and `max`.
- Errors in faction files show in `/encounter errors` with the boss errors.

| Command | Who | Does |
|---|---|---|
| `/encounter faction list` | anyone | all factions and their tiers |
| `/encounter faction show` | anyone | your points and tier in every faction |
| `/encounter faction show <player>` | operators | someone else's |
| `/encounter faction set <player> <faction> <points>`, `add ...` | operators | change points (e.g. from a quest reward or a command block) |

Mods (and the 0.3 quests) can listen to `AlignmentChangedEvent` (old and new points and tiers).

## Fight events (for other mods)

On `NeoForge.EVENT_BUS`, server side: `BossFightEvent.Start` (players counted), `PhaseChange` (from, to, phase id), `Wiped`, `Defeated` (participants); `PartyEvent.Joined` / `Left`; `AlignmentChangedEvent`.

## Tested with two real players

`python tools/mp_pair.py` starts two real game clients ("Dev" hosts a LAN world, "Dev2" joins) and checks, with real chat commands and real attacks: invite and accept, friendly fire off then on, the boss scaling to 2 players, a party member who never hit the boss sharing loot and points, and leader handover. Not covered yet: more than 2 players, a dedicated server with real players, ping and lag.
