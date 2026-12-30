# iPhone notice inputs for the 16 KiB rebuild, 30 December 2026

Private Linux host inventory for #161. The [offline probe](../../tools/iphone-probe/notice_inventory.py)
compares saved Cargo metadata, the original locked dependency archives, the
[OpenAL repair checkout](2026-12-30-iphone-audio-build.md) and restored
text assets. There is no replacement binary in this check.

## What the generator selects

The prepared touchHLE 0.3.0 source is based on
`8eb3418b3343bc1e3d1a330b55cb1d708a015721` from the
[Beta 1 supplement](2026-12-30-iphone-offline.md) with the local patches.
Paths below are relative to this checkout or to the specified archive root.
The [input list](../../tools/iphone-probe/notice-inputs.sha256) gives SHA-256
for the cited checkout files under `source/` and staged texts under `assets/`.

* `build.rs:24–61` (`66dad5cb249592d014fb6cba73cc3763651540668dac349882bafd8f57d093d2`)
  supplies a default metadata command, excludes build and dev edges, then
  skips names beginning with `touchHLE`. It writes version, authors or an
  unspecified-author marker and a license declaration to `rust_dependencies.txt`.
* `cargo_metadata-0.15.3/src/lib.rs:730–780`
  (`5ec701f3589c5d71c152b5abe7ad5f222aee4d4a5f9992bced1d357bad36e227`)
  constructs `cargo metadata --format-version 1`. The nested command does
  not pass `--frozen`, a target filter or the outer feature switches. The
  saved unfiltered **frozen** query models its inputs with the locked offline
  sources. The [outer recipe](../../engines/iphone/build-core.sh#L27-L28)
  disables defaults and selects static OpenAL. Keep the offline Cargo home
  and offline environment for the nested call.
* `cargo-license-0.5.1/src/lib.rs:9–18,58–77,89–154`
  (`1e1b750f089b293c7305cdce02018f8fc1f0e06e19f217cc2a61e3f6e805f9d3`)
  walks from the resolved root. A normal kind on a mixed edge suffices.
  Missing edge kinds anywhere would enable all edges. The probe rejects
  that input. It records the original declaration alongside the generator's
  split, trim, sort and deduplication of slash and ` OR ` alternatives.

| Cargo 1.91.1 snapshot | Resolved | Normal from root, including workspace | External normal | Other resolved |
| --- | ---: | ---: | ---: | ---: |
| Default features, unfiltered | 141 | 97 | 90 | 44 |
| [ARM64 recipe](2026-12-30-iphone-cargo.md) | 124 | 85 | 78 | 39 |

All 78 external normal ARM64 identities occur in the generator model. Its
12 additional entries are `crossbeam-utils 0.8.14` through `zip 0.6.4`,
`wasi 0.11.1+wasi-snapshot-preview1` through `getrandom 0.2.17`, and
`windows-sys 0.59.0` through `corosensei 0.3.2` with `windows-targets`
and eight architecture packages at 0.52.6. The root also directly declares
`windows-sys 0.61.0` without a target condition. That version occurs in
both sets. Six generator rows have empty author arrays, including five
in the ARM64 normal set. The generator reformats 62 declarations. Normal
reachability alone cannot identify linked code.

Both snapshots use the rust-sdl2 fork at
`b67f98fe6a147773b6f05d50ae775d9fe16561e7`. In the default query
`sdl2` and `sdl2-sys` 0.37.0 have `bundled` and `static-link` from
`Cargo.toml:29–31`. Both flags are absent on the ARM64 path. This matters
for the empty SDL submodule in the fork archive. The submodule initializer
in `sdl2-sys/build.rs:35–44,536–538` is gated by `bundled`. Lines 557–591
select pregenerated bindings when bindgen is off. The metadata query does
not execute that script. The script SHA-256 is
`a4ffc656dd0768687bc6894711ecc83c1e9e2ad95e0d3d107e1773316f16cb4c`.

## Files next to the Cargo manifests

The probe read the original 132 crates and one Git archive. Each matched
its [locked digest](../../tools/iphone-probe/cargo_cache.py), and all 134
external manifest declarations and author arrays matched the unfiltered
metadata. It retained 250 files with names beginning with LICENSE, LICENCE,
UNLICENSE, COPYRIGHT, COPYING, AUTHORS, NOTICE or PATENTS, ignoring case
and allowing suffixes after a dot, hyphen or underscore. Three were nested
under bstr and regex-automata. Six manifests lacked a matching file in
their own directory. This filename check does not cover inline notices.

| ARM64 graph | Package | Evidence in the archive |
| --- | --- | --- |
| Normal | mach_object 0.1.17 | `mach_object-0.1.17/Cargo.toml:20` declares Apache-2.0. No matching filename anywhere in the crate. SHA-256 of the crate is `8b6f2d7176b94027af58085a2c9d27c4e416586caba409c314569213901d6068`. |
| Normal | sdl2-sys 0.37.0 | `sdl2-sys/Cargo.toml:7–10` credits Tony Aldridge and Cobrand and declares MIT AND Zlib. The fork's parent `LICENSE:3` credits the Mozilla Foundation (`df7af208e28b219a02bfa6efb733ed70c96b35e13aa09064c3c999919790dd4c`). Keep that file separate from native SDL's `LICENSE.txt`. |
| Build path | gl_generator 0.14.0 and khronos_api 3.1.0 | Both declare Apache-2.0. The chain below reaches an embedded Khronos credit. |
| Absent | winapi-i686-pc-windows-gnu and winapi-x86_64-pc-windows-gnu 0.4.0 | Both have header references in `src/lib.rs:1–4`. Neither is in the generator's normal traversal. |

`src/gles/gl_bindings/build.rs:13–54` requests GL 2.1 and GLES 1.1.
`src/gles/gl_bindings/lib.rs:14–19` includes the generated Rust.
`gl_generator-0.14.0/registry/mod.rs:149` selects `GL_XML` for both APIs.
`khronos_api-3.1.0/src/lib.rs:20–21` includes `api/xml/gl.xml`, whose
lines 4–10 credit The Khronos Group. The XML SHA-256 is
`7dae830ddacefd2af92aef2b438ff89f90fb5496f596dec8282b212eb4fc51e3`.
Both build packages fall outside the 90 Rust entries. The probe hashes
these references in place and does not generate the bindings.

## What the restored notices cover

[prepare.py:107–112](../../engines/iphone/prepare.py#L107-L112) takes
`COPYING.txt` from the upstream release ZIP. The restored copy is the GNU
GPL version 3 text. The two other files under `assets/licenses/iphone/`
match the checkout's `LICENSE` and `vendor/SDL/LICENSE.txt` byte for byte.
[offline.py:110–135](../../engines/iphone/offline.py#L110-L135) retains
these files. The [candidate selection](2026-12-30-sdl-candidate.md)
checks the old resource set. It does not create a new third-party notice.

The following two source credits were absent as exact names in all 12
staged texts, `src/licenses.rs`, its Dynarmic README and license inputs,
the PVRTC license and the 90 modeled Rust author lists.

* **SDL 2.26.4**, revision `07d0f51fa292895443f563f0cbde4cb3802d87fa`.
  Under `vendor/SDL`, `CMakeLists.txt:568` includes the yuv2rgb C sources.
  `src/video/yuv2rgb/yuv_rgb.c:1–5` and its sibling `LICENSE:1` credit
  Adrien Descamps. The code depends on `SDL_HAVE_YUV`, which defaults to
  the inverse of `SDL_LEAN_AND_MEAN` in `src/SDL_internal.h:61–62,119–120`.
  The component license SHA-256 is
  `f7d74004cc75778cae46c5f0139f244d67c07ef64cf51937e8272352197dcb18`.
* **OpenAL Soft 1.22.2**. Under `vendor/openal-soft`, `CMakeLists.txt:163–165,776`
  identifies the version and lists `alc/alu.cpp`. Lines 552–557 of that
  file credit Archontis Politis and Christopher Robinson for the rotation
  code. `BSD-3Clause:1–5` also names Anis A. Hireche. Its SHA-256 is
  `b5a08cf98996dd83aa906a72c163600f6cb17a65ce546a553815a1267abd43ff`.
  `src/licenses.rs:108–112` gives a general OpenAL Soft description.

Keep both specific notices with the source review. The existence of these
source paths does not establish the contents of a linked library. Any
revision of the retained asset set needs a separate decision.

### Dynarmic and guest resources

`build.rs:67–85` uses the Legal section of `vendor/dynarmic/README.md`
and inserts `vendor/dynarmic/LICENSE.txt`. Both required markers are present.
After whitespace comparison, six of nine top-level external notices occur
in that section. Lines 296–321 group mcl and oaknut using the oaknut form,
including a URL absent from `externals/mcl/LICENSE:3`. Lines 399–405 give
2014–2020 for Zydis while `externals/zydis/LICENSE:3–4` gives 2014–2021.
There is no separate Zycore section. The wrapper enables bundled externals
and disables tests at `src/cpu/dynarmic_wrapper/build.rs:38–41`.
`vendor/dynarmic/externals/CMakeLists.txt:34–63,73–84` includes mcl and
selects oaknut for ARM64. Its Zydis and Zycore branch is x86-64 only.

`src/paths.rs:92` selects internal resources for Android.
`src/licenses.rs:228–276` reads five bundled texts. All five decoded as
UTF-8. Both markers used to extract the guest acknowledgement occur in
order at `assets/touchHLE_dylibs/README.md:42,48`. The other four inputs
are `COPYING.libz`, `COPYING.libxml2`, `LICENSE.liberation` and `LICENSE.noto`.
The upstream test at `src/licenses.rs:288–296` passes true for external
files and skips these reads. This check covers the files and delimiters
only. It does not establish access to a license viewer in AbyssME.

## Reproduce offline

Python 3.12.3 on Linux, from the repository root. The first snapshot was
saved before the OpenAL CMake repair, using the `graph-1` directory source.
The second came from `frozen`. Their raw SHA-256 values are
`7af4e0fce4901c7e500b3fe417b998ba3e13d7599f19bdd228658ff325be6561` and
`c10a29edd7902d7c971f848ebf767487b7a7090454f27c83bc883f85db514aa4`.
The probe checks the [nine Cargo pins](../../tools/iphone-probe/cargo-inputs.sha256)
on the repaired checkout and fingerprints each graph using package identities,
sources, authors, declarations, features, edge kinds and target conditions.
Absolute workspace paths are excluded.

```bash
set -e
umask 077
d=build/continuation-1229
source "$d/environment"
a="$d/iphone-AAA8"
w=build/continuation-iphone-cargo
p=tools/iphone-probe
e="$d/iphone-notices"
mkdir -p "$e"
run="$(mktemp -d "$e/run-XXXXXX")/review"
python3 -B "$d/gentle.py" python3 -B "$p/notice_inventory.py" \
    "$a/with-audio-iAdL/touchHLE" "$d/stage-X5g4s8/build/iphone/assets" \
    "$w/archives" "$a/ready-Esjr/almeta-laGH/raw.json" "$w/frozen/metadata.json" "$run"
python3 -B "$d/gentle.py" python3 -B "$p/check_notices.py" "$run" -v
```

The retained run is `build/continuation-1229/iphone-notices/review`.
`inventory.json` SHA-256 is
`c0dfea876c0b3865a7644aae75fd5f88b1e8bcd90ca2fdb45b0784a771abb874`.
It records 250 Cargo files, 39 checkout files and 12 assets. Keep those
301 byte copies and the original archives private. The [12 checks](../../tools/iphone-probe/check_notices.py)
passed, including the stored hashes, credit and guest comparisons and
synthetic dependency graphs. Reversing the two metadata arguments exited
2 before output creation. See `tests.log` and `reversed-graphs.log` under
`iphone-notices/`.

This was a source inventory. No fresh Cargo resolution, build script,
compiler, SDK, APK inspection, device, release or network check ran. The
full source bundles and staged binaries were not rechecked. The inventory
does not establish complete notice coverage or distribution status.
