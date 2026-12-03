# Symbian N95 guest screen modes during gameplay

On December 3, 2026, the existing private ARM64 build on Retroid Pocket Classic ran the same game inputs on separate copies of the RM-320 phone. Android presentation settings stayed the same. The engine reported a 320 × 240 physical panel in both cases. The active guest mode changed from 240 × 320 (960-byte row pitch) to 320 × 240 (1280-byte row pitch).

| Game and inputs | Portrait | Landscape |
| --- | --- | --- |
| Frozen Bubble, UID 2684365482. Press Select to enter level one, then twice more to shoot. | The board, cannon and level indicator fit. Shots change the board. | The top of the same board remains visible. The cannon and level indicator fall below the frame. |
| 3D Minigolf, UID 536875631. Press the right softkey to leave language selection, then the left softkey three times to open Menu, choose Start and accept the player name. | The first hole shows the player, course and both bottom softkeys. The in-game menu can switch to Camera Move Mode. | The same hole appears with a white strip on the right. The bottom controls disappear. Camera Move Mode still opens. Starting the hole in Original restores both softkeys and the full portrait frame. |

In both landscape scenes the rightmost quarter of the image is white apart from the interpolated edge. The game screenshots were 810 × 1080 and 1240 × 930. Comparing them at the reported guest sizes shows the lost bottom area and no extra scenery at the right. This establishes clipping in these editions. It does not identify whether the game or the Symbian application framework selected the narrower drawing area.

A separate Frozen Bubble run restarted a copied phone through Original, Portrait, Landscape and Original. The last mode returned to 240 × 320. The installed phone's file hashes matched before and after. These runs used automated native key input. Touch calibration, physical controller input and 16:9 gameplay were outside this check.

Reproduction uses the opt-in Android tests `ProvidedGameSweepTest` (gameplay) and `GuestScreenDeviceTest` (restart and phone hashes). Local logs and captures are under `build/checks/2026-12-03-symbian50/`; the comparison is `same-scene.png`. The updated settings hint compiled with Android AAPT2 in all eight locales. The tests ran against the existing APK. [Issue #50](https://github.com/EriArk/JavaEmulator/issues/50) remains open for adaptive rendering.
