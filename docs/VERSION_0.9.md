# Version 0.9: PvP matches

Designed on 2026-12-19 by the PvP session (branch `v0.9-pvp`), from the coordinator's brief and Ashraf's original ask: "making pvp
fights new and different, epic fights and better fight intent". Ashraf was not asked; the choices below are Claude's, written down
so they can be overruled. Change log: `CHANGE.md` C250 on.

Before 0.9, PvP in Encounter was only two things: party friendly fire (D7) and the `kill_player` alignment rules (D10). Fantasia has
its own magic duel (a dome raised between two players, `Fantasia/docs/DUELS.md`); Encounter does not depend on it (D12) and does not
copy it. Encounter's PvP is a **match framework for map makers and servers**: arenas and match rules are datapack files, the way
bosses and quests are. It also has the one thing a PvP mod cannot do without a boss system: **a boss in the middle of the fight**.

What 0.9 is:
- arenas and match modes as JSON, `/reload`-able, listed by `/encounter errors`;
- matches: duel, team match (parties are teams), boss-assisted;
- challenge and queue commands, a countdown, a fight HUD, spectating for the eliminated;
- a fair ending: nobody dies for real inside a match, and every player leaves with exactly what they brought;
- alignment points for match results.

What it is not (later): ratings and ladders, the arena editor GUI, betting or staked matches, capture-the-flag and other objective
modes, more than two teams.

## D150. Two kinds of file: arenas (where) and modes (how)
- **Arena** `data/<ns>/encounter/pvp/arena/<path>.json`: a place in a world. Its dimension, its shape, spawn points per team, an
  optional boss point.
- **Mode** `data/<ns>/encounter/pvp/mode/<path>.json`: the rules. The kind of match, team size, time limit, lives, kit, friendly
  fire, rewards, fight moments, the boss.

A match is one mode played in one arena. An arena lists the modes it hosts (or all of them).
**Why:** a map maker builds a few arenas and wants many ways to play in each; a server owner wants "Duel" to mean the same thing in
every arena. Keeping the place and the rules apart means 3 arenas x 4 modes is 7 files, not 12, and a balance change is one edit.

## D151. Arena shapes: a box or a dome; a field dome when there is no arena
```json
{ "name": "The Sunken Ring", "dimension": "minecraft:overworld",
  "shape": { "type": "dome", "center": [100, 64, 200], "radius": 20 },
  "spawns": [ { "team": 0, "pos": [100, 64, 184] }, { "team": 1, "pos": [100, 64, 216] } ],
  "boss": [100, 64, 200], "modes": [] }
```
- `box`: `min` and `max` corners. `dome`: `center` and `radius`, a half sphere standing on the centre's level (and 3 blocks below
  it, for uneven floors).
- `spawns`: per team, one or more points; players of a team are spread over their team's points. `yaw` is optional: without it they
  face the arena's centre.
- `modes`: the modes it hosts; empty means every mode whose team size fits its spawn points.
- **A field dome**: a challenge with no arena (or none free) puts a dome on the spot, centred halfway between the two sides, radius
  from the mode (`field_radius`, default 16), spawns on opposite sides. So two players can duel anywhere without an arena built.

**Why:** a dome reads as "a fight is on" from outside and fits any terrain; a box fits built arenas with walls. The field dome
means PvP works the minute the mod is installed, and built arenas are the upgrade, not a requirement.

## D152. Three kinds of match
| `type` | teams | wins | notes |
|---|---|---|---|
| `duel` | 1 vs 1 | the last one standing | the challenge default |
| `team` | party vs party, up to `team_size` each | last team standing, or `score` (first to `score_to_win` eliminations) | a party's online members are its team |
| `boss_assisted` | like `team` | like `team` | a neutral boss stands in the middle and fights everyone (D157) |

Two teams only in 0.9. **Why:** two sides cover duels, party wars and the boss mode; free-for-all and three teams change the HUD,
the spawns and the win rules, and nobody asked for them yet.

## D153. Nobody dies inside a match: elimination instead of death
A hit that would kill a match player is cancelled. Instead the player is **eliminated**: a death sound and message ("Vega was
eliminated by Aster"), health set back to full, and then:
- with lives left (`lives` > 1), they wait `respawn_seconds` as a spectator, then return at their team's spawn;
- with no lives left, they stay a spectator inside the arena until the match ends (D156).

The vanilla death never happens, so there is no death screen, nothing drops, no XP is lost, no totem is used up, and other mods'
on-death effects (graves, `kill_player` faction rules) do not fire.
**Why:** this is the fair ending the brief asks for, done by never losing anything instead of by putting things back. It also
removes a whole class of exploits (a grave mod making copies, death-drop farming). The cost: a death message from another mod will
not appear; that is the point.

## D154. Everyone leaves with exactly what they brought
At the start the server saves each player's **snapshot**: inventory, armour, offhand, health, hunger, saturation, effects, experience,
game mode and position. At the end, every player gets their snapshot back, wherever they are, and returns to where they stood.
- **`kit`: `"own"`** (the default): players fight with their own gear. Arrows shot, potions drunk, golden apples eaten and
  durability lost all come back at the end. Nothing gained in the match is kept either.
- **A kit** (a list of items): inventories are cleared and the kit is given; the own gear returns at the end.
- The snapshot is saved on the player (it survives a crash or a logout); a player who logs in with a snapshot and no match running
  gets it back at once.
- Inside a match, opening containers (chests, ender chests, shulker boxes, barrels) and dropping items are blocked, and items on the
  arena's ground are removed at the end, so a restore can never duplicate anything.

**Why restore, not "keep inventory":** "keep inventory" still lets a player spend a stack of golden apples on a duel and lose them.
Restore makes a match cost nothing, so players fight their best gear without fear, which is the "epic fight" the brief wants. It is
also the only rule under which a kit match is safe.

## D155. Challenge, accept, queue
- `/pvp challenge <player> [mode] [arena]`: a clickable [Accept] [Decline] for 30 s. The default mode is the first `duel` mode
  (`encounter:duel`). For a `team` or `boss_assisted` mode both players must lead a party; the teams are both parties' online
  members (at most `team_size` each; with more online, the leader and then the earliest members play; a pick list comes later).
- `/pvp accept`, `/pvp decline`: the challenged player (or their party leader).
- `/pvp queue [mode]`: waits for an opponent of the same size (a solo for a duel, a party of the same online size for a team mode);
  `/pvp queue leave`.
- `/pvp leave`: leave a match you are in: it counts as eliminated (a forfeit).
- `/pvp list`: arenas, modes and running matches. `/pvp stats [player]`: wins, losses and draws per mode kind.
- Operators: `/encounter pvp start <mode> <arena|field> <team A players> vs <team B players>`, `/encounter pvp stop [match]`.
- One open challenge per player; a declined challenger waits 30 s before challenging the same player again.

**Why both:** a challenge is how friends fight; a queue is how a server full of strangers finds fights. `/pvp` is short like
`/party` and can be turned off in the common config if another mod owns it (then `/encounter pvp ...` still works).

## D156. The match, start to end
1. **Gather**: players are saved (D154), healed, fed, effects cleared, given the kit if any, and teleported to their spawns.
2. **Countdown** (`countdown`, default 5 s): titles 5, 4, 3, 2, 1, "Fight!". Nobody can move from their spawn or deal damage.
3. **Fight**, up to `time_limit` seconds (default 300). The fight HUD shows the time left, both teams with their colours and how
   many are standing (lives in a lives mode, the score in a score mode), and your own lives.
4. **Overtime** (optional, D159): at the time limit, if nobody has won, the mode's overtime starts.
5. **End**: a title to everyone ("Victory", "Defeat" or "Draw"), a summary in chat (eliminations and damage per player), 3 s to
   look around, then every player is restored and sent back.

During the match:
- **Bounds**: a match player who leaves the arena is put back inside (and in a dome, briefly slowed). Nobody else gets in: a
  non-match player is pushed out.
- **Isolation**: match players cannot hurt non-match players or be hurt by them (or their arrows or pets).
- **Friendly fire** follows the mode (`friendly_fire`, default false), not the party setting; two members of one party who duel
  each other can hurt each other.
- **Spectators**: eliminated players watch in spectator mode, kept inside the arena's bounds (plus 8 blocks).
- **Logout**: counts as eliminated; on return they are restored (D154).
- **Win**: last team standing; in `score`, the first team to `score_to_win` eliminations; at the end of time (and overtime) the
  team with more players standing (then more lives left, then more damage dealt) wins, or it is a draw.

## D157. Boss-assisted: a third side both teams fight around
The mode names a boss (`boss.id`, any Encounter boss). It is spawned at the arena's boss point when the fight starts. It is
**neutral**: it attacks whoever is nearest or hurts it, from either team.
- **The boon**: when the boss dies, the team that earned it gets the boon (`boon.effects` for `boon.seconds`) and the boss's
  bar and a title say so. `boon.by`: `last_hit` (the team that lands the killing blow) or `most_damage` (the team that dealt more).
  Default `last_hit`: the last 10% of the boss's health becomes the most contested moment of the match.
- `boss.respawn` (seconds, 0 = once): the boss returns after this long, so a long match has several fights for it.
- A boss killed in a match drops no loot and gives no faction points or party XP (no farming), and it is removed when the match
  ends. A player knocked out by the boss is eliminated like any other (D153); the boss's damage scales with neither team.

**Why:** this is the idea no plain PvP mod has. A boss changes what a fight means: do you hit the other team, or the boss, or wait
for them to weaken it and steal the last hit? It is also where everything Encounter already built (bosses, abilities, phases,
weak points, climbing) becomes PvP content for free.

## D158. Rewards: alignment points and stats
- `rewards`: a list of `{ "faction", "win", "loss", "draw" }`. The shipped modes give Light and Shadow **+10 for a win** and
  nothing for a loss: winning a fair, agreed fight is honourable, and losing one is not shameful.
- No party XP and no items from matches (no farming between friends).
- Every match updates each player's stats (wins, losses, draws per match type), saved on the player. A rating comes later.

**Why** points and not items: points mean something (tiers, quests that need standing) without making matches a farm; between two
friends trading wins, +10 a win is slow and visible.

## D159. Fight moments: the "better fight intent" part
Plain PvP has two problems: a losing side has nothing to play for, and a careful side can stall. Each mode can set:
- **Last stand** (`moments.last_stand`): when a team is down to its last standing player in a team match, that player gets the
  effects (default: Strength I and Resistance I for 15 s) and everyone sees "Aster makes a last stand!". A 1v3 becomes a moment
  people remember, not a formality.
- **Overtime** (`moments.overtime`): `seconds` and `effects` given to everyone still standing at the time limit (default: 60 s,
  Glowing, so nobody can hide). In a dome, the dome also closes in to half its radius over the overtime.
- **First blood** (`moments.first_blood`): effects for the player who scores the first elimination (default none).

The boss's boon (D157) is the fourth. All four are JSON: a server can turn them off or make them wild.
**Why:** these are what make a match a story: the comeback, the hunt at the end, the race for the boss's last hit. They cost
little to build (effects, titles and a shrinking bound) and change how people play.

## D160. The fight HUD
A small panel at the top of the screen during a match: the mode's name, the time left (red in the last 10 s and in overtime), each
team's colour, name and standing count (or score), and your own lives. The server sends it when it changes and once a second for
the clock; the client only draws it. Eliminated spectators see it too.
**Why:** a player must know at a glance whether they are winning and how long is left; titles alone vanish.

## D161. What ships with the mod
Modes: `encounter:duel` (1v1, 1 life, 3 min, own gear), `encounter:duel_kit` (1v1 with an iron kit), `encounter:team`
(up to 6 a side, 1 life, 5 min), `encounter:team_deathmatch` (up to 6, score to 10, respawns after 3 s), `encounter:boss_brawl`
(boss-assisted, up to 6 a side, the Ash Warg in the middle). No arena ships (an arena is coordinates in someone's world); the field
dome works anywhere and `docs/PVP_JSON.md` has a worked arena file.

## D162. Limits
Per mode: team size 1 to 16, time limit 30 to 3600 s, lives 1 to 99 (0 = unlimited, only with `win: score`), countdown 0 to 30 s,
kit up to 41 stacks, up to 8 effects per moment and 8 rewards. Per arena: up to 32 spawn points; a dome radius of 4 to 128; a box
up to 256 blocks on a side. At most 16 matches at once on a server (config).

## D163. Three safety rules (the coordinator's review)
1. **A match never changes a block.** The field dome and arena edges are a virtual boundary only: players in the match are put
   back inside, others are pushed out, and the edge is drawn in particles (red in overtime). Nothing is placed, so on a survival
   server a match cannot grief builds or leave a dome behind after a crash. Breaking blocks is also refused for match players.
2. **Crash safety.** The snapshot is stored on the player and saved with them. When a player with a snapshot logs in, it is
   restored and cleared, so it happens once: a second login restores nothing. Match state lives only in memory and is cleared
   when a server starts (`ServerAboutToStartEvent`), along with challenges and the queue, so no match survives a restart or a
   crash. If the server crashes between a restore and the next save of that player, the next login restores the same snapshot
   again. That gives the same result, not a copy, because restoring replaces the inventory instead of adding to it.
3. **A logout is an elimination.** A player who logs out mid-match is out of it for good, and the match goes on without them. They
   get their snapshot back when they next log in, whether the match has ended or not.

GameTest `logoutsAndCrashesRestoreAtLoginExactlyOnce` checks all three:
- no block in the dome's box changed;
- a logout gives the other side the win, and the player is restored at login;
- for a crash, the match is dropped with no stop or restore and the player is saved and loaded, then restored at the first login
  and not again at the second.
