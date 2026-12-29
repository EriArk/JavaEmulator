# System files before Play, 30 December 2026

Local Linux check for [#185](https://github.com/EriArk/JavaEmulator/issues/185)
on `main` at `a725e2b55ea369077be48109be8e5461c84a88e0` with the four
library edits below. [ExternalLibrary.packageProvider](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/ExternalLibrary.java)
maps 77 to WQX and 81 to BB10. The ARM64 selection in `settings.gradle`
and private switches in `app/build.gradle` use the same host sources.

| Shelf and hook | Required under the selected library | Scope |
| --- | --- | --- |
| [59 GVM / GNEX](../../engines/gnex/host/io/github/eriark/abyssme/gnex/GnexLibrary.java#L27) | Nonempty `gnex/system/Kingston-2.12.rom` | Swerve is title-specific. |
| [68 Hiptop](../../engines/hiptop/host/HiptopLibrary.java#L80) | Nonempty `hiptop/system/runtime.zip` | Handset and Simulator share the pack. |
| [73 ExEn](../../engines/exen/host/ExenLibrary.java#L65) | `exen/system/gensimu.exe` | [Handyplay](../../engines/exen/native/android.patch#L300) reads through byte 348,879 counting from zero. [Portable](../../engines/exen/portable/program.cpp#L339) requires exactly 405,504 bytes. EEPROM is optional. |
| [77 NC1020](../../engines/wqx/host/WqxLibrary.java#L29) | Exactly 24 MiB at `wqx/system/obj_lu.bin` | The 1 MiB FLS is game input. |

Each `missingSystemFile` checks regular file metadata only. A positive result
for presence cannot certify content, runtime compatibility or handset link
maps. Import validation is unchanged. The ExEn installer still requires the
original size and SHA-256 for the executable.

## Reproduce

Run from the repository root with OpenJDK 17.0.21.1. The local wrapper
uses nice 18, one shared `build/continuation-1229/cpu.lock`, starts below
68,000 millidegrees and pauses at 77,000. The probe uses one CPU per JVM,
160 MiB maximum heap and `javac --release 11`.

```sh
JAVA_HOME="$PWD/build/board-review/java-test/jre/usr/lib/jvm/java-17-openjdk-amd64" \
  build/continuation-1229/job python3 -B tools/resource-probe/check.py
```

All eight generated imports passed with each value of the ExEn bridge flag
(16 cases). The [probe](../../tools/resource-probe/ResourceProbe.java) used
SGS versions 1, 2, 4 and 36, both Hiptop formats, EXN and FLS. It checked
missing, empty and directory paths, size boundaries, optional inputs alone,
rejected replacements, storage changes, older cards without format metadata,
Play and trial history, settings access and removal after setup. Java inputs
excluding generated stubs had SHA-256
`6eca282ed8d1b20d10f615affe97fa722a5fa15dd8730a63cec2d78681233ce1`
in compile order.

Only generated headers, ZIP entries and placeholder files in a temporary
ignored build directory were used. The registry, importers and managed
cards were real. Android, storage selection, `SetupDialog.offer`, activity
launch and build flags were simulated. No genuine system files, Android
build, UI, native execution, device, backup or release verification.
