# Quality gates: storm_wyrm (flyer, scale 1)

```
PASS  rig: required bones          all 26 present
PASS  rig: parents                 as the contract says
PASS  rig: unique bone names       ok
PASS  rig: right is -x             right_* pivots at -x, left_* at +x
PASS  count: bones                 47 (max 80)
PASS  count: cubes                 512 (max 700)
PASS  texture: size matches geo    png 512x1024, geo 512x1024
PASS  texture: size                512x1024 (powers of two, max 1024)
PASS  glowmask: size               512x1024
PASS  geometry: no zero-size cubes ok
PASS  geometry: whole-unit sizes   ok
PASS  texture: UVs inside          ok
PASS  texture: no shared texels    ok
PASS  texture: texel density       16.0 to 16.0 texels per block in game at scale 1 (want 8 to 32, even)
PASS  texture: faces painted       ok
PASS  glowmask: present            6783 glowing texels
PASS  glowmask: on the model       ok
PASS  glowmask: head               44 glowing texels on bone head
PASS  glowmask: core               280 glowing texels on bone core
PASS  glowmask: right_membrane_1   1188 glowing texels on bone right_membrane_1
PASS  glowmask: left_membrane_1    1196 glowing texels on bone left_membrane_1
PASS  pose: feet on the ground     lowest point y=0.00 units (want 0)
PASS  pose: height in game         4.46 blocks at scale 1 (want 2 to 8)
PASS  geometry: no floating parts  every cube touches the body
PASS  geo: visible bounds          cover the model
PASS  anim: idle                   present, loop=true
PASS  anim: walk                   present, loop=true
PASS  anim: hit                    present, loop=false
PASS  anim: death                  present, loop="hold_on_last_frame"
PASS  anim: phase_enter            present, loop=false
PASS  anim: windup/release pairs   pairs: bite, breath, crash, dive, gust, gust_air, roar, roar_air, shake, tail
PASS  anim: bite windup->release   last windup pose = first release pose (max gap 0.0)
PASS  anim: breath windup->release last windup pose = first release pose (max gap 0.5)
PASS  anim: crash windup->release  last windup pose = first release pose (max gap 0.0)
PASS  anim: dive windup->release   last windup pose = first release pose (max gap 0.0)
PASS  anim: gust windup->release   last windup pose = first release pose (max gap 0.0)
PASS  anim: gust_air windup->release last windup pose = first release pose (max gap 0.0)
PASS  anim: roar windup->release   last windup pose = first release pose (max gap 0.0)
PASS  anim: roar_air windup->release last windup pose = first release pose (max gap 0.0)
PASS  anim: shake windup->release  last windup pose = first release pose (max gap 0.0)
PASS  anim: tail windup->release   last windup pose = first release pose (max gap 0.0)
PASS  anim: idle loops cleanly     first = last key (max gap 0.00)
PASS  anim: idle ground            lowest point stays between -0.0 and 0.0 units (allowed -1.5 to 2)
PASS  anim: walk loops cleanly     first = last key (max gap 0.00)
PASS  anim: walk ground            lowest point stays between -0.1 and -0.0 units (allowed -1.5 to 4)
PASS  anim: hover loops cleanly    first = last key (max gap 0.00)
PASS  anim: fly loops cleanly      first = last key (max gap 0.00)
PASS  anim: death ground           lowest point stays between -0.0 and 0.0 units (allowed -6 to 60)
WARN  anim: dive_release rotations a rotation of 264 degrees (likely a unit or sign slip)
PASS  anim: walk right_leg/left_leg swing +-40 deg, phase correlation -1.00 (want >= 10, < -0.5)
PASS  anim: walk ground speed      feet cover about 1.8 blocks/s at scale 1 (2 steps of 15.8 units per 1.10 s): match the boss's walking speed or the feet slide
PASS  anim: hover                  present, loops
PASS  anim: fly                    present, loops
PASS  anim: hover right_wing/left_wing flap beat +-46 deg, together (mirrored correlation 1.00; want >= 20, > 0.8)
PASS  anim: idle breathes          idle moves
```

ALL GATES PASSED  (bones 47, cubes 512, texels_per_block 16.0, height_blocks 4.46, width_blocks 24.74, walk_blocks_per_s 1.8)
