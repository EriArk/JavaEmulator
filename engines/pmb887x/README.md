# Siemens / BenQ-Siemens firmware

The private ARM64 variant runs the PMB887x QEMU fork in a child process. A Unix-domain display socket carries LCD rectangles, handset key events and PCM. The Android activity uses the shared handheld picture settings, touch layouts, controller mapping and FPS counter. The platform opens a phone image. Games installed in its firmware are available from the handset's own Games menu.

Import a V_Klay-format Siemens or BenQ-Siemens fullflash as a BIN, or a ZIP with one fullflash and any matching files named `<image>.cfi-otp0`, `<image>.cfi-otp1` and `<image>.cfi-efa`. The importer reads the handset model from the flash. A session copies the original into the phone's private writable game data on first launch. Further launches reuse that copy. Supply matching OTP regions for a phone which needs its original identity. The default private build permits the upstream reference profile for images already prepared for that virtual phone. Firmware recalculation and LG image detection are outside the current host.

## Portable debug candidate

Shelf 61 has an opt-in source recipe for `-Ppmb887xProbe=true -PpmbCore=portable`.
It runs the same QEMU fork as a separate Linux ARM64 process. The emulator reads
three authorized raw ROM inputs from the installed phone at launch. It has no
embedded PMB boot image, DSP program, DSP data, serial diagnostic guest code
or launcher reference profile. The portable recipe uses no phone dump at build
time. The [host evidence](../../docs/checks/2026-12-29-pmb-portable.md) covers
the file reader and process interface.

The [RC 13 incremental QEMU relink](../../docs/checks/2026-12-31-rc13-candidates.md#siemens-process-for-the-tester)
produced 11 ARM64 binaries and 52 assets. [Signed RC 16 Tester](../../docs/checks/2027-01-02-rc16-candidates.md#packages-and-sources)
packaged all 63 files for Siemens (shelf 61), its 90th platform. Public retained 89.
The [launcher rebuild](../../docs/checks/2026-12-31-rc13-candidates.md#signed-arm64-artifacts)
matched byte for byte. An independent clean build of the full emulator remains open.

On Retroid, [RC 13 Tester reached the file picker](../../docs/checks/2026-12-31-rc13-candidates.md#retroid-pocket-classic).
The [November CX70 boot](../../docs/checks/2026-11-30-siemens.md) used the older
private engine. A portable firmware boot remains unverified. In Tester on
Retroid, reimport an authorized CX70 fullflash with the three companions below,
cold-start the phone and check [gameplay and Show FPS](../../docs/PLATFORM_ISSUES.md#checking-a-platform-with-a-real-game).

Put the files in the same ZIP directory. Keep the complete fullflash filename
including its extension as the prefix. For `phone.bin`, the following names
and sizes apply. The CFI companions above still belong to the same phone.

| Board family | Boot ROM | DSP program | DSP data |
| --- | --- | --- | --- |
| PMB8875 rev 5, including CX70 | `phone.bin.pmb8875-r5.brom` (8,192 bytes) | `phone.bin.0602.prom` (163,840) | `phone.bin.0602.drom` (98,304) |
| PMB8876 rev 16, including EL71 and C1F0 | `phone.bin.pmb8876-r16.brom` (32,768 bytes) | `phone.bin.0801.prom` (262,144) | `phone.bin.0801.drom` (163,840) |

Only supply files you have permission to use. Matching sizes alone cannot
establish compatibility. A bare BIN or ZIP can create the card. Reimport the
same fullflash with all three companions before starting the portable engine.
Partial sets and conflicting ROM replacements are rejected. No identity data
is generated. A private image that used the original reference profile may
need its owner-supplied CFI regions to work.

Both configurations keep the original fullflash hash, shelf, settings,
package and session lock. The first portable start copies the current
`pmb887x/data/<id>/phone.bin` and available regions to the `portable/`
subdirectory. If there is no previous phone, the seed is the imported fullflash.
Later writes stay in that subdirectory. Returning to the private option resumes
the earlier private copy. Backups containing user files remain private.

### Server preparation

Use Python 3.11 or newer. On a provisioning host use a new, dedicated input
cache. The optional `--fetch` reads Git tree metadata, checks the selected
paths, modes, sizes and blob IDs against locked manifests and requests only
those files. It never fetches a complete fork, BSP archive or launcher.
An interrupted fetch can reuse verified files. Omit `--fetch` for offline use.

```sh
python3 -B engines/pmb887x/portable/sources.py prepare /path/to/inputs /path/to/fresh-preview --fetch
```

Use the isolated server workflow and its build lock and resource limits.
Provision the amd64 builder from [portable/Dockerfile](portable/Dockerfile).
Run the following command inside it with networking disabled, a read-only
checkout at `/src`, the verified cache at `/inputs` read-only, and an empty
writable directory at `/work`. Keep all three separate from the private build.

```sh
sh /src/engines/pmb887x/portable/build.sh
```

The script assembles fresh sources, builds only `qemu-system-arm` and the
parent process, and stages the dependency closure with the package notices.
Keep the input cache, four TSV manifests, changed sources, compiler and link
commands, `/work/packages.tsv` and `/work/out/parent.o` for source review.
Supply matching Debian source packages and review per-file notices and
relinking requirements before any distribution.

Use only `/work/clean/stage` as the Android checkout's empty
`build/pmb887x-portable` stage. Run
`python3 -B tools/pmb887x-probe/check.py build/pmb887x-portable` with GNU
readelf available. The bridge repeats this check before merging the debug
inputs. The production and ARMv7 configurations reject this option.
The [separate pmb server target](../../docs/REMOTE_BUILDS.md#isolated-siemens-debug-build)
takes a verified input ZIP. It performs the same preparation inside the
Linux container, retains the work tree for review and compares the exact
stage with the APK. See [host checks and limits](../../docs/checks/2026-12-30-pmb-integration.md).
The [packaged notice](portable/NOTICE.txt) records pins and artwork credit.

## Private build

On the build server, build the image from `engines/pmb887x/native/Dockerfile`. Run `sh /src/engines/pmb887x/native/build.sh` in that image with the source checkout mounted read-only at `/src` and a dedicated writable build cache at `/work`. Use the server's shared build lock, memory checks and resource limits. The script checks the upstream source archives, cross-compiles the executable, resolves its ARM64 library dependencies and stages the board files and notices. Copy the contents of `/work/stage` into the Android checkout's ignored `build/pmb887x/` directory and enable `-Ppmb887xProbe=true` on the existing private ARM64 debug build. No handset game or fullflash is a build input.

The staged QEMU executable includes its upstream boot ROM and DSP tables. Their distribution terms still need review before any public binary release. The adapter source and device results can be reviewed independently. [Source and component review](../../docs/checks/2026-11-29-siemens.md)
