# Version 0.3: Party II (GUI, party levels, perks)

Asked by Ashraf on 2026-12-18: "Parties have to have a GUI. I want parties to have perks the longer they exist and quest together, so there will be an XP and levelling function." Approved by Ashraf the same day: boss scaling, shared kills, alignment (0.2). Decided by Claude as coordinator; every decision says why.

## Roadmap change (D12)
**Ashraf: "Fantasia is independent of this mod."** The Fantasia bridge is removed from the roadmap; Encounter never depends on or targets Fantasia. A WMD bridge stays a maybe for later (WMD is bugfix-only).

| Version | Name | Content |
|---|---|---|
| 0.1 | Combat core | done |
| 0.2 | Parties and alignment | done |
| **0.3** | **Party II** | party screen (GUI), party XP and levels, data-driven perks |
| 0.4 | Quests | quest JSON, objectives, quest board, dialogue; **party quests give party XP** |
| 0.5 | PvP | arenas, team modes, boss-assisted PvP, alignment PvP |
| 0.6 | Editors I | boss editor GUI, test arena, other mods' mobs as models |
| 0.7 | Editors II | quest/dialogue editors, animation timeline and keyframes |
| 0.8 | Flagship bosses | the first flagship bosses (scripted Blender pipeline), chosen with Ashraf |
| 0.9 | Polish | balance, performance, 3+ player rounds, docs (optional WMD bridge) |
| 1.0 | Release | |

## Decisions

### D13. The party screen
**What:** one screen, opened with a key (default **P**, rebindable in Controls) or `/party` with no arguments (the text commands stay). It shows: party name, level and an XP bar to the next level, age ("together for 3 days"), the members (leader crown, online or offline, health bar), friendly fire state, and the perks (unlocked ones lit, the next ones greyed with the level they need). Buttons: Create (when not in a party), Invite (a name box with suggestions of online players), Accept / Decline (when invited), and for the leader: Kick and Promote per member, Rename, Friendly fire toggle, Disband; Leave for everyone.
**Why:** Ashraf asked for a GUI; one screen with everything avoids hunting through commands. A key and the command both open it, so players who do not know the key still find it.
**How (server decides everything, WMD_LESSONS):** the client only sends an intent payload (action + target name, clamped to 16 characters, rate-limited); the server runs the same `PartyBook` rules as the commands and answers with the same messages. The server pushes a party snapshot payload to every online member whenever the party changes (and once a second while the screen is open, for health). Payload lists are capped at the party size limit.

### D14. Party XP and levels
**What:** every party has XP and a level (1 to 10 by default). XP comes from playing together, never from one player alone:
- **Time together:** XP every minute while at least 2 members are online AND within 64 blocks of each other (being together, not just existing, so AFK alts on another continent do not farm it).
- **Kills together:** XP when a member kills a hostile mob while another member is within 32 blocks.
- **Boss kills:** a large amount when a boss dies and 2 or more party members took part (scales with the boss's max health).
- **Quests (0.4):** a public `PartyProgress.grant(server, partyId, amount, reason)` method and a `PartyLevelEvent`, so quests can give party XP when they arrive.
Numbers (XP per source, the level curve) live in a data file, `data/<ns>/encounter/party/progression.json`, so map makers tune them. Levels are kept when members come and go; a disbanded party loses its progress.
**Why:** Ashraf wants perks "the longer they exist and quest together". Pure age would reward an empty party that never plays; "together" XP rewards what he describes (a group that keeps playing and fighting together) and is hard to farm alone.

### D15. Perks unlocked by level, data-driven
**What:** `progression.json` lists the levels; each level can unlock perks. Perk types:
- `aura`: a potion effect (id, amplifier) on members who are within a radius of another member, refreshed every few seconds (for example Speed I at level 2, Regeneration I at level 6).
- `boss_loot_bonus`: a chance for each member to get one extra per-player loot roll from bosses.
- `party_xp_bonus`: more party XP.
- `max_size_bonus`: one more party slot (up to the server's limit plus the bonus).
- `xp_bonus`: more vanilla experience from orbs while near a member.
The shipped default is ten levels with a gentle curve; the first perk arrives within the first evening of play together.
**Why:** perks are what makes a long-lived party worth keeping. Data-driven because map makers will want their own; the five types are the smallest set that gives combat, loot and social value without new content.

### D16. Saved, synced, tested
Party level, XP, name and creation time are saved with the party (PartyData). Level-ups show a title to all online members and fire `PartyLevelEvent`. Tests: JUnit for the XP curve, perk unlocking and the XP rules; GameTests for XP from kills and boss kills; the real-client harness opens the screen and clicks its buttons; the two-player rig invites through the screen and checks the snapshot both players see.

## Decisions made while building (Claude, 2026-12-18)
Details D13 to D16 left open, decided during the build. Each says why.

### D17. How perks combine
**What:** perks of the same type add up (two `party_xp_bonus` of 0.1 make +20%; two `max_size_bonus` of 1 make +2 slots). The same aura effect twice keeps the highest amplifier and the largest radius (it does not stack amplifiers). `boss_loot_bonus` is capped at 1 (one extra roll at most). A party never has more than 64 slots whatever the perks say.
**Why:** adding is what a map maker expects from "level 8 gives another +10%"; amplifiers that add would let three Speed I perks become Speed III by accident. The caps keep a typo (amount 10) from breaking loot or the screen.

### D18. The XP rules in detail
- **Together:** every 1200 server ticks (one minute at normal speed) each party with at least two members online, alive, not spectators, in the same dimension and within `together_radius` of each other earns `together_per_minute`. Any one pair is enough.
- **Kills:** only hostile mobs (vanilla's `Enemy` marker: zombies, skeletons, slimes...), never bosses (they have their own rule) and never animals or players. The killer's projectiles count (the damage source's owner). Another member must be online, alive and within `kill_radius` of the killer.
- **Kill cap:** `kill_cap_per_minute` (default 40, 0 = none) caps kill XP per party per minute. Without it two players at a mob farm level a party in an hour, which is the "farming alone" D14 wants to avoid.
- **Boss kills:** one award per party, `boss_base + boss_per_health x health`, when at least `boss_min_members` of the party are participants (D9: damage dealers plus party members within 128 blocks). `health` is the boss's own health from its JSON, **not** the scaled health: scaled health grows with the number of players, so using it would pay big parties twice.
- **Bonus:** `party_xp_bonus` applies to every source, also `PartyProgress.grant` (quests), rounded half up. Events (`PartyXpEvent`) carry the amount after the bonus.
**Why:** each rule closes one farming route while keeping "play together" rewarding.

### D19. The level follows from the XP
**What:** only XP is saved; the level is computed from it with the current curve. Members coming and going never change XP. XP has no upper limit (it saturates instead of overflowing). If a map maker raises the thresholds, parties can drop a level; if a reload lowers `max_size_bonus` a party above its new limit keeps its members but takes no new ones.
**Why:** a stored level and a curve can disagree after `/reload`; computing it removes that whole class of bugs, and map makers can retune a live server.

### D20. One progression file
**What:** `data/<ns>/encounter/party/progression.json`. A datapack's own namespace wins over the mod's `encounter:progression` (overriding `data/encounter/...` also works). With several, the first by id is used and the others are listed in `/encounter errors`. Invalid files, unknown perk types and unknown aura effects are listed there too. With no valid file parties have level 1, no XP and no perks. Extra keys beyond D14: `kill_cap_per_minute`, `aura_interval_seconds` (default 4).
**Why:** a map has one party progression; merging several files level by level would be confusing to debug.

### D21. The screen's network protocol
**What:** one client-to-server message: an action number and one text of at most 36 characters (a UUID for Kick and Lead, a player name of at most 16 for Invite, a party name of at most 24 for Rename). The server drops unknown action numbers, rate-limits each player (10 at once, then 5 per second), only invites players who are online under that exact name, and runs `PartyActions`, the same code the commands run. Server to client: a snapshot (lists capped at 64 members and 128 perk lines, every string capped), a notice (the result line, also sent to chat) and "open the screen". Snapshots go to every online member on every change, including XP and logins; health refreshes once a second only for players with the screen open.
**Why:** the D13 rule "the client only sends intent". A UUID for Kick and Lead is unambiguous even for offline members whose names the server may not know; 36 is the longest text any action needs. Pushing on every change keeps both players' screens right without polling.

### D22. The default key is O, not P
**What:** the party screen key defaults to **O** (rebindable in Controls, category "Encounter"). `/party` alone opens the screen; the text list moved to `/party list`. New commands so the screen and commands match: `/party decline`, `/party rename <name>`.
**Why:** P is vanilla's Social Interactions key (since 1.16). With both on P, vanilla opens its own screen first on a server and ours never appears. O is next to P and free in vanilla.

### D23. Screen layout
**What:** one panel sized for the smallest normal GUI (426 x 240: a 1280 x 720 window at GUI scale 3, the automatic scale). Header: name, level, age, XP bar. Left: members (crown for the leader, cyan for you, health bar or "offline", Kick and Lead for the leader). Right: perks by level, lit when unlocked, mouse wheel to scroll. Bottom: a name box used for Invite (Tab completes online names) and Rename, then Friendly fire, Leave, Disband. Above it, the server's answer in green or red. Widgets are rebuilt only when the members, leader, friendly fire or invite change, not on every health update (that would take the focus away from the name box while typing).
**Why:** everything on one screen (D13) and readable at the default scale; the harness checks it at scale 3 and 2.

### D24. Perk behaviour details
**What:** auras last the interval plus 2 seconds and are refreshed every interval, ambient with no particles (icon shown), only while another member is within the aura's radius. `xp_bonus` applies to experience orbs only (not `/xp` or other mods' direct grants); fractions become a chance (3 xp +10% is 3, or 4 one time in 3). `boss_loot_bonus` gives an extra roll in `per_player` loot only; `drop` bosses drop one set for everyone, so there is no "member" to give it to.
**Why:** no flicker between refreshes; orb-only keeps the bonus to playing (not to command rewards); the chance keeps small orbs fair on average.

### D25. Age and names
**What:** the age is real time since the party was created. Parties from a 0.2 world start their age at the first 0.3 load. A party name is 1 to 24 characters, trimmed, without the formatting sign (section sign) or control characters; without a name the screen shows "<leader>'s party".
**Why:** "together for 3 days" should mean real days; formatting codes in names would let a leader fake coloured server messages.
