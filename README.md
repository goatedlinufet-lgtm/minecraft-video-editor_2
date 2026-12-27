# OneClient Studio 0.2 (Minecraft 1.21.11, Fabric)

Build: push this folder (including `.github`) to GitHub. Open Actions, then the run, and download `mod-jar`.
Install: put the jar without "sources" in the instance's mods folder, with Fabric API. Install FFmpeg on PATH.

Use: singleplayer, `/gamemode spectator`. Press H (or Video Editor in the pause menu).
Fly to a spot, add a keyframe, repeat, then Preview or Render. K stops.
The editor can select, replace, delete and reorder keyframes, and set their gap and easing. Videos go to `studio-videos` in the game folder.
Do not press F1 or touch the mouse during playback.

Timeline: Editor > Timeline editor. Add videos, move the playhead, split, trim, delete, undo, export.
Music: put audio files in `studio-music` in the game folder. Gaps are dropped on export.
The project saves automatically to `studio-project.txt`. J pauses a render.
Captions, effects, fades and quality are in the timeline screen; they show only in the export.

Status: Minecraft code NOT compiled or run. Camera, timeline and export logic tested outside the game.

0.6: H opens the studio workspace. Record opens the camera keyframe panel.

0.7: Import button and drag-and-drop for videos and music.

0.8: 16:9, 9:16, 1:1 and 4:5 export, with fill or fit.

0.9: Video Editor button on the title screen and pause menu.
