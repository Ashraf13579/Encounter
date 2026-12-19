# In-game clip reel (the Hollow King)

Records every clip of `encounter:hollow_king` played by GeckoLib in the real client, with no Java changes, and cuts it into a
captioned MP4, a contact sheet and per-tick frame strips of every attack (C75, C76). Output kept in
`docs/models/hollow_king/`: `hollow_king_clips_ingame.mp4`, `hollow_king_clips_contact_sheet.jpg` and `strips/*.jpg`.

1. `python build_reel.py <repo> <out>`: writes the model with `idle` and `walk` replaced by one loop `reel` (304.4 s): a 1 s
   marker with the King hidden (root sunk 400 units), then every clip in fight order, each group played twice (a windup runs
   straight into its release; walks play 4 cycles), then every attack again at quarter speed. Also writes `reel.json` (segment
   start times, speeds).
2. Copy the 4 files into `runs/client/encounter_models/assets/encounter/{geo,animations,textures}/entity/hollow_king.*`
   (the id the boss file uses).
3. Make a world `runs/client/saves/HollowKingReel`: a copy of a flat test world's `level.dat` only, and `datapack/` here as
   `datapacks/reel`. Its tick function makes the player a spectator, spawns the King at (2000.5, -60, 2000.5), sets his movement
   speed to 0 and pins him (his random-stroll goal would walk him out of frame; NoAI stops the server from sending his base loop,
   so he freezes), and holds the camera at a three-quarter side view from his right. The King spawns 11 s after "reel camera
   ready", so a recording started on that line holds the loop's first marker.
4. One client at a time: check that no java process whose command line contains `Desktop\Encounter` or `Desktop/Encounter` runs (this client's command line
   carries `-Dencounter.shots_reel_model_session=true` so others' checks can see it), then
   `./gradlew runClient -I tools/blender/ingame_reel/reel.init.gradle` (quick-play into the world, 1280x720).
5. After "reel camera ready" in the log, bring the window to the front (a covered window captures black) and record:
   `ffmpeg -f gdigrab -framerate 20 -t 335 -i "title=Minecraft NeoForge* 1.21.1 - Singleplayer" -c:v libx264 -crf 14 rec.mp4`
   (once, the capture ran past `-t` to 641 s: watch it and stop it at 335 s). gdigrab picks the window by title, and every dev
   client has the same title: if another client starts during the slot, it can be captured instead. Check the frames for the
   King (`process.py` fails if the loop length does not match), or capture by window handle. Stop the client, remove the 4 files and the world,
   release the client lock (`docs/ANIMATION_QUALITY.md`).
6. Frames: `ffmpeg -i rec.mp4 -vf fps=20 frames/%05d.png`; then `python process.py frames <out>/reel.json <final> <ffmpeg.exe>`
   finds the marker, checks the loop length against `reel.json`, crops around the King, burns the captions, adds a title card
   per group and encodes the MP4 (20 fps), the contact sheet and `strips/<clip>.jpg` (one tile per game tick of every attack,
   from the slow pass). Then re-encode the MP4 at `-crf 27` to keep it near 20 MB.

**Next time:** the camera (2007.6 -56.6 2003.6) is closer to front-on than a true side view, which foreshortens knee bends
and arcs. Add a pure side pass for the attacks (camera on the King's right, at +x, facing -x), for example as a second reel
run with only the slow pass.
