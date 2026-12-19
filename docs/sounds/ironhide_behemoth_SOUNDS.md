# Ironhide Behemoth: sounds to make (0.6)

No sounds are made yet; this is the list. Frames are at 20 fps from the start of the clip (frame 0 = 0.00 s). Footfalls and "fastest"
frames were measured from the exported clips by `tools/blender/sound_cues.py`, not guessed:

```
python tools/blender/sound_cues.py tools/blender/out/ironhide_behemoth ironhide_behemoth jaw tail_6 head
```

Event ids are proposals in the mod's namespace (`encounter:boss.ironhide_behemoth.*`). Wire them with GeckoLib sound keyframes or the
boss JSON (`on_enter`, `on_break_command`). Vanilla stand-ins are given for testing.

**Weight:** every footfall of this beast is heavy. Use one footstep set (4 to 6 variants, low thud plus a chain jingle and a creak of the
tower's timbers) for every landing below, with volume by clip: walk 0.7, run 1.0, stomp 1.3.

## Base loops

| clip | frame(s) | event id | what it is | vanilla stand-in |
|---|---|---|---|---|
| idle (4.40 s) | 0 and 44 | `boss.ironhide_behemoth.breathe` | slow bellows breath, in then out | `entity.ravager.ambient` pitch 0.5, vol 0.4 |
| idle | 25, 59 | `boss.ironhide_behemoth.ear_flick` | leather flap | `entity.horse.saddle` vol 0.2 |
| idle | 48 | `boss.ironhide_behemoth.step` | the back left foot shuffles and lands | `entity.ravager.step` |
| idle | loop, any | `boss.ironhide_behemoth.tower_creak` | timber and chain creak, random every 3 to 6 s | `block.chain.step` + `block.wood.step` |
| walk (1.50 s) | 7, 15, 22, 30 | `boss.ironhide_behemoth.step` | front left, back right, front right, back left land (lateral sequence) | `entity.ravager.step` vol 0.7 |
| walk | 12 | `boss.ironhide_behemoth.chain_swing` | hanging chains swing at the tail's fastest | `block.chain.hit` vol 0.3 |
| run (0.74 s) | 7, 15 | `boss.ironhide_behemoth.step_heavy` | diagonal pairs land together (trot): front left + back right, then front right + back left | `entity.ravager.step` pitch 0.8 |
| run | 4 | `boss.ironhide_behemoth.snort` | a breath at each head bob | `entity.ravager.ambient` pitch 0.7, vol 0.3 |

## Reactions and phases

| clip | frame(s) | event id | what it is | vanilla stand-in |
|---|---|---|---|---|
| hit (0.60 s) | 1 | `boss.ironhide_behemoth.hurt` | grunt plus armour clank (head and jaw snap at f1) | `entity.ravager.hurt` |
| death (4.60 s) | 2 | `boss.ironhide_behemoth.death_bellow` | a long dying bellow | `entity.ravager.death` pitch 0.6 |
| death | about 30 to 50 | `boss.ironhide_behemoth.knees_buckle` | front knees hit the ground, then the hind legs | `entity.ravager.step` x2 |
| death | 89 | `boss.ironhide_behemoth.collapse` | the body and tower crash on their side (the tail's last swing ends at f91) | `entity.generic.explode` vol 0.5 + `block.stone.break` |
| phase_enter_rampage (2.40 s) | 33 | `boss.ironhide_behemoth.roar` | the roar at the top of the rear (jaw opens fastest f33) | `entity.ravager.roar` pitch 0.5 |
| phase_enter_rampage | 34 | `boss.ironhide_behemoth.land_heavy` | both front feet crash down | `entity.ravager.stunned` |
| phase_enter_unbound (2.80 s) | 19 | `boss.ironhide_behemoth.buck_land` | the hind feet land after the buck (tail whips f26) | `entity.ravager.step` vol 1.3 |
| phase_enter_unbound | 20 to 30 | `boss.ironhide_behemoth.chains_strain` | chains snap taut, iron groans | `block.chain.break` |
| phase_enter_unbound | 46 | `boss.ironhide_behemoth.roar` | the half-rear roar (jaw fastest f46) | `entity.ravager.roar` pitch 0.4 |
| phase_enter_unbound | 47 | `boss.ironhide_behemoth.land_heavy` | front feet down | `entity.ravager.stunned` |

## Abilities (windup then release; the release's first frames are when the fight deals the damage)

| clip | frame(s) | event id | what it is | vanilla stand-in |
|---|---|---|---|---|
| charge_windup (1.50 s, 30 t) | 9, 17 | `boss.ironhide_behemoth.scrape` | the front right hoof scrapes the ground, twice | `block.gravel.break` pitch 0.6 |
| charge_windup | 20 to 30 | `boss.ironhide_behemoth.snort_build` | rising snorts as it coils | `entity.ravager.ambient` pitch 0.6 to 0.9 |
| charge_release (1.40 s) | 0 to 3 | `boss.ironhide_behemoth.charge_burst` | it explodes forward: bellow plus the tower lurching | `entity.ravager.roar` pitch 0.8 |
| charge_release | 3, 4, 10, 14, 15 | `boss.ironhide_behemoth.step_heavy` | gallop footfalls | `entity.ravager.step` |
| charge_release | 15 to 21 | `boss.ironhide_behemoth.skid` | the skid and brace; the head shakes (jaw f21) | `block.gravel.step` x3 |
| stomp_windup (1.20 s, 24 t) | 9 | `boss.ironhide_behemoth.rear_grunt` | it heaves up onto its hind legs | `entity.ravager.attack` pitch 0.6 |
| stomp_windup | 17 to 24 | `boss.ironhide_behemoth.tower_tilt` | the tower leans back: timbers groan, the brazier rattles | `block.wood.break` vol 0.4 |
| stomp_release (1.30 s) | 3 | `boss.ironhide_behemoth.stomp_impact` | both front feet crash down (0.15 s; the aoe lands at 0): THE impact | `entity.generic.explode` pitch 0.6 + `entity.ravager.stunned` |
| stomp_release | 9 | `boss.ironhide_behemoth.chain_swing` | the chains swing forward | `block.chain.hit` |
| tail_sweep_windup (1.20 s, 24 t) | 12, 15 | `boss.ironhide_behemoth.step` | the hind feet step aside | `entity.ravager.step` |
| tail_sweep_windup | 17 | `boss.ironhide_behemoth.tail_coil` | leather and iron creak as the tail coils | `entity.horse.armor` |
| tail_sweep_release (1.10 s) | 2 | `boss.ironhide_behemoth.tail_whip` | the club whips through (fastest f2) and slams (the shockwave) | `entity.player.attack.sweep` pitch 0.5 + `entity.generic.explode` vol 0.5 |
| roar_windup (1.00 s, 20 t) | 4 to 20 | `boss.ironhide_behemoth.inhale` | a long draw of breath | `entity.ravager.ambient` reversed or `entity.horse.breathe` pitch 0.4 |
| roar_release (1.70 s) | 1 | `boss.ironhide_behemoth.roar` | the roar (jaw fastest f1), with the slowness | `entity.ravager.roar` |
| roar_release | 25 | `boss.ironhide_behemoth.snort` | the closing snort | `entity.ravager.ambient` pitch 0.8 |
| shake_windup (1.50 s, 30 t) | 6, 8, 10, 12 | `boss.ironhide_behemoth.step` | four bracing steps | `entity.ravager.step` |
| shake_windup | 12 to 30 | `boss.ironhide_behemoth.growl` | a low growl and trembling chains (warns the climbers) | `entity.ravager.ambient` pitch 0.5 + `block.chain.step` |
| shake_release (1.50 s) | 4 | `boss.ironhide_behemoth.shake` | the violent shake: chains thrashing, timbers clattering | `block.chain.break` + `entity.horse.armor` |
| shake_release | 25 to 29 | `boss.ironhide_behemoth.step` | it steps back in | `entity.ravager.step` |
| gore_windup (0.70 s, 14 t) | 10 | `boss.ironhide_behemoth.step` | the left front foot plants for the drive | `entity.ravager.step` |
| gore_release (1.00 s) | 1 | `boss.ironhide_behemoth.gore` | the tusk hook (fastest f1): a whoosh and grunt | `entity.ravager.attack` + `entity.player.attack.sweep` pitch 0.6 |
| gore_release | 4, 16 | `boss.ironhide_behemoth.step` | both front feet brace into the hook (f4), then one steps back | `entity.ravager.step` |

## Not tied to a clip

| when | event id | what it is | stand-in |
|---|---|---|---|
| a greave breaks (`on_break_command`) | `boss.ironhide_behemoth.greave_break` | iron splits and falls | `block.anvil.destroy` pitch 0.6 (already used) |
| an anchor tears | `boss.ironhide_behemoth.anchor_tear` | a chain snaps, the harness slackens | `block.chain.break` + `item.shield.break` |
| the fight starts (siege `on_enter`) | `boss.ironhide_behemoth.awaken` | distant roar | `entity.ravager.roar` pitch 0.5 (already used) |
| the brazier (loop while alive) | `boss.ironhide_behemoth.brazier` | crackling fire on top of the tower | `block.fire.ambient` |
