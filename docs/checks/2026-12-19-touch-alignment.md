# Touch layout source and alignment · December 19, 2026

Local follow-up to [#194](https://github.com/EriArk/JavaEmulator/issues/194).
The baseline was the combined RC 8 tester. The follow-up shares version code 351
and was installed only on a disposable Android 11 emulator. Its ARM64 APK has
SHA-256 `e332471c518eda95b90e4221aefa8ac015fc95623da1f85049368cc02c9e1aaf`.
No release assets, feeds or shared APKs changed.

## Reproduction without a file

In portrait at 720 × 1440, 320 dpi, open a Gamepad layout with a left stick,
L / OK / R, a 1.25× action-right button (5) shifted by −0.04 horizontally,
and an extra 7 at normalized y = 0.15. Compare the preview after mapping it
back to game pixels with a runtime TouchDeck laid out at the specified surface
size. Y is measured from the top of that surface. A dock sits above the surface.

| Toolbar | Surface | RC 8 preview Y for 5 | Runtime Y for 5 | Fixed preview Y for 5 | Extra 7 Y before → after / runtime |
| --- | --- | ---: | ---: | ---: | --- |
| Regular | 720 × 1440 | 1096 | 1192 | 1192 | 329.2 → 343.6 / 343.6 |
| Compact, floating | 720 × 1440 | 1096 | 1288 | 1288 | 329.2 → 343.6 / 343.6 |
| Compact, docked | 720 × 1344 | 1096 | 1192 | 1192 | 329.2 → 329.2 / 329.2 |

The previous editor used display metrics with a density-1 deck and did not
attach the compact toolbar. In this case the metrics lost 96 px of height and
the compact action layout needed one fewer row. The new editor uses the measured
surface or the calibrated window and actual density. It transforms the complete
deck once and reverses that transform for input. Saved coordinates are unchanged.

## Checks

- 55 instrumentation tests passed at 880 × 880, 320 dpi, covering shared profiles,
  profile UI, touch mapping, grid, platform controls, decks and extra buttons.
- All 11 TouchTemplateTest cases passed at 640 × 1280, 320 dpi and 1440 × 760,
  360 dpi. The four TouchGridTest cases also passed at the wider size.
- With gesture navigation and the tall cutout overlay at 720 × 1440, all four
  grid and two source-selection UI cases passed. Reviewed the rendered editor
  and source choices on phone, square and wide screens.
- TouchGridTest compares each key rectangle and center hit on the actions and
  digits layers with separate and overlay controls in all three toolbar modes.
  It checks key-down and key-up for 5 and the extra key. A second test uses a
  GameChrome session with a display 37 px shorter and 19 px narrower, the Java
  VirtualKeyboard resize path, a reversible trial, Keep, profile reload, editor
  reopen and a layout-file round trip. The measured key rectangles matched.
- Known phone-with-stick and Zeebo profiles and an older GP32 profile opened
  directly for copying. A mixed GP32 / Zeebo profile offered only those two
  choices when used as a template. Back and selection left its source metadata
  untouched. Resolution tests also cover aliases, unknown IDs, chords, stored
  metadata, numeric ambiguity and separation from the destination.

Local evidence under `build/checks/20261219-194fix/` includes `before.measure`,
`check4.measure`, `final.test`, `phone2.test`, `finalwide.test`, `livewide.test`,
`nav.test`, `nav.overlay`, `actions.png` and the source-choice captures.
The Java test exercises the real keyboard in a test host. No full game session,
physical Retroid, reporter handset, external share recipient or release update
was tested in this pass.
