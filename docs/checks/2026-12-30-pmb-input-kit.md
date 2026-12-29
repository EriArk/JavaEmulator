# Siemens PMB887x offline source kit, 2026-12-30

**Local Linux host check on main.** The [transport](../../tools/pmb887x-probe/kit.py)
prepares the read-only `/inputs` directory for the separate server recipe.
The ZIP and restored inputs stay in the ignored workstation directory
`/home/eriark/Projects/AbyssME/build/continuation-pmb-kit`.

| Local result | Value |
| --- | --- |
| Archive | `pmb-sources.zip`, 94,413,387 bytes |
| SHA-256 | `29d6ce0798a1ca018a49c228fc15938769479d548054e380858a198a3c2c00aa` |
| Restored cache | `inputs/`, 6,954 selected files and four reduced indexes |

## Provenance and contents

The [configuration check](2026-12-30-pmb-config.md) identifies the read-only
cache at `build/continuation-pmb-config/inputs`. Its four full Git trees were
filtered with the current [source selection and locks](../../engines/pmb887x/portable/sources.py).
The [earlier review](2026-12-29-pmb-portable.md) covers the upstreams and
exclusions. This pass used no network, Git fetch or whole-repository archive.
The two pinned pure Python build wheels are part of the QEMU selection.
No separate Meson wheel, generated build tree, private engine, firmware,
handset image, boot or DSP dump, game or signing material was added.

| Upstream | Revision | Original tree rows | Selected rows | Selected bytes |
| --- | --- | ---: | ---: | ---: |
| Azq2/qemu-pmb887x | `96ef1208ad49fea7c25ae4a43c9ac2c9b0745ad9` | 12,329 | 6,914 | 92,382,638 |
| Azq2/pmb887x-dev | `e0a593722cf0a4e7a6e138fba308e26de0742f2a` | 1,305 | 31 | 43,372 |
| qemu/keycodemapdb | `f5772a62ec52591ff6870b7e8ef32482371f22c6` | 24 | 6 | 98,892 |
| cktan/tomlc17 | `aa4ca1bc5fe6382ac631a8d1428077a9a084a64d` | 399 | 3 | 102,903 |

The four JSON files contain only the pinned revision, a false truncation flag
and selected blob rows with path, mode, size and Git ID. They describe the
complete locked selections. Upstream URLs, unrelated tree entries and other
metadata are omitted. The restored indexes passed `sources.py inventory`.
The transport checks each revision, the SHA-256 of each canonical TSV and
the length and Git blob ID of each file. Supply the 64 lowercase hexadecimal
digits of the ZIP digest separately from a trusted handoff.

An independent read with Python's `zipfile` matched the exact member list,
the four restored indexes and all 92,627,805 selected source bytes. Each
restored file also passed `sources.read_source` and matched the original
cache byte for byte. The reduced indexes occupy 887,654 bytes in total.
A second export from the restored cache was byte-identical to the first.
A second restore matched all 6,958 files including the indexes. Both
temporary copies were removed after comparison.

All 11 [generated-data tests](../../tools/pmb887x-probe/test_kit.py) passed.
They covered stale digests, changed revisions and manifest locks, missing
or extra files and directories, links, a FIFO, malformed or expanded
indexes, unsafe and duplicate names, wrong blob IDs, invalid ZIP records
and oversized entries. Modified ZIPs were checked with fresh digests.
An existing file or directory survived even when created during validation.

## Format and limits

The ZIP stores 6,958 regular files in fixed order with a 1980-01-01 timestamp
and mode 0644. The source modes remain in the indexes for later preparation.
The reader checks each local header and CRC, then the exact central directory
and end record. It takes destination paths from the locked selections.
It accepts no compression, ZIP64, extra records, comments or trailing bytes.
Limits are 96 MiB per ZIP, 8 MiB per original index, 2 MiB per reduced index
and 4 MiB per blob. Each blob must match its exact locked length.

Use real, existing parent directories on Linux and paths without links or
`..` components. Both the export filename and the restore directory must be
absent, even for an empty destination. Keep the ZIP outside the source cache.
Export rechecks its temporary archive before linking it at the requested path.
Restore checks the digest before reading members and validates the entire
archive before reserving the destination name.

## Offline replay

Run from the repository root with Python 3.11 or newer. This workstation used
Python 3.12.3. The shared helper runs one low-priority job at nice 18 under
the CPU lock, waits for a start below 68 °C and pauses for cooling.

```bash
set -e
source build/continuation-1229/environment
base="$PWD/build/continuation-pmb-kit"
cache=build/continuation-pmb-config/inputs
tool=tools/pmb887x-probe/kit.py
pin=29d6ce0798a1ca018a49c228fc15938769479d548054e380858a198a3c2c00aa
mkdir -p "$base"
run=$(mktemp -d "$base/replay.XXXXXXXX")
export TMPDIR="$run"
zip="$run/pmb-sources.zip"
"$d/job" python3 -B tools/pmb887x-probe/test_kit.py -v
"$d/job" python3 -B "$tool" export "$cache" "$zip"
"$d/job" python3 -B "$tool" verify "$zip" "$pin"
"$d/job" python3 -B "$tool" restore "$zip" "$pin" "$run/inputs"
"$d/job" python3 -B engines/pmb887x/portable/sources.py inventory "$run/inputs"
```

Compare the two inventories, all three copies of each selected file and a
second export from the reduced indexes in the same shell.

```bash
"$d/job" python3 -B - "$cache" "$run/inputs" "$zip" <<'PY'
import sys
from pathlib import Path
from zipfile import ZipFile
sys.path.insert(0, 'engines/pmb887x/portable')
import sources
old, new, path = map(Path, sys.argv[1:])
plan = sources.inventory(old, False)
assert plan == sources.inventory(new, False)
names = set()
with ZipFile(path) as archive:
    for key, rows in plan.items():
        index = key + 'tree.json'
        names.add(index)
        assert (new / index).read_bytes() == archive.read(index)
        for row in rows:
            name = key + '/' + row[0]
            names.add(name)
            data = sources.read_source(new, key, row, False)
            assert (old / name).read_bytes() == data == archive.read(name)
    assert sorted(archive.namelist()) == sorted(names)
PY
"$d/job" python3 -B - "$run/inputs" "$zip" "$pin" <<'PY'
import filecmp, sys
from pathlib import Path
from tempfile import TemporaryDirectory
sys.path.insert(0, 'tools/pmb887x-probe')
import kit
cache, path = map(Path, sys.argv[1:3])
with TemporaryDirectory(dir=path.parent) as tmp:
    other = Path(tmp) / 'again.zip'
    assert kit.export(cache, other) == sys.argv[3]
    assert filecmp.cmp(path, other, shallow=False)
PY
```

This check ends at the input cache. No QEMU preparation, configuration,
compilation, server run, Android build, device, game or release check took
place. The upstream service and live release state were not rechecked.
