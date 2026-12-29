# Siemens PMB887x offline configuration, 2026-12-30

**Local Linux source check on main for shelf 61.** The [earlier input and
interface checks](2026-12-29-pmb-portable.md) and the private CX70 device
result cover separate runs. This pass stops before QEMU compilation.

## Input changes

The starting point was the maintainer's 6,949 selected inputs and prepared tree
under `build/continuation-1229/pmblab`. Neither was changed. The new ignored
cache for a read-only `/inputs` mount is
`build/continuation-pmb-config/inputs`. It contains **6,954 selected files**
and the four original tree indexes. [sources.py](../../engines/pmb887x/portable/sources.py)
checks the canonical manifest SHA-256 and the size and Git blob ID of every
selected file during preparation. The revisions, board files, key map and
TOML parser are unchanged. The QEMU selection now has 6,914 entries and TSV
SHA-256 `a85356e1b3a32c73a592932cbd0db273af1f2a23bd6e8fd46d8b034f7bb5d3d0`.

The original cache also had eight paths outside that selection. The initial
local copy inherited them. Preparation ignored them, and I removed them
from the copy only. The final cache matches the four selections exactly.
The extra QEMU paths were `.gitmodules`, `hw/arm/pmb887x/gen/brom.c`,
`pc-bios/meson.build` and the two `meson.build` files under
`subprojects/libvduse` and `subprojects/libvhost-user`. The other three
were `b/lib/data/pmb8875.cfg`, `b/lib/data/pmb8876.cfg` and
`b/tools/gen_dsp_rom_qemu.pl`. This comparison used names and file metadata.
It makes no claim about their contents.

Only five additional files came from the [same QEMU revision](https://github.com/Azq2/qemu-pmb887x/tree/96ef1208ad49fea7c25ae4a43c9ac2c9b0745ad9).
These are build metadata covered by the [fork's license](https://raw.githubusercontent.com/Azq2/qemu-pmb887x/96ef1208ad49fea7c25ae4a43c9ac2c9b0745ad9/LICENSE).
No whole fork archive, BIOS, PMB ROM table, firmware or game was requested.

| Added file | Bytes | Git blob ID |
| --- | ---: | --- |
| `python/VERSION` | 10 | `c19f3b832b75320fe892b83155dcec147b3ead03` |
| `rust/Kconfig` | 18 | `f9f5c3909887451f71360a7986d79e57fdb43c91` |
| `rust/hw/Kconfig` | 59 | `36f92ec02874bf4a79c2fd78334c247e831e927b` |
| `rust/hw/char/Kconfig` | 29 | `5fe800c480631df8bd2dca7ad999d69ab4df3c9b` |
| `rust/hw/timer/Kconfig` | 28 | `afd980335037b4c1d9e4201b0c70ac440601b108` |

The separate count assertion in [test_stage.py](../../tools/pmb887x-probe/test_stage.py)
expected 6,949 at handoff. The [integration pass](2026-12-30-pmb-integration.md)
updated it to 6,954 and checked the added metadata.
The small interface selection remains at 62 files.

## Findings

- With the original selection, `scripts/minikconf.py` failed at `Kconfig:8`
  on `rust/Kconfig`. The top-level parser needs all four declarations even
  when Rust is off. The Python package separately reads `python/VERSION`
  (`0.6.1.0a1`) through `python/setup.cfg`. QEMU itself is `11.0.92`.
- A device override alone left 404 settings enabled with the test's Linux,
  ARM, TCG, FDT, pixman and IVSHMEM inputs. With defaults off, PMB alone
  selected 55 and lost CFI flash. In this fork `hw/arm/Kconfig` gives that
  selection to STRONGARM. The phone uses both `TYPE_CFI_FLASH_STORAGE`
  and `TYPE_CFI_FLASH`. Explicitly requesting PMB and CFI retained 56
  settings and all five CFI sources without the other ARM boards.
- The first Ninja dry run included `util/vhost-user-server.c` despite
  `--disable-vhost-user`. Its header includes the absent
  `subprojects/libvhost-user/libvhost-user.h` unconditionally. The Linux
  utility rule now checks `have_vhost_user`. Reconfiguring removed exactly
  that source and its object from the executable's input list. Preparation
  also omits the desktop installation and the optional functional-test
  rule which explicitly passes `--online`.
- The [server recipe](../../engines/pmb887x/portable/build.sh) uses
  [Debian's native pkg-config](https://packages.debian.org/trixie/amd64/pkgconf/filelist)
  with ARM64 metadata, checks the compiler triple and library directories,
  and disables Python indexes and Git transport. The
  [builder](../../engines/pmb887x/portable/Dockerfile) provisions pip,
  distlib and Meson before the offline run. The
  [configuration check](../../tools/pmb887x-probe/configure.py) verifies
  the effective options and matches Ninja's transitive object list for
  `qemu-system-arm` to the compilation database before the server can build.
  This excludes unrelated test targets that still appear in the global list.
- Two generations initially differed in the order of field assignments in
  all three ARM decoders. The pinned `scripts/decodetree.py` uses a Python
  set in `TopologicalSorter.static_order`. Both entry points now set
  `PYTHONHASHSEED=0`. Repeating the nine generators in both directories
  produced byte-identical files on this host.

## Results

The ignored evidence root is `build/continuation-pmb-config`. The first
configuration was revised in `out1`, then repeated from scratch in
`host-plan`. Both use the dedicated prepared tree in `clean/qemu`.

| Evidence under that root | Result |
| --- | --- |
| `logs/final-prepare`, `logs/final-check.log` | 6,914 QEMU, 31 board and notice, 6 key map and 3 TOML files. Rechecked every size, blob ID and path after removing the eight extras. |
| `logs/base-defconfig.err`, `logs/new-*.mak`, `host-plan/arm-softmmu-config-devices.mak` | Reproduced the original parser error and the 404 and 55 setting cases. The final device list contains 56 settings. |
| `logs/host-plan.log`, `host-plan/pmb-targets.txt` | Meson configured 541 build targets. Ninja listed 3,653 global target entries, including outputs of multi-file rules. |
| `host-plan/pmb-dry-run.txt`, `host-plan/pmb-objects.tsv` | Before generation, 1,515 planned steps for `qemu-system-arm`. The 1,178 planned objects map to 841 source-tree files and 337 generated files. The source-tree set includes all 69 PMB C files outside tests and all five CFI files. |
| `host-plan/pmb-inputs.txt`, `host-plan/pmb-commands.txt`, `logs/finish.log` | Ninja listed 3,010 inputs and 1,515 commands. No HTTP URL, curl, wget, Git, pip or `--online` token was found in the commands. The link rule includes `-Wl,-z,max-page-size=65536`. The audit after generation left 1,506 steps and the same object map. |
| `logs/seeded-out1.log`, `logs/seeded-host-plan.log` | Checked content in the config poison header, VNC option, QAPI key enum, root trace header, left key mapping, ARM GDB XML and A32, T16 and T32 decoders. No object files or executable. Meson's install tree contains a dangling symlink to the unbuilt executable. |
| `logs/contract-final.log`, `logs/final-check.log` | 41 static assets matched. The existing stage test function rejected 25 generated invalid cases. Rejected four bad input cases, an incorrect Meson wheel, 15 altered source sets and seven changed configuration reports. Shell and Python syntax passed. The compiler and package guard alone accepted synthetic ARM64 answers and rejected two wrong triples and three wrong library directories. |

Both object maps have SHA-256
`1f7d26c26bc2af8f01ff616a80188409c1c42a94c97b07d207ec0dd9217995fc`.
The local `inclusions.py` comparison used the compilation database,
Ninja inputs and the original tree index. It visited 1,734 files with
8,097 literal quoted includes. After the vhost change, no searched path
matched an omitted QEMU blob. Seven names remained unresolved in this
scan, including external GLib, pixman and system headers, conditional
`gio/gio.h` and `qemu.h`, and target-specific `cpu.h` and `cpu-param.h`.
See `logs/includes` and `logs/includes-updated`. The scan does not expand
macros, evaluate conditions or replace preprocessing.

## Host method and limits

The [host probe](../../tools/pmb887x-probe/configure_host.py) runs the fork's
`configure`, Kconfig, Meson and Ninja with the same feature options as the
server. It uses `--disable-download`, Meson's `nodownload` mode, local
keycodemapdb and tomlc17, no container search and no Python package index.
The host probe is separate from the server entry point. Do not build from
the host output or copy it into a stage.

- The workstation ran Python 3.12.3, native GCC and G++ 13.3, Ninja 1.11.1
  from `build/wave-review`, pkgconf 1.8.1 from verified local Ubuntu packages
  extracted under `host/usr`, and the existing `build/pocket-review` zlib.
  The [pure Python Meson 1.11.1 wheel](https://pypi.org/project/meson/1.11.1/#files)
  is an isolated host tool. Its SHA-256
  `9b3a023657e393dbc5335b95c561337d49b7a458f5541e47ec44f2cc566e0d80`
  matches the PyPI record and its Git blob ID
  `8dc3c9f2f6db1215bd9d64eaec84dce03fd79f1a` matches the fork's tree.
  It is outside the 6,954 inputs. The server uses
  [Debian Meson](https://packages.debian.org/trixie/meson) instead.
- `probe-only/` supplies a Python bootstrap in place of `mkvenv`, GLib and
  pixman package metadata, a GLib size definition and a minimal libfdt
  header with an empty archive. The first probe listed local x86-64 GLib
  and pixman libraries in its metadata. The final probe uses header flags
  alone for those packages. Only these two library paths and the path to
  the empty libfdt archive differed in the two Ninja input lists.
  The declared host is AArch64. Only native
  x86-64 compiler detection and small capability tests ran. These stand-ins
  cannot establish target ABI, real header availability or linkability.
- No server or container run, Debian image or snapshot validation, actual
  Python package installation, cross compilation, QEMU build, package,
  firmware boot, Android or device test, or release verification took place.

## Offline replay on this workstation

From the repository root, use the filtered cache and fresh output names.
The shared `cold_job` lock permits starts below 68 °C at nice level 18.
These commands use a single CPU. The host probe checks the wheel before
extraction. Only nine generation rules can run after their Ninja dry run.

```bash
source build/continuation-1229/environment
base="$PWD/build/continuation-pmb-config"
probe="$PWD/tools/pmb887x-probe"
p="$PWD/engines/pmb887x/portable"
export TMPDIR="$base/tmp" PYTHONDONTWRITEBYTECODE=1 PYTHONNOUSERSITE=1
export PATH="$base/host/usr/bin:$PWD/build/wave-review/pkg/usr/bin:/usr/bin:/bin"
export LD_LIBRARY_PATH="$base/host/usr/lib/x86_64-linux-gnu"
export PKG_CONFIG_PATH="$LIBRARY_PATH/pkgconfig" LC_ALL=C
cold_job taskset -c 2 python3 -B "$p/sources.py" prepare "$base/inputs" "$base/clean-replay"
cold_job timeout 210s taskset -c 2 env TZ=UTC SOURCE_DATE_EPOCH=1797552000 \
    python3 -B "$probe/configure_host.py" "$base/clean-replay/qemu" "$base/replay" \
    "$base/host/meson-1.11.1-py3-none-any.whl" --generate
cold_job cmp "$base/replay/pmb-objects.tsv" "$base/host-plan/pmb-objects.tsv"
sh -n "$p/build.sh"
```

To audit a configured directory again, run the following from the same
shell. This refreshes its reports. Its dry run will omit completed steps.

```bash
cold_job taskset -c 2 bash -c 'cd "$1" && python3 -B "$2/configure.py" --check-only "$3"' \
    _ "$base/replay" "$probe" "$base/clean-replay/qemu"
```

For the local comparisons against the preserved first run, these helpers
and their data are in the ignored evidence root only. `contract.py` calls
the existing synthetic stage test directly on a disposable interface tree.
It does not run the stale count assertion in the command-line entry point.

```bash
export base probe p old="$PWD/build/continuation-1229/pmblab"
cold_job taskset -c 2 python3 -B "$base/contract.py"
cold_job taskset -c 2 python3 -B "$base/inclusions.py"
cold_job taskset -c 2 python3 -B "$base/final-check.py"
```
