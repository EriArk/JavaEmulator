# Maemo 5 and MeeGo Harmattan on Retroid

On November 30, 2026 the private combined ARM64 build ran original ARM little-endian Debian packages from two separate library shelves on a Retroid Pocket Classic. Each package provided its own executable, title and artwork. Games run inside an offline ARMv7 Linux guest with a software SDL 1.2 display, keyboard, pointer, PCM audio and writable per-game storage. Neither tested game required handset firmware. [Platform selector](../../screenshots/development/2026-11-30-linux-phones/platforms.png) · [Build instructions](../../engines/gp2x/linuxphones/README.md) · [Platform issue](https://github.com/EriArk/JavaEmulator/issues/78)

| Device and game | Observations |
| --- | --- |
| Nokia N900 · Alien Blaster 0.1-2 | The package's first-run script installed its level settings. The touch keypad's KP Enter opened the difficulty menu. Mapped gamepad events selected a difficulty, moved the ship and fired. The FPS overlay showed 13 during the sampled flight. Android playback capture produced 8.77 seconds with a mean of −19.1 dBFS and a peak of −5.1 dBFS. Cold reopening the package took about 16 seconds to reach visible game UI. [Controls](../../screenshots/development/2026-11-30-linux-phones/maemo-controls.png) · [Flight](../../screenshots/development/2026-11-30-linux-phones/maemo-flight.png) |
| Nokia N9 · A Quest Too Far 1.3-maemo13 | The Y button sent Space to enter the cave and advance messages. Directional input moved the character and triggered an encounter with a giant ant. Saved a dungeon checkpoint, stopped the Android process, reopened the package and loaded the checkpoint. The dungeon image matched the saved scene pixel for pixel before further input. Cold reopening took about 10 seconds. In-game audio was not verified for this title. [Dungeon](../../screenshots/development/2026-11-30-linux-phones/harmattan-dungeon.png) · [Encounter](../../screenshots/development/2026-11-30-linux-phones/harmattan-ant.png) · [Restored checkpoint](../../screenshots/development/2026-11-30-linux-phones/harmattan-restored.png) |

The Android backup test exported both installed games and restored each into an isolated library. Both cards appeared in their restored libraries. Package payloads and virtual disks matched the originals byte for byte, and controller mapping, display scaling and FPS settings survived the transfer.

Inputs were Android gamepad events and touchscreen taps sent over USB. The existing installation retained all 179 catalog rows, 381 prior handheld cards and 744 prior save-file hashes in the inventory excluding BREW. Adding these games brought the handheld card count to 383. The test measured Android playback and injected input. Physical speaker output, player-operated controls and complete playthroughs remain unverified.

Both shelves support SDL 1.2 software rendering with SDL_image and SDL_mixer. Native GTK/Hildon, Qt Quick, Harmattan invoker, hardware GLES and Nokia system services need additional implementation. For example, the separately inspected FollowMee package starts via Harmattan's invoker and requests Qt libraries. Performance depends on the title and scene.

| Original package | SHA-256 |
| --- | --- |
| [Alien Blaster from Maemo Extras Fremantle](https://maemo.plan9.de/apt-mirror/mirror/repository.maemo.org/extras/pool/fremantle-1.3/free/a/alienblaster/alienblaster_0.1-2_armel.deb) | `4162a2859920ffb9b444a49d8dfe600ddc0f68fa65d8c8310dc60d32f1146f74` |
| [A Quest Too Far from the Harmattan port maintainer](https://openrepos.net/content/rzr/questtoofar) | `b3aa506f5e084430f6cd948b88c3f3429efc80fe9ff3d55d472c1b92c0c1ea09` |
