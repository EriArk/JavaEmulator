# Nokia Communicator debug build integration, 30 December 2026

**Local project source and Linux verification.** The [input audit](2026-12-29-geos-portable.md)
and [linked Linux checks](2026-12-30-geos-link.md) use the standalone runner.
The [published catalogue](../catalogue/published.json) remains the RC 11
baseline. No live release check, upload, signing or installation was performed.

## Selection and package boundary

The [ARM64 matrix](../../tools/portable_matrix.py) counted 59 published
shelves, 90 tester shelves and 30 of the 31 additions selected by 18
modules in the `portable` target. The Communicator adds shelf 62. The
replacement for ExEn is on existing shelf 73. Shelf 61 requires its own
PMB887x build. No regular release flag changed.

The bridge and app select `geosCore=portable` together with `nokiageosProbe=true`.
The [common Gradle checks](../../engines/handheld/portable.gradle)
preserve the stripped runner and native extraction. The [APK verifier](../../tools/portable_cores.py)
compares the exact staged PIE, new boot program and notice, checks the
sticker, and reads the six host class definitions across debug DEX files.
The [stage and archive check](../../tools/nokiageos-probe/check.py) rejects old
tools, private assets, installers, user disks and system files with the
tested names. It cannot identify arbitrary renamed content. The unminified
debug selection and the actual Android ELF still need a clean server run.

## Results on the Linux workstation

| Check | Result |
| --- | --- |
| Source folder and native stage | The 166 selected files passed the [offline check](../../tools/nokiageos-probe/test_stage.py). Changed inputs, missing files, private extras, links and invalid simulated readelf reports were rejected. |
| Matrix | 8 tests passed including a missing shelf and substitution of the private core with the same visible shelf. |
| Packaging | 28 tests passed with synthetic archives and ELF reports, including a matching input reached via a symlink, wrong sticker, private binaries and absent DEX definitions. |
| Server input transport | Both small [kit tests](../../tools/remote-build/test_portable_kit.py) passed. The actual previous 736-file kit failed the new input selection as expected. |

The prior verified archive was retained. Added 268 Pocket PC, 462 Gizmondo,
two Zodiac and 166 Communicator inputs from their checked trees. The 18
module selection verified the complete set before export. The [kit tool](../../tools/remote-build/portable_kit.py)
then restored all 1,634 selected files and the three RP2040 companions to
a fresh temporary directory. Comparison with the original bytes passed
for every restored file. This is a builder input kit, not the complete
corresponding source for a binary release.

| Ignored file in `build/continuation-1229/verified-inputs-18/` | SHA-256 |
| --- | --- |
| `portable-sources.zip` | `3f0fc05cc5185e38480a0bbe147953cefbb45cf8973fb20415f508942dc5b783` |
| `portable-kit.zip` | `8f558d428d6cfe1d1fd0af5f6fac6b8c34fd718b2b1c7501f616668b9525ff5f` |

For reproduction see the [remote build instructions](../REMOTE_BUILDS.md#isolated-portable-debug-build).
The local helper `build/continuation-1229/verify-kit-18.py` reused prepared
inputs with thermal throttling. Logs in `build/continuation-1229/logs/`
include `verify-kit-18`, `geos-matrix`, `geos-standalone-stage`,
`18-integration` and `18-tree`.

```sh
python3 -B tools/nokiageos-probe/test_stage.py build/portable-upstreams/nokiageos build
python3 -B tools/portable_matrix.py
python3 -B tools/test_portable_matrix.py
python3 -B tools/test_portable_cores.py
python3 -B tools/remote-build/test_portable_kit.py
```

The original and standalone disk files stay separate. The new boot path
needs a user-supplied target. Neither real GEOS gameplay nor migration
between those disk formats, real device controls, audible sound, visible
Show FPS or an Android upgrade was verified.
