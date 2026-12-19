# Quest format (0.8)

File: `data/<namespace>/encounter/quest/<path>.json`. Quest id is `<namespace>:<path>` (folders allowed:
`hollow_king/court.json` is `encounter:hollow_king/court`). `/reload` picks up edits. A wrong file is skipped; the reason is in the
server log and in `/encounter errors`. A file that loads but names a quest or item that does not exist is listed there too, as
"loaded, but ...". Machine-readable format: `docs/quest.schema.json`. Worked example: the Hollow King chain in
`src/main/resources/data/encounter/encounter/quest/hollow_king/`. Design and reasons: `docs/VERSION_0.8.md` (D110 to D129).

```json
{
  "title": "The Hollow Court",
  "description": "Something stirs in the ruined hall.",
  "icon": "minecraft:wither_skeleton_skull",
  "party": true,
  "repeatable": false,
  "boards": [ "encounter:default" ],
  "requires": { "quests": [ "mymap:intro" ], "faction": [ { "id": "encounter:light_and_shadow", "min": 50 } ], "party_level": 2, "flags": [ "mymap:met_the_smith" ] },
  "stages": [
    { "text": "Find the Hollow King's hall.", "objectives": [ { "type": "reach", "near_boss": "encounter:hollow_king", "radius": 40 } ] },
    { "text": "Slay his court.", "objectives": [ { "type": "kill", "entity": "minecraft:wither_skeleton", "count": 4, "text": "Slay court knights" } ] }
  ],
  "rewards": { "xp": 10, "party_xp": 50, "faction": [ { "id": "encounter:light_and_shadow", "points": 30 } ],
               "items": [ { "item": "minecraft:golden_apple", "count": 1 } ], "loot_table": "minecraft:chests/simple_dungeon",
               "commands": [ "title @s actionbar \"The court is broken\"" ] }
}
```

## Fields
- `title` (needed, 1 to 64 characters), `description` (up to 512), `icon` (an item id; shown in later versions).
- `stages` (needed, 1 to 8): done in order. Each has `text` (what the log says to do now) and `objectives` (1 to 8), done in any order.
  The stage ends when all its objectives are done.
- `party` (default false): a party quest. It belongs to the party: any member takes it, everyone's actions count, everyone is
  rewarded. A player without a party cannot take it. Leaving the party leaves its quests; disbanding drops them.
- `repeatable`: `false` (default), `true` (again at once) or a number of seconds to wait after each completion.
- `boards` (default `["encounter:default"]`): the quest boards that list it. A board shows `encounter:default` unless an operator sets
  another id with `/encounter quest board <pos> <id>`, so one map can have a tavern board and a guild board.
- `party_range` (party quests; default 0): when above 0, only members in the same dimension and within this many blocks of the
  member who finishes the quest are rewarded (members away or offline get nothing), and carried items count only within it.
  0 uses the server's setting `quests.partyRange` (in `serverconfig/encounter-server.toml`), which is 0, no limit, by default.
  Kills and finds by any member always count; the range decides who shares the reward.

## Objectives
Every objective has `type` and may have `text` (the log line; a plain default is made from the type).

| type | fields | done when |
|---|---|---|
| `kill` | `entity` (an entity id) or `tag` (an entity type tag, like `minecraft:raiders`), `count` | the player (a member, for a party quest) has killed that many |
| `boss` | `boss` (a boss id), `count` | that boss was defeated that often with the player taking part (a party gets one per defeat) |
| `collect` | `item`, `count` | the player carries that many (a party: its online members together). Nothing is taken. |
| `deliver` | `item`, `count` | that many were handed over with **Turn in** at a quest board, by a dialogue's `turn_in` action (see [DIALOGUE_JSON.md](DIALOGUE_JSON.md)), or with `/encounter quest deliver`. Partial turn-ins add up. |
| `reach` | `pos` [x, y, z] and `dimension` (default overworld), or `near_boss` (a boss id); `radius` (default 8, up to 512) | the player was within `radius` of the place, or of that boss alive |
| `flag` | `flag` | the player has that flag (`/encounter flag set <player> <flag>`, or a dialogue's `set_flag`), for doors and map scripts. A flag without a namespace gets `minecraft:` |
| `talk` | `npc` (an NPC preset id), optionally `node` | the player opened that NPC's dialogue (without `node`), or reached that dialogue node. See [DIALOGUE_JSON.md](DIALOGUE_JSON.md) |

`count` is 1 to 10000 (default 1). Collect, reach and flag are checked once a second and right after accepting.

## Requirements (`requires`, all must hold)
- `quests`: quest ids finished before (by the player, or by their party).
- `faction`: points in a faction between `min` and `max` (either may be left out).
- `party_level`: the player's party is at least this level.
- `flags`: flags the player must have.

## Rewards (`rewards`)
Each member gets `items`, `xp` (experience points), `faction` points, a roll of `loot_table` and the `commands` (run as the server at
the player, so `@s` is the player, with permission level 2). `party_xp` goes to the party once. Members offline when their party
finishes are paid at their next login.

## The tracker
A newly accepted quest shows at the top right of the screen with its current objectives (up to three quests; the oldest drops off).
**Track** / **Untrack** in the quest log choose which. Players can move it, resize it or turn it off in
`config/encounter-quests-client.toml` (`tracker.position`: `top_right`, `top_left`, `right`, `left`; `tracker.scale` 0.5 to 1.5;
`tracker.enabled`).

## Quest givers
Besides quest boards, an NPC can give quests through dialogue: `accept`, `turn_in` and quest-state conditions. The Hollow Herald
(at the door of the throne hall placed by `/encounter arena`, or `/encounter npc spawn encounter:hollow_herald`) gives the Hollow
King chain this way. See [DIALOGUE_JSON.md](DIALOGUE_JSON.md).

## Commands
- Everyone: `/encounter quest list`, `/encounter quest log` (the log screen; key **J**), `/encounter quest abandon <quest>`.
- Operators: `/encounter quest give|complete|progress|deliver <player> <quest>`, `/encounter quest reset <player> <quest|all>`,
  `/encounter quest board <pos> <board id>`, `/encounter flag set|clear <player> <flag>`, `/encounter flag list <player>`.

## For other mods
`QuestEvent.Accepted`, `Progress`, `StageCompleted`, `Completed`, `Abandoned` on the NeoForge event bus (server side), each with the
quest id, the player and the party (null for a personal quest).

## Limits
64 active quests per player and per party, 8 stages, 8 objectives a stage, 512 flags per player. Unknown keys are ignored by the
loader, but the schema flags them so a typo shows in an editor.
