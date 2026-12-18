# Encounter Mod (working title) — Mindmap

Target: Minecraft 1.21.1, NeoForge, Java 21. Own core (decided 2026-12-18): no Vitae dependency, so every integration is ours.
Planned sibling mods: WMD (bugfix-only), Fantasia (0.4 in progress). This mod is the shared encounter layer.

## Mindmap

```mermaid
mindmap
  root((Encounter Mod))
    Core
      Server-authoritative
      Data-driven JSON (datapack, reload in game)
      Feature packages, no class over ~600 lines
      One per-player state attachment with cleanup
      Typed network channels, clamped payloads
      Optional-dependency bridges (WMD, Fantasia, GeckoLib)
    Bosses
      Boss definition JSON
      Phases (HP, timer, event, minion death)
      Ability library
        Telegraphed AoE / projectile / dash
        Summon / arena effect / shield gate
        Weak points, per-limb hitboxes
        Command hook
      Mechanic rules (crack-then-core, objective gates)
      Targeting, threat, cooldowns, weighted picks
      Wipe / reset / respawn timer, loot crate
      Intro and stage cinematics, music layers per phase
    Party PvE
      Party (join, leave, shared state)
      Scaling by players in arena
      Roles and co-op mechanics
      Shared loot, who-took-part rules
    PvP
      Arena dome, duel and team modes
      Boss-assisted PvP
      Rating, spectators, anti-spam
    Quests + Lore
      Event bus (flags shared by everything)
      Objectives, quest boards, dialogue trees
      Lore codex, cutscene moments
    Map Maker Tools
      Boss editor (phase timeline)
      Quest graph editor
      Dialogue editor
      Test arena, export / import packs
    Integrations
      WMD (Warden boss, Map mode teams, wars)
      Fantasia (duels, element bosses, mana)
      GeckoLib models and animations
```

## Slices (build order) and versions

Each version ends playable and testable (runClient + dedicated server), tests green, docs and a player-words CHANGELOG updated.
Vertical slice first: one boss, one party, one quest, full FX, before breadth.

| Version | Name | Done when |
|---|---|---|
| 0.1 | Foundation | Project, packages, JSON loader, boss entity from JSON, 3 phases on HP, 4-5 abilities, boss bar, GameTests |
| 0.2 | Ability library | 10+ abilities, telegraphs, cooldowns, weighted picks, per-limb hitboxes, wipe/reset, respawn timer |
| 0.3 | Event bus + quests | Flags, quest JSON, kill/collect/boss objectives, saved per player and world |
| 0.4 | Quest board + dialogue | Quest board block, dialogue trees, lore codex |
| 0.5 | Party PvE | Parties, scaling, co-op mechanics, shared loot |
| 0.6 | PvP | Arena dome, team modes, boss-assisted PvP, spectators |
| 0.7 | Boss editor GUI | Phase timeline editor, test-arena button |
| 0.8 | Quest and dialogue GUI | Node editor, export/import packs |
| 0.9 | Integrations + polish | WMD and Fantasia bridges, flagship boss, demo map, balance, performance |
| 1.0 | Release | CurseForge and Modrinth |

## What already exists in our other mods (read 2026-12-18)

- **WMD** (`C:\Users\Ashraf\Desktop\WMD`): `docs/BOSS_PLAN.md` — the Warden: 3 stages, per-limb hitboxes, daily respawn,
  bunker repair, health +50% per extra player (cap x5), one loot crate, cutscenes, music layers, slices B1-B7. Built as a custom
  stage machine in WMD code: a good source of requirements for the shared core. `docs/ADVENTURE_MODE.md` — Map mode: teams
  (vanilla scoreboard teams), capture, score; built 18 Dec, not tested in game. Overlaps with party/PvP: reuse team concept.
- **Fantasia** (`C:\Users\Ashraf\Fantasia`): `docs/ROADMAP.md` (versions 0.1-1.0, "Foundation... Release"), `docs/BOSSES.md`
  (4 element bosses + major + secret ones, "crack the body then hit the core", scaling 1 + 0.7 per extra player up to 6,
  reliquary for dropped items, per-boss JSON under `data/fantasia/fantasia/boss/<id>.json`), `docs/DUELS.md` (dome, ghost circle,
  rating), `docs/WMD_LESSONS.md` (what WMD taught Fantasia).
- **Fantasia session reply (2026-12-18):**
  - D122 (proposed, NOT approved): remove the cutscene duel and the duel mode, replace spell-building with ~150 found spell books. Don't build on the duel code before Ashraf decides.
  - Bosses are design only (no code yet), so the shared core can own the boss lifecycle from the start.
  - Patterns to copy: per-player attachment with cleanup, `NetLimits` payload clamping, datapack JSON registries per feature, an fx bridge, one registration line per feature, plain vanilla Screens, NeoForge events plus small services (no custom event bus).
  - Suggested integration: Fantasia is a client of the core API, behind one optional bridge class. The core owns arena, phases, party scaling, per-player loot split, parties and quests; Fantasia supplies boss behaviours, spell damage and loot.
  - Shared "can A harm B" check so both mods agree on PvP and protection (Fantasia has `core/FantasiaDamage` and `core/SpellProtection`).
  - If D122 passes, the core's PvP framework could own challenges and arenas outright.
- WMD session: my message was held (different permission mode), so WMD info above comes from reading its docs directly.
- Version scheme used there: versions 0.1 ... 1.0, each playable, with numbered decisions (D-numbers) and handoff entries (H-numbers).

## Lessons to apply (from WMD_LESSONS.md)

- Feature packages, not one flat package; no god classes.
- Balance and bosses as JSON/datapack, reload in game.
- Server-authoritative from day one; one payload helper that clamps lists and strings.
- Per-player state attachment with cleanup on logout; keep client code in `client/` only; dedicated-server smoke test every milestone.
- JUnit for pure logic, NeoForge GameTests for bosses and parties.
- Fixed doc set: DESIGN, DECISIONS (dated entries), HANDOFF (last 10), per-feature specs; scratch scripts outside the repo.
- Discuss before code; vertical slice before breadth.

## Research notes (web, unverified by hands-on testing)

- CustomNPCs-Unofficial has a NeoForge 1.21.1 port; NPC-centric.
- Vitae and FIW Bosses are the closest data-driven boss frameworks on NeoForge 1.21.1: reference for phase format, not dependencies.
- FTB Quests is the quest standard; no quest-board-block mod found.

## Open questions

- Own quest system (assumed) or optional FTB Quests bridge?
- Custom GeckoLib models from day one, or vanilla models first?
- Should WMD's Warden and Fantasia's bosses be ported onto this core later, or stay as they are?
- Mod name and mod id / package.
