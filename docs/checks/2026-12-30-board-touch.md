# Board touch profiles through a restart and a file transfer

30 December 2026. Private app checks for [#190](https://github.com/EriArk/JavaEmulator/issues/190)
and [#194](https://github.com/EriArk/JavaEmulator/issues/194) on Waydroid
Android 13 x86_64. No integrated ARM64 build, physical test or publication.

## Boundaries

* The test-only host used the app's HandheldActivity, HandheldScreen,
  WebView display, touch deck, profile store, board scripts and staged
  workers. It installed a new private profile, created isolated packages
  and invoked the activities from instrumentation. It bypassed normal
  library selection and the attachment chooser. The host retained test
  dependencies for unrelated settings and services. PixelCopy captured
  the composed application windows. All three installations were removed.
* Thumby Color ran the unmodified [Formula 1 v1.0](https://github.com/joyrider3774/formula1_embedded/releases/tag/v1.0)
  UF2 by Willems Davy, MIT. The local input SHA-256 is
  `3bf377eccf459dbe1c05dd75eb36a0cd603d06cd368a052ce98a281ea7c940fb`.
  See the [input record](2026-12-10-native-boards.md) and the separate
  [Waydroid runtime checks](2026-12-30-boards-android.md).
* The ESPboy window used a diagnostic guest and the ESPboy control set.
  Its four bands test display and input layout. No ESPboy game, silicon
  ROM, physical buttons or guest response to those buttons was checked.
  No complete-game, sound, save or device claim follows from either window.

## Runs

Paths are local under `build/test-runs/<run>/evidence`. Private scripts
are under `build/continuation-1229/board-visual`. The APK jobs used
`tools/remote-build/test-build.py`. Inputs and screen captures have
separate hash lists. No test game, compiled module or private capture
is included in this commit.

| APK preparation | On Android | Result |
| --- | --- | --- |
| `20261230-102546-_9ia4pnb` | `20261230-102945-h7qmizpz` | Eight board sessions in five processes. Ten windows in `ui/index.html`. |
| `20261230-111556-wr833wd5` | `20261230-111904-kt2q8si3` | Three processes. Reproduced the lost placement hint when transferring a 1,420-byte layout. |
| `20261230-112615-3z_jzw4g` | `20261230-112918-cnppaofm` | Recompiled the codec and instrumented runner only. Two processes transferred a 1,436-byte layout and checked three touch boundaries. |

The first pass used one moved Java ME soft key, a square 640 × 640
handheld at 200 dpi and a 540 × 960 phone and 960 × 540 landscape
window at 240 dpi. Default board actions were used without a per-game
override. Automatically unavailable buttons and the unused number switch
were absent. An intentionally unbound key and # remained reachable on
the phone. The number page showed just the intended placeholder.
The [visibility checks](2026-12-30-touch-visibility.md) cover the editor
and the distinction between deliberate and inherited empty slots.

The first score-based trigger could capture the previous title at the
bottom of the screen. A host trace of the same worker and UF2 observed
the two counters before the final rows of the track. The subsequent
Android runs waited for the lower road, a vehicle and changing track
pixels before taking a screenshot. Both races started after two injected
A taps. No display timing or game code was changed to obtain the images.

With the earlier writer, process 27054 exported an adapted layout
from the running square Color game. Process 27241 read the file, compared
the re-encoded bytes, created and selected a second profile, checked the
original Java ME profile and played in landscape. Process 27413 inherited
the new default on the narrow ESPboy screen. LFT began at x = 186
while RGT ended at x = 222. The file had dropped `gapAspect`.

With the [placement fix](2026-12-30-touch-gaps.md#file-transfer-to-a-narrower-board),
process 27673 made a fresh export from the square Color race. Process
27988 read it, confirmed the named copy and the preserved original, then
opened the narrow ESPboy diagnostic. The runtime used LFT, RGT, ACT and
ESC. No LB, RB or empty digit grid was inherited from the source.
RGT ended at x = 222 and LFT covered [222, 318). Injected touchscreen
presses at x = 221, 222 and 317 held exactly the expected single code
(57, 55 and 55), with no held code after each release. See
`phone-moved-esp-import.log` and the unmodified PNGs in `ui/`.
The final run specifically covered this square-to-phone transfer.
The full orientation matrix was not repeated.
