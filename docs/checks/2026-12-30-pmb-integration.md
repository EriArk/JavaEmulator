# Separate Siemens build and source verification, 30 December 2026

**Local code, no APK.** The [public baseline](../catalogue/published.json)
stays at the recorded 59 ARM64 shelves. The [matrix](../../tools/portable_matrix.py)
maps the 31 additional tester shelves across two debug targets. The shared
`portable` target has 30 and the independent `pmb` target has one, shelf
61. ExEn replaces a player on existing shelf 73. No single 90-shelf public
APK has been produced. These counts are source selections. They do not
establish permissions for a release or compatibility with user handsets.

## Input and host evidence

* The [first PMB probe](2026-12-29-pmb-portable.md) describes the selected
  board mappings, the generated boot and DSP material used in tests,
  the two supported profiles and the separate save location. It identifies
  the private engine previously used with real hardware.
* The [configuration analysis](2026-12-30-pmb-config.md) reached a 1,178-object
  plan for one QEMU target, using host tools and stand-ins. It caught five
  missing configuration files and a missing device selection. The local
  build has no cross-compiled QEMU executable.
* The [dedicated input archive](2026-12-30-pmb-input-kit.md) has 6,954
  selected files plus four reduced indexes. Eleven transport tests passed.
  The SHA-256 is `29d6ce0798a1ca018a49c228fc15938769479d548054e380858a198a3c2c00aa`.
  This archive is for provisioning the builder. Do not publish an unreviewed
  input cache or use it as the source supplement for a binary release.
* The integration run prepared all 6,954 files again from the restored ZIP
  cache. Only a dated change comment differed in each of the four modified
  Meson files compared with the previously configured tree. This includes
  the top level, `ui`, `util` and `hw/arm/pmb887x`. The recipe retains the
  dated board change and source notice for the new ROM reader.
* An isolated Git tree `b6dc660c30bfa0b0cab2f5f4c4b39e50626294ed` on
  `79f72aa1` exported all 32 selected images including the S65 and all 172
  sampled build, attribution and catalogue files. The [sample](2026-12-30-distribution-review.md)
  screened 918 tracked path names. The Siemens runtime and source transport
  were included in that tree. This check used a selected-path tar archive.

## Cross-build handoff

Follow [the standalone server workflow](../REMOTE_BUILDS.md#isolated-siemens-debug-build).
The server verifies the kit pin before Docker work. The Debian job runs
single-threaded without network access after image provisioning. The source
checkout and ZIP are mounted read-only. The Android job runs afterwards.
Only the isolated Linux stage crosses into Android input storage.

The [build record](../../tools/pmb887x-probe/receipt.py) checks the four
source manifests and ties the runtime package versions to the installed
Debian package inventory. It records the Linux image ID, all staged files,
object map, linker commands and the parent object digest. A separate check
compares the record before staging and after assembly. Keep the actual
objects, packages and source inputs with it on the server. The generated
Android build report also identifies the input ZIP and the Linux record.

The [APK check](../../tools/portable_cores.py) compares the full verified
stage, artwork and five player DEX class definitions. The
[Siemens gate](../../tools/pmb887x-probe/check.py) rejects the old runner,
profile, additional Siemens assets, recognized handset ROM names and
missing or mismatched libraries and notices. A name check cannot exclude
arbitrarily renamed data. These checks do not sign the build or establish
the origin of independently provided binaries.

## Targeted checks

Run in the repository root with Python 3.11 or newer. The local checks
used a common lock, low priority and CPU temperature limits. The server
commands and ELF reports in the fixtures were simulated.

```bash
cache=build/continuation-pmb-kit/inputs
python3 -B tools/pmb887x-probe/test_stage.py "$cache"
python3 -B tools/remote-build/test_pmb_build.py
python3 -B tools/portable_matrix.py
python3 -B tools/test_portable_matrix.py
python3 -B tools/test_portable_cores.py
python3 -B tools/remote-build/test_portable_kit.py
python3 -B tools/portable-distribution/review.py
```

| Host check | Result |
| --- | --- |
| Matrix and generated configuration | Nine tests passed, including missing, extra and wrong-engine selections across the two targets. |
| Standalone stage | The 62-file interface subset and mock stage passed. The checks refused 27 invalid variants and eight build-record inconsistencies. No real AArch64 ELF was used. |
| Package and transport | 29 package tests and two shared kit tests passed. A further targeted Siemens check covered CFI EFA companion data. |
| Server launcher | Four tests used local Git and Docker stand-ins to exercise modes, pins, read-only handoff, retained work directory, links, ordering and failed Linux builds. Bash and POSIX shell syntax checks passed. |
| Saved local logs | `build/continuation-1229/logs/{pmb-matrix,pmb-prepare,pmb-receipt,pmb-packaging,pmb-archive-final,archive-pmb-review}` |

PowerShell, Debian provisioning, ARM64 linking, NDK, Gradle, actual APK
contents and two clean binary comparisons remain unverified. The actual
linked libraries, their source packages and applicable terms including
relinking materials must be reviewed. There was no device, real firmware,
gameplay, physical input, speaker, Show FPS, upgrade or release check in
this pass. No LG or additional PMB revision support is claimed. Both
[#81](https://github.com/EriArk/JavaEmulator/issues/81) and
[#161](https://github.com/EriArk/JavaEmulator/issues/161) remain open.
