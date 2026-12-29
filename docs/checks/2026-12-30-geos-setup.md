# Nokia Communicator setup on Play, 30 December 2026

Local Linux Java checks for [#185](https://github.com/EriArk/JavaEmulator/issues/185)
and [#103](https://github.com/EriArk/JavaEmulator/issues/103) on the shared
`main` checkout at `5934a38c485648b64d127c0fb5fa4133eda75c85` with local changes.
Shelf 62 uses the existing system ZIP picker and translated SDK target hint.

## Presence and recovery

[GeosLibrary.missingSystemFile](../../engines/nokiageos/host/io/github/eriark/abyssme/nokiageos/GeosLibrary.java)
and [GeosDisk.open](../../engines/nokiageos/host/io/github/eriark/abyssme/nokiageos/GeosDisk.java)
use the selected library's `nokiageos/` directory. Both routes are `required / setup`
for a first disk. An existing disk belonging to this card and engine takes priority.

| Engine | Check first | Required only without that disk |
| --- | --- | --- |
| Original private | `data/<id>/phone.img` | `system/base.img`, exactly 32 MiB as produced by the [template](../../engines/nokiageos/native/boot_template.py) |
| Standalone | `data/<id>/portable.img` | `system/portable.zip`, the [installed snapshot](../../engines/nokiageos/host/io/github/eriark/abyssme/nokiageos/GeosPortable.java) |

The standalone check reads ZIP directory metadata without extracting files.
It expects at most 16,384 entries and nonempty `PHONE/{NET.INI,GEOS.INI,LOADER.EXE}`,
`PHONE/SYSTEM/{GEOS.GEO,FOAM.GEO,KBD/RDKBD.GEO,VIDEO/VGA.GEO}` and a filesystem
driver in `PHONE/SYSTEM/FS/`. The installer generates `GEOS.INI`. Built-in DOS
uses `OS2.GEO` or `MS4.GEO`. External DOS needs `MS4.GEO` and all three of
`KERNEL.SYS`, `COMMAND.COM` and `HIMEMX.EXE` at the snapshot root. The input
ZIP places those files under `DOS/`. The kernel limit is 256 KiB and
`NET.INI` is limited to 1 MiB. The snapshot extraction budget is 32 MiB.
Switching targets can reuse installed drivers. Supply external DOS files
again when needed. See the [target layout](../../engines/nokiageos/README.md).

Play offers the picker for a missing base, a private image of the wrong
size or a standalone snapshot that fails the directory check. Import the
SDK target ZIP, including the DOS drivers. The private importer uses
`MS4.GEO`. Neither route asks for a raw game disk. An existing damaged
save, a directory in place of a file or a symbolic link needs separate
repair. The host reports the conflict at open and keeps the files.
The private disk check verifies size. Standalone also checks the disk tag
and boot extent. Neither verifies guest contents.
The [session](../../engines/nokiageos/host/io/github/eriark/abyssme/nokiageos/GeosSession.java)
replaces its relative-path configuration without writing through a link.

## Host coverage

The [Java probe](../../tools/nokiageos-probe/GeosSetupProbe.java) uses the real
[registry](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/ExternalLibrary.java),
[managed cards](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/ManagedGameLibrary.java)
and [SetupDialog](../../app/src/main/java/ru/playsoftware/j2meloader/applist/SetupDialog.java).
The [harness](../../tools/nokiageos-probe/setup.py) reuses the
[resource probe stubs](../../tools/resource-probe/check.py) and substitutes Android classes,
fragment lifecycle, menu, picker, storage selection and activity start.
It generates application headers, ZIP entries, blank boot bytes and a blank
32 MiB private template. A Java file map stands in for mcopy. Standalone uses
the real Java FAT16 writer. No downloaded data or guest binaries were used.

Both selections passed the Play and cold reopen probes. They exercised a
failed pick with no history increment, a corrected
pick with one launch of the matching card, settings access, trial gating,
driver reuse, rejected replacements, reimport and independent game disks.
[HandheldBackup.restore](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/HandheldBackup.java)
copied extracted files to a clean root. A second restore retained newer
local disk and system files, checked by length and CRC32. A fresh JVM reopened
the restored card without its base. Damaged, directory and linked disk paths
were rejected. The existing [disk probe](../../tools/nokiageos-probe/GeosProbe.java)
also passed `disks` and `private` with generated loader and boot placeholders.
It created both standalone configurations and selected a separate 32 MiB
private marker disk. Logs and generated data are under ignored
`build/continuation-geos-setup/{logs,final}`.

The checks exclude concurrent writers, hard links, full archive export or
extraction, native tools, real GEOS, Android UI, APKs, devices, controls,
audio, Show FPS, updates and release state. The Android activity call site
was reviewed in source. The JDK run substitutes the activity class.

## Reproduce

From the repository root with the workstation's OpenJDK 17.0.21.1 and a fresh
ignored directory, run each leaf separately. The wrapper shares `cpu.lock`,
runs at nice 18, starts below 68,000 and pauses at 77,000 millidegrees on
`thermal_zone0`, with a 21-second active budget per leaf. Each JVM uses
one CPU. The compiler heap limit is 160 MiB. The setup probe uses 112 MiB
and its sequential private copy helper uses 24 MiB.

```bash
set -eu
source build/continuation-1229/environment
umask 077
probe=tools/nokiageos-probe
work="$PWD/build/continuation-geos-setup/repeat"
mkdir -p "$work/tmp" "$work/portable" "$work/private" "$work/legacy"
export TMPDIR="$work/tmp"
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=1 -Xmx160m -XX:+UseSerialGC -XX:-UsePerfData -XX:TieredStopAtLevel=1 -Djava.io.tmpdir=$TMPDIR"
"$d/job" python3 -B "$probe/setup.py" "$work"
geos_probe() {
    "$d/job" bash -ec 'cd "$1" && exec "$JAVA_HOME/bin/java" -Xmx112m -ea "-Dgeos.private=$2" -cp ../classes io.github.eriark.abyssme.nokiageos.GeosSetupProbe "${@:3}"' probe "$work/$1" "$2" "${@:3}"
}
geos_probe portable false
geos_probe portable false reopen
geos_probe private true
geos_probe private true reopen
geos_probe legacy false fixtures
"$d/job" python3 -B "$probe/host.py" compile "$work/legacy"
"$d/job" python3 -B "$probe/host.py" disks "$work/legacy"
"$d/job" python3 -B "$probe/host.py" private "$work/legacy"
```
