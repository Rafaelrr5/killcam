# Killcam

When you die in Minecraft, watch the last seconds again before the death screen: a third-person replay
that slows down at the end and holds on you and whoever got you.

- Client-side only: works in singleplayer and on any server, nothing to install on the server.
- Replays what your game saw in the last seconds: you, mobs, other players, arrows and other projectiles, primed TNT.
- The vanilla death message is shown during the replay. At the end you see how many hearts your killer had left.
- Space, Enter or Escape skips. The death screen gets a "Watch killcam" button to see it again.
- Nothing is saved to disk or sent anywhere: the recording lives in memory and is dropped when you respawn.

## Settings

`config/killcam.json` (created on first launch):

| Key | Default | Range | Meaning |
|---|---|---|---|
| `autoPlay` | `true` | | Play the killcam automatically when you die |
| `seconds` | `5` | 2-10 | How many seconds before death to replay |
| `slowMotion` | `0.3` | 0.1-1 | Playback speed of the last second |
| `radius` | `32` | 8-64 | How far from you entities are recorded (blocks) |

## Limits

- Only what your client saw is replayed; blocks are shown as they are now (a crater from the explosion that killed
  you is already there during the replay). Sounds are not replayed.
- Servers with the immediate-respawn rule skip the death screen, so there is no killcam there.
- Not tested yet with shader mods (Iris).

## How it was made

The code was written with heavy AI assistance (Claude), directed, tested and reviewed by Rafael.
Tests: `gradlew test` (logic) and `gradlew runFootage` (scripted death in a real game client; saves frames of the replay).

## License

MIT
