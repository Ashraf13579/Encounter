# The Gravewarden: sounds to make (0.6)

No sounds have been made yet; this is the list. Frames are at 20 fps from the start of the clip (frame 0 = 0.00 s). The footfall
and "fastest" frames were measured from the exported clips by `tools/blender/sound_cues.py`, not guessed:

```
python tools/blender/sound_cues.py tools/blender/out/gravewarden gravewarden jaw right_item head
```

The event ids are proposals in the mod's namespace (`encounter:boss.gravewarden.*`). Wire them with GeckoLib sound keyframes or
the boss JSON (`on_enter`). Vanilla stand-ins are given for testing.

**Character:** dry bone and old iron. Every big move carries a rattle (bones knocking, the jaw chattering). The rattle is also the
tell: it starts when an attack's windup reaches its held pose. Footsteps are light clicks with a scrape of the greave scraps,
never thuds.

## Base loops

| clip | frame(s) | event id | what it is | vanilla stand-in |
|---|---|---|---|---|
| idle (5.60 s) | 0, 56 | `boss.gravewarden.breath` | a hollow rasp through the ribs (no lungs: air through bone) | `entity.skeleton.ambient` pitch 0.6, vol 0.3 |
| idle | 25 to 46 | `boss.gravewarden.creak` | the skull turns to look aside and back: a slow neck creak | `block.wood.step` pitch 0.5, vol 0.2 |
| idle | loop, any | `boss.gravewarden.soulfire` | a low hiss from the green fire in the ribs | `block.soul_sand.ambient` / `block.fire.ambient` pitch 0.6, vol 0.2 |
| walk (1.30 s) | 4, 17 | `boss.gravewarden.step` | right foot, left foot | `entity.skeleton.step` vol 0.6 |
| walk | 6, 19 | `boss.gravewarden.halberd_clink` | the halberd's head knocks once after each step | `block.chain.step` vol 0.2 |
| hit (0.55 s) | 1 | `boss.gravewarden.hurt` | bones knocked together, a dry crack (everything jerks fastest at f1) | `entity.skeleton.hurt` pitch 0.6 |
| death (3.80 s) | 1 | `boss.gravewarden.death` | the soul-fire gutters with a long rattling exhale | `entity.skeleton.death` pitch 0.5 + `block.fire.extinguish` |
| death | 10 to 24 | `boss.gravewarden.collapse` | a stagger step, then the knees hit the ground at f24 | `entity.skeleton.step` + `block.bone_block.fall` |
| death | 55, 70 | `boss.gravewarden.fall` | the left foot drags (f55); the slump lands over the halberd (f70) | `block.bone_block.break` vol 0.8, `block.chain.fall` |

## Abilities

| clip | frame(s) | event id | what it is | vanilla stand-in |
|---|---|---|---|---|
| sweep_windup (1.00 s, 20 ticks) | 3 to 11 | `boss.gravewarden.coil` | he coils to his right, the halberd rising over the shoulder | `entity.player.attack.sweep` reversed / `block.chain.step` |
| sweep_windup | 12 to 19 | `boss.gravewarden.rattle` | the tell: bones rattle while the halberd is held high | `entity.skeleton.step` x3 quick, pitch 1.4 |
| sweep_windup | 20 | `boss.gravewarden.swing` | the cut starts: a heavy whoosh (the halberd's head is fastest here) | `entity.player.attack.sweep` pitch 0.6 |
| sweep_release (1.10 s) | 0 to 2 | `boss.gravewarden.sweep_hit` | the cleave lands across the front | `entity.player.attack.strong` pitch 0.7 |
| sweep_release | 6 | `boss.gravewarden.step` | the left foot steps to catch the swing | `entity.skeleton.step` vol 0.7 |
| chop_windup (1.20 s, 24 ticks) | 4 to 12 | `boss.gravewarden.raise` | the halberd goes up behind the head | `block.chain.step` pitch 0.7 |
| chop_windup | 14 to 23 | `boss.gravewarden.rattle` | the tell: held overhead, rattling, the jaw chatters | `entity.skeleton.step` x4 quick, pitch 1.4 |
| chop_windup | 24 | `boss.gravewarden.chop_swing` | the blade comes down: the fastest move it makes | `entity.player.attack.sweep` pitch 0.5 |
| chop_release (1.40 s) | 0 | `boss.gravewarden.chop_hit` | the blade bites the ground: shockwave (jump it) | `entity.generic.explode` vol 0.5 + `block.gravel.break` |
| chop_release | 20 to 22 | `boss.gravewarden.wrench` | the stuck blade is wrenched out of the ground | `block.gravel.hit` + `block.chain.break` pitch 0.7 |
| phase_enter (1.80 s) | 6 to 26 | `boss.gravewarden.risen` | risen: the soul-fire roars up, the head goes back, the jaw drops and rattles | `entity.wither_skeleton.ambient` pitch 0.5 + `item.firecharge.use` |

The `risen` phase's summon (2 skeletons) uses the chop: the summon's sound is `chop_hit` plus `entity.zombie_villager.cure` at low
volume as the ground breaks.
