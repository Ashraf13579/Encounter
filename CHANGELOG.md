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

## 0.3.0
- A party screen: press **O** (change it in Controls) or type `/party`. It shows your party's name, level, XP bar and age, every member with a health bar (the crown marks the leader), friendly fire and all perks. Create, invite (Tab completes names), accept or decline invites, kick, make someone leader, rename, friendly fire, leave and disband, all with buttons. The old text list is `/party list`.
- New commands: `/party decline` and `/party rename <name>`.
- Parties level up by playing together: XP every minute members spend near each other, for hostile mobs killed with a member nearby, and a big reward for bosses beaten together. Leaving or joining never costs the party its XP.
- Perks for party levels 2 to 10: Speed, Regeneration and Resistance auras near your party, more party XP, more experience from orbs near your party, a chance of extra boss loot, and an extra party slot. A title shows each new level and what it unlocked.
- Map makers can write their own levels, XP numbers and perks in `data/<namespace>/encounter/party/progression.json`; mistakes show in `/encounter errors`.
- For other mods (and the quests coming in 0.4): party XP can be given with `PartyProgress.grant`, and `PartyXpEvent` and `PartyLevelEvent` announce XP and level-ups.

## 0.4.0
- Boss music: a boss can have its own music (a loop per phase, an intro, a sting when a phase starts, a victory track) in `data/<namespace>/encounter/boss_music/<boss>.json`. Only the players in the fight hear it; normal music pauses meanwhile. Turn it off for yourself with `music.bossMusic = false` in `config/encounter-client.toml`. The test Warden has sample music. Mistakes show in `/encounter music errors`. Guide: `docs/MUSIC.md`.
- Works with the Music Triggers mod (optional): boss start, every phase, defeat and wipe, party level-ups and faction tiers become events you can give songs in its menu. While Music Triggers plays a song for you, the boss's own music waits.
- Encounter bosses count as bosses for other mods (the `#c:bosses` tag).
- Climbing big bosses: jump at a handhold on a boss and press **use** to grab it. Forward and back climb up and down, left and right move sideways, sneak lets go. A grip bar under the crosshair drains while you hold on; at zero you fall. Some weak points can only be hit by a player on the boss. Bosses fight back with the new **shake_off** ability: hold jump to brace (it costs grip) or be thrown off.
- Hitboxes follow the boss's animation: a part on a bone (a sword, a head, a tail) moves with it, computed by the server so every player hits the same place.
- Bosses animate the fight: each ability can play a wind-up clip for exactly its warning time and a release clip when it lands, a new phase plays its own clip (with a short window where the boss cannot be hurt), and bosses flinch when hit and play their death before the body goes. Walking speeds up or slows down the walk clip so feet do not slide.
- Glowing parts: a model with a `_glowmask` texture glows in the dark (eyes, weak points).
- Bosses can set their own collision size (`body`), and can fly (`movement`), landing in chosen phases or for chosen abilities.
- A new sample boss, the **Test Knight-King** (`/encounter spawn encounter:test_knight`), shows all of it. Format guide: `docs/BOSS_JSON.md`.

## 0.5.0
- **The Hollow King**, the first flagship boss: Aldric, a king whose soul lives on in his armour. Three phases: the Duel (a wide sword cleave, a lunge, a leaping slam, a guard), the Court (he calls wither skeletons, fires a ghost-fire beam, shakes off climbers) and the Hollow (faster, teleports behind you and chains into Kingsfall, a great slam you must jump). Weak points: his crown (2.5x, climb his back to reach it), his pauldrons (break them from his side or back, or while a partner keeps his attention, to slow him) and, once his armour cracks in the last phase, his heart (3x). Every attack warns first; flame on the ground shows where it lands.
- **The throne hall:** a ruined hall with a raised throne, broken pillars (hide behind them from the beam), banners, a fallen roof and soul-fire braziers that light when the fight starts and go out if you lose. `/encounter arena encounter:throne_hall` places it with the King on his throne; he comes back an hour after he dies.
- **Crown Shard:** a trophy every player who fought him gets, plus gold and gear. Killing him gives +150 Light and Shadow.
- New for boss makers: `cleave` (an arc in front of the boss), combos (`then`: abilities that follow one another), `on_reset` (commands that undo `on_enter` after a lost fight), `at_target` for beams (tall bosses can now hit you), and boss markers in your own structures (a DATA structure block with `encounter:boss <boss id>`; `/encounter arena` turns it into a placed boss).
- Phases can play their own idle, walk and hit animations (`animations` in a phase), and a broken part can hide a piece of the model (`hide_bone`): the King's pauldrons fall off when you break them.
- Bosses can now have more than 1024 health (vanilla's limit), and big bosses grow for parties as they should.
- `"movement": {"wander": false}` keeps a placed boss where you put it until a fight starts (the King waits on his throne).
- The shockwave's warning ring is now flame, easier to see at night.
- The King plays placeholder music for now.

## Unreleased (after 0.5.0)
- After a kill the King's braziers go out (`on_death`, new for every boss: commands that run when it dies, at its home).
- The King's teleport now marks where he will land (blue fire and a sound behind you) for its whole warning.
- Warning rings and arcs are drawn on top of rubble and steps, so the hall no longer hides them.
- A boss takes the player it sees in its arena as its target at once: walking into the hall starts the fight that moment.
- `/encounter errors` now also lists boss music files with problems.
- A boss's climbing grips can be grabbed from 2.5 blocks by default (was 2), as on every boss so far.

## 0.8 (quests; in progress on branch v0.8-quests)
- Quests, written as datapack files (`docs/QUEST_JSON.md`). A quest has stages in order; each stage has objectives you can do in
  any order. Objectives: slay mobs (by type or tag), defeat a boss, carry items, bring items to a board, reach a place or find a
  boss, or a flag set by a map's command block.
- Party quests: any member takes one for the whole party, everyone's kills count, and everyone is paid, even members who were
  offline at the time (they are paid when they log in).
- Requirements: earlier quests, faction standing, party level, flags. Rewards: items, experience, party XP, faction points, a loot
  roll, commands. Quests can repeat, with a cooldown.
- The Quest Board: craft it from planks, sticks and a book and quill; right-click it to see its quests, accept them and turn items
  in. Map makers can give boards their own lists (`/encounter quest board <pos> <id>`).
- The quest log on **J** (or `/encounter quest log`): your quests and your party's, with each objective ticked off as you go.
- A first chain for the Hollow King: The Hollow Court, An Audience with the King, The Shattered Crown.
- A quest tracker at the top right of the screen: the quests you track and what is left to do. New quests are tracked at once;
  Track / Untrack in the log. Position, size and on/off in `config/encounter-quests-client.toml`.
- Quest givers: NPCs that stand still, look at you, cannot be hurt, and talk (`docs/DIALOGUE_JSON.md`). Look like a player (any
  skin, wide or slim arms) or a villager, or a see-through ghost. Place one with `/encounter npc spawn <preset>`.
- Dialogue in datapack files: pages, choices, conditions (flags, quest progress, alignment, party level) and actions (accept a
  quest, hand items in, set a flag, run a command). A new objective, "talk to", for quests.
- The Hollow Herald, a ghost at the King's hall door, gives the Hollow King chain and takes the Crown Shard.
