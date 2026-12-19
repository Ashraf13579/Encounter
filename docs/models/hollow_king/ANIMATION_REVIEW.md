# The Hollow King: animation review (C76)

An honest look at every clip, frame by frame, judged in the real client:
- **Camera:** three-quarter side view from his right, by day.
- **Reel:** every clip played twice, then every attack again at quarter speed.
- **Bar:** `docs/ANIMATION_QUALITY.md`.

**Frames** (f) are game ticks at 20 fps. **Windups** are listed at their native length; in the fight they are stretched to the
telegraph, but the poses stay in the same order.

**The evidence:**
- `hollow_king_clips_ingame.mp4`, the reel.
- `hollow_king_clips_contact_sheet.jpg`, one key pose per clip.
- `strips/*.jpg`: one tile per tick of every attack, taken from the slow-motion pass of the recording.

**Two recordings.** The first one (v1) found the problems in "Fixed after the first recording" below; the second (v2) is the one
shipped. Where a line says "v2", it was checked again in the second recording.

## What changed for every clip

- **Anticipation dips are real now.**
  - The legs are short (17 units from hip to sole), so the first build's dips (6 to 18 degrees of knee) dropped the hips by
    under a unit: invisible in game.
  - Every dip now bends the knees twice as far (`DIP_GAIN`).
  - The hips drop by 2 to 5 units before each attack: cleave 2.1, lunge 5.6, slam 3.9, guard 1.8, beam 2.2, shake 2.1, summon 4.0, teleport
    4.5, kingsfall 4.9.
- **Planted feet.**
  - New foot bones (sabatons) keep their soles flat on the ground whatever the shin does.
  - The walk adds a heel strike (toes up as the leg reaches forward) and a toe-off (the back foot rolls off its toes).
  - Footfalls land at f5 (right) and f17 (left) of the 1.2 s walk.
  - The stride matches `walk_speed` 2.74 within 3% (2.66 measured from the feet).
  - Steps inside attacks lift the foot and put it down (cleave, beam, shake) instead of sliding it.
- **Overlap.**
  - **Cape.** It runs in three segments on springs, so the hem lags most.
  - **Tabard and belt chain.** They hang on pendulums. The tabard cannot swing back through the thighs.
  - **Crown pendants.** Pendulums too, at the temples, so they swing after every turn of the head.
  - **Head.** It trails the body's turns and dips by 0.09 s at half strength, so it catches up after the torso stops.
- **Follow-through and settle.**
  - Every release overshoots its hit pose and settles before it blends back to idle.
  - The secondary parts (cape, pendulums) carry from the windup into the release and ease into the idle's own over the last
    0.35 s, so they do not pop.
- **Hollow is a different character, not the same clip hunched.**
  - A constant fine tremble.
  - Twitches: about 2 frames to snap, then a fast decay.
  - A hitch in every windup: at about 52% the motion catches and slips back 7% of the clip, then goes on.
  - A ragged breath that never settles into a rhythm.
  - Its own walk: a dragging limp, where the body lurches over the left foot and the head lolls.
  - The chest doors stand open and the heart beats fast.

## Clip by clip

### idle (6.4 s loop)
- **Anticipation:** none (it is a loop).
- **Moving:**
  - Two breaths per loop: the chest and shoulders rise, peaking at f16 and f80.
  - One slow weight shift from foot to foot, onto the right at f32 and onto the left at f96. The unloaded knee softens.
  - A glance to his left, f58 to f70, held until f90, back by f106. The head overlap delays it by 2 frames.
- **Overlap:** the cape sways with the weight shift, the pendants swing after the glance, the sword's point drifts.
- **Weak:** from 15+ blocks the breathing is hard to see; it reads mainly through the shoulders and the sword's point. It was
  judged acceptable (a king standing still), not dramatised.

### walk (1.2 s loop)
- **Contact frames:** right foot down at f5, left at f17.
- **Down frames:** the hips dip just after each contact (weight landing), and the sword bounces 2 frames later.
- **Overlap:** the chest counter-turns against the hips, the free arm swings opposite the legs, the tabard is pushed by the
  forward thigh, the cape trails.
- **Weak:** the toe-off is small (16 degrees) and reads only close up.

### hit (0.55 s)
- **Shape:** the flinch snaps in by f1, recovers by f4, overshoots forward f4 to f6 and settles by f11.
- **Overlap:** the head is thrown furthest (overlap). The pendants and the chain rattle after it.

### idle_hollow (6.4 s loop)
- **Posture:** hunched, with a ragged breath.
- **Twitches:**
  - f18: the head snaps aside. Clear in game (v1 frames 0.95 to 1.0 s).
  - f46: the shoulder jerks.
  - f74: the head snaps the other way.
  - f91: a lurch, the left knee gives. It was subtle in v1 and is 1.5x stronger in v2.
  - f112 and f116: two head ticks.
- **Other motion:** the heart beats 9 times per loop, and the doors flutter with it.
- **Character:** it reads as a different, broken thing next to `idle`.

### walk_hollow (1.2 s loop)
- **Gait:** the same footfalls (f5, f17), but every left step lands hard, the body lurches over it and the head lolls.
- **Character:** a fine tremble throughout.
- **Weak:** at walking speed the limp reads more as a stagger than a limp. It was kept, because it fits "broken rhythm".

### hit_hollow (0.55 s)
- **Shape:** a bigger flinch (1.4x), the doors banging on their hinges for 0.4 s, and a head twitch at f6 after the body has
  settled.

### phase_enter_duel (2.6 s)
- **Shape:** a small dip (f0 to f5), the sword raised before the visor (f14), the head bows (f19) and rises, the sword sweeps down
  and out (f34 to f39), carries past, and settles by f52.

### phase_enter_court / phase_enter (2.8 s)
- **Shape:** the head bows as the knees drop (f8). He rises with the sword to the sky (f19) and the call shakes him (f20 to f40).
  He lowers by f56.

### phase_enter_hollow (3.2 s)
- **Shape:**
  - f5: struck from inside, a hunch.
  - f5 to f26: convulsions.
  - f28: the chest and head drop low, the anticipation.
  - f32: the roar explodes up.
  - f29 to f32: the doors burst open, swing past (f33 to f40) and settle.
- **Character:** it is the clip with the most character.

### death (4.0 s, holds its last frame)
- **Shape:**
  - f2: recoil.
  - f10: stagger, with a real step: the right foot lifts at f6 to f12.
  - f17: the knees buckle.
  - f24: down on one knee, with a small bounce.
  - f50 to f57: the head drops.
  - f70: he slumps over the sword, settling at f74.
- **Heart:** it slows and stops.

### cleave (windup 0.9 s, release 0.9 s)
- **Anticipation:**
  - f0 to f2: a small forward settle.
  - f2 to f9: the shoulder and arm pull back as the knees drop and the hips coil.
  - f12 to f16: held and trembling.
- **Contact:** the strike starts in the windup's last 4 frames and meets the target at the seam (release f0, where the damage
  lands).
- **Follow-through:** release f1 to f4, the blade carries across and down to his left, the left foot steps to catch the weight, then
  he settles by f18.
- **Weak:** from his right side, the coil turns his back to the camera, so the blade hides behind him for about 0.6 s. From the
  front, where the player stands, it shows over his right shoulder. It was left as it is (it is the right anatomy), and noted.

### lunge, the dash (windup 0.8 s, release 0.9 s)
- **v1 problem:**
  - The solved windup key turned his shoulders 45 degrees, and the sword pointed back behind him, so from the side the blade
    vanished for windup f4 to f16.
  - The release then snapped through about 60 degrees of body turn in one tick: the "boom" was a pop.
- **v2:**
  - A chamber: the sword drawn back low at his right hip, its point toward the target (in view all the time), and the shoulders
    turned only 20 degrees.
  - The knees drop deep: hips down 5.6 units by the last frame, most of it f2 to f11.
  - A tremble from f12.
  - Release f0: still loaded (the dash impulse starts here).
  - f1: the back foot drives (toes rolled), with the body 40% of the way into the thrust.
  - f3: full extension.
  - f6 to f8: he lands on the front knee and compresses.
  - f12: overshoot and back.
  - Settled by f18.
- **Checked in v2:**
  - The thrust builds over release f1 to f2 instead of popping in one tick.
  - From this side view, the chambered blade is still partly hidden behind his forward left arm, f5 to f16. It shows its
    point and grip, not the full length. From the front it is in plain view.

### slam, the leap (windup 1.2 s, release 1.7 s)
- **Anticipation:**
  - f0 to f2: a rise (counter-move).
  - f2 to f10: a dip that brings the sword up.
  - f14 to f24: the deep crouch, sword cocked behind his head, the hips 3.9 units down and trembling.
- **Release:**
  - f0: the launch (the server's vy 0.75).
  - f2: the toes are last off the ground.
  - f6: tucked in the air.
- **v1 problem:** the sword came down at f15 (0.75 s), about 0.2 s before he lands (about 1.0 s, when `startSlam` deals the
  damage). The downswing used a fast-out ease, and an Euler mix key that first lifted the sword higher.
- **v2:**
  - The sword stays cocked over his head through f12 while the legs reach down for the landing.
  - It accelerates down (ease in) to the impact pose at f19 (0.97 s).
  - Then a hard compress and a shudder (f19 to f24), and he rises by f34.
- **Checked in v2:** in game the sword comes over at f17 to f18 and hits at f19 to f20, with the landing.

### guard (windup 0.5 s, release 1.2 s)
- **Shape:**
  - A dip (f0 to f3), then the blade snaps across his body, set by f6.
  - The release holds it braced and trembling (f2 to f16), then lowers, settling by f24.
- **Weak:** the shortest windup (0.5 s), so the anticipation is only 3 frames.

### summon (windup 1.5 s, release 1.2 s)
- **Shape:**
  - The head bows and the knees drop (f0 to f5).
  - He rises with the sword to the sky (f8 to f15), held and straining (f15 to f24).
  - The last 5 frames drive it down onto one knee and into the stone.
  - Release f0 is the plant (the court answers): a shudder f0 to f7, held, and he rises from f14.

### beam (windup 1.3 s, release 1.2 s)
- **Shape:**
  - A step out (the left foot lifts at f3 to f11).
  - The sword comes up to aim (f13).
  - The strain builds to a 40 Hz tremble.
- **v1 problem:** the recoil at release f0→f1 was barely visible (8 degrees of torso).
- **v2:** a real kick back against the beam: torso, head, arm and sword thrown back by f1, settling by f6, braced and shaking until
  f16, then lowering.
- **Checked in v2:** the kick reads in game: the sword is thrown up f1 to f3 and comes back level by f5.

### shake (windup 1.5 s, release 1.1 s)
- **Shape:**
  - The brace: knees down, shoulders up, arms in (f0 to f17).
  - The strain builds (f9 to f27).
  - A small coil to his right in the last 3 frames.
  - The release wrenches left (f2), right (f6) and left (f11), stamping each foot to keep his balance, and settles by f22.

### cleave_hollow, lunge_hollow, slam_hollow, beam_hollow, shake_hollow
- **Base:** the same actions on shorter windups (0.75, 0.7, 1.2, 1.1, 1.2 s), hunched, chest open.
- **Hitch:** at 52% of the windup the motion catches and slips back.
- **Twitches:** a head twitch at 30% of the windup and a shoulder jerk at 62%; one more head twitch late in the release.
- **Read:** in the strips they read as the same move done by something broken: the stall is visible as a 2 to 3 frame hesitation
  mid-windup.
- `slam_hollow` exists, but the hollow phase does not use it.

### teleport (windup 0.8 s, release 0.8 s)
- **Shape:**
  - A rise (f0 to f3), then the knees drop into a deep crouch (by f10), the ghost-fire gathering (a tremble).
  - Release f0 is where he lands behind you: a hard compress (f1), then he rises with the sword ready by f7.
- **v1 problem:** the wind that lifts the cape was so strong that the cape stood out as one stiff plank. It is halved in v2.

### kingsfall (windup 1.3 s, release 1.4 s)
- **Shape:**
  - The knees drop (f0 to f4).
  - He rises tall onto his toes with the sword overhead and back arched (f4 to f14), held and trembling (f14 to f22).
  - f23: the sword's last pull up to vertical.
  - f24 to f26: the downswing.
  - The impact is release f0 (the shockwave), then a compress and shudder (f0 to f9).
  - He stays low until f14, rising by f28.
- **Read:** the most readable attack in the fight. The hold before the downswing is the tell.

## Known limits (not fixed)

- **Not seen in the reel:** the reel shows each clip on its own. In the fight, the animator blends clips and stretches windups to
  the telegraph.
- **Sounds:** none. See `docs/sounds/hollow_king_SOUNDS.md`.
- **Cape:** it is three rigid segments, so at the strongest wind (the phase 3 roar, the teleport) it reads as a bent board, not
  cloth.
- **Lunge:** the left arm's guard pose in the lunge windup comes from the solved key and sticks out forward; it reads as a
  fencer's balance arm.
- **Breathing:** the idle's breathing is subtle from far away.
