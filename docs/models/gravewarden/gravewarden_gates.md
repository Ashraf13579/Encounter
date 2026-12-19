# Quality gates: gravewarden (biped, scale 1)

```
PASS  rig: required bones          all 14 present
PASS  rig: parents                 as the contract says
PASS  rig: unique bone names       ok
PASS  rig: right is -x             right_* pivots at -x, left_* at +x
PASS  rig: extra bones             2 model-specific bones (allowed): loincloth, loincloth_back
PASS  count: bones                 22 (max 64)
PASS  count: cubes                 66 (max 400)
PASS  texture: size matches geo    png 128x128, geo 128x128
PASS  texture: size                128x128 (powers of two, max 1024)
PASS  glowmask: size               128x128
PASS  geometry: no zero-size cubes ok
PASS  geometry: whole-unit sizes   ok
PASS  texture: UVs inside          ok
PASS  texture: no shared texels    ok
PASS  texture: texel density       16.0 to 16.0 texels per block in game at scale 1 (want 8 to 32, even)
PASS  texture: faces painted       ok
PASS  glowmask: present            98 glowing texels
PASS  glowmask: on the model       ok
PASS  glowmask: head               4 glowing texels on bone head
PASS  glowmask: core               94 glowing texels on bone core
PASS  pose: feet on the ground     lowest point y=0.00 units (want 0)
PASS  pose: height in game         4.22 blocks at scale 1 (want 2.5 to 8)
PASS  geometry: no floating parts  every cube touches the body
PASS  geo: visible bounds          cover the model
PASS  anim: idle                   present, loop=true
PASS  anim: walk                   present, loop=true
PASS  anim: hit                    present, loop=false
PASS  anim: death                  present, loop="hold_on_last_frame"
PASS  anim: phase_enter            present, loop=false
PASS  anim: windup/release pairs   pairs: chop, sweep
PASS  anim: chop windup->release   last windup pose = first release pose (max gap 0.0)
PASS  anim: sweep windup->release  last windup pose = first release pose (max gap 0.0)
PASS  anim: idle loops cleanly     first = last key (max gap 0.00)
PASS  anim: idle ground            lowest point stays between -0.0 and 0.0 units (allowed -1.5 to 2)
PASS  anim: walk loops cleanly     first = last key (max gap 0.00)
PASS  anim: walk ground            lowest point stays between -0.0 and 0.0 units (allowed -1.5 to 4)
PASS  anim: death ground           lowest point stays between -0.1 and 0.0 units (allowed -6 to 60)
PASS  anim: walk right_leg/left_leg swing +-26 deg, phase correlation -1.00 (want >= 10, < -0.5)
PASS  anim: walk ground speed      feet cover about 2.8 blocks/s at scale 1 (2 steps of 28.9 units per 1.30 s): match the boss's walking speed or the feet slide
PASS  anim: idle breathes          idle moves
```

ALL GATES PASSED  (bones 22, cubes 66, texels_per_block 16.0, height_blocks 4.22, width_blocks 1.16, walk_blocks_per_s 2.78)
