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

---

# 0.8, part 2: the tracker, quest givers and dialogue (D130 to D139)

The coordinator's follow-up brief: the D129 items players notice first. In order: a HUD quest tracker; NPC quest givers with
dialogue trees, so map makers do not need CustomNPC (Ashraf's original pain point); the Hollow King chain given by an NPC.

## D130. The HUD tracker
The player's tracked quests (at most 3) are drawn at a screen edge: the title, then the current stage's objectives with counts,
done ones ticked and dimmed. A newly accepted quest is tracked at once (the oldest tracked one drops off when a fourth comes).
The log has a Track / Untrack button. The tracked list is saved with the player (server side), so it survives restarts and
other computers. Client config (`config/encounter-quests-client.toml`; the music has `encounter-client.toml`): `tracker.enabled` (default true), `tracker.position`
(`top_right` default, `top_left`, `right`, `left`), `tracker.scale` (0.5 to 1.5).
**Why the server keeps the list:** the server already sends the lines (it alone knows party progress); keeping "which quests"
next to the books means one message carries everything, and nothing is lost when the player changes machines.
**Why top right:** the boss bar takes the top centre, chat the bottom left, the hotbar the bottom; top right is free in vanilla.

## D131. How the tracker gets its lines
A small `Hud` payload (at most 3 quests, 8 lines each) is sent when the player's or their party's quests change and at login.
No per-tick traffic. The tracker hides while a screen is open or the debug screen is on, as vanilla's own HUD parts do.

## D132. The quest giver: `encounter:quest_giver`
An NPC that stands where it is put: no movement AI, it turns its head to the nearest player, it cannot be hurt or pushed
(except by creative players and `/kill`), and it never despawns. Using it opens its dialogue. It looks like either a player-model
person (`model: "player"` or `"slim"`, with any `skin` texture) or a villager (`model: "villager"`). `ghost: true` draws it see-through
with a pale tint. Its name shows above it.
**NPC presets:** `data/<ns>/encounter/npc/<path>.json` (name, model, skin, ghost, dialogue). `/encounter npc spawn <preset>` places
one where you stand; `/encounter npc set <property> <value>` changes the nearest one. The NPC saves the preset's values, so editing
the preset later does not change NPCs already placed (`/encounter npc refresh` re-reads them).
**Why its own entity (not a villager with tags):** a villager trades, panics, sleeps, breeds and can be killed; turning all of that
off from outside is fragile. A small mob of our own that does nothing but stand, look and talk is simpler and safer.

## D133. Dialogue files: `data/<ns>/encounter/dialogue/<path>.json`
A dialogue is a set of named nodes and a `start` node. A node has a `speaker` (default the NPC's name), `pages` of text (shown one
after another with Next), `choices` (shown on the last page) and `redirect` (checked when the node is entered: the first entry
whose `if` holds jumps to its `goto`, so one NPC greets you differently at each step of a chain). A choice has `text`, an optional
`if` (hidden when it does not hold), `actions` (run in order), and `goto` (a node, or `end` to close). `{player}` in any text is the
player's name.

## D134. Conditions (`if`)
All fields that are set must hold: `flags` (has all), `not_flags` (has none), `quests` (a list of `{id, state}`), `faction`
(`{id, min, max}` list), `party_level` (at least), `party` (true: in a party; false: not). Quest states: `active`, `done` (finished
at least once), `not_done`, `available` (could be accepted now, prerequisites and cooldown included), `turn_in` (active, and its
current stage asks for an item the player carries).
**Why only "and":** "or" is a second choice or a second redirect entry; trees stay readable without nested logic.

## D135. Actions
`accept` (a quest, prerequisites checked), `turn_in` (deliver the quest's items, as at a board), `set_flag`, `clear_flag`,
`command` (run as the server at the player, permission 2, like quest rewards). An action that fails (a refused accept, nothing to
turn in) stops the choice there: the player stays on the node and sees why, and the `goto` is not followed.
**Why stop:** "Accept" that silently did nothing would send the player to a "Good luck!" page for a quest they do not have.

## D136. The dialogue is run by the server
The client shows a page and sends back only "choice N of node X with NPC E". The server keeps each player's open conversation
(NPC, dialogue, node), checks the player is within 8 blocks of that NPC, re-checks the choice's condition, runs the actions and
sends the next node. Clamped and rate-limited like the board. Walking away (more than 8 blocks) or the NPC vanishing ends it.

## D137. Talking counts: the `talk` objective
A new objective type, `talk`: `npc` (a preset id) and optionally `node` (a dialogue node). It is done when the player reaches that
node (or opens that NPC's dialogue, without `node`). For a party quest any member's talk counts.
**Why, next to flags:** "go and talk to the herald" is the most common quest step; a flag works but means a second file edit and a
flag name to invent.

## D138. The worked example: the Hollow Herald
A ghostly herald (`encounter:hollow_herald`, our own skin, `ghost`) stands at the hall door. His dialogue
(`encounter:hollow_king/herald`) offers the court, then the audience, then takes the Crown Shard (`turn_in`), and has lore pages and
a farewell; what he says follows the party's quest states through `redirect`. The chain's quests keep their board too: the board
and the herald are two doors to the same quests. `/encounter arena throne_hall` places him at the door (D140).

## D139. Limits and what is still later
Limits: 64 nodes per dialogue, 8 pages per node, 6 choices per node, 8 actions per choice, 512 characters per page.
Later: the editor GUI, NPCs that walk a path, `deliver` objectives aimed at an NPC, voices.

## D140. Arena structures can place NPCs (C208)
A structure block in DATA mode with the metadata `encounter:npc <preset>` places that NPC preset where it stands, facing the
structure's south turned by the placement's rotation, the same way `encounter:boss <id>` places a boss spawner. The throne hall has
one at the door (the Hollow Herald). **Placing the same arena again does not add a second herald:** an NPC with the same preset
within 2 blocks of the marker is kept. An unknown preset is reported by `/encounter arena` and skipped.
**Why:** the chain should work the moment the hall is placed, and map makers place a hall many times while building.
