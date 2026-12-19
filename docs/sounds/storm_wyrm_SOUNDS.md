# Vaelith, the Storm Wyrm: sound list (0.7)

The sounds she needs. None exist yet: the fight plays vanilla stand-ins (right-hand column) until these are made. Every name is
a sound event `encounter:storm_wyrm.<name>` (file `assets/encounter/sounds/storm_wyrm/<name>*.ogg`, mono, 44.1 kHz, so Minecraft
places it in 3D). "Variants" means several takes picked at random, so repeats don't sound mechanical.

Character: huge, old, more weather than animal. Low wind and leather for the body, thunder and crackle for the storm in her. No
roaring lion: think a gale through a canyon, with a reptile's hiss on top.

| Name | When | Length | Variants | Notes | Stand-in now |
|---|---|---|---|---|---|
| `flap` | each downbeat of `hover` / `fly`, the take-off's first beats | 0.4 s | 4 | heavy leather sail snapping open, a gust of air; lower pitch on the take-off's launch beat | `ender_dragon.flap` |
| `glide` | loop while flying fast (`fly` glide) | 3 s loop | 1 | wind over membranes, soft, seamless loop | none |
| `takeoff_launch` | the launch at 1/3 of take-off | 1.0 s | 2 | claws scraping stone, a grunt, a huge wingbeat with debris | `ender_dragon.flap` |
| `land_impact` | the touch frame of `land` | 0.8 s | 2 | weight hitting ground, claws, a settling exhale | none |
| `step` | `walk` foot plants | 0.3 s | 4 | heavy clawed foot, gravel | entity default |
| `idle_breath` | `idle`, every few seconds | 2 s | 3 | slow deep breath with a faint electric crackle at the top | none |
| `hurt` | `hit` / `hit_air` | 0.6 s | 4 | short sharp hiss-snarl | entity default |
| `death` | `death` | 3 s | 1 | a long falling cry that breaks into a rumble; the core's hum dies out | entity default |
| `death_air` | `death_air` | 3.2 s | 1 | the cry, wind rushing while she falls, the crash at 1.4 s | entity default |
| `phase_tempest` | entering tempest (`phase_enter`) | 2.4 s | 1 | a rising roar, wings cracking open | entity default |
| `phase_storm` | entering storm (`phase_enter_storm`) | 2.8 s | 1 | roar into a thunderclap; the core flares | entity default |
| `breath_charge` | `breath_windup` | 1.5 s | 1 | inhale, building electric whine and crackle | none |
| `breath` | `breath_release` (the beam) | 1.4 s | 1 | a roaring stream of crackling lightning, loopable middle | beam's own |
| `dive_warn` | `dive_windup` (the line is drawn) | 1.25 s | 1 | a screech that falls in pitch | `phantom.swoop` |
| `dive` | the dive's travel | 0.6 s | 2 | wind tearing past, a whistle | none |
| `crash` | a crashing dive hitting the ground | 1.5 s | 1 | an explosion-sized impact, rocks, a thunder tail | `generic.explode` |
| `crash_roar` | the roar after the crash (`crash_release` at 1.25 s) | 1.2 s | 1 | defiant roar, close and dry | none |
| `gust_rise` | `gust_windup` / `gust_air_windup` | 1.0 s | 1 | wings drawn up, air sucked in | `ender_dragon.flap` |
| `gust` | the gust's downbeat | 1.0 s | 2 | a gale blast, dust, a deep whump | `ender_dragon.flap` |
| `tail_swish` | `tail_release` sweep | 0.6 s | 2 | a heavy whip whoosh ending in a crack (the blade) | `player.attack.sweep` |
| `bite` | `bite_release` | 0.5 s | 3 | jaws snapping shut, teeth on teeth | none |
| `shake` | `shake_release` | 1.1 s | 1 | scales rattling, a frustrated snarl | none |
| `storm_call` | `roar_release` / `roar_air_release` (lightning) | 1.8 s | 1 | a roar that the sky answers: rolling thunder rising under it | `ender_dragon.growl` |
| `strike_mark` | a lightning mark appearing under a player | 0.8 s | 2 | a rising static buzz (the cue to move) | `lightning_bolt.thunder` |
| `strike` | a bolt landing | 1.0 s | 3 | a close, dry thunderclap (no long tail: several land at once) | `lightning_bolt.impact` |
| `core_hum` | loop while the core is open (`@grounded`) | 2 s loop | 1 | an electric heartbeat hum, quiet, 3D, so players find the weak point by ear | none |
| `wing_break` | a wing part breaking | 1.2 s | 1 | membrane tearing, a pained shriek, the fall starting | part break default |

## Wiring them up (for whoever adds the files)
1. Add the `.ogg` files and their events to `assets/encounter/sounds.json` (as the Hollow King's music events are).
2. Replace the stand-ins in `boss/ability/SkyAbilities.java` and `boss/BossFlight.java` with the events. A data-driven `sounds`
   block in the boss file (per clip / per ability) would let map makers swap them without code: proposed for 0.8.
3. The clip-timed ones (`flap`, `step`, `land_impact`, the death's crash) are best fired by GeckoLib sound keyframes in the animation
   file (the Blender pipeline can write them at the clip's contact frames: `land` touch 0.55 s, `crash_release` 0.4 s,
   `death_air` 1.4 s, `takeoff` launch 0.65 s).
