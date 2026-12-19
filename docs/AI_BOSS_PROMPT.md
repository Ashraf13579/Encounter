# Writing bosses with ChatGPT, Claude or any AI

You do not have to write boss files by hand. Give an AI the **schema** and the **prompt** below, describe the boss you want, and save what it writes.
`docs/boss.schema.json` is the exact list of fields (an automated test keeps it in step with the mod). `docs/examples/frost_queen.json` is a complete example that was written from this guide alone.

## Steps

1. Open your AI chat. Paste the **prompt** below, then paste the whole text of `boss.schema.json`.
2. Describe your boss in plain words ("a lava golem with a glowing weak spot on its back that heals once and summons magma cubes").
3. Save the JSON it gives you as `data/<namespace>/encounter/boss/<name>.json` inside your datapack (or in the mod's `data/encounter/encounter/boss/` while testing).
4. In game: `/reload`, then `/encounter errors` (lists any file that failed and why), then `/encounter spawn <namespace>:<name>`.
5. If there is an error, paste the exact message back to the AI and ask it to fix the file. Then `/reload` again.
6. To tweak: tell the AI what to change ("phase 2 is too easy: add a beam and shorten the delay").

## The prompt (copy everything in the box)

```
You write boss files for the Minecraft mod "Encounter" (NeoForge 1.21.1). Output ONE JSON object and nothing else, valid against the JSON Schema I paste after this message.

Rules the schema cannot express:
- "phases": the first phase has "hp_below": 100, every later phase a LOWER number (e.g. 100, 60, 25). Give every phase a unique "id".
- Time is in ticks: 20 ticks = 1 second. "telegraph" is the warning before an attack lands: use 15 to 30 for big attacks so players can dodge.
- Use "max_uses": 1 on an ability that should happen once per fight (a single heal). Use "on_enter" (a list of commands) for a sound, title or particle burst when a phase starts.
- Use only these ability types: aoe_circle, cleave, shockwave, projectile, beam, pull, dash, leap, teleport, summon, effect, heal, shield, shake_off, command. Use shake_off only if the boss has "climb" points. Give each phase 2 to 4 abilities, harder in later phases (more damage, shorter "ability_delay", new ability types).
- Ability fields only matter for some types: aoe_circle (radius, damage, at_target), cleave (radius, angle = width of the arc in front in degrees, damage), shockwave (radius, damage, speed), projectile (count, speed, damage, "projectile" object), beam (radius = length, damage, at_target for a boss taller than 3 blocks), pull (radius, speed, damage), dash (speed, damage), leap (radius, damage, speed, at_target), summon (mob, count), effect (radius, "effect" object), heal (amount = fraction of max health), shield (duration, amount = fraction of damage removed), shake_off (damage, speed = throw strength, amount = fraction of the grip bar a bracing climber pays), command (a command with no leading slash). Do not invent other fields.
- A combo is "then": a list of up to 6 abilities run right after one ability, in order; each keeps its own telegraph; a follow-up has no "then". Use it for a signature move (teleport, then cleave, then shockwave), at most one or two per boss, in the last phase.
- Only for a GeckoLib model whose clip and bone names you know: a phase may have "animations" {"idle", "walk", "hit"} (its own base clips), and a breakable part may have "hide_bone" (that bone disappears while the part is broken).
- If "on_enter" changes the world or the boss (lights blocks, adds a modifier), put commands that undo it in the top-level "on_reset" list, and the world changes also in "on_death" (they run at the boss's home when it dies).
- "parts" are hitboxes: a head with "multiplier" 2 to 3 is a weak point; "hp" makes a part breakable. Max 12 parts. Offsets are [x, y, z] from the boss's feet to the CENTRE of the box, +z is forward. Do not let boxes overlap in front of each other (the one nearest the crosshair is hit). "exposed_in" must list real phase ids. If parts sit inside the body, set "body_hittable": false.
- A boss that is X blocks tall at model "scale" S is about X = 1.95 * S tall for the default humanoid; place parts inside that height.
- Use real item ids (minecraft:diamond), mob ids (minecraft:zombie), effect ids (minecraft:slowness) and particle ids without extra settings (minecraft:flame, minecraft:snowflake, minecraft:soul_fire_flame).
- Sensible numbers: health 200 to 1000 for a group fight, ability damage 4 to 14 (a player has 20 health), radius 3 to 8, "speed" for projectiles 1.0 to 1.6.
- Only for a GeckoLib model with bones (you will be told the bone names): parts and "climb" points may name a "bone"; then "offset" is from that bone. Never invent bone names; without them leave "bone", "climb" and "animations" out.
- Ask me nothing. If something is unspecified, choose it and keep the file short and readable.
```

## Details the schema cannot say (the answers an AI, or you, will wonder about)

These came from a blind test: an AI that had read only this guide and the schema was asked for a "lava golem", and listed what it had to guess. The file it wrote loads in the mod (`docs/examples/lava_golem_blind_test.json`).

- **Size of the body box:** the default humanoid is 0.6 wide, 0.6 deep and 1.95 tall, times `model.scale`. At scale 2 that is 1.2 x 1.2 x 3.9. Part sizes and offsets are NOT scaled: they are always in world blocks. A part's depth equals its width.
- **Directions:** `+z` is the direction the boss faces (its body, which follows where it walks and fights), `+x` is its left. The back is `-z`. Offsets turn with the boss.
- **Part multipliers:** a part's `multiplier` REPLACES `body_multiplier` (they do not stack). A broken part can still be hit, using `broken_multiplier`. "Triple damage on the back" is a part with `"multiplier": 3` on the back of the boss.
- **Abilities:** an ability's `cooldown` is the pause AFTER it is used before the next ability starts (the longer of that and the phase's `ability_delay`). It is not a per-ability cooldown. For "only once per fight" (for example one heal) set `"max_uses": 1`; a lost fight resets the count. Use a low `weight` for rare abilities. The same ability type never runs twice in a row when the phase has another choice.
- **Cleave and combos (0.5):** `cleave` hits an arc in front of the boss (`angle` 120 by default, 360 is all round, never behind it unless 360); a player right at the boss's feet is always hit. Follow-ups in `then` aim at the same target and skip the phase's `ability_delay`; a phase change cancels the rest of a combo.
- **Phase changes:** when a phase starts the current ability is cancelled and the next one starts after 20 ticks. `message` is not shown for the first phase. `on_enter` is a list of commands run as the boss when the phase starts (for the first phase, when the fight starts).
- **Ability fields:** `telegraph` works on every type. `speed` is: projectile speed, dash and leap speed, shockwave knockback strength, pull strength. `damage` on `projectile` is the hit damage of our own projectile; with `"kind": "fireball"` the vanilla fireball is used and `particle`, `lifetime`, `gravity`, `homing`, `explode_radius` and `damage` are ignored.
- **Particles:** any particle that needs no extra settings: `minecraft:flame`, `lava`, `smoke`, `snowflake`, `soul_fire_flame`, `end_rod`, `crit`, `heart`, `witch`, `portal`. Block or dust particles are not supported (the mod falls back to flame and logs a warning).
- **Respawn:** only bosses created with `/encounter place <boss>` use it. `min_players` counts living players within `respawn.radius` of the spot where the boss was placed.
- **Loot:** `per_player` rolls once for every participant: every player who damaged the boss within 128 blocks of it, plus their party members nearby. Each `chance` is rolled separately for each player.
- **Scaling:** `scaling` makes the boss tougher per player near it when the fight starts (default +50% health per extra player, up to 6). Set `"health_per_player": 0` for a boss that never scales. `drop` rolls once and the items fall at the boss.
- **Model:** `model` is optional (default: a zombie texture at scale 1). For `vanilla` bosses `id` is a texture path.
- **Boss tech (0.4):** `body` sets the collision box in blocks (then the 1.95 x scale rule does not apply). `climb` points, bone parts and the `animation`/`windup`/`release` clip names only work for a GeckoLib model whose bone and clip names you know, and need the rig copied to `data/<ns>/encounter/rig/` (see `docs/BOSS_JSON.md`). `movement` `fly` makes the boss fly; `movement` `"wander": false` keeps a placed boss at its spot until a fight starts; `land_in` must list real phase ids.
- **Boss bar:** `bar.color` is the starting colour; only the seven listed colours exist (there is no orange: use yellow or red).

## Mistakes AIs make (and the error you will see)

| Mistake | What `/encounter errors` says |
|---|---|
| First phase not at 100, or phases not falling | `the first phase must have hp_below 100` / `phases must have falling hp_below values` |
| A part lists a phase that does not exist | `part <id> is exposed_in unknown phase <x>` |
| More than 12 parts | `a boss can have at most 12 parts` |
| `climb_only` part with no climb points, or `land_in` naming a phase that does not exist | `part <id> is climb_only but the boss has no climb points` / `movement land_in names unknown phase <x>` |
| Wrong ability name (`area`, `fireball`, `slam`) | `unknown ability type <x>, known: [...]` |
| Bar colour like `teal` or `orange` | `bar colour must be one of [pink, blue, red, green, yellow, purple, white]` |
| `size` with one number | `part <id>: size needs [width, height]` |
| `max` smaller than `min` in loot | `loot entry <item>: max is below min` |
| A typo in a key (`hp_bellow`) | the key is ignored by the game; the schema marks it as an error. Check the schema in an editor such as VS Code, or ask the AI to validate against it |

## Checking a file without the game

Any JSON Schema validator works with `docs/boss.schema.json` (for example the free VS Code JSON support: add `"$schema": "<path to boss.schema.json>"` to the top of your file). The mod itself checks everything again when it loads the file.
