# Parties, boss scaling and alignment (0.2), party screen, levels and perks (0.3)

Design and reasons: `docs/VERSION_0.2.md` (decisions D5 to D11) and `docs/VERSION_0.3.md` (D12 to D25).

## Parties (every player can use these)

`/party` and `/encounter party` are the same (the short form can be turned off in the server config if another mod uses `/party`).

| Command | Who | Does |
|---|---|---|
| `/party` | anyone | opens the party screen (below) |
| `/party list` | anyone | your party as text: name, level, XP, its leader (*), everyone's health, friendly fire on or off |
| `/party create` | anyone not in a party | makes a party with you as leader |
| `/party invite <player>` | leader (or anyone, which makes a party) | sends a clickable [Accept]; it lasts 60 s |
| `/party accept`, `/party decline` | invited player | joins, or turns the invite down |
| `/party rename <name>` | leader | names the party (1 to 24 characters, no formatting codes) |
| `/party leave` | member | leaves; a leaving leader hands over to the next member; the last one out ends the party |
| `/party kick <name>`, `promote <name>`, `disband` | leader | remove someone (works for offline members too), hand over leadership, end the party |
| `/party ff on` / `off` | leader | friendly fire between members (off by default) |

- At most 6 players (server config `party.maxSize`, `serverconfig/encounter-server.toml` in the world).
- The short `/party` can be turned off in `config/encounter-common.toml` (`party.shortCommand`), read at startup.
- When the leader logs out, the first member still online becomes leader.
- Parties are saved with the world and survive restarts. Invites are not saved.
- Mods can listen to `PartyEvent.Joined` and `PartyEvent.Left`.

## The party screen (0.3)

Press **O** (rebind it in Controls, category "Encounter") or type `/party`. Press O or Esc to close.

- **Top:** the party's name, level, how long it has existed ("together for 3 days") and an XP bar to the next level.
- **Members:** the crown marks the leader, your own name is cyan, online members show a health bar (hover for the numbers), offline members say "offline". The leader has **Kick** and **Lead** (make leader) next to each member.
- **Perks:** every perk of the server's progression with the level it needs; unlocked ones are green. Scroll with the mouse wheel if there are many.
- **Bottom:** a name box. Type a player's name (Tab completes online players) and press **Invite** (or Enter), or type a party name and press **Rename** (leader). **Friendly fire**, **Disband** (leader) and **Leave**.
- Not in a party: **Create a party**, or Invite someone (that makes the party). An invite shows "X invites you to Y" with **Accept** and **Decline**.
- The server's answer to every button shows above the bottom row (green when it worked, red with the reason when not) and in chat. The screen and the commands use the same rules and messages.
- The screen only asks the server; the server checks every request (and limits how fast a player can send them).

## Party levels, XP and perks (0.3)

A party earns XP by playing together, never by one player alone. The level follows from the XP; the XP stays when members come and go, and a disbanded party loses it.

| Source | Default XP | When |
|---|---|---|
| Time together | 10 per minute | at least two members online, alive and within 64 blocks of each other |
| Kills | 2 | a member kills a hostile mob while another member is within 32 blocks (at most 40 kill XP per minute per party) |
| Boss kills | 100 + 0.2 x the boss's health | 2 or more members took part (hit it, or were near a member who did); the warden (300 health) gives 160 |
| Quests (0.4) and other mods | any | `PartyProgress.grant(server, partyId, amount, reason)` |

A new level shows a title to every online member and lists the perks it unlocked. Default levels and perks (`data/encounter/encounter/party/progression.json`):

| Level | Total XP | Perk |
|---|---|---|
| 2 | 150 | Speed I aura (members within 16 blocks of another member) |
| 3 | 400 | +10% party XP |
| 4 | 800 | +10% experience from orbs while a member is within 32 blocks |
| 5 | 1400 | 15% chance of one extra per-player boss loot roll |
| 6 | 2200 | Regeneration I aura |
| 7 | 3300 | +1 party slot |
| 8 | 4700 | +10% party XP (20% in total) |
| 9 | 6500 | +15% extra boss loot chance (30% in total) |
| 10 | 9000 | Resistance I aura, +10% experience (20% in total) |

So about 15 minutes together gives the first perk, and an evening of playing and fighting together reaches level 4 or 5.

### Your own progression (map makers)

Put `progression.json` in `data/<your namespace>/encounter/party/` of a datapack. It replaces the mod's file (only one file applies; `/encounter errors` lists problems). `/reload` applies changes at once, also to existing parties.

```json
{
  "xp": {
    "together_per_minute": 10, "together_radius": 64,
    "kill": 2, "kill_radius": 32, "kill_cap_per_minute": 40,
    "boss_base": 100, "boss_per_health": 0.2, "boss_min_members": 2
  },
  "aura_interval_seconds": 4,
  "levels": [
    { "level": 2, "xp": 150, "perks": [ { "type": "aura", "effect": "minecraft:speed", "amplifier": 0, "radius": 16 } ] },
    { "level": 3, "xp": 400, "perks": [ { "type": "party_xp_bonus", "amount": 0.1, "name": "Bonded" } ] }
  ]
}
```

- `levels`: level 2, 3, 4 ... in order, each with the **total** XP needed (rising). Level 1 needs nothing. Up to 100 levels.
- Every `xp` key is optional (missing ones are 0, so no XP from that source; radii default to 64 and 32, `boss_min_members` to 2, `kill_cap_per_minute` 0 means no cap).
- Perk types:

| `type` | Uses | Does |
|---|---|---|
| `aura` | `effect` (any effect id), `amplifier` (0 = I), `radius` (default 16) | the effect on every member within `radius` of another member, refreshed every `aura_interval_seconds` |
| `boss_loot_bonus` | `amount` (chance, above 0 up to 1) | chance of one extra per-player loot roll from bosses (`per_player` loot only) |
| `party_xp_bonus` | `amount` (0.1 = +10%) | more party XP from every source |
| `max_size_bonus` | `amount` (whole number) | more party slots on top of `party.maxSize` |
| `xp_bonus` | `amount` (0.1 = +10%), `radius` (default 16) | more experience from orbs while another member is within `radius` |

- Perks of one type add up across levels; the same aura effect twice keeps the strongest amplifier and the widest radius.
- `name` (optional, up to 48 characters) replaces the description shown on the screen.
- Raising the XP thresholds can lower a party's level; lowering `max_size_bonus` never removes members (the party just takes no new ones).

### Events for other mods

`PartyXpEvent` (party, amount after bonus, new XP, reason: `together`, `kill`, `boss` or whatever `grant` was given) and `PartyLevelEvent` (party, old and new level), on `NeoForge.EVENT_BUS`, server side.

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
    { "kill_boss": "encounter:hollow_king", "points": 150 },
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

On `NeoForge.EVENT_BUS`, server side: `BossFightEvent.Start` (players counted), `PhaseChange` (from, to, phase id), `Wiped`, `Defeated` (participants); `PartyEvent.Joined` / `Left`; `PartyXpEvent`, `PartyLevelEvent` (0.3); `AlignmentChangedEvent`.

## Tested with two real players

`python tools/mp_pair.py` starts two real game clients ("Dev" hosts a LAN world, "Dev2" joins) and checks, with real chat commands, real attacks and the party screen: Dev invites through the screen and Dev2 accepts through its own screen, both screens show what the server has, friendly fire off then on, party XP from a mob killed together, the boss scaling to 2 players, a party member who never hit the boss sharing loot, points and party XP, and leader handover. It prints a PASS/FAIL summary. Not covered yet: more than 2 players, a dedicated server with real players, ping and lag.
