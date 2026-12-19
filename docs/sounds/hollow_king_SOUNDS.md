# The Hollow King: sound sheet

What the Hollow King should sound like, clip by clip and event by event. **No sounds are made or registered yet** (Ashraf: leave
sounds be). This sheet is the brief for when they are. Ids follow the existing `sounds.json` style
(`music.hollow_king.duel`, ...): an event `hollow_king.<name>` in the `encounter` namespace, which gives `encounter:hollow_king.<name>`.

Timing comes from the clips as built by `tools/blender/hollow_king.py` (C76).
- **f** is the frame at 20 fps (a game tick). **t** is in seconds from the start of the clip.
- **Windups** are stretched by the fight's animator to the ability's telegraph (`telegraph` ticks in `hollow_king.json`). Their
  times are therefore also given as a **fraction u** of the windup, so the cue stays on its pose whatever the telegraph is.
- **Releases** always play at their own length.
- **Where the damage lands.** For cleave, beam, summon, shockwave (kingsfall), shake_off and teleport, the damage lands on the
  release's first frame. That cue belongs at **release f0**, played from the ability's `execute`, not from the animation. Leap
  (slam) lands when the boss touches the ground (`startSlam`), about 1 s into `slam_release`.

Volumes are relative: **L** loud (heard 32+ blocks away), **M** medium, **S** soft (within about 12 blocks). "Var" is the number of
variations worth recording, so repeats do not sound mechanical.

## Character

- **The armour.** He is a hollow suit of armour: heavy plate with nothing inside, so **metal on metal, not flesh**. Plates scrape,
  and rivets and hinges creak. The two chest doors have their own hinge squeal and clang.
- **The heart.** The ghost-fire heart has a low, muffled double beat (lub-dub), heard only up close. In phase 3 (doors open) it is
  louder and faster, with a hiss of cold flame.
- **Phase 3 (hollow).** The same set, but sounds catch and stutter, the way the animation does: rattles, short metallic twitches,
  breath that rasps through an empty helm.
- **The crown and the belt.** The crown pendants and the belt chain add small jingles, but only on fast moves (they swing then).
  Keep them under the plate sounds.

## Always-on and movement

| id | clip / trigger | timing | what it is | vol | var |
|---|---|---|---|---|---|
| `hollow_king.step` | `walk` | f5 (t 0.25) right foot, f17 (t 0.85) left foot | sabaton on stone: a heavy, flat iron thud with a short scrape. No ring. | M | 4 |
| `hollow_king.armor_shift` | `walk` | f6, f18 (just after each step, as the weight settles and the sword bounces) | plate lames clacking against each other, plus the faulds and the belt chain | S | 4 |
| `hollow_king.step_hollow` | `walk_hollow` | f5 right, f17 left; the left one is louder, because the lurch lands on it | the same thud, then a scrape as the dragging foot catches | M | 4 |
| `hollow_king.breath` | `idle` | f0 and f64 (t 0 and 3.2): two breaths per 6.4 s loop | a slow inhale through the visor slit: hollow, airy, metallic ring at the end | S | 3 |
| `hollow_king.creak` | `idle` | f32 (t 1.6) and f96 (t 4.8): the weight shift peaks onto each foot | a slow leather and plate creak | S | 3 |
| `hollow_king.breath_hollow` | `idle_hollow` | irregular: f0, f40, f70, f110 | a ragged, rasping breath that catches halfway | S | 4 |
| `hollow_king.twitch` | `idle_hollow` | f18 (head snap), f46 (shoulder jerk), f74 (head snap), f91 (lurch and knee buckle, the loudest), f112 and f116 (two head ticks) | a short metallic rattle and jerk: the armour moving with nobody inside | S-M | 6 |
| `hollow_king.heartbeat` | `idle_hollow`, `walk_hollow`, phase 3 clips | every beat of the heart: 9 per idle_hollow loop (every 0.71 s), double beat at +0 and +0.13 s | the heart: a deep muffled lub-dub with a breath of cold flame | S | 2 |
| `hollow_king.hurt` | `hit` f1 | the flinch snaps in 0.06 s | a plate struck: a dull clang, a scrape, a short exhale through the helm | M | 4 |
| `hollow_king.hurt_hollow` | `hit_hollow` f1, then f6 (the head twitch) | | the same clang, but the doors rattle on their hinges (the chest is open) | M | 4 |

## Abilities

Each line gives its clip, then its cue at u (windups) or f/t (releases).

### Cleave (`cleave`, `cleave_hollow`), a horizontal sweep

| id | timing | what it is | vol |
|---|---|---|---|
| `hollow_king.cleave_draw` | windup u 0.13 to 0.5 | the sword drawn back across the body: a low scrape of steel past the pauldron, then the armour creaks as he coils | M |
| `hollow_king.cleave_strain` | windup u 0.62 to 0.86 | a held breath; the plates tremble faintly | S |
| `hollow_king.cleave_swing` | windup u 0.86 to 1.0, into release f0 | the whoosh of a greatsword: a heavy, low swish, 0.25 s, peaking at the seam | L |
| `hollow_king.cleave_hit` | release f0 (the damage) | the impact: a heavy cut, the blade biting | L |
| `hollow_king.step` | release f0 to f4 | the left foot steps to catch the weight | M |
| `hollow_king.armor_shift` | release f8 | the follow-through settles: a clack of the lames | S |

Hollow variant: a stutter in the windup at u 0.4 to 0.64 (the motion catches and slips back), so add a short metal "tick" at
u 0.52. A head-twitch rattle at windup u 0.3 and release t 0.4.

### Dash (`lunge`, `lunge_hollow`), the thrust

| id | timing | what it is | vol |
|---|---|---|---|
| `hollow_king.crouch` | windup u 0.12 to 0.55 | knees drop, the weight goes back: a deep plate creak, the sabatons grind | M |
| `hollow_king.lunge_charge` | windup u 0.6 to 1.0 | a rising strain: a low hum, the armour trembling | S |
| `hollow_king.lunge_push` | release f0 (the dash starts) | **the push-off**: a boom of the back foot driving against the stone (the server's dash impulse starts here) | L |
| `hollow_king.lunge_swing` | release f0 to f3 | a short, sharp stab of air | M |
| `hollow_king.step_heavy` | release f8 (t 0.42) | lands on the front knee: a hard thud, and the armour compresses | M |

### Leap (`slam`), the big jump

| id | timing | what it is | vol |
|---|---|---|---|
| `hollow_king.crouch` | windup u 0.12 to 0.4, and again u 0.72 to 1.0 (the deep load) | a deep creak; the second one is longer and strained | M |
| `hollow_king.leap` | release f0 (vy 0.75: he leaves the ground) | **the launch**: the stone cracks under his feet, there is a heavy whoosh, and the cape snaps | L |
| `hollow_king.airborne` | release f2 to f18 | the cape and the tabard flapping, a faint whistle of air past the plates | S |
| `hollow_king.slam` | when he lands (`startSlam`, about release f19 to f20, t 0.95 to 1.0) | the sword and his full weight hit the ground: a deep boom, stone breaking, the plates crashing | L |
| `hollow_king.armor_shift` | release f22 to f27 | the shudder after the impact: a rattle settling | M |

### Guard (`guard`), the shield

| id | timing | what it is | vol |
|---|---|---|---|
| `hollow_king.guard_raise` | windup u 0.16 to 0.62 | blade turned flat across the body: a steel slide | M |
| `hollow_king.guard_set` | windup u 0.62 (the guard locks) | a hard clank: the blade set, the knees braced | M |
| `hollow_king.guard_hum` | release f0 to f16 (while the shield is up) | a dull resonant hum; the plates tremble | S |

### Summon (`summon`), the court answers

| id | timing | what it is | vol |
|---|---|---|---|
| `hollow_king.bow` | windup u 0.0 to 0.17 | the head bows: a creak of the gorget | S |
| `hollow_king.summon_raise` | windup u 0.17 to 0.5 | the sword raised to the sky: a long rising ring of steel | M |
| `hollow_king.summon_call` | windup u 0.5 to 0.86 (held, shaking) | the call: a low choir-like hum of ghost-fire building, the armour trembling | L |
| `hollow_king.summon_plant` | release f0 (the damage and the spawn) | the sword driven into the stone: a cracking stab and a deep boom | L |
| `hollow_king.kneel` | release f0 to f2 | one knee hitting the ground | M |

### Beam (`beam`, `beam_hollow`)

| id | timing | what it is | vol |
|---|---|---|---|
| `hollow_king.step` | windup u 0.12 to 0.42 | the left foot steps out to set his stance | M |
| `hollow_king.beam_charge` | windup u 0.4 to 1.0 | the charge: a rising whine of cold fire; the trembling grows | L |
| `hollow_king.beam_fire` | release f0 (the damage) | the beam: a burst, then a sustained crackling roar for the beam's life (stop it with the beam, not with the clip) | L |
| `hollow_king.armor_shift` | release f1 | the recoil kicks the body back: a plate clack | M |

### Shake off (`shake`, `shake_hollow`)

| id | timing | what it is | vol |
|---|---|---|---|
| `hollow_king.brace` | windup u 0.2 to 0.55 | shoulders up, arms in: a long creak | M |
| `hollow_king.shake_strain` | windup u 0.45 to 0.92 | the strain building: a rattling tremble | M |
| `hollow_king.shake_off` | release f0 (the damage and the push) | the wrench: a burst of plates crashing and the cape snapping | L |
| `hollow_king.step` | release f2 to f6 (right foot), f7 to f11 (left foot) | he stamps to keep his feet | M |
| `hollow_king.armor_shift` | release f2, f6, f11 (the three twists) | plates slamming side to side | M |

### Teleport (`teleport`), phase 3

| id | timing | what it is | vol |
|---|---|---|---|
| `hollow_king.crouch` | windup u 0.18 to 0.65 | a deep crouch; the cape lifts on its own | M |
| `hollow_king.teleport_gather` | windup u 0.2 to 1.0 | ghost-fire gathering: a rising hiss with a distorted, reversed-sounding swell | L |
| `hollow_king.teleport_out` | release f0 at the old spot (the move) | a vanishing whump, the air rushing in | L |
| `hollow_king.teleport_in` | release f0 at the new spot | the arrival: a cold burst; he lands crouched (an iron thud) | L |

### Kingsfall (`kingsfall`), the phase 3 shockwave

| id | timing | what it is | vol |
|---|---|---|---|
| `hollow_king.crouch` | windup u 0.0 to 0.15 | knees drop | M |
| `hollow_king.kingsfall_rise` | windup u 0.15 to 0.55 | rises tall onto his toes, the sword overhead: a long rising ring of steel, the doors creaking open further | M |
| `hollow_king.kingsfall_hold` | windup u 0.55 to 0.86 | a held, trembling silence: only the heart, loud and fast | S |
| `hollow_king.kingsfall_swing` | windup u 0.86 to 1.0 | the downswing: a huge whoosh | L |
| `hollow_king.kingsfall_impact` | release f0 (the shockwave) | the biggest sound in the fight: a deep boom, stone shattering, then a rolling rumble outward with the ring | L |
| `hollow_king.armor_shift` | release f1 to f9 | the shudder after the impact | M |

## Phase entries and death

| id | clip | timing | what it is | vol |
|---|---|---|---|---|
| `hollow_king.salute` | `phase_enter_duel` | f5 to f14 (sword raised before the visor), f34 to f39 (the sweep down to the side) | a ringing draw of steel, then a sharp swish as the blade sweeps out | M |
| `hollow_king.court_call` | `phase_enter_court` (and `phase_enter`) | f8 (bow), f19 to f40 (sword to the sky, shaking) | the call to the court: a low horn-like drone under ringing steel | L |
| `hollow_king.convulse` | `phase_enter_hollow` | f5 (struck from inside), f5 to f26 (convulsions), f12 and f19 (twitches) | a deep internal clang, plates rattling hard | L |
| `hollow_king.doors_rattle` | `phase_enter_hollow` | f7 to f29 | the chest doors straining on their hinges: fast iron knocking | M |
| `hollow_king.doors_burst` | `phase_enter_hollow` | f29 to f32 | the doors burst open: two hinge squeals and a clang; the ghost-fire roars out | L |
| `hollow_king.roar` | `phase_enter_hollow` | f32 to f50 | the roar through the helm: inhuman, metallic, with cold-flame hiss | L |
| `hollow_king.death_recoil` | `death` | f2 | the killing blow: a hard clang, the body thrown back | L |
| `hollow_king.death_stagger` | `death` | f6 to f12 (a stumbling step), f17 (knees buckle) | scraping steps, the armour sagging | M |
| `hollow_king.death_kneel` | `death` | f24 (he drops to one knee) | a heavy knee impact on stone | M |
| `hollow_king.heartbeat_slow` | `death` | beats at f0, f20, f40, then f50, f82 (slowing), then none after f68 | the heart slowing and stopping (the last beat quieter) | S |
| `hollow_king.death_slump` | `death` | f70 (slumps over the sword), f74 (settles) | a long creak, a final clank, and silence | M |

## Summary of ids

Movement and idle: `step`, `step_hollow`, `step_heavy`, `armor_shift`, `breath`, `breath_hollow`, `creak`, `twitch`, `heartbeat`,
`heartbeat_slow`, `hurt`, `hurt_hollow`.

Abilities: `cleave_draw`, `cleave_strain`, `cleave_swing`, `cleave_hit`, `crouch`, `lunge_charge`, `lunge_push`, `lunge_swing`,
`leap`, `airborne`, `slam`, `guard_raise`, `guard_set`, `guard_hum`, `bow`, `summon_raise`, `summon_call`, `summon_plant`, `kneel`,
`beam_charge`, `beam_fire`, `brace`, `shake_strain`, `shake_off`, `teleport_gather`, `teleport_out`, `teleport_in`,
`kingsfall_rise`, `kingsfall_hold`, `kingsfall_swing`, `kingsfall_impact`.

Phases and death: `salute`, `court_call`, `convulse`, `doors_rattle`, `doors_burst`, `roar`, `death_recoil`, `death_stagger`,
`death_kneel`, `death_slump`.

All are `encounter:hollow_king.<name>`.

## Hooking them up (for whoever adds them)

- **Cues tied to the damage go in code, not in the animation.** These are the `*_hit`, `*_fire`, `*_plant`, `*_push`, `leap`,
  `slam`, `teleport_*`, `kingsfall_impact` and `shake_off` sounds. Play them from the ability's `execute` (or from `startSlam` for
  the leap), so they stay exact even when a telegraph is stretched.
- **Body sounds can be GeckoLib sound keyframes.** Steps, creaks, breath, twitches and swings can go on the clips
  (`sound_effects` in the animation JSON, keyed by the clip times above). They then move with the animation's speed. Windups are
  speed-scaled to the telegraph, so their keyframes stay on the right pose.
- `slam_hollow` exists as a clip but the hollow phase does not use it (it uses teleport and kingsfall), so it needs no sounds of
  its own.
