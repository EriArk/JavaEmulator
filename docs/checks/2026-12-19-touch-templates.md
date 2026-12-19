# Touch layout templates · December 19, 2026

## Scope

Local combined ARM64 development build based on RC 7, using its existing debug
package and version code 350. The release assets, update channel, tester share
and website were unchanged. The build number alone does not identify this change.
[User workflow](../SHARED_PROFILES.md#touch-layout-templates-local-development-build-december-19)
and [issue #194](https://github.com/EriArk/JavaEmulator/issues/194).

## Evidence

The maintainer workflow used the remote Android builder and a disposable API 30
emulator. The checks directory is local, outside the published source tree.
Build, install and instrumentation logs are under
`build/checks/20261219-template/` and the referenced `build/test-runs/` directories.

- `TouchTemplateTest` exercises a left stick, L/OK/R, the 123 switch, an enlarged
  action key sending 5 and an extra key sending 7. The deck sink received held
  directions and simultaneous presses. Release and cancel cleared the inputs.
  Logical sizes included 360 × 800, 800 × 360, 460 × 460 and 800 × 1024.
- A template captured resolved settings and a local opacity override. Checks
  included isolated edits, preserving the profile ID, Undo, Keep, reloading,
  re-export, duplicate names, a missing storage directory, malformed input,
  duplicate fields, unknown identifiers, size and version limits.
- The GP32 Gamepad fixture passed through the control-set selector entries.
  Ambiguous guest codes were unbound. Native GP32 → Zeebo and Playdate tests
  checked target actions, shared positions, the dock key and a 90-degree crank
  gesture. Playdate uses a dial instead of two visible rotation buttons.
  Tests covered Legacy keypad compatibility, an existing destination orientation
  and Split on both sides of 1.4.
- Manual file exchange on the development builds used an Android VIEW intent with
  a temporary content grant, then saved a profile and re-exported via DocumentsUI.
  The parsed input and exported JSON matched. Reopening suggested `Portable (2)`.
  Cancelling preserved the first profile. The system picker reopened the exported
  file. A 5 → 6 change on the numeric layer was discarded on Back. The system
  share sheet showed the layout attachment. Nothing was sent to a third party.
- A manual edit snapped an action slot to a new grid position and
  assigned L to an extra button. Both were present when the saved copy reopened.
  The named profile menu and edit captures include `dragSnap.png`, `extraTap.png`,
  `extraAssign.png`, `saved4.png` and `reload4.png`.
- The local resource audit found 19 matching keys and format arguments in each
  of eight translations. The control-set selector covers the native sets
  returned by the engine registry. This is a coverage check of identifiers,
  not a device test of each translation or engine.

## Final local run

- Remote build and APK in `build/test-runs/20261219-113727-t4s9v5zk`.
  Package `io.github.eriark.abyssme.dingoocheck.debug` installed on the
  emulator. The signature check in `20261219-114050-585fvc1h/evidence` passed.
  APK SHA-256 `ef6171f6c27633baf97f00884e4f473682666a6e3f47c0bdf6426014b40c69fa`.
- Seven template tests passed in `narrow.test`. The preview touch and controller
  confirmation test also passed on square and landscape configurations.
  Captures in `narrow.jpg`, `hand.jpg`, `land.jpg` and `headerFinal.png` cover
  640 × 1280, 880 × 880 and 1440 × 720 at 320 dpi.
- The 51 existing tests in `suite.test` passed across SharedProfilesTest,
  SharedProfileUiTest, TouchDeckTest, PlatformControlsTest, TouchMappingTest,
  TouchGridTest and ExtraTouchButtonTest. Removed the instrumentation package
  and stopped the disposable emulator.

## Visual key picker follow-up (December 19, local only)

The newer combined build remains private. The remote compile log is under
`build/test-runs/20261219-120347-3h6zqv1u/evidence/`. After the wrapper was
interrupted, the packaging process completed. The APK and instrumentation
signatures were checked before installing on the disposable API 30 emulator.
The signed app is in `build/test-runs/20261219-120526-77wurxzx/artifacts/`.
SHA-256: `3180faafbad1a2a52fc55ee6d3aa5f9ec879d7a6cd5973ed5a00e8932286614a`.
Verification and intermediate cleanup logs are in
`build/test-runs/20261219-120713-52lf0pax/evidence/`.

Local evidence in `build/checks/20261219-visual/`:

- `phone3.test` passed 10 tests. A wide toggle button assigned 5 and 8 survived
  file export and import. Input callbacks verified simultaneous presses, a key
  shared with another finger, release, toggle, cancellation and native GP32 A+B.
  A different platform did not inherit the GP32 combination.
- `square3.test` and `landscape3.test` repeated selected workflows. The GP32
  assignment check tapped an unbound extra button, selected A and B on the
  diagram and confirmed the layout with an injected controller A event. The
  first build crashed drawing the empty binding. The final build passed.
- `phone3.jpg`, `square3.jpg` and `landscape3.jpg` record the 640 × 1280,
  880 × 880 and 1440 × 720 screens at 320 dpi. Opened a version 1 file,
  added 5+8, dragged it and held it for properties. See `finalShape.png`,
  `finalHold.png` and `doneDemo.png`. The picker uses the platform's logical
  key arrangement. Long keyboards and small screens may require scrolling.
- `suite3.test` passed 51 related tests after adapting two UI tests to the
  new prompts. Removed the instrumentation package and stopped the emulator.
  No public release, tester upload or Retroid installation was performed.

## Limits

The checks cover Android emulation and input callbacks. The Retroid was not
connected. No physical-device gameplay, release signing, end-to-end chat transfer,
exhaustive device inset coverage or complete platform compatibility run was made.
The overlap hint checks covered button centers in the displayed preview.
Review positions manually after changing screen shape. No automatic packing is
performed. Unsupported keypad layouts can be kept as originals. Cross-platform
copies require manual assignments and do not translate arbitrary native gestures.
Android file managers may lose the custom MIME type or extension. Use **Import
layout** in that case.
