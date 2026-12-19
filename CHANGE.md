# CHANGE.md: detailed log of every change and implementation

Read this file at the start of every session (CLAUDE.md says so). Add an entry for EVERY change, newest at the bottom of its date.
Each entry: what changed, which files, why, how it was verified, and what is still open. Keep it factual: say "not verified" where it is not.

Format of an entry:
`### C<number> (<date>) <title>` then Files, What, Why, Verified, Open.

---

## State at a glance (update this block whenever it changes)

- **Version:** 0.5.0 (the Hollow King, C70 to C88; mod_version 0.5.0). Before: 0.3.0 COMPLETE (C27 to C29): party screen (key O, `/party`), party XP and levels 1 to 10, data-driven perks (`data/encounter/encounter/party/progression.json`). 0.2 complete (C26), 0.1 complete (C1 to C21). 0.4 in progress (`docs/VERSION_0.4.md`, decisions from D30): boss music (C60 to C64) and boss tech (C43 to C55) built; mod_version 0.4.0.
- **GitHub:** https://github.com/Ashraf13579/Encounter (branch `main`, first push `af280b4`, C16).
- **Project path:** `C:\Users\Ashraf\Desktop\Encounter` (moved from `C:\Users\Ashraf\Encounter` on 2026-12-18).
- **Tests (now, C89):** 147 JUnit, 66 GameTests, all passing; real-client `all` 79/79, two-player rig 24/24. **At 0.3 (C29):** 87 JUnit tests, 36 GameTests, all passing. Two-player rig: 13/13 PASS (C29). Real-client labs (`-DencounterScenes=all`, C29): abilities 13/13, aim 3/3, models 1/1, alignment 2/2, party 15/15 PASS (34 RESULT lines), bosses shots taken, 0 errors in the log. Client harness runs completed without crashes (C11, C13).
- **Boss music (0.4, C60 to C64, `docs/MUSIC.md`):** built-in tracks per boss and phase plus the Music Triggers bridge; +21 JUnit, +5 GameTests (108 / 41 with them, C61); seen in the real client with and without Music Triggers (C62, C64).
- **Seen working in the real client (C13, C15):** boss bar colours per phase, hitbox parts, phase messages, vanilla scaled model, GeckoLib model, and all 13 abilities (warning, effect, aftermath; contact sheet `docs/ability_lab_contact_sheet.png`). Aiming with a real crosshair and a real attack (C17) and model hot reload (C18) also confirmed. **Seen since (C42):** a Blender-made GeckoLib boss (the biped template) walking, and all its other clips through the showcase loop (idle only as its start). **Not yet seen:** a real in-game editor (not built).
- **Boss tech (0.4, C43 to C55, D40 to D49):** clips driven by the fight, hitbox parts and grips on animated bones (server rig copy),
  climbing with stamina and shake_off, flying, body size, glowmask; sample `test_knight`. Tests now 130 JUnit, 53 GameTests; real-client
  lab `bosstech` 17/17; two-player rig 18/18 (C55).
- **Hollow King model (0.5, C70 to C74):** `encounter:hollow_king` shipped (26 bones, 158 cubes, 41 clips, all gates pass);
  the fight uses it since C87.
- **The Hollow King fight (0.5, C80 to C88, D75 to D79):** mod_version 0.5.0. Three phases on his own model, throne hall and
  `/encounter arena`, Crown Shard, per-player loot, +150 Light and Shadow; boss-maker features cleave, combos (`then`), `on_reset`,
  beam `at_target`, phase base clips, `hide_bone`, `movement.wander`, health past 1024. Tests 147 JUnit, 66 GameTests; King lab
  28/28, all scenes 79/79, two-player rig 24/24 (C89, on the 260-cube model).
- **Ironhide Behemoth (0.6, C100 to C114, D80 to D89; merged with 0.5 in C114):** `encounter:ironhide_behemoth` shipped (39 bones, 372 cubes,
  22 clips, quadruped kit and template); fight file with 3 phases, 12 parts, 13 grips; run base loop (D80). Tests are 151 JUnit and
  71 GameTests after the merge. In-game reel, review and fight video (lab `behemoth` 17/17, C113) in `docs/models/ironhide_behemoth/`.
- **Vaelith, the Storm Wyrm (0.7, C150 to C163, branch `v0.7-dragon`):** the winged template and the first flyer flagship
  (`encounter:storm_wyrm`, 34 clips, all gates pass), flight as moves (take-off, landing, dive, crash, perch), sky abilities (dive,
  gust, tail_strike, lightning), `when` air/ground. Seen in the real client: every clip (reel, C157) and the fight (lab `wyrm` 19/19,
  `docs/models/storm_wyrm/storm_wyrm_fight.mp4`, C158). Up to date with main 0.6 and b709138 (C161). Walk, idle and hit_air were
  rebuilt and re-recorded at close range (C162).
- **Templates (0.6, C115, C116, C130 to C132, D86, D87):** `docs/TEMPLATES.md`, the map maker's guide to the biped,
  quadruped and winged templates. Each finished template is proved by a second boss built in well under an hour (40 and 33 minutes):
  - `encounter:ash_warg` (quadruped);
  - `encounter:gravewarden` (biped, on the new `biped_kit` and clip builders).

  Tests 164 JUnit, 89 GameTests after the merge of main 0.7 (C133).
- **Quests (0.8, C200 on, D110 to D129, branch `v0.8-quests`):** quest files (`docs/QUEST_JSON.md`), personal and party quests, six objective
  types, quest board block, quest log (key J), the Hollow King chain, optional `party_range`. Tests 180 JUnit, 97 GameTests;
  real-client lab `quests` 22/22, two-player rig 29/29 (C201 to C205); HUD tracker (C205); quest givers and dialogue, the Hollow Herald (C206, C207; herald lab 21/21);
  the throne hall places the herald (C208); **mod_version 0.8.0** (C210). Now 194 JUnit, 103 GameTests, rig 33/33, labs quests 22/22,
  herald 21/21, king 29/29, behemoth 17/17.
- **PvP (0.9.0, C250 to C257, D150 to D163, branch `v0.9-pvp`):** **mod_version 0.9.0** (C257).
  - Matches: duel, team and boss_assisted, in arenas or a field dome.
  - No death and no loss: elimination instead of death, snapshot and restore (crash-safe, D163).
  - `/pvp` challenge and queue.
  - A fight HUD that moves out of the way of boss bars and the quest tracker (C255).
  - Fight moments: last stand, overtime, first blood. Light and Shadow for wins.
  - Tests: 208 JUnit, 108 GameTests, two-player rig 49/49. The rig has a real duel, a team match, a boss brawl with the boon, and
    a queued box duel (C252, C256).
  - Guide: `docs/PVP_JSON.md`.
- **Next up:** see "Open work" at the bottom.

---

## 2026-12-18

### C1 Project scaffold
- **Files:** `build.gradle`, `gradle.properties`, `settings.gradle`, `gradlew*`, `gradle/wrapper/*`, `.gitignore`, `src/main/resources/META-INF/neoforge.mods.toml`, `Encounter.java`.
- **What:** NeoForge 1.21.1 (21.1.251), Java 21, Parchment mappings, GeckoLib 4.9.6 as a required dependency, JUnit 5. Mod id `encounter`, package `com.ashraf.encounter`. Copied the Gradle wrapper and build setup from Fantasia so the Gradle cache is shared.
- **Why:** Ashraf chose the name Encounter; own core (no Vitae dependency).
- **Verified:** `./gradlew compileJava test` builds.

### C2 Data model: bosses as JSON (first version)
- **Files:** `boss/BossDefinition`, `PhaseDef`, `AbilityDef`, `ModelDef`, `PhaseSelector`, `BossRegistry`.
- **What:** Boss files at `data/<ns>/encounter/boss/<name>.json`, parsed with Codecs, loaded by a reload listener (`AddReloadListenerEvent`), so `/reload` re-reads them. A bad file is logged and skipped. `PhaseSelector` is pure logic (no Minecraft imports) so JUnit tests it.
- **Why:** bosses as data, not code (WMD_LESSONS rule).
- **Verified:** JUnit tests on parsing and phase selection.

### C3 First boss entity, abilities, commands, renderers
- **Files:** `boss/BossEntity`, `boss/ability/AbilityType`, `AbilityContext`, `core/EncounterEntities`, `command/EncounterCommands`, `client/BossRenderer`, `VanillaBossRenderer`, `GeoBossRenderer`, `EncounterClient`, sample bosses `test_warden.json`, `test_geo.json`, sample GeckoLib files `sample_geo.*`, lang file.
- **What:** One generic `BossEntity` driven by its definition. 5 abilities (aoe_circle, projectile, dash, summon, command) each with a particle telegraph. Two model styles chosen per boss: `vanilla` (scaled humanoid) and `geckolib` (geo/texture/animation files by resource id). One dispatching renderer. `/encounter list|spawn|kill`.
- **Why:** vertical slice of the framework.
- **Verified:** compiles; 7 GameTests (definition load, stats, phases, aoe radius, summon, command, save/load).

### C4 Project docs and folder move
- **Files:** `CLAUDE.md`, `CHANGELOG.md`, `docs/BOSS_JSON.md`, `docs/MINDMAP.md`, `docs/brain_map/index.html`.
- **What:** Project rules and decisions D1 to D4 in CLAUDE.md. Brain map artifact (https://claude.ai/artifact/3FjRnpZ2zdZv5N7heZhxH6) copied into the repo. Project moved from `C:\Users\Ashraf\Encounter` to `C:\Users\Ashraf\Desktop\Encounter` by Ashraf's choice; the stray `Videos\EncounterMod` copies were deleted after comparing them byte for byte.
- **Verified:** build and unit tests ran from the new path.

### C5 Combat core: data definitions (everything configurable in JSON)
- **Files (new):** `boss/BarDef`, `PartDef`, `ResetDef`, `RespawnDef`, `RespawnRule`, `LootDef`, `ProjectileDef`, `EffectDef`, `PartLayout`. **Changed:** `AbilityDef`, `PhaseDef`, `BossDefinition`.
- **What:**
  - Boss bar: `bar.color` (pink, blue, red, green, yellow, purple, white) and `bar.style` (progress, notched_6/10/12/20); a phase may set `bar_color`.
  - Hitbox parts: up to 12 per boss (`BossDefinition.MAX_PARTS`). Fields: id, size [w,h], offset [x,y,z], multiplier (weak point above 1, armour below 1), hp (breakable), broken_multiplier, exposed_in (phase ids), closed_multiplier, on_break_command, on_break_message, break_slow.
  - `reset` (radius, grace_ticks, heal), `respawn` (cooldown_seconds, real_time, min_players, radius, time_of_day), `loot` (mode drop or per_player, table, entries with item/min/max/chance, xp), `body_multiplier`.
  - `AbilityDef` now has 16 fields (the limit of DFU's record codec). New settings must go into nested objects such as `projectile` and `effect`. Added `targets` (players or all), `amount`, `duration`.
  - Validation rules: first phase hp_below 100, falling thresholds, unique part ids, `exposed_in` must name real phases, bar colours and styles checked, loot max >= min, unknown ability or model types rejected.
  - `PartLayout` (pure): the part boxes as one short string that the server syncs so clients can aim at parts. `RespawnRule` (pure): decides if a dead boss may return.
- **Why:** Ashraf asked for flexibility, per-limb hitboxes with weak points, wipe/reset/respawn conditions, loot, boss bar colours.
- **Verified:** 32 JUnit tests (parsing, validation, every ability type parses, rule logic, layout round-trip and rotation).

### C6 Combat core: abilities (5 to 13) and the friendly-fire fix
- **Files:** `boss/ability/AbilityType`, `boss/Allies`, `boss/BossProjectile`, `core/EncounterEntities` (projectile type), `client/EncounterClient` (no-op renderer).
- **What:**
  - **Fix:** attacks no longer hurt the boss's own summons. `Allies.markMinion` tags every summon with the boss's UUID; `Allies.isFriendly` covers the boss, its parts, other bosses and any minion. Damage reaches players only unless `targets: "all"`, and never friendlies.
  - **Custom projectile** (`BossProjectile`): particle trail chosen by id, lifetime, gravity, homing, explosion radius; never hits the boss side; vanilla fireball still available with `kind: "fireball"`.
  - **8 new abilities:** shockwave (only hits players on the ground, jump it, knockback), beam (instant line, stops at walls), pull, teleport (behind target), leap (jump then slam on landing), heal (fraction of max health), shield (damage reduction for N ticks), effect (any potion effect).
- **Why:** Ashraf: more flexibility, fix the area attack hitting its own summons, custom projectiles.
- **Verified:** GameTests: aoe spares summons, custom projectile hits a stranger and not a minion, heal and shield maths, command, summon.

### C7 Combat core: fight state, parts, reset, respawn, loot
- **Files:** `boss/BossFight` (new), `BossEntity` (rewritten), `BossPart` (new), `BossLoot` (new), `BossSpawners` (new), `BossRegistry` (test hooks), `command/EncounterCommands` (rewritten).
- **What:**
  - `BossFight`: phase machine, ability loop (weighted pick, never the same type twice in a row), dash, leap/slam, shield, and the reset logic.
  - **Hitbox parts** use NeoForge `PartEntity`. Each boss owns 12 slots made right after it, and `setId` gives them ids parent+1..+12 so server and client agree. The client learns the layout from a synced string (`PartLayout`). Hits on a part go to `hurtFromPart`: damage times the part multiplier (closed parts use `closed_multiplier`), part hp tracked, breaking runs the message, command and slow.
  - **Wipe and reset:** once engaged, if no living player is within `reset.radius` of home for `grace_ticks`, or the boss is dragged 1.5 x radius away, it heals, returns to phase 0, repairs parts, returns home and removes its summons.
  - **Respawn:** `BossSpawners` (SavedData, saved with the world). `/encounter place <boss>` creates a spawner. When the boss dies the clock starts (real time or game time). It returns when the cooldown passed, enough players are near and the time of day fits. It never loads a chunk to respawn. Real-time cooldowns keep counting while the server is off.
  - **Loot:** `drop` at the boss or `per_player` (each player who hurt it within 128 blocks gets a roll); optional normal loot table through `getDefaultLootTable`; `xp` sets experience.
  - **Commands:** `list`, `spawn`, `place`, `spawners`, `respawn <id>`, `unplace <id>`, `reset`, `kill`.
- **Why:** Ashraf asked for per-limb hitboxes and weak points, wipe/reset/respawn with set conditions, loot, boss bar control.
- **Verified:** 17 GameTests (weak point doubles damage, armour halves it, breakable part breaks and slows and resets, phase-only parts, lost fight resets, placed boss respawns, loot drops, save/load).
- **Known gaps:** a placed boss removed by something other than death (for example discarded in an unloaded chunk) leaves its spawner waiting; `/encounter respawn <id>` fixes it by hand. Respawn announcement and spawner recovery are not built.

### C8 Documentation of the format
- **Files:** `docs/BOSS_JSON.md`, `CHANGELOG.md`.
- **What:** Full field reference for every feature above, all 13 abilities, parts, reset, respawn, loot, commands. Player-words CHANGELOG entry for 0.1.0.

### C9 CustomNPC research
- **Files:** `docs/research/CUSTOMNPC.md` (written by a research subagent, about 190 lines, claims labelled CONFIRMED / INFERRED / GAP).
- **Findings that matter:**
  1. CustomNPCs-Unofficial publishes no source; licence CC BY-NC 3.0. Use ideas only, do not read decompiled code.
  2. It does not have GeckoLib in core. A separate MIT addon adds a "Geckolib Model" type (idle/walk pickers, script control). The CustomNPC+ 1.7.10 fork has an Animation Maker (frame based, per part), but its licence forbids copying 50% or more of its code.
  3. Easy NPC (MIT) documents "render as another entity": client-side only, server hitbox does NOT follow the rendered model. Its allow/deny config is a good idea.
  4. Vitae (MIT) and FIW Bosses (GPL-3.0) already do data-driven multi-phase bosses on 1.21.1. Our difference is the in-game editors, quests, and per-part hitboxes in our own data.
  5. GeckoLib on 1.21.1 is the 4.x line. Wrap GeckoLib calls behind our own interface to ease a later 5.x move. Runtime reload of models/animations is the biggest technical risk: do a spike first.
- **Recommendation recorded:** a `ModelProvider` abstraction (GeckoLib first, client-side proxy entity for foreign mobs second); hitboxes always from our own data; store animations in Blockbench-compatible JSON; first build a hot-reload spike and a read-only animation timeline viewer, then keyframe editing.
- **Not verified:** how CustomNPCs finds other mods' models internally (no source available); gaps are listed in the file.

### C10 IntelliJ setup
- **Files:** `.idea/gradle.xml`, `.idea/misc.xml`, `.idea/.gitignore` (copied from Fantasia's working config: Gradle project link, JDK 21).
- **What:** The project is ready to open in IntelliJ IDEA Community 2024.1.4 (installed on this PC). NeoGradle generates the run configurations when IntelliJ syncs.
- **Verified:** config files created. Opening in the IDE: see C14.

### C11 In-game test harness (client screenshots) and first real game runs
- **Files:** `client/DevShots.java` (new, dev only), `client/EncounterClient.java` (registers it), `tools/shots.init.gradle` (launcher).
- **What:** `./gradlew runClient -I tools/shots.init.gradle` starts the real client at 1280x720 with `-Dencounter.shots=true`. The harness skips the first-run accessibility screen, creates a flat world, spawns `test_warden` and `test_geo`, drops the warden's health to push it through phases 2 and 3, shows hitboxes (F3+B style), saves `screenshots/encounter_*.png` and logs `[Shots]` lines from both the server and the client, then quits.
- **Why:** computer-use cannot see the Minecraft window (it is not a launchable app), so the game is tested by an in-game harness instead.
- **Run 1:** game stuck on the first-run accessibility screen: harness bug, fixed (handles `AccessibilityOnboardingScreen`).
- **Run 2:** completed, no crashes. **Confirmed in the real client:** the boss bar colours work (purple warden, green golem); phases and bar colour sync to the client (phase 1 red, phase 2 pink); the client sees the hitbox parts with ids right after the boss's id (146 then 147, 148, 149); the GeckoLib golem renders with its texture.
- **Problems found in run 2 (fixed in run 3):**
  1. Bosses never targeted the player, so no abilities fired: Minecraft ignores invulnerable players. The harness now gives the player Resistance V instead of invulnerability.
  2. Part `offset` was applied to the bottom of the box, so the head hitbox sat a block too high. Offset is now the CENTRE of the box (`BossEntity.updateParts`, `PartDef` doc, `docs/BOSS_JSON.md`). Sample data already assumed centres.
  3. Bosses spawned too far to see well: now 9.5 blocks away.
- **Run 3:** after these fixes, see C13.
- **Seen but not understood:** many small entity hitboxes with eye lines scattered around the flat world in the screenshots. Likely vanilla passive mobs generated with the flat world, but not confirmed.

### C12 CHANGE.md itself and the rule to keep it
- **Files:** `CHANGE.md` (this file), `CLAUDE.md`.
- **What:** Ashraf asked that every change and implementation is written here in detail and that CLAUDE.md tells Claude to read this file, so context is never lost. CLAUDE.md now has a "Start of every session" rule to read CHANGE.md and a rule to log every change here.

---

### C13 (2026-12-18) Run 3 of the client harness: reviewed
- **Files:** `client/DevShots.java` (cleanup step fixed), this file.
- **Seen in the screenshots and `[Shots]` log lines (real client, flat world):**
  - The bosses now target the player (`target=Dev engaged=true`) and fight; `engaged` turns on by itself.
  - `test_warden` (vanilla, scale 2.0) draws as a 2x zombie; the white box is the boss, the green boxes are its hitbox parts (head, left leg, core) and they sit on the right body areas with the corrected centre offset.
  - Boss bar: purple notched bar in phase 1, red in phase 2, pink in phase 3, matching the JSON (`bar` and `bar_color`). The phase message "The Warden's armour tears away!" shows on the action bar.
  - The custom projectile's particle trail is visible in flight (screenshot `encounter_warden_p2_03.png`).
  - Phase changes were forced by setting health (55% then 20%); the server log shows phase 0, 1, 2 (`siege`, `overdrive`, `meltdown`).
  - `test_geo` (GeckoLib) renders its model and texture, takes the green bar, and fights.
  - No game crash, no model or animation errors in the log.
- **Bug found and fixed:** the harness's scene-change cleanup threw `NullPointerException` (it discarded entities while iterating `getAllEntities()`). Now the entities are collected first. This was harness code, not mod code.
- **Still not confirmed:**
  - Which ability each screenshot shows is by chance (abilities are picked at random), so the ring telegraphs, beam, shockwave, pull, leap and teleport have NOT been individually seen. Only a projectile trail is confirmed visually. Next step: let the harness force each ability type in turn (a dev command that runs one ability) and photograph its telegraph and its hit.
  - Part aiming by a real player (crosshair on a part) and damage through the real melee path are untested; only the server-side routing is covered by GameTests.
  - Many small entity hitboxes with eye lines appear around the flat world. Almost certainly slimes that generate in superflat chunks (below y 40); not our entities. Not confirmed.
  - The GeckoLib `idle` and `walk` animations were not compared frame by frame.

### C14 (2026-12-18) Opening the project in IntelliJ
- **Files:** `tools/open-in-intellij.ps1` (new), `.idea/*` (C10).
- **What happened:**
  1. A normal start of IntelliJ failed with "Start Failed ... java.net.SocketException: Invalid argument: bind" (DirectoryLock).
  2. Cause: leftover lock files from an earlier IntelliJ session on 2026-12-14 in `%LOCALAPPDATA%\JetBrains\IdeaIC2024.1` (`.pid`, `.port`, `.home`, `.appinfo`) and `%APPDATA%\JetBrains\IdeaIC2024.1\.lock`. No other IntelliJ was running. I removed `.pid`, `.home`, `.appinfo` and the `.lock` file (all stale). `.port` is a broken Unix-socket reparse point that Windows will not delete (error 1920 from PowerShell, cmd, .NET, Python and fsutil; WSL has no distro installed), so it is still there.
  3. Workaround: start IntelliJ with `IDEA_PROPERTIES` pointing at a properties file that sets `idea.system.path` to a new folder (`IdeaIC2024.1-encounter`). Settings and the JDK list are untouched. This worked: the IDE opened the project (window title "encounter", project tree shows `C:\Users\Ashraf\Desktop\Encounter`). `tools/open-in-intellij.ps1` does this for next time.
- **Not verified:** Gradle sync, the generated run configurations and the Gradle tool window. The IDE did not start a sync by itself in the 2 minutes I watched, and I cannot click inside IntelliJ without full-screen control (computer use only grants click mode, and background clicks are refused for it). In the IDE, press the Gradle "Load Gradle Project" balloon (bell icon, top right) or use the Gradle tool window refresh.
- **Open for Ashraf:** his normal IntelliJ start is probably also broken by the stale `.port` file. Removing it may need a restart of Windows or a delete from a recovery environment; not tried.
- **Equivalent test path used instead:** the game was run through Gradle (`./gradlew runClient`, C11 and C13), which is the same task IntelliJ's generated "runClient" configuration runs.

### C15 (2026-12-18) Ability lab: all 13 abilities forced and checked in the real game, two bugs fixed
- **Files:** `boss/BossFight` (`force`, `begin`, dash state), `boss/ability/AbilityType` (dash and pull), `boss/AbilityDef` (`withSpeed`), `client/DevShots` (ability lab), `tools/shots.init.gradle` (scene switch), `gametest/BossGameTests` (2 new tests), `docs/BOSS_JSON.md`, `docs/ability_lab_contact_sheet.png`.
- **What was added:**
  - `BossFight.force(def, target, level)`: starts one ability now (warning then effect), exactly as the loop would. Public, so tests, tools and later a map-maker "try this ability" button can use it. The loop and `force` share a private `begin`.
  - The harness has an **ability lab** (`-DencounterScenes=abilities`; `bosses` and `all` also exist). For each of the 13 abilities it builds a clean flat-world scene (lab boss with no abilities of its own, player with Resistance V so damage is logged but harmless, everything else removed), forces the ability, saves 4 screenshots (warning, end of warning, hit, after), listens to `LivingIncomingDamageEvent` for hits from the boss side and then checks the effect itself: damage amounts, knockback, pull distance, teleport distance, heal, shield, potion effect, summon count and ownership, command result. Log lines: `[Abilities] RESULT <type> PASS|FAIL ...`.
  - Run: `./gradlew runClient -I tools/shots.init.gradle -DencounterScenes=abilities --console=plain` (about 3 minutes).
- **Result of the final run (real client): all 13 PASS** (aoe_circle 8.0, shockwave 7.0 plus knockback, projectile 5.0 x2, beam 9.0, pull 3.0 plus pulled closer, dash 10.0, leap slam 12.0, teleport, heal, shield, effect, summon 3 marked zombies, command pig). Screenshots reviewed: fire ring with a growing smoke ring (aoe, leap), ring (shockwave, effect), sparks line through the player (beam), purple particles (pull, teleport, summon), hearts (heal), cyan trail (dash), summoned zombies, pig.
- **Bugs found by the lab and fixed:**
  1. **Dash was far too short (real bug).** It set one velocity and friction ate it: about 3.5 blocks for speed 1.6, so a dash never reached a player 9 blocks away. Now `BossFight.startDash(damage, dir, speed)` holds the locked direction and speed for 10 ticks (distance about speed x 10 blocks, stops on the first player hit). GameTest `dashHoldsItsSpeedAndCoversRealDistance`. Docs updated.
  2. **Pull was cancelled by its own damage (real bug).** It set the victim's velocity and then damaged them; the damage knockback halves the velocity and pushes away from the boss, so the pull moved nobody. Now it damages first and then sets the velocity. GameTest `pullDragsVictimsTowardTheBossEvenWhenItHurtsThem` (uses a pig). (Shockwave already did it in that order.)
- **Harness finding (not a mod bug):** while the camera is a separate marker entity the client does not simulate the player, so knockback and pulls appear to do nothing and the check failed for shockwave and pull in the first run. Those two scenes now keep the camera on the player (third person); both then pass. Any future harness scene that moves the player must do the same.
- **Test note:** the first dash GameTest failed because the boss hit the edge of the 9-block test arena; the test now starts at one end with a smaller speed.
- **Update (C20):** the pull test was mutation-checked: with the old order put back it fails with velocity 0.05 toward the boss, with the fix it passes. The dash test was not mutation-checked.
- **Not verified:** the dash GameTest was not run against the old code to see it fail first. Damage to the player was measured from the damage event, not from health (the player has Resistance V), so real survival balance is untested.

### C16 (2026-12-18) Pushed to GitHub
- **Files:** `.git` (new repository), `.gitattributes` (keeps `gradlew` LF so it runs on Linux, `.bat` CRLF).
- **What:** `git init -b main`, remote `origin` = https://github.com/Ashraf13579/Encounter.git (the repository was empty), commit `af280b4` "Encounter 0.1.0: data-driven boss framework (combat core)" (63 files), pushed to `main` with tracking. Commit identity is the GitHub no-reply address used in Fantasia (`12953125+Ashraf13579@users.noreply.github.com`), local to this repo. The push used the existing `gh` login (account Ashraf13579). Ignored: `build`, `.gradle`, `runs` (game worlds and screenshots), `.idea/workspace.xml`.
- **Not done:** no release tag and no GitHub release; no branch protection or CI. Version in `gradle.properties` is `0.1.0` and is still "in development".
- **Convention from now on:** commit after each logged change batch with a message that points at the CHANGE.md entry; push when Ashraf says so.

### C17 (2026-12-18) Crosshair aiming lab, and the `body_hittable` option
- **Files:** `boss/BossDefinition` (`body_hittable`), `boss/BossEntity` (synced flag, `isPickable`), `client/DevShots` (aim lab), `data/encounter/encounter/boss/test_warden.json` (reworked), `docs/BOSS_JSON.md`, tests.
- **The design problem (found by thinking, then proved in the real client):** crosshairs and arrows pick the nearest box along the line, and the boss's main body box is bigger than any part inside it, so a weak point nested in the body could never be aimed at. Test: a part inside a hittable body: the crosshair picked the body (PASS as the expected, documented behaviour); with `"body_hittable": false` it picked the part (PASS). Same approach as the Ender Dragon, whose main body is not the hit target.
- **What was added:** `body_hittable` (default true). A synced entity flag; `BossEntity.isPickable()` returns false when it is off. Area damage, commands and explosions still hurt the boss. The sample `test_warden` now uses it with parts head, torso, core, left_leg, right_leg (the core sticks out forward at z +0.7 so it can be reached).
- **Aim lab (real client, real input path):** a diamond-sword player's view is pointed at each part, `mc.crosshairPickEntity` is read, and `gameMode.attack` sends the real attack packet. Final result: **PASS**. Picks: head slot 0, torso 1, core 2, left leg 3, right leg 4. Damage the server saw: head 17.5 (7 x 2.5), torso 7.0, closed core 0.7 (7 x 0.1, the core is closed in phase 1), legs 7.0. This confirms the whole chain: client part ids match the server's (the attack packet carries the part's id), the server resolves a part from an id, and multipliers apply.
- **Things the lab taught (all documented in `docs/BOSS_JSON.md`):**
  1. Parts that overlap along the line of sight shadow each other (the first run's head shot hit the torso, then the core). Keep boxes apart and make reachable weak points stick out. The sample was changed (torso 1.6 high, core moved to the lower torso).
  2. A mob with no AI never turns its body (`yBodyRot` stays 0) and the parts follow the body, so "forward" pointed away from the player. In normal play the body turns; the harness sets it.
  3. A sword's sweep attack adds a second 1.0 hit on the main body after the real hit, even when the body is not hittable (vanilla behaviour). The harness takes the first damage event.
- **Tests:** unit test for the flag; GameTest `bodyHittableFalseLetsCrosshairsPassThroughTheBody` (flag works, area damage still hurts).
- **Not verified:** arrows and our own projectiles against parts through the real client (only melee). Damage numbers with armor, enchantments and crits.

### C18 (2026-12-18) Model hot-reload spike: PASS
- **Files:** `client/ModelPack.java` (new), `client/DevShots` (model lab), `docs/model_hot_reload_spike.png`, `docs/BOSS_JSON.md`.
- **Question (research risk number 1, C9):** can models, textures and animations change while the game runs?
- **Answer:** yes, using only standard Minecraft mechanisms. `ModelPack` registers an always-on resource pack at `<game folder>/encounter_models` (it creates the folder and `pack.mcmeta`) through `AddPackFindersEvent`. Files there override the mod's own. `Minecraft.reloadResourcePacks()` re-reads everything, including GeckoLib's model and animation caches.
- **Measured in the real client:** the model lab writes a new texture and a wider body model into the folder, reloads, then deletes them and reloads again. Reload takes about **1.1 seconds** (1081 ms and 1068 ms). Screenshot diff: 91171 pixels changed before to after; only 10146 differ between before and restored (idle animation motion). A boss entity alive during the reload kept working. Picture: `docs/model_hot_reload_spike.png`.
- **Commands (client):** `/encounter_models reload` (same as F3+T, prints the time) and `/encounter_models folder`.
- **What this means for the editor:** an in-game editor can write the geo, animation and texture files into `encounter_models` and call the same reload; no GeckoLib internals needed. Cost: about 1 second per apply and the whole resource reload, not just one model.
- **Not verified:** animation file changes (only texture and geo were changed; animations use the same reload path but were not compared visually); a dedicated server (models are client-side only, so the server needs nothing); how this behaves with many mods' resources (1.1 s is for this small dev setup).

### C19 (2026-12-18) AI authoring: schema, guide, example, error command
- **Files:** `docs/boss.schema.json`, `docs/AI_BOSS_PROMPT.md`, `docs/examples/frost_queen.json`, `boss/BossRegistry` (keeps load errors), `command/EncounterCommands` (`/encounter errors`), `src/test/.../AuthoringDocsTest.java`.
- **What:**
  - JSON Schema (draft 2020-12) of the whole boss format with descriptions and defaults, `additionalProperties: false` so a typo is an error in any schema-aware editor.
  - A copy-paste prompt plus steps and a table of mistakes AIs make with the exact error text the mod prints.
  - `docs/examples/frost_queen.json`: a full boss (5 parts, 3 phases, 9 ability types, respawn, loot) written from the guide alone.
  - `/encounter errors`: lists boss files that failed to load in the last reload, with the reason (before this, errors were only in the log).
- **Keeping the schema honest:** `AuthoringDocsTest` checks that the ability types, bar colours and styles, times of day, loot modes, projectile kinds, targets and the part limit in the schema equal what the code accepts; that every key used in the sample bosses and examples exists in the schema at the right level; and that every example boss loads.
- **Blind test of the guide (done):** a fresh agent that had read only the guide and the schema wrote a "lava golem" (700 health, 3 phases, 3 parts, 9 abilities, respawn after 30 real minutes with 1 player nearby, per-player loot). Result: the file loads in the mod and every key is in the schema (saved as `docs/examples/lava_golem_blind_test.json`, now covered by `AuthoringDocsTest`). The agent listed 18 things it had to guess. The ones that were documentation gaps are now answered in a new "Details the schema cannot say" section of `docs/AI_BOSS_PROMPT.md` (checked against the code): body box size and scale, which way +z points, part offsets are world blocks, part multiplier replaces `body_multiplier`, broken parts still take hits, `cooldown` is the pause after an ability (not per ability), what `speed` means per ability, fireball ignores the projectile options, which particles work, min_players and loot semantics, `model` is optional, no orange bar colour.
- **Real feature gap the blind test exposed (NOT built):** there is no way to say "heal once" or "use this ability at most N times per fight", and no phase-entry ability or command ("on enter"). The agent had to fake "heals once" with a long cooldown and a high weight, which is not reliable. Planned: a `max_uses` per ability (needs a nested options object, because `AbilityDef` is at the 16-field codec limit) and `on_enter` commands per phase.
- **Build fix:** Gradle did not rerun the unit tests when only docs changed (the tests read `docs/`), so a stale pass was possible. `build.gradle` now lists the docs and sample data as inputs of the `test` task.
- **Not verified:** the schema was not run through a third-party JSON Schema validator (no validator library is in the project); only the tests above check it. The prompt was not tried with ChatGPT.

### C20 (2026-12-18) Flaky GameTests found and fixed
- **Files:** `gametest/BossGameTests`, `build.gradle`.
- **What:** two GameTests were flaky (one failure in three runs each) for reasons in the tests, not the mod:
  1. `customProjectileHurtsStrangersButNotTheBossSide` used a zombie as the boss's minion; in the open test arena a zombie can burn in daylight and "take damage". The minion is now a pig.
  2. `pullDragsVictimsTowardTheBossEvenWhenItHurtsThem` waited 12 ticks and measured distance, but a hurt pig panics and runs off in a random direction. Freezing its AI does not work (a mob with no AI is not moved by physics). It now checks the pig's velocity right after the pull, before any tick.
- **Verified:** 5 consecutive GameTest runs all green after the changes; the pull test fails with the old code (0.05) and passes with the fix (mutation check).
- **Mistake made and caught:** a scripted edit of the pull test also deleted the `body_hittable` test next to it; the run showed 19 instead of 20 tests and it was restored.
- **Also:** `build.gradle` now lists `docs/examples`, the schema and the boss data as inputs of the `test` task, so unit tests that read those files are rerun when they change (a stale pass was possible).
- **Lesson for the next session:** after editing tests with a script, compare the test COUNT (now 20 GameTests, 37 unit tests) as well as pass/fail.

### C21 (2026-12-18) `max_uses`, `on_enter`, and the ability codec limit removed
- **Files:** `boss/AbilityDef` (codec rebuilt), `boss/PhaseDef`, `boss/BossFight`, `docs/boss.schema.json`, `docs/BOSS_JSON.md`, `docs/AI_BOSS_PROMPT.md`, `data/.../test_warden.json`, tests.
- **Why:** the blind test of the AI guide (C19) showed two real gaps: no way to make an ability run once per fight ("heals once") and no phase-start hook.
- **What:**
  - `max_uses` on an ability (0 = unlimited, 1 = once): counted per fight by object identity, skipped by the picker when used up (if every ability of the phase is used up the boss simply waits), reset by a lost fight. `BossFight.exhausted(def)` and `usesOf(def)` expose it. Forced abilities count too.
  - `on_enter` on a phase: commands run as the boss when the phase starts; for the first phase when the fight starts (the first time it becomes engaged after spawn or reset).
  - **The 16-field limit is gone:** `AbilityDef` is now built from two halves joined with `Codec.mapPair`, JSON still flat, 17 fields. New settings go into the second half. Unit test `abilityCodecRoundTripsAllSeventeenFields` round-trips every field.
  - Sample `test_warden` uses both (meltdown phase: two `on_enter` commands, the heal has `max_uses: 1`). Schema, docs and the AI guide updated (the guide's old "no once-per-fight setting yet" note is replaced).
- **Verified:** 39 unit tests, 22 GameTests (new: `maxUsesLimitsAnAbilityToOncePerFightAndResetRestoresIt` (500 hp + exactly one 10% heal = 600 over 60 ticks, then reset restores it), `onEnterCommandsRunWhenAPhaseStarts`). Real client, all scenes in one run (`-DencounterScenes=all`): 13/13 abilities PASS, aim PASS (17.5 / 7.0 / 0.7 / 7.0 / 7.0), nested parts PASS both ways, model hot reload PASS (1067 ms). The screenshot of phase 3 shows the `on_enter` explosion particles and the "Meltdown!" message.
- **Not verified:** the `max_uses` loop test used a pig as target; a real player fight with `max_uses` was not run; `on_enter` for the first phase has no game test (only the code path is shared); commands that fail are silent (output is suppressed on purpose), so a typo in an `on_enter` command does nothing and shows no error.
- **Idea, not built:** validate `on_enter` and ability commands when the boss file loads (parse them with the command dispatcher) so a typo shows in `/encounter errors`.

### C22 (2026-12-18) 0.2 planned and decided by Claude as coordinator
- **Files:** `docs/VERSION_0.2.md` (new), `CLAUDE.md` (decisions D5 to D11, new roadmap pointer).
- **What:** Ashraf asked Claude to coordinate and make decisions with reasons, and to report when a version is fully done. The plan, the new roadmap (0.3 quests, 0.4 PvP, 0.5/0.6 editors, 0.7 flagship content, 0.8 WMD/Fantasia bridges, 0.9 polish) and seven decisions with their reasons are in `docs/VERSION_0.2.md`:
  D5 fight events on the NeoForge bus; D6 parties saved with the world, max 6 (Fantasia's number), config; D7 friendly fire off inside parties; D8 boss scaling +50% health per extra player (WMD Warden's approved number), locked at fight start (anti-exploit); D9 participants = damage dealers plus nearby party (healers get loot); D10 data-driven alignment factions with kill rules and tiers (Ashraf's "good and evil, kill things to gain or lose points"); D11 every version ends with tests, a real-client run and an independent review.
- **Coordination choice:** no parallel sessions for 0.2, because all parts touch the same central files (`Encounter.java`, `BossFight`, `BossEntity`, commands, CHANGE.md) and would collide. Independent work (the review, the blind guide test) goes to separate agents.

### C23 (2026-12-18) 0.2 built: events, parties, scaling, participants, factions
- **Files (new):** `core/events/BossFightEvent`, `PartyEvent`, `AlignmentChangedEvent`; `core/EncounterConfig`; `party/PartyBook` (pure rules), `PartyData` (SavedData), `Parties` (commands, friendly fire); `boss/ScalingDef`; `faction/FactionDef` (pure), `FactionRegistry`, `FactionPoints` (player attachment), `Factions` (kill handling, commands); `data/encounter/encounter/faction/light_and_shadow.json`; `gametest/AllianceGameTests`; unit tests `PartyBookTest`, `ScalingDefTest`, `FactionDefTest`; `docs/PARTIES_AND_ALIGNMENT.md`.
- **Files (changed):** `BossDefinition` (`scaling`, now at the 16-field codec limit, noted in the code), `BossEntity` (`applyScaling`, `clearScaling`, `damageScale`, `abilityDamage`, `participants`, `definitionId`, Defeated event), `BossFight` (counts players and scales on engage, events, removes scaling on reset), `AbilityType` and `BossProjectile` paths use scaled damage, `BossLoot` (participants), `EncounterCommands` (operator check per subcommand; `errors` also lists factions), `Encounter.java`, schema, BOSS_JSON, AI guide, `test_warden.json` (scaling block), `gradle.properties` (0.2.0).
- **Details worth knowing:**
  - Brigadier keeps the FIRST requirement set on a literal, so the old operator-only `/encounter` root would have locked players out of `/encounter party` and `/encounter faction show`. The root is now open and every operator subcommand checks permission 2 itself.
  - Points from a boss kill go to every participant via the Defeated event; ordinary kills go to the killer via `LivingDeathEvent` (bosses are skipped there so nobody gets points twice).
  - Scaling modifiers are saved with the entity; `damageScale()` reads the attribute, so it is right after a restart even though `engaged` is not saved.
- **Verified:**
  - 62 unit tests (13 party rules, 5 scaling, 6 faction, plus the earlier ones), 26 GameTests (new: scaling up, cap, percentage kept and removal; all four fight events including participants; zombie and villager kills change points and cross a tier, clamp; sample faction loads). The GameTest server is a dedicated-server environment, so it doubles as the dedicated-server check (a full `runServer` needs the Minecraft EULA accepted, which Claude does not do for Ashraf).
  - **Real client (`-DencounterScenes=alignment`): PASS.** A real sword kill of a villager took the player from 60 to 35 points (Trusted to Neutral, message shown); the warden fight counted 1 player (health stays x1); a real killing blow through the torso part made the player a participant: +100 to 135 (Neutral to Trusted), per-player loot (diamonds) went into the inventory, XP awarded.
- **Not verified at C23 (done later in C24):** anything that needs two real players. Still not verified: PvP `kill_player` rules between real players.

### C24 (2026-12-18) Two-player rig: real players on a LAN world
- **Files:** `client/DevMpPair.java` (new, dev only), `client/EncounterClient` (registers it), `tools/mp_pair.py`, `tools/mp_pair.init.gradle` (new).
- **What:** adapted from Fantasia's rig, but without a dedicated server (that needs the Minecraft EULA accepted, which Claude does not do for Ashraf): player "Dev" makes a flat world and opens it to LAN on port 25599 with authentication off (offline dev accounts); the script copies Dev's java command line and starts "Dev2" as a plain java process (two Gradle `runClient` at once are not safe) joining localhost:25599, with `MOD_CLASSES` set by hand. Everything is driven through real chat commands (`/party invite Dev2`, `/party accept` sent by Dev2's client when the invite arrives in its chat, `/party ff on`, `/party leave`) and real attacks through the crosshair.
- **Result (first run and again after the C25 fixes): all 6 PASS.** Invite and accept between two real players (party size 2); friendly fire OFF blocks the hit (attempt seen, Dev2 health 20); friendly fire ON lets it through (19.83); the warden scales for 2 players (450 = 300 x 1.5); Dev kills it, and Dev2, who never hit it, gets per-player loot (2 diamonds) and +100 points like Dev; Dev leaves and Dev2 leads. Run: `python tools/mp_pair.py` (about 1 minute plus game start-up).
- **Not covered:** 3+ players, a dedicated server, ping/lag (Fantasia's rig has a latency proxy option; not ported).

### C25 (2026-12-18) Independent review of 0.2 and the fixes
- **How:** a separate agent that had not seen the build read the 0.2 commit for correctness bugs (D11). Verdict: nothing serious (no crash, nothing that breaks a dedicated server, no NBT mismatch, no double rewards). Seven smaller findings, all fixed:
  1. `/party promote` posted a false `PartyEvent.Joined` and told the party the new leader "joined". Promote now reports nobody joining and sends a "now leads the party" message. Unit test.
  2. The `party.shortCommand` setting could never work: commands register before per-world SERVER configs load, so it always read the default. It is now a COMMON (startup) setting in `config/encounter-common.toml`. **Proved:** with the file set to false the server logged "/encounter party only" and with true "/encounter party and /party".
  3. `BossFightEvent.Defeated` (and the respawn clock, an older bug) fired even when another mod cancelled the boss's death. Both now need the death to really happen. GameTest `aCancelledDeathPostsNoDefeatedEvent`.
  4. A party made by `/party invite` posted no Joined event for its creator. Fixed.
  5. Offline members could not be kicked or promoted (the command took online players only), and a party whose leader never came back could not be managed. Kick and promote now take a name (offline works), and a leader who logs out hands over to the first member still online. Unit test for the hand-over rule.
  6. `/encounter faction add` with a huge number wrapped around and clamped to the wrong end. Now summed as a long. GameTest `hugePointChangesDoNotWrapAround`.
  7. Creative-mode players near the boss counted for scaling (an operator watching made the boss 50% tougher). Spectators and creative players no longer count.
- **Verified:** 64 unit tests, 28 GameTests; the two-player rig and all single-player scenes rerun (C26).

### C26 (2026-12-18) 0.2 complete: final verification and brain map
- **Final runs after the review fixes (C25):** 64 unit tests and 28 GameTests green; two-player rig 6/6 PASS (Dev2 got 5 diamonds this time: loot rolls 2 to 5); all single-player scenes in one client run (`-DencounterScenes=all`): bosses, 13/13 abilities, aim (17.5 / 7.0 / 0.7 / 7.0 / 7.0), nested parts both ways, model hot reload (1066 ms), alignment (villager kill 35, boss kill 135, tier changes both ways); 0 errors or exceptions in the log.
- **Brain map** (`docs/brain_map/index.html` and the artifact https://claude.ai/artifact/3FjRnpZ2zdZv5N7heZhxH6): rebuilt on the new roadmap; ideas now have a "done" status; 0.1 and 0.2 work marked done; open questions refreshed. Not looked at after the update (the browser pane is not signed in to claude.ai); the change is data only.
- **Version** `gradle.properties` 0.2.0; `CHANGELOG.md` has 0.1.0 and 0.2.0 sections.
- **GitHub:** not pushed. 0.1 follow-ups (C17 to C21) and all of 0.2 are local commits waiting for Ashraf's go-ahead.

### C27 (2026-12-18) 0.3 built: party screen, party XP and levels, data-driven perks
- **Design:** `docs/VERSION_0.3.md` D12 to D16 (coordinator), plus D17 to D25 decided while building, each with its reason (perk stacking, XP rule details and the kill cap, level computed from XP, one progression file, the screen protocol and its limits, default key O instead of P, layout, perk details, age and names).
- **Files (new):** `party/PartyProgression` (pure: the progression file, curve, perk sums, auras), `party/PartyXp` (pure: together, near, boss XP, bonus rounding, kill cap, orb bonus), `party/PartyText` (pure: age and perk texts), `party/ActionLimiter` (pure: token bucket), `party/ProgressionRegistry` (reload listener, errors, test override), `party/PartyProgress` (grant API, XP sources, level-up title and events, auras, orb bonus, loot chance), `party/PartyActions` (ONE action path for commands and the screen), `party/PartyPayloads` (action, snapshot, notice, open; limits checked when reading), `party/PartyNet` (payload registration, validation, rate limit), `party/PartySync` (snapshots: on every change to all online members, once a second for open screens), `core/events/PartyXpEvent`, `PartyLevelEvent`, `client/ClientParty` (key, last snapshot and notice), `client/PartyScreen`, `client/DevPartyLab` (dev), `data/encounter/encounter/party/progression.json` (10 levels), `gametest/PartyGameTests`, unit tests `PartyProgressionTest`, `PartyXpTest`, `PartyTextTest`, `ActionLimiterTest`.
- **Files (changed):** `PartyBook` (name, creation time, XP, decline, rename, size bonus per party, 64 ceiling, `byId`, `pendingInviter`, `cleanName`, `addXp`), `PartyData` (saves Name, CreatedAt, Xp; size bonus from the progression; `load` public for tests), `Parties` (commands now call `PartyActions`; `/party` alone opens the screen, `list`, new `decline` and `rename`; `player()` with a GameTest hook for fake players; `displayName`), `BossEntity.participants` and `BossLoot` (member lookup through `Parties.player`; the `boss_loot_bonus` extra roll), `EncounterCommands` (`/encounter errors` lists progression errors), `Encounter.java` (`Parties.register(modBus)`), `EncounterClient` (key mapping, `ClientParty.setup`), `DevShots` (dispatches the `party` scene; helpers package-private), `DevMpPair` and `tools/mp_pair.py` (below), lang file, `gradle.properties` 0.3.0.
- **How the pieces fit:** the client sends `PartyPayloads.Action` (an action number and one text, at most 36 characters). `PartyNet` drops unknown numbers, rate-limits (10 at once, 5 per second), resolves the target (Invite: an online player by exact name; Kick and Lead: a UUID), then calls `PartyActions.perform`, the same method the commands call, so rules, events and messages are identical. Every action pushes fresh snapshots to everyone it touched. `PartyNet.clientSink` is a plain `Consumer` that the client package sets, so the server never loads a client class (checked: the GameTest server, a dedicated-server environment, starts and runs all tests).
- **Why the key is O:** vanilla binds P to Social Interactions (checked in the 1.21.1 source: `keySocialInteractions` is 80 = P). With both on P, vanilla opens its screen first on a server and ours never shows (D22).
- **Pitfalls hit while building (worth knowing):**
  1. Rebuilding the screen's widgets on every snapshot (health once a second) took the focus away from the name box while typing. Widgets are now rebuilt only when members, leader, friendly fire, the invite or the window size change; names and health are drawn from the newest snapshot (D23).
  2. GameTests run side by side in one server and share the party XP clock and one progression. The party GameTests therefore check their own party's `PartyXpEvent`s (by party and reason), never totals, and all set the same test progression.
  3. Fake players are not in the player list, so member lookups go through `Parties.player()`, which also sees fake players a GameTest registered. Production behaviour is unchanged (the map is empty outside tests).
- **Verified:** 85 JUnit tests (21 new), 36 GameTests (8 new), all green (`./gradlew cleanTest test runGameTestServer`). New GameTests: kill XP with a member near / none alone, offline, too far or for a pig; boss XP 150 for 2 members and none for a party with one participant, one level event 1 to 3; time together and not when 100 blocks apart; perks (Speed aura near, none alone; orb 10 to 15 with +50%; one extra slot; two loot rolls for both members); grant with and without the bonus, events, save and load keep XP, name, age and leader; the shared action path's rules and events; payload round trip and refusal of a 100 000-member list and a 500-character action text; the shipped progression loads. Mutation check: with the orb bonus switched off and with the kill "member near" check removed, the two matching GameTests fail (both caught), then restored.
- **Not verified here:** see C28 for the real client and two players.

### C28 (2026-12-18) 0.3 in the real client and with two real players
- **Party scene** (`-DencounterScenes=party`, new `client/DevPartyLab`): the key opens the screen (it reports "O"), Create, the snapshot (3 members, level 3, 450 XP), Rename by typing into the box, the friendly fire button (server on, button relabelled), Kick, Invite of an offline name (red "No player named Nobody is online." on the screen), Lead (the screen turns into a member's view: no Kick, no Rename, Leave only), Leave, the key closes it, `/party` opens it. Clicks and typing go through the screen's own `mouseClicked` and `charTyped`, so the real widgets are pressed. Layout check (every widget inside the panel, none overlapping) at GUI scale 3 (427 x 240, 1280 x 720 auto) and 2 (640 x 360): all PASS. **15 of 15 RESULT lines PASS** (C28 first said 17: a miscount, corrected in C29), 0 errors in the log.
- **Screenshots looked at** (`runs/client/screenshots/encounter_party_*.png`): readable at scale 3, nothing overlapping. Three problems found in the first run and fixed: the perk level column was too narrow for "Lv10" (text touched); the create message was cut off and named the wrong key; the vanilla first-world tutorial toast covers the top right of any screen, which hid "together for ..." and the member's friendly fire text (that text moved into the Members header; the harness now turns the tutorial off so screenshots show the whole panel). Notices now wrap to two lines.
- **Two-player rig** (`python tools/mp_pair.py`): Dev opens the screen with `/party`, types Dev2 and clicks Invite; Dev2's client opens its screen when the invite arrives and clicks Accept; the host's screen shows both; a husk (does not burn in daylight) killed with Dev2 near gives party XP 2; the boss both took part in gives 160 (100 + 0.2 x 300); the host and the guest each compare their own screen data with the server (members, XP, level, leader) after the kill and after the boss. The script now counts RESULT lines and prints a summary (13 expected). Old checks kept (friendly fire off and on, scaling to 450, shared loot and points, leader handover). **13 of 13 PASS.**
- **Rig bug found and fixed (not a mod bug):** the first run's husk survived a bare-handed hit (1 damage minus the husk's natural armour leaves 0.06 health); the sword's sweep at the boss later killed it, so its XP came too late. Dev now gets the sword before the husk.
- **Whole client suite rerun** (`-DencounterScenes=all`, after all 0.3 code): abilities 13/13, aim 3/3, alignment 2/2, party 15/15 PASS, bosses shots taken, 0 ERROR lines in the log. **Models: FAIL** (before and restored pictures differ). Cause: while it ran, the Blender session had its own files in `runs/client/encounter_models` (`sample_geo.animation.json`, `sample_geo_glowmask.png`), so the "before" and "restored" frames were not the same model state. Party code does not touch models. The scene deletes and rewrites only `sample_geo.png` and `sample_geo.geo.json` there; if the other session had put copies of those two files there, they were removed (reported to the coordinator). Rerun the models scene when that folder holds no other session's files. The coordinator agreed this was an environment clash, not a 0.3 regression; after its all-clear the models scene alone PASSED (C29).
- **Not verified:** a dedicated server with real clients (the GameTest server covers dedicated-server class loading only); more than 2 real players; the aura and orb perks with real players (GameTests only); Tab completion in the name box (code path not driven by the harness); a full level-up title seen on screen (the title is sent; screenshots do not show it reliably).

### C40 (2026-12-18) The Blender boss pipeline (D34): kit, rig contracts, gates, silhouette test
- **Files (new):** `tools/blender/encounter_kit.py`, `rig_contract.py`, `gates.py`, `blender_view.py`, `make_boss.py`, `README.md`;
  `tools/blender/fantasia_original/boss_kit.py`, `boss_stage.py` (Fantasia's originals, unchanged, reference only).
- **What:** Fantasia's kit copied and improved, as D34 asked. Pure Python + numpy core (model of cubes on bones, box-UV atlas and
  painter, clips as pose functions sampled into keys, GeckoLib export, PNG I/O) and a forward-kinematics routine that repeats
  GeckoLib 4.9.6's own render math. `gates.py` checks the exported files: rig contract, bone/cube counts, texture size and texel
  density, glowmask (also per named bone), zero-size and floating cubes, ground contact and height, visible bounds, the
  standard animation set with loop modes, seamless loops, windup -> release continuity, ground contact while clips play, walk
  leg swing and walk ground speed. `blender_view.py` renders the silhouette test (idle pose, black on grey: front, side,
  back three-quarter, far view; prints the fill ratio) and a textured pose preview from the exported files. `make_boss.py`
  runs it all (about 6 s) and installs or uninstalls the 4 files in `encounter_models`; `--showcase` installs a judging-only
  variant in which idle and walk loop through all the other clips. Rig contracts: biped in use; quadruped and flyer reserved
  as drafts. Every gate and every improvement with its reason: `tools/blender/README.md`.
- **Decisions (D35 to D38):**
  - **D35** box UV (Minecraft/Blockbench layout), whole-unit cubes, 1 texel per model unit: Blockbench can repaint the texture by
    hand, the gates can check it, and Fantasia's per-face packing could only be repainted by re-running its script.
  - **D36** model units written 1:1 (16 per block) and bare animation names (`idle`, not `animation.x.idle`). Fantasia's kit did
    both wrong for Encounter (it built at 8 px per block but wrote 16; its names are never asked for by `BossEntity`).
  - **D37** the biped rig contract (`root > hips > torso > head`, arms with forearm and hand, legs with shin, optional
    `right_item`, `core`, `cape` and others) and the standard set `idle, walk, hit, death (hold_on_last_frame), phase_enter`
    plus at least one `<ability>_windup` / `_release` pair. Weapons hang on `right_item`/`left_item` so a boss can swap weapon
    and keep its animations; the usual weak point is `core`.
  - **D38** the silhouette test shows the idle pose, not the rest pose: nobody sees the rest pose in game. (The first test, of
    the rest pose, hid that the sword vanished edge-on from the front: the guard stance was changed for it.)
- **Found by the gates on the first runs (they work):** the hand-tuned walk sank the feet 2 units (now `lock="hips"` plants the
  front foot, a kit feature); the death clip pushed the sword tip 26 units under the ground; a commented-out leg line made the
  walk legs stand still (caught by the walk-swing gate).
- **Verified:** gates on the template (C41) all PASS; Blender 4.5 renders; GeckoLib conventions confirmed in the game (C42).
- **Not verified:** the gates on a hand-made Blockbench model (they read per-face UV too, untested); `read_png` on interlaced or
  16-bit PNGs (refused with a message); the quadruped and flyer contracts (names only).

### C41 (2026-12-18) Biped template: the 2.5x knight-king blockout
- **Files (new):** `tools/blender/biped_template.py`; its export in `docs/models/biped_knight/` (geo, animation, texture,
  glowmask, `_gates.md`, `_silhouette.png`, `_preview.png`, and the in-game contact sheets `ingame_*.jpg`).
- **What:** 17 bones (the 14 contract bones plus `cape`, `core`, `right_item`), 44 cubes, 128 x 128 texture, glowmask on the
  visor eyes and the chest core. 4.9 blocks tall at the boss JSON scale 1.5 (the scale `test_geo` uses), 3.0 wide. Shape first:
  crown spikes, wide pauldrons, cape, a greatsword held up beside the head in the guard stance. Clips: idle 2.4 s (breathing
  guard), walk 1.0 s (ground-locked, feet cover 3.0 blocks/s, matched to the 2.9 blocks/s the test boss was measured walking in
  game), hit 0.5 s, death 2.6 s (staggers, kneels, slumps, holds), phase_enter 1.6 s (roar), slam_windup 1.0 s (= telegraph 20
  ticks, ends overhead), slam_release 0.7 s (starts exactly where the windup ends).
- **Gates:** all PASS (`docs/models/biped_knight/biped_knight_gates.md`). Silhouette front fill ratio 0.55.
- **Open:** this is a template, not the flagship: the texture is a simple painted blockout; no face detail beyond the visor.
  (It is also the `test_knight` sample boss of C49: a placeholder to prove the tech, not a boss to ship.)

### C42 (2026-12-18) The template in the real game: three client runs
- **How:** `make_boss.py biped_template --install runs/client --as encounter:sample_geo`, then
  `./gradlew runClient -I tools/shots.init.gradle -DencounterScenes=bosses --console=plain`, `encounter_golem_*` looked at by
  Claude (crops enlarged); afterwards `--uninstall`. Runs 2 and 3 used `--showcase` to see the clips the code cannot trigger yet.
  No GeckoLib or model errors in any log. The folder is clean again (only `pack.mcmeta`).
- **Seen (good):**
  - Run 1 (21:17, normal files): the knight renders with its texture, facing the player (visor and chest core toward the
    camera: front = -z is right), the sword in its own right hand (viewer's left: right = -x is right) and raised up beside the
    head (negative x rotation = forward/up: the rotation signs are right). Crown, gold trim, red tabard and cape, grey steel
    read clearly against grass and sky by day, small at about 20 blocks and close up. The walk plays: stride and torso twist
    are visible (frames 6 and 7); the boss walked during all 8 shots.
  - Runs 2 and 3 (showcase): phase_enter roar with arms flung wide, the windup ending with both arms overhead and the blade
    above the crown, the release swinging down-forward, death kneeling and slumped with the sword on the ground. Each matches
    the Blender preview, so `encounter_kit.fk` and GeckoLib agree.
- **Seen (bad / to fix later):**
  - The boss's collision box (white) is the default entity box at scale 1.5, about 0.9 x 2.9 blocks: it covers the legs and
    belly of a 4.9-block knight, and `test_geo`'s head part (green, offset y 2.6) sits at the chest. The real flagship needs
    its hitbox parts sized to the model (and, with D32, following bones).
  - Idle was never on screen in its own clip (the boss walked every shot); it is seen only as the start of the showcase loop
    and in the Blender preview.
  - The glowmask does not glow (no glow layer in `GeoBossRenderer`); by day the eyes and core still read as light pixels.
- **Not verified:** night, shaders, foot sliding in motion (stills only; speeds matched by numbers), per-face texture
  orientation (the face details are symmetric).
- **Run clash (lesson):** my run 2 was launched in the same batch as the process check, which found the party session's
  two-player client running; it was stopped before any client started. Then the party session's `models` scene deleted the
  installed geo and texture; they were reinstalled before run 3 and the files checked. Runs 1 and 2 came before that and show
  the knight. Lesson: check first, then launch, never both in one batch; check the installed files right before a run.
- **Code needed (written into `docs/VERSION_0.4.md`, not done here):** glow layer; playing hit/death/phase_enter/windup/
  release from the fight; walk speed tied to ground speed; a night and close side view in the harness.

### C29 (2026-12-18) Independent review of 0.3 and the fixes; final verification
- **Review:** a separate agent that had not seen the work read the 0.3 diff (with the vanilla, NeoForge and DFU sources) and reported correctness bugs only. Nothing serious: no crash, no client exploit, no data loss, no double reward. Minor findings, all real, all fixed:
  1. `PartySync`: the logout push used `server.execute`, which runs at once on the server thread, so the other members' snapshots still showed the leaver online and the old leader (no Kick/Lead/Rename for the new one). Now the leaver is queued and their party is pushed on the next server tick, after the handover.
  2. `PartyNet`: OPEN and CLOSE went through the rate limiter; a dropped CLOSE kept the player a viewer (a snapshot every second) until logout. Both now skip it (CLOSE changes nothing; OPEN answers with one snapshot).
  3. `PartyData.load`: a 0.2 party's new creation time was not saved until something else changed, so "together for" reset on every restart. `load` now marks the data dirty when any party had no CreatedAt.
  4. `ProgressionRegistry`: a file with one invalid perk was listed as failed but still used without that perk (DFU's partial result). Now any error means the file is not used (D20).
  5. `PartyBook.cleanName`: invisible format characters (right-to-left override, zero-width) are now refused too, so names cannot disguise chat lines (D25).
  6. Small: after `/reload` every online player gets a new snapshot (`ProgressionRegistry.takeChanged`); when a party goes away, players with an open invite to it get a snapshot, so their Accept buttons go; old kill-cap windows are dropped once a minute.
- **Files:** `party/PartySync`, `PartyNet`, `PartyData`, `ProgressionRegistry`, `PartyBook` (`cleanName`, `invitedTo`), `PartyActions`, `PartyProgress`; tests `PartyBookTest` (+2), `gametest/PartyGameTests` (save/load test also checks that a 0.2 save is marked dirty and a 0.3 save is not).
- **Correction:** C28 said the party scene had 17 checks; it has 15 RESULT lines. Fixed above.
- **Verified after the fixes:** `./gradlew cleanTest test runGameTestServer`: 87 JUnit, 36 GameTests, all PASS. `-DencounterScenes=all` (`runs/client/encounter_models` empty apart from `pack.mcmeta`, coordinator's all-clear): 34 RESULT lines all PASS (abilities 13, aim 3, models 1, alignment 2, party 15), 0 ERROR lines. `python tools/mp_pair.py`: 13 of 13 PASS. One client at a time throughout.
- **Not verified:** the logout push and the disband-invitee push with real clients (the rig's leave step is not a logout); `/reload` push; a bad-perk file in a real datapack.

### C60 (2026-12-18) Boss music (D39, D50 to D59): built-in tracks, Music Triggers bridge, `#c:bosses`
- **Files (new):** `music/` (`BossMusic` feature entry, `BossMusicDef` file codec, `BossMusicRegistry` reload listener, `FightMusic` server
  side, `MusicTriggersBridge` reflection, `MusicNames`, `MusicTiming`, `MusicCue`, `MusicDirector` client state machine (pure), `MusicPayload`,
  `MusicNet`, `MusicConfig`), `client/ClientBossMusic`, `data/encounter/encounter/boss_music/test_warden.json`,
  `assets/encounter/sounds.json` + `sounds/music/test_warden_{siege,overdrive,sting,defeated}.ogg` (86 KB),
  `data/c/tags/entity_type/bosses.json`, `tools/music/make_sample_music.py`, `docs/MUSIC.md`. **Changed:** `Encounter.java` (one line),
  `docs/VERSION_0.4.md` (D50 to D59).
- **What:** built-in boss music per boss file (`loop`, `intro`, `defeated`, fades, volume, per phase `loop`/`enter`), heard only by the
  players in the arena (reset radius around home) and the participants within 128 blocks; the server drives cues and repeats the current
  phase every 10 s; vanilla music held off; client config `music.bossMusic` and `music.yieldToMusicTriggers`; errors in
  `/encounter music errors` (and `/encounter music list`), registered from the music package. Music Triggers bridge by reflection with D39's
  names, registered at server start and after `/reload`, fired only for the players concerned; the built-in music steps aside while a Music
  Triggers song plays for that player (seen through `PlaySoundEvent`, plus its 20 s grace). Encounter's boss entity in `#c:bosses`.
  Driven only by `BossFightEvent`, `PartyLevelEvent`, `AlignmentChangedEvent`: no boss class was edited.
- **Why:** D39 (a fight needs music out of the box; Music Triggers servers can score fights with their own songs). Details: D50 to D59.
- **Verified:** see C61 to C64.
- **Open:** `/encounter errors` does not list music errors yet (D57: a one-line merge later); a dedicated server not run.

### C61 (2026-12-18) Boss music tests
- **Files (new):** `src/test/.../music/MusicLogicTest` (names, timing, fades, track choice, bad files, the shipped sample against
  `sounds.json`, cue clamping), `MusicDirectorTest` (intro then loop, same loop keeps playing, cross-fade, phase sting, defeated, stop,
  30 s silence, yielding to Music Triggers and back, back-off after an outside stop, disabled, clear, loop-less phases),
  `gametest/MusicGameTests` (5: events and cues only for the arena player and not a player 300 blocks away, in order; wipe; 10 s refire,
  newcomer gets the loop without intro, leaver gets a fade out; party level-up for members only and tier event for the player only;
  registered names, the sample file loads clean, the boss is in `#c:bosses`). The GameTests swap the bridge's sink and the cue sender for
  recorders (Music Triggers is not on the test server) and use their own boss ids, so parallel fights cannot mix in.
- **Verified:** 108 JUnit (87 + 21 music), 41 GameTests (36 + 5), all PASS (in a worktree of `2b72efc` plus the C63 fixes, because the shared
  tree did not compile at the time: the boss-tech session's unfinished files).

### C62 (2026-12-18) Boss music in the real client, with and without Music Triggers
- **Files (new):** `client/DevMusicCheck` (dev only, `-Dencounter.music=true`, its own `@EventBusSubscriber`, so `DevShots` is untouched),
  `tools/music.init.gradle`; `build.gradle`: `localRuntime` and the opt-in switch `-Pdev_musictriggers=true` (D58).
- **How:** `./gradlew runClient -I tools/music.init.gradle --console=plain` (and with `-Pdev_musictriggers=true`), one client at a time
  (checked for `encounter.shots|mp|music` first), run from a detached worktree of `2b72efc` in the scratchpad with the Music Triggers jar
  (18 Nov build) copied next to it. The script fights `test_warden`: engage, 55 % (overdrive), 20 % (meltdown), walk out and back, kill, then
  a second fight that is wiped. With Music Triggers it writes a song (the sample overdrive track) and a trigger on
  `encounter:test_warden_phase_overdrive` (`event_seconds` 12) into the run's own `config/musictriggers/`.
- **Seen in the logs (run 2, no Music Triggers):** intro sting at engage, siege loop starts when it ends (2.1 s later, fade in 40); at
  overdrive the loop is cut (10 ticks), sting, then the overdrive loop; the same at meltdown; walking out: STOP and a 60-tick fade within 1 s;
  coming back: the loop again without intro; kill: the defeated track (4.5 s), then nothing and vanilla free again; second fight: intro, loop,
  wipe: fade out. Vanilla music held exactly while a track played or was due.
- **Seen (run 3, Music Triggers loaded):** "Music Triggers found", "20 Encounter music events registered (server start)". Music Triggers'
  own log: `Music event encounter:test_warden_start / boss_start / test_warden_phase_siege ... for 1 player(s)`, the phase event every 10 s
  (overdrive 3 times, meltdown 6), none while the player was out of the arena, `test_warden_defeated` + `boss_defeated`, and in the second
  fight `start`, `boss_start`, `phase_siege`, `test_warden_wiped` + `boss_wiped`. Its trigger played its song 0.8 s after the overdrive event;
  the built-in music faded out at once ("yield to Music Triggers"), skipped the meltdown sting, and its loop came back at t=74.8, about 20 s
  after Music Triggers' song ended (its event stopped at meltdown). The rest as in run 2.
- **Run 1 found two harness faults (not music faults):** meltdown is at 25 %, not 30 %; abilities knocked the player out of the arena, so
  the music correctly faded (leaver) and the fight reset. Fixed: 20 %, the player is pinned to its spot each second unless the script moves it,
  and the wipe step moves the player away (else the boss engages again at once, as it did in run 1).
- **Not verified:** audio by ear (the logs show which track the sound engine plays and when, not how it sounds); a dedicated server with real
  clients; two players; a Music Triggers silence trigger; the client config switched off in game (JUnit only).

### C63 (2026-12-18) Independent review of the boss music and the fixes
- **Review:** a separate agent read commit `2b72efc` against the NeoForge 21.1.251 sources and Music Triggers' source. Nothing serious (no
  crash, no client class on the server, no API misuse, no state leak). Fixed:
  1. (medium) A phase with no loop sent STOP right after its intro or `enter` one-shot, cutting it within `fade_out` ticks (and again at each
     refire). Now the cue is a LOOP with an empty sound: a playing loop fades, a one-shot plays to its end (`BossMusicDef.loopCue`,
     `MusicDirector`; 2 new director tests).
  2. The Music or Master slider at 0 made the engine drop the loop, which was then retried every ~7 s ("stopped from outside");
     `canStartSilent` does not prevent that. Now a dropped sound with a slider at 0 is not counted as stopped (`ClientBossMusic.Engine.ended`).
  3. A paused singleplayer game counted as 30 s of server silence; the client now does not tick its music while paused.
  4. A sound id longer than 256 characters passed the file check but could not be sent; now refused in the file (new test).
  5. `MusicLogicTest.trackPerPhase` compared only the number of sounds; now the set.
- **Accepted, documented (D59 notes):** Music Triggers' download and Silence states are not seen (loop retried, inaudible); one player in two
  fights; the GameTest recorders stay installed for the JVM (harmless on the test server; `/test` in a dev client would keep them).
- **Verified after the fixes:** 108 JUnit, 41 GameTests PASS (worktree, see C61); the real-client run after the fixes is C64.

### C64 (2026-12-18) Boss music: real-client run after the review fixes
- **How:** as C62, with Music Triggers (`-Pdev_musictriggers=true`), worktree of `2b72efc` plus the C63 fixes; process check first.
- **Seen:** the same timeline as C62 run 3: intro then siege loop, overdrive sting, Music Triggers' song 0.8 s after the overdrive event and
  the built-in music yielding, its loop back at t=73.8, walk-out fade, return without intro, defeated track, second fight wiped and faded.
  Music Triggers received 20 `Music event encounter:...` events, each "for 1 player(s)". No exception or error in the log.
- **Not verified:** as C62 (by ear, dedicated server, two players).

### C43 (2026-12-18) 0.4 boss tech: the definition format (D49 codec)
- **Files:** `boss/BossDefinition.java`, `PartDef.java`, `PhaseDef.java`, `AbilityDef.java`, new `AnimationsDef.java`, `BodyDef.java`, `MovementDef.java`,
  `boss/climb/ClimbDef.java`, `GripDef.java`; `docs/boss.schema.json`.
- **What:** new optional blocks `animations`, `body`, `movement`, `climb`; part `bone`, `climb_only`; phase `enter_animation`, `enter_invulnerable`;
  ability `animation`, `windup`, `release`, `land`. `BossDefinition` was at DFU's 16-field limit, so it is now `Codec.mapPair(Main, Tech)`
  (as `AbilityDef`). The old constructors stay (pre-0.4 code and tests compile unchanged). Checks: `climb_only` needs climb points, `land_in`
  must name real phases, grip ids unique, at most 16 grips, `min_grab` not above `stamina`.
- **Verified:** `BossTechDefinitionTest` (defaults, every shipped and example boss loads, round trip, bad files rejected); `AuthoringDocsTest`
  green with the schema.

### C44 (2026-12-18) Server rig and forward kinematics (D41)
- **Files:** `boss/anim/Rig.java`, `RigPose.java`, `RigRegistry.java`; `data/encounter/encounter/rig/knight.*`.
- **What:** the server reads a data copy of a GeckoLib model (bones, pivots, rest rotations, clips with linear keys, loop/hold modes) and
  poses any bone at any time. Molang in a clip reads as 0 with one warning. Limits: 256 bones, 128 clips; unknown parents and parent loops cut.
- **Verified:** `RigPoseTest` against numbers from the Blender kit's own FK (rest, slam windup/release, death, walk), to 1e-4.

### C45 (2026-12-18) Fight-driven clips (D40, D42, D48, D49)
- **Files:** `boss/anim/AnimClock.java`, `boss/BossAnimator.java`, `BossFight.java`, `BossEntity.java`, `client/ClientBossTech.java`.
- **What:** the server clock plays idle/walk and one action clip; windup lasts the telegraph then the release plays; `hit` when hurt and idle;
  phase enter clip + invulnerable window; death clip held while the body stays (`death_ticks`). Clients get `clip|seq|ticks|hold` and one
  GeckoLib controller plays it (missing clips skipped, checked against GeckoLib's baked animations). Walk clip speed from `walk_speed`.
- **Verified:** `AnimClockTest`; GameTests `windupLastsTheTelegraphThenTheReleasePlays`, `phaseEnterPlaysItsClipAndTheBossCannotBeHurtMeanwhile`,
  `deathClipKeepsTheBodyUntilItEnds`; real client (C55).

### C46 (2026-12-18) Hitbox parts on bones and the Pose payload (D32, D41)
- **Files:** `BossEntity.java` (`updateParts`), `BossAnimator.java`, `boss/BossNet.java`.
- **What:** parts with `bone` take their centre from the server pose; the server sends part and grip offsets plus grip owners and `hang`
  to trackers (`Pose`, arrays capped at 36/48/16 floats/ints on read). Fixed-offset parts unchanged.
- **Verified:** GameTest (sword part above the head in the windup, at the ground in the release); real client: the client's sword box at
  y 4.37 in the windup and 0.63 in the release, boxes seen on the sword in the shots (C55).

### C47 (2026-12-18) Body size, glow, flying (D43, D46, D47)
- **Files:** `BossEntity.java`, `client/GeoBossRenderer.java`, `boss/BossFlight.java`.
- **What:** `body` sets the box (synced, `refreshDimensions`); glowmask layer only when the `_glowmask` texture exists; flying with
  `FlyingMoveControl`, aiming over the target (or `fly_height` over home: first version used the heightmap, which in a roofed arena is the
  roof, found by the GameTest), landing in `land_in` phases, for `land` abilities and to die; no fall damage for flyers.
- **Verified:** GameTests `knightLoadsWithItsServerRigAndBodySize`, `flyingBossHoversAndLandsInItsLandPhase`; glow seen at night (C55).
  **Not verified:** a flying boss in the real client (no flying model exists yet).

### C48 (2026-12-18) Climbing and shake_off (D31, D44, D45)
- **Files:** `boss/climb/BossClimb.java`, `Climbing.java`, `ClimbRules.java`, `boss/ability/AbilityType.java` (`SHAKE_OFF`), `BossEntity.java`
  (riding overrides), `client/ClientBossTech.java` (use key, grip sparks, grip bar).
- **What:** as D44/D45. The boss ignores its own climbers as targets (it would spin round to face a climber that turns with it) and cannot
  melee them; climbers turn with the boss like boat passengers. Grip bar under the crosshair (first version sat on the action bar line and
  collided with "Press Shift to Dismount" and "Thrown off!", seen in shots).
- **Verified:** `ClimbRulesTest`; GameTests `climbersGrabOneGripEachHopAndLetGo`, `anEmptyStaminaBarDropsTheClimber`,
  `shakeOffThrowsTheUnbracedAndCostsTheBracedStamina`, `climbOnlyPartsTakeDamageOnlyFromClimbers` (with `gametest/TestClimber`, a riding
  server player: NeoForge's FakePlayer refuses `startRiding`); real client (C55) and two players (C56).

### C49 (2026-12-18) Sample boss: Test Knight-King
- **Files:** `data/encounter/encounter/boss/test_knight.json`, `assets/encounter/{geo,animations,textures}/entity/knight*` (from
  `docs/models/biped_knight/`, model id `encounter:knight`).
- **What:** 400 health, 10 bone parts (crown `climb_only`, core open in the last phase, sword on the right hand), 5 grips, three phases with
  the slam (windup/release), summons and shake_off.

### C50 (2026-12-18) Tests for the boss tech
- **Files:** `src/test/.../boss/anim/RigPoseTest.java`, `AnimClockTest.java`, `boss/climb/ClimbRulesTest.java`, `boss/BossTechDefinitionTest.java`;
  `gametest/BossTechGameTests.java` (9 GameTests), `gametest/TestClimber.java`.
- **Found by them:** FakePlayer has no network channel (the HUD packet crashed the GameTest server: `BossNet.sendHud` now skips players
  whose connection is not connected); FakePlayer cannot ride (TestClimber); the heightmap fly aim (C47); a 5-tick grab rate limit
  the first test ignored.

### C51 (2026-12-18) The boss tech in the real client (`-DencounterScenes=bosstech`, part of `all`)
- **Files:** `client/DevBossTechLab.java` (new), `client/DevShots.java` (one line), shots `encounter_tech_*.png`.
- **What:** on the shipped knight (its own abilities held back with a long `ability_delay`, walk speed 0): the real slam with side shots,
  the glowmask by night and day from the front (hitboxes off), the phase enter clip, then a climb with the player's own keys (jump, use,
  forward, jump held to brace, sneak) and the death clip. 17 RESULT lines.
- **Seen in the shots (looked at each):** the windup raises the sword and its green part box with it over the head, the release brings
  both down past the knight's feet; at night the visor slits and the chest core glow, the rest of the armour is dark; the phase enter pose
  with the court message; hanging on the back, camera behind the player (no clipping while holding); hop to the higher back grip; the
  shake (arms out, smoke) with "Hold on! (jump to brace)"; thrown off with "Thrown off!"; the knight lying in its death pose with its
  parts on the ground while the body box stays.
- **Bad, fixed after the shots:** (1) the knight spun round: it targeted its own climber and kept turning to face it; now it takes
  another player or stands looking ahead, and cannot melee its climber. (2) Climbers did not turn with the boss, so a turning boss
  swung the third-person camera into its body (one shot inside the chest); now they turn with it like boat passengers. (3) The grip bar
  overlapped "Press Left Shift to Dismount" and "Thrown off!"; it now sits under the crosshair. (4) The lab's first day shot was still
  night (the client's sky follows the server's once-a-second time packet); now taken 25 ticks later.
- **Still seen, accepted:** vanilla's third-person camera ignores entities, so it can still pass through a huge boss when the player
  stands right against it (any big mob does this); "Press Left Shift to Dismount" is vanilla's riding hint, shown on grabbing (it is
  the right advice: sneak lets go).

### C52 (2026-12-18) Two players: one climbs while the other fights (`tools/mp_pair.py`)
- **Files:** `client/DevMpPair.java`, `tools/mp_pair.py` (EXPECTED 13 -> 18).
- **What:** after the party and boss steps, a knight; Dev2 (the guest) climbs it with its own keys (jump, use twice on the way up), Dev
  hits it from the ground. Checked: Dev2 on a grip on the host's server; the host's client draws Dev2 at the grip (0.00 from the hang
  spot); Dev's hit lands while Dev2 holds on and the boss targets Dev, not its climber; Dev2's own client shows the grip bar draining;
  sneak on Dev2's client lets go. 18/18 PASS.
- **Found:** grips have no world position until the boss's first tick (the rig asked too early); the host's attack missed once because
  the idle sway moved the aimed part (re-aim right before the hit).

### C53 (2026-12-18) Docs and version for the boss tech
- **Files:** `docs/VERSION_0.4.md` (D40 to D49), `docs/BOSS_JSON.md`, `docs/AI_BOSS_PROMPT.md`, `CHANGELOG.md` (0.4.0), `gradle.properties` (0.4.0).
### C54 (2026-12-18) Independent review of the boss tech and the fixes
- **How:** a separate agent read only the diff (from `2b72efc`) and the sources it pointed to, looking for correctness bugs.
- **Fixed (all nine findings were real or plausible):**
  1. A lone climber logging out: vanilla saves the player with its vehicle and REMOVES the vehicle, so the boss vanished (and came back
     with the player on rejoin, riding without a grip). Climbers now let go on `PlayerLoggedOutEvent`, before the save; any rider without
     a grip (or dead) is put off in the boss tick; climber protection (`climb_only`, no melee on the climber) needs a real grip.
  2. A flying boss that died hovered through its death clip (dying mobs skip the AI step): gravity comes back in `die()`.
  3. A clip the server rig lacks (e.g. no `hit`) still started a server action, so parts and grips sat at the rest pose while clients
     kept walking: such a clip is now skipped on the server as on clients.
  4. Parts lost HP and could break in the phase enter window: the window is checked first.
  5. Parts could be broken on the corpse during the (now longer) death clip: no part damage once dying.
  6. `Pose` was sent to every tracker, which throws for a player without the channel (a mock or fake player): sent only to players
     with the channel, as the music and party packets do.
  7. A dead climber kept its grip until respawn: put off in the boss tick.
  8. A boss saved while flying kept NoGravity if its file changed to walk: cleared.
  9. The payload held the live owners array (singleplayer shares it across threads): a copy is sent.
- **Also fixed:** the lab knight's own abilities: a phase change restarts abilities after 20 to 32 ticks whatever `ability_delay` says,
  so in the full run the knight chose shake_off itself and threw the lab's climber (4 lab FAILs). Its own ability is now a heal of 0.
- **Verified:** 3 new GameTests (`partsDoNotBreakInThePhaseWindowNorOnTheCorpse`, `aDyingFlyerFalls`, `aRiderWithoutAGripIsPutOff`).
  The logout path itself has no automated test (needs a real disconnect).
### C55 (2026-12-18) Boss tech: final verification
- `./gradlew cleanTest test runGameTestServer`: 130 JUnit (was 108 before the boss tech), 53 GameTests (was 41), all pass.
- `-DencounterScenes=all`: abilities 13/13, aim 3/3, models 1/1, alignment 2/2, party 15/15, boss tech 17/17 PASS, no errors in the log.
- `python tools/mp_pair.py`: 18/18 PASS (the 13 older checks plus 5 for climbing), no exceptions in either log.
- **Not verified:** a dedicated server with real clients (the GameTest server is dedicated and loads all boss code without client
  classes); a flying boss in the real client (no flying model yet); the logout path (C54 fix 1) with a real disconnect; Molang clips
  on the server (read as 0); 3+ climbers; lag.

### C56 (2026-12-18) Hitbox parts moved out of BossEntity; knight grip reach
- **Files:** new `boss/BossParts.java` (part entities, layout, posing, hits, breaking, repair, save); `boss/BossEntity.java` (548 lines,
  was 637: one-line delegates, `doHurt` package-private); `data/encounter/encounter/boss/test_knight.json` (`climb.reach` 2.0 -> 2.5);
  `client/DevBossTechLab.java` (the player is placed under the grip 3 ticks before the jump, not 10).
- **Why:** the ~600-line rule (open item 9). Reach: in one full run the knight turned toward the player standing behind it before the
  jump, the grip ended 2.37 from the hands and the grab missed (5 lab FAILs). With 2.0 a standing jump under the knight's lowest back
  grip only reaches it if the knight stands still; 2.5 leaves room. The save format is unchanged (same `Broken` and `PartHp` keys).
- **Verified:** 130 JUnit, 53 GameTests; `-DencounterScenes=all` 51/51 (grips at 1.89 and 1.98 from the hands when use was pressed);
  `mp_pair.py` 18/18.

## 2026-12-19 (0.9, PvP matches, C250 on; decisions D150 to D162 in `docs/VERSION_0.9.md`; branch `v0.9-pvp`)

### C250 (2026-12-19) 0.9 design: PvP matches (D150 to D162)
- **Files:** new `docs/VERSION_0.9.md`.
- **What:** the design for PvP matches. Arenas and modes as data (D150, D151), with a field dome when no arena is built. Three
  types: duel, team (parties as teams), boss_assisted (D152). Elimination instead of death (D153). Snapshot and restore, so nothing
  is lost (D154). `/pvp` commands (D155). Match flow and rules (D156). The boss boon (D157). Rewards and stats (D158). Fight
  moments: last stand, overtime with a closing dome, first blood (D159). HUD (D160). Shipped modes (D161). Limits (D162).
- **Why:** the coordinator's 0.9 brief (Ashraf's ask: "making pvp fights new and different, epic fights and better fight intent").
  Where the design differs from the coordinator's steer, the reasons are in the decisions:
  - a field dome instead of arena-only, so PvP works on any server with no building;
  - "no item loss" by never dying, plus a snapshot, instead of keep-inventory rules.
- **Verified:** design only; sent to the coordinator.
- **Open:** none for the design.

### C251 (2026-12-19) The PvP core: matches, arenas, modes, commands, HUD
- **Files:**
  - new `pvp/`:
    - pure, JUnit-tested: `Bounds`, `MatchState`;
    - codecs: `ModeDef`, `ArenaDef`;
    - runtime: `Snapshot`, `Match`, `Matches`;
    - entry and support: `Pvp` (registration, attachments, registries, `problems()`), `PvpRewards`, `PvpNet` (the HUD payload,
      clamped both ways), `PvpCommands`.
  - new `client/PvpHud.java`;
  - mode files in `data/encounter/encounter/pvp/mode/`: `duel`, `duel_kit`, `team`, `team_deathmatch`, `boss_brawl`;
  - tests: `src/test/.../pvp/BoundsTest` (5), `MatchStateTest` (9); `gametest/PvpGameTests` (4).
  - Changed:
    - `Encounter.java`: one register line. The garbled 0.8 comment on the Quests and Npcs lines is fixed.
    - `npc/JsonRegistry`: constructor public, so `pvp` reuses it.
    - `command/EncounterCommands`: `/encounter errors` includes PvP problems.
    - `core/EncounterConfig`: `pvp.shortCommand`, default true.
    - `party/Parties.onDamage`: no say when either player is in a match; the mode's friendly fire decides.
    - `boss/BossEntity`: `matchBoss()`. A match boss has no participants (no points, party XP or quest credit) and drops no
      loot or XP.
    - `client/EncounterClient`: the HUD setup and layer.
- **What:**
  - **Lethal hit:** in `LivingDamageEvent.Pre`, a hit that would kill a match player is set to 0 and becomes an elimination
    (spectator until respawn or the end). There is no death, no totem and no drops. `LivingDeathEvent` is a fallback cancel.
  - **Snapshot and restore:** the snapshot is stored on the player (an attachment), so a logout or a crash is restored at the
    next login.
  - **Sealed matches:**
    - match players are clamped inside the bounds; others are pushed out;
    - nobody outside can deal or take damage across the edge;
    - pets count as their owner;
    - containers, item drops and block breaking are blocked.
  - **Match flow:**
    - countdown with a freeze;
    - fight, then overtime when level (the dome closes to half);
    - ends by last standing or score;
    - after time: score, then players standing, then lives; damage dealt only after overtime.
  - **Rewards:** the mode's faction points and per-type stats. A match boss fights everyone; its boon goes to the last hit or the
    most damage.
  - **Commands:** challenge, accept, decline with clickable buttons; queue by mode and size; leave, list, stats; ops start and stop.
  - **Bounds in particles:** a ground ring and a half-height ring for a dome; a box's floor edges. They turn red in overtime.
  - **Kits:** armour and a shield are worn.
- **Why:** D150 to D162.
- **Verified:**
  - JUnit: the 14 new tests pass (see C253 for the full suite).
  - GameTests:
    - shipped modes load and bad files are refused;
    - a kit duel saves everyone and gives everything back (inventory, faction points, stats);
    - matches are sealed, and the last player makes a stand;
    - the boss gives its boon to the last hit and drops nothing.
- **Open:** see Open work 14.

### C252 (2026-12-19) The two-player rig fights a duel and a team match; the herald test loads its own chunks
- **Files:**
  - new `client/DevMpPvp.java`;
  - `client/DevMpPair.java` (the step, and four guest messages);
  - `tools/mp_pair.py` (EXPECTED 33 to 41);
  - `gametest/DialogueGameTests.theThroneHallPlacesTheHeraldOnce`.
- **What:**
  - **The PvP rig step:** Dev challenges Dev2 with `/pvp challenge Dev2 encounter:duel_kit`, and Dev2 accepts with its own
    `/pvp accept`. After the countdown, Dev knocks Dev2 out with real sword attacks from its own client. Then Dev leaves the
    party, and a team match (score 2, unlimited lives, respawn 2 s) runs Dev against "Dev2's party". The checks run on the server
    and on each client.
  - **The herald test:** the thrones it places reach past the test's own chunks. The test now forces those chunks itself and
    releases only the ones it forced (as C208 did for the King test).
- **Why:**
  - The rig is the coordinator's ask: real damage between real players.
  - The herald test failed 2 of 4 runs on this branch ("placing again keeps the one herald: 0"). The entity lookup is empty in
    chunks that are not entity-ticking, and with 4 more PvP tests the layout moved the hall onto unloaded chunks.
- **Verified:**
  - **Rig:** 41/41 ALL PASS, run 2. Run 1 was 40/41: the score was read only while the match ran, so the winning point was
    missed. Fixed in the rig.
  - **Duel:** Dev2's death count stayed the same and Dev2 never saw a death screen. Both got their own items and game mode back;
    Dev got +10 Light and Shadow (130 to 140) and 1 duel win.
  - **Team match:** Dev2 was seen as a spectator and respawned; the second knock-out won at 2; both were restored.
  - **HUD on the guest's own client:** countdown, fight, the other side's score, gone after the match.
  - **Shots:** `encounter_mp_host_pvp_fight.png` and `encounter_mp_guest_pvp_hud.png` (scratchpad `mp_pvp2`).
  - **GameTests:** 107/107 in 2 runs after the herald fix.
- **Open:** Open work 14.

### C253 (2026-12-19) PvP docs, schemas, changelog; version kept at 0.8.0
- **Files:**
  - new `docs/PVP_JSON.md`, `docs/pvp_mode.schema.json`, `docs/pvp_arena.schema.json`;
  - `CHANGELOG.md` (0.9.0, in progress);
  - this file.
- **What:** the map maker's guide (commands, mode and arena keys, an example of each, shipped modes) and JSON schemas; the
  changelog in player words.
- **Why:** CLAUDE.md asks for data docs and a player changelog.
- **Decision:** `mod_version` stays 0.8.0 until 0.9 is finished and landed by the coordinator (0.9 is a core, not a release).
- **Verified:** both schemas parse as JSON. Full run after all of the above: see the commit message (JUnit count and GameTests).
- **Open:** Open work 14.

### C254 (2026-12-19) The coordinator's safety rules: no blocks, crash safety, logout is elimination (D163)
- **Files:**
  - `pvp/Matches.java`:
    - `resetAtStartup()` on `ServerAboutToStartEvent`;
    - `onLogin` is public and returns whether it restored;
    - `forgetForTest`.
  - `pvp/PvpCommands.java`: `clearForTest` is now `clear()`, also used at startup.
  - `gametest/PvpGameTests.java`: a new test.
  - `docs/VERSION_0.9.md`: D163.
- **What:**
  - Match state, challenges and the queue are cleared when a server starts, so a crash leaves nothing behind.
  - Rules 1 (no blocks) and 3 (a logout is an elimination, restored at login) were already true; D163 writes them down.
  - The new GameTest `logoutsAndCrashesRestoreAtLoginExactlyOnce` checks all three.
- **Why:** the coordinator's review of the design.
- **Verified:** GameTests 108/108, twice.
- **Open:** a real crash with real clients is not tested; the GameTest simulates it by dropping the match and saving and loading the
  player.

### C255 (2026-12-19) Top-of-screen panels never overlap: boss bars, quest tracker, fight HUD
- **Files:**
  - new `client/HudLayout.java`;
  - `client/QuestTracker.java`;
  - `client/PvpHud.java`;
  - `client/EncounterClient.java` (one setup line).
- **What:**
  - **Boss bars:** `HudLayout` measures them each frame from NeoForge's boss bar event: the bar, its name, and every bar shown.
  - **Quest tracker:** moves down below the boss bars when it would overlap them.
  - **Fight panel:** moves down below the boss bars and the tracker.
  - The last frame's boxes are kept for the rig.
- **Why:** the coordinator's item 3. At GUI scale 4 on the smallest window it allows (320x240 GUI units), the fixed spots
  overlapped:
  - the fight panel at the top left, under the boss bar's left end;
  - the tracker at the top right, against the bar.
- **Verified:** two-player rig at GUI scale 4, with the window set to 1280x960 (320x240 GUI units):
  - the boss bar, the tracker and the fight panel all show and none overlaps (boss bar x 69 to 251, y 2 to 18; tracker below it
    on the right; panel moved to y 20);
  - shot `encounter_mp_host_pvp_brawl_scale4.png` (scratchpad `mp_pvp5`).
- **Open:** a second mod's top-left HUD (minimaps) is not measured.

### C256 (2026-12-19) The rig fights a boss brawl and a queued box duel; a stop counts for nothing; box edges visible
- **Files:**
  - `client/DevMpPvp.java` (`brawl`, `queueInABox`, `strikeBoss`, guest queue check);
  - `client/DevMpPair.java`:
    - the guest runs any `[rig] pvp cmd` command;
    - mob spawning off when the world is created, and slimes removed at LAN open;
  - `tools/mp_pair.py` (EXPECTED 41 to 49);
  - `pvp/Match.java`: `stopped`, and the box edge lines;
  - `docs/PVP_JSON.md`.
- **What:**
  - **Boss brawl:** Dev against Dev2's party, with the Ash Warg in the middle.
    - The warg is held still (no AI) and worn down to 4 health at the first strike; Dev's real sword hits land the last hit.
    - Dev's team gets the Strength boon and Dev2's does not; nothing drops (no items, no XP orbs).
    - An operator stop gives both their own things back.
  - **Queued box duel:** a box arena that hosts only the rig's duel. Both players run a real `/pvp queue`, and the queue puts them
    in the box. Dev, teleported out, is put back inside. Dev wins with real hits, and both are restored.
  - **A stop counts for nothing:** an operator stop or a server shutdown gives no rewards and no stats, and says "The match was
    stopped: nobody wins, and it counts for nothing." Before, it was recorded as a draw, which went against D155 and the guide.
  - **Box edges:** drawn as two lines round the walls, 1.4 and 2.9 blocks above the box's lowest layer. The old floor line was
    inside the ground when the box's lowest layer was one block down.
  - **Rig world:** mob spawning was turned off only at LAN open, about 10 s after world creation. A slime from those seconds
    killed Dev at the start of one run, and 34 checks failed with it. It is now off from the start, and leftover slimes are
    removed.
- **Why:** the coordinator's items 1 and 2.
- **Verified:** two-player rig:
  - 49/49 ALL PASS in three runs (`mp_pvp5`, `mp_pvp6`, and `mp_pvp8`, the last with mod_version 0.9.0).
  - Run `mp_pvp4` was 48/49: the warg died to something other than Dev at 4 health, so there was no last hitter and no boon.
    Fixed by holding the warg still and wearing it down only at the strike.
  - Run `mp_pvp7` was the slime.
  - Shot `encounter_mp_host_pvp_box.png` shows the box's edge line.
- **Open:** the warg's own fighting in a brawl, with two real players and no help from the rig, is not tested (the GameTest
  covers the boon path).

### C257 (2026-12-19) 0.9.0
- **Files:** `gradle.properties` (`mod_version` 0.8.0 to 0.9.0); `CHANGELOG.md` (0.9.0, no longer "in progress"); this file.
- **What:** 0.9 is done for this round.
  - Item 4 (a shipped example arena structure) is not done. An arena file uses world coordinates, so a shipped structure needs a
    command that places it and writes the matching arena file at run time. That is more than "cheap". Meanwhile the field dome
    works anywhere, and `docs/PVP_JSON.md` has an example arena.
- **Verified:**
  - 208 JUnit pass; GameTests 108/108;
  - rig 49/49 with mod_version 0.9.0 (`mp_pvp8`).
- **Open:** Open work 14.

## 2026-12-19 (0.8, the quest core, C200 to C249; decisions D110 to D129 in `docs/VERSION_0.8.md`; branch `v0.8-quests`)

### C200 (2026-12-19) 0.8 design: the quest core
- **What:** `docs/VERSION_0.8.md` (D110 to D129):
  - quests as datapack files, made of stages in order with objectives in any order;
  - six objective types: kill, boss, collect, deliver, reach (a place or near a living boss), flag;
  - prerequisites (quests, faction points, party level, flags) and rewards (items, XP, party XP, faction points, loot table,
    commands);
  - personal or party quests, with party progress stored on the party;
  - repeatable quests with cooldowns, QuestEvents, commands and flags;
  - a quest board block with board ids, and a quest log screen on J;
  - the Hollow King chain as the worked example.
- **Why:** the coordinator's 0.8 brief (Ashraf's "custom quest systems with layers of integration, quest boards and an easy GUI").
  Read for it: MINDMAP, research/CUSTOMNPC (scripts-only and no board there), PARTIES_AND_ALIGNMENT.
- **Not built yet:** everything; the design comes first.

### C201 (2026-12-19) The quest core: files, progress, triggers, rewards, events, commands
- **Files (new, `quest/`):** `QuestDef` (codec and checks), `QuestProgress` and `QuestBook` (pure progress logic), `QuestChecks`
  (cross-file warnings), `QuestRegistry` (reload listener, `encounter/quest`), `PlayerQuests` (player attachment: own book and flags),
  `PartyQuestData` (world SavedData: party books and rewards owed to offline members), `Quests` (the service: accept, abandon,
  progress, stages, completion), `QuestTriggers`, `QuestRewards`, `QuestCommands`, `QuestLines` (what the command, log and board
  show). Also `core/events/QuestEvent`. **Changed:** `Encounter.java` (one line), `command/EncounterCommands` (`/encounter errors`
  lists quest files too).
- **What (D110 to D128):**
  - Quests load from datapacks, all or nothing: a file with any error is skipped, never half read. A file that names a missing
    quest or item loads, and is listed in `/encounter errors` as "loaded, but ...".
  - Stages run in order; the objectives within a stage can be done in any order.
  - Objective types: kill (entity or tag), boss (from `BossFightEvent.Defeated`; each party gets one per defeat), collect (the
    party's online members together), deliver (turned in at a board or by command; partial turn-ins add up), reach (a place, or
    near a living boss), flag.
  - Collect, reach and flag are checked once a second, and also right after anything that could change them.
  - Party quests live on the party. A player without a party cannot accept one; a player who leaves loses access; when the party
    disbands, its book is dropped.
  - Rewards per member: items (dropped if the inventory is full), XP, faction points, a loot roll, commands. Party XP is granted
    once, through `PartyProgress.grant`. Members who are offline are paid at their next login.
  - QuestEvent.Accepted / Progress / StageCompleted / Completed / Abandoned.
  - Commands: `/encounter quest list|log|abandon|give|complete|progress|deliver|reset|board` and `/encounter flag set|clear|list`.
  - A reload never deletes progress; counts above the target count as done.
- **Why:** the 0.8 brief (C200).
- **Verified:** 18 new JUnit tests (`quest/`), 179 in total, all pass. 8 new GameTests (`QuestGameTests`), 96 in total, all pass:
  - a personal quest through two stages, with events and rewards;
  - prerequisites and cooldowns;
  - the Hollow King chain by a two-member party, from the shipped files;
  - an offline member paid at login;
  - leaving a party leaves its quests;
  - the board's server checks;
  - saving, and a missing file keeping progress;
  - payload limits.
- **Open:** a real player with a real kill (the real-client check, C203).

### C202 (2026-12-19) The quest board and the quest log
- **Files (new):**
  - `quest/QuestBlocks`, `QuestBoardBlock`, `QuestBoardBlockEntity`, `QuestPayloads`, `QuestNet`;
  - `client/ClientQuests`, `client/QuestScreen`;
  - assets: blockstate, block and item model (built from vanilla spruce and oak textures with paper notes; no new texture), lang lines;
  - data: loot table, recipe (planks, sticks, a book and quill), axe-mineable tag.
- **Changed:** `client/EncounterClient` (setup and key).
- **What (D120, D121, D123):**
  - The board is a standing notice board that faces its placer. Using it opens one screen with two panes: the quests on the
    left, the chosen one on the right (stage, objectives with ticks, rewards). On a board the buttons are Accept and Turn in; in the
    log the button is Abandon.
  - The log opens on key J (category Encounter; O is the party key) and with `/encounter quest log`.
  - The server checks everything:
    - the board is within 8 blocks;
    - the quest is on that board's list;
    - the prerequisites;
    - a rate limit (10, then 5 a second).
  - Open screens are refreshed whenever the player's or their party's quests change. Only an explicit open opens a screen, so an
    update that crosses a close cannot reopen it.
  - Fake players and vanilla clients get chat lines instead of the screen.
- **Verified:** GameTests (board reach, board list, board id saved; payload limits).
- **Not verified:** the screen in the real client (C203).

### C203 (2026-12-19) `party_range`, the quests lab in the real client, a music guard for fake players
- **Files:**
  - `quest/QuestDef` (`party_range`, `rangeWith`), `quest/Quests` (`inRange`, rewards by range, `progressPerQuest`),
    `quest/QuestTriggers` (collect within range), `core/EncounterConfig` (SERVER `quests.partyRange`);
  - `docs/VERSION_0.8.md` (D127 amended), `docs/QUEST_JSON.md`, `docs/quest.schema.json`;
  - new `client/DevQuestLab` (scene `quests`, also in `all`), new `client/DevMpQuest` (two-player step), `client/DevShots`
    (one line), `client/DevMpPair` (guest trigger and one line), `tools/mp_pair.py` (EXPECTED 24 to 29);
  - `client/QuestScreen` (lab hooks), `client/ClientQuests` (an open clears the old notice);
  - `music/MusicNet` (skips fake players); `CHANGELOG.md` (0.8 notes).
- **What:**
  - (1) `party_range`, the coordinator's review of D127. With no range there is no distance rule; that is the default, for maps. A
    range comes from the quest's `party_range` or from the server config `quests.partyRange`. With one set, only members in the
    same dimension and within range of the member who finishes are rewarded; members away or offline get nothing and are not
    owed it. Carried items also count only within range. This stops AFK farming on servers.
  - (2) The real-client lab. A real player in a party runs the whole chain from the shipped files:
    - J opens and closes the log;
    - using the board opens it, through the client's own block-use path;
    - Accept is clicked on the screen;
    - the real King, calm, is placed 20 blocks off, and the court moves to stage 2;
    - 4 real wither skeletons are killed by the player's attack;
    - the audience is accepted at the board, and the King is killed by the player;
    - his own per-player loot gives a Crown Shard;
    - the shard is accepted and turned in, and the golden apple arrives;
    - the log shows a party quest, at GUI scale 3 and 2, and Abandon is clicked as leader;
    - the layout is checked at each step.
  - (3) `MusicNet.send` threw for fake players, which have no channel. A GameTest that posts a King defeat with fake participants
    failed whenever MusicGameTests was not holding `FightMusic.out` at that moment. It now skips them, as `QuestNet` does.
- **Verified:**
  - JUnit 180 and GameTests 97/97 pass (new: `aPartyRangeKeepsAwayMembersFromTheRewards`).
  - Real client, scene `quests`: 19/19 PASS on the first run (reported as 22/22 at first: a miscount, corrected in C204). Shots `encounter_quest_*.png`: the board with Turn in, and the log
    with a party quest at stage 1 of 2.
- **Open:** the two-player step (`DevMpQuest`) has not run yet (it ran in C204).

### C204 (2026-12-19) The merge of main, two real players on a party quest, the board's own note texture
- **Files:**
  - merge commit (main 305caa9: the Gravewarden and the biped kit);
  - new `assets/encounter/textures/block/quest_note.png` (16 x 16 parchment with ink lines and a red seal, made with a few lines
    of Python, with no outside art); `models/block/quest_board.json` uses it;
  - `docs/quests/*.png` (the board in the world, the board screen, the log, Dev2's own log).
- **What:**
  - Main merged into `v0.8-quests`. The only conflict was the CHANGE.md state block; both lines were kept.
  - The board's notes used the vanilla paper item texture. It is transparent, and the block renders solid, so the notes showed
    black squares (seen in the first board shot). They now use an opaque note texture of our own.
  - Dev2's own log (in the two-player shot) showed Abandon on a party quest it does not lead; the server refuses that. Each line
    now carries `canAbandon` (`QuestLines`, `QuestPayloads`, `QuestScreen`), so only the leader sees the button. The chain
    GameTest checks it both ways; the `quests` lab is still 19/19 with it.
- **Verified (on the merge):**
  - 183 JUnit tests pass.
  - GameTests 99/99 twice. One run failed the King's `theTeleportLandsOnItsMark` (known flaky; the King session is fixing it).
  - Real client, scene `quests`: 19/19 twice; the board block shot shows the notes.
  - Two-player rig: 29/29 ALL PASS. New in this run:
    - Dev accepts the Hollow Court for the party at a real board;
    - Dev2 presses J on its own client, and its log lists the party's court;
    - the King in sight moves the court to stage 2;
    - kills by both players complete it;
    - both get +30 Light and Shadow.
- **Open:** see Open work 13.

### C206 (2026-12-19) Quest givers and dialogue (D132 to D137, D139)
- **Files:**
  - new `npc/`: `Npcs` (the `encounter:quest_giver` entity, the dialogue and NPC data folders, `problems()`), `QuestGiverEntity`,
    `NpcDef`, `JsonRegistry`, `NpcCommands`;
  - new `dialogue/`: `DialogueDef` (codecs, limits), `DialogueLogic` (conditions, redirects, visible choices; no Minecraft classes),
    `DialogueServer` (open talks, actions, the talk objective, walking away), `DialoguePayloads`;
  - new `client/`: `DialogueScreen`, `ClientDialogue`, `QuestGiverRenderer`, `DevHeraldLab`; `client/EncounterClient` and
    `client/DevShots` (one line each);
  - `quest/QuestDef` (`talk` objective: `npc`, `node`), `quest/Quests` (`states`, `setFlag`), `quest/QuestTriggers`
    (`handIn`), `quest/PlayerQuests` (`hasFlag`);
  - `Encounter.java` (one line), `command/EncounterCommands` (`/encounter errors` lists dialogue and NPC problems);
  - `docs/DIALOGUE_JSON.md`, `docs/dialogue.schema.json`, `docs/quest.schema.json` (`talk`), `docs/QUEST_JSON.md`, lang;
  - tests: `src/test/.../dialogue/DialogueTest`, `QuestDefTest` (+1), new `gametest/DialogueGameTests`.
- **What:**
  - A quest giver stands where it is placed and looks at players. It cannot be hurt or pushed (only creative players and `/kill`
    remove it) and never despawns.
  - It looks like a player (wide or slim arms, any skin), a villager, or a ghost (see-through and lit by itself).
  - It is placed from a preset with `/encounter npc spawn`, and changed with `/encounter npc set` and `/encounter npc refresh`.
  - Dialogue trees are written in JSON: pages, choices, redirects, and conditions (flags, quest states, faction, party level, party).
    Actions are accept, turn_in, set_flag, clear_flag and command. A failed action keeps the player on the node with the reason.
  - The server runs the talk, and the client only answers "choice N". The server checks reach, that the choice is shown, the node
    and the NPC. Walking away ends the talk.
  - New `talk` objective.
- **Fixed on the way:** a `flag` objective or `requires.flags` written without a namespace never matched. Flags are stored
  cleaned (`minecraft:` added); now both are compared cleaned.
- **Found on the way:**
  - A command's `{player}` name does not find fake players, because they are not in the player list. The GameTest uses `@s`, and
    the docs give both.
  - The first ghost look (plain translucent, dark skin) barely showed through. Ghosts now use the translucent emissive render
    type, 55 % alpha with a pale tint, and the herald's robe is lighter.
- **Verified:**
  - JUnit: 193, all pass. New tests: the shipped herald and preset load, the herald follows the chain, conditions, hidden choices
    keep their indexes, redirect loops stop, every author mistake is refused with a reason, the schema matches the code, and a
    talk objective needs an npc.
  - GameTests 102/102. New:
    - `theHeraldGivesTheHollowKingChainToAParty`;
    - `choicesAreCheckedOnTheServer`: a hidden choice, a failed turn-in, a flag, a node's speaker, the talk objective, a stale
      node, the wrong NPC, a command, goto end, invulnerability, saving, payload limits, walking away.

### C207 (2026-12-19) The Hollow Herald gives the Hollow King chain (D138), checked in the real client
- **Files:** `data/encounter/encounter/npc/hollow_herald.json`, `dialogue/hollow_king/herald.json`, `quest/hollow_king/shard.json`
  (text: the herald or a board), `assets/encounter/textures/entity/npc/hollow_herald.png` (our own skin, made with PIL),
  `docs/quests/herald_npc.png`, `docs/quests/herald_dialogue.png`, `CHANGELOG.md`.
- **What:** a ghostly herald for the hall door. His start node redirects by the party's quest states:
  - no party: sent away;
  - nothing begun: a greeting, lore, and the court offer;
  - court active: waiting;
  - audience available: the offer;
  - shard: the offer, waiting, or the hand-over (`turn_in` and the `encounter:hollow_herald_freed` flag);
  - after the chain: a farewell.
  The quest boards still list the chain too.
- **Verified:**
  - Real client, scene `herald` (new): 21/21, run twice. A real player in a party uses the herald through the client's own
    entity-use path, then:
    - reads page 1 and presses Next to page 2 (with the player's name);
    - sees three choices; the layout passes at 427x240 and at GUI scale 2 (640x360);
    - clicks "What must be done?", then "We will do it", and the party has the court; it shows on the tracker;
    - clicks Leave, which closes the talk on the server too;
    - with the court and audience finished by the lab, takes the shard quest, then hands the shard over in dialogue: chain
      done, flag set, golden apple paid;
    - presses Esc, which closes the talk on the server too;
    - talks again and gets the farewell;
    - walks 14 blocks away, which closes the screen and the talk.
  - Real client, `quests`: 22/22 again, after these changes.
  - Shots: `docs/quests/herald_npc.png`, `docs/quests/herald_dialogue.png`.
- **Open:**
  - (done in C208) The arena structure does not place the herald yet.
  - (done in C210) Not run in the two-player rig: a second member talking to the herald while the first does.

### C205 (2026-12-19) 0.8 part 2 design (D130 to D139) and the HUD quest tracker
- **Files:**
  - `docs/VERSION_0.8.md` (part 2: tracker, quest givers, dialogue, the herald);
  - `quest/PlayerQuests` (`tracked`, up to 3), `quest/QuestLines` (`hud`, `tracked` per line), `quest/QuestPayloads` (`Hud`,
    `TRACK`, shared line writer and reader), `quest/QuestNet` (the tracker sent on every change, TRACK), `quest/Quests` (accept
    tracks; accept and abandon refresh), `quest/QuestTriggers` (refresh at login and on party join or leave);
  - `core/EncounterConfig` (CLIENT `encounter-quests-client.toml`: `tracker.enabled`, `tracker.position`, `tracker.scale`);
  - new `client/QuestTracker` (GUI layer above the boss bar layer), `client/ClientQuests`, `client/QuestScreen` (Track /
    Untrack), `client/EncounterClient` (one line), lang;
  - `client/DevQuestLab` (+3 checks), `docs/quests/quest_tracker.png`.
- **What:**
  - Tracked quests appear at a screen edge (top right by default): the title, then the current stage's objectives with counts,
    done ones ticked.
  - A newly accepted quest is tracked at once by every online member. At most 3 are tracked; the oldest drops off.
  - The log has Track and Untrack. The list is saved on the player.
  - The server sends the tracker's lines only when they change and at login; nothing is sent per tick.
  - The tracker hides while a screen is open, with F1 and with F3.
- **Found on the way:**
  - The music already registers a CLIENT config named `encounter-client.toml`; a second one crashed mod loading. The tracker
    file has its own name.
  - When the mod fails to load, `runGameTestServer` still ends "BUILD SUCCESSFUL". Always read the "required tests" line.
- **Verified:**
  - JUnit 184 and GameTests 100/100. New: `acceptedQuestsAreTrackedAndTheTrackerShowsTheirObjectives` (track on accept, 3 at
    most, newest first, counts, Track/Untrack actions, untrackable unknown quest, a finished quest leaves, Hud limit).
  - Real client, `quests`: 22/22. Three new checks:
    - the accepted quest is on the tracker;
    - it follows the stage ("Slay court knights 0/4");
    - Untrack in the log clears it.
  - Shot: `docs/quests/quest_tracker.png`.

### C208 (2026-12-19) Merge of main df45117; the throne hall places the Hollow Herald (D140)
- **Files:** merge commit 6dc6473 (main df45117 into `v0.8-quests`, no conflicts); `tools/structures/throne_hall.py`,
  `data/encounter/structure/throne_hall.nbt`; `arena/ArenaMarker` (`encounter:npc <preset>`), `arena/Arenas` (NPC markers,
  `Placed.npcs` and `unknownNpcs`), `command/EncounterCommands` (`/encounter arena` reports NPCs); `ArenaMarkerTest`
  (`readsAnNpcMarker`); `gametest/DialogueGameTests` (`theThroneHallPlacesTheHeraldOnce`); `gametest/KingArenaGameTests`;
  `docs/VERSION_0.8.md` (D138, D139, new D140), `docs/DIALOGUE_JSON.md`, `docs/QUEST_JSON.md`.
- **What:**
  - A DATA structure block with `encounter:npc <preset>` places that NPC, facing the structure's south turned by the placement.
    An NPC with the same preset within 2 blocks is kept, so placing the hall again does not add a second herald.
  - The throne hall has the herald's marker at the door, cell (18, 1, 37). It is set after all random draws, so the rest of
    the hall is unchanged: only that cell differs in the .nbt, and the old script still rebuilds the old file byte for byte.
- **Found on the way (a test bug on main too):** after the merge, `flyingBossHoversAndLandsInItsLandPhase` failed every time.
  main alone passed 90/90; the bare merge failed. The cause was `KingArenaGameTests`, which un-forced every chunk under the
  hall when done, including chunks the GameTest framework had forced for neighbouring tests. With the new tests the layout
  shifted, a neighbour's boss stopped ticking (debug: `ticking false, tickCount 73`). `forceLoad` now forces only chunks not
  already forced and `unforce` releases only those. main has the same latent bug; it shows when the test layout shifts.
- **Verified:** `cleanTest test runGameTestServer` "All 103 required tests passed" three times, 194 JUnit, 0 failures. The new
  GameTest places the hall twice (one herald, the same entity, at corner + (18, 1, 37), yaw 0) and once turned 90 degrees
  (yaw 90).

### C209 (2026-12-19) Boss parts take their ids in one block (a real-client bug the herald exposed)
- **Files:** `boss/BossEntity` (constructor, one line).
- **What:** the boss reserves its id and its parts' ids in one atomic step (`ENTITY_COUNTER.getAndAdd(MAX_PARTS + 1)`), as
  vanilla's Ender Dragon does. Before, the boss took an id and its 12 parts took theirs one by one.
- **Why:** in singleplayer the client and the server share the entity id counter. Lab `king` on this branch failed 3 checks
  (a real hit on the crown, the pauldron, the heart) in 4 of 4 runs; main passed 3 of 3. Logging showed the server made the
  King as 133, the client made its copy of the newly placed herald as 134 at that moment, and the server's parts became
  135 to 146 while the client put them at 134 to 145. Every real hit then landed on the next part (crown on head, pauldron on
  hips, heart on torso). Any entity the client makes at that instant could do this; the herald made it happen every time.
- **Verified:** lab `king` 29/29 in 3 of 4 runs after the fix; the other run missed one aim (the crosshair picked another part
  before attacking, a different, aiming flake; the hit itself counted right). Lab `behemoth` 17/17 twice. GameTests 103/103,
  194 JUnit.
- **Open:** no automated test; the race needs a second thread inside the boss constructor. The King lab covers it.

### C210 (2026-12-19) 0.8.0: the herald in the two-player rig, version and changelog
- **Files:** new `client/DevMpHerald`, `client/DevMpPair` (a guest trigger and one step), `tools/mp_pair.py` (33 expected),
  `gradle.properties` (`mod_version=0.8.0`), `CHANGELOG.md` ("0.8.0: Quests", in player words, and the C209 fix),
  `docs/quests/herald_guest_two_players.png` (Dev2 is shown the waiting node).
- **What:** the rig's new step: Dev and Dev2 in one party stand by the herald. Dev talks, reads, picks "We are ready", and the
  audience is active for the party. Dev2 then talks to him and is shown the waiting node, because the party's state is shared.
- **Verified:**
  - Two-player rig: 33/33 PASS (the first run failed 4 checks: the herald stood beyond use reach; Dev2 now stands beside Dev
    and the herald 2.5 blocks ahead).
  - Real client under the lock, after C208 and C209: `quests` 22/22, `herald` 21/21, `king` 29/29 (3 of 4 runs, see C209),
    `behemoth` 17/17.
  - `cleanTest test runGameTestServer`: All 103 required tests passed; 194 JUnit, 0 failures.


## 2026-12-19 (0.7, Vaelith the Storm Wyrm: the flyer flagship, C150 to C199; decisions D90 to D99 in `docs/VERSION_0.7.md`)

### C150 (2026-12-19) Pipeline for flyers: scale keys, `motion_kit`, contact sheets, flyer gates
- **Files:** `tools/blender/encounter_kit.py` (`fk` takes an optional `scl`, `anim_json` writes a `scale` channel when it is not 1,
  `sample_pose` reads it), new `tools/blender/motion_kit.py`, new `tools/blender/clip_sheet.py` + `label_sheet.py`,
  `tools/blender/rig_contract.py` (`FLYER` now in use), `tools/blender/gates.py`.
- **What:** (1) GeckoLib scale keys, so wing membranes fold by scaling their bone (D91). The biped template rebuilds byte for byte.
  (2) `motion_kit`: 9-value poses (rotation, position, scale delta), Catmull-Rom key tracks with eases, layers, envelopes, tremble;
  `Springs` (damped spring chains at 240 Hz for overlap: neck > head > jaw, the tail, wing hand and fingers, dangling legs in the air)
  with loop drift correction and a carried state from windup to release (no double step at the joint: found by the windup/release
  gate); `Act` + `bake` with foot lock, or a ground weight that blends between feet on the ground and a fixed air height (take-off,
  landing, air clips share one height, so switching between them never pops). (3) `clip_sheet.py`: renders rows of clip frames in
  Blender from any of 7 views, framed on each row's motion, with labels. (4) `FLYER` contract: wing as upper arm > forearm > hand,
  four fingers each with a membrane bone, inner membranes on the arm and forearm, neck and tail chains, legs with feet, `core`;
  max 80 bones and 700 cubes; `parent_any` (the head may hang on neck, neck_2 or neck_3); gates check the hover loop beats both wings
  together (>= 20 degrees, mirrored correlation > 0.8) and that `hover` and `fly` loop.
- **Verified:** biped template byte-identical; Vaelith passes every gate (C152).

### C151 (2026-12-19) The winged template (`tools/blender/winged_template.py`)
- **What:** `build_wyvern(model, roles, hooks)`: the whole flyer rig and a plain body from `DIMS` (pelvis, chest, three neck tubes,
  head with snout and jaw, six tail tubes, digitigrade legs with feet and claws, wings with a thumb, four fingers in three segments and
  a claw, membranes as 1-unit strips fanning between fingers and a scalloped trailing edge to the flank). Tubes are a core plus
  45-degree turned cubes, belly plates and a ridge, so a cross-section reads round. `hooks` let a boss add its own detail per bone.
  `wing(spread, lift, sweep, pitch, elbow, wrist, fan, twist)` poses a wing (spread 0 = the folded wing of `FOLD`, found by a direction
  solver: humerus up and back, forearm forward and down, hand back along the flank, membranes folded by scale); `wings()` mirrors it.
- **Why:** D91. A flyer from this is a new `DIMS` and hooks, not a new rig.

### C152 (2026-12-19) Vaelith the model (`tools/blender/storm_wyrm.py`, id `encounter:storm_wyrm`)
- **What:** 47 bones, 512 cubes, texture 512 x 1024 box UV (16 texels per block at scale 1, like vanilla mobs); 4.46 blocks tall,
  24.7 wide wings open, about 15 long. Storm-slate scales painted in staggered overlapping rows, pale storm-grey belly plates, deep
  indigo membranes with jagged lightning veins, ivory horns darkening to black tips: two great swept horns of five chained segments,
  a second pair, cheek frills, brow horns, nose horn and fangs, a crest down the skull, neck frills, spikes along the wing's leading
  edge, an elbow spur, a forked lightning blade on the tail. Glow only where it means something (D93): eyes, the storm core between
  two breast plates (the grounded weak point), the membrane veins (the wings are the second weak point).
- **Verified:** all gates pass (`tools/blender/out/storm_wyrm/storm_wyrm_gates.md`).

### C153 (2026-12-19) Vaelith's clips (34; `tools/blender/storm_wyrm_clips.py`)
- **What:** loops `idle` (4 s: breathing chest and core, neck S-curve sway and head turns, tail wave, a wing twitch, jaw part),
  `walk` (1.4 s, the weight lands twice a cycle, swing leg folds), `hover` (1.2 s: fast open downstroke, slow folded upstroke, the
  body rises a beat after the downstroke), `fly` (2.4 s: one deep beat, a glide with a bank, the wings rise for the next beat);
  `takeoff` (2 s: rise, crouch with haunches down and wings raised, spring at 0.65 s, first beats), `land` (1.6 s: flare, back-beat
  brake, legs reach, touch at 0.55 s, squash, absorb, fold the wings, stand); `hit`, `hit_air`, `death` (stagger, buckle, falls on
  its side), `death_air` (struck, tumbles, crashes at 1.4 s), `phase_enter(_air)`, `phase_enter_storm(_air)` (core flare); pairs
  `breath` (inhale: neck draws back, chest and core swell, jaw crackles; release: the head drives at the target and holds the stream),
  `dive` (rear, wings high; tuck, 0.4 s of travel, flare out, beats), `crash` (dive into the ground at 0.4 s, compress, rise, roar),
  `gust` and `gust_air`, `tail` (looks over its shoulder, coils, the hips snap round, the tip arrives last), `bite`, `shake`, `roar`
  and `roar_air` (the storm call for lightning). Windups last the JSON telegraphs (checked by `StormWyrmDataTest`).
- **Found while judging the sheets:** poses built on a base added the base's angles twice (neck base -88 degrees, wings folded twice);
  now `ON(base, parts...)` replaces whole parts. The standing tail went into the ground; ground poses lift it.

### C154 (2026-12-19) Flight as moves (D94 to D98)
- **Files:** `boss/BossFlight.java` (rewritten), `boss/MovementDef.java` (`takeoff_ticks`, `landing_ticks`, `takeoff_blast`, `perch`),
  `boss/AnimationsDef.java` (`hover`, `fly`, `takeoff`, `land`), `boss/BossAnimator.java` (`playMove`, `airName`, air base loops,
  the client reads a 4th base field), `boss/BossEntity.java` (`syncAirBase`, `beamOrigin`, death clip before the drop),
  `boss/AbilityDef.java` (`when`), `boss/BossFight.java` (`fitsFlight`, nothing starts while busy, hover in place while an air ability
  warns, the dive is not a `land` ability), `boss/BossParts.java` (`@grounded` / `@airborne`, a broken `break_slow` part grounds a flyer),
  `boss/PartDef.java`, `boss/BossDefinition.java`, new `boss/ability/SkyAbilities.java`, `boss/ability/AbilityType.java` (`dive`,
  `gust`, `tail_strike`, `lightning`; beams start at the `head` part), `boss/ability/AbilityContext.java` (`spots`), `docs/boss.schema.json`.
- **What:** take-off: crouch on the ground for a third of `takeoff_ticks`, launch with an upward push and a wing blast; landing: glide to
  touch the ground at a third of `landing_ticks` (the clip's impact frame), absorb on the ground; `perch`: on the ground until the fight.
  In the air the base loops are `hover` / `fly` (above 2.5 blocks/s) and every action clip X plays as `X_air` when the rig has it.
  `when`: air / ground / any. `dive`: hover and draw the line to the locked spot, fly it in `duration` ticks (default 8) hurting what it
  passes, pull up; with `land` crash there (radius, knockback) and stay down `land_ticks`. `gust`: throw everything within radius
  away. `tail_strike`: turn the back on the target, sweep the arc behind. `lightning`: bolts marked under players (+ more around them),
  visual-only bolts and our damage. Old files behave as before (all new fields default to the 0.4 behaviour).

### C155 (2026-12-19) The boss file (`data/encounter/encounter/boss/storm_wyrm.json`)
- **What:** 1600 health, armour 8, body 3.2 x 3.6, flies 7 over and 9 back from its target, perches until the fight; take-off 40 ticks
  with a 7-block blast, landing 32; crashes keep it down 150 ticks (7.5 s: the climbing and core window). 12 parts on bones (head
  1.5x, climb-only crest 2.5x breakable, neck, chest, core 3x `@grounded` (0.2 in the air), body, tail, tail tip, both wings 1.2x open
  from `tempest`, 140 hp, breaking one grounds it, legs); 6 grips up the back, the shoulders and the neck. Phases `skyborne` 100
  (breath = beam at target + 4 sweep steps, dive, crash, gust in the air; bite, tail strike, gust on the ground), `tempest` 65
  (wings open, shake_off, stronger), `storm` 30 (lightning from anywhere, longer sweeps, faster). Per-player loot, 900 XP.

### C156 (2026-12-19) Tests after C150 to C155
- `./gradlew cleanTest test`: 155 JUnit, all pass (+8 `StormWyrmDataTest`: phases, take-off and landing last their clips, every clip
  the fight asks for exists in its air version and its windup lasts the telegraph within 20 %, weak points, air and ground attacks in
  every phase, fair telegraphs, `airName`, `when` validation). The schema test caught the new keys and types missing from
  `docs/boss.schema.json` (added).
- `./gradlew runGameTestServer`: 69 GameTests, all pass (+8 `SkyGameTests`: take-off crouch then launch and blast, landing touches at
  the impact frame, perch until engaged, crash dive flies the line and opens the core (0.2x in the air, 3x on the ground), `when`
  filtering, Vaelith's air clips on the server, gust and tail strike, lightning).

### C157 (2026-12-19) In-game clip review of Vaelith, the fixes, take 2 (`docs/models/storm_wyrm/ANIMATION_REVIEW.md`)
- **What:** every clip played twice in the real client (title cards, three-quarter side view, attacks again at 0.25x):
  `docs/models/storm_wyrm/storm_wyrm_clips_ingame.mp4` and `storm_wyrm_clips_contact_sheet.jpg`. Take 1 showed wings swinging
  through the body and the ground as they folded, ground downbeats into the ground, a mirrored death wing 7 blocks into the ground,
  the head and tail in the ground, an early crash ground blend, a limp hover downstroke. All fixed, re-recorded (take 2), and compared
  in `review_before_after.jpg`. Still weak and written down: the walk (short stride), a quiet idle, hit_air's flinch.
- **Pipeline (`motion_kit.py`, `winged_template.py`):** pseudo-bones (names starting `~`) carry wing parameters through blending and
  are resolved after it (`RESOLVERS`, `FILLERS` for poses without them, dropped by `to_kit`); `FLOORS` run on every standing frame
  (ground weight 0.5 or more): `wing_floor` lifts a humerus that would go below the ground, `body_floor` lifts the neck and tail
  chains; `Act(start=...)` starts an act from another spring state (take-off from the ground, landing from the air). The wing fold
  slerps the humerus (quaternion, plus a 30-degree lift over the back) and blends the forearm and hand linearly, keeping the Euler
  branch continuous.
- **Clips (`storm_wyrm_clips.py`):** shallower take-off beats, the hover downstroke ends at -34, lying wings for both deaths, the
  crash ground blend later, land and gust retuned. All gates pass; one warning left (a 264-degree rotation in dive_release).
- **Reel tools:** `tools/blender/ingame_reel/storm_wyrm_reel.py` (builds the reel model, datapack and camera),
  `storm_wyrm_process.py` (marker detection with a loop wrap, per-frame crop, title cards, mp4 and contact sheet),
  `reel_wyrm.init.gradle`.

### C158 (2026-12-19) The fight in the real client: lab `wyrm`, two fight fixes, the fight video
- **Lab:** `client/DevWyrmLab.java`, `./gradlew runClient -I tools/shots.init.gradle -DencounterScenes=wyrm` (not part of `all`).
  The shipped boss with her own ability choice off and every move forced on cue, filmed by a tracking camera: perched, the fight
  starts and she takes off, a dive, a landing then the ground gust, grounded, takes off by herself, the crash dive, the player climbs
  her back with the real keys (jump, use, forward), lets go and strikes the open core 3x (3.75 each) and the chest (1.15), she takes
  off, killed in the air, the air death. Take 3: 19/19 RESULT PASS.
- **Fix: an ability with `land` chosen in the air** used to start its warning while landing: its windup clip replaced the land clip,
  the hover hold fought the descent, and it went off before she touched down. Now `BossFight` keeps it (`afterLanding`), lands first,
  then warns and strikes on the ground (+1 GameTest `aLandAbilityLandsFirstThenWarnsOnTheGround`).
- **Fix: the take-off overshot** to 18 to 21 blocks up (fly height 7): it chased a point 3 blocks above itself every tick and the
  0.85 launch kick coasted. `BossFlight` now caps the climb at launch height + `fly_height` and brakes upward speed past it (6.9).
- **The fight video:** `docs/models/storm_wyrm/storm_wyrm_fight.mp4` (49 s with the title card, captions, the grounded wait at 3x;
  ffmpeg filter in `tools/blender/ingame_reel/storm_wyrm_fight.filter`). In the real client: take-off, dive, landing, crash, climb,
  weak point, air death.
- **Tests:** `./gradlew cleanTest test runGameTestServer`: 155 JUnit, 70 GameTests, all pass.
- **Seen in the run, not fixed:** the grab works only near the top of a standing jump (the back grip is 2.45 above the ground, reach
  2.5); switching to third person while standing under her puts the camera inside her body for a frame (vanilla, Open work 9).

### C159 (2026-12-19) 0.7 docs
- `docs/VERSION_0.7.md` (D90 to D99), `docs/sounds/storm_wyrm_SOUNDS.md` (27 sound events with stand-ins, as a list only: no sound
  files in 0.7), `docs/models/storm_wyrm/` (gates, silhouette, preview, reel, contact sheet, before and after, review, fight video); `docs/BOSS_JSON.md`
  gains the four sky abilities, `when`, the `land` order, take-off/landing/perch, the air clips and `@grounded`/`@airborne`.

### C160 (2026-12-19) Vaelith: value contrast for day, night and from below; merge of main (0.5); grab reach
- **Why:** the coordinator's model notes: it must read at 20 blocks, by day and night; a light belly and membranes against a dark
  back; glowing weak points; light horns and claws; a shot from below. Take 2 read as one dark mass, and at night she vanished.
- **What (`tools/blender/storm_wyrm.py`, model reshipped, all gates pass):**
  - a pale "under" scale on the down face of every body-chain scale cube;
  - countershaded flanks;
  - lighter membranes with lighter undersides, veins on every strip and brighter;
  - lighter ivory horns;
  - storm-lit (emissive) dorsal spine tips.

  The wing-beat weight, anticipation and landing were checked against the clip data: already in (ANIMATION_REVIEW.md, take 3).
- **Lab `wyrm`:** a camera on the ground looking up at her hovering, and night over the grounded wait and the take-off. Take 5:
  20/20 PASS. The fight video, the reel (take 3) and the contact sheet were re-cut and re-recorded; new stills
  `storm_wyrm_from_below.png` and `storm_wyrm_night.png`.
- **Grab reach 2.5 -> 3.0** (`storm_wyrm.json`): take 4 missed the grab twice, because the back grip was 2.7 blocks from the hands
  at the top of a standing jump while the crash settled. A 4.5-block-tall flyer needs the longer reach.
- **Reel tool:** `storm_wyrm_process.py` finds the crop from the last full loop only (the world still loading at the start made it
  the whole frame).
- **Merge of main (0.5, the Hollow King):** `MovementDef` keeps `wander` and the 0.7 take-off, landing and perch fields;
  `BossParts` both grounds a flyer with a broken wing and syncs hidden bones; `DevShots` runs the king and wyrm scenes. A phase's own
  idle and walk (D77) are ground loops; in the air hover and fly play, and a phase's hit still gets its `_air` version.
  155 JUnit, 75 GameTests, all pass after the merge.

### C161 (2026-12-19) Merges of main (0.6, 2d9ee18, and b709138); lightning marks every victim; a phase change in the air
- **0.6 merge:**
  - One synced animation base (`ANIM_BASE`, `idle|walk|walkSpeed|run|runSpeed|flyAbove`), written only by
    `BossEntity.refreshAnimBase()`. In the air it is `hover|fly|0||0|2.5`.
  - `AnimationsDef` carries both 0.6's run / run_speed and 0.7's hover / fly / takeoff / land, with the 8-, 10- and 14-argument
    constructors. The schema has all of them.
  - `gates.py` runs the quadruped and the flyer checks.
  - `DevShots` has the king, behemoth and wyrm scenes.
- **b709138 merge:** `BossEntity.die()` plays the air death clip, then runs `on_death`. CHANGE.md keeps both sets of entries.
- **Lightning (`SkyAbilities.mark`):**
  - Before: it capped all its marks at `count`, so with count 1 only an arbitrary first victim got a bolt. A GameTest failed once
    the new main put another entity in range.
  - Now it marks one bolt under every victim (at most 24), plus `count - 1` around them, as BOSS_JSON.md and the schema say.
- **New GameTest** `aPhaseChangeInTheAirKeepsTheAirLoops`: a phase change while she flies keeps hover / fly as the base, and
  idle / walk come back after landing.
- **Tests:** 159 JUnit and 85 GameTests pass. `theTeleportLandsOnItsMark` (from main, C92) failed once in four runs, landing 0.28
  blocks from the mark. It is flaky; see Open work.
- **Real client, after C162, each scene under the client lock:** lab `wyrm` 16/16 PASS, `king` 29/29 PASS, `behemoth` 17/17 PASS.

### C162 (2026-12-19) Vaelith: walk, idle and hit_air rebuilt; a stronger wing-beat bob; a close-camera focus reel
- **Why:** the coordinator's last notes: close the weak clips (walk stride, quiet idle, hit_air), re-record them closer, and
  confirm the body bob on each downstroke.
- **What (`tools/blender/storm_wyrm_clips.py`, model reshipped, all gates pass):**
  - walk: +-40° steps over 1.1 s with a high knee lift, body roll and dip. It is now 1.8 blocks/s (was 0.59), and
    `storm_wyrm.json` `walk_speed` is 1.8.
  - idle: 8 s, with two deep breaths through the chest and neck, a slow head scan, a right-wing resettle and two tail-tip flicks.
  - hit_air: the body and head recoil while the beat carries on damped, instead of a full extra downbeat.
  - bob(): +-6 units (was +-3.2).
- **Reel tools:**
  - `storm_wyrm_reel.py --focus` makes a short reel where each clip gets its own close camera (three-quarter, side, below), driven
    by a loop clock in the datapack. Takeoff, land, dive and breath get all three.
  - `storm_wyrm_process.py --full` keeps the whole frame.
  - The King's and the Behemoth's process scripts are unchanged.
- **Docs:** see `docs/models/storm_wyrm/`:
  - `storm_wyrm_focus_ingame.mp4` and its contact sheet;
  - `storm_wyrm_bob_side.jpg` (the bob, confirmed on screen);
  - `storm_wyrm_idle_walk_hitair.jpg`;
  - ANIMATION_REVIEW.md, take 4.

### C163 (2026-12-19) The winged section for docs/TEMPLATES.md
- `docs/TEMPLATES_WINGED.md`:
  - the flyer rig contract;
  - what `winged_template.py` gives a new winged boss;
  - the clips a flyer needs (the D95 air variants);
  - the checks before shipping.
- It is a file of its own because TEMPLATES.md is being written on another branch. Paste it in as the winged section, then delete it.

### C164 (2026-12-19) BossEntity split under the size guideline: BossLoops, and the part helpers into BossParts
- **Why:** BossEntity had grown to 610 lines (open item 12; the guideline is about 600).
- **What:**
  - New `boss/BossLoops.java` (32 lines): the phase's or the boss's idle, walk and hit clips, and `refresh()`, which writes the
    synced base string (`idle|walk|walkSpeed|run|runSpeed|flyAbove`, hover and fly while flying).
    - BossEntity calls it on a new definition and a phase change; BossFlight calls it on take-off and landing (was `syncAirBase`).
    - BossAnimator asks `boss.loops()` for the clips (was `idleClip` / `walkClip` / `hitClip`).
  - `syncHiddenBones` and `beamOrigin` moved into BossParts, where the broken flags and the part entities live.
  - The synced-data accessors (`ANIM_BASE`, `HIDDEN_BONES`) stay in BossEntity, because their ids depend on the order they are
    defined in. Two package-private setters write them.
- **Result:** BossEntity is 568 lines (was 610); BossParts 178. Behaviour unchanged.
- **Checks:**
  - With only these changes on 8a5f830: 161 JUnit and 87/87 GameTests pass.
  - Real client, each run under the lock: wyrm 16/16, behemoth 17/17. The king lab failed 2 of 29 once (cleave and lunge missed:
    after the free duel he stood farther off). On main with these changes it then passed 29/29.

### C165 (2026-12-19) Vaelith: a membrane-edge gradient and throat veins
- **Membranes (`web` painter in `tools/blender/storm_wyrm.py`):** the up and down faces of every strip run from darker at the bone
  to lighter at the trailing edge, so the wing reads thin at its edge.
  - GeckoLib's box UV puts the up face's first row at low z and flips the down face. Strips run from the bone toward +z, so the
    edge is the last row up and the first row down.
  - Checked in the texture and from below in the real client (`docs/models/storm_wyrm/storm_wyrm_from_below_c165.png`). The
    effect is subtle.
- **Throat veins:** a glowing vein line on the down face of the widest cube of neck, neck_2, neck_3 and the jaw. It is faint from
  the ground at fight distance; it shows up close and at night.
- Texture and glow mask reshipped; geometry and clips are unchanged; all gates pass. The finger bones stay as they are: they
  already read dark against the C160 membranes.

### C166 (2026-12-19) A land ability waiting for the landing keeps its target
- **Bug:** a land ability chosen in the air (C158) began on touchdown only if `boss.getTarget()` was set at that tick. Otherwise it
  was dropped and the flyer took off again. Lab `wyrm` caught it once ("on the ground for the gust" got a take-off instead),
  most likely the target goal letting go for a tick.
- **Fix (`BossFight`):** the target is kept with the waiting ability. On touchdown, if the boss has no live target, the kept one
  is restored when it is alive and in the same level.
- **Checks:** 161 JUnit and 88/88 GameTests pass; lab `wyrm` 16/16 in the real client, the gust starting on the ground.

## 2026-12-19 (0.5, the Hollow King: the fight session, C80 to C89; decisions D75 to D79 in `docs/VERSION_0.5.md`)

### C80 (2026-12-19) Ability library for the King: `cleave`, combos (`then`), `on_reset`, beam `at_target`, shockwave timing ring
- **Files:** new `boss/ability/Arc.java` (pure arc maths); `boss/ability/AbilityType.java` (`CLEAVE`, shockwave ring, beam aim);
  `boss/AbilityDef.java` (`angle`, `then`, recursive codec, `MAX_CHAIN` 6, `withThen/withAngle/withTelegraph`); `boss/BossFight.java`
  (combo queue, `inCombo()`, `dashing()`, `on_reset` after a lost fight); `boss/BossDefinition.java` (`on_reset` in the Tech half, a 0.4
  constructor kept); `docs/boss.schema.json` (cleave, angle, then with a `$ref`, on_reset, beam at_target).
- **What:** (D75) `cleave`: an arc in front of the boss (`radius`, `angle` default 120), direction locked when the warning starts; the boss
  stands still facing it during the warning (navigation stopped, horizontal speed zeroed unless a dash is running), flame outline plus a
  smoke sweep that reaches the edge at the blow, sweep particles and sound on the hit; hits players whose feet are within the arc and
  between 1.5 below and the boss's height. (D76) `then`: follow-ups start as soon as the ability lands, each with its own telegraph and
  clips; the phase pause comes after the last; a phase change, reset or forced ability ends the combo; a follow-up cannot have its own
  `then`. (D77) `on_reset`: commands run as the boss at its home after a lost fight. Beam `at_target` (new, found while designing): a
  beam always went out level from the eyes, so a 5-block boss's beam passed over every player; with `at_target` it aims at the target's
  chest locked at the warning. Shockwave telegraph: a ring closing in from the edge reaches the boss when it lands (the cue to jump;
  before, only a still ring).
- **Why:** D62 needs an arc swing, combos ending in Kingsfall, braziers that go out after a wipe, and a beam that can hit. Each is
  general (any boss can use them) and small.
- **Verified:** JUnit `ArcTest` (5), `HollowKingDataTest.comboFormat`, `onResetFormat`, `AuthoringDocsTest` (schema enum and combo
  limit, `$ref` followed: a typo inside `then` is caught). GameTests `cleaveHitsTheArcInFrontNotBehindNorBeside` (front pig hit, behind
  and 90-degree pigs not, boss still and facing the locked way), `aComboRunsItsFollowUpsInOrder`, `aPhaseChangeCutsACombo`,
  `onResetCommandsRunAtHomeAfterALostFight`, `aTallBossBeamNeedsAtTargetToReachAPig` (the level beam of a 3.8-block boss misses a
  pig, at_target hits it).
- **Found by the GameTests:** my first tests spawned mobs at y 1, inside the arena floor (a pig took suffocation damage, the boss was
  pushed out of the block and looked like it drifted during the cleave): spawn at y 2 as the other tests do.

### C81 (2026-12-19) The Hollow King: boss file, trophy, music, faction
- **Files:** `data/encounter/encounter/boss/hollow_king.json`, `boss_music/hollow_king.json`, `assets/encounter/sounds.json` (six
  `music.hollow_king.*` events), `faction/light_and_shadow.json` (+150 `kill_boss`), new `core/EncounterItems.java` (+ one line in
  `Encounter.java`), `assets/encounter/models/item/crown_shard.json`, `textures/item/crown_shard.png`, `lang/en_us.json`.
- **What:** 1200 health, armour 8, body 2 x 4.9, on the template model `encounter:knight` (scale 1.5) until the real model arrives;
  12 parts on bones (crown 2.5x `climb_only`, heart 3x open only in `hollow` (0.15 before), both pauldrons breakable from `court` on
  (90 hp, 0.4x while closed, 1.5x broken, 15 % slow each), head 1.25x, sword 0.3x); 6 grips (back low/mid/high, both shoulders, crown).
  Phases `duel` 100 (cleave, lunge = dash, slam = leap at target, guard = shield), `court` 65 (cleave, lunge, summon 2 wither
  skeletons up to 3 times, beam at target, shake_off), `hollow` 30 (faster: +25 % speed from `on_enter`, shorter pause; cleave,
  teleport -> cleave -> Kingsfall, lunge -> Kingsfall, beam, shake_off). Kingsfall = shockwave radius 7 (jump it). Braziers: the duel's
  `on_enter` fills unlit soul campfires within 30 blocks (y -2..+1) with lit ones; `on_reset` puts them out and removes the haste.
  Scaling +50 % health and +10 % damage per extra player (max 6), reset radius 36, respawn after 1 real hour with a player within 40.
  Per-player loot: Crown Shard (always), 4-8 gold, diamonds (75 %), diamond sword (25 %), chestplate (15 %), netherite scrap (10 %);
  600 XP. Crown Shard: epic, stacks to 16, fire resistant, lore line, Ingredients tab; texture painted as pixel rows (a broken crown
  spike, dull gold, a ghost-fire crack). Music: own sound events pointing at the test_warden placeholder tracks (D65: real music waits
  for Ashraf's OK on cost), so real tracks will only change `sounds.json`.
- **Clips on the template:** cleave, slam (leap) and Kingsfall use `slam`; summon and shake_off use `phase_enter` as windup; lunge,
  guard, beam and teleport have none yet. Swap to the model's names (cleave, lunge, slam, guard, summon, beam, teleport, kingsfall)
  when it arrives (C8x).
- **Verified:** `HollowKingDataTest` (phases and thresholds, weak points, attacks per phase, combos end with Kingsfall and only in the
  hollow, telegraph floors and a damage cap, the fill boxes, music ids resolve to files, the +150 rule); GameTests
  `theKingsPauldronsBreakFromTheCourtOnAndSlowHim` (no break in the duel; 15 % then 30 % slower; reset repairs),
  `theKingsHeartIsOpenOnlyInTheHollow` (0.15x then 3x against the torso; +25 % speed; on_reset removes it). Real client: C84.

### C82 (2026-12-19) The throne hall and `/encounter arena`
- **Files:** new `tools/structures/throne_hall.py` (the source: deterministic generator with its own small NBT writer, `--map` prints
  a top view), its output `data/encounter/structure/throne_hall.nbt`; new `arena/ArenaMarker.java` (pure), `arena/Arenas.java`;
  `command/EncounterCommands.java` (`arena <structure> [corner] [rotation]`).
- **What:** 31 x 14 x 40: floor of blackstone bricks with a tiled aisle, walls 11 to 12 high with a broken top, a south door and two
  breaches, window slits, a dais (top y 2) with steps and a throne (gilded crest), two rows of five 2x2 pillars (six full height, four
  broken off with a chunk beside them), ten unlit soul-campfire braziers on pedestals, ten purple banners (gold crown edge, faded),
  a roof at y 12 with a large fallen part over the nave and one over a corner (rubble below; the sky shows), cobwebs, a fallen pillar.
  A structure block in DATA mode with `encounter:boss encounter:hollow_king` on the throne. `/encounter arena encounter:throne_hall`
  places it with its smallest corner at the player (or `corner`), turned by `rotation`, removes every boss marker and makes a placed
  boss there (spawner, respawn rules). Vanilla `/place template` and structure blocks load it too (the marker then stays a block).
- **Verified:** JUnit `ArenaMarkerTest`; GameTest `theThroneHallPlacesTheKingOnHisThroneAndTheFightLightsTheBraziers` (31 x 14 x 40,
  one spawner at corner + (15, 3, 5) on a solid dais, ten cold braziers, engage lights all ten, reset puts them out).
  **Bug found by it:** the carpet was laid into the dais top, so the King stood on carpet; it now lies on top.

### C83 (2026-12-19) Tests after C80 to C82
- `./gradlew test`: 147 JUnit (130 before; +5 Arc, +2 marker, +9 King data and format, +1 schema `$ref`), all pass.
- `./gradlew runGameTestServer`: 61 GameTests (53 before; +8 in `gametest/KingGameTests`), all pass.

### C84 (2026-12-19) The King in the real client: `-DencounterScenes=king`, and what it changed
- **Files:** new `client/DevKingLab.java`, `client/DevKingClimb.java` (scene `king`, in `all`); `client/DevShots.java` (one line);
  `tools/shots.init.gradle` (comment); `boss/ability/AbilityType.java` (shockwave reach ring in flame); `hollow_king.json`
  (plain swing 12 -> 8); `HollowKingDataTest` (swing at most 8).
- **What the scene does:** places the hall with `Arenas.place` (as `/encounter arena`), shots by day outside, inside and at the throne;
  walks the player in (the King engages, ten braziers light), lets him fight on his own for 8 s (four shots); then calms his own
  abilities and forces each real one with shots at the warning and the hit: cleave stood in (hit) and walked out of with the back key
  0.25 s after the warning shows (not hit); lunge; slam; guard; a real climb (jump + use, forward hops) to the crown and a crown hit with
  the real attack key (17.5 = 7 x 2.5); sneak lets go; the court (phase clip, window without damage, summon of two wither skeletons,
  beam in the open (hit) and behind a full-height pillar (not hit), a pauldron broken by a real hit from his side: slowed 15 %); the
  hollow (haste, a real torso hit 5.7 against a real heart hit 19.7); night shots in the hall; both combos; Kingsfall stood in (hit)
  and jumped with the jump key (not hit); the kill (Crown Shard in the inventory, +150 Light and Shadow, the spawner waits).
- **Result:** 28/28 RESULT PASS (second run). The first run found two lab timing/placement faults (the slam is checked before he lands;
  from the front his forearm box covers the pauldron, so a hit from 3 blocks in front picks the arm) and three things to change in
  the fight, judged from the shots:
  1. **The plain swing was too strong:** 12 damage landed six times in 8 s of the live duel and has no warning. Now 8 (D78).
  2. **Kingsfall's reach was hard to see:** the still ring used crit particles, which vanish against the floor and at night. It is
     now flame (the same cue as leap and cleave; this changes every shockwave, a readability fix for all bosses).
  3. **Pauldrons:** reachable from his side and back, not from straight in front (the forearm box is nearer). Kept on purpose and
     written in D78; players learn "flank him to break the armour".
- **Judged from the screenshots (honest):** good: the cleave's flame arc and the sword raised read clearly by day and night, and
  walking out of it is easy with 0.9 s; the beam warning (particles along the line) plus pillars as cover works and reads; the court's
  message and phase clip read; the heart is a clear cyan square on the chest; the hall reads as a ruined throne room (pillars, lit
  braziers, roof hole, banners) and stays readable at night because the soul fire lights the nave. Weak: the slam's flame ring at
  your spot is partly hidden by rubble and pillars in some angles; the teleport has no warning at the place he lands (the cleave
  that follows it does); in third person close to him the camera goes inside his body (vanilla, Open work 9); first-person climbing
  shots show little of him (you see sky and his crown). The model in the second run's shots is not the template: the model session
  put its new King model in the hot-reload folder `runs/client/encounter_models` (it overrides `knight` for every dev client, so
  the bosstech scene and the two-player run show it too); nothing is installed in `assets/` yet. The template shots are the first run's.

## 2026-12-19 (0.5, the Hollow King: the model session, C70 to C75; decisions D70 to D74 in `docs/VERSION_0.5.md`)

### C70 (2026-12-19) Pipeline additions for a flagship model: texture painters, `--ship`, the pose solver
- **Files:** `tools/blender/encounter_kit.py` (`Style(..., painter=None)`; `paint_index` uses the style's painter when given),
  `tools/blender/make_boss.py` (`--ship REPO`), new `tools/blender/pose_solver.py`, `tools/blender/README.md`.
- **What:** (1) a style may carry its own painter `f(w, h, face, rng) -> index grid`, so a model can paint brushed steel, gilt,
  tattered cloth or flame per cube without touching the kit; the template does not pass one and builds byte for byte as before.
  (2) `make_boss.py NAME --ship REPO [--as ns:id]` copies geo, animation, texture and glowmask into
  `src/main/resources/assets/<ns>/{geo,animations,textures}/entity/` and geo + animation into `data/<ns>/encounter/rig/` (the server
  rig copy, D41; Open work 7). It refuses with `--showcase` and when any gate fails. (3) `pose_solver.py MODEL [KEY...]` solves key
  poses: for each key the model lists where the sword grip and point should be (and the left hand on the grip for two-handed keys), and
  a Nelder-Mead search over the arm, forearm and item rotations finds them; it prints a `KEY = {...}` block to paste into the model.
- **Why:** a flagship needs more than the template's flat palette noise, and posing a two-handed greatsword by hand-typed angles made
  the left hand float off the grip in every first try.
- **Verified:** template still builds with all gates passing; `--ship` used for the King (C74).

### C71 (2026-12-19) The Hollow King model (`tools/blender/hollow_king.py`, id `encounter:hollow_king`)
- **Files:** new `tools/blender/hollow_king.py`; outputs in `tools/blender/out/hollow_king/` and copies in `docs/models/hollow_king/`.
- **What:** biped rig contract plus extra bones, scale 1.5: **26 bones, 158 cubes, 5.63 blocks tall, 4.03 wide, texture 128 x 256
  box UV (10.67 texels per block)**. Silhouette first: very wide stacked pauldrons with a standing guard, a tall crown of eight spikes
  with one broken, an ankle-length cape in three bones (`cape`, `cape_mid`, `cape_low`) with eight tattered strips, a greatsword on
  `right_item` (blade 20 units, ricasso, quillons, gem pommel). Tarnished dark steel, dull gold trim and heraldry, deep purple cape and
  tabard, a fur mantle. Glowmask (ghost-fire cyan) only in the visor's T slit, the chest cracks and the heart. Extra bones for the
  fight: `right_chest_plate` / `left_chest_plate` (hinged doors on the chest, void-black inside faces, an asymmetric crack pattern so
  the pair does not read as a face), `core` (the heart: a shaped flame, deep cyan edges to a white core), `crown`, `right_pauldron` /
  `left_pauldron` (breakable, for `hide_bone`), `right_tasset` / `left_tasset`, `cape*`.
- **Why:** D61's brief; D70, D74.
- **Verified:** all gates pass; silhouette fill 0.48, far view 41 px tall; in game C73.

### C72 (2026-12-19) His clips (41 in the file)
- **What:** `idle` (3.2 s), `walk` (1.2 s, 2.74 blocks/s), `hit`; hollow variants `idle_hollow`, `walk_hollow`, `hit_hollow` (chest
  doors open 75 degrees, heartbeat, tremble); `death` (4 s: recoil, stagger, kneels on the planted sword, the heart slows and stops,
  slumps, the sword falls flat); `phase_enter_duel` (salute), `phase_enter_court` (sword to the sky, the call; also as `phase_enter`),
  `phase_enter_hollow` (hunch, jerks, the doors burst open with overshoot, roar). Windup/release pairs: `cleave`, `lunge`, `slam`,
  `shake`, `beam`, `guard`, `summon`, `teleport`, `kingsfall`, and hollow versions `cleave_hollow`, `lunge_hollow`, `slam_hollow`,
  `shake_hollow`, `beam_hollow` (same swing, chest open). Each one-shot has anticipation, an overshoot and a settle; the cape is a
  damped spring chain with a floor, so it trails and swings after every move and starts and ends in the idle's cape state (D72).
  Feet are locked to the ground per sample (D71); pauldrons counter-rotate 80 % of the arm so they stay on the shoulder.
- **Mapping for the fight (suggested):** cleave -> `cleave` (hollow `cleave_hollow`), dash/lunge -> `lunge`, leap -> `slam`, shield ->
  `guard`, summon -> `summon` (not `phase_enter`), shake_off -> `shake`, beam -> `beam`, teleport -> `teleport`, Kingsfall shockwave ->
  `kingsfall`; phase `animations` in the hollow: idle `idle_hollow`, walk `walk_hollow`, hit `hit_hollow`; phase enter clips
  `phase_enter_duel` / `phase_enter_court` / `phase_enter_hollow`; `walk_speed` 2.74.
- **Verified:** gates (loops close, windup -> release gaps, ground, walk speed, swing); every clip rendered in Blender
  (`hollow_king_preview.jpg`); in game only as stills of the clips the lab plays (C73).

### C73 (2026-12-19) Judged in the real client (`-DencounterScenes=king`, five runs, model installed over `encounter:knight`)
- **How:** the fight file still uses `encounter:knight`, so each build was installed into `runs/client/encounter_models` as
  `knight` (hot reload), and the King lab's shots were judged; runs 2 to 4 with checking builds, run 5 with the release files.
- **Changed because of what the shots showed:** run 1: the steel was near black at night and the gold dull -> brighter palettes; the
  chest cracks were pale, and two mirrored crack plates read as a face -> saturated cracks, a different left plate; the face ridge hid
  the visor's T stem -> shorter ridge. Run 3: the open doors showed grey slabs inside -> void-black inside faces, opening 100 -> 75
  degrees. Run 3: the heart was a flat pale square (glow renders full bright) -> a shaped heart painted as flame. Run 4: the pauldron
  stood up like a shield in `guard` and the cleave windup -> exact 80 % counter-rotation by axis-angle.
- **Run 5 (release files), honest:** good: by day and at night the silhouette reads at once (pauldrons, crown, cape, sword); the T
  visor and the chest cracks glow and the steel holds its value at night; the gold trim carries the shape in the dark hall; from far
  down the nave at night he is a crowned dark shape with a cyan face and chest, readable; the hollow enter with the soul particles is
  the strongest image; the guard pose no longer lifts the pauldron. Weak: 158 cubes is far less sculpting than the 586 of the best
  reference, and close up (climbing) the large flat steel faces and 10.7 texels per block look coarse; the chest doors read as slabs
  from the side; in the lab the chest did not stay open in the hollow and the broken pauldron stayed on (the fight file has no hollow
  phase `animations` yet, and the pauldron was never broken in that run, so `hide_bone` was not reached). Lab RESULT: 26 PASS, 3 FAIL: "the King stands on his throne"
  (placement, not the model), and the pauldron pick/break pair (the hitbox is the knight rig's arm box: from the lab's spot the
  forearm box wins, C84). Those need the fight file moved to this rig.
- **Not verified:** motion in game (stills only); `shake*`, `beam_hollow` in game; the chest staying open and `hide_bone` with this
  model; the model id `encounter:hollow_king` with its own server rig in a fight; the texture opened in Blockbench; shaders.

### C74 (2026-12-19) Shipped
- **Files:** `assets/encounter/geo/entity/hollow_king.geo.json`, `assets/encounter/animations/entity/hollow_king.animation.json`,
  `assets/encounter/textures/entity/hollow_king.png`, `hollow_king_glowmask.png`, `data/encounter/encounter/rig/hollow_king.geo.json`,
  `.animation.json` (by `make_boss.py hollow_king --ship . --as encounter:hollow_king`); `docs/models/hollow_king/` (sources, gates,
  silhouette, preview, six in-game jpgs). Removed from `runs/client/encounter_models` (only `pack.mcmeta` left).
- **Open (fight session):** point `hollow_king.json` at `encounter:hollow_king` and retune parts and grips to this rig (suggested,
  blocks: crown bone `crown` offset [0,0.375,0.05] size [1.05,0.9]; head [0,0.47,0.05] size [0.9,1.0]; heart bone `core` [0,0,0.3]
  size [0.6,0.7]; pauldrons bones `right_pauldron`/`left_pauldron` offset [-+0.375,-0.19,0] size [1.0,0.8] with the same bones as
  `hide_bone`; torso [0,0.89,0] size [1.5,1.4]; sword `right_item` [0,0,1.55]; grips torso [0,0.375,-0.6] and [0,1.3,-0.6], pauldron
  tops [-+0.28,0.25,-0.4], crown [0,0.2,-0.6]); use the clip mapping in C72; then a king lab run to judge motion.

### C75 (2026-12-19) Every clip of the King, played in the real client: a captioned video and a contact sheet
- **Files:** `docs/models/hollow_king/hollow_king_clips_ingame.mp4` (104.7 s, 1280x720, 20 fps, 15.5 MB) and
  `hollow_king_clips_contact_sheet.jpg` (one key pose per clip); new `tools/blender/ingame_reel/` (`build_reel.py`, `process.py`,
  `reel.init.gradle`, the camera datapack, README with the steps). No Java changed.
- **What:** all 39 clip names in fight order (idle, walk x2, hit; duel enter, cleave, lunge, slam, guard; court enter, `phase_enter`,
  summon, beam, shake; hollow enter, `idle_hollow`, `walk_hollow` x2, `hit_hollow`, the five `*_hollow` pairs, teleport, kingsfall;
  death). Each has a 1 s title card (name, phase, length), and every frame has the clip name and time burned in. A windup runs straight
  into its release, as in the fight. Every frame comes from the real game: GeckoLib playing a one-loop "reel" model installed in
  `encounter_models` over `encounter:hollow_king`, in a quick-play flat world. The view is three-quarter front by day, with the
  player as a spectator, and is cut by a marker (1 s with the King hidden) found in the recording. The measured loop was 73.55 s
  against 73.50 s in the file, so the in-game timing matches the clips.
- **How it went:**
  - The first recordings failed: his random-stroll goal walked him out of frame. NoAI froze him, because the server then sends no
    base loop. A covered window captured black.
  - The boss file had meanwhile moved to `encounter:hollow_king` (C87), so the first install over `knight` showed the release idle
    (period 3.2 s).
  - The fix: movement speed 0, pinned each tick, the reel installed as `hollow_king`, and the window brought to the front.
  - Two other clients (scenes=all, 01:16 and 01:21) started while the reel model was installed over `knight` and may show it; the
    coordinator was told. Files were removed after each try. `encounter_models` now holds only `pack.mcmeta`, and the temporary world
    is deleted.
- **Not shown:** the clips under the fight's own control (blended into each other by the animator, sped up to a telegraph); effects
  and sounds; night; the server-driven chest state.

### C76 (2026-12-19) The King to the animation quality bar: a richer model, every clip reworked, judged in game
- **Why:** Ashraf looks at the small details, such as the knees dropping before the dash. The bar is `docs/ANIMATION_QUALITY.md`.
- **Files:**
  - `tools/blender/hollow_king.py`: model and clips.
  - `tools/blender/encounter_kit.py`: `Model(tex_scale=)`, `Style(steps=)`, and an `hd` attribute on overlays.
  - `tools/blender/gates.py`:
    - A PNG may be an integer multiple of the geo's texture size; its density counts that.
    - Walk stride is measured from the foot bones' lowest cube, child bones included.
    - The biped template still builds byte-identical with all gates passing.
  - Shipped:
    - `assets/encounter/{geo,animations,textures}/entity/hollow_king.*`
    - `data/encounter/encounter/rig/hollow_king.*`
  - Docs (`docs/models/hollow_king/`): geo, anim, png, gates, preview and silhouette files, plus the new `ANIMATION_REVIEW.md`.
  - `docs/sounds/hollow_king_SOUNDS.md` (new).
  - No Java changed, and `hollow_king.json` is unchanged.
- **Model:**
  - **Size:** 158 to 260 cubes, 23 to 32 bones.
  - **New bones:**
    - `right_foot` and `left_foot`: sabatons on their own bones, keeping their soles flat (toe roll, heel strike).
    - `tabard` and `belt_chain` on the hips.
    - `right_pendant` and `left_pendant` on the crown.
    - Every old bone name and pivot is kept, so the parts and hitboxes (`hide_bone` pauldrons included) still match.
  - **New detail:**
    - Layered faulds, a rear fauld, a buckle and studs.
    - Knee cops with fans, and calf plates.
    - Chest doors with rounded tops, rims, a centre ridge, a dent and hinge rivets.
    - The heart as lobes and flame licks.
    - Raised cape folds, a cape hem in strips with loose threads.
    - The helm with brow, chin, cheek guards, neck lames and hinge bosses.
    - Crown band lip, inner cap and velvet top.
    - Pauldron crown ridge, studs and a lower lame.
    - Vambrace ridge, couter wings.
    - Gauntlet knuckle spikes, thumb and fingers.
    - Sword grip ring and curled quillons.
  - **Texture:** twice the resolution (21.3 texels per block in game), with painters redone for it:
    - Plate gets a lit bevel, a dark lip, brushing and scratches.
    - Gilt shows wear.
    - Robe folds get a frayed hem.
    - Mail is ringed.
    - The blade gets a fuller and honed edges.
    - Two-step palette blending.
- **Clips (all 41, same names):**
  - **Lengths:** windups are now the telegraph's length (cleave 0.9, lunge 0.8, slam 1.2, guard 0.5, summon 1.5, beam 1.3,
    shake 1.5, teleport 0.8, kingsfall 1.3; hollow: cleave 0.75, lunge 0.7, beam 1.1, shake 1.2). Releases are 0.8 to 1.7 s; the
    slam release is 1.7 s, because he lands at about 1.0 s.
  - **Contact frames:** for damage that lands on the release's first frame, the windup ends at the contact.
  - **Anticipation dips:** the knees bend 2x as far as in C72 (`DIP_GAIN`), because the short legs hid the C72 dips. The hips
    drop 1.8 to 5.6 units before every attack.
  - **Overlap:**
    - Pendulum simulations for the tabard, the belt chain and the crown pendants. The tabard is held off the thighs.
    - Head lag (0.09 s, half strength), carried across the windup→release seam.
  - **Walk:** heel strike and toe-off; the stride matches `walk_speed` 2.74 within 3%.
  - **Idle:** two breaths, a weight shift with the unloaded knee softening, a glance.
  - **Hollow:** a tremble, snapping twitches, a hitch at 52% of every windup (the motion catches and slips back), a limp, a ragged
    breath. Every loop closes, including the tremble.
- **Judged in the real client.** Two recordings, each run under the client lock. Problems found in the first and fixed for the
  second:
  - **Lunge:** the windup hid the sword behind his back, and the release turned his body in one tick. Fixed with a chambered
    windup and a two-frame push-off.
  - **Slam:** the downswing landed 0.2 s before touch-down. The impact is now at f19, with the landing.
  - **Beam:** the recoil was invisible; it now kicks back.
  - **Teleport:** the wind stiffened the cape into a plank; the wind is halved.
  - **Hollow idle:** the lurch was too subtle; it is 1.5x stronger.

  The frame-by-frame review of every clip is in `ANIMATION_REVIEW.md`.

### C77 (2026-12-19) The in-game reel, version 2
- **Files:**
  - `docs/models/hollow_king/hollow_king_clips_ingame.mp4`: 334.9 s, 1280x720, 20 fps, 21 MB. It replaces C75's.
  - `hollow_king_clips_contact_sheet.jpg`: replaced.
  - `strips/*.jpg`: new, 28 files.
  - `tools/blender/ingame_reel/`: `build_reel.py`, `process.py`, the datapack and the README.
- **What:**
  - A three-quarter side view from his right.
  - Every clip played twice (walks for 4 cycles).
  - Every attack again at quarter speed, with a card.
  - Strips of each attack, one tile per game tick, taken from the slow pass.
  - The King spawns 11 s after the camera is set, so the recording holds the loop's first marker.
  - The measured loop was 304.45 s against 304.40 s in the file.
- **How it went:**
  - Both slots waited for the lock (held by the fight session, then the dragon session).
  - The second capture ran past its `-t` (641 s), so that slot lasted about 11.5 minutes, over the 10-minute guideline. The README
    now says to watch for this.
  - `encounter_models` holds only `pack.mcmeta` again, and the temporary world is deleted.
- **Stills replaced:** the six `ingame_*.jpg` stills (C73, old model) are replaced by six cut from this recording: `ingame_idle`,
  `ingame_duel`, `ingame_hollow_enter`, `ingame_kingsfall`, `ingame_slam` and `ingame_death`. The night and far stills are
  gone; a night pass needs another client slot.
- **Lock incident:** a Behemoth client ran 02:48:50 to 02:49:20 during this slot. Every frame of that window (video 275 to
  335 s) shows this world and the King, and the loop length matches, so nothing was re-recorded.
- **Next recording:** the camera is closer to front-on than a true side view, so knee bends and arcs are foreshortened (the
  lunge's blade points at the camera). Add a pure side pass for the attacks.

### C85 (2026-12-19) Health past vanilla's cap, phase base clips, `hide_bone`, the King in the two-player rig
- **Files:** new `core/HealthCap.java` (one line in `Encounter.java`); new `boss/PhaseAnimations.java`; `boss/PhaseDef.java`
  (`animations`), `boss/PartDef.java` (`hide_bone`), `boss/BossEntity.java` (synced `HIDDEN_BONES`, `idleClip/walkClip/hitClip`,
  `refreshAnimBase`, `syncHiddenBones`), `boss/BossAnimator.java`, `boss/BossParts.java` (break, reset and load resync),
  `client/GeoBossRenderer.java` (hides the listed bones each frame; the baked model is shared, so every shown bone is set back);
  new `client/DevMpKing.java`, `client/DevMpPair.java` (helpers package-visible, `[rig] up` / `[rig] hit crown`), `tools/mp_pair.py`
  (EXPECTED 24); `docs/boss.schema.json`, `docs/BOSS_JSON.md`, `docs/AI_BOSS_PROMPT.md`, `docs/VERSION_0.5.md` (D77, D78);
  `gametest/KingGameTests.java` (+2 tests).
- **What:** (1) vanilla clamps `generic.max_health` to 1024, so the King (1200, 1800 for two players) was silently capped. `HealthCap`
  raises the attribute's ceiling to 1,000,000 once at startup (reflection on `RangedAttribute.maxValue`; a warning, not a crash, if
  that fails). (2) Phase `"animations": {"idle","walk","hit"}` replaces the base clips while that phase runs (the King's chest stays
  open in the hollow). (3) Part `"hide_bone"` hides a bone on every client once that part breaks; synced, saved, shown again on reset.
  Both requested by the model session as general features (D77). (4) Two-player King fight: Dev2 climbs his back to the crown grip and
  hits the crown while Dev hits the torso from the ground.
- **Verified:** GameTests `theKingHasHisFullHealthPastVanillasCapAndScales` (1200, then 1800 with 2 players) and
  `aPhaseCanHaveItsOwnBaseClips`; the pauldron test checks `hiddenBones()` is set on break and empty after reset. Two-player rig: first
  run 20 PASS / 4 FAIL (max health 1024 = the cap; an ability already warning moved him after the rig placed him, so the climb found no
  grip); after the fixes 24/24 PASS (King max health 1800, Dev2 crown hit 17.5, Dev torso hit 7, the crown refuses a ground hit).

### C86 (2026-12-19) Independent review of the diff, and the fixes
- **Files:** `boss/BossFight.java` (`followUp`, `chainDelay`), `gametest/KingGameTests.java`, `client/DevKingClimb.java` (comment).
- **What:** a review agent given only the diff found: (1) a combo step after a lunge or leap began while he still slid, so a
  shockwave was centred where the lunge started; now the next step waits for the dash or landing to finish. (2) a follow-up's own
  cooldown (default 60) replaced the head's, so `then` changed the pacing of the whole fight; now the head's delay applies after the
  last step. (3) `aPhaseChangeCutsACombo` could not fail (the target was lost and nothing was queued); rewritten with two follow-ups,
  a held target and asserts that neither runs. (4) a wrong comment about the order of the part multiplier. (5) braziers stay lit after
  a kill: there is no `on_death` hook; left open (Open work).
- **Verified:** new GameTests `theCombosOwnCooldownComesAfterItsLastStep`, `aFollowUpAfterALungeStartsWhereTheLungeEnds`; each new or
  rewritten test was run against the code without its fix and failed ("the follow-up started while the lunge still slid", "1 in 42
  ticks", "[head, later]"), then passed with it. 65 GameTests pass.

### C87 (2026-12-19) The King on his own model (`encounter:hollow_king`)
- **Files:** `data/encounter/encounter/boss/hollow_king.json`, `client/DevKingLab.java`, `client/DevKingClimb.java`.
- **What:** model `encounter:hollow_king` (scale 1.5), body height 5.6, walk speed 2.74; parts and grips moved to the new bones from
  C74's numbers: crown on `crown`, pauldrons on `right_pauldron` / `left_pauldron` with the same `hide_bone`, shoulder grips on the
  pauldrons, crown grip on `crown`. Clips: cleave `cleave` (hollow `cleave_hollow`), dash `lunge` (hollow `lunge_hollow`), leap `slam`,
  shield `guard`, summon `summon`, beam `beam` / `beam_hollow`, shake_off `shake` / `shake_hollow`, teleport `teleport`, Kingsfall
  `kingsfall`; court and hollow `enter_animation`; hollow base clips `idle_hollow` / `walk_hollow` / `hit_hollow`. The heart box
  moved forward to 0.5 (at 0.3 it sat inside the torso box and a real hit picked the torso). The lab: the pauldron shot stands one
  step further out (from 0.9 blocks his forearm covered the pauldron), and he is put back on his mark once a leap he started on his
  own has landed (two runs had him mid-air when cleave and lunge were forced, so they missed).
- **Verified:** king scene 28/28 PASS on the real model (runs: 26/2, 25/3, 28/0). Shots judged: the silhouette reads by day and at
  night; the cleave windup (sword back, body turned) plus the flame arc gives a clear warning, and walking out of it works; the
  guard and summon poses read; the court enter (sword to the sky) and hollow enter (doors burst open in soul fire) are the strongest
  images; in the hollow the chest stays open and the heart glows, readable from the front at night; the broken right pauldron is gone
  on screen and the left stays (`hide_bone` works). Weak: the lunge and slam stills catch him mid-motion with the sword across the
  body, fine but not striking; in third person the camera still enters him when close; close-up climbing shots are coarse (158 cubes);
  the teleport still has no warning where he lands.

### C88 (2026-12-19) Reruns with other sessions' clients: what was flaky, and the fixes
- **Files:** `boss/MovementDef.java` (`wander`), `boss/BossEntity.java` (the stroll goal asks it), `hollow_king.json` (`"movement":
  {"wander": false}`, cleave telegraph 20 in the duel and 18 in the court), `client/DevKingLab.java`, `client/DevKingClimb.java`,
  `BossTechDefinitionTest`, `HollowKingDataTest`, `docs/boss.schema.json`, `docs/BOSS_JSON.md`, `docs/AI_BOSS_PROMPT.md`, D78.
- **What:** repeated king runs showed four checks that pass or fail by chance. (1) He strolled off his throne before anyone came in
  (vanilla's random stroll): new `movement` `"wander": false` keeps a placed boss at its spot until a fight starts (general; default
  true as before). (2) The cleave walked out of from melee range at 0.9 s was dodged in only 5 of 7 runs: the duel's warning is now
  1.0 s and the court's 0.9 s (the hollow keeps 0.75 s). (3) Lab only: his plain swing landed on top of forced abilities (the forced
  steps stand inside his reach), so the lab sets his swing damage to 0 while it drives him. (4) Lab only: a held guard or a turn moved
  the back grip off the spot the climb jumps from, so the lab squares him up first; and before the pauldron hit he turned to face the
  player at his side (then his forearm covers the pauldron), so the lab holds his facing for that second. In a real fight this means
  the pauldrons are a partner's or a climber's target (D78). Also lab only: the walk-in check waits 3 s (vanilla's
  target check is random and needs line of sight). Earlier `all` runs overlapped the model session's clients (log-file locks, its reel
  model over `knight` and `hollow_king`), so their knight results were not counted; from now on clients take the machine-wide lock
  (`docs/ANIMATION_QUALITY.md`).
- **GameTest server crash (mine, from C86):** about one full run in three died with an NPE inside vanilla's delayed-task map
  (`GameTestInfo.tickInternal`). Cause: `aPhaseChangeCutsACombo` called `h.onEachTick` inside a `runAfterDelay` callback, and
  `onEachTick` adds one delayed task per remaining tick, so the map grew while vanilla walked it (whether it crashed depended on hash
  order). Now registered at the test's start with a tick guard; 5 of 5 full runs clean after, 1 of 3 crashed before.
- **Verified (final):** `./gradlew cleanTest test runGameTestServer`: 147 JUnit, 0 failures; all 65 GameTests pass. King scene 28/28 in
  4 runs in a row (runs 11 to 13 and the `all` run); `-DencounterScenes=all` 79/79 (King 28, Tech 17, Party 15, Abilities 13, Aim 3,
  Align 2, Models 1) under the client lock with no other client; `python tools/mp_pair.py` 24/24 (on a clean model folder).
- **Not done:** a GameTest for `wander` (the 2-block-wide King finds no stroll target in the small `test_arena`, so the test passed
  with the fix removed and was dropped); covered by the data tests and the real-client throne check instead. One client run crashed
  at start in NeoForge's early window (`FileSystemNotFoundException`), before the mod loaded; not reproduced.

### C89 (2026-12-19) The rebuilt King model (82aeec1) in the fight, and the slam's timing
- **Files:** `boss/BossFight.java` (`leaping()`), `gametest/KingGameTests.java` (+1 test).
- **What:** the model session's rebuilt King (260 cubes, same bones and clip names) needed no change in `hollow_king.json`. Its slam
  release is 1.7 s with the impact at 0.97 s; the slam's damage comes when the leap lands, so the new GameTest
  `theKingsSlamLandsOnTheClipsImpactFrame` measures the time from the release starting to the landing: 19 ticks (0.95 s), within one
  tick of the clip's impact. No timing change needed.
- **Verified:** 147 JUnit, 66 GameTests pass; on the rebuilt model the King scene 28/28, `-DencounterScenes=all` 79/79 and
  `tools/mp_pair.py` 24/24, each under the client lock. Shots: more detail in the armour and crown, the open chest and heart read at
  night, the broken pauldron is gone on screen.

### C90 (2026-12-19) Coordinator: animation quality bar, client lock, first Hollow King music
- `docs/ANIMATION_QUALITY.md`: the bar every flagship clip must pass (Ashraf: he watches small details such as the knees dropping
  before a jump). Anticipation, weight, overlap, arcs, settle, idle life, readable telegraphs, timing equal to the JSON windups; how a
  session proves it (in-game reel, slow-motion pass, `ANIMATION_REVIEW.md`); a sound list per boss (`docs/sounds/<boss>_SOUNDS.md`,
  no sounds generated); and the machine-wide one-client lock (`mkdir C:\Users\Ashraf\Desktop\.encounter_client_lock`).
  Why: two sessions' clients overlapped three times on 19 Dec (shared `runs/client/encounter_models`, shared window titles).
- `docs/music/HOLLOW_KING_PROMPTS.md`: one shared D-minor motif, prompts for 7 pieces. `docs/music/incoming/`: the 4 short pieces
  made with ElevenLabs Music v2.5 (intro 12 s, court and hollow stingers 8 s, victory 20 s; 720 credits; `manifest.md`). The three
  phase loops come from Ashraf (Google's music tool). Not wired in yet: open item 10 (d).
- `.gitignore`: `__pycache__/`.
- Verified 0.5 on main at 6a30765: `cleanTest test runGameTestServer` 147 JUnit, 66/66 GameTests.

### C91 (2026-12-19) `on_death`: commands when a boss dies (the King's braziers go out after a kill, D100)
- **Files:** `boss/BossDefinition.java` (`onDeath`, codec `on_death`; a 0.5 constructor without it kept), `boss/BossFight.java`
  (`runCommands`, shared with `on_reset`, positioned at home), `boss/BossEntity.java` (`die` runs it), `hollow_king.json`,
  `docs/boss.schema.json`, `docs/BOSS_JSON.md`, `docs/AI_BOSS_PROMPT.md`, D100.
- **What:** a top-level command list run as the boss, positioned at its home, the moment it dies; `execute at @s` reaches where it fell.
  At home because he can die up to 1.5 x the reset radius away and the King's brazier `fill` reaches 30 blocks. The King's puts the
  braziers out and sends soul particles up where he fell.
- **Verified:** GameTest `onDeathCommandsRunAtHomeWhenTheBossDies` (it dies 2 blocks from home; the block appears at home); the throne
  hall GameTest now lights, kills and finds all ten braziers cold; both fail with the call removed. Real client: "his braziers went
  out with him" PASS (lit 0, cold 10).

### C92 (2026-12-19) The teleport marks where he lands (D101)
- **Files:** `boss/ability/AbilityType.java` (`teleportDestination`, used by the warning and the jump), `client/DevKingLab.java`.
- **What:** during the whole warning a ring of blue fire and rising portal particles 2.5 blocks behind the target, following it, and a
  low teleport sound there when the warning starts.
- **Verified:** GameTest `theTeleportLandsOnItsMark` (he lands within 0.1 of the mark); real-client shot `king_teleport_mark`: the ring
  reads clearly behind the player in the dark hall.

### C93 (2026-12-19) Warnings on top of rubble (D102)
- **Files:** `boss/ability/AbilityType.java` (`groundY`; rings and the cleave's arc and sweep use it).
- **What:** each point of a ground warning sits on the top of the highest block within 2 of the floor with open space over it.
- **Verified:** GameTest `groundWarningsSitOnTopOfRubble` (stone +1, slab +0.5, open floor 0, inside a pillar 0). Real client: the slam
  ring's flames now show on the rubble block beside him.

### C94 (2026-12-19) Walking into his hall starts the fight at once (D103)
- **Files:** `boss/BossFight.java` (`tickReset`: before a fight the nearest player it can see inside its reset radius, by vanilla's
  combat rules, is its target), `client/DevKingLab.java` (walk-in check at 0.5 s, was 3 s), `docs/BOSS_JSON.md` ("Starting a fight").
- **What and why:** vanilla's target goal checks at random intervals; a player standing in the hall was engaged 10 or more ticks later,
  sometimes seconds.
- **Verified:** GameTest `theKingTakesThePlayerWhoWalksIntoHisHallAtOnce` in the real throne hall (the 5-high test arena hides a 5.6-block
  King's eyes), with a survival test player (vanilla's mock player is always creative): engaged within 1 tick; with the fix removed it
  failed twice (10 and 11 ticks). Real client: walk-in check PASS at 0.5 s.
- **All checks after C91 to C94:** 151 JUnit, 0 failures; 75 GameTests pass; King scene 29/29, `-DencounterScenes=all` 80/80,
  `tools/mp_pair.py` 24/24, each under the client lock. Seen once and not mine: `behemothloadswithitsriganditspartssitonthebody`
  failed one GameTest run ("the front left greave low on the front left leg") and passed every run after.

### C96 (2026-12-19) `theTeleportLandsOnItsMark` was flaky
- **Files:** `gametest/KingArenaGameTests.java`.
- **What:** it failed 1 run in 4 (0.28 blocks off). Two faults: it read the boss's position 8 ticks after the jump, when he may have
  walked; and the pig faced +z, so "behind" it was only 0.5 blocks from the boss (no real jump). Now the pig looks along +x (the mark is
  about 4 blocks away, asserted), and the test records the position on the tick he jumps (more than a block in one tick).
- **Verified:** 5 GameTest runs in a row, all 87 pass.

### C97 (2026-12-19) `/encounter errors` lists boss music problems too (open item 8)
- **Files:** `command/EncounterCommands.java`, `music/BossMusic.java` (javadoc), `gametest/MusicGameTests.java`, `docs/MUSIC.md`.
- **What:** `/encounter errors` now lists boss music files that failed to load or name a missing boss or phase, beside the boss, faction
  and party files, and counts them. `/encounter music errors` stays as the music-only list (D57 left the merge for later).
- **Verified:** GameTest `encounterErrorsListsMusicProblemsToo`: a music file for a boss that does not exist raises the
  `/encounter errors` count by one; `/encounter music errors` still reports it.

### C98 (2026-12-19) Default grip reach 2.5 (D104)
- **Files:** `boss/climb/ClimbDef.java` (codec default and `NONE`), `docs/boss.schema.json`, `docs/BOSS_JSON.md` (example), D104 in
  `docs/VERSION_0.5.md`.
- **What and why:** every shipped boss sets `reach` (2.5 for the King, the Behemoth and the knight; 3.0 for Vaelith), so the 2.0 default
  was the one value nobody used. 2.5 makes a new man-sized boss climb as the shipped ones do. No shipped boss changes.
- **Verified (C96 to C98):** 161 JUnit, 0 failures; all 88 GameTests pass.

### C99 (2026-12-19) Three flaky GameTests: an unticked hall, a blink that kept momentum, a Behemoth that turned
- **Files:** `gametest/KingArenaGameTests.java`, `boss/ability/AbilityType.java` (teleport execute), `gametest/BehemothGameTests.java`
  (`partAt`).
- **`theKingTakesThePlayerWhoWalksIntoHisHallAtOnce`** failed 2 runs in 6 with "engaged never" after the warg and Gravewarden tests
  joined the batch. Cause, from a fuller failure message: the King's `tickCount` was 0 and his chunk was not entity-ticking. The hall
  reaches 30 blocks past the test's 9x9 plot, into chunks that tick only when a neighbouring test happens to load them, and the batch
  layout changed. Not an engagement bug: he can see the survival player, and in play the player's own chunks keep the hall ticking. Now
  the test force-loads the hall's chunks (and unloads them after), and the player walks in once the King has ticked twice in a row, so
  the "within 1 tick" check measures engagement, not chunk loading. The failure message now names the target, line of sight, ticking
  and the players near.
- **`theTeleportLandsOnItsMark`** failed once, 0.1 blocks off on the jump tick itself: the boss kept its walk's momentum through the
  blink and slid off the mark it had shown. A real fault, though small: the teleport now stops its motion and its path on landing.
- **`behemothloadswithitsriganditspartssitonthebody`** (seen before, C94) measured its parts in world axes, assuming the Behemoth still
  faced +z after 4 ticks; it sometimes turns. `partAt` now measures in the boss's own frame (body yaw).
- **Verified:** `runGameTestServer` 10 runs in a row, all 90 pass (before: 5 of 10 runs failed); 164 JUnit, 0 failures.

### C100 (2026-12-19) 0.6 started: the Ironhide Behemoth, on branch `v0.6-beast` (worktree `Encounter-wt/beast`)
- **Files:** `docs/VERSION_0.6.md` (D80 to D85), `docs/ANIMATION_QUALITY.md` (copied from the main checkout, where it was uncommitted).
- **What:** the quadruped flagship asked by Ashraf through the coordinator: a siege beast with a ruined watchtower on its back, and
  a reusable quadruped template. Story, fight, and the reasons are in `VERSION_0.6.md`.
- **Verified:** n/a (planning).

### C101 (2026-12-19) The quadruped kit (`tools/blender/quad_kit.py`, D81)
- **Files:** `tools/blender/quad_kit.py` (new).
- **What:**
  - Two-bone analytic leg IK (knee forward, sideways splay, the foot counter-rotating for the sole's tilt, which turns about the toe
    or the heel).
  - A gait generator: stance at the ground speed; swing on an arc whose z is a Hermite curve landing at the stance speed.
  - Spring chains simulated at 240 Hz, level by level. A stiff axis follows the pose exactly; the acceleration push is clipped to
    ±0.6 of the limit; the clamp is around the pose. Loops settle over three cycles, and a loop's first sample is its settled last.
  - One-shots start from the idle's settled state and blend back.
  - `clear_floor` (head, neck or tail lifted until nothing sinks); `Act.floor` lifts the root (death).
  - `foot_slip`: measured at the ankle while the sole is flat and on the floor.
- **Why:** quadruped legs keyed by hand slide; the knight's tools are biped-only.
- **Verified:** the gates below. Walk slip 0.20 units/s (p90) against 25.5 ground speed, run 1.25 against 70.

### C102 (2026-12-19) The quadruped template, rig contract and gates
- **Files:**
  - new: `tools/blender/quadruped_template.py`;
  - changed: `tools/blender/rig_contract.py` (QUADRUPED "in use"; run gaits; `GROUND_TOLERANCE["run"]`) and `tools/blender/gates.py`
    (`quadruped_gates`: four feet planted in idle/walk/run, ground speeds, gait phase; biped pair correlation skipped when a contract
    has gaits).
- **What:**
  - The skeleton with legs sized from it; a 36-cube blockout; `Params`.
  - Builders for idle, walk (lateral sequence), run (trot), hit, death, rear, and the charge pair (dig in, hindquarters drop, head
    low, explode into a gallop, skid, head shake).
- **Verified:** `make_boss.py quadruped_template`: ALL GATES PASSED (24 bones, 36 cubes, walk 1.84 blocks/s, run 4.81).

### C103 (2026-12-19) Strip renders for judging motion (`make_boss.py --strips`, `--clips`)
- **Files:**
  - new: `tools/blender/blender_strip.py`, `tools/blender/strip_sheet.py`, `tools/blender/seam.py` (which bones break a windup to
    release seam), `tools/blender/sound_cues.py` (footfall and fastest frames per clip);
  - changed: `tools/blender/make_boss.py`, `tools/blender/blender_view.py` (`main()` guarded).
- **What:** filmstrips every 0.1 s per clip from side, front34, back34, top or front, with a floor and block lines, as a labelled sheet.
- **Verified:** sheets for the Behemoth in `docs/models/ironhide_behemoth/`.

### C104 (2026-12-19) The Ironhide Behemoth model and clips (D82)
- **Files:**
  - new: `tools/blender/ironhide_behemoth.py`, `tools/blender/behemoth_clips.py`;
  - shipped (`--ship . --as encounter:ironhide_behemoth`): `assets/encounter/{geo,animations,textures}/entity/ironhide_behemoth*`
    and `data/encounter/encounter/rig/ironhide_behemoth.*`.
- **What:**
  - **Model:** 37 bones, 297 cubes, 16 texels per block, 6.06 blocks tall, with material painters (hide, scute, iron, stone, wood,
    strap, chain, ivory, cloth, flame).
  - **Clips:** 22 (list in D82), every windup authored at its telegraph's length.
- **Verified:**
  - ALL GATES PASSED (walk 1.59 blocks/s, run 4.39).
  - Side and three-quarter strips judged.
  - Problems fixed on the way:
    - the head and tusks sank up to 27 units into the floor in the stomp, roar and charge (fixed by `clear_floor`);
    - seams of 3 to 8 degrees from springs pushed on axes they do not simulate;
    - a 0.64 degree loop seam;
    - the palette was too dark (hide lightened, scutes cooled for contrast).

### C105 (2026-12-19) The run base loop (`animations.run`, `run_speed`, D80)
- **Files:** `boss/AnimationsDef.java` (two fields, `runAbove` with hysteresis), `boss/BossAnimator.java` (server and client choose
  run/walk/idle; `tick` public for GameTests), `boss/BossEntity.java` (synced base string `idle|walk|walkSpeed|run|runSpeed`),
  `docs/BOSS_JSON.md`, `docs/boss.schema.json`.
- **Verified:** GameTest `itRunsWhenFastWalksWhenSlowAndIdlesStill` (5 b/s runs, 2.9 keeps running, 2 walks, 3.1 keeps walking, 0 idles);
  JUnit `runThresholdHasHysteresis`. Seen in the real client: not yet (the reel replaces the base loops; the fight lab shows a charge, not a run).

### C106 (2026-12-19) The Behemoth fight (D83, D84)
- **Files:** `data/encounter/encounter/boss/ironhide_behemoth.json` (new), `src/test/.../BehemothDataTest.java` (new, 4 tests),
  `gametest/BehemothGameTests.java` (new, 5 GameTests).
- **What:** three phases (siege, rampage, unbound), 12 parts, 13 grips, loot, and `on_reset` that removes the speed and armour
  modifiers.
- **Found:**
  - `on_break_command` damage is swallowed by hurt cooldown frames, so anchors strip 3 armour each instead;
  - part hp counts the raw hit (D84);
  - shockwave telegraphs were raised to 24 ticks and a 4-tick shockwave follow-up was removed (unfair to jump).
- **Verified:** `./gradlew cleanTest test runGameTestServer` green: 151 JUnit (0 failures), all 66 required GameTests passed.

### C107 (2026-12-19) In-game reel of every Behemoth clip (D85)
- **Files:**
  - new: `tools/blender/ingame_reel/build_reel_quad.py`;
  - changed: `tools/blender/ingame_reel/process.py` (boss id, phases, crop, slow-motion and take labels from `reel.json`; the Hollow
    King's run is unchanged by default) and `reel.init.gradle` (`-DreelWorld`).
- **What:**
  - A 137.7 s loop: every clip twice ("take 1/2"), a three-quarter side view, then every attack at x0.4.
  - Recorded with the client lock (taken 02:30, released 02:37), in a temporary `runs/client/saves/BehemothReel` world, with the model
    override in the worktree's `runs/client/encounter_models`.
- **Verified:** see the next entries (review).

### C108 (2026-12-19) Sounds list
- **Files:** `docs/sounds/ironhide_behemoth_SOUNDS.md`.
- **What:** every sound with its clip, its frame (measured by `sound_cues.py`), an event id and a vanilla stand-in.
- **Verified:** frames from the exported clips: walk lands at 7/15/22/30 in lateral order; run lands in diagonal pairs at 7 and 15.

### C109 (2026-12-19) Animation review, round 1, and the fixes
- **Files:**
  - `tools/blender/behemoth_clips.py` (stomp, tail_sweep, gore);
  - `tools/blender/quadruped_template.py` (`charge_acts`);
  - `docs/models/ironhide_behemoth/ANIMATION_REVIEW.md`;
  - `ingame_strips_round1_*.jpg`, `..._contact_sheet_round1.jpg`.
- **What:** I judged every clip from frames of the in-game recording.
  - Kept: stomp windup, both phase enters, roar, death, walk and run.
  - Fixed:
    - **charge coil:** body pitch -11, rump down 8, head 26; the release's first surge doubled.
    - **tail sweep:** the hindquarters swing 26 degrees, past centre on the release.
    - **gore:** the head cocks to 30 / 14 and hooks to -36 / -20.
    - **stomp crash:** 0.10 s -> 0.14 s, eased in.
- **Why:** the brief asks for fixes before the re-record. All four read weakly from the fight's usual 3/4 front view.

### C110 (2026-12-19) Model polish: 297 -> 354 cubes
- **Files:** `tools/blender/ironhide_behemoth.py`, the shipped geo, animation and texture (`make_boss.py --ship`).
- **What:**
  - bevels on the rump and shoulder edges;
  - a belly sag and a brisket;
  - neck folds and the dewlap;
  - a heavier head: cranium dome, jowls, temples, muzzle cheeks;
  - proud stones and moss drips on the tower;
  - a fringe on the saddle blanket.
  - Bone pivots are unchanged, so parts, grips and tests are unaffected.
- **Verified:**
  - all gates pass: 37 bones, 354 cubes, 6.06 x 2.98 blocks;
  - `cleanTest test runGameTestServer` green: 66 GameTests;
  - preview and filmstrips re-rendered into `docs/models/ironhide_behemoth/`.

### C111 (2026-12-19) Re-record and review, round 2
- **Files:**
  - `docs/models/ironhide_behemoth/ironhide_behemoth_clips_ingame.mp4` (172 s, re-encoded at crf 25 to 16 MB, like the King's);
  - `ironhide_behemoth_clips_contact_sheet.jpg`;
  - `ingame_strips_round2_fixed.jpg`;
  - the round 2 section of `ANIMATION_REVIEW.md`.
- **What:** the same reel with the fixed clips and the polished model.
  - Loop measured 137.70 s against 137.69 s.
  - The tail sweep, gore and stomp now read. The charge coil is better but still modest from the front 3/4 (foreshortened), so it
    is left as it is and the reason is written in the review.
- **Lock note:** one slip. At 02:48 I started a client in the same step as the lock check, while the Hollow King session held the
  lock. I killed it within about 40 s, told the coordinator, and since then I take the lock in its own step. The re-record itself ran
  under the lock (02:56 to 03:03).
- **Tooling:** `tools/blender/README.md` now lists `quad_kit.py`, the quadruped template, the Behemoth scripts, the strip tools,
  `seam.py`, `sound_cues.py` and `ingame_reel/`. The quadruped rig contract is marked in use.

### C112 (2026-12-19) The fight lab in the real client: 14/14, and the fight video
- **Files:**
  - `src/main/java/com/ashraf/encounter/client/DevBehemothLab.java`: camera, climb, clicks, toasts;
  - `docs/models/ironhide_behemoth/ironhide_behemoth_fight.mp4`, `..._fight_contact_sheet.jpg`, `ingame_fight_*.jpg`;
  - `docs/VERSION_0.6.md` (D85 results).
- **What:** 4 runs, each under the client lock, released as each client exited.
  1. Run 1: the attacks, phases and death passed, but the grab failed and so did the anchor (never reached). The camera was behind the
     player and the death was cut short.
  2. Run 2: the diagnostics showed `onGround true` at the use press, so the jump never happened. Vanilla gives movement keys only to
     the camera entity, and the climb was on the Marker camera. The framing was moved: player home at (0.5, -2.5), camera at the
     front-left 3/4.
  3. Run 3: climb on the player's own third-person camera. 14/14, but the first-person clicks on the tower showed only a wall of hide.
  4. Run 4: the clicks stay in third person; advancement toasts are off for the death (`announceAdvancements` false, toasts cleared).
     14/14 pass.
- **Video:** 55 s with a title card and a caption per beat (siege gore / stomp / tail sweep / charge, climb, anchor tear,
  rampage enter / charge / roar, unbound enter / shake / gore, death). Cut from the gdigrab recording, with times from the log.
- **Known, kept:** the charge runs out of the static wide frame (the camera does not follow); the dash itself is real movement.

### C113 (2026-12-19) Coordinator review: contrast, anticipation, a 6-segment tail, a closer fight video
- **Files:**
  - `tools/blender/ironhide_behemoth.py`: palette, hooves, belly and face tones, ember anchor seats, the tail;
  - `tools/blender/behemoth_clips.py`: 6-segment tail poses, the sweep arc, the gore counter-twist;
  - `tools/blender/quadruped_template.py`: up to 6 tail segments, the charge coil, rock, splay, stretch;
  - `tools/blender/rig_contract.py` (optional `tail_5`, `tail_6`);
  - `tools/blender/quad_kit.py` (6-segment clearance group);
  - `DevBehemothLab.java`: fov 30 lens, a side pass, a night beat;
  - the shipped model files;
  - `docs/models/ironhide_behemoth/*`.
- **Why:** the coordinator's review of the preview and side strips.
  1. The beast was one dark mass and would be a blob at range and at night.
  2. The charge windup barely changed over 1.5 s from the side.
  3. The tail read as a short stick.
  - Later notes from the coordinator: the camera was too far (the beast was about a third of the frame); it wanted a side pass for
    charge, stomp and tail sweep, and asked what the white specks are (the grip glints, kept white; the anchors now glow ember).
- **What:** details in `ANIMATION_REVIEW.md`, round 3.
  - Model: 39 bones, 372 cubes; the tail has 6 segments of 9 units, tapers, and has the club on `tail_6`; ember `brand` seats on
    the four anchors (glowmask on `back`).
  - Charge: dig in and splay, rump sinks, head low, a two-rock pre-load, tail up, a stretched first release frame.
- **Verified:**
  - all gates pass; the template also passes with 4 segments;
  - `cleanTest test runGameTestServer` green (151 JUnit, 66 GameTests);
  - fight lab run 6: 17/17 RESULT lines pass (the side pass adds 3); lock taken at 03:47:53 and released at 03:49:44;
  - new `ironhide_behemoth_fight.mp4` (67 s, captioned, a long lens, a side pass, a night beat);
  - the reel was re-recorded with the new clips: lock held 03:50:28 to 03:56:24; loop measured 137.70 s against 137.69 s;
    `ironhide_behemoth_clips_ingame.mp4` and the contact sheet replaced.
- **Known:** the ember seats read as small warm points at the fight's distance by night, visible but not loud. A bigger seat or a
  pulse would need either more cubes on the anchors or renderer work; left for review.

### C114 (2026-12-19) Merged `main` (0.5, 3d6ae00) into `v0.6-beast`
- **Conflicts, both sides kept:**
  - `BossAnimator`/`BossEntity`: the run loop (D80) and a phase's own idle/walk (D77) together. ANIM_BASE stays
    `idle|walk|walkSpeed|run|runSpeed`, built from the phase clips by `refreshAnimBase`; `HIDDEN_BONES` kept.
  - `DevShots`: both the `king` and `behemoth` scenes.
  - `process.py`: main's King reel cutter kept as is; the Behemoth's version is now `ingame_reel/process_quad.py` (the README,
    `build_reel_quad.py` and VERSION_0.6 now point there).
  - `tools/blender/README.md`: main's King row with the quadruped rows.
  - CHANGE.md: main's C76 to C90 and this branch's C100 to C113; the state block and open work carry both.
- **Verified:**
  - `cleanTest test runGameTestServer`: EXIT 0, 151 JUnit with 0 failures, all 71 GameTests pass;
  - real client, Behemoth lab: 17/17 (lock 04:05:23 to 04:07:05);
  - real client, King lab: 28/28 (lock 04:07:08 to 04:09:04).

### C115 (2026-12-19) `docs/TEMPLATES.md`: a new boss from a template (biped, quadruped, winged)
- **Files:** `docs/TEMPLATES.md` (new).
- **What:**
  - The steps all three bodies share: copy a script, change it, gates and strips, `--install` for hot reload, `--ship`,
    the boss JSON, tests, the in-game reel, the sounds list.
  - Per template: what to change (proportions, armour, colours, gait and ability timing, size) and where.
  - Worked examples: the Ash Warg and the Ironhide Behemoth for the quadruped, the Hollow King for the biped. An honest
    note: the King follows the biped contract but does not import shared clip builders.
  - A stub section for the winged template, which the dragon session fills in.
  - How long the Warg took.
- **Why:** the coordinator's task. The templates are what map makers get, so they must be documented as templates.

### C116 (2026-12-19) The Ash Warg: the quadruped template's second beast (D86)
- **Files:**
  - `tools/blender/ash_warg.py` (new: model, styles, `Params`, pounce and howl, `REEL`);
  - the shipped model files `assets/encounter/{geo,animations,textures}/entity/ash_warg*` and
    `data/encounter/encounter/rig/ash_warg.*`;
  - `data/encounter/encounter/boss/ash_warg.json`;
  - `src/test/.../boss/WargDataTest.java`;
  - `src/main/.../gametest/WargGameTests.java`;
  - `docs/models/ash_warg/` (gates, silhouette, preview, strips, in-game reel, contact sheet, still, `ANIMATION_REVIEW.md`);
  - `docs/sounds/ash_warg_SOUNDS.md`.

  Template and tools:
  - `tools/blender/quadruped_template.py`: `Params.size`;
  - `tools/blender/ingame_reel/build_reel_quad.py`: takes the model as an argument and reads its `REEL`; the default crop is
    the one the last Behemoth reel used;
  - `tools/blender/README.md`;
  - `tools/blender/rig_contract.py` (status line).
- **What:**
  - 24 bones and 83 cubes; 2.9 blocks tall to the ear tips; walk 2.05 and run 8.36 blocks/s; all gates pass.
  - Clips: idle, walk, run, hit and death from the template; pounce and howl pairs of its own; `phase_enter` is the howl.
  - Fight: hunt (pounce: `leap` at the target, telegraph 16; howl: slowness) and frenzy at 40 % (30 % faster; the howl
    summons 2 wolves, at most twice). `on_reset` removes the speed modifier.
- **Review:** two rounds, in `docs/models/ash_warg/ANIMATION_REVIEW.md`.
  - Palette raised.
  - The death gap fixed through the template (`Params.size`) and a waist cube.
  - The launch flattened.
  - The crouch deepened after the first in-game take.
- **Verified:**
  - gates pass for the Warg, the Behemoth and the template. The Behemoth's export is byte-identical to the shipped files after
    the template change, and the reel builder reproduces its `reel.json` segments;
  - `cleanTest test runGameTestServer` green: 153 JUnit, 73/73 GameTests;
  - in-game reel recorded twice under the client lock (04:30:15 to 04:33:46 and 04:41:14 to 04:44:35); the loop measured
    66.75 s against 66.75 s;
  - `ash_warg_clips_ingame.mp4`, 82.5 s.
- **Time:** about 40 minutes (04:10 to 04:48), including 6 minutes waiting for the lock. See `docs/TEMPLATES.md`.

### C130 (2026-12-19) The biped kit and the biped template's clip builders (D87)
- **Files:**
  - `tools/blender/biped_kit.py` (new);
  - `tools/blender/hollow_king.py` (19 helpers moved out to the kit, now imported);
  - `tools/blender/biped_template.py` (the 0.6 builders appended: `Params`, `dip`, `idle_act`, `walk_act`, `flinch`, `hit_act`,
    `death_act`, `strike_acts`);
  - `tools/blender/rig_contract.py` (status), `tools/blender/README.md`;
  - `tools/blender/ingame_reel/build_reel_quad.py` (base clips the model lacks are skipped: a biped has no run).
- **What:**
  - The kit: poses, tracks, layers, flat feet, foot lock, overlap for any bone, `Spring` + `spring_sim` (upper and lower
    limits), `Act`, `bake()`, `spring_base()`.
  - The builders: a stance pose and `Params` in, clips out, with breathing, weight shift, glance, planted feet, hip sway,
    anticipation, the held tell, contact on the seam, follow-through and settle built in.
- **Verified:** the Hollow King's export (geo, animation, texture, glowmask) is byte-identical to the shipped files; the blockout
  knight's export is byte-identical.

### C131 (2026-12-19) The Ash Warg: a howl that is not stiff, a ruff that is not a box
- **Files:** `tools/blender/ash_warg.py`; the shipped warg model files; `docs/models/ash_warg/` (reel, contact sheet, strips,
  preview, gates, `ash_warg_howl_ingame.jpg`, `ANIMATION_REVIEW.md` round 3); `docs/TEMPLATES.md`, `tools/blender/README.md`
  (cube count).
- **What:**
  - Howl release: the neck leads the throw-back, the head follows and overshoots, then settles. The neck rises through the
    hold (the howl swells) and sways slowly, the head countering.
  - Ruff: a 15x15 core with three flared tufts a side and one on top, instead of a 17x17 slab and 2-wide flaps. 89 cubes.
- **Verified:** gates pass. In-game reel re-recorded under the lock (05:27:06 to 05:30:11; the loop measured 66.75 s against
  66.75 s).

### C132 (2026-12-19) The Gravewarden: the biped template's second boss (D87)
- **Files:**
  - `tools/blender/gravewarden.py` (new);
  - the shipped model files `assets/encounter/{geo,animations,textures}/entity/gravewarden*` and
    `data/encounter/encounter/rig/gravewarden.*`;
  - `data/encounter/encounter/boss/gravewarden.json`;
  - `src/test/.../boss/GravewardenDataTest.java`;
  - `src/main/.../gametest/GravewardenGameTests.java`;
  - `docs/models/gravewarden/` (gates, silhouette, preview, strips, in-game reel, contact sheet, still, `ANIMATION_REVIEW.md`);
  - `docs/sounds/gravewarden_SOUNDS.md`;
  - `docs/TEMPLATES.md` (the biped section rewritten around the kit and the builders, a what-to-change table, the Gravewarden as
    worked example 1, its timeline).
- **What:**
  - 21 bones and 47 cubes; 4 blocks tall; walk 2.78 blocks/s.
  - Key poses solved with `pose_solver.py`.
  - Every clip from the builders; springs on the two loincloths and the jaw; the halberd's head trails the arms.
  - Fight: watch (sweep = `cleave` 180 degrees, telegraph 20; chop = `shockwave`, telegraph 24), then risen at 50 % (20 % faster;
    the chop also raises 2 skeletons, at most twice). `on_reset` removes the speed modifier.
- **Review:** two rounds in its `ANIMATION_REVIEW.md`.
  - The skull floated.
  - The left grip moved to the butt for the attacks.
  - The sweep's tell was lifted where the player can see it.
  - The back loincloth was dead still: the data test caught it, and `Spring.lo` was added.
- **Verified:**
  - all gates pass;
  - `cleanTest test runGameTestServer`: 156 JUnit with 0 failures, 75/75 GameTests;
  - in-game reel take 2 (lock 05:15:39 to 05:18:36), loop measured 64.15 s against 64.15 s. Take 1 (05:08:11 to 05:10:34)
    started too late to hold a full loop.
- **Time:** 33 minutes from the task to a documented boss (04:50 to 05:23), the kit included; see `docs/TEMPLATES.md`.

### C133 (2026-12-19) Merge of main 0.7 (8a5f830) into `v0.6-warg`
- The only conflicts were in CHANGE.md: the state block keeps main's Vaelith line and this branch's templates line, and both
  sides' entries are kept (C130 to C132 here, C95 from main).
- `docs/TEMPLATES.md` merged without conflict: main's winged section (in place of this branch's stub) and this branch's biped
  section. `tools/blender/rig_contract.py`: main's FLYER entry, this branch's BIPED status line.
- Open work item 12 no longer says the winged section waits for the dragon session.
- Verified: `cleanTest test runGameTestServer` 164 JUnit with 0 failures, 89/89 GameTests.

### C134 (2026-12-19) The Gravewarden: an arc on the chop, and a warden's look (coordinator's review)
- **Files:** `tools/blender/biped_template.py` (`strike_acts(strike=...)`: in-between keys on the strike); `tools/blender/gravewarden.py`;
  the shipped gravewarden model files; `GravewardenDataTest` (the cloak is checked too); `docs/models/gravewarden/` (reel, contact
  sheet, strips, preview, gates, still, `gravewarden_chop_ingame.jpg`, `ANIMATION_REVIEW.md` round 3); `docs/TEMPLATES.md`,
  `docs/VERSION_0.6.md`, `tools/blender/README.md`.
- **What:**
  - The chop passes through a solved downswing pose (`CHOP_ARC`, the halberd out ahead at head height): 4 frames from overhead
    to the ground, an arc instead of a cut. The template default (no `strike`) is unchanged: the King and the knight do not use it.
  - The look: an open helm with cheek guards and a crown of 7 nails; a tattered grave-cloak (`cape`) on a spring; rusted scraps
    (a broken right pauldron, a lame, a tasset, a vambrace); soul-glow in the eye sockets; a crescent halberd blade with horns, a
    hooked back spike and a longer point. 22 bones, 66 cubes, all gates pass.
- **Verified:** in-game reel take 3 (lock 05:39:20 to 05:42:19; the loop measured 64.15 s against 64.15 s); the Hollow King's
  export still byte-identical; `cleanTest test runGameTestServer` 164 JUnit with 0 failures, 89/89 GameTests.

### C135 (2026-12-19) The 0.7 showcase video: lab `showcase`, five bosses, music from the incoming pieces
- **Files:** new `src/main/java/com/ashraf/encounter/client/DevShowcase.java` (dev only, `-DencounterScenes=showcase`, not in
  `all`), one line in `DevShots.java`; new `tools/blender/ingame_reel/showcase_edit.py`; new `docs/showcase/`
  (`encounter_0.7_showcase.mp4`, `contact_sheet.jpg`, `night_ash_warg.jpg`, `night_gravewarden.jpg`).
- **What:** one run of the real client films all five bosses with the shipped boss files (their own ability choice calmed,
  the real abilities forced on cue, as the fight labs do):
  - the Hollow King in his throne hall (placed as `/encounter arena` does): intro dolly and orbit, the walk-in that lights the
    braziers, cleave, leap and slam, the court (phase change), the beam, the hollow (phase change), two hits on the open heart,
    then Kingsfall;
  - the Ash Warg at night: intro, howl, pounce, frenzy (phase change), pounce;
  - the Gravewarden at night: intro, sweep, chop and its shockwave, risen (phase change), the chop that raises skeletons;
  - the Ironhide Behemoth: intro, gore, stomp, tail sweep, a charge filmed from the side, rampage (phase change), then a real
    climb with the player's keys (jump, use, forward) and attack clicks on a tower anchor;
  - Vaelith: perched, take-off, dive, breath, crash dive, two hits on the open core, the storm (phase change), lightning, then
    killed in the air.
  The camera is a client `Marker` set every tick with its old position and rotation kept, so the renderer interpolates and
  dollies and orbits are smooth (the labs' `moveTo` snaps at 20 Hz). Long lenses (fov 32 to 40), low eyes (0.5 to 1.6 blocks),
  slow orbits. Brightness "Bright" for the run, so the night beats read. Each beat logs `[Show] CUE <name> <epoch ms>`; a 1 s
  black mark at the start ties the log to the recording, and `showcase_edit.py` cuts every beat from it.
- **The video:** 143 s at 1280x720, 30 fps. Title cards and captions are in the reel style (Consolas, yellow captions bottom
  left, boss and phase bottom right). The music is the existing pieces in `docs/music/incoming/`, mixed with ffmpeg and no
  new generation: `king_intro` under the opening, a stinger at each of the six phase changes (`king_court_enter` and
  `king_hollow_enter` in turn, faded after 8 s), and `king_victory` over the last 20 s. Between them there is no game sound
  (gdigrab records no audio).
- **Why these choices:** recording a single run keeps every boss in the same world and light. The edit is driven by the
  cues, so a retake needs no hand timing. Only the King has music, so his pieces carry the whole reel.
- **Verified:** take 2 under the lock (05:58 to 06:02:13), all `[Show] RESULT` lines pass: the King on his throne, the heart
  struck twice (13.0 each), climbed the Behemoth (grip 11), the core struck twice (13.0 each), flying before the air death
  (6.93 blocks up). Take 1 (lock about 05:55 to 05:57:25) crashed at the Behemoth climb: the client boss has no definition
  object. Fixed by reading `BossRegistry` instead.
- **Open:** in the Hollow King's slam shot a pillar covers the left third of the frame; it is kept, since a retake was not
  worth another lock slot. Red heart particles show above some bosses when they are forced or struck; their source was not
  looked into.

### C136 (2026-12-19) Night checks: the Ash Warg's cinders and the Gravewarden's soul-glow, in game
- **Files:** `docs/showcase/night_ash_warg.jpg`, `docs/showcase/night_gravewarden.jpg`; open work item 12.
- **Ash Warg at night (time 18000):** the cinder particles read clearly on and around the body, also at default brightness
  (take 1). The body itself is dark grey with no glow of its own: at default brightness it almost disappears against the
  night sky, and only the cinders mark it; at "Bright" its outline reads. The ember eye is a pixel or two at fight distance.
- **Gravewarden at night:** the eye sockets and the chest glow green and read at default brightness. The soul-fire particles
  (blue) read strongly, most of all on the phase change. The bone body stays readable; the dark cloak and the halberd shaft
  are lost against the sky.

### C137 (2026-12-19) Showcase review: the hearts, the white blob and the black frames (coordinator)
- **Hearts above the bosses:** not shipped code. The dev labs' `DevBossTechLab.calm()` replaced every phase's abilities with a
  dummy `heal` of 0, and after a phase change the boss picks it; the heal telegraph sends `ParticleTypes.HEART`. It is now an
  empty `command` ability, whose telegraph shows nothing. No shipped boss has a `heal` ability. Vanilla `DAMAGE_INDICATOR`
  hearts still show where the player really strikes (the King's heart, Vaelith's core): that is vanilla's melee feedback.
- **The white blob (about 1:10):** it is the Gravewarden's sweep, not the Warg. The cleave ability's vanilla `SWEEP_ATTACK`
  particles land on the player, and the camera stood right beside the player with a long lens. The camera now films from the
  far side (`DevShowcase`).
- **The black frames (one before "Perched" and around every card):** not a cut gap. Every title card faded in from black
  and out to black over 0.4 s. The cards are now hard cuts, as in the reel (`showcase_edit.py`). After the fix, no frame of
  the video has a mean luma under 3.
- **Verified:** take 3 under the lock (about 06:10 to 06:13:36), with all `[Show] RESULT` lines passing; the re-cut video's
  contact sheet shows no hearts at any phase change. `test` 164 JUnit, 0 failures.

### C138 (2026-12-19) Night boost: the Warg's ember seams and eyes, the Gravewarden's hem and shaft bands
- **Files:** `tools/blender/ash_warg.py`, `tools/blender/gravewarden.py` (`glow_bones` adds `cape` and `right_item`); the
  shipped geo, rig, texture and glowmask files of both (`make_boss.py --ship`, all gates pass); the animations are unchanged.
- **What:** the Warg gets a cinder seam along each flank (chest 12 long, loins 16 long), and its eyes are 2 wide and sit
  out of the brow's shade. The Gravewarden gets a soul-lit hem under the cloak and soul bands at both ends of the halberd
  shaft (by the butt cap and below the head).
- **Verified:** in the showcase take 3 (`docs/showcase/night_*.jpg`) both seams read as lit lines on the Warg's flanks at
  night, and the shaft bands and hem show where the dark wood and cloth used to vanish.

### C139 (2026-12-19) The Warg and the Gravewarden read at night at default brightness (branch `v0.6-night`)
- **Files:** `tools/blender/ash_warg.py`, `tools/blender/gravewarden.py`, their shipped geo, rig, texture and glowmask files
  (`make_boss.py --ship`, all gates pass: Warg 97 cubes, Gravewarden 72; the animations are unchanged); `DevShowcase.nightCheck`
  and a `nightcheck` scene in `DevShots` (dev only); `docs/showcase/night_default_{side_6,side_12,front_12}.jpg`.
- **What:**
  - Warg: the flank seams are 2 tall, with a seam down each haunch and a crack down each shoulder; the eyes are 2 x 2.
  - Gravewarden: the cloak hem is 2 tall, with faint glowing edges down both sides of the cloak; there is a faint soul rim
    round the skull under the helm; the shaft bands are 2 deep. The rim and edges use a new `soulrim` style, a glow
    palette about a third as bright as `soul`, so they outline him without competing with the weak point.
- **Why:** C138's boost read only at "Bright"; most players play at default (gamma 0.5).
- **Verified:** `-DencounterScenes=nightcheck` under the lock (06:18 to 06:18:48, then 06:19 to 06:19:36 after moving the
  Gravewarden off the Warg's line). At midnight and default brightness, both read from 6 and 12 blocks, side and front: the
  Warg's seams trace its flank and its eyes show from the front; the Gravewarden's outline (cloak edges, rim, shaft bands,
  hem) is clear. Not seen: in the rain, in a forest, or in the Nether.

### C140 (2026-12-19) The flagships at night at default brightness; the Behemoth gets a face (branch `v0.6-night2`)
- **Files:** `tools/blender/ironhide_behemoth.py` (two face painters, `ember_crack` and `ember_nostrils`); the shipped
  `ironhide_behemoth.png` and `_glowmask.png` only. The geo, rig and animation files are byte-identical. A new dev scene,
  `DevShowcase.nightCheckFlagships` (`-DencounterScenes=nightcheck2`). Stills: `docs/showcase/night_default_flagships.jpg`
  and `night_default_behemoth_front.jpg`.
- **The check:** each flagship alone on open ground at midnight, gamma 0.5 (the default), AI off so it holds its facing;
  side views at 6 and 12 blocks, front at 12. Then the King in his hall at night, engaged so the braziers burn, from the nave
  (12 blocks) and the throne steps (6).
  - **Ironhide Behemoth:** the anchor seats, the goad brand and the tower top read well from the side. From the front, the
    way a charge comes, nothing glowed: the eyes are on the sides of the head. **Boosted:** a glowing crack painted across
    the ramming plate and ember-lit nostrils, on existing faces. Re-checked: the front now shows both from 12 blocks.
  - **Vaelith:** reads from every view (glowing scale flecks, membrane veins, and the core from the front). Not changed.
  - **The Hollow King:** reads from the front (the cage and core glow, the eye slit) and in his hall at night. From the side
    on open ground he is dim, since his glow faces forward. He lives indoors, so this is not changed; noted as open.
- **Verified:** `nightcheck2` under the lock three times (released 06:22:31, 06:25:39, 06:26:55): the first run was the
  survey, the second showed the boost but the Behemoth had turned away, and the third ran with AI off. `make_boss --ship`:
  all gates pass (39 bones, 372 cubes). `test runGameTestServer`: 164 JUnit, 0 failures; 90/90 GameTests.

### C95 (2026-12-19) Coordinator: 0.7 lands on main with the Warg and the templates guide
- main fast-forwarded to `v0.7-dragon` (386522a, which already held main b709138), then `v0.6-warg` (4d6bff6) merged in. The only
  conflict was CHANGE.md's state block; both lines are kept.
- `docs/TEMPLATES_WINGED.md` (the dragon session's winged section) is now the winged section of `docs/TEMPLATES.md`, and the file is
  removed, as its note asked. The template table names `winged_template.py` and Vaelith.
- Decision ids made unique: the Hollow King follow-ups (C91 to C94) had taken D91 to D94, which the dragon session also used (its
  range was D90 to D99). The King's four are renumbered **D100 to D103** (on_death D100, the teleport's landing mark D101, warnings
  on rubble D102, instant engagement D103) in VERSION_0.5.md, CHANGE.md C91 to C94, and the code comments and tests that cite them.
  The dragon's D90 to D99 are unchanged. The commit message of b709138 still says D91 to D94.
- `mod_version` 0.5.0 to 0.7.0 (0.6 and 0.7 had not bumped it).
- Verified twice on main: `cleanTest test runGameTestServer` 161 JUnit, 87/87 GameTests.
- Flaky: `theTeleportLandsOnItsMark` (C92) failed once in 4 dragon-branch runs (landed 0.28 blocks off). Open work.

### C100a (2026-12-19) Coordinator: brain map after 0.7
- `docs/brain_map/index.html` and the artifact (version 1797657468-0a29): versions as built (0.5 the Hollow King, 0.6 the Behemoth plus
  the template proofs, 0.7 Vaelith, 0.8 quests in progress; PvP moves to 0.9 with the editors); new ideas b16 to b20, q2, q7; open
  questions are now the King's phase loops and the boss sounds.

## Open work (keep this list current)

0. (done in C21) ability `max_uses` and phase `on_enter`.
0a. (done in C24) two-player rig. Still open: 3+ players, dedicated server, lag.
0b. (done in C27 to C29) 0.3 party screen, XP and perks. Still open from 0.3: a dedicated server with real clients; 3+ real players; aura and orb perks with real players (GameTests only); Tab completion in the name box not driven by the harness; the level-up title not seen on screen; a progression file with a bad perk now counts as failed and is not used, and that path has no automated test (needs a datapack in a test world).
0c. 0.4 (`docs/VERSION_0.4.md`, decisions D30 on): quests should grant party XP through `PartyProgress.grant(server, partyId, amount, reason)`.

1. (done in C17) aiming at hitbox parts with a real crosshair.
2. IntelliJ: confirm Gradle sync and the generated run configs inside the IDE (C14: opened, sync not confirmed).
3. (done in C19) AI authoring schema and guide.
4. Model provider abstraction (GeckoLib first, client-side proxy of other mods' mobs second; C9). The hot-reload spike is done (C18). Next: a read-only animation timeline viewer, then keyframe editing that writes into `encounter_models`.
5. Later versions (designed, not built): alignment/faction points (kill entities to gain or lose points), parties, quests and quest boards, GUI editors, in-game model and animation editor, the 20 to 25 Blender-made bosses (scripted Blender pipeline, same as WMD and Fantasia).
6. Keep the brain map (`docs/brain_map/index.html` and the artifact) in step with what is built.
7. Boss pipeline (C40 to C42): the code it needed is built (C43 to C55: glow layer, clips, walk speed, night shots). The first
   flagship is built and shipped (the Hollow King, C70 to C74; `make_boss.py --ship` copies the server rig, D41); the fight uses it
   (C87). Still open: motion judged from stills only; more sculpting (cubes) and texel density, close-up climbing shots are coarse.
9. Boss tech (C43 to C56): (parts logic moved out in C56.) A flying boss in the real client (needs a flyer model). Logout while climbing with a real disconnect. Grip reach
   from a standing jump is tight with the default 2.0 (the knight uses 2.5, C56); consider a larger default.
   Vanilla's third-person camera can still enter a huge boss when the player stands against it (vanilla ignores entities).
11. Ironhide Behemoth (0.6): the sound events in `docs/sounds/ironhide_behemoth_SOUNDS.md` are listed only, not made; `hit` is a
   small flinch; at night at default brightness the anchor seats read from the side, and the front has a glowing crack and
   nostrils since C140. The Hollow King is dim from the side outdoors at night (his glow faces forward; C140, not changed);
   a following camera for the charge in the lab.
12. Ash Warg (C116, C131): sounds listed only. Night checked (C136); ember seams and brighter eyes added (C138). Gravewarden
   (C132): sounds listed only. Night checked (C136); a soul-lit hem and shaft bands added (C138). Readable at default brightness
   since C139 (checked at midnight on open ground, not in rain or forest).
8. Boss music (C60 to C64, `docs/MUSIC.md`): `/encounter errors` lists music problems since C97. Open: a dedicated server and two real
   players; the flagship's own tracks (0.5).
10. Hollow King (C80 to C94): (a) `on_death` (C91), (b) the teleport's landing mark (C92), (c) warnings on top of rubble (C93) and
    (e) instant engagement (C94) are done. Open: (d) his real music (D65; the coordinator wires it). (f) Not tested: a dedicated
    server, 3+ players, the hall rotated by `/encounter arena`.
12. Vaelith (0.7, C150 to C166): sounds (the list in `docs/sounds/storm_wyrm_SOUNDS.md`; none are made); the 264-degree dive_release rotation warning; a gate for the
    ground-penetration check of C157 (now a scratch script); a perch arena (a high perch she lands on, not flat ground); two real
    players on her; her body at night is dark between its lights (by design; judge it).
13. Quests (0.8, C200 to C204), still open:
    - D129 items still later: the full editor GUI, escort and defend objectives, branching, item icons in the screens; NPCs
      that walk a path; voices. (Built: dialogue, NPC quest givers, the HUD tracker, the herald in the throne hall, C205 to C208.)
    - Not tested: a dedicated server; 3+ real players; `party_range` with real players (GameTest only).
    - Lab `king`: one aiming flake in 4 runs (the crosshair picked another part, C209).
    - main has the `KingArenaGameTests` chunk bug fixed here in C208 until 0.8 lands.
14. PvP (0.9, C250 to C257), still open:
    - Not built:
      - a shipped arena structure (needs a place-and-write command, C257); arena files are hand-written, with no wand or editor;
      - ranked queues and seasons;
      - a free spectator camera (the eliminated use vanilla spectator mode inside the bounds);
      - kit selection screens.
    - Not tested:
      - a dedicated server;
      - 3+ real players;
      - the warg's own fighting in a brawl without rig help (C256);
      - a real crash with real clients (simulated in a GameTest, C254);
      - a minimap mod's HUD next to the fight panel.
