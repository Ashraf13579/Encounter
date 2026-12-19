# In-game clip reel (the Hollow King)

Records every clip of `encounter:hollow_king` played by GeckoLib in the real client, with no Java changes, and cuts it into a
captioned MP4 plus a contact sheet (C75). Output kept in `docs/models/hollow_king/hollow_king_clips_ingame.mp4` and
`hollow_king_clips_contact_sheet.jpg`.

1. `python build_reel.py <repo> <out>`: writes the model with `idle` and `walk` replaced by one loop `reel` (73.5 s): a 1 s
   marker with the King hidden (root sunk 400 units), then every clip in fight order (a windup runs straight into its release),
   plus `reel.json` (segment start times).
2. Copy the 4 files into `runs/client/encounter_models/assets/encounter/{geo,animations,textures}/entity/hollow_king.*`
   (the id the boss file uses).
3. Make a world `runs/client/saves/HollowKingReel`: a copy of a flat test world's `level.dat` only, and `datapack/` here as
   `datapacks/reel`. Its tick function makes the player a spectator, spawns the King at (2000.5, -60, 2000.5), sets his movement
   speed to 0 and pins him (his random-stroll goal would walk him out of frame; NoAI stops the server from sending his base loop,
   so he freezes), and holds the camera at a three-quarter front view.
4. One client at a time: check that no java process whose command line contains `Desktop\Encounter` or `Desktop/Encounter` runs (this client's command line
   carries `-Dencounter.shots_reel_model_session=true` so others' checks can see it), then
   `./gradlew runClient -I tools/blender/ingame_reel/reel.init.gradle` (quick-play into the world, 1280x720).
5. After "reel camera ready" in the log, bring the window to the front (a covered window captures black) and record:
   `ffmpeg -f gdigrab -framerate 20 -t 160 -i "title=Minecraft NeoForge* 1.21.1 - Singleplayer" -c:v libx264 -crf 14 rec.mp4`.
   Stop the client, remove the 4 files and the world.
6. Frames: `ffmpeg -i rec.mp4 -vf fps=20 frames/%05d.png`; then `python process.py frames <out>/reel.json <final> <ffmpeg.exe>`
   finds the marker, checks the loop length against `reel.json`, crops around the King, burns the captions, adds a 1 s title card
   per clip and encodes the MP4 (20 fps) and the contact sheet.
