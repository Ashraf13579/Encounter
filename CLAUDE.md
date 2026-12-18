# Encounter (NeoForge 1.21.1, Java 21)

Data-driven boss fights, then party PvE, PvP, quests and lore, with GUI editors for map makers. Own core; WMD and Fantasia plug in
through optional bridges later. Plan: `docs/MINDMAP.md` and the brain map (https://claude.ai/artifact/3FjRnpZ2zdZv5N7heZhxH6, source `docs/brain_map/index.html`).

## Start of every session (mandatory)
- **Read `CHANGE.md` first.** It is the detailed log of every change and implementation, with the current state, known gaps and open work. Do not start work without it.
- **Log every change in `CHANGE.md`** as you make it (new entry: files, what, why, how verified, what is still open) and update its "State at a glance" and "Open work" blocks. Say "not verified" where something was not run. A change that is not in CHANGE.md is not finished.
- `CHANGELOG.md` is separate: short player-words notes for releases.

## Rules (from Fantasia's WMD_LESSONS)
- Feature packages (`boss`, `core`, `client`, `command`, ...); no class over ~600 lines; one registration line per feature in `Encounter.java`.
- Bosses, quests, balance are datapack JSON, reloadable with `/reload`. No tuning numbers in Java.
- Server decides everything. Clients send intent only; clamp every list/string in a payload.
- Client classes only in `client/`. Pure logic goes in classes without Minecraft imports so JUnit can test it.
- Every version ends playable: `./gradlew test runGameTestServer` green, CHANGELOG in player words, dedicated-server check.
- Discuss before building; a vertical slice before breadth. Scratch scripts outside the repo.

## Commands
- `./gradlew compileJava test` unit tests; `./gradlew runGameTestServer` GameTests; `./gradlew runClient` / `runServer`.
- In game (op): `/encounter list | errors | spawn | place | spawners | respawn | unplace | reset | kill`, `/encounter faction ...`; everyone: `/party ...`, `/encounter faction show`.
- Real-client harness: `./gradlew runClient -I tools/shots.init.gradle -DencounterScenes=<all|bosses|abilities|aim|models|alignment> --console=plain`.

## Decisions
- D1 (18 Dec 2026): name Encounter, mod id `encounter`, package `com.ashraf.encounter`.
- D2: own quest system (no FTB Quests dependency; an optional bridge may come later).
- D3: both model types: `vanilla` (scaled humanoid, no files) and `geckolib` (geo, texture, animation files), chosen per boss in JSON.
- D4: GeckoLib is a required dependency (WMD and Fantasia already need it).
- D5 to D11 (0.2, decided by Claude as coordinator, reasons in `docs/VERSION_0.2.md`): fight events on the NeoForge bus; parties saved with the world, max 6; friendly fire off in parties; boss scaling +50% health per extra player locked at fight start; participants = damage dealers plus nearby party; data-driven alignment factions with point rules and tiers; every version ends with tests, a real-client run and an independent review.
- Roadmap from 0.2 on: `docs/VERSION_0.2.md` (0.3 quests, 0.4 PvP, 0.5 and 0.6 editors, 0.7 content, 0.8 integrations).
