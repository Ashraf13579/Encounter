# Quality gates: ironhide_behemoth (quadruped, scale 1)

```
PASS  rig: required bones          all 18 present
PASS  rig: parents                 as the contract says
PASS  rig: unique bone names       ok
PASS  rig: right is -x             right_* pivots at -x, left_* at +x
PASS  rig: extra bones             12 model-specific bones (allowed): goad, front_right_plate, front_left_plate, back_right_plate, back_left_plate, tower, tower_top, banner, chain_right, chain_right_2, chain_left, chain_left_2
PASS  count: bones                 39 (max 80)
PASS  count: cubes                 372 (max 800)
PASS  texture: size matches geo    png 512x512, geo 512x512
PASS  texture: size                512x512 (powers of two, max 1024)
PASS  glowmask: size               512x512
PASS  geometry: no zero-size cubes ok
PASS  geometry: whole-unit sizes   ok
PASS  texture: UVs inside          ok
PASS  texture: no shared texels    ok
PASS  texture: texel density       16.0 to 16.0 texels per block in game at scale 1 (want 8 to 32, even)
PASS  texture: faces painted       ok
PASS  glowmask: present            690 glowing texels
PASS  glowmask: on the model       ok
PASS  glowmask: head               44 glowing texels on bone head
PASS  glowmask: goad               196 glowing texels on bone goad
PASS  glowmask: tower_top          162 glowing texels on bone tower_top
PASS  glowmask: back               288 glowing texels on bone back
PASS  pose: feet on the ground     lowest point y=0.00 units (want 0)
PASS  pose: height in game         6.06 blocks at scale 1 (want 2 to 8)
PASS  geometry: no floating parts  every cube touches the body
PASS  geo: visible bounds          cover the model
PASS  anim: idle                   present, loop=true
PASS  anim: walk                   present, loop=true
PASS  anim: hit                    present, loop=false
PASS  anim: death                  present, loop="hold_on_last_frame"
PASS  anim: phase_enter            present, loop=false
PASS  anim: windup/release pairs   pairs: charge, gore, roar, shake, stomp, tail_sweep
PASS  anim: charge windup->release last windup pose = first release pose (max gap 0.8)
PASS  anim: gore windup->release   last windup pose = first release pose (max gap 0.7)
PASS  anim: roar windup->release   last windup pose = first release pose (max gap 0.1)
PASS  anim: shake windup->release  last windup pose = first release pose (max gap 0.3)
PASS  anim: stomp windup->release  last windup pose = first release pose (max gap 0.4)
PASS  anim: tail_sweep windup->release last windup pose = first release pose (max gap 0.1)
PASS  anim: idle loops cleanly     first = last key (max gap 0.00)
PASS  anim: idle ground            lowest point stays between -0.1 and -0.0 units (allowed -1.5 to 2)
PASS  anim: walk loops cleanly     first = last key (max gap 0.00)
PASS  anim: walk ground            lowest point stays between -0.2 and -0.0 units (allowed -1.5 to 4)
PASS  anim: run loops cleanly      first = last key (max gap 0.16)
PASS  anim: run ground             lowest point stays between -0.2 and -0.0 units (allowed -1.5 to 4)
PASS  anim: death ground           lowest point stays between -0.1 and 0.0 units (allowed -6 to 60)
PASS  anim: run                    present, loop=true
PASS  anim: idle feet planted      grounded feet slip 0.19 units/s (90th pct, worst 29.56) against a ground speed of 0.01 (allowed 1.00)
PASS  anim: walk feet planted      grounded feet slip 0.20 units/s (90th pct, worst 0.32) against a ground speed of 25.50 (allowed 3.82)
PASS  anim: walk ground speed      feet carry the body at 1.59 blocks/s at scale 1: the boss JSON's animations.walk_speed
PASS  anim: run feet planted       grounded feet slip 1.25 units/s (90th pct, worst 7.34) against a ground speed of 70.16 (allowed 10.52)
PASS  anim: run ground speed       feet carry the body at 4.39 blocks/s at scale 1: the boss JSON's animations.run_speed
PASS  anim: walk gait              four-beat lateral sequence: fore follows hind by 0.26 / 0.26 cycle (want 0.12 to 0.38), left and right 0.50 / 0.50 apart (want ~0.5)
PASS  anim: run gait               trot: diagonal pairs 0.00 / 0.00 cycle apart (want <= 0.1), left and right 0.50 apart
PASS  anim: idle breathes          idle moves
```

ALL GATES PASSED  (bones 39, cubes 372, texels_per_block 16.0, height_blocks 6.06, width_blocks 2.98, walk_blocks_per_s 1.59, run_blocks_per_s 4.39)
