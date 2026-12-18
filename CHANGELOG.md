# Encounter changelog

## 0.1.0
- Bosses are defined in JSON: stats, model, boss bar, phases, abilities, hitboxes, loot, reset and respawn. Edit and `/reload`.
- Thirteen abilities, each with a warning first: aoe_circle, shockwave, projectile, beam, pull, dash, leap, teleport, summon, effect, heal, shield, command.
- Our own projectile (particle trail, gravity, homing, explosion); the vanilla fireball is still available.
- Attacks never hurt the boss's own summons.
- Boss bar colour and style per boss, and per phase.
- Hitbox parts with weak points, armour, breakable parts and phase-only exposure.
- A lost fight resets the boss (heal, phase 0, parts repaired, summons removed).
- Placed bosses come back by rules: cooldown (real or game time), players nearby, day or night.
- Loot: drop at the boss or a roll for every player who hurt it, plus normal loot tables.
- Two model styles: a scaled vanilla humanoid, or GeckoLib files.
- Commands: `/encounter list | spawn | place | spawners | respawn | unplace | reset | kill`.
- Dash now really lunges (about speed x 10 blocks); pull really pulls even when it also damages.
- A tool to try one ability on its own: `BossFight.force` (used by the dev ability lab, which checks all 13 abilities in the real game).
- `body_hittable: false` lets crosshairs and arrows pass through the main body so weak points inside it can be aimed at.
- `/encounter errors` shows which boss files failed to load and why.
- Model folder `encounter_models` with `/encounter_models reload`: change a boss's model, texture or animations and see it without restarting.
- A JSON schema (`docs/boss.schema.json`) and a guide for writing bosses with ChatGPT or Claude (`docs/AI_BOSS_PROMPT.md`).
- Abilities can be limited with `max_uses` (1 = once per fight, e.g. a single heal), and phases can run commands when they start with `on_enter`.

## 0.2.0
- Parties: `/party create | invite | accept | leave | kick | promote | disband | list | ff`. Up to 6 players, saved with the world, clickable invites, friendly fire off by default. A leader who logs out hands the party to an online member.
- Bosses grow with the group: +50% health per extra player near the boss when the fight starts (set per boss with `scaling`, optional damage scaling).
- Party members share boss kills: everyone who hurt the boss, plus their nearby party, gets per-player loot and boss points.
- Alignment: factions from datapacks (the example is "Light and Shadow"). Killing things gains or loses points, tiers like Fallen, Neutral, Hero, and killing heroes or villains changes your standing. `/encounter faction show` for players.
- Events for other mods and the coming quests: boss fight start, phase change, wipe, defeat, party join/leave, alignment change.
