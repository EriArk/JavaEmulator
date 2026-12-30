# Sharp Zaurus machine backup and restore, 30 December 2026

Local Linux checks for [#147](https://github.com/EriArk/JavaEmulator/issues/147)
and [#185](https://github.com/EriArk/JavaEmulator/issues/185) on shared main.
The checkout started at `5934a38c`. The three backup classes started at
`4c90896e`. The parallel launcher change in `662d0bf7` already includes
the public `ZaurusDiskBackup.SIZE` constant with its original value.
This check covers library transfer only.

## What moves together

[HandheldBackup](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/HandheldBackup.java)
keeps every nonempty `zaurus/packages/<64 lowercase hex digits>/machine`
intact, even if a disk, session or unknown file is the only local entry.
It never fills missing files in that directory from another history.
For an existing card with a missing or empty machine, restore prepares the
entire directory beside the card, rechecks the destination and publishes
by atomic rename. A new card moves as a whole. The original unpacked
files remain available for retry. Other missing package files, system
files and ordinary data keep their existing separate copy rules.

[LibraryArchive](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/LibraryArchive.java)
keeps the existing ZIP format and 2 GiB expanded archive limit. A live
`microdrive.img` takes priority over an old `microdrive.extents` in that
machine only. Before the first launch, the compact file can be exported
again. The [disk codec](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/ZaurusDiskBackup.java)
checks ordered, aligned, in-range 64 KiB records and the final marker
without expanding the disk during import. The [import model](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/LibraryImportModel.java)
passes the unpacked directory to [preview](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/LibraryImporter.java).
The verified machine file map stays with that directory. Copying checks
the actual bytes against the saved hashes and accounts for empty folders.

The [runner](../../engines/zaurus/runner.cpp) attaches the per-game
`nand.frondnand` when resuming a `.frond` checkpoint. The shared
`zaurus/system/nand.bin` is a separate input. A saved machine needs
its disk, nonempty checkpoint and writable NAND, plus the 32 lowercase
hex digits of `microdrive.id` or, if absent, `.microdrive.id.pending`.
A disk without a checkpoint can precede the first save. An unlaunched
card can have no machine or an empty one.

The local Frond headers and sources matched the [pinned inventory](../../engines/zaurus/portable/sources.sha256).
In `frond/core/src/uarm`, see `uarm/MachineFolder.h` for session names,
`uarm/NandFile.h` for attachment, `native/MachineSession.h` and
`native/ZaurusMicrodrive.h` for publication and pending identity, and
`uarm/spitz_pcmcia.cpp` for the saved media identity comparison.

## Reproduction and results

From the checkout root on the maintainer Linux workstation run

```bash
bash tools/zaurus-backup-probe/check.sh
```

The [driver](../../tools/zaurus-backup-probe/check.sh) uses the existing
`build/continuation-1229/environment` and `job` wrapper for each CPU step.
The shared lock, nice 18, start below 68,000 millidegrees, pauses at 77,000
and short per-command budget apply. OpenJDK 17.0.21.1 used one CPU and
a 160 MiB heap limit. Compilation used `--release 11` with warnings as errors
except serial warnings. The driver checks local Android compile stubs,
Gson, JUnit 4.13.2 and Hamcrest Core 1.3 against the SHA-256 values used by
the [firmware probe](../../tools/firmware-backup-probe/check.sh).
No download is needed. It also compiles `HandheldBackup` and `SourceIdentity`
alone with a cleanup stub, as required by the other handheld probes.

For the source cross-check on the same host, use the offline checkout
already under `build/continuation-linux/src`.

```bash
d=build/continuation-1229
source "$d/environment"
"$d/job" bash -c '
    set -eo pipefail
    grep -E "/(MachineFolder|MachineSession|NandFile|SessionIo|ZaurusMicrodrive|ZaurusMicrodriveJournal|ZaurusCf|soc_PXA|spitz_pcmcia)\.(h|cpp)$" engines/zaurus/portable/sources.sha256 |
        (cd build/continuation-linux/src && sha256sum -c -)
'
```

The [13 JVM cases](../../app/src/test/java/ru/playsoftware/j2meloader/catalog/ZaurusBackupTest.java)
and [three sparse disk cases](../../tools/zaurus-backup-probe/SparseDiskTest.java)
passed. The run used `build/zaurus-backup-probe/run-C9eatg4L/results`.
The [Linux adapter](../../tools/zaurus-backup-probe/seek.c) calls real
`lseek(SEEK_DATA)` and `fstat`. Catalogue, context, resource and profile
services have stand-ins. All Zaurus inputs were generated markers,
including the package, checkpoint, writable NAND and system file markers.

- The 4,095,737,856-byte sparse disk used 12,288 allocated bytes. Its
  three occupied chunks took 196,644 bytes in the compact file. The
  machine ZIP used 3,674 bytes and the second export used 3,673 bytes.
  ZIP sizes can vary with the archive identifier. Decoding used 196,608
  allocated bytes. Markers at both ends and in the middle survived.
  A hole read zero. A separate trailing hole exercised `ENXIO`.
- Fresh, absent, empty, populated and partially populated destinations,
  retry, re-export, pending identity, nested files and empty directories
  passed. Local data, system files and package bytes survived conflicts.
  Cancellation during encoding kept the provider callback closed. A
  deterministic destination recheck simulated late cancellation and a
  new local save. Neither installed a partial machine.
- Missing backing files, invalid IDs, links, a short raw disk, mixed
  raw and compact ZIP entries, changed preview data, bad hashes and
  malformed extents with recalculated hashes were rejected. Invalid
  extents included duplicate, descending, negative, unaligned and
  out-of-range offsets, truncation, bad magic and trailing data.

All 13 [firmware cases](../../app/src/test/java/ru/playsoftware/j2meloader/catalog/FirmwareBackupTest.java)
and 11 [GamePark and phone cases](../../app/src/test/java/ru/playsoftware/j2meloader/catalog/GameParkBackupTest.java)
passed in a separate JVM without the Linux adapter. See
`build/zaurus-backup-probe/run-C9eatg4L/regression`. No tests were skipped.

The follow-up [launch adapter](../../tools/zaurus-backup-probe/StartSaved.java)
passed the restored compact disk to the real ZaurusDisk preflight and
open calls twice. The JVM asked only for NAND, accepted a generated
length fixture and reused the disk without a runner, HDD1 or any rebuild.
The generated disk took 196,608 allocated bytes after expansion. All 16
transfer cases passed again in `build/continuation-1229/z-restore-8UHl/log`
with the catalog classes and Linux adapter from the first run and freshly
compiled launcher and sparse disk test classes. The disk builder stub
fails if invoked. This exercises file selection before the emulator starts.

## Limits

Keep the original library and use a trusted private ZIP. These unencrypted
archives can include user-provided files. Checksums detect changes but
cannot authenticate the sender. Byte checks for the compact stream and
the preview hash map belong to the ZIP path. Plain folder copies do not
carry that verified map. The tests did not parse Frond session payloads,
verify internal NAND generations or compare an embedded disk ID to the
sidecar. The player still has to validate and open those files.

Only the machine or fresh card is published atomically. Other dependencies
and previously copied files can remain after cancellation. The checks
assume closed players and serialized storage changes. No power loss,
concurrent filesystem swaps, Android provider or filesystem behavior,
real firmware, game, boot, device, upgrade, controls, FPS, APK or live
release state was tested.
