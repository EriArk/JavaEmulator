# Nokia Communicator game disks, 30 December 2026

Local Linux host work on `main` for shelf 62. The two engines share a card ID
but use different disk formats. The [previous setup check](2026-12-30-geos-setup.md)
covered existing disks for the selected engine. With only a private `phone.img`,
Play could request a system ZIP or silently create a fresh `portable.img`
from an installed target. The old progress stayed on disk.

## Recovery

Keep a private backup of the entire `nokiageos` folder before changing builds
or restoring files. Check `nokiageos/data/<card-id>/` in the selected library.

| Files for this card | Portable Play and recovery |
| --- | --- |
| Only `phone.img` | Play stops before setup or disk creation. Use the original private build with a valid `phone.img` to resume. To start fresh, import the game and your own target in a separate library. |
| A valid `portable.img`, with or without `phone.img` | Play reuses `portable.img` even without the target ZIP. The original private build still selects `phone.img` when present. |
| Damaged or linked `portable.img` | Keep both histories. Restore a known good portable backup in a clean library. Restoring over the current library can leave an existing damaged file in place. |
| Neither disk | Normal target setup and first launch apply. Other card IDs are independent. |

Do not rename one image to the other. Reinstalling the system cannot recover
game progress. A directory or dangling link at either disk path also counts
as an occupied path. Check the actual file or a trusted backup before recovery.
The portable host only checks for the presence of `phone.img`. It does not
read its contents, convert it or copy the private system.

## Host checks

The [disk selection](../../engines/nokiageos/host/io/github/eriark/abyssme/nokiageos/GeosDisk.java)
feeds the [Play check](../../engines/nokiageos/host/io/github/eriark/abyssme/nokiageos/GeosLibrary.java)
and the [player](../../engines/nokiageos/host/io/github/eriark/abyssme/nokiageos/GeosActivity.java).
The player already displays the disk error before starting a session. The
shared launcher can count a Play attempt before the player reports an error.

The [disk probe](../../tools/nokiageos-probe/GeosProbe.java) generates sparse
32 MiB marker files, application headers and ZIP entries. The setup below
uses the [host stubs](../../tools/nokiageos-probe/host.py), zero boot bytes
and a text loader placeholder. The [Play probe](../../tools/nokiageos-probe/GeosSetupProbe.java)
uses [generated Android substitutes](../../tools/nokiageos-probe/setup.py)
with the real managed card, setup dialog logic and extracted backup restore.
No external files, private system data or game binaries were used.

The portable validation covers the file type, size, tag and boot extent.
It cannot confirm the contents of a guest save. No concurrent file changes,
hard links, archive export, native runner, real GEOS, APK, Android UI, device,
app upgrade or release state were checked. The activity was reviewed in source.
No changes to engine selection or public defaults.

## Verification status

The disk probe compiled with `--release 11` and the scoped `git diff --check`
passed. After thermal delays, `GeosProbe disks` exited 0 with assertions on.
It blocked a same-card private marker before and after target installation
and a dangling `phone.img` link. No portable disk appeared in those cases.
After the probe set the marker aside, it created a separate portable disk.
With both files present it reopened that disk and verified the private
marker and length. A second card received its own external DOS configuration.

The run stopped there. Private selection, Play, extracted backup, cold
reopen and malformed or linked `portable.img` cases remain unverified in
this pass. The setup probe changes have not been compiled.

To continue from this run, use the environment and
`geos_run` function below with
`work="$PWD/build/continuation-geos-saves.zCL9YBS5"`. Create
`"$work/setup/portable"` with `mkdir -p` and start at
`geos_run "$work/disks" true classes GeosProbe private`.
Use a fresh work directory for a full repeat.

## Reproduce

Use a fresh ignored directory from the repository root with OpenJDK 17.0.21.1.
The workstation wrappers share the CPU lock at nice 18 and pause at 77 °C.
`job` starts below 68 °C with a 21 second active budget. `gentle.py` starts
below 73.5 °C with a four second active budget. Each JVM uses one processor.

```bash
d=build/continuation-1229
source "$d/environment"
set -eu
umask 077
work=$(mktemp -d "$PWD/build/continuation-geos-saves.XXXXXXXX")
mkdir -p "$work/tmp" "$work/disks" "$work/setup/portable"
export TMPDIR="$work/tmp"
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=1 -Xmx160m -XX:+UseSerialGC -XX:-UsePerfData -XX:TieredStopAtLevel=1 -Djava.io.tmpdir=$TMPDIR"
probe=tools/nokiageos-probe
g=engines/nokiageos/host/io/github/eriark/abyssme/nokiageos
catalog=app/src/main/java/ru/playsoftware/j2meloader/catalog
python3 -B "$d/gentle.py" python3 -B - "$work/disks" "$probe" <<'PY'
from pathlib import Path
import sys
sys.path.insert(0, sys.argv[2])
from host import STUBS
work = Path(sys.argv[1])
for name, body in STUBS.items():
    path = work / 'stubs' / (name.replace('.', '/') + '.java')
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text('package ' + name.rsplit('.', 1)[0] + ';\n' + body + '\n')
(work / 'assets/nokiageos').mkdir(parents=True, exist_ok=True)
(work / 'assets/nokiageos/boot16.bin').write_bytes(bytes(108))
(work / 'diagnostic.exe').write_text('Generated loader placeholder')
PY
shopt -s globstar
"$d/job" javac --release 11 -proc:none -d "$work/disks/classes" "$work/disks"/stubs/**/*.java "$catalog"/{GeosPackage,SourceIdentity}.java "$g"/Geos{Library,Disk,Portable,Fat16,Session}.java "$probe/GeosProbe.java"

geos_run() {
    python3 -B "$d/gentle.py" bash -ec 'cd "$1" && exec java -ea -Xmx80m "-Dgeos.private=$2" -cp "$3" "io.github.eriark.abyssme.nokiageos.$4" "${@:5}"' probe "$@"
}
geos_run "$work/disks" false classes GeosProbe disks
geos_run "$work/disks" true classes GeosProbe private
"$d/job" python3 -B "$probe/setup.py" "$work/setup"
geos_run "$work/setup/portable" false ../classes GeosSetupProbe
geos_run "$work/setup/portable" false ../classes GeosSetupProbe reopen
```
