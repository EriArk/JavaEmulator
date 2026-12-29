# Touch profiles and Retroid preflight, 29 December 2026

**Local development only.** Follow-up to the [cross-platform default](2026-12-28-touch-default.md), [#190](https://github.com/EriArk/JavaEmulator/issues/190) and [#194](https://github.com/EriArk/JavaEmulator/issues/194). No release or change to the platform selection.

## Corrections

- [SharedProfileDialog](../../app/src/main/java/ru/playsoftware/j2meloader/config/SharedProfileDialog.java) now returns an external file import to its caller after saving or selecting the default. That flow does not load the library index, so it should never present profile deletion with an empty list of affected games. An import from Settings or the editor returns to its own menu.
- Discarding a parent profile draft reloads the catalog. A separate layout saved inside the editor and its default selection remain visible.
- [Field attribution](../../app/src/main/java/ru/playsoftware/j2meloader/config/SharedProfiles.java) uses the same target compatibility decision as the game. For an incompatible keypad the profile can supply opacity while the keyboard itself still comes from the underlying defaults.
- Translated the 14 new actions and messages into German, Spanish, French, Japanese, Brazilian Portuguese, Russian and Simplified Chinese. English remains the reference.

## Checks

The Android 34 resource compiler accepted [the English file](../../app/src/main/res/values/layout_templates.xml) and its seven translations. All eight contain the same 46 keys with matching format parameters. Rendered text, controller focus and language review are separate checks.

The four [profile file tests](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/TouchDefaultTest.java) passed again on the [host harness](2026-12-28-touch-default.md#evidence-and-limits). An additional [binding test](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/TouchDefaultBindingsTest.java) passed on the same harness. It exercises one synthetic phone gamepad with a chord and an extra key. Its 86 identifiers include the generic phone and engine aliases, covering 75 distinct control sets. The gamepad applied to 80 identifiers and six retained their own layout. All 396 nonempty target mappings checked by the sweep pointed to supported codes. These are counts of mappings and identifiers, not games played or systems approved for release. The host used the controller-button subset of the key map and Android stand-ins.

A small local Android test harness compiled the affected profile, editor, settings and touch deck code against Android API 34. It uses its own storage, no launcher entry and a test-only package. It substitutes the plain Activity and platform widgets for parts of AppCompat and leaves unrelated engines, physical mapping and legacy keyboard services out. It cannot validate the production APK, those services or actual game launches.

The isolated APK passed package ID, signing, alignment and checksum checks. The local run directory is `build/test-runs/20261229-073634-yw5yie3m`. The artifact is `artifacts/profile-check.apk`, SHA-256 `9007d47f240db7d3af7a864ede2e62e85cd4ff2bb2886efb19fb8a14afac571b`. Its runner includes the four file tests and the three-aspect-ratio touch deck test. The additional host binding test was added separately. The temporary test certificate cannot update the combined app. The evidence directory contains the package checks, host and resource results and USB preflight. The compiler ran on a single logical CPU with temperature pauses. No full Gradle or native rebuild ran.

## Device gate

Linux initially denied USB access. At 07:58 local time the session ACL allowed read/write access to the connected Moorechip device. ADB then reported `unauthorized`. The device owner was away, so the on-device debugging prompt is still pending. The wait and local ADB server were stopped. No APK was installed and no library or save data was accessed. See `evidence/usb-authorization.txt` in the local run directory above. The documented build server alias and expected tester signing key were unavailable on this workstation. No public build, combined update, on-device acceptance or release status check.

When the owner is at the unlocked Retroid, restart the local ADB server and confirm the debugging prompt on the device. Recheck the Linux device permissions if the USB connection changed. After authorization, record the installed tester ID, revision, library inventory and save hashes. Run the focused profile checks in temporary storage and remove the instrumentation package. Use the original combined tester certificate for an in-place update. Verify the two real game launches, individual overrides, persistence, undo, controller navigation and unchanged saves from the [device checklist](2026-12-28-touch-default.md#resume-on-android). Keep the [native board runtime checks](2026-12-26-board-runtimes.md) separate from the button mapping tests.
