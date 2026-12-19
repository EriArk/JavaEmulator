# Per-game settings and search, December 19, 2026

Local work on [#190](https://github.com/EriArk/JavaEmulator/issues/190) from
`4509b606`. The private ARM64 test package uses the existing RC 9 identifier
and version code 352. SHA-256 of the tested package is
`31d030c7685549d2886a78aadce361f22e60040d560ce83b9eaf0e350ea527e2`.
No release, tester upload, feed change or Discord announcement.

## Reproduction

1. Open a game’s Controls from the Library and choose Edit touch layout.
   Save should be disabled until a change. Move a control right and save.
   The editor closes to Controls. Reopen the configuration from storage.
   Repeat through pause and the Layout shortcut. Only the shortcut resumes play.
2. Start a temporary picture change, edit a layout, then revert the trial.
   The layout stays saved. Repeat with pending controls and a saved picture.
   An unrelated frame limit must remain in its original scope.
3. From Settings search, enter “button opacity”. Open the result for default
   touch controls. Focus should be on the slider. Return to the search results.
   “Stick” distinguishes touch controls from physical controller profiles.
4. Test a routine change for more than 20 seconds. The Java ME and shared
   handheld hosts offer a return to the draft. Risky screen tests have a
   countdown. Existing engine-specific recovery paths retain their own rules.

## Evidence and limits

Local evidence is in `build/checks/20261219-190save`. Builds ran on the
maintainer server. Android instrumentation ran on an isolated Android 11
emulator using ARM translation. The fixture exercises the shared dialogs
with a test host. It reloads the actual game configuration from disk.
It does not measure frame timing or prove physical controller behavior.
The controls views were laid out at 320 × 480, 440 × 440 and 560 × 300 dp
with enlarged text. The editor also ran at 720 × 1440, 880 × 880 and
1440 × 760 pixels. See the local PNG captures and `resources.log`.

No Retroid was connected. In-person usability sessions, full process-death
restoration across every host and picker, restart-only changes, the old
compatibility activity and the complete engine matrix remain outside this
verification. Keep #190 open.

The fixture moves the Playdate crank using the editor's right-step control,
then uses a click or D-pad Center on Save. The assertion checks that the
change exists in the reloaded geometry and no preview callback fired. The
mapping fixture duplicates the current mapping, saves it, captures B for a
zone and checks that both fields remain present after reopening. The search
fixture checks five English terms and follows the opacity result through
focus and Back. Resource validation covers the eight language sets. It is
not a translated search usability study.

The first expanded run exposed stale assertions about immediate vibration,
the Modern popup background, the first spinner on Display, the former
in-page resolution selector and the position of Sony Ericsson in the phone
list. The follow-up tests use the current labelled controls, the actual
screen-size dialog, skin-appropriate backgrounds and the named profile.
The display teardown regression found in the earlier run was fixed by
finishing the previous panel before capturing its successor’s baseline.

Final result: 116 instrumentation tests passed (`five.test`, 76.613 seconds)
on the same application binary with the updated test package. The separate
square and landscape runs of the one-save journey passed on the preceding
iteration. The development APK stayed on Data. The instrumentation package
was uninstalled and the disposable emulator stopped.
