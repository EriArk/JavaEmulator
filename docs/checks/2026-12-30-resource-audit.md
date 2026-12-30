# System resources by launch path, 30 December 2026

Local Linux review for [#185](https://github.com/EriArk/JavaEmulator/issues/185)
on `main` after `50b58d53` with the four local
[preflight changes](2026-12-30-resource-preflight.md) and work in progress
on backup and board files. Ten checks passed. The saved local report
`build/continuation-1229/126-paths.json` fingerprints 219 normalized text
inputs with aggregate SHA-256
`3c0162ba330ac763dcd50fa442d447a29800fbf9093d74b7a85502b2164d70eb`.

The [ledger](../../tools/resource-audit/routes.tsv) extends the
[inventory](../catalogue/system-resources.tsv) by ID. The [checker](../../tools/resource-audit/audit.py)
joins launcher gates, importers, setup and Archive metadata. Each row counts
base paths once. Six planned systems stay separate.

| Source preset | IDs | No extra system input found | Required | Conditional | Optional | Override | Companion | Fullflash as card |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| ARM64 | 59 | 38 | 14 | 3 | 2 | 1 | 1 | 0 |
| ARMv7 | 2 | 2 | 0 | 0 | 0 | 0 | 0 | 0 |
| Combined tester | 90 | 56 | 23 | 5 | 2 | 2 | 1 | 1 |

The [RC 11 IDs](../catalogue/published.json) match the ARM64 release gates
and ARMv7 base predicate. See the [payload gap on 31 and 32](../../engines/boards/README.md).
ARM64 requires player files on 3, 4, 8, 12, 16, 21, 47, 48, 59, 68, 73,
76, 77 and 89. Check 14 by BIOS service, 32 by BIN versus LGE and 80 by
shared resource use. Psion 47 selects its EPOC ROM in the player.

The 126 routes include four tester additions on existing shelves (18, 40,
47, 65), [31 additional shelves plus ExEn 73](../../tools/portable_matrix.py)
with alternative players. The separate Siemens build is identified as
`pmb` in the JSON. The other 31 alternatives select `portable`. Portable 61 adds three mandatory boot and DSP
files. Portable 62 still needs the SDK target. Both ExEn engines require
the simulator. Selected native Zodiac programs can skip the Palm ROM.

## Results and follow-up

1. The portable GameKing family spans ten shelves. Six retain BIOS checks.
   IDs 37, 38, 41 and 42 need game sets only. The [GamePark](2026-12-30-gamepark-saves.md)
   and [Linux phone](2026-12-30-phone-saves.md) players now import a supported
   matching virtual disk once. QEMU checkpoints need the original engine.
2. [Shared setup](../../app/src/main/java/ru/playsoftware/j2meloader/applist/SetupDialog.java)
   on 15, 28, 29, 43, 52 and 53 was extended to 59, 68, 73 and 77. A
   [JVM probe](2026-12-30-resource-preflight.md) checked both ExEn variants
   and all four launchers. Swerve and EEPROM remain optional.
   The [Communicator check](2026-12-30-geos-setup.md) adds 62 for both
   backends when the game still needs a base disk.
   [Sharp Zaurus](2026-12-30-zaurus-start.md) asks for the NAND even
   for an existing machine. The seed is only needed for a new game disk.
   [Didj](2026-12-30-didj-setup.md) checks all three required components
   for both backends on shelf 79 before Play.
   [ESPboy](2026-12-30-espboy-setup.md) checks native BIN images on
   shelf 32 when the APK contains the board module. LGE skips the ROM.
   [Newton](2026-12-30-newton-setup.md) checks for installed candidates
   on shelf 48 and can still ask which ROM to use. The follow-up suite
   passed all eleven checks with 15 shared setup entries.
3. IDs 47, 48 and the legacy route for 49 use firmware directories.
   The [private backup probe](2026-12-30-firmware-backup.md) separately
   exercises export, preview and restore with generated files. The audit
   compares those directories with the backup policy and locates version
   3 handlers in source.

## Reproduce

Run separately from the root below 75000 millidegrees on thermal_zone0.

```sh
nice -n 18 flock build/continuation-1229/cpu.lock python3 -B tools/resource-audit/test_audit.py
nice -n 18 flock build/continuation-1229/cpu.lock python3 -B tools/resource-audit/audit.py --show 47 49 61 62 66 73
nice -n 18 flock build/continuation-1229/cpu.lock python3 -B tools/resource-audit/audit.py --json
```

Static source checks and in-memory mutations only. File rights, exact payloads,
signatures, live releases and planned systems remain unverified. No build
or device run. [Lifecycle checks](../PLATFORM_ISSUES.md#checking-a-platform-with-a-real-game)
remain open for offline boot, overrides, input, audio, Show FPS, cold reuse,
reimport, updates and backup.
