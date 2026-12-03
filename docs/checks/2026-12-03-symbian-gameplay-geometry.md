# Symbian N95 guest screen modes during gameplay

## Before the layout fix

On December 3, 2026, the existing private ARM64 build on Retroid Pocket Classic ran the same game inputs on separate copies of the RM-320 phone. Android presentation settings stayed the same. The engine reported a 320 × 240 physical panel in both cases. The active guest mode changed from 240 × 320 (960-byte row pitch) to 320 × 240 (1280-byte row pitch).

| Game and inputs | Portrait | Landscape |
| --- | --- | --- |
| Frozen Bubble, UID 2684365482. Press Select to enter level one, then twice more to shoot. | The board, cannon and level indicator fit. Shots change the board. | The top of the same board remains visible. The cannon and level indicator fall below the frame. |
| 3D Minigolf, UID 536875631. Press the right softkey to leave language selection, then the left softkey three times to open Menu, choose Start and accept the player name. | The first hole shows the player, course and both bottom softkeys. The in-game menu can switch to Camera Move Mode. | The same hole appears with a white strip on the right. The bottom controls disappear. Camera Move Mode still opens. Starting the hole in Original restores both softkeys and the full portrait frame. |

In both landscape scenes the rightmost quarter of the image is white apart from the interpolated edge. The game screenshots were 810 × 1080 and 1240 × 930. Comparing them at the reported guest sizes shows the lost bottom area and no extra scenery at the right. This establishes clipping in these editions. It does not identify whether the game or the Symbian application framework selected the narrower drawing area.

A separate Frozen Bubble run restarted a copied phone through Original, Portrait, Landscape and Original. The last mode returned to 240 × 320. The installed phone's file hashes matched before and after. These runs used automated native key input. Touch calibration, physical controller input and 16:9 gameplay were outside this check.

Reproduction uses the opt-in Android tests `ProvidedGameSweepTest` (gameplay) and `GuestScreenDeviceTest` (restart and phone hashes). Local logs and captures are under `build/checks/2026-12-03-symbian50/`; the comparison is `same-scene.png`. The updated settings hint compiled with Android AAPT2 in all eight locales. The tests ran against the existing APK. [Issue #50](https://github.com/EriArk/JavaEmulator/issues/50) remains open for adaptive rendering.

## Fix and device verification

Avkon selects a full-screen application layout using the hardware state's normal or alternate screen mode. On the supplied RM-320, state 0 maps Normal to 240 × 320 and Alternate to 320 × 240. AbyssME selected Landscape in the window server while Avkon still initialized its preferred orientation to Normal. The focused game then had an active, visible 240 × 320 window at (0, 0) inside a 320 × 240 frame. The rightmost 78 sampled columns were entirely white in both 3D Minigolf and the landscape edition of Frozen Bubble. [Symbian's layout selection](https://github.com/SymbianSource/oss.FCL.sf.mw.classicui/blob/master/uifw/AvKon/src/aknsgcc.cpp)

The fix initializes the preferred orientation to Alternate when the selected firmware mode matches the alternate entry for the boot hardware state. Original keeps the phone default. The optional gameplay test can now assert the focused guest UID, guest screen size and presence of an active, visible full-screen application window with `-e sweepWindow WIDTHxHEIGHT`.

| Fixture on Retroid Pocket Classic | Observed result |
| --- | --- |
| Frozen Bubble 320 × 240, N95, Landscape | The first level now renders across all 320 pixels. The right penguin and the edge of the board are visible. Select fires bubbles. |
| Frozen Bubble 240 × 320, N95 | Original shows the full board and cannon. Forcing Landscape still crops the playfield. The two source editions initialize different fixed game sizes. [Author's source downloads](https://sourceforge.net/projects/fb-s60/files/Source/) |
| 3D Minigolf, N95, Landscape | The same first hole fills a 320 × 240 guest window and both bottom softkeys are visible. The camera field of view was not measured. |
| Fruitaholic, Nokia 5800, Landscape | Avkon reported a 640 × 360 window. Touching the language and difficulty menus opened the playable board with both columns visible. |

The 320 × 240 and 240 × 320 Frozen Bubble packages have SHA-256 digests `be1f19675fb6dfb600f416e617792f82d274a1b0be694561a882a3931cc7a4eb` and `6c85b6cfaa4652223409ea2a271585c6d0f397306081087fa6123ab6feb0d6ff`. Both use the same application UID. Each run installed just one edition into a fresh copy of the N95. The N95 restart test cycled through Original, Portrait, Landscape and Original and verified all original virtual-phone files by hash. Input in these tests came from automated guest keys and touch events.

The native changes were built on the maintainer server and installed in place in the private combined Retroid APK (SHA-256 `bde660115b3dfbf6b3a19f29d066a96d4f8fc89b8b05fe2aa1628a8d4c12172c`). Local evidence is under `build/checks/2026-12-03-window50/`, including `before-after.jpg`, the focused-window assertions and the restart log. The public APK was not updated.

### 3D Minigolf camera comparison

On the Retroid, two fresh copies of the same N95 RM-320 phone started hole 1 from the same SIS (UID 536875631). Each received the same four guest softkey presses. Neither run moved the camera or took a shot. The image pairs below are guest captures reduced to the reported pixel sizes, Original 240 × 320 on the left and Landscape 320 × 240 on the right.

![First tee with the camera stationary in Original and Landscape](../../screenshots/development/2026-12-03-marine-golf/minigolf-first-tee.png)

Both views show the same tee, path edges and surrounding rocks. At 54% of frame height the grey tee spans approximately x = 65–180 of 240 in Original and x = 84–240 of 320 in Landscape, about 49% of the width in each. The outer bounds of the fairway at 16% height similarly run from about 37% to 64% of either width. Landscape makes the course look wider and shorter. It shows no additional area of the course at this starting position. This comparison did not determine a projection angle or test other games.
