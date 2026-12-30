# Removing and reselecting a shared touch layout, 30 December 2026

Local Linux host check for #190 and #194 on `main` at `286e199fc0`.
The [earlier inheritance check](2026-12-29-touch-inheritance.md) reopened
games in one JVM. This case uses three JVMs and one generated library.
It starts with a saved phone Gamepad profile named `ActionProfile`. The three-process check used no
reporter file, import, external download, game or firmware.

## Result

**One case passed across three JVMs.** No change to application code.
Clearing and reselecting the default each left both game config files
byte-for-byte unchanged. The two saves between those actions were explicit.

- Gamebuino followed Gamepad → Phone → Gamepad with opacity 83 → 68 → 91.
  It retained the 176×208 guest size, the Show FPS setting saved while
  the default was off, no named assignment and zero touch overrides.
- The phone kept its named assignment, 85% screen scale and Show FPS.
  The saved template pinned opacity 59 even though it matched the old
  base. In `sharedOverrides`, `extraTouchButtons` remained JSON `null`
  and `touchGamepadMappings` remained `{}`. The base still had its extra
  button and new action. Feedback followed the base from off to on.

## Checked-in import regression

The [additional Android test](../../app/src/androidTest/java/ru/playsoftware/j2meloader/config/TouchDefaultTest.java)
`clearingAndReselectingAnImportPreservesExplicitEmptyOverrides` builds
a generated ActionProfile, encodes and decodes it using the app's file
format, and makes it the default. It exercises both changes of selection,
including a separate Show FPS save, and checks that the empty overrides
stay independent while feedback still follows the linked profile.
It uses the settings page save path. The nested layout editor has a
separate save path outside this test.

The checked-in method passed as a single targeted JUnit test with the
host lab's Android stand-ins. This second run exercised the import codec
and reopened the library in one JVM. The three-process test above
started from a named profile. Neither used the tester's original file
or Android's document picker.

## Scenario

1. Select the profile over a Phone fallback with opacity 68. Load a
   Gamebuino config with the selected opacity 83. Link a phone config
   to a separate profile with opacity 59, one extra button and a custom
   action. Apply a template with no extra buttons, an empty mapping table
   and the same opacity 59 through `TouchTemplate.apply` and
   `GameEdits.save(Scope.PAGE, ...)`. Clear the global selection and exit.
2. In a fresh process, reopen both games, enable Show FPS on Gamebuino
   and save both while the selection is absent. Change the saved Gamepad
   opacity to 91. Change the linked profile's opacity to 77, its action
   from 3 to 4 and its feedback to enabled. Reselect the Gamepad and exit.
3. In another fresh process, reopen the two configs and compare the
   effective fields, explicit overrides and linked profile.

## Local reproduction

Run each command separately in the same Bash session from the repository
root. The helper and generated files stay in the ignored local build tree.
The original run used `run.BOflqc` in `build/continuation-touch-life`.
Its logs are `compile.log`, `prepare.log`, `removed.log` and `restored.log`
beside `check.sh`.

```sh
w=build/continuation-touch-life
r=$(mktemp -d "$w/run.XXXXXX")
d=build/continuation-1229; source "$d/environment"; python3 -B "$d/gentle.py" bash "$w/check.sh" compile
d=build/continuation-1229; source "$d/environment"; python3 -B "$d/gentle.py" bash "$w/check.sh" prepare "$r"
d=build/continuation-1229; source "$d/environment"; python3 -B "$d/gentle.py" bash "$w/check.sh" removed "$r"
d=build/continuation-1229; source "$d/environment"; python3 -B "$d/gentle.py" bash "$w/check.sh" restored "$r"
```

Only `Lifecycle.java` is compiled with `javac -proc:none --release 11`.
The local dependencies are Ubuntu OpenJDK 17.0.21.1, Gson 2.9.0,
JUnit 4.13.2 and Hamcrest Core 1.3. Each command uses nice 18, one
active JVM processor, Serial GC and a 150 MiB heap. The shared wrapper
locks `build/continuation-1229/cpu.lock`, starts or resumes below 73.5 °C
and checks for a pause at 77 °C. It limits each command to four seconds
of active slices with a 40-minute wall limit.

The [previous host lab](2026-12-30-touch-transfer.md) supplies read-only
classes from `build/continuation-touch-transfer/fixed` and `classes`.
The helper compares the saved source of `SharedProfiles`, `ProfileModel`,
`SharedValuesAdapter`, `GameEdits` and the game loading, saving and copying
methods of `ProfilesManager` with this checkout. The lab predates a Zodiac
mapping change outside the two control sets used here. Android file I/O,
sparse arrays and controller defaults use stand-ins. No Android process,
atomic recovery, editor UI, rendering, physical input, gameplay, device,
Gradle, SDK, APK or live release check was performed.
