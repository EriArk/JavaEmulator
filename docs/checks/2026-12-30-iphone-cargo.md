# iPhone ARM64 Cargo dependencies, 30 December 2026

Local Linux check for [#161](https://github.com/EriArk/JavaEmulator/issues/161).
Two offline runs with Cargo and rustc 1.91.1 matched the
[build-core.sh](../../engines/iphone/build-core.sh) target and features.
For `aarch64-linux-android`, `cargo tree --frozen` (normal and build edges)
and `cargo metadata --frozen` agreed on **124 packages**, versions and declared
licenses. These include 115 registry packages, two Git packages and seven
workspace packages. The cache also covers the other 17 registry entries in the lock.

| Package | Features in both reports |
| --- | --- |
| touchHLE 0.3.0 | None |
| touchHLE_openal_soft_wrapper 0.3.0 | static |
| sdl2 0.37.0 | default, hidapi |
| sdl2-sys 0.37.0 | default |

Neither SDL package selected `bundled` or `static-link`. CMake occurs elsewhere
in the graph, outside sdl2-sys. The inventory separates feature reports because
only metadata lists `alloc` for serde and serde_core.

## Sources and verification

The [seven manifests, configuration and lock](../../tools/iphone-probe/cargo-inputs.sha256)
in the restored [touchHLE 0.3.0](https://github.com/touchHLE/touchHLE/tree/8eb3418b3343bc1e3d1a330b55cb1d708a015721)
tree and both copies matched the local Beta 1 source ZIP byte for byte.
I did not rehash the complete bundle. The lock SHA-256 was
`5a53712c94a267913b58fbbbed4e61de2f332c183d058fa26a89e198d3c1e20a`.

All 132 crate archives matched the lock SHA-256 values. The WinCE cache supplied
12. The local platform source supplements supplied 13 from RC 11, two from
Newton/Mythroad and one from BREW. Serial HTTPS GETs from `static.crates.io`
supplied the other 104. The [touchHLE rust-sdl2 fork](https://github.com/touchHLE/rust-sdl2/tree/b67f98fe6a147773b6f05d50ae775d9fe16561e7)
came from GitHub codeload. Its tar comment matched the full locked revision.
The [cache tool](../../tools/iphone-probe/cargo_cache.py) pins the observed tarball
SHA-256 separately. The archive excludes the native SDL submodule contents.

Credit the touchHLE contributors (MPL-2.0) and rust-sdl2 authors Tony Aldridge
and Cobrand. The fork retains the Mozilla Foundation MIT notice. sdl2-sys
declares MIT AND Zlib. Keep the original archives, component notices and
metadata with the [distribution review](../LICENSING.md#early-iphone-os-host).
License declarations alone do not establish redistribution clearance.

## Reproduce from the retained cache

Run from the repository root with Python 3.11 or newer. The second run used
`$w/frozen`. The
[probe](../../tools/iphone-probe/cargo_graph.py) makes its own Cargo workspace
copy and a private Cargo home with directory sources. Its configuration uses
absolute paths. Regenerate it after moving the cache.

```sh
umask 077
d=build/continuation-1229
source "$d/environment"
w=build/continuation-iphone-cargo
src="$d/iphone-AAA8/ready-Esjr/touchHLE"
tool="$PWD/build/continuation-wince/tool"
probe=tools/iphone-probe
run="$(mktemp -d "$w/replay-XXXXXX")/graph"
python3 -B "$d/gentle.py" python3 -B "$probe/cargo_cache.py" "$src" "$w/archives"
"$d/job" env PATH="$tool/bin:$PATH" LD_LIBRARY_PATH="$tool/lib" \
    python3 -B "$probe/cargo_graph.py" "$src" "$w/archives" "$run"
python3 -B "$d/gentle.py" python3 -B "$probe/check_rejections.py" "$run"
```

The cache check downloaded nothing. To seed another cache, pass
`--local DIRECTORY` for each existing archive directory. Only an explicit
`--fetch` permits GETs for missing pins. Both runs produced identical inventories.

| File under the run directory | SHA-256 |
| --- | --- |
| archives.sha256 | `27dce69069cb054deae8bc2e08f1565bfd652473587ba0e743ed016aff604f41` |
| resolved.tsv | `03cf66a88a36c0b38e070e8b8207af395405df7c3e76c240ace9020ae954f970` |

Six [checks](../../tools/iphone-probe/check_rejections.py) passed, including
rejection of a changed lock, missing and corrupt archives, a changed Git
revision, bundled or static SDL and missing static OpenAL. Raw `tree.txt`
and `metadata.json` remain local. These queries do not select a release build
profile or compile the library. No dependency code, build scripts, SDK, native
build, Gradle, APK, device or release checks ran. SDL linkage and
[16 KiB alignment](2026-12-30-sdl-stage.md) remain unverified for a rebuild.
