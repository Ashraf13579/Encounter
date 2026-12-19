# Boss definition format (v0.1, boss tech added in 0.4)

File: `data/<namespace>/encounter/boss/<name>.json`. Boss id is `<namespace>:<name>`. `/reload` picks up edits. See `test_warden.json` for every feature, and `test_knight.json` for the 0.4 boss tech (animated parts, climbing, clips).
A wrong file is skipped; the exact problem is in the server log and `/encounter errors` shows it in game. Machine-readable format: `docs/boss.schema.json`. Writing bosses with an AI: `docs/AI_BOSS_PROMPT.md`.

```json
{
  "name": "Test Warden", "health": 300, "armor": 4, "speed": 0.26, "attack_damage": 10, "follow_range": 40, "body_multiplier": 1.0,
  "model": { "type": "vanilla", "id": "minecraft:textures/entity/zombie/zombie.png", "scale": 2.0 },
  "bar": { "color": "purple", "style": "notched_10" },
  "scaling": { "health_per_player": 0.5, "damage_per_player": 0.0, "max_players": 6 },
  "reset": { "radius": 48, "grace_ticks": 200, "heal": true },
  "respawn": { "cooldown_seconds": 86400, "real_time": true, "min_players": 0, "radius": 64, "time_of_day": "any" },
  "loot": { "mode": "per_player", "xp": 200, "table": "", "entries": [ { "item": "minecraft:diamond", "min": 2, "max": 5, "chance": 1.0 } ] },
  "parts": [ { "id": "head", "size": [1.0, 1.0], "offset": [0, 3.4, 0], "multiplier": 2.5 } ],
  "phases": [ { "id": "siege", "hp_below": 100, "abilities": [ { "type": "aoe_circle", "radius": 5, "telegraph": 20, "damage": 8 } ] } ]
}
```

## Scaling and parties
`scaling` (players near home when the fight starts), who counts as having taken part (damage dealers plus their nearby party), parties and alignment factions: see `docs/PARTIES_AND_ALIGNMENT.md`.

## Boss bar
`color`: pink, blue, red, green, yellow, purple, white. `style`: progress, notched_6, notched_10, notched_12, notched_20.
A phase can set `bar_color` to change colour when it starts.

## Phases
- The first has `hp_below` 100, then falling values. A phase starts when health reaches its percent; a boss never goes back a phase.
- `message` shows on the action bar of players within 64 blocks when the phase starts (not phase 0).
- `on_enter`: a list of commands (no leading slash) run as the boss when the phase starts (for the first phase, when the fight starts): a sound, a particle burst, a title, a summon.
- `animations` (0.5): `{ "idle": "idle_hollow", "walk": "walk_hollow", "hit": "hit_hollow" }` replaces the boss's base clips while the phase lasts (any left out stay the boss's).
- `enter_animation` (0.4) plays when the phase starts (default: the boss's `phase_enter` clip; not for the first phase) and `enter_invulnerable` (ticks, 0 to 600) blocks damage meanwhile (not `/kill`); abilities wait until it ends.
- `ability_delay` is the pause between abilities. An ability's own `cooldown` also applies; the longer one wins. The same ability type never runs twice in a row when there is another choice. `weight` = pick chance.

## Abilities (19)
Every ability has `type`, `telegraph` (warning ticks), `cooldown`, `weight`, and optionally `max_uses` (above 0: at most that many times per fight; 1 = once; a lost fight resets the count).
Combos (0.5): `"then": [ {ability}, ... ]` (up to 6) run right after the ability, in order, each with its own warning, at the same target; a follow-up has no `then` of its own, and a phase change cancels the rest.
Example: `{ "type": "teleport", "telegraph": 16, "then": [ { "type": "cleave", "radius": 5, "telegraph": 16, "damage": 12 }, { "type": "shockwave", "radius": 7, "telegraph": 26, "damage": 14 } ] }`.
Damage reaches **players only** unless `"targets": "all"`, and never the boss, its parts or anything it summoned.
Animation (0.4, GeckoLib bosses): `"animation": "slam"` plays the clip `slam_windup` for the telegraph ticks, then `slam_release`; or name them yourself with `windup` and `release`. A missing clip is skipped. `"land": true` makes a flying boss land for the ability: chosen in the air, it lands first and then warns and strikes on the ground (0.7).
`"when"` (0.7): `any` (default), `air` (only picked while a flyer flies) or `ground` (only while it stands). A flyer starts nothing while it takes off, lands or dives.

| type | fields used | what it does |
|---|---|---|
| `aoe_circle` | radius, damage, at_target | ring warning, then damage in the circle (around the boss, or the target's spot, locked when the warning starts) |
| `cleave` (0.5) | radius, angle, damage | an arc in front of the boss: hits everyone within `radius` and within `angle` degrees (default 120, 360 = all round) of the direction locked when the warning starts; the boss stands still facing it while a flame outline shows the edge |
| `shockwave` | radius, damage, speed | hurts and knocks back players standing on the ground; jump it (a flame ring shows its reach, a smoke ring closes in and reaches the boss when it lands) |
| `projectile` | count, speed, damage, `projectile` | shots toward the target, spread if count > 1 |
| `beam` | radius (length), damage, at_target | instant line of damage along the locked direction; stops at walls. `at_target` (0.5) aims at the target's spot 1 block up, for a tall boss whose level beam would pass over players |
| `pull` | radius, speed, damage | drags players toward the boss |
| `dash` | speed, damage | lunge along the locked line, holding its speed for 10 ticks (covers about speed x 10 blocks), hurts the first player it touches |
| `leap` | radius, damage, speed, at_target | jumps to the locked spot and slams on landing |
| `teleport` | none | blinks behind the target; during the warning a ring of blue fire marks the landing spot (behind the target, following it) and a low teleport sound plays there |
| `summon` | mob, count | spawns helpers the boss's attacks never hurt; they are removed when the fight resets |
| `effect` | radius, `effect` | potion effect on players in range |
| `heal` | amount | heals that fraction of max health (0.25 = 25 %) |
| `shield` | duration, amount | for duration ticks the boss takes only (1 - amount) of damage |
| `shake_off` | damage, speed, amount | the boss shakes during the telegraph (climbers' stamina drains faster); then climbers holding jump pay `amount` of their stamina bar and hold on, the others take damage and are thrown `speed` away |
| `dive` (0.7) | damage, duration, radius, speed, at_target, land | hovers while a line is drawn to the locked spot, then flies it in `duration` ticks (default 8), hurting what it passes. With `land` it crashes there (`damage` in `radius`, knockback `speed`) and stays down `land_ticks` |
| `gust` (0.7) | radius, speed, damage | one great wingbeat: everyone in `radius` is thrown away at `speed` |
| `tail_strike` (0.7) | radius, angle, damage, speed | turns its back and sweeps the tail across an arc behind it, on the target's side |
| `lightning` (0.7) | radius, count, damage | a bolt marked under every player in `radius` (and `count - 1` more around them); each strikes within 2.5 blocks |
| `command` | command | runs a command as the boss (permission 2): the hook for WMD, Fantasia and vanilla effects |

`projectile` object: `kind` (`custom` or `fireball`), `particle` (trail), `lifetime` (ticks), `gravity` (0 to 1), `homing` (0 to 1), `explode_radius`.
Speed 1.0 is about 10 blocks a second. `effect` object: `id`, `duration`, `amplifier`.

## Hitbox parts (up to 12) and weak points
Each part is a box on the boss. Hits on it count against the boss, times `multiplier`: above 1 is a weak point, below 1 is armour. `size` is [width, height] and `offset` is [x, y, z]
from the boss's feet to the centre of the box, in world blocks (so it does not shrink or grow with the model scale); the offset turns with the boss. The body itself uses `body_multiplier`.
- `hp` above 0 makes it breakable: after that much damage it breaks, uses `broken_multiplier`, slows the boss by `break_slow` (0 to 1), shows `on_break_message` and runs `on_break_command`. A reset repairs it.
- `exposed_in`: phase ids where the part is open. In other phases it uses `closed_multiplier` (default 0.25). Empty list = always open.
- **Aiming:** crosshairs, arrows and our projectiles hit the NEAREST box along the line. Two things follow (both checked in the real game):
  1. A part nested inside the main body box can never be aimed at, because the body box is hit first. Set **`"body_hittable": false`** and the body box is skipped, so only parts can be aimed at (area damage, commands and explosions still hurt the boss). Then cover the whole boss with parts (a torso part with multiplier 1.0, legs, head).
  2. Parts that overlap along the line of sight shadow each other. Keep boxes apart, and make a weak point that must be reachable stick out from the body (for example a core at z +0.7).
- A sword's sweep attack also hits the main body for 1.0 whatever the parts say (vanilla behaviour, same for the Ender Dragon).
- `bone` (0.4, GeckoLib bosses): the part follows that bone of the model as it animates, computed on the server; `offset` is then from the bone's pivot, in the bone's own frame, in world blocks. The rig must also be in the data (see Animations below). Without `bone` the fixed offset stays.
- `climb_only` (0.4): only a player climbing this boss can hurt the part (a crystal on its back). Needs climb points.
- `hide_bone` (0.5, GeckoLib bosses): a bone of the model that every player stops seeing while the part is broken (a pauldron falls off); a reset shows it again.

## Wipe and reset
Once the boss has a target, if no living player is within `reset.radius` of its home for `grace_ticks` (everyone died or ran), or the boss is pulled 1.5 x that far from home,
it resets: heals (if `heal`), phase 0, parts repaired, back home, summons removed. `/encounter reset` does it by hand.
`on_reset` (0.5, top level): commands run as the boss when it resets, at home, before its summons go: undo what `on_enter` changed (put out braziers, remove a speed modifier).
`on_death` (0.5, top level): commands run as the boss the moment it dies, positioned at its home (so `~` is the arena, wherever it fell): tidy up after a win,
as `on_reset` does after a loss. `execute at @s run ...` reaches the spot where it fell. Example: `"on_death": ["fill ~-30 ~-2 ~-30 ~30 ~1 ~30 minecraft:soul_campfire[lit=false] replace minecraft:soul_campfire[lit=true]"]`.

## Starting a fight
A boss starts its fight when it has a target and a player is within `reset.radius` of its home. Before a fight, the nearest player it can see inside that
radius becomes its target at once (0.5; creative and spectator players are ignored), so walking into its hall starts the fight that moment.

## Respawn
Only for bosses made with `/encounter place <boss>` (a spawner, saved with the world). When it dies the clock starts; it returns when `cooldown_seconds` have passed
(`real_time` true counts real seconds, even with the server off; false counts game time) and at least `min_players` are within `radius` and `time_of_day` (any, day, night) fits.
Negative or missing `cooldown_seconds` = never. It waits until its chunk is loaded and never loads one.

## Loot
`mode` `drop`: all entries are rolled once and fall at the boss. `per_player`: each participant (every player who hurt the boss, plus their party members within 128 blocks) gets their own roll. `table` (optional) also runs a normal loot table. `xp` is experience.

## Models
- **Model folder:** `encounter_models` in the game folder is an always-on resource pack made by the mod. Put (or overwrite) `assets/<ns>/geo/entity/<id>.geo.json`, `textures/entity/<id>.png`, `animations/entity/<id>.animation.json` there and run `/encounter_models reload` (client command, same as F3+T, about 1 second). Living bosses change look; no restart. `/encounter_models folder` prints the path.
- `vanilla`: `id` is a texture path (default zombie). `scale` sets size. No model files.
- `geckolib`: `id` like `encounter:sample_geo` reads `assets/encounter/geo/entity/sample_geo.geo.json`, `textures/entity/sample_geo.png`,
  `animations/entity/sample_geo.animation.json` (animations `idle` and `walk`). See `test_geo.json`.

## Body size (0.4)
`"body": {"width": 2.0, "height": 4.9}`: the boss's collision box in world blocks (not multiplied by the model scale). Without it the box is 0.6 x 1.95 times `scale`.

## Animations (0.4, GeckoLib bosses)
```json
"animations": { "idle": "idle", "walk": "walk", "hit": "hit", "death": "death", "phase_enter": "phase_enter", "walk_speed": 3.0, "death_ticks": 0, "rig": "", "run": "run", "run_speed": 0 }
```
Clip names in the model's animation file (these are the defaults, the rig contract's names). The server decides what plays and every player sees the same: the
windup lasts exactly the telegraph. `walk_speed` = blocks per second the walk clip covers at normal speed (the Blender kit writes it), so feet do not slide.
`run` / `run_speed` (0.6): a third base loop for a fast boss (a quadruped's trot); with `run_speed` above 0 (blocks per second the run clip covers, from the Blender gates) it plays once the boss moves faster than halfway between `walk_speed` and `run_speed`, at its real ground speed. 0 = never.
`death_ticks` = how long the body stays dying (0 = the death clip's length + 10 ticks). `hit` plays on damage when nothing else is playing.
**Rig on the server:** bone parts and climb points need a copy of the model's geo and animation files in the data pack:
`data/<ns>/encounter/rig/<model id path>.geo.json` and `.animation.json` (`rig` names another one). Molang in clips reads as 0 on the server.

## Climbing (0.4)
```json
"climb": { "stamina": 100, "drain": 10, "shake_drain": 4, "regen": 25, "min_grab": 20, "reach": 2.0, "hop": 4.0, "hang": 1.5, "safe_fall": false,
  "points": [ { "id": "back_low", "bone": "torso", "offset": [0, 0.35, -0.65] } ] }
```
Up to 16 `points` (grips), each on a bone (or the boss's feet without `bone`), `offset` like a bone part's. Players see grips as small sparks.
Jump at a grip and press **use** to grab (within `reach` blocks of the hands, with at least `min_grab` stamina); one player per grip. While holding: **forward/back**
hop up/down, **left/right** sideways, to the best grip within `hop` blocks; **sneak** lets go; **hold jump** to brace against `shake_off`. Stamina drains `drain`
per second (times `shake_drain` while the boss shakes) and comes back `regen` per second off the boss; at 0 the player falls. `hang` = how far below the grip the
player's feet hang. `safe_fall` true = no fall damage after letting go or being thrown.

## Flying (0.4)
`"movement": {"mode": "fly", "fly_height": 5, "fly_speed": 0.5, "fly_distance": 5, "land_in": ["ground_phase"], "land_ticks": 40}`: the boss flies `fly_height`
above and `fly_distance` back from its target (above home without one). It lands in the phases of `land_in`, for abilities with `"land": true` (and `land_ticks`
after), and to die. Default `mode` is `walk`.
0.7 (D94 to D98): `"takeoff_ticks": 40, "landing_ticks": 32, "takeoff_blast": 7, "perch": true`: take-off and landing are moves of their
own that play the `takeoff` / `land` clips (the launch a third of the way in, the touch at the land clip's impact); `takeoff_blast` throws
back everything that close at the launch (no damage); `perch` keeps it on the ground until a fight starts. Animations gain `hover`, `fly`,
`takeoff`, `land`; an air clip is looked up as `<clip>_air` first (`bite` → `bite_air`). Parts: `exposed_in` may list `@grounded` or
`@airborne` (open while it stands / flies). Example: `data/encounter/encounter/boss/storm_wyrm.json` (Vaelith, the Storm Wyrm).

`"movement": {"wander": false}` (0.5) keeps a boss standing where it was placed until a fight starts (the Hollow King on his throne);
by default a boss with no target strolls about like a vanilla mob.

## Commands (operators)
`/encounter list`, `errors` (boss files that failed to load and why), `spawn <boss>` (one-off), `place <boss>` (comes back by its respawn rules), `spawners`, `respawn <spawner>`, `unplace <spawner>`, `reset`, `kill` (removes bosses, no loot).
`/encounter arena <structure> [corner] [rotation]` (0.5) places a structure file (e.g. `encounter:throne_hall`, the Hollow King's hall) with its smallest corner at `corner` (default: where you stand) and turns every boss marker in it into a placed spawner. A boss marker is a structure block in DATA mode whose metadata is `encounter:boss <boss id>` (e.g. `encounter:boss encounter:hollow_king`): put one in your own build, save it with a structure block, and `/encounter arena` gives it its boss.
