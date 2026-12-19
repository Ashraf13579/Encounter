# Animation quality bar (flagship bosses)

Ashraf (19 Dec 2026): "When I'm looking at, for example, the dash animation, I'm also looking at small movements such as the knees
dropping and then boom, making a jump motion. I'm really keen at the small details." Every flagship clip must pass this page before it ships.

## The rules every clip follows
1. **Anticipation before every big move.** Weight goes the opposite way first: knees bend and the hips drop before a dash, lunge, jump or
   slam; the arm and shoulder pull back before a swing; the head and chest dip before a roar. Big move = 4 to 8 frames (at 20 fps) of wind-up.
2. **Weight and contact.** Feet plant; they never slide or float. The hips carry the weight: they rise and fall with each step and shift
   over the planted foot. Heavy things land with a compress (knees and spine bend, 2 to 4 frames) and then recover.
3. **Overlap and follow-through.** Parts do not stop together: the head, the cape, the tail, the wings, the crown ornaments, the jaw and
   loose plates lag 1 to 3 frames behind the body and settle after. A swing carries past its target and recovers.
4. **Arcs and easing.** Limbs move on curves, never on straight lines. Fast in the middle, slow at the ends (ease in, ease out), except
   impacts, which snap.
5. **Settle.** Every one-shot clip ends in a pose that blends into idle; nothing pops. Loops match their first and last frame exactly.
6. **Secondary life in idle.** Breathing (chest and shoulders), small weight shifts, a head turn, a tail or wing twitch: an idle that is a
   still pose fails.
7. **Readable silhouette.** Each attack's wind-up pose is readable as a warning from 15 blocks away (this is the player's telegraph).
8. **Timing matches the fight.** Wind-up clip length = the ability's windup ticks in the boss JSON; the hit frame lines up with damage.

## How a session proves it
- Record every clip in the real game client (like `docs/models/hollow_king/hollow_king_clips_ingame.mp4`): a title card per clip, then the
  clip at least twice, from a 3/4 side view (shows knees, hips and arcs), plus a slow-motion pass (0.25 speed) of every attack clip.
- Make a contact sheet, then look at it frame by frame yourself and write a short review in `docs/models/<boss>/ANIMATION_REVIEW.md`: for
  each clip, the anticipation frames, the contact frames, what overlaps, and anything still weak. Fix what is weak before shipping.
- Sounds are not made yet. Each boss gets `docs/sounds/<boss>_SOUNDS.md`: every sound it needs (per clip and per ability event: footsteps,
  wind-ups, impacts, roars, wing beats, breath, armour, phase changes, death), with timing (which clip, which frame), a short description, and
  a suggested sound event id (`encounter:<boss>.<name>`).

## One game client at a time (machine-wide)
Several sessions share this computer. Only one Minecraft client (any checkout or worktree of Encounter) runs at a time.
- Take the lock: `mkdir C:\Users\Ashraf\Desktop\.encounter_client_lock` (mkdir is atomic: if it fails, someone else holds it; wait and
  retry every 30 s). Then write your session name and the time into `owner.txt` inside it.
- Release it the moment your client exits: delete the folder.
- Stale lock: if the folder is older than 20 minutes and no java process whose command line contains `Encounter` is running, delete it and
  take it.
- Keep each slot short (under 10 minutes). Gradle builds and GameTests (`runGameTestServer`) do not need the lock.
