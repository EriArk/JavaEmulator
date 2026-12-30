# Immediate layout defaults on Android, 30 December 2026

Local follow-up to [#190](https://github.com/EriArk/JavaEmulator/issues/190)
and [#194](https://github.com/EriArk/JavaEmulator/issues/194). A new
document named `ActionProfile.abysslayout` reproduced a failure consistent
with the reported workflow. The original Discord attachment and the
reporter's device were unavailable. The test used only generated settings.

## Reproduction

A separate Android UID encoded the 1,160-byte file with the app's codec
and shared it through FileProvider. The phone gamepad had opacity 87%,
a bottom key named Eight bound to 8, a Jump button bound to 7, and
different horizontal offsets in its two orientations. The recipient used
the [real receiver](../../app/src/main/java/ru/playsoftware/j2meloader/config/LayoutExchange.java)
and its manifest filters. A missing read grant was rejected without adding
a profile. The grant check is unchanged.

1. Open the document, choose **Save as…**, keep the suggested name and save.
2. Choose **Use as default for all platforms** and confirm without leaving
   the import.
3. Before the fix the dialog reported that the profile had changed. The
   catalog contained the profile with no default. Closing it and selecting
   the very same item under **Touch profiles** worked.

The [confirmation](../../app/src/main/java/ru/playsoftware/j2meloader/config/SharedProfileDialog.java)
compared a live Java float with the decimal read back from the catalog.
Widening both to double made an untouched offset such as `-0.02f` look
different. [SharedProfiles](../../app/src/main/java/ru/playsoftware/j2meloader/config/SharedProfiles.java)
now compares the stored JSON representation when direct equality fails.
It still checks the ID, name and source controls. The same check guards
editing a profile. There is no rounding tolerance or migration.

The [Android regression](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/TouchDefaultTest.java)
failed at the post-save comparison before the change. All six tests in
that class passed after it on the host. A missing entry, renamed entry,
different control set or next representable float still fails the comparison.

## Waydroid results

Two test-only packages used separate Android UIDs on an isolated API 33
x86_64 system. The corrected recipient passed 35 tests with no skips.
The shell check initially undercounted by one because the first name
followed the instrumentation bundle prefix. Parsing the stored output
verified 35 distinct completed names, zero failures and result code -1.
The seven classes cover touch defaults, bindings, inheritance, round trips,
fallback exports, config reads and five modern template cases.

| UI run | Observed behavior |
| --- | --- |
| 540 × 960 at 240 dpi, PID 4191 | ACTION_VIEW opened the editor. Touch saved a copy and D-pad confirmation immediately assigned it. ESPboy emitted press and release for ACT (-5) and LFT (55). Its unused left face button emitted nothing. Save changed the game's opacity to 44%. Thumby Color inherited 87%, with A (-5), LB (42) and RB (35). |
| 640 × 640 at 200 dpi, PID 5042 | A new process kept only `touchOpacity` as the ESPboy override and no overrides on Thumby Color. The phone still displayed Eight and Jump and emitted 56 and 55. The boards had their own actions. ACTION_SEND offered `ActionProfile (2)` and kept the original. The square software keyboard clipped the name field. Back hid it so the copy could be saved. |
| Same square session | D-pad, A and B operated the selector and **Restore previous defaults**. The two named profiles stayed intact. ESPboy reopened with layout 0 at 44%, Thumby Color with layout 0 at 100%. |
| 960 × 540 at 240 dpi, PID 5941 | Both profiles and the cleared selection survived another process start. Cancelling a third copy left two profiles. Reselecting the first restored gamepad layout 1 at 44% and 87%. Thumby Color press and release worked in landscape too. |

The runner used real files, Android dialogs, the editor, control settings,
profile storage and TouchDeck. The test host substituted framework widgets
for AppCompat, supplied private paths, a small launch screen and a key sink,
and omitted unrelated services and legacy editing. Keys were sent through
Android input. The harness's own Controls and Back bar overlaps the very
top of the landscape deck. No physical controller, full game, guest boot,
Retroid, combined ARM64 build, upgrade or live release was tested here.
Both temporary packages were removed after the check.

## Local evidence

Private runs are under `build/test-runs` on Data. The ignored scripts in
`build/continuation-1229/replay` use `tools/remote-build/test-build.py`
for packaging, alignment, temporary signing, installation and evidence.

* `20261230-070623-nr7pwes7` built the earlier two-app test.
  `20261230-071141-bacni5iv/evidence/ui` has `default-selected.png` and
  `before-via-settings.png` for the failing and working routes.
* `20261230-071714-0ofsvkk0` built the updated pair. The three changed
  sources match `evidence/java-inputs.sha256`. Recipient SHA-256
  `a44eca149a51a0f9b3c3664b663717ff3d461dd8a80d6f3705daba9a768418d0`.
* `20261230-072102-6cz681cn/evidence` contains the 35-test output, UID
  records, three UI sessions, 31 screenshots, Android UI trees, input
  log and `journey-pass.txt`. Recheck the saved observations with
  `python3 -B build/continuation-1229/replay/check-profile-sandbox.py`.
* `build/continuation-1229/fresh-default-ccim` contains the focused JVM
  failure and success. It uses a host JSON reader and filesystem stand-ins.

## Naming a profile with the keyboard visible

The earlier square capture `square-copy-later.png` and UI dump showed a
22 px field. With the AOSP keyboard raised, Android left only 135 px above
it. [MenuPrompt](../../app/src/main/java/ru/playsoftware/j2meloader/ui/MenuPrompt.java)
now measures the available height of single-field prompts. Below 170 dp
it keeps the dialog title for accessibility, hides the repeated visual
heading and reduces the vertical gaps. An empty field without a hint uses
the title. With space again the heading and normal padding return.

Recompiled the affected class and repackaged the same Android test
using `replay/android-prompt.sh`. Verified the source digests against
`20261230-073035-penkdj8b/evidence/java-inputs.sha256`. The recipient
SHA-256 was `45e2a18d0aec782bf297d2665d83dabfa2ffbeee691a4c84e45cdaa83516ae53`.
The following files are in `20261230-073455-j9eppowg/evidence/ui`. Screen
inspection used the earlier failing view and the app's other prompts.
There was no separate approved drawing for this dialog.

* **Square, 640 × 640 at 200 dpi**. `compact-field` shows a 60 px
  (48 dp) edit field and two 65 px actions fully above the keyboard.
  Typed `SquarePad`. Back restored the full heading and kept the name
  (`full-title`). Reopened the keyboard, tapped Save, selected the new
  profile as default and confirmed with controller keys (`applied-square`).
* **Phone, 540 × 960 at 240 dpi**. A new process reported the same
  default. `phone-name` shows the normal title, 72 px input and 78 px
  actions with the keyboard present. D-pad moved through Cancel to Save,
  A saved another copy, and Done left two profiles with SquarePad active.
* **Landscape, 960 × 540 at 240 dpi**. The Android keyboard used its own
  full-screen editor (`wide-keyboard`). Back restored the prompt and
  `ActionProfile (2)` (`wide-return`). B returned to the import, then
  home. `back-wide.xml` still lists two profiles and SquarePad.

These were fresh Waydroid processes in the same temporary app with its
own files. The controls and text used Android input events. No hardware
keyboard, physical gamepad, guest gameplay or complete APK was tested.

## Create a new touch profile from scratch

The name prompt previously said **Save** while opening an uncommitted
draft. Back then offered **Save changes** and **Save shared settings**
consecutively, even with no linked games. See `fresh-exit.png` and
`fresh-confirm.png` in `20261230-073455-j9eppowg/evidence/ui`.

[SharedProfileDialog](../../app/src/main/java/ru/playsoftware/j2meloader/config/SharedProfileDialog.java)
now labels this step **Edit** for new touch controls only. The draft opens
with **Save profile** visible and focus on **Platform buttons**. A new
entry has no linked games, so the direct save and the exit guard's Save
both write the new entry and offer **Use as default for all platforms**.
Editing existing shared settings still requests confirmation. The store
reread, name checks and catalog merge apply to either route. Saving an
imported copy keeps its immediate Save action.

The isolated tool recompiled only SharedProfileDialog among 87 inputs
to the earlier two-app harness. Source checksums match the record in
`20261230-074934-wd9v9nxe/evidence`. The recipient APK SHA-256 was
`3c472872a2af004a738b756e3f8ded853fbb0911c0fd48b98d756b144d59a0e0`.
UI evidence is in `20261230-080211-ln2nk0ig/evidence`.

| Waydroid test | Result |
| --- | --- |
| Square, 640 × 640 at 200 dpi | Typed FreshPad, tapped Edit, selected Gamepad and dragged L from (174,277) to (289,278) in the preview. Done, D-pad Up and A saved directly. A opened the global confirmation, Right and A assigned FreshPad. See `new-settings`, `pad0`, `pad1`, `post-edit`, `fresh-direct` and `default-fresh`. |
| Portrait, 540 × 960 at 240 dpi | After process restart ESPboy and Thumby Color used the assigned gamepad. The shifted ESPboy LFT and adjacent RGT sent 55 and 57. Thumby Color kept LB and A at 42 and −5. Each press got a release. Opening Edit by controller and discarding LeaveDraft left one profile with FreshPad selected. The existing entry still requested confirmation with three linked test games. See `phone-edit`, `draft-prompt`, `after-discard` and `existing-guard`. |
| Landscape, 960 × 540 at 240 dpi | Back from editing WideDraft followed by A saved the second entry directly. Done kept FreshPad selected. A subsequent external import still offered **Save**. Cancellation kept both profiles and the default. See `wide-edit-button`, `wide-new-draft`, `wide-back-save`, `wide-still-save` and `wide-cancel`. |

The square test window has system bars and a wide deck. The immersive
square preview uses the tall version. On the narrower tall phone the two
moved and stationary shoulder keys still overlapped partly. Both centers
worked. See `phone-new-espboy.png`. This aspect-ratio case needs its
own follow-up. The measurements use the temporary Android UI, synthesized
key events and button sinks. No guest, physical gamepad, release package
or physical device was involved. Both isolated UIDs were uninstalled.

The new [instrumentation case](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/SharedProfileUiTest.java)
compiled with the two current profile classes against Android 34 and the
[existing test projection](2026-12-30-joint-test-classes.md). The first
attempt used an older cached Entry without `sameDefinition`. Including the
current SharedProfiles fixed that mismatch. The new method was compiled
only. The Waydroid actions above exercised the UI separately.
