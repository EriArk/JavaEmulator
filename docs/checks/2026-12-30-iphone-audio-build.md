# iPhone audio build inputs and linker options, 30 December 2026

Local checks for #161. The [previous offline checkout](2026-12-30-iphone-offline.md)
blocked OpenAL Soft configuration. Its CMake project unconditionally created
`ex-common` from `examples/common/alhelpers.c` and `alhelpers.h`. The
pinned Beta 1 source supplement omits the examples. With the wrapper's
`ALSOFT_EXAMPLES=OFF`, CMake 3.28.3 still failed at line 1619.

## Offline source repair

The [additional patch](../../engines/iphone/openal-archive.patch)
puts the example-only target under the existing condition. It is applied
by [offline.py](../../engines/iphone/offline.py) when restoring the archive.
Keep the OpenAL Soft sources, COPYING, BSD-3Clause and the dated patch with
the source review. The unmodified developer checkout path is unaffected.

The patched checkout was restored to a new directory from the same locked
supplement, two upstream text templates and Symbian Boost archive. Of 6,711
files only `vendor/openal-soft/CMakeLists.txt` changed. Its SHA-256 went
from `35db7ffa89ba301e94165cdd10a78cf8b6f88588e22d132415bc393d5188b619`
to `d42abbf7ce18ba4c0b204865d13c4fc90d77befec9c22cdd12fd2835961a3f9e`.
The full tree digest by the earlier method is
`acced6fd8dd781dd84953870c9e83109717ae5ed82db7ab41b624af70762fd07`.

```sh
cmake -G Ninja -S "$checkout/vendor/openal-soft" -B "$out" \
    -DLIBTYPE=STATIC -DALSOFT_UTILS=OFF -DALSOFT_NO_CONFIG_UTIL=ON \
    -DALSOFT_EXAMPLES=OFF -DCMAKE_BUILD_TYPE=Release
ninja -C "$out" -n install
ninja -C "$out" -j 1 hrtf_default.h
```

Ninja planned 93 steps including the static `libopenal.a` link and
installation. The example target was absent. Only the HRTF header
generation ran. Its embedded array matched all 159,841 bytes of
`Default HRTF.mhr`. The configure runs also passed
`FETCHCONTENT_FULLY_DISCONNECTED=ON`, which this project reported as
unused. The OpenSL backend sources are present. This Linux plan did not
select an Android backend or compile OpenAL.

## Cargo and the final link

Using the [verified Cargo home](2026-12-30-iphone-cargo.md) against the
full pre-repair checkout, `cargo metadata --frozen --format-version 1`
resolved all 141 packages with declared licenses. This covers the
unfiltered query used for attribution in the upstream build script.
It includes 17 additional packages outside the 124-package ARM64 graph.
The metadata does not establish permission to distribute a binary.

[build-core.sh](../../engines/iphone/build-core.sh) enables flexible pages
in its CMake toolchain and explicitly requests a 16 KiB maximum page size
for the final Rust link. The [link check](../../engines/iphone/tests/check_link.py)
captures the actual command and substitutes a Linux target and a small
generated two-crate project. The crate types are `cdylib` and `rlib`.
Compilation rejects default bundling or an absent static wrapper feature.
Rust 1.91.1 used the host linker with `-Clinker-features=-lld`.
Run `python3 -B engines/iphone/tests/check_link.py` on a Linux host with
the pinned Rust tools and readelf.

| x86-64 sample | Four ELF LOAD alignments in bytes |
| --- | --- |
| Recipe at `e24a9e6c` | 4096, 4096, 4096, 4096 |
| Updated recipe | 16384, 16384, 16384, 16384 |

Local evidence is under `build/continuation-1229/iphone-AAA8`, in
`ready-Esjr/{alcmake-IjGl,almeta-laGH,links-Psef}` and
`with-audio-iAdL/alcmake-Wc9b`. The [builder procedure](../../engines/iphone/README.md#offline-source-and-asset-preparation)
uses the resolved Cargo home and a separate candidate directory. The
original [4 KiB SDL input](2026-12-30-sdl-stage.md) stays in the current
joint pair. No Android native library, APK, installation, audio playback
or release was verified in this check.
