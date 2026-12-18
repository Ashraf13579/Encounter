# Version 0.2: Parties, boss scaling, alignment, fight events

Decided by Claude as coordinator on 2026-12-18 (Ashraf: "make decisions yourself while justifying the why and how"). Each decision says why.

## Why this version, and why now

- 0.1 already contains what the first roadmap called 0.2 (the ability library, telegraphs, hitboxes, wipe/reset), so the versions shift up by one.
- Ashraf's own priorities, in his words: "huge bosses can fight as a party", "a party system like evil and good: if you kill certain entities, you will get points or lose points", then quests and GUIs.
- Bosses exist now, so group play is the next thing players feel. Quests (0.3) need something to react to: boss kills, faction standing and party membership. So the hooks and the data they read come first.

## New roadmap (replaces the old 0.2 to 1.0 table)

| Version | Name | Content |
|---|---|---|
| 0.1 | Combat core | done: JSON bosses, 13 abilities, hitboxes, reset, respawn, loot, models, AI authoring |
| **0.2** | **Parties and alignment** | fight events for other mods and quests, parties, boss scaling by player count, party loot sharing, friendly fire, alignment factions with point rules and tiers |
| 0.3 | Quests | quest JSON, objectives (kill, collect, boss, talk, region, faction tier), quest board block, dialogue |
| 0.4 | PvP | arenas, team modes, boss-assisted PvP, alignment PvP rules |
| 0.5 | Editors I | boss editor GUI (phase timeline), test-arena button, model provider (other mods' mobs) |
| 0.6 | Editors II | quest and dialogue node editors, animation timeline viewer and keyframe edit (writes `encounter_models`) |
| 0.7 | Content | the first flagship bosses from the scripted Blender pipeline |
| 0.8 | Integrations | WMD and Fantasia bridges |
| 0.9 | Polish | balance, performance, multiplayer rounds, docs |
| 1.0 | Release | CurseForge and Modrinth |

## Decisions

### D5. Fight events on the NeoForge event bus
**What:** `BossFightEvent.Start`, `PhaseChange`, `Defeated` (with the list of players who took part), `Wiped`; `AlignmentChangedEvent`; `PartyEvent`. Posted on `NeoForge.EVENT_BUS`.
**Why:** quests (0.3), WMD, Fantasia and any other mod can react without depending on our classes beyond the event. NeoForge events are the standard way; a private bus would be invisible to other mods.
**How:** plain event classes in `core/events`, posted from `BossFight` and the new systems. GameTests listen and assert.

### D6. Parties are server-side, saved with the world, max 6 players
**What:** `/party create | invite <player> | accept | leave | kick <player> | disband | list | ff <on|off>`. A leader; invites expire after 60 s; the leader leaving passes leadership to the next member; the last member leaving disbands.
**Why max 6:** the Fantasia boss design (BOSSES.md section 6) already scales for "up to 6 players inside the dome"; keeping the same number makes the two mods agree. It is a server config number, not hard-coded.
**Why saved:** a party should survive a server restart or a player relogging during a long boss night.
**How:** pure `PartyBook` (no Minecraft classes: UUIDs only, so JUnit can test every rule) wrapped by `PartyData` (SavedData) and `PartyCommands`.

### D7. Friendly fire inside a party is off by default
**What:** damage from a party member to another member is cancelled unless the party turns it on (`/party ff on`).
**Why:** boss fights have area attacks and sweeps; accidental team damage is the most common frustration. Turning it on is one command for PvP groups.
**How:** `LivingIncomingDamageEvent` handler asking the pure `PartyBook.blocksDamage(attacker, victim)`.

### D8. Boss scaling by players in the arena, locked when the fight starts
**What:** boss JSON `scaling`: `health_per_player` (default 0.5 = +50% max health per extra player), `damage_per_player` (default 0), `max_players` (default 6). Counted: living, non-spectator players within `reset.radius` of the boss's home when the fight becomes engaged. Health keeps its percentage when the multiplier is applied. Removed on reset.
**Why +50% and locked at start:** WMD's Warden decision (BOSS_PLAN: "+50% per extra player within range, capped, locked when the fight starts") is already approved by Ashraf; locking stops the exploit of bringing players in after the fight started, or leaving to make the boss weaker. Everything is data, so Fantasia can use its own 0.7.
**How:** attribute modifiers (`encounter:player_scaling`) on max health and attack damage, applied in `BossFight.engage()`, removed in `resetFight()`. The multiplier maths is a pure function with unit tests.

### D9. Who took part (loot and events): damage dealers plus their party
**What:** a player counts as a participant if they damaged the boss, OR they are in a party with a damage dealer and were within 128 blocks of the boss when it died.
**Why:** healers, tanks and players who break parts but do little damage must still get loot; this is the "everyone who fought" rule Ashraf approved for Fantasia bosses (decision 4) without needing to track every kind of help.
**How:** `BossEntity` builds the set at death from `damageBy` plus party members; `per_player` loot and `BossFightEvent.Defeated` use the same set.

### D10. Alignment: data-driven factions with point rules and named tiers
**What:** `data/<ns>/encounter/faction/<id>.json`: name, colour, point range, start value, tiers (name and minimum points), rules: `kill` (entity id), `kill_tag` (entity type tag), `kill_boss` (boss id), `kill_player` (optionally only victims within a point range of this faction, so killing "good" players can make you "evil"). Points are per player and per faction, kept through death, saved with the player. Tier changes show a message and fire `AlignmentChangedEvent`.
**Why this shape:** Ashraf asked for "evil and good: kill certain entities, get or lose points". A faction file with rules covers that and any number of sides (good/evil, nations, guilds) without code. Tiers give quests (0.3) a simple condition ("requires Hero of the Order"). A sample "Light and Shadow" faction ships as an example.
**How:** pure `FactionDef` and `TierResolver` and rule matching (JUnit), a NeoForge data attachment for points (`copyOnDeath`), a `LivingDeathEvent` handler, and `/encounter faction` commands for operators and players.

### D11. Version end: tests, a real-client run, an independent review
Every 0.2 feature gets unit tests or GameTests; the real-client harness gets a scene where it can (parties and PvP need two players, which the harness cannot do: that stays documented as untested). A separate review agent that has not seen the build reads the diff for bugs before the version is called done. The review is independent so it is not anchored on my own reading.

### Coordination
The pieces share the same central files (`Encounter.java`, `BossFight`, `BossEntity`, the commands, `CHANGE.md`), so parallel sessions would collide on them. Claude builds 0.2 in this session, in order: events, parties, scaling and participants, factions, then the review. A separate session is used only for independent work (the review).
