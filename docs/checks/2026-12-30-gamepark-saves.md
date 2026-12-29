# GamePark in-game save transfer, 30 December 2026

Local Linux source and generated fixtures only. The previous
[standalone check](2026-12-29-gamepark-portable.md) refused every virtual SD.
This change concerns GP2X F100, GP2X Wiz and Caanoo. It does not select an
engine, publish a build or change the private guest.

## What transfers

[The guest](../../engines/gp2x/guest/init) runs in the launcher's directory
under the merged game tree. [The new player](../../engines/gp2x/host/io/github/eriark/abyssme/gp2x/Gp2xPortable.java)
imports the active card's regular files under `/upper/<launcher directory>/`
at their relative names. For example, `/upper/Demo/profile/ä.sav` becomes
`profile/ä.sav` when launching `Demo/start.gpe`. No guest name is extracted
to the host. The app uses Java file reads without a mount or external program.

- [The card reader](../../engines/gp2x/host/io/github/eriark/abyssme/gp2x/Gp2xLegacyCard.java)
  targets the [guest build recipe](../../engines/gp2x/build-guest.sh).
  It accepts a 32 MiB [QCOW2 v3](https://www.qemu.org/docs/master/interop/qcow2.html)
  disk with 64 KiB clusters, 16-bit refcounts, one refcount block and at most
  one internal `user` snapshot. The container limit is 1 GiB. It checks both
  mappings and refcounts, ignores saved VM memory and rejects backing files,
  compression, external data, encryption and dirty or corrupt containers.
- [The ext4 reader](../../engines/gp2x/host/io/github/eriark/abyssme/gp2x/Gp2xLegacyExt4.java)
  requires ext4 feature masks `0x3c`, `0x2c2` and `0x46b` for compatible,
  incompatible and read-only compatible features respectively, 1 or 4 KiB blocks, 8,192 inodes of 256
  bytes, 64-byte descriptors, a 4 MiB internal journal and clean metadata.
  It verifies [metadata checksums](https://docs.kernel.org/filesystems/ext4/checksums.html)
  and allocation for the traversed tree. It accepts up to four initialized
  contiguous logical extents per inode, linear directories up to 64 KiB,
  depth 32 and 256 visited inodes including the root and journal.
  This is a limited reader. File payloads have no ext4 metadata checksum.
- Links, special files, sparse files, invalid names, unknown root contents
  including extra HOME saves, changes outside the launch directory and
  unsupported [OverlayFS](https://docs.kernel.org/filesystems/overlayfs.html)
  semantics stop the entire transfer. Only an empty inline
  `trusted.overlay.origin` and a directory's `trusted.overlay.impure=y`
  are allowed as attribute hints. Empty `lost+found`, `work` and `work/work`
  are accepted. A card with no transferable file stops with a checkpoint
  explanation. Only the original build can resume the QEMU machine.
- [The importer](../../engines/gp2x/host/io/github/eriark/abyssme/gp2x/Gp2xLegacySaves.java)
  checks the package SHA-256 against the installed ID and available
  `archiveSha256`. The disk itself has no game ID. Keep the original
  package and per-game data directory together. It checks for program and
  directory conflicts and uses the [host's GSF1 layout](../../engines/gp2x/portable/storage.cpp),
  with the model and CRC32 of the whole prepared GPH1 stream. The limits
  are 64 files, 2 MiB each, 8 MiB total and 1,024 UTF-8 bytes per path.
- `gph.files` and then `gph.legacy` are created exclusively after validation.
  The latter contains the 32-byte SHA-256 of the entire original `sd.qcow2`,
  including any checkpoint. Subsequent starts compare bytes by digest,
  independent of timestamps, and let the native reader validate the current
  standalone files. They never re-import over a portable save. Existing
  standalone files or `slot.gphstate` without an import record alongside a
  card, an incomplete pair, `sd.new`, a missing recorded card or changed
  card bytes block launch. The two new files are individually synced.
  An interruption can leave an incomplete pair requiring backup recovery.
  Keep the original card, both new files and any standalone slot together
  when backing up a migrated game.

## Reproduction

Use a Linux JDK, Python 3, e2fsprogs and QEMU disk utilities. The run used
OpenJDK 17 targeting Java 8, e2fsprogs 1.47.0 and qemu-img 8.2.2. Work was
split into single jobs at nice 18 under the common CPU lock, each starting
below 68,000 millidegrees. Run each step when the lock and temperature
permit. The helper assumes the workstation's existing lock, thermal sensor
and a JDK at `JAVA_HOME`. It returns 75 on a busy or hot machine. Use a new root.

```bash
mkdir -p build/continuation-sd
work=$(mktemp -d build/continuation-sd/replay-XXXXXXXX)
host=engines/gp2x/host/io/github/eriark/abyssme/gp2x
probe=tools/gp2x-save-probe
prefix=io.github.eriark.abyssme.gp2x
export PATH="$JAVA_HOME/bin:/usr/sbin:$PATH"
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=1 -Xmx160m -XX:-UsePerfData -XX:TieredStopAtLevel=1 -Djava.io.tmpdir=$PWD/$work"
save_probe_step() (
    exec 8<build/continuation-1229/cpu.lock
    flock -n 8 || exit 75
    read -r temperature </sys/class/thermal/thermal_zone0/temp
    (( temperature < 68000 )) || exit 75
    exec nice -n 18 "$@"
)
save_probe_step javac --release 8 -encoding UTF-8 -Xlint:all -d "$work/classes" \
    "$host"/Gp2x{Core,Player,Program,Portable,Legacy*}.java "$probe"/*.java
save_probe_step python3 -B "$probe/fixtures.py" "$work/cases" valid
save_probe_step python3 -B "$probe/fixtures.py" "$work/cases" overlay
save_probe_step python3 -B "$probe/fixtures.py" "$work/cases" limits
save_probe_step python3 -B "$probe/fixtures.py" "$work/cases" journal
test_save=(java -cp "$work/classes" "$prefix.SaveProbe" "$work/cases")
save_probe_step "${test_save[@]}" valid
save_probe_step "${test_save[@]}" invalid
save_probe_step "${test_save[@]}" conflicts
```

[Fixtures](../../tools/gp2x-save-probe/fixtures.py) use only generated data
and the repository's [ARM diagnostic](../../tools/gp2x-probe/diagnostic.py).
The valid QCOW2 images passed `qemu-img check`. A disk snapshot keeps
`old!` and the active marker contains `cccc`. A synthetic 64 KiB shared
VM-state cluster exercises snapshot addressing. It cannot boot or resume.
[SaveProbe](../../tools/gp2x-save-probe/SaveProbe.java) verified the active
marker, an empty flag, an 8,448-byte nested file, file CRC and pack identity.
All models, raw GPE, ZIP, relative launcher, second open and both block
sizes passed. A standalone directory without a card was left alone.
Refusals preserved directory contents for a busy card, pre-existing
portable saves, dangling links, incomplete backups and a same-size change
in the checkpoint area.

### Journal recovery on a separate copy

A stopped guest can leave [journal replay](https://docs.kernel.org/filesystems/ext4/journal.html)
pending. The app refuses that case. For a trusted library backup, keep an
untouched backup and use a separate writable copy containing both
`<machine>/packages/<sha256>/{card.pkg,card.properties}` and
`<machine>/data/<sha256>/sd.qcow2`. Supply the copied data directory as
the first argument and a new private scratch path as the second.
[RecoverSaves](../../tools/gp2x-save-probe/RecoverSaves.java) runs
[`e2fsck -p -E journal_only`](https://man7.org/linux/man-pages/man8/e2fsck.8.html)
and `e2fsck -fn` on the scratch raw image only. It requires both commands
to return zero, then applies the same reader and exclusive writes. The
scratch directory retains the prepared game and raw copy. Keep these
private. The following check uses the generated library.

```bash
saves=("$work"/cases/gp2x/data/*)
save_probe_step java -cp "$work/classes" "$prefix.RecoverSaves" "${saves[0]}" "$work/recovery"
save_probe_step cmp "${saves[0]}/sd.qcow2" "$work/cases/dirty/sd.qcow2"
save_probe_step "${test_save[@]}" recovered "${saves[0]}"
```

A checksummed transaction written by debugfs contained `new!` while the
file still read `old!`. Direct startup refused it. Offline recovery imported
`new!`, the next open accepted it and the original QCOW2 comparison passed.

### Existing Linux JNI library

Set `jni` to the directory of an already prepared host JNI library from
the [standalone checks](2026-12-29-gamepark-portable.md). The local
`build/continuation-1229/java/libabyssgp2x_portable.so` had SHA-256
`c8b9c7bc8b2887c8323140e98b85b20f957a9b576d0c4855043716a77c119d4d`.
All five local source and notice digests matched the
[manifest](../../engines/gp2x/portable/prepare.py). No native rebuild.

```bash
jni="$PWD/build/continuation-1229/java"
test_jni=(java -cp "$work/classes" -Xcheck:jni "-Djava.library.path=$jni" "$prefix.SaveProbe" "$work/cases")
save_probe_step "${test_jni[@]}" gp2x
save_probe_step "${test_jni[@]}" wiz
save_probe_step "${test_jni[@]}" caanoo
```

All three generated guests displayed green on first launch and reopening,
indicating that the marker existed. The probe read the guest's replacement
bytes `ok` from the overlay after both runs. Each guest saved and loaded a
standalone slot. A load before a standalone state existed explained the QEMU limit.
After a deliberately broken GSF1 CRC the native reader refused startup
and left the save directory unchanged. Card and snapshot bytes matched
throughout. Reopening used a new player in the same JVM.

## Restoring the save set

[HandheldBackup](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/HandheldBackup.java)
now restores a fresh GamePark data directory through a staging directory.
The card, standalone save, manual slot and receipt belong to one history.
The importer fills a partially restored set only when every member already
present also appears byte-for-byte in the backup. An unrelated card or
slot cannot be added to a newer save. Other missing data is still merged.
An incomplete or inconsistent migration receipt fails before publication.
The ordinary merge policy remains unchanged for other platforms.

Five [JUnit tests](../../app/src/test/java/ru/playsoftware/j2meloader/catalog/GameParkBackupTest.java)
passed on JDK 17, targeting Java 11 with the Android API JAR and a stand-in
for archive staging cleanup. They cover clean and matching partial restores,
divergent local progress, both directions between legacy and portable saves,
cancellation, invalid receipts and a GP32 control case. The normal JNI
probe also passed raw ELF and relative launcher import, four rejected
launchers, keys, pause, saves, reopen and the old-card guard on all three
models with the new reader classes included in the build.

The generated journal recovery fixture under `build/continuation-sd/final`
was listed and restored into a fresh directory. The package and three
save files were present, and each save file matched the original bytes.
In another JVM the JNI player opened the restored game, whose generated
code turned the full-screen marker green after reading its save. The
original and restored QCOW2 and receipt still matched after the session.
This tested restore from an extracted tree only.

No player card, real QEMU memory state, commercial program, device,
Android build, update, full backup ZIP round trip, actual controls, audio, Show FPS
or release state was checked. Storage locking, memory pressure and
startup time with a large real checkpoint remain device checks.
