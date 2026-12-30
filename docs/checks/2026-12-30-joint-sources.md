# Joint ARM64 source supplement, 30 December 2026

Local Linux work for [#161](https://github.com/EriArk/JavaEmulator/issues/161).
The [offline tool](../../tools/portable-distribution/joint_sources.py) stages a
companion to the [joint selection](2026-12-30-joint-preview.md). It leaves the
public 59, runners, build kits and original archives unchanged.

## Input evidence

| Local source ZIP under `build/continuation-1229/` | Files | Recorded SHA-256 |
| --- | ---: | --- |
| `platform/verified/platform-sources.zip` | 1,767 | `fb5bcad91a9b56f749a8d4928dfadd37a11ce2da15458539e59a06096b95c546` |
| `verified-inputs-18-fonts/portable-sources.zip` | 1,636 | `580755369a8b54ad0a7ed74803484f2f222740852c2cdd745810a14864565fc5` |

I checked the first value against `platform/verified/SHA256SUMS` and the
second against the `Sources` line in `logs/verify-kit-fonts` in that local
workspace. The latter records 18 selectors and distinguishes the three guest
inputs in the builder kit. See also the [font review](2026-12-30-wince-fonts.md).
I inspected both central directories and the historical Beta 2 README.
The tool's directory checks passed on both real ZIPs. All paths were
distinct under case folding. The platform ZIP contains 1,672
board and editor files and 95 supplement files. All 1,636 portable paths
start with `portable/`. No large input or embedded archive was hashed here.

The sole exclusion is
`supplements/AbyssME-0.9.0-beta.2-platform-sources/exen-vm.tar.gz`.
Its directory entry reports 320,279 bytes. The expected SHA-256
`3b74ebe5b69a88b5ade480ddc7936fb4def9511032ea30d332a663b5de318e26`
comes from the [historical source helper](../../engines/exen/prepare_sources.py).
The sibling `README.txt` describes Handyplay. The tool preserves that text
and retained notices byte for byte. It adds `JOINT-SOURCES.txt` explaining
where to find the [independent GPL-3.0-only player](../../engines/exen/portable/notice.txt)
in the separate AbyssME Git sources. The recorded revision is supplied by
the maintainer. The tool checks its format without exporting or validating Git.

The directory comparison found **3,403 distinct planned names**. There are
1,766 retained platform files, 1,636 portable files and one correction.
Neither `platform-inputs.zip` nor `portable-kit.zip` participates.
Existing source trees contain assets,
including five GNEX WebAssembly files and three Thumby font binaries. These
stay at their original paths. Nested archives are preserved as opaque files.
This check makes no claim that all upstream files are text or buildable.

## Host results and reproduction

All seven synthetic tests passed under `gentle.py`. They used generated
bytes, temporary test pins, a stand-in for the board source inventory and
one generated GP32 selection through the real portable verifier. Two fresh
exports matched byte for byte. Readback kept the historical README, notices
and opaque archive unchanged. The tests rejected changed pins, missing or
duplicate ExEn inputs, unsafe paths, links, file and directory conflicts,
builder inputs, renamed or altered output members, extra names and a changed
revision. Failed readback left no output and existing results survived.
The first run correctly rejected a file used as a directory. The test
initially missed that error due to case in the diagnostic. The corrected
assertion and an explicit duplicate-member case passed on rerun.
The command-line `stage` check with an unused `portable-kit.zip` path
exited with status 2 before opening any input.

From the repository root, run the [generated cases](../../tools/portable-distribution/test_joint_sources.py)
under the local short-job guard.

```sh
mkdir -p build/continuation-joint-sources
d=build/continuation-1229
source "$d/environment"
python3 -B "$d/gentle.py" env TMPDIR="$PWD/build/continuation-joint-sources" \
    python3 -B tools/portable-distribution/test_joint_sources.py -v
```

To repeat only the real directory checks without hashing either ZIP or
decompressing members, use the same environment.

```sh
python3 -B "$d/gentle.py" python3 -B - <<'PY'
from pathlib import Path
import sys
from zipfile import ZipFile
sys.path.insert(0, 'tools/portable-distribution')
import joint_sources as joint
paths = {joint.CORRECTION}
for folder, pin in [('platform/verified', joint.PLATFORM),
                    ('verified-inputs-18-fonts', joint.PORTABLE)]:
    path = Path('build/continuation-1229') / folder / pin[0]
    with ZipFile(path) as archive:
        joint.check_layout(path, archive, pin)
        kept = set(archive.namelist()) - {joint.OLD_VM}
        assert not paths.intersection(kept)
        paths.update(kept)
        print(path.name, len(archive.infolist()), len(kept))
assert joint.OLD_VM not in paths and len(paths) == 3403
PY
```

## Full local export

On the same workstation I then ran `stage` on both real inputs for
`aa98d655d5436313174ea99a9f13519ed685be00`. It verified both ZIP pins,
their source inventories and all 3,403 output entries on readback. The
old ExEn archive was absent. The separate `verify` command was exercised
by the fixtures only.

The result was 501,790,894 bytes with SHA-256
`42ac7b712bbe993420b76a672da4efa01f6611f48f913ac31c6369d91587db52`.
The ignored local files are in
`build/continuation-1229/joint-source-hAbgFu/` alongside `stage.log` and
`revision`. This file names the exact application source revision tested.
For any new source revision use its full Git ID and a fresh output path.

```sh
d=build/continuation-1229
source "$d/environment"
tool=tools/portable-distribution/joint_sources.py
platform="$d/platform/verified/platform-sources.zip"
portable="$d/verified-inputs-18-fonts/portable-sources.zip"
output=build/continuation-joint-sources/joint-sources.zip
python3 -B "$d/archives.py" python3 -B "$tool" stage --revision "${revision:?}" "$platform" "$portable" "$output"
python3 -B "$d/archives.py" python3 -B "$tool" verify --revision "${revision:?}" "$platform" "$portable" "$output"
```

Both modes require the pinned inputs and use the existing
[board checks](../../engines/boards/kit.py) and
[portable verifier](../../tools/portable_cores.py). Staging uses the
[platform ZIP writer](../../tools/remote-build/prepare_platform.py), checks
the sorted member list, sizes and SHA-256 values on readback and installs
the file only at an unused path. Verification reconstructs the expected
inventory from the two inputs. Both modes print counts and the ZIP SHA-256.

## Separate Symbian source check

The cached RC 11 `symbian.zip` (194,844,270 bytes) matched the
[published digest](../releases/v1.0.0-rc.11/SHA256SUMS) and the
[builder](../../tools/remote-build/run.sh) at
`37fc5b31f03739cb0b82764b69387e6bc52d150e74114f110c3062cd9a9731b8`.
All 49 unique component ZIPs matched their SHA-256 values. The only other
file was `sources.json`, matching the [checked-in lock](../../engines/symbian/source-lock.json).
On a fresh Linux destination I ran the [restorer](../../tools/restore-symbian-sources.py)
with that lock. The resulting revision was
`11f5b6cd141c0884a130ee45743f1f5e17bb1783`. The two unused sound bank
placeholders were empty. The [joint patch check](../../tools/remote-build/joint.py)
compared all 19 RC 11 patch DLLs against the restored tree and the two
checked-in scdv files. They all matched. No system ROM was involved.

The ignored local logs are under `build/continuation-1229/locked-symbian-2JHanb/`,
in `verify.log` and `tree-tdV8lu/restore.log`. The local commands are
`replay/symbian-check.sh` and `replay/symbian-restore.sh` under
`build/continuation-1229/`. No compilation or separate in-place preparation
was needed for this source check. Keep this bundle separate from the joint ZIP.

No complete corresponding source assessment, redistribution approval,
publication, Android build or device test is claimed here.
