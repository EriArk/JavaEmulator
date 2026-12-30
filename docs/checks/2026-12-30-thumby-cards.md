# Original Thumby and Thumby Color on Android, 30 December 2026

The original Thumby player showed **1** after ZIP reimport and a cold
restart. Formula 1 on Thumby Color showed **20** next to a new score of
**0** after a separate restart. Both cards remained in one private test
library with two launches each. The check also exposed an FPS label
covering part of the original Thumby counter. The new placement leaves
the digit visible.

Local work on #113 and #161. Waydroid Android 13 x86-64 with a separate
data directory. The [DUMP-protected test activities](../../tools/board-probe/android/README.md#two-thumby-shelves-in-the-same-private-library)
call the platform installers, settings and launch paths. The test
application uses its own storage guard and the app's actual player
activities, WebView, input, pause menu and flash storage. No public
library UI or existing player data was involved.

## Inputs and build scope

- [Donut Clicker 2.5 by Taco_pwr (BeepyDev)](2026-12-30-thumby-donut.md#inputs-and-isolation),
  CC BY-SA 4.0. The 8,174-byte script matched the verified catalogue v26
  digest. See the [source and firmware review](2026-12-30-thumby-inputs.md).
- [Willems Davy's Formula 1 v1.0](https://github.com/joyrider3774/formula1_embedded/releases/tag/v1.0).
  The 282,624-byte UF2 matched the [recorded Color input](2026-12-10-native-boards.md).
  The games were staged separately and checked again in Android.
- Offline test APKs prepared via `tools/remote-build/test-build.py` using
  selected sources and cached dependencies. Checked all 140 selected
  assets against their source bytes and verified board runtime and notice
  coverage. The package includes the reviewed Thumby boot image and
  MicroPython. It omits the PicoSystem guest, ESPboy system image,
  game files and native shared libraries. Neither an Internet permission
  nor a user profile was needed.
- A previous test launcher failed on a screenshot URI with an old
  application ID in cached bytecode. Recompiling `Screenshots` with the
  temporary ID and comparing the manifest authority with DEX resolved
  that fixture problem. This did not establish a shipped application bug.

## Original Thumby

1. The player launched an installed script under the custom name
   **Little bakery**, with favorite, touch controls and Show FPS set.
   [DonutScreen](../../tools/board-probe/android/host/thumby/DonutScreen.java)
   recognized 0 at presented frame 19 and 1 at frame 31 after one touch
   on A. At frame 137 the flash contained both a save and backup for 1.
   Exited via the menu after that write.
2. [DonutCard](../../tools/board-probe/android/host/thumby/DonutCard.java)
   created a ZIP on the test instance with the same guest. Reimport
   changed the source digest and installed ZIP without changing the last
   play timestamp, game identity, title, favorite, FPS choice or the
   contents of the four flash pages (0, 117, 119 and 121).
3. Force-stopped just the test package. The library and player PIDs
   changed from 7703/7758 to 8617/8641. The first recognized counter
   was 1 at frame 7 with matching flash data, before any guest key.
   The card ID stayed `-1080000000` and plays followed 0, 1, 1, 2 across
   install, reimport, prelaunch inspection and final inspection.

## Thumby Color

Opened the UF2 with Show FPS and no ESPboy system image. Started a race
with A, steered into the right lane with a D-pad event and used Left.
The best and current scores both reached 20. The flash record in sector
4094 had CRC 221 and SHA-256
`2a8859e3ce44c726365b99db12bc8118b476f5aa8dd43e14275afdd1068b7947`.
Selected the exit action with the D-pad and gamepad A. After a force-stop
the PIDs changed from 9100/9126 to 10010/10034. In a fresh race, frame
110 showed the same best-score pixels alongside a zero. The sector
matched before opening again and after the second exit. A fresh library
process found distinct cards, both with the expected history.

## Reading the counter

The first square capture (`mono-ready.png`) shows how the FPS label
overlaps the zero. The 72 × 40 LCD nearly fills the width. If the usual
top label overlaps the picture and neither side fits,
[GameChrome](../../app/src/main/java/ru/playsoftware/j2meloader/input/GameChrome.java)
now tries the gap below the LCD. It checks the safe bottom, touch keys
and other controls, and clears both offsets when the picture moves.

A focused follow-up with only Donut Clicker passed the 13
[placement checks](../../app/src/androidTest/java/ru/playsoftware/j2meloader/input/CounterMargins.java)
on Android. Reviewed the actual zero, keys, FPS and pause screens at
320 dpi in one process, PID 10774.

| Display | Observed label top left | Placement |
| --- | --- | --- |
| 720 × 720 | 317, 413 | Between the D-pad and face buttons below the image |
| 640 × 1200 | 277, 10 | Above the LCD |
| 1200 × 640 | 557, 10 | Above the LCD |

Returned to square. Touch opened the exit dialog, D-pad Down moved focus
and gamepad A returned to the launcher. The wide pause dock scrolls to
its last actions. The long unbroken Color filename wrapped with its final
digit on a separate line on square.

## Reproduction and limits

The [two log readers](../../tools/board-probe/android/host/) passed against
the combined UID log `shelves.log`. The private build and session records
are under `build/test-runs/`. The first build and session are
`20261230-171756-7s7d6rwc` and `20261230-172155-wcn_jhgr`.
The placement build and session are `20261230-173359-gsnkab_5` and
`20261230-174334-bbt5cbx6`. The latter's `evidence/ui/index.html` links
13 original captures. Both test installations were removed, their file
paths checked and the display restored.

Several thermal pauses interrupted gameplay. No timing, audio quality,
physical input, Retroid, ARM64, clean full APK, release or distribution
claim. The older combined Retroid check used different code.
