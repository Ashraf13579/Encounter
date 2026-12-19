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
- In game (op): `/encounter list | errors | spawn | place | spawners | respawn | unplace | reset | kill`, `/encounter faction ...`; everyone: `/party ...` (`/party` alone or key O opens the party screen), `/encounter faction show`.
- Real-client harness: `./gradlew runClient -I tools/shots.init.gradle -DencounterScenes=<all|bosses|abilities|aim|models|alignment|party|bosstech|king> --console=plain`.
- Two real players: `python tools/mp_pair.py` (prints a PASS/FAIL summary; nothing else may run Gradle at the same time).

## Decisions
- D1 (18 Dec 2026): name Encounter, mod id `encounter`, package `com.ashraf.encounter`.
- D2: own quest system (no FTB Quests dependency; an optional bridge may come later).
- D3: both model types: `vanilla` (scaled humanoid, no files) and `geckolib` (geo, texture, animation files), chosen per boss in JSON.
- D4: GeckoLib is a required dependency (WMD and Fantasia already need it).
- D5 to D11 (0.2, decided by Claude as coordinator, reasons in `docs/VERSION_0.2.md`): fight events on the NeoForge bus; parties saved with the world, max 6; friendly fire off in parties; boss scaling +50% health per extra player locked at fight start; participants = damage dealers plus nearby party; data-driven alignment factions with point rules and tiers; every version ends with tests, a real-client run and an independent review.
- D12 to D25 (0.3, party screen, party XP and perks; D17 to D25 decided while building): `docs/VERSION_0.3.md`. D12: Fantasia is independent of Encounter; never depend on or reference Fantasia code.
- D30 to D59 (0.4): `docs/VERSION_0.4.md`. Boss tech D40 to D49 (server-driven clips, bone hitboxes from a server rig copy in `data/<ns>/encounter/rig/`, climbing by riding, shake_off, flying, body size, glow); boss music D39, D50 to D59.
- D60 to D79 (0.5, the Hollow King): `docs/VERSION_0.5.md`. D75 cleave (arc), D76 combos (`then`), D77 `on_reset`, phase base clips and `hide_bone`, D78 the King's numbers and fairness rules, D79 the throne hall structure (`tools/structures/throne_hall.py`) and `/encounter arena` with boss markers.
- Roadmap: `docs/VERSION_0.3.md` (0.4 quests, 0.5 PvP, 0.6 and 0.7 editors, 0.8 flagship bosses, 0.9 polish); the older table is in `docs/VERSION_0.2.md`.
