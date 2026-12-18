# CustomNPCs and related mods: research for Encounter

Date: 2026-12-18. Target: NeoForge 1.21.1.

Labels used throughout:
- **[CONFIRMED]** read on the cited page this session.
- **[INFERRED]** my reasoning or prior knowledge; not verified on a page. Treat as a hypothesis.
- **[GAP]** I could not find or open a source.

## Summary (read this first)

1. CustomNPCs-Unofficial (Goodbird) is a **closed-source-in-practice** port: its Modrinth page links no source repository, only a wiki and Discord. Licence **CC BY-NC 3.0**. We cannot read its code, so everything about its internals below is [INFERRED] unless it comes from the 1.7.10 CustomNPC+ fork or addons that do publish source.
2. The "use models from other mods" feature is real in the NPC mod space, but the only fully documented implementation I found is **Easy NPC** (MIT): it keeps a per-NPC render type, restricts to entity types whose renderer works, and warns that hitboxes stay on the server-side default model.
3. CustomNPCs' GeckoLib support is **not built in**. It comes from a separate MIT addon (CNPC Gecko Addon) that uses Mixins and adds a "Geckolib Model" NPC model type with idle/walk animation pickers and script control. Static OBJ models come from another addon. This shows the base mod's model system is not extensible by design.
4. CustomNPC+ (1.7.10 fork, custom licence) has the best-documented **Animation Maker**: frame-based, per body part rotation/position/scale, with script hooks on start, end and frame. Its scripting is Nashorn ES5.1 or Janino Java with 154+ hooks. Good ideas, but its licence forbids copying 50%+ functionally equivalent code.
5. Vitae (MIT, NeoForge 1.21.1) and FIW Bosses (GPL-3.0) are the closest existing projects to Encounter's data-driven boss goal. Check Vitae first before building a boss runtime from scratch. GeckoLib on NeoForge 1.21.1 is the **4.x line** (4.8 found); the 5.x builds found target 1.21.5+.

---

## 1. How CustomNPCs uses models from other mods

### What is confirmed
- The Unofficial port lists Minecraft 1.19.2, 1.20.x, 1.21 to 1.21.1 on Fabric, Forge, NeoForge. Source link: none on page; wiki and Discord only. [CONFIRMED] https://modrinth.com/mod/customnpcs-unofficial
- The Modrinth page does not mention entity models, animations, quests or factions in its text. [CONFIRMED] same URL. So I have no first-party statement that it "scans the entity registry".
- A separate addon adds GeckoLib models: "adds a new NPC model type, Geckolib Model", idle and walk animation pickers, scripts can control animations, **uses Mixins**, needs both CNPC and GeckoLib, and for 1.19+ needs the Unofficial port. Latest main file listed: 1.20.1 Forge 1.0.14; 1.21.1 is among listed game versions. [CONFIRMED] https://www.curseforge.com/minecraft/mc-mods/cnpc-gecko-addon
- Its README: planned features include hurt/attack animation selection and Geckolib models for scripted items and blocks, i.e. not done. Repo: `src/main`, `lib`, Gradle files; no Java file names visible to me. [CONFIRMED] https://github.com/Goodbird-git/CNPC-Gecko-Addon
- A static OBJ addon: "OBJ Models" selectable in the NPC's model settings or via `event.npc` script methods; also scripted blocks, scripted items, `/cnpcobj`; stored in the item's `CnpcObjModel` NBT; "doesn't support skeletal or animated models". MIT. [CONFIRMED] https://www.curseforge.com/minecraft/mc-mods/cnpc-obj-models-compat
- Goodbird's GitHub has `CustomNPCPlus1.16.5` ("Fixed and extended CustomNPC for 1.16.5", src under `src/main`, licence file with template-looking text) but no 1.21 repo. [CONFIRMED] https://github.com/Goodbird-git and https://github.com/Goodbird-git/CustomNPCPlus1.16.5
- In the 1.7.10 fork the client model package has `ModelMPM`, `ModelNPCMale`, `ModelNpcDragon`, `ModelNpcSlime`, `ModelNPCGolem`, `ModelNpcCrystal`, `ModelPony` and subfolders `animation`, `blocks`, `part`, `util`. [CONFIRMED] https://github.com/Kamkeel/CustomNPC-Plus/tree/master/src/main/java/noppes/npcs/client/model

### What I believe but could not verify
- [INFERRED, from memory of the 1.12 era code] CustomNPCs stores an "entity to render as" in its `ModelData` (an NBT compound with an entity class/registry id). On the client it instantiates that entity (not added to the world) and renders it through the vanilla render manager, copying position, rotation and a few fields from the NPC each frame. For 1.21 this would mean `EntityType.create(level)` plus `EntityRenderDispatcher.getRenderer(entity)`. I did not confirm this on any 1.21 source.
- [INFERRED] "Scans the registry": it most likely iterates `BuiltInRegistries.ENTITY_TYPE` and offers those that are living entities with a working renderer. This is exactly what Easy NPC documents (below), so the pattern is probable.
- [INFERRED] Because the proxy entity is a throwaway, animation for GeckoLib or modded entities would not update unless something ticks it. That is plausibly why a Gecko addon with Mixins was needed instead of "just render as the entity".

### Closest documented implementation: Easy NPC
Easy NPC (MarkusBordihn, MIT) exposes five render types: DEFAULT, CUSTOM, CUSTOM_ENTITY (Doppler NPC), COBBLEMON_ENTITY, EASY_MODEL_ENTITY. Commands: `/easy_npc render set type|model|species`. Limits stated by the author: only entity types with a raw renderer implementation work; types can be blocked in `config/easy_npc/render_entity_type_support.cfg`; third-party renderers misbehave when another mod modifies the same renderer; custom rendering is client-only and **"does not change the server-side entity logic or hitbox calculations"**; the custom model entity must extend `PathfinderMob`, use a `LivingEntityRenderer`/`EntityRenderer`, and register its own entity type; AI tasks are disabled for custom models for performance; no support for third-party model bugs. [CONFIRMED] https://github.com/MarkusBordihn/BOs-Easy-NPC/wiki/CustomModels and https://github-wiki-see.page/m/MarkusBordihn/BOs-Easy-NPC/wiki/API-Custom-Models

### Known problems (CustomNPCs side)
- The Unofficial page itself says it "might contain some bugs", and its CurseForge description mentions fixing invisible models and broken animations (from search summary, not read in full). [CONFIRMED-partial] https://modrinth.com/mod/customnpcs-unofficial and https://www.curseforge.com/minecraft/mc-mods/customnpcs-unofficial
- A community fork, CNPCPlus-Fix, exists for 1.21.1 NeoForge crash fixes (requires CNPC 1.21.1.20251230). [CONFIRMED via search result] https://www.curseforge.com/minecraft/mc-mods/cnpc-plus-fix
- I found no public issue tracker with entity-model crashes. [GAP]

---

## 2. Custom model system (GUI edits, animations, storage)

### CustomNPC+ (1.7.10 fork), the documented one
- **Animation Maker**: visual frame-based editor; animate individual body parts by rotation, position, scale; script hooks for animation start, end, frame; a data store passed across frames/events; built-in ability animations and animated textures. [CONFIRMED] https://github.com/Kamkeel/CustomNPC-Plus
- Where data is stored (NBT vs JSON vs files): [GAP] not stated on the page I read.

### Vanilla CustomNPCs / Unofficial
- Part scale/rotation/hide edits: the classic mod has an "Extra / Model" GUI with per-part scale sliders and part visibility, saved in the NPC's NBT (`ModelData`). [INFERRED from memory; no 1.21 source read]
- The wiki's navigation shows a "Models" page under Custom NPCs and an "Animations" page under **MorePlayerModels** (a separate Noppes mod), i.e. animations are not part of CNPC core on that wiki. [CONFIRMED] https://www.kodevelopment.nl/minecraft/customnpcs/
- Animation on 1.21.1 via GeckoLib is only through the addon in section 1. Only idle/walk selectable, others via script. [CONFIRMED] CNPC Gecko Addon page above.

### Takeaway (opinion)
The per-part transform GUI is fine for player-shaped rigs, but it is a different problem from editing bone-based GeckoLib files. CustomNPCs never needed to edit a bone tree; we do.

---

## 3. Scripting for NPC behaviour

- Official examples repo (Noppes) uses **Nashorn** (`nashorn.jar` must be bundled; README calls this problematic on CurseForge), has NPC/Item/Block/Player script types, targets 1.12.2/1.16.5. [CONFIRMED] https://github.com/Noppes/cnpcs-scripting-examples
- Unofficial port: "scripting API hasn't changed since 1.18.2" with link to docs. [CONFIRMED] https://modrinth.com/mod/customnpcs-unofficial. Which JS engine runs on 1.21.1 (Nashorn standalone vs GraalJS): [GAP]. A third-party addon, CNPCExtended, documents a "server-side CNPC Script (Server/GraalJS)". https://asiandoescodin.github.io/CNPCExtended-Docs/ (unclear if base mod).
- CustomNPC+ 1.7.10: JavaScript (Nashorn, ES5.1 globals) plus Java via Janino; client-side scripting, custom GUIs, overlays; **154+ hooks** across NPCs, players, blocks, items, quests, dialogs, factions; `.d.ts` for editor autocomplete. [CONFIRMED] https://github.com/Kamkeel/CustomNPC-Plus

### What it can/cannot do for boss fights
No source states this. The following is my analysis. [INFERRED]
- Can: event hooks (damaged, target, kill, tick/update, interact), run commands, spawn/teleport, set AI/target, apply potion effects, fire projectiles via API calls, persist data (tempdata/storeddata), custom GUIs.
- Awkward or absent (typical complaints for an event-hook scripting model): no declarative **phase** concept (you hand-roll state machines in an `update` hook); no telegraph primitive (ground markers, wind-up timing); **hitboxes are one AABB per entity**, so per-body-part damage needs spawning helper entities; projectile behaviour is limited to what the API exposes; ES5.1 JS is old; Nashorn bundling pain; scripts live in NBT/world files, so no version control or datapack sharing.
- The people-complain list: [GAP], I did not find forum threads in this session. The author's own motivation ("found it limiting") matches the points above.

---

## 4. Quests, dialogs, factions, quest boards

From CustomNPC+ (1.7.10 fork) README, [CONFIRMED] https://github.com/Kamkeel/CustomNPC-Plus (original mod: quests + dialog system confirmed at https://www.curseforge.com/minecraft/mc-mods/custom-npcs):
- **Quests**: item collection, dialog completion, kill targets, reach location, area kills, manual script-driven. Categories, item/XP/currency rewards, repeat cooldowns, on-screen tracking, party sharing, availability conditions, script hooks.
- **Dialogs**: branching trees; options can start quests or change faction standing; categories; availability conditions; script hooks (open, close, option).
- **Factions**: numeric standing per player, changed by quests, combat, scripts; content gated by thresholds; NPCs act friendly/neutral/hostile by standing; passive faction NPCs protected.
- **Quest board**: not found in either source. [GAP] (Likely done with scripted blocks/custom GUIs. [INFERRED])

How the faction points work in the original: [INFERRED from memory] each faction has a default score and thresholds for friendly/neutral/hostile; killing an NPC of faction A lowers A (and optionally raises hostile-to factions). Wiki page exists ("Factions Setup") but I could not read it.

Idea for Encounter: factions as a simple per-player integer with named tiers, usable as a condition in quests and dialog nodes. Cheap and high value.

---

## 5. Licences

| Project | Licence | Source |
|---|---|---|
| CustomNPCs (Noppes, original) | CC BY-NC 3.0 Unported | https://www.curseforge.com/minecraft/mc-mods/custom-npcs |
| CustomNPCs-Unofficial (Goodbird) | CC BY-NC 3.0 (page says port made with the original author's permission); no source link | https://modrinth.com/mod/customnpcs-unofficial |
| CustomNPC+ 1.7.10 (Kamkeel) | Custom "reasonably open" licence: forking/PRs/addons allowed; **no redistributing whole codebase**; **no code with 50%+ functionally equivalent statements**; must credit Kamkeel and Noppes; no monetising downloads; must keep a visible repo for derived or inspired code; open-source under a similar licence | https://raw.githubusercontent.com/Kamkeel/CustomNPC-Plus/master/LICENSE |
| CNPC Gecko Addon / OBJ Compat | MIT | URLs in section 1 |

Opinion: NonCommercial plus no visible source means we should take **ideas only**. Do not read decompiled code. Note that Kamkeel's licence says "inspired by" code must keep a visible repo, which is another reason to stay clean-room.

---

## 6. Other projects

**Easy NPC** (MIT; NeoForge 1.21.1 listed, many other versions). In-game GUI configuration, dialogs, trading, API for other mods; skin by player name or URL; 5 render types. Reusable as a design reference for "render as another entity" and its allow/block config file. Could be a soft dependency or integration target rather than something to embed. Licence MIT applies only to code, not assets. https://modrinth.com/mod/easy-npc

**Vitae** (MIT; NeoForge 1.21.1 only). "Data-driven entity framework": custom animated mobs, bosses, NPCs via datapacks, GeckoLib animation, multi-phase bosses, data-driven abilities, optional KubeJS, loot/boss bars/spawn rules. This is the closest overlap with Encounter's boss half. Study its JSON schema, and decide early whether Encounter should depend on it, interoperate, or differ (our differentiator would be the in-game editors). Could not read code or version history. https://modrinth.com/mod/vitae

**FIW Bosses** (GPL-3.0-only; NeoForge/Forge/Fabric, 1.21.1 build listed). JSON bosses, phases, minions, 50+ abilities, 8 movement styles, per-weapon damage multipliers, arena leash and anti-cheese, hot reload via `/boss reload`. Renders a boss as **any vanilla or modded mob via `renderEntity`**, or a player skin; no custom model loading. Good ideas: anti-cheese list, hot reload, damage multipliers. GPL means no code reuse unless Encounter is GPL. https://modrinth.com/mod/fiw-bosses

**Mowzie's Mobs** (custom "Mowzies Mobs License", linked from CurseForge; terms not read; 1.21.1 NeoForge and Forge; requires GeckoLib). The reference for hand-crafted GeckoLib bosses (Wroughtnaut, Frostmaw, Umvuthi). Reusable as inspiration for attack design and animation pacing only; do not ship its assets or code. https://modrinth.com/mod/mowzies-mobs

**Epic Fight** (code GPL-3.0; assets All Rights Reserved; 1.21.1 branch on NeoForge). Soulslike combat with its own animation system and a datapack guide to patch modded entities with its animations. Its docs reference weapon type editor and Blender workflow but I found **no in-game animation editor**. Idea: datapack "patching" of foreign entities. Dependency is poor fit (own player model/animation pipeline). https://github.com/Epic-Fight/epicfight

**Blockbench-based tools**: Blockbench (GPL-3.0, from memory, [INFERRED]) is the de-facto authoring tool and exports GeckoLib `.geo.json` and `.animation.json`; Player Animation Library reads Blockbench and Bedrock JSON. We should target the Blockbench/GeckoLib file format, not invent one. I did not open the Blockbench licence page.

**Player Animation Library** (ZigyTheBird, MIT). Lets mods animate the player without conflicts; loads animations from Blender/Blockbench JSON in GeckoLib and Bedrock formats; Molang, effect keyframes, custom pivots, custom bones with readable positions. Useful only if Encounter animates players (boss grabs, finishers). Version for 1.21.1 not confirmed. https://github.com/ZigyTheBird/PlayerAnimationLibrary

**GeckoLib** (MIT). 4.x vs 5.x:
- On NeoForge 1.21.1 the file found was **4.8**; the 5.x NeoForge files in search results targeted 1.21.5, 1.21.7, 1.21.10. A 5.x build for 1.21.1 was not confirmed. [CONFIRMED-partial via search] https://modrinth.com/mod/geckolib/version/5.0-alpha1
- 5.0 changes: renderers take a second generic (RenderState); arguments `PoseStack` and render state swapped; data moves into DataTickets; the base RenderState carries light so `PACKED_LIGHT` ticket is mostly unfilled; new PerBoneRender, ItemInHandGeoLayer. 5.2.0 flagged breaking. [CONFIRMED via search summary] same URL.
- Docs index mentions "Using GeoModels", "Updating From GeckoLib4", "What's a RenderState?", "What's changed since GeckoLib4?". Could not open the detail pages. https://wiki.geckolib.com/docs/geckolib5/quick-reference
- Runtime loading of models/animations (outside resource packs): [GAP]. [INFERRED] GeckoLib 4 loads `geo` and `animations` through resource-reload listeners keyed by `ResourceLocation`, so a runtime editor must either write into a resource pack folder and trigger a reload, or inject into the model/animation caches. The cache-injection route depends on internal classes that changed between 4 and 5.

---

## 7. Recommendation (opinion, separated from facts above)

### Facts that drive it
- There is no known mod that offers an in-game **bone-level** editor over GeckoLib files. CustomNPCs does per-part transforms and Gecko support only through an addon. [CONFIRMED-partial: absence of evidence, not proof]
- Rendering another mod's entity is workable on the client but the server hitbox does not follow (Easy NPC says so; FIW has the same `renderEntity` approach).
- GeckoLib for NeoForge 1.21.1 is 4.x; upgrading to 5.x later is a rewrite of renderer code.

### Approach for "use models from other mods" (opinion)
1. Make Encounter's own **boss entity type** (or a small set) the only server-side entity. Never mutate the other mod's entity.
2. On the client, a **model provider** abstraction with three implementations, in this order:
   a. `GeckoModelProvider`: a model + animation file pair by `ResourceLocation`, rendered by our own `GeoEntityRenderer` subclass. Covers Encounter's own files and any mod/resource pack shipping `.geo.json`.
   b. `VanillaEntityProvider`: spawn an unticked proxy entity of the chosen `EntityType` client-side, copy state each frame, render via `EntityRenderDispatcher`. Mirrors Easy NPC and FIW's `renderEntity`. Add an allow/deny config like Easy NPC's.
   c. Later: Cobblemon-style special cases only on demand.
3. Hitboxes: define per-part hitboxes in **our** data (list of boxes attached to bones or fixed offsets), computed server-side from the boss's animation/pose clock, not from the rendered model. This is what the others cannot do and is where scripting-only mods fail.

### Approach for the in-game editor over GeckoLib files (opinion)
- Edit the **animation** layer first (keyframes of existing bones), not geometry. Reuse Blockbench's JSON as the storage format so players can round-trip to Blockbench. Store in `config/encounter/` or the world's datapack folder; write JSON, then call a resource reload (or the cache injection if it proves stable).
- Preview with the same renderer in a GUI viewport, so edit equals play.
- Pin to GeckoLib **4.x** for 1.21.1 and wrap all GeckoLib calls behind our own thin interface to limit a later 5.x migration.

### Three biggest risks
1. **Runtime reload of models/animations**: GeckoLib caches and reload hooks are internal; a hot-edit path may break on a minor version or require full `F3+T` reload. Mitigate by a spike in the first week and a fallback to "save then reload resources".
2. **Hitbox and animation desync on server**: the server does not run the client model. Mitigate with server-side pose clock from our own animation data and per-part hitboxes in data.
3. **Foreign renderer fragility** (mixin conflicts, renderers needing a level/world context, proxy entity side effects). Mitigate with the allow-list, try/catch around render with a fallback model, and tests against 5 popular mods.
(Runner-up: overlap with Vitae and FIW Bosses reduces our unique value if Encounter ships only a boss JSON system. The editors and quests/maps are the differentiator.)

### What to build first
1. A `ModelProvider` interface plus the GeckoLib provider with one boss rendering a Blockbench-made file, and a hot-reload command. This de-risks risk 1.
2. A read-only in-game **animation timeline viewer** (play, scrub, bone list) in a GUI viewport.
3. Then edit: rotate/translate keyframes on a selected bone, save to JSON.
4. Per-part hitbox data with a debug overlay, then a minimal phase/telegraph data format.
5. Quests and factions after that. Factions as a plain integer plus tiers is a quick win.

### Open questions to settle by reading primary sources
- Does Vitae already load models from arbitrary resource locations and how does it handle hot-reload? (Read its repo.)
- Which GeckoLib 4.x internals expose the `BakedGeoModel` and animation caches (read GeckoLib 4 source on the 1.21.1 branch).
- Check licences of Blockbench and Mowzie's directly before reusing anything.

---

## Source list
- https://modrinth.com/mod/customnpcs-unofficial
- https://www.curseforge.com/minecraft/mc-mods/customnpcs-unofficial
- https://www.curseforge.com/minecraft/mc-mods/custom-npcs
- https://www.kodevelopment.nl/minecraft/customnpcs/
- https://github.com/Noppes/cnpcs-scripting-examples
- https://github.com/Kamkeel/CustomNPC-Plus (+ LICENSE, model directory)
- https://github.com/Goodbird-git, https://github.com/Goodbird-git/CustomNPCPlus1.16.5, https://github.com/Goodbird-git/CNPC-Gecko-Addon
- https://www.curseforge.com/minecraft/mc-mods/cnpc-gecko-addon
- https://www.curseforge.com/minecraft/mc-mods/cnpc-obj-models-compat
- https://github.com/MarkusBordihn/BOs-Easy-NPC/wiki/CustomModels, https://modrinth.com/mod/easy-npc
- https://modrinth.com/mod/vitae, https://modrinth.com/mod/fiw-bosses, https://modrinth.com/mod/mowzies-mobs
- https://github.com/Epic-Fight/epicfight, https://github.com/ZigyTheBird/PlayerAnimationLibrary
- https://github.com/bernie-g/geckolib, https://wiki.geckolib.com/docs/geckolib5/quick-reference, https://modrinth.com/mod/geckolib/version/5.0-alpha1
