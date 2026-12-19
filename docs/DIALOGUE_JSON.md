# Quest givers and dialogue (0.8)

An NPC that stands where you put it and talks: it gives quests, takes items, sets flags and runs commands, through dialogue written in
JSON. You do not need another NPC mod. Decisions are D132 to D139 in [VERSION_0.8.md](VERSION_0.8.md); quests are in
[QUEST_JSON.md](QUEST_JSON.md). Schema for editors: [dialogue.schema.json](dialogue.schema.json).

![The Hollow Herald](quests/herald_npc.png)

## Placing an NPC
1. Write a preset, `data/<ns>/encounter/npc/<path>.json`:
   ```json
   { "name": "The Hollow Herald", "model": "player", "skin": "encounter:textures/entity/npc/hollow_herald.png",
     "ghost": true, "dialogue": "encounter:hollow_king/herald" }
   ```
   - `name`: shown above the NPC and on the dialogue screen.
   - `model`: `player` (wide arms), `slim` or `villager`.
   - `skin`: a texture in a resource pack, laid out like a player skin (64x64) for `player` and `slim`, or like a villager texture.
     Empty: Steve, Alex or a plain villager.
   - `ghost`: see-through, pale and lit by itself.
   - `dialogue`: the dialogue it opens.
2. Stand where it should be and run `/encounter npc spawn <preset>`. It faces where you face.

The NPC never moves, despawns or takes damage (only creative players and `/kill` remove it); it turns its head to nearby players.
It keeps the preset's values from when it was placed; after editing the preset, `/encounter npc refresh` near it re-reads them.

An arena structure can place an NPC too: a structure block in DATA mode with the metadata `encounter:npc <preset>` (for example
`encounter:npc encounter:hollow_herald`) becomes that NPC, facing the structure's south (turned with the placement). Placing the
arena again keeps the NPC that is already there (same preset within 2 blocks) instead of adding another. The throne hall
(`/encounter arena encounter:throne_hall`) places the Hollow Herald at its door this way.
`/encounter npc set name|model|skin|ghost|dialogue <value>` changes the nearest one (within 8 blocks) directly.

## A dialogue: `data/<ns>/encounter/dialogue/<path>.json`
```json
{
  "start": "hello",
  "nodes": {
    "hello": {
      "redirect": [ { "if": { "quests": [ { "id": "mymap:rats", "state": "active" } ] }, "goto": "waiting" } ],
      "pages": [ "Well met, {player}.", "The cellar is full of rats again." ],
      "choices": [
        { "text": "I'll clear them out.", "actions": [ { "type": "accept", "quest": "mymap:rats" } ], "goto": "thanks" },
        { "text": "Tell me about the town.", "goto": "town" },
        { "text": "Goodbye." }
      ]
    },
    "thanks":  { "pages": [ "Bless you. Mind the big one." ] },
    "waiting": { "pages": [ "Still squeaking down there." ] },
    "town":    { "speaker": "Old Tom", "pages": [ "Not much to tell." ], "choices": [ { "text": "Back.", "goto": "hello" } ] }
  }
}
```

### Nodes
| field | |
|---|---|
| `pages` | Text shown one page at a time; **Next** (or space) turns the page. `{player}` is the player's name. Up to 8 pages of 512 characters. |
| `choices` | Buttons on the last page (also keys 1 to 6). A node without choices shows **Leave**. Up to 6. |
| `redirect` | Checked when the node is entered: the first entry whose `if` holds sends the talk to its `goto` instead. Use it on the start node to greet players differently at each step. |
| `speaker` | The name above the text; default the NPC's name. |

### Choices
| field | |
|---|---|
| `text` | The button (up to 128 characters). |
| `if` | Hidden unless this holds. |
| `actions` | Run in order when picked. If one fails, the rest are skipped, the player stays on the node and sees why in red. |
| `goto` | The next node, or `end` (the default) to close. |

### Conditions (`if`): every field you set must hold
| field | holds when |
|---|---|
| `flags` | the player has all of these flags |
| `not_flags` | the player has none of these |
| `quests` | each `{ "id", "state" }` is true. States: `active`, `done` (finished at least once), `not_done`, `available` (could be accepted now, prerequisites and cooldown included), `turn_in` (active, and its current stage asks for an item the player carries) |
| `faction` | points in each `{ "id", "min", "max" }` are in range |
| `party_level` | the player's party is at least this level |
| `party` | `true`: in a party; `false`: not in one |

For "or", use two choices or two redirect entries.

### Actions
| type | fields | |
|---|---|---|
| `accept` | `quest` | Gives the quest (prerequisites checked; for a party quest, to the party). Fails with the reason. |
| `turn_in` | `quest` | Hands over what the quest's current deliver objectives ask for, as **Turn in** at a board does. Fails when nothing was handed over. |
| `set_flag` / `clear_flag` | `flag` | Sets or clears a flag (used by `flag` objectives, `requires.flags` and conditions). |
| `command` | `command` | Runs as the server at the player, permission level 2; `@s` is the player, `{player}` their name. |

## Quests that ask you to talk
A quest objective `{ "type": "talk", "npc": "mymap:old_tom" }` is done when the player opens that NPC's dialogue;
with `"node": "town"`, when the talk reaches that node. For a party quest any member's talk counts.

## How it works
The server runs the talk: the client is sent one node at a time and answers only "choice N". The server checks the player is within
8 blocks of the NPC, that the choice is shown to them, and runs the actions. Walking away ends the talk.

## The worked example: the Hollow Herald
`data/encounter/encounter/npc/hollow_herald.json` and `dialogue/hollow_king/herald.json`: a ghost at the Hollow King's hall door
who follows the party through the chain. He sends players without a party away, offers the court, then the audience with the King,
then the shard quest. He takes the Crown Shard in dialogue, sets `encounter:hollow_herald_freed`, and says farewell afterwards.
The chain's quests still show on quest boards too.

![The dialogue screen](quests/herald_dialogue.png)

## Problems
`/encounter errors` lists dialogue and NPC files that did not load (with the reason), presets whose dialogue is missing, and
dialogues that name quests that are not loaded.
