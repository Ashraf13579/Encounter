# Quality gates: ash_warg (quadruped, scale 1)

```
PASS  rig: required bones          all 18 present
PASS  rig: parents                 as the contract says
PASS  rig: unique bone names       ok
PASS  rig: right is -x             right_* pivots at -x, left_* at +x
PASS  count: bones                 24 (max 80)
PASS  count: cubes                 89 (max 800)
PASS  texture: size matches geo    png 128x256, geo 128x256
PASS  texture: size                128x256 (powers of two, max 1024)
PASS  glowmask: size               128x256
PASS  geometry: no zero-size cubes ok
PASS  geometry: whole-unit sizes   ok
PASS  texture: UVs inside          ok
PASS  texture: no shared texels    ok
PASS  texture: texel density       16.0 to 16.0 texels per block in game at scale 1 (want 8 to 32, even)
PASS  texture: faces painted       ok
PASS  glowmask: present            240 glowing texels
PASS  glowmask: on the model       ok
PASS  glowmask: head               12 glowing texels on bone head
PASS  glowmask: chest              44 glowing texels on bone chest
PASS  glowmask: body               66 glowing texels on bone body
PASS  glowmask: neck               76 glowing texels on bone neck
PASS  glowmask: tail_4             42 glowing texels on bone tail_4
PASS  pose: feet on the ground     lowest point y=0.00 units (want 0)
PASS  pose: height in game         2.94 blocks at scale 1 (want 2 to 8)
PASS  geometry: no floating parts  every cube touches the body
PASS  geo: visible bounds          cover the model
PASS  anim: idle                   present, loop=true
PASS  anim: walk                   present, loop=true
PASS  anim: hit                    present, loop=false
PASS  anim: death                  present, loop="hold_on_last_frame"
PASS  anim: phase_enter            present, loop=false
PASS  anim: windup/release pairs   pairs: howl, pounce
PASS  anim: howl windup->release   last windup pose = first release pose (max gap 0.1)
PASS  anim: pounce windup->release last windup pose = first release pose (max gap 0.5)
PASS  anim: idle loops cleanly     first = last key (max gap 0.00)
PASS  anim: idle ground            lowest point stays between -0.1 and -0.0 units (allowed -1.5 to 2)
PASS  anim: walk loops cleanly     first = last key (max gap 0.00)
PASS  anim: walk ground            lowest point stays between -0.1 and -0.0 units (allowed -1.5 to 4)
PASS  anim: run loops cleanly      first = last key (max gap 0.00)
PASS  anim: run ground             lowest point stays between -0.6 and 0.2 units (allowed -1.5 to 4)
PASS  anim: death ground           lowest point stays between -0.0 and 0.0 units (allowed -6 to 60)
PASS  anim: run                    present, loop=true
PASS  anim: idle feet planted      grounded feet slip 0.17 units/s (90th pct, worst 30.15) against a ground speed of -0.00 (allowed 1.00)
PASS  anim: walk feet planted      grounded feet slip 0.22 units/s (90th pct, worst 4.36) against a ground speed of 32.74 (allowed 4.91)
PASS  anim: walk ground speed      feet carry the body at 2.05 blocks/s at scale 1: the boss JSON's animations.walk_speed
PASS  anim: run feet planted       grounded feet slip 5.23 units/s (90th pct, worst 6.21) against a ground speed of 133.79 (allowed 20.07)
PASS  anim: run ground speed       feet carry the body at 8.36 blocks/s at scale 1: the boss JSON's animations.run_speed
PASS  anim: walk gait              four-beat lateral sequence: fore follows hind by 0.25 / 0.25 cycle (want 0.12 to 0.38), left and right 0.50 / 0.50 apart (want ~0.5)
PASS  anim: run gait               trot: diagonal pairs 0.01 / 0.01 cycle apart (want <= 0.1), left and right 0.50 apart
PASS  anim: idle breathes          idle moves
```

ALL GATES PASSED  (bones 24, cubes 89, texels_per_block 16.0, height_blocks 2.94, width_blocks 1.44, walk_blocks_per_s 2.05, run_blocks_per_s 8.36)
