# 0001 Killcam: replay of the last seconds before death

Client-only Fabric mod (Minecraft 1.21.1 first). No new blocks, items or textures.

## Behaviour

- WHEN the player is alive in a world, THEN the client keeps the last 10 s of what it can see
  (positions, rotations, poses and equipment of the player and of living entities, projectiles and primed TNT
  within the configured radius) in memory, and nothing is written to disk or sent anywhere.
- WHEN the player dies and the game would open the death screen, and auto-play is on,
  THEN the killcam plays first: the last `seconds` (default 5) are replayed from a cinematic third-person camera,
  the final second in slow motion, then the camera holds on the moment of death for a short time,
  and then the normal death screen opens.
- WHEN a damage event with an attacking entity reached the player in the recorded window,
  THEN the last such attacker is treated as the killer and the final shot frames both the player and the killer;
  WHEN there is no attacker (fall, lava, starvation), THEN the final shot orbits the player.
- WHILE the killcam plays, THEN the real entities of those kinds are hidden and replaced by replay copies,
  the HUD and the hand are hidden, a letterbox and the vanilla death message are shown,
  and Space or Escape skips straight to the death screen.
- WHEN the death screen is open and a replay exists, THEN it shows a "Watch killcam" button that plays it again.
- WHEN the player respawns or leaves the world during a replay, THEN the replay stops and nothing is left hidden.
- WHEN `config/killcam.json` is missing or invalid, THEN defaults are used and a valid file is written;
  out-of-range values are clamped (seconds 2-10, slowMotion 0.1-1, radius 8-64).

## Limits (v1)

- It only replays what this client saw: entities outside render distance or the radius are not in the replay.
- Blocks are shown as they are now, not as they were (an explosion crater is already there during the replay).
- Sounds are not replayed.
- If the server uses the immediate-respawn game rule there is no death screen, so there is no killcam.

## Evidence

- Unit tests: `src/test/java` (ring buffer, timeline, camera path, config).
- In-game: `gradlew runFootage` scripts a death in a flat world and saves frames of the replay to `build/footage`.
