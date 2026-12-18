# CHANGE.md: detailed log of every change and implementation

Read this file at the start of every session (CLAUDE.md says so). Add an entry for EVERY change, newest at the bottom of its date.
Each entry: what changed, which files, why, how it was verified, and what is still open. Keep it factual: say "not verified" where it is not.

Format of an entry:
`### C<number> (<date>) <title>` then Files, What, Why, Verified, Open.

---

## State at a glance (update this block whenever it changes)

- **Version in progress:** 0.1.0 (combat core). Not released.
- **GitHub:** https://github.com/Ashraf13579/Encounter (branch `main`, first push `af280b4`, C16).
- **Project path:** `C:\Users\Ashraf\Desktop\Encounter` (moved from `C:\Users\Ashraf\Encounter` on 2026-12-18).
- **Tests:** 32 JUnit tests, 19 GameTests, all passing (C15). Client harness runs completed without crashes (C11, C13). Ability lab: all 13 abilities PASS in the real client (C15).
- **Seen working in the real client (C13, C15):** boss bar colours per phase, hitbox parts, phase messages, vanilla scaled model, GeckoLib model, and all 13 abilities (warning, effect, aftermath; contact sheet `docs/ability_lab_contact_sheet.png`). **Not yet seen:** aiming at a part with a crosshair; GeckoLib animation quality.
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
- **Not verified:** the new GameTests were not run against the old code to see them fail first. Damage to the player was measured from the damage event, not from health (the player has Resistance V), so real survival balance is untested.

### C16 (2026-12-18) Pushed to GitHub
- **Files:** `.git` (new repository), `.gitattributes` (keeps `gradlew` LF so it runs on Linux, `.bat` CRLF).
- **What:** `git init -b main`, remote `origin` = https://github.com/Ashraf13579/Encounter.git (the repository was empty), commit `af280b4` "Encounter 0.1.0: data-driven boss framework (combat core)" (63 files), pushed to `main` with tracking. Commit identity is the GitHub no-reply address used in Fantasia (`12953125+Ashraf13579@users.noreply.github.com`), local to this repo. The push used the existing `gh` login (account Ashraf13579). Ignored: `build`, `.gradle`, `runs` (game worlds and screenshots), `.idea/workspace.xml`.
- **Not done:** no release tag and no GitHub release; no branch protection or CI. Version in `gradle.properties` is `0.1.0` and is still "in development".
- **Convention from now on:** commit after each logged change batch with a message that points at the CHANGE.md entry; push when Ashraf says so.

## Open work (keep this list current)

1. Aiming at a hitbox part with a real crosshair and melee through the real client (needs input, not just server calls).
2. IntelliJ: confirm Gradle sync and the generated run configs inside the IDE (C14: opened, sync not confirmed).
3. AI authoring: JSON schema and a prompt guide so ChatGPT or Claude can write valid bosses (agreed; small).
4. Model provider abstraction and hot-reload spike (from the research, C9), then the read-only animation timeline viewer.
5. Later versions (designed, not built): alignment/faction points (kill entities to gain or lose points), parties, quests and quest boards, GUI editors, in-game model and animation editor, the 20 to 25 Blender-made bosses (scripted Blender pipeline, same as WMD and Fantasia).
6. Keep the brain map (`docs/brain_map/index.html` and the artifact) in step with what is built.
