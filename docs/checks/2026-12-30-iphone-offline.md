# Restoring the iPhone player sources, 30 December 2026

Local Linux host work for #161. The [source preparation commands](../../engines/iphone/README.md#offline-source-and-asset-preparation)
allow the 16 KiB experiment to start from the reviewed archives without
the original touchHLE Git checkout or an upstream Android APK. Neither
the reviewed platform pair nor the [existing SDL library](2026-12-30-sdl-stage.md)
changed. The latter remains 4 KiB aligned.

## Source recovery

The Beta 1 source ZIP matched the [lock](../../tools/remote-build/platform-archives.sha256)
at `3e116c8c21f79ca9125e84d01d6e91c855908ca9413a837f6c4998e337629f0b`.
Its touchHLE tree contained 3,962 files. The three GNU guest source records
remain in the original supplement. The Gradle wrapper JAR in the SDL
sample project is not used for the native build. All four local patches
applied in a clean directory. The nine Java sources matched the prior
stage byte for byte.

The first restore contained 3,963 files including the Android host.
[paths.rs](https://github.com/touchHLE/touchHLE/blob/8eb3418b3343bc1e3d1a330b55cb1d708a015721/src/paths.rs)
uses two compile-time text templates missing from the ZIP.
I retrieved both files from that exact commit, verified their Git blob IDs
and retained them outside the application checkout's tracked sources.

| Upstream path | Bytes | Git blob |
| --- | ---: | --- |
| [touchHLE_apps/README.txt](https://github.com/touchHLE/touchHLE/blob/8eb3418b3343bc1e3d1a330b55cb1d708a015721/touchHLE_apps/README.txt) | 108 | `5fb5bfeb73d920cf4ea240f6d0242c7463a7fc1e` |
| [touchHLE_options.txt](https://github.com/touchHLE/touchHLE/blob/8eb3418b3343bc1e3d1a330b55cb1d708a015721/touchHLE_options.txt) | 697 | `8f3431244ae70dbbaada0bb77bfddc96fa8f7fc1` |

The [offline tool](../../engines/iphone/offline.py) checks both SHA-256
values before restoring. Rust 1.91.1 compiled metadata for the seven
literal manifest-relative include expressions from options.rs, licenses.rs,
paths.rs and environment/app_picker.rs. Two failed with missing files on
the first tree. All seven passed on the repaired tree. Cargo metadata
with `--frozen --no-deps` recognized all seven workspace packages. This
excludes dependency resolution and compilation. On the nested checkout,
plain `git describe --always` reported the unrelated app commit
`7c5442f6`. The [build script](../../engines/iphone/build-core.sh) now
limits the version lookup to the restored tree. The lookup then returned
no Git revision, which selects the upstream archive fallback.

## Native prerequisites

The [Symbian source lock](../../engines/symbian/source-lock.json) supplies
the Boost subset at `717900f94b5e9acbc69377cdeee9d7f952ff725c`.
The optional extraction verified `12-src_external_ext-boost.zip` and kept
2,746 files, including the Boost Software License and subset description.
Those files matched the earlier Symbian restore allowing CRLF conversion.
The unrelated Windows preparation command is excluded.
The C++ preprocessor resolved all four directly included Boost headers.
Host CMake 3.28.3 generated a Ninja build for Dynarmic's A32 frontend
with bundled externals and tests disabled, using the earlier headers.
It detected 1.71.0 against a minimum of 1.57. CMake reported that it
did not use `FETCHCONTENT_FULLY_DISCONNECTED`. No Dynarmic build ran.

After adding those headers to the 3,965-file tree I recorded 6,711
file digests. SHA-256 of the sorted UTF-8 relative paths, each followed
by NUL and the raw file SHA-256, was
`6758e52081826d7042e65a581c86eceb69061b94f50adbe8b80b17d56dab5de1`.
The final tree was assembled in two steps. The optional Boost helper
was exercised separately against its real archive.

## Asset and stage checks

The platform inputs at `82a97f85649d8effee21eaf7e06287f01b1e01603a95cd3b31f00cdea40893e1`
passed the archive and path checks. The 41 non-native files have the
[recorded aggregate hash](../../engines/iphone/offline.py), using the same
path and digest format. The new stage retains the 28 guest and font files,
three notices and nine Java files. The remaining settings file must
contain the exact single profile addition from compatibility.patch.
The existing [native checks](../../engines/iphone/tests/check_sdl_rebuild.py)
are required before a fresh output directory is promoted. A trial with
the old SDL and touchHLE binaries from the verified local stage failed at
`libSDL2.so` and left no candidate directory.

Three [Python tests](../../engines/iphone/tests/test_offline.py) passed.
They cover changed templates and resources, both stale binaries, failed
native checks, the expected stage contents and refusing an overlay.
They use inert bytes and stand-ins for the native checks. Reproduce with
`python3 -B engines/iphone/tests/test_offline.py -v`.

The saved local inputs and outputs are in
`build/continuation-1229/iphone-AAA8`. The original partial tree is
`restore-6eaO` and the corrected one is `ready-Esjr` with `source.sha256`,
`include-aqNO`, `dyncmake-QIdD` and `negative-uzkr`. The ignored
`build/continuation-1229/replay/iphone-*.sh` probes use those inputs.

No Android NDK compile, full Rust build, new native pair, ARM64 package,
device or game check was performed. Keep the templates, original source
archives, dependency sources, license texts and link evidence with the
eventual build. A public source distribution still needs separate review.
