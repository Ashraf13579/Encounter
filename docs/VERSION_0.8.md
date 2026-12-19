# Version 0.8: the quest core

Built overnight on 2026-12-19 by the quests session (branch `v0.8-quests`) on the coordinator's brief. Ashraf's ask was "custom
quest systems with layers of integration, quest boards and an easy GUI", and parties that "quest together". Before 0.8 nothing
quest-related existed (D2 only said: our own system, no FTB Quests dependency). Ashraf was not asked; the choices below are
Claude's, written down so they can be overruled. Change log: `CHANGE.md` C200 on.

What 0.8 is:
- the data-driven core: quest files, objectives, stages, prerequisites, rewards, progress saved per player or per party, events and
  commands;
- the first player-facing layer: a quest board block and a quest log screen.

What it is not: the editor GUI (quest graph, dialogue), dialogue trees and the lore codex come later, on top of this core.

What other systems taught us (`docs/research/CUSTOMNPC.md`): CustomNPCs keeps quests, dialogs and factions in one mod, but behind
scripts and in-game editors only (no files a map maker can version), it has no quest board, and party sharing is a flag bolted on.
So here quests are files first (like bosses), every condition is declarative, the board is a real block, and party sharing is part
of how progress is stored, not a copy.

## D110. Quests are datapack files, like bosses
`data/<namespace>/encounter/quest/<path>.json`; the quest's id is the file's id (`encounter:hollow_king/court`). They load on start
and on `/reload`; errors show in `/encounter errors` next to boss and faction errors. A JSON schema
(`docs/quest.schema.json`) and a guide (`docs/QUEST_JSON.md`) sit beside the boss ones.
**Why:** the same habit as bosses and factions (CLAUDE.md: "quests ... are datapack JSON, reloadable"). Map makers ship them in the
same datapack as their bosses; the editor GUI that comes later writes these files instead of a private format.

## D111. A quest is stages in order; a stage is objectives in any order
```
quest = title, description, stages[ { text, objectives[] } ], requires, rewards, party, repeatable, boards
```
The quest moves to the next stage when every objective of the current stage is done. A one-stage quest is the common case.
**Why:** "kill 6 skeletons, then report back" is order; "kill 6 skeletons and gather 10 bones" is not. Stages plus unordered
objectives cover both without a general graph. Branching (choose A or B) is left for dialogue (later): a dialogue option can
start a different quest.

## D112. Six objective types
| type | done when | notes |
|---|---|---|
| `kill` | `count` kills of an entity id (`entity`) or of any type in a tag (`tag`) | the killer gets credit; in a party quest any member's kill counts |
| `boss` | `count` defeats of a boss id (`boss`) | everyone who took part (D9: `BossFightEvent.Defeated` participants) gets credit, not only the last hit |
| `collect` | carrying `count` of an item (`item`) | counted, never taken; in a party quest the online members' items add up |
| `deliver` | handing `count` of an item over at a quest board (or by command) | taken from the inventory when turned in; several turn-ins add up |
| `reach` | being within `radius` of a place: `pos` + `dimension`, or `near_boss` (a living boss with that id) | `near_boss` works wherever an arena was placed |
| `flag` | the player (or a party member) has the flag `flag` | set by `/encounter flag set <player> <flag>`, so command blocks, maps and other mods can drive quests |
**Why these:** they are the ones in the brief and the ones CustomNPCs players use most (kill, collect, reach, dialog). `flag` stands
in for "talk to" until dialogue exists: a map maker's command block or NPC sets a flag. `near_boss` exists because the Hollow King's
hall can be placed anywhere (`/encounter arena`), so a fixed position could not be shipped with the mod.

## D113. Prerequisites: other quests, alignment, party level, flags
`requires`: `quests` (ids that must be completed), `faction` (id with `min` and/or `max` points), `party_level` (the party's level,
needs a party), `flags` (flags the player must have). All must hold. A quest whose prerequisites fail is not offered by boards and
cannot be accepted (the command says why).
**Why:** chains need "after quest X"; alignment (0.2) and party levels (0.3) already exist and are the cheapest way to give quests
"layers of integration". Flags let a map gate a quest on anything a command can see.

## D114. Personal or party quests (`party: true`)
- A personal quest's progress lives on the player (a saved attachment, kept through death).
- A party quest's progress lives on the party, in the world's saved data. Any member can accept it; it is then the party's: every
  member sees it in their log and any member's kills, boss fights, items and flags count. A player alone cannot accept a party
  quest.
- Someone who leaves the party loses access to its quests (the progress stays with the party); a new member joins in where the
  party is. A disbanded party's quests are dropped.
**Why:** "quest together" means one shared bar, not six copies that drift apart. Storing it on the party (not copying to each
member) makes join, leave and offline members simple and keeps one truth. Party quests need the party to exist so their progress has
an owner.

## D115. Rewards go to each player who completes
`rewards`: `items` (id, count), `xp` (experience points), `party_xp` (through `PartyProgress.grant`, so perks and levels apply),
`faction` (id and points, through the alignment system), `loot_table` (rolled per player), `commands` (run as the server at the
player, `@s` is the player).
- Personal quest: the player gets them.
- Party quest: every member gets the per-player rewards (items, xp, faction, loot, commands); the party gets `party_xp` once.
  Members offline at completion get their rewards when they next log in (kept on the player until then).
**Why:** everyone who quested together should leave with something, the same rule as per-player boss loot (D64). Party XP is the
party's, so it is paid once, not once per member.

## D116. Repeatable quests
`repeatable`: `false` (default) or a cooldown in seconds (`0` = at once). Completions are counted per player (or per party) with the
time of the last one.
**Why:** daily boss hunts and board chores are the classic board content; a cooldown is all it takes.

## D117. Progress is checked where it happens, never polled blindly
Kills and boss defeats count from their events. Flags count when set. `collect` and `reach` are checked once a second, only for
players who have such an objective active.
**Why:** a server with many players and many quests must not scan every player every tick.

## D118. Events for other mods
`QuestEvent.Accepted`, `QuestEvent.Progress` (objective, new count), `QuestEvent.StageCompleted`, `QuestEvent.Completed`,
`QuestEvent.Abandoned` on `NeoForge.EVENT_BUS`, server side. Each carries the quest id, the player who caused it and the party
(if a party quest).
**Why:** the core rule since 0.2 (D5): features talk through NeoForge events; WMD and Fantasia bridges, the music system and later
dialogue can hook in without depending on quest internals.

## D119. Commands (operators unless noted)
`/encounter quest list` (anyone: your quests; op: all loaded) · `give <player> <quest>` (start it, prerequisites skipped) ·
`progress <player> <quest>` (show) · `complete <player> <quest>` (finish now, with rewards) · `reset <player> <quest|all>` (forget
progress and completions) · `deliver <player> <quest>` (turn in from the player's inventory, for maps without a board) ·
`/encounter flag set|clear|list <player> [flag]`.
**Why:** map makers drive everything from command blocks; testers need to jump to any state.

## D120. The quest board is a block
A wall or standing block (crafted from planks and paper, or given in creative). Right-click opens the board screen. Each board has a
**board id** (default `encounter:default`); a quest is listed on the boards named in its `boards` (default: `encounter:default`), so a
town board and a guild board can show different work. `/encounter quest board <pos> <board id>` sets a board's id.
- The screen lists the quests on this board you could take (prerequisites met), the ones you already have, and finished ones that
  can be repeated later (greyed, with the time left).
- **Accept** takes the selected quest. **Turn in** hands over the items of a `deliver` objective.
- The server checks everything again (you are within 8 blocks of that board, prerequisites, party) and answers with a result line,
  the way the party screen does.
**Why:** the brief asks for quest boards and an easy GUI. No quest-board block exists in the mods we looked at (research: [GAP] for
CustomNPCs), so this is our own. A board id is the smallest step to "different boards, different quests" without an editor.

## D121. The quest log is a screen on a key: J
**J** ("journal"; rebind it in Controls, category "Encounter"). Vanilla 1.21 uses E, Q, F, T, L, P, C, X, Tab and the number and
function keys; O is our party key. J is free in vanilla (JourneyMap uses it; rebind one of the two). Also `/encounter quest log`.
The log shows active quests (personal and party), the current stage's text and each objective's progress, and lets you
**abandon** a personal quest (a party quest can be abandoned by the party leader).
**Why:** a log is the minimum for players to know what to do. A key rather than an item: everyone has it at once.

## D122. Progress shows on the action bar
Each step of progress shows on the action bar ("Hollow Court: wither skeletons 3/6"); a finished stage and a finished quest show in
chat with the next stage's text. No always-on HUD tracker in 0.8.
**Why:** cheap and enough to play the chain; a tracker overlay is a later polish item.

## D123. The network is intent-only, like the party screen
The client sends `QuestAction(kind, quest id, board position)`; the server answers with a `QuestSnapshot` (what the screen shows)
and a `Notice`. Strings and lists are clamped on the wire; actions are rate-limited per player (the party screen's limiter).
**Why:** CLAUDE.md: the server decides; clamp every payload.

## D124. A reload never deletes progress
If a quest file disappears or changes after `/reload`, progress for it is kept but inactive ("missing quest" in the log) and comes
back when the file does; counts above a new, smaller target count as done.
**Why:** a typo in a datapack must not wipe a server's quest progress.

## D125. Flags are a small per-player set
Flags are namespaced strings (`mymap:met_the_smith`), at most 512 per player, saved with the player and kept through death.
**Why:** enough for maps and dialogues to remember things without inventing a scripting language.

## D126. The worked example: the Hollow King chain (party)
Three party quests on the default board (`data/encounter/encounter/quest/hollow_king/`):
1. **The Hollow Court** (`court`): reach the Hollow King's hall (within 40 blocks of the living King), then slay 4 of his court
   (wither skeletons). Reward: 30 Light and Shadow, 50 party XP, 10 experience.
2. **An Audience with the King** (`audience`, after `court`): defeat the Hollow King. Reward: 100 party XP, 30 experience.
3. **The Shattered Crown** (`shard`, after `audience`): bring a Crown Shard to a quest board. Reward: 50 Light and Shadow, 150
   party XP, a golden apple each.
**Why this order:** the brief listed "slay court knights, find the Crown Shard, defeat the King", but the Crown Shard only exists
once the King falls (it is his per-player loot, D64), so finding it comes after the fight; turning it in at the board is the
"bring proof" ending. The court knights are the wither skeletons his court summons call in; in the hall without a fight they come
from the hall's own spawning.

## D127. Who counts as "in the party" for credit
Kills and flags count for a party quest when the member is in the party at that moment; there is no distance rule. Boss defeats
use the fight's participant list (damage dealers plus nearby party members, D9). Collect counts online members only.
**Why:** the party chose to quest together; making members stand within a radius to share a kill punishes splitting up to do
different objectives at once, which is how groups really play.
**Amended (coordinator review):** no distance rule stays the default, for maps, but on servers it invites AFK farming. So there is
an optional range: the quest's `party_range` (blocks), or else the SERVER config `quests.partyRange` (0 = no limit, the default).
With a range, only members in the same dimension within that many blocks of the member who finishes are rewarded (members away or
offline get nothing and are not owed it), and carried items count only within it. Kills and finds by any member still count: the
range limits who shares the reward, which is what an AFK member is after.

## D128. Limits
At most 64 active quests per player and per party, 8 stages per quest, 8 objectives per stage, counts up to 10 000. A quest file
above these is an error.
**Why:** bounded payloads and saves; no real quest needs more.

## D129. What 0.8 leaves for later
- The editor GUI (quest graph, dialogue trees), lore codex, NPC quest givers, a HUD tracker.
- `deliver` to an NPC (needs NPCs); `escort` and `defend` objectives; branching quests (via dialogue).
- Quest board crafting balance and a board texture pass.
**Why:** the brief: core and a simple GUI now; the full editor later.
