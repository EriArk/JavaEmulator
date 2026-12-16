# Touch layout alignment · December 16, 2026

## Availability

Local combined Android build for verification. The public downloads, distributed tester and update feeds are unchanged. The build uses the existing tester identity and version code 349. No new version was published.

## Behavior

In [Layout](../FAQ.md#how-do-i-move-resize-or-fade-the-buttons), the grid icon toggles a 16 dp grid in logical layout coordinates. The toggle starts off and is stored separately from game profiles. Dragging snaps the center of the selected control while preserving the finger offset. The guides show the actual center, including at a boundary where the allowed range takes precedence. Arrow adjustments advance along one axis. Selecting a key or enabling the grid does not align existing positions.

The shared editor covers individual keys, groups, extras and the menu handle. The legacy keypad, controller-to-touch mapping targets and guest input paths keep their existing behavior. Labels cover the eight editor locales.

## Initial 8 dp checks

The server built the combined APK and Android tests. The local disk-backed run `build/test-runs/20261216-185527-s74fkkav` contains the signed APK, certificate check and the `evidence/grid` captures and results. The host used a disposable API 30 Android emulator. Input events were injected. Physical button presses and live game sessions were not verified.

- [TouchGridTest](../../app/src/androidTest/java/ru/playsoftware/j2meloader/input/TouchGridTest.java) passed on 640×1280, 880×880 and 1440×720 at 320 dpi. The tests cover controller A activation, a 200-event drag with an off-center grip, selection without movement, applying and reopening the draft, disabling the grid and moving away from an edge.
- Inspected the quick editor on all three layouts and injected a separate Android touch drag for the square-screen guide capture. Controller input was simulated. Checked the eight localized labels in XML.
- The existing suites for extra buttons, virtual sticks, touch mappings and menu handle placement passed all 21 tests after updating stale button labels in the extra-button test. Individual key alignment was exercised directly. The other movable targets share the drag code and were not individually measured.

## Initial Retroid Pocket Classic check

Updated the existing combined tester in place. Both grid tests passed on the device with a detached profile. Inspected the Russian dark editor with the grid off and on. After returning to the library, the list of 93 game directories and SHA-256 inventories of 196 data and 187 configuration files matched the pre-update snapshot. Removed the instrumentation package. Local evidence is in `build/test-runs/20261216-190014-u_wziyt0/evidence` and `build/checks/20261216-grid`.

## Larger grid · December 16, 2026

The grid spacing increased from 8 to 16 dp. Free-mode arrows retain their 8 dp step. The off-center drag test now ends 6 dp from the target on each axis so an 8 dp grid would fail it.

Both focused tests passed on Retroid and on the same three API 30 emulator layouts. Inspected the rendered editor in all four cases. After the in-place Retroid update the 93 game entries, 196 data hashes and 187 configuration hashes matched. Removed the temporary instrumentation. Signed local build and captures are in `build/test-runs/20261216-191415-_wfovo87` under `artifacts` and `evidence/grid`. The previous 21-test suite was not repeated for the spacing adjustment. No distribution changes.
