# Quality gates: hollow_king (biped, scale 1.5)

```
PASS  rig: required bones          all 14 present
PASS  rig: parents                 as the contract says
PASS  rig: unique bone names       ok
PASS  rig: right is -x             right_* pivots at -x, left_* at +x
PASS  rig: extra bones             13 model-specific bones (allowed): tabard, belt_chain, right_tasset, right_chest_plate, cape_mid, cape_low, crown, right_pendant, right_pauldron, left_tasset, left_chest_plate, left_pendant ...
PASS  count: bones                 32 (max 64)
PASS  count: cubes                 260 (max 400)
PASS  texture: size matches geo    png 512x512, geo 256x256 (x2 texels per unit)
PASS  texture: size                512x512 (powers of two, max 1024)
PASS  glowmask: size               256x256
PASS  geometry: no zero-size cubes ok
PASS  geometry: whole-unit sizes   ok
PASS  texture: UVs inside          ok
PASS  texture: no shared texels    ok
PASS  texture: texel density       21.3 to 21.3 texels per block in game at scale 1.5 (want 8 to 32, even)
PASS  texture: faces painted       ok
PASS  glowmask: present            276 glowing texels
PASS  glowmask: on the model       ok
PASS  glowmask: head               10 glowing texels on bone head
PASS  glowmask: core               202 glowing texels on bone core
PASS  glowmask: right_chest_plate  38 glowing texels on bone right_chest_plate
PASS  glowmask: left_chest_plate   26 glowing texels on bone left_chest_plate
PASS  pose: feet on the ground     lowest point y=0.00 units (want 0)
PASS  pose: height in game         5.72 blocks at scale 1.5 (want 2.5 to 8)
PASS  geometry: no floating parts  every cube touches the body
PASS  geo: visible bounds          cover the model
PASS  anim: idle                   present, loop=true
PASS  anim: walk                   present, loop=true
PASS  anim: hit                    present, loop=false
PASS  anim: death                  present, loop="hold_on_last_frame"
PASS  anim: phase_enter            present, loop=false
PASS  anim: windup/release pairs   pairs: beam, beam_hollow, cleave, cleave_hollow, guard, kingsfall, lunge, lunge_hollow, shake, shake_hollow, slam, slam_hollow, summon, teleport
PASS  anim: beam windup->release   last windup pose = first release pose (max gap 0.0)
PASS  anim: beam_hollow windup->release last windup pose = first release pose (max gap 0.3)
PASS  anim: cleave windup->release last windup pose = first release pose (max gap 0.0)
PASS  anim: cleave_hollow windup->release last windup pose = first release pose (max gap 0.3)
PASS  anim: guard windup->release  last windup pose = first release pose (max gap 0.0)
PASS  anim: kingsfall windup->release last windup pose = first release pose (max gap 0.1)
PASS  anim: lunge windup->release  last windup pose = first release pose (max gap 0.0)
PASS  anim: lunge_hollow windup->release last windup pose = first release pose (max gap 0.3)
PASS  anim: shake windup->release  last windup pose = first release pose (max gap 0.0)
PASS  anim: shake_hollow windup->release last windup pose = first release pose (max gap 0.4)
PASS  anim: slam windup->release   last windup pose = first release pose (max gap 0.1)
PASS  anim: slam_hollow windup->release last windup pose = first release pose (max gap 0.4)
PASS  anim: summon windup->release last windup pose = first release pose (max gap 0.1)
PASS  anim: teleport windup->release last windup pose = first release pose (max gap 0.1)
PASS  anim: idle loops cleanly     first = last key (max gap 0.00)
PASS  anim: idle ground            lowest point stays between -0.9 and 0.0 units (allowed -1.5 to 2)
PASS  anim: walk loops cleanly     first = last key (max gap 0.00)
PASS  anim: walk ground            lowest point stays between -0.0 and 0.0 units (allowed -1.5 to 4)
PASS  anim: idle_hollow loops cleanly first = last key (max gap 0.00)
PASS  anim: walk_hollow loops cleanly first = last key (max gap 0.00)
PASS  anim: death ground           lowest point stays between -0.0 and 0.1 units (allowed -6 to 60)
PASS  anim: walk right_leg/left_leg swing +-28 deg, phase correlation -1.00 (want >= 10, < -0.5)
PASS  anim: walk ground speed      feet cover about 2.7 blocks/s at scale 1.5 (2 steps of 17.1 units per 1.20 s): match the boss's walking speed or the feet slide
PASS  anim: idle breathes          idle moves
```

ALL GATES PASSED  (bones 32, cubes 260, texels_per_block 21.33, height_blocks 5.72, width_blocks 4.03, walk_blocks_per_s 2.66)
