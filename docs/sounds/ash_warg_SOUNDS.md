# Ash Warg: sounds to make (0.6)

No sounds have been made yet; this is the list. Frames are at 20 fps from the start of the clip (frame 0 = 0.00 s). The footfall
and "fastest" frames were measured from the exported clips by `tools/blender/sound_cues.py`, not guessed:

```
python tools/blender/sound_cues.py tools/blender/out/ash_warg ash_warg jaw tail_4 head
```

The event ids are proposals in the mod's namespace (`encounter:boss.ash_warg.*`). Wire them with GeckoLib sound keyframes or the
boss JSON (`on_enter`). Vanilla stand-ins are given for testing.

**Weight:** a big wolf, light on its feet next to the Behemoth. Use one padded footstep set (4 variants: soft thud and claw
click), with volume by clip: walk 0.4, run 0.6, the pounce landing 1.2. The cinders in its fur hiss faintly on every big move.

## Base loops

| clip | frame(s) | event id | what it is | vanilla stand-in |
|---|---|---|---|---|
| idle (3.60 s) | 0 and 36 | `boss.ash_warg.breathe` | slow panting breath | `entity.wolf.pant` pitch 0.6, vol 0.4 |
| idle | 25, 59 | `boss.ash_warg.ear_flick` | a soft flap | `entity.wolf.shake` vol 0.15 |
| idle | 48 | `boss.ash_warg.step` | the back left foot shifts and sets down | `entity.wolf.step` vol 0.4 |
| idle | loop, any | `boss.ash_warg.cinders` | ember crackle in the ruff, random every 2 to 5 s | `block.campfire.crackle` vol 0.3 |
| walk (1.05 s) | 5, 10, 15, 21 | `boss.ash_warg.step` | front left, back right, front right and back left land (lateral sequence) | `entity.wolf.step` vol 0.4 |
| run (0.50 s) | 5, 10 | `boss.ash_warg.step` | diagonal pairs land together (trot): two footfalls a cycle, each doubled | `entity.wolf.step` vol 0.6 |
| run | 4 | `boss.ash_warg.pant` | a hard breath on each stride | `entity.wolf.pant` pitch 0.7 vol 0.5 |
| hit (0.60 s) | 1 | `boss.ash_warg.hurt` | a yelp and snarl (the head jerks fastest at f1) | `entity.wolf.hurt` pitch 0.6 |
| death (3.60 s) | 1 to 8 | `boss.ash_warg.death` | a hurt whine that breaks into a long dying growl | `entity.wolf.death` pitch 0.6 + `entity.wolf.whine` |
| death | 34, 54 | `boss.ash_warg.fall` | the front knees fold (f34), then the body hits the ground (f54) | `entity.player.attack.knockback` vol 0.6 |
| death | 60 to 72 | `boss.ash_warg.embers_out` | its cinders hiss and go out | `block.fire.extinguish` vol 0.5 |

## Pounce (leap; telegraph 16 ticks)

| clip | frame(s) | event id | what it is | vanilla stand-in |
|---|---|---|---|---|
| pounce_windup (0.80 s) | 2 | `boss.ash_warg.growl` | a low growl as it locks on (the tell you hear) | `entity.wolf.growl` pitch 0.6 |
| pounce_windup | 6, 8 | `boss.ash_warg.step` | the hind feet step up under the belly | `entity.wolf.step` vol 0.5 |
| pounce_windup | 7 to 14 | `boss.ash_warg.scrape` | claws dig in during the rump waggle | `block.gravel.step` vol 0.4 |
| pounce_release (1.30 s) | 1 | `boss.ash_warg.spring` | the spring: a snarl and a scatter of ash (jaw and head fastest at f1) | `entity.wolf.growl` pitch 0.8 + `entity.player.attack.sweep` pitch 1.4 |
| pounce_release | 17 | `boss.ash_warg.land` | front feet land: the slam (damage here) | `entity.generic.big_fall` + `entity.wolf.step` vol 1.2 |
| pounce_release | 17 | `boss.ash_warg.snap` | jaws snap shut on landing | `entity.evoker_fangs.attack` pitch 1.3 vol 0.6 |
| pounce_release | 19 | `boss.ash_warg.step` | hind feet land | `entity.wolf.step` vol 0.8 |
| pounce_release | 25, 26 | `boss.ash_warg.step` | it steps back into its stance | `entity.wolf.step` vol 0.4 |

## Howl (effect in hunt, summon in frenzy; telegraph 20 ticks; also the frenzy's `phase_enter`)

| clip | frame(s) | event id | what it is | vanilla stand-in |
|---|---|---|---|---|
| howl_windup (1.00 s) | 6 to 18 | `boss.ash_warg.inhale` | a long breath drawn in through the teeth | `entity.wolf.pant` pitch 0.5, vol 0.6 |
| howl_windup | 12, 15 | `boss.ash_warg.step` | the front feet set apart | `entity.wolf.step` vol 0.4 |
| howl_release (2.20 s) | 2 to 32 | `boss.ash_warg.howl` | the howl: rises over 4 frames, holds with a quaver, breaks off at f32 | `entity.wolf.howl` pitch 0.6 vol 2 |
| howl_release | 34 | `boss.ash_warg.huff` | the head drops and the jaw shuts (fastest f34): a short huff | `entity.wolf.pant` pitch 0.8 |
| howl_release | 34 to 43 | `boss.ash_warg.step` | the front feet step back in | `entity.wolf.step` vol 0.4 |
| phase_enter | as howl_release | (same) | the frenzy starts with the howl; `on_enter` already plays `entity.wolf.howl` | |

## Not tied to a clip

| when | event id | what it is | stand-in |
|---|---|---|---|
| the fight starts (hunt `on_enter`) | `boss.ash_warg.awaken` | a growl from the dark | `entity.wolf.growl` pitch 0.6 (already used) |
| the pack answers (frenzy summon) | `boss.ash_warg.pack` | distant answering howls, two or three voices | `entity.wolf.howl` pitch 0.9 and 1.1, vol 0.6 |
