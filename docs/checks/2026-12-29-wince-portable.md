# Pocket PC and Gizmondo CPU replacement, 29 December 2026

**Local Linux experiment for #161, shelves 22 and 23.** The opt-in CPU path uses SkyEmu with both pinned PocketHLE revisions. The existing [Pocket PC](../../engines/pocketpc/build-core.sh) and [Gizmondo](../../engines/gizmondo/build-core.sh) build recipes, their host patches and their output directories are unchanged. Pocket PC enables Unicorn through the JNI crate's default feature. Gizmondo explicitly enables it and overrides the system crate with its vendored fork. The [distribution audit](2026-12-01-public-platform-audit.md) and [source review](2026-11-22-license-remediation.md) still apply to those builds.

## Inputs and implementation

- [PocketHLE 0.3.2](https://github.com/j92580498-max/PocketHLE/tree/25d13039d8f0ad3755b441215745a53e382edb1b) and [PocketHLE Reborn 0.4.9](https://github.com/guizmox/PocketHLE/tree/d243f1da20c5e4b382b2b2cc84af5d832f9b60ba) offer MIT or Apache-2.0. The [overlay inventory](../../engines/wince-portable/inputs.sha256) pins the CPU, kernel and core inputs and LICENSE-MIT for each. [Additional test inputs](../../tools/wince-probe/inputs.sha256) pin the PE types, WinCE call context and coredll handlers. All hashes refer to unmodified files. The generated directories retain each MIT notice.
- [SkyEmu c40cef7797143a37ae57dc771cd32899e02191f9](https://github.com/skylersaleh/SkyEmu/tree/c40cef7797143a37ae57dc771cd32899e02191f9) supplies only src/arm7.h and LICENSE. The existing [verifier](../../engines/arm/sky/prepare.py) checks both SHA-256 digests and the file inventory. The [host build](../../engines/wince-portable/build-host.sh) copies the MIT notice alongside the archive. The new AbyssME code is GPL-3.0-only.
- The [ARM9 adapter](../../engines/wince-portable/sky.c) dispatches each validated ARM or Thumb instruction through SkyEmu's handlers. Each CPU owns its registers, sparse 4 KiB pages and inclusive address hooks. No speculative instruction fetch crosses into data pages. The [Rust adapter](../../engines/wince-portable/sky.rs) implements both versions of the CPU trait. The existing board adapter uses a process-global bus and a clock budget. WinCE needs distinct instances, exact instruction boundaries and a stop before a hooked instruction.
- The [source overlay](../../engines/wince-portable/prepare.py) adds the optional `pocket-core/sky` feature and `Emulator::with_sky_cpu()`. Selecting both CPU features is a compile error. The overlay rejects MIPS and ARMNT images. It keeps the ARM length loops and constant returns, loads the tick page via an ARM literal and leaves other accelerated imports to PocketHLE's dispatcher. This avoids the native VFP, ARMv7 divide and MOVW/MOVT sequences. Pocket PC also restores the Thumb tag on slice resume and lets the frame hook poll between slices. Reborn already does this.

## Observed results

Linux x86-64, GCC 13.3.0 and rustc 1.91.1 passed both profiles. The local compiler and standard library came from the [Rust 1.91.1 distribution manifest](https://static.rust-lang.org/dist/channel-rust-1.91.1.toml). Both archive hashes matched before extraction under ignored build storage. The first link attempt lacked the bundled Rust linker. Using the system linker with `-Clinker-features=-lld` resolved it.

| Check | Result |
| --- | --- |
| Input identity | The cached SkyEmu pair and 12 files per PocketHLE revision matched the manifests. A second set from the raw pinned source URLs produced the same results. |
| Guest ABI | Generated ARM code called the second import through the IAT. PocketHLE's own `CallCtx::arg_u32` read four register arguments and one stack argument. The diagnostic sum 42 reached guest RAM. The guest restored R4 and SP and reached `0xf000ff00`. |
| WinCE handlers | The probe matched four names to their upstream registrations and called the original Rust function bodies across four ARM hook stops. `__rt_udiv` returned 7 and 2 for 37 divided by 5. `__muls` returned 42 for 3.5 times 12. `memset` filled 16 bytes. `InterlockedExchangeAdd` returned 0xa5a5a5a5 and changed the first word to 0xa5a5a5a6. The harness routes those four stops itself. |
| Execution | Length thunks returned 5 bytes and 3 UTF-16 units. Both clock names read 0x12345678. The native constant slot between hooked ranges returned 77. ARM to Thumb to ARM, a Thumb return through LR, instruction stops, the WinCE breakpoint, a bounded loop and a pending stop passed. |
| Memory and isolation | Tests rejected overlaps, wraparound, unmapped reads, forbidden writes and execution from data. Fetch at the last word of an executable page succeeded. Two live CPUs used different code, hooks and data at identical guest addresses. |
| Specific behavior | Pocket PC explicitly published generated code via a cache flush. Reborn exercised the eager image fallback, page protection, guest buffer checks, unmap and zeroed remap, user and system modes, FPSCR storage and a 100 microsecond slice timeout. The timeout check observed a stop without measuring clock accuracy. |
| Link and patch checks | Both executables contained `wce_run`. The symbol scan found no Unicorn or QEMU names. GCC's undefined behavior sanitizer reported no faults on this workload. Both existing host patches passed `git apply --check` against temporary copies after the source overlays. |

The final normal run is in `build/continuation-wince/check-yem_crcn` and the sanitizer run in `build/continuation-wince/check-rqhhicfn`. The separate fresh-input run used `check-jw9nhbz5`. These are ignored local directories. Substituting a changed LICENSE-MIT in a temporary input directory stopped preparation before the overlay was created.

## Reproduction

Use Linux with Python 3.11+, GCC, ar, nm and rustc 1.91.1 on PATH. From the repository root, the following command reads the cached SkyEmu input plus the pinned source subsets under `build/continuation-wince/pc` and `build/continuation-wince/giz`. Pass `--pocketpc` and `--gizmondo` with clean source roots to use other local copies. For a fresh source cache, omit the SkyEmu export and append `--fetch` to the Python command. That option requests only the pinned open-source files. An existing mismatched input stops preparation.

```sh
mkdir -p build/continuation-1229
export ABYSSME_SKYEMU_SOURCES="$PWD/build/arm-review/sky"
nice -n 18 flock build/continuation-1229/cpu.lock sh -ec '
    test "$(cat /sys/class/thermal/thermal_zone0/temp)" -lt 75000
    python3 -B tools/wince-probe/run.py
'
```

Add `--ubsan` for the GCC sanitizer run. On the verification host the compiler was selected with `export RUSTC="$PWD/build/continuation-wince/tool/bin/rustc"`. For the patch checks, run `git apply --check` in each disposable pinned upstream tree after merging the generated crates directory. Use the absolute path to [session-clock.patch](../../engines/pocketpc/session-clock.patch) for Pocket PC or [host.patch](../../engines/gizmondo/host.patch) for Gizmondo.

The [driver](../../tools/wince-probe/run.py) creates a fresh ignored directory under `build/continuation-wince`. It builds one C archive and runs two small Rust executables sequentially with one code generation unit each. The probe uses the pinned Cpu trait, register types, constructor, hook installer and selected thunk code directly. It supplies a compact protection type in place of the bitflags macro, omits error derives and uses minimal unrelated process, kernel and dispatcher types. The Reborn shared-memory and image-budget types are stand-ins. The [guest tests](../../tools/wince-probe/probe.rs) generate their own data and instructions. No game, ROM, firmware, Windows CE binary or SDK is needed.

## Isolated source and dependency check

The [workspace generator](../../engines/wince-portable/workspace.py) creates new source trees. It applies the CPU overlay and existing AbyssME host patches without touching private checkouts. It excludes the game-specific managed renderer, its images, the Reborn application icon and xBRZ entry point, desktop packages, Unicorn sources, its Android linker workarounds and the optional FFmpeg build. The Pocket PC clock, FMOD bridge, file mounts and the Reborn input and presentation paths remain. Reborn's separate deferred CAB setup helper also selects SkyEmu and retains the upstream call filter, registry isolation and callback budgets.

Both JNI runners construct `Emulator::with_sky_cpu()`. The Pocket PC single-run helper does too. The portable startup path ignores the saved CPU preference, preserves the library schema and reports unsupported native machines. There is no automatic switch to a stub or private CPU. A saved zero instruction budget now selects 100,000 instructions per slice. Other values are capped at 100,000. Reborn retains its 5 or 20 ms scheduler timeout. The underlying app installation, library and save paths still follow the existing host.

[Source inputs](../../engines/wince-portable/sources.sha256) were checked against Git blob IDs from the pinned repository trees and then pinned with SHA-256. The [collector](../../engines/wince-portable/wince_sources.py) verifies every path and digest, including its filtered Cargo index and each selected crate archive. The unmodified upstream manifests and locks in the source kit include historical Unicorn references. Generated workspaces use the separate [pc.lock](../../engines/wince-portable/pc.lock) and [giz.lock](../../engines/wince-portable/giz.lock). Every registry name, version, source and checksum in those locks is a subset of the corresponding upstream lock. The [PC registry](../../engines/wince-portable/pc.registry) and [Reborn registry](../../engines/wince-portable/giz.registry) list the archives needed for this target. They omit unrelated target archives.

| Measured input or graph | Pocket PC | Gizmondo |
| --- | ---: | ---: |
| Unmodified PocketHLE files selected | 68 | 313 |
| Registry packages in reduced lock including other targets | 147 | 205 |
| Registry packages on Android normal and build edges | 100 | 145 |
| Local packages on those edges | 9 | 11 |
| Registry archives needed for frozen resolution | 100 | 146 |
| Total files in verified source kit | 268 | 462 |
| JNI signatures matched against the Java host | 12 | 10 |

Cargo 1.91.1 (`ea2d97820`) and rustc 1.91.1 (`ed61e7d7e`) ran with isolated writable directories under `build/continuation-wince`. The Cargo x86-64 Linux archive matched the Rust distribution manifest SHA-256 `8d17d5a4734e684228adee4ea4a75da94eb7f71993804adf29f344709e65fe09`. No user Cargo cache was changed. Both clean local registries resolved the ARM64 Android JNI graphs using `cargo tree --frozen` without a network connection. Linux host core graphs resolved too. Cargo reads Reborn's optional `base64ct 1.8.3` during resolution even though it is absent from the selected build edges. Omitting it reproduced a missing-archive failure. Both JNI packages rejected `--features unicorn`. Inverse feature trees confirmed `pocket-android-jni/sky`, `pocket-core/sky`, `pocket-kernel/sky`, `pocket-cpu/sky` and the additional `sky-reborn` feature only on Gizmondo.

The workspaces declare Rust 1.75 and 1.90 respectively. Their selected graphs include `aes 0.9.3` declaring 1.89 and `rars 0.4.9` declaring 1.87. Reborn also includes `image 0.25.10` declaring 1.88. Use 1.91.1 for these checks. Neither minimum toolchain was tested.

### Notices and remaining review

[Notice generation](../../engines/wince-portable/notices.py) checks the resolved versions and declared licenses against the unpacked registry manifests. It combines credits, license texts and the Android graph into one [pinned notice](../../engines/wince-portable/notices.sha256) per shelf. Retain the corresponding sources and rebuild instructions separately.

- Pocket PC uses 96 files from [libxmp 5c63c2f](https://github.com/libxmp/libxmp/tree/5c63c2f7809dc6f17342df738a3dde5ca65221c9), with the MIT notice from `lite/README`. The host build compiled all 30 wrapper files selected by the pinned lite Makefile. A whole-archive link and a generated single-pattern silent MOD exercised load, playback, restart and cleanup.
- Both graphs include `jni 0.21.1`, `goblin 0.8.2`, `rmp3 0.3.1` (CC0-1.0), `option-ext 0.2.0` (MPL-2.0), `newtua-common 0.1.2` and `newtua-nsis 0.1.1` (LGPL-3.0-or-later). Pocket PC uses the registry NSIS package. Reborn uses its modified source, preserving COPYING, COPYING.LESSER and POCKETHLE-CHANGES.txt. The [common library license](https://github.com/new-the-unarchiver/newtua-formats/blob/9b257cf2087cd540f7008ee26a8f40d85ba1b167/LICENSE) matches that LGPL text.
- The [JNI macro MIT text](https://github.com/jni-rs/jni-sys/blob/64d77b7a5f119d7b55b4e2c169a4668067ff59e6/LICENSE-MIT) matches both selected jni-sys copies. The rars crate lacks a standalone top-level license file. Its [pinned workspace manifest](https://github.com/bitplane/rars/blob/8de7eef8bb57b9000993fb65be95032d5711c991/Cargo.toml) and registry manifest agree on MIT or Apache-2.0. The notice includes Apache-2.0.
- Reborn includes the unshield notice, Liberation 2.1.5 (SIL OFL 1.1) and Wine Tahoma with LGPL 2.1 and Bitstream Vera terms and both SFD sources from the pinned Reborn tree. The font README records origin and rebuild instructions. The original Debian and Wine distributions were not independently rebuilt.

This records manifest and source evidence. Distribution review remains open, including corresponding source, relinking for the LGPL components, font materials, nested dependencies and final packaged notices. No approval to distribute a combined build is inferred.

## Generated PE execution

The [guest generator](../../tools/wince-probe/guest.py) emits two 1,536-byte WinCE GUI PE32 executables and deterministic single-member ZIPs containing `Probe.exe`. There is no external program, OS image, copyrighted game data or firmware. Both images have two sections and real imports by name. The Thumb entry executes two Thumb instructions then switches to ARM. Neither image draws a frame. These are diagnostics that exit immediately.

| Guest | SHA-256 |
| --- | --- |
| arm.exe | `a9bdd5d17e8dfd4b66b7b5b32026306930757cca39e1fcbad4e0a07ab637451f` |
| thumb.exe | `d1e654c57981e034cd34d5b8ff1b52d41b4ce4d947481564ec3bb4c0ee193487` |
| arm.zip | `c9cc1390d4f88622ac87e024feb5fa94eb5613374bcfc57cf24e39bd02d72169` |
| thumb.zip | `fb3a89618521630a6b0a01e107e79c0cc2907ef7d3e2a48f1156beb7bfe02157` |

- **Both pinned revisions passed** the [loader probe](../../tools/wince-probe/loader.rs) with actual Cargo-built `pocket-pe` and `pocket-cpu/sky`. This small test maps the sections, writes the IAT and routes the four stops through the upstream hook installer, call context and four original handler bodies. It supplies scratch state and the dispatch loop. The guest writes results at 0x12100 and modifies 0x12140. Both entry modes passed the preceding arithmetic and memory expectations and reached the exit hook. Reborn's own CAB ARM callback generator also passed synthetic attach failure and completion paths. No actual CAB installation or registry transaction was exercised.
- **Pocket PC 0.3.2 additionally passed** the [kernel example](../../tools/wince-probe/kernel.rs). The actual `Process::map_into` and `run_main_loop` mapped each PE, prepared the stack and return trampoline, bound four imports and delivered all calls. The test dispatcher checks each thunk, name and slot and calls the original coredll functions using the actual kernel state. It uses one instruction per slice, up to 128 slices. Both images reached 0xf000ff00 with the expected results. A substituted MIPS machine was rejected. The initial Thumb assertion was corrected to expect the loader's tagged 0x11001 entry.
- The [preflight](../../tools/wince-probe/preflight.py) checked ZIP contents, rejected changed or extra inputs, a changed JNI parameter and five invalid synthetic ELF reports per profile. These checks use source declarations and simulated report text. No executable Android ELF was inspected. The last isolated UBSan run passed both profiles in `check-tordsydo`.

The full Cargo build was **not run**. The host core graphs contain 62 and 108 distinct packages. Long Rust builds and Android toolchains were outside this workstation pass. The [full Emulator example](../../tools/wince-probe/core.rs), Reborn's full kernel and both complete WinCeDispatcher and JNI builds remain unverified. No inference about real-game compatibility follows from the four HLE handlers.

## Reproducing the isolated path

The verified local inputs are in `build/continuation-wince/kit/portable/{pocketpc,gizmondo}`. The generated PEs and ZIPs are in `build/continuation-wince/guests`. The frozen graph logs and notices are in `restore-pc3` and `restore-giz3` under the same scratch root. The final generator and JNI checks used `last-pc` and `last-giz`. All these directories are local and ignored.

Use a fresh output directory for every preparation. The following Bash function mirrors the single-job workstation checks. If the initial temperature is at least 75,000 millidegrees Celsius it exits before the command. Use the builder for cold Rust dependency builds. The workstation checks used short individual invocations with a shared, isolated target directory for the PE and CPU dependencies. Initial bounded compiler invocations timed out after four or five seconds. The focused targets completed using that cached work. The sensor sometimes exceeded the start threshold during a check.

```sh
export W="$PWD/build/continuation-wince"
export PATH="$W/tool/bin:$PATH"
export TMPDIR="$W"
export CARGO_BUILD_JOBS=1
export CARGO_PROFILE_DEV_OPT_LEVEL=0 CARGO_PROFILE_DEV_DEBUG=0 CARGO_INCREMENTAL=0
export CARGO_PROFILE_DEV_BUILD_OVERRIDE_CODEGEN_UNITS=1
export E="$PWD/engines/wince-portable"
export T="$PWD/tools/wince-probe"
export D="$(mktemp -d "$W/repro-XXXXXX")"
export S="$W/kit/portable"
wince_check() {
    nice -n 18 flock build/continuation-1229/cpu.lock sh -ec '
        test "$(cat /sys/class/thermal/thermal_zone0/temp)" -lt 75000
        exec "$@"
    ' sh "$@"
}
wince_check python3 -B "$T/guest.py" "$D/guests"
wince_check python3 -B "$E/wince_sources.py" restore pc "$S/pocketpc" "$D/pc"
wince_check python3 -B "$E/wince_sources.py" restore giz "$S/gizmondo" "$D/giz"
wince_check python3 -B "$E/build.py" native pc "$S/pocketpc" "$D/native"
wince_check python3 -B "$T/preflight.py" "$D/pc" "$D/giz" "$D/guests" "$D/native"
```

To reconstruct the sources from local caches, set `ABYSSME_SKYEMU_SOURCES` as above and use `wince_sources.py collect pc "$W" NEW_PC_SOURCES` and `wince_sources.py collect giz "$W" NEW_GIZ_SOURCES`. The cache layout is `src/{pc,giz,xmp,newtua}` and `cargo-home/registry` under the supplied cache path. The optional `--fetch` switch uses the pinned raw source URLs and Cargo's locked graph in that cache only. Use a new cache root for network collection. SkyEmu can use its pinned upstream if the environment variable is unset. The verified local round trip used existing inputs and Cargo 1.91.1's sparse cache. An end-to-end cold network run of this combined switch was not repeated.

Run the following per profile on a suitable Linux builder with the preceding environment and restored sources. The shared host archive includes the independent SkyEmu CPU and the Pocket PC-only tracker library. Each command uses an isolated Cargo home and target. On this host the system linker flag is required only for Linux. Keep it out of Android target flags.

```sh
wince_check python3 -B "$T/loader.py" "$D/pc" "$D/native" "$D/guests"
wince_check python3 -B "$T/loader.py" "$D/giz" "$D/native" "$D/guests"
wince_check python3 -B "$T/examples.py" "$D/pc/hle"
wince_check python3 -B "$T/examples.py" "$D/giz/hle"
wince_example() {
    local folder="$D/$1"
    wince_check env CARGO_HOME="$folder/cargo-home" CARGO_TARGET_DIR="$folder/target" \
        ABYSS_SKY_LIB="$D/native" ABYSS_XMP_LIB="$D/native" \
        RUSTFLAGS="-C linker-features=-lld -C codegen-units=1" \
        cargo run --frozen -j1 --manifest-path "$folder/hle/Cargo.toml" \
        -p "$2" --no-default-features --features sky --example sky_guest -- "$D/guests/$3.exe"
}
wince_example pc pocket-kernel arm
wince_example pc pocket-kernel thumb
```

On the full builder also run `wince_example giz pocket-kernel arm` and `wince_example giz pocket-kernel thumb`. Then use `pocket-core` as the second argument for both profiles and both modes to exercise the unmodified full WinCE dispatcher. The generated guest is the only program needed. Workstation runs used the same pinned code and feature selection with the isolated `pc-1`, `giz-1`, `cargo-home` and `target` directories to avoid recompilation. No shared cache is required by the restored workspaces.

## Integration and provenance checks

[Debug selection](../../engines/wince-portable/bridge.gradle) shares `-PwinceCore=portable` between the two projects. Select both with `-PgizmondoProbe=true`, or Pocket PC alone with `-PpocketpcProbe=true`. Without the selector the original libraries remain in use. The production configuration is unchanged.

[The kit verifier](../../tools/portable_cores.py) now requires the exact inputs, staged notices and inspected ARM64 libraries. It checks the Java exports, SONAME, dependencies, 16 KiB minimum LOAD alignment and final APK resources. The isolated package excludes the original JNI libraries, Unicorn, private notices and guest executables. Local checks found 268 + 462 matching source files. We compiled both real Java bridge classes with JDK 17 targeting Java 11 against each library name using stand-in BuildConfig classes and checked the 12 + 10 generated JNI declarations. Two WinCE verifier tests exercised the resource and ELF policies. Two kit tests and six source matrix tests passed. The projected ARM64 additions at this step were 22 of 31. No generated Android BuildConfig was available.

The 12 Liberation TTFs matched the extracted files in [Debian 2.1.5-3](https://deb.debian.org/debian/pool/main/f/fonts-liberation/fonts-liberation_2.1.5-3_all.deb), SHA-256 `3d5c47480067b9615f6bf9b0eda6eefcab9d837af609827015445e8e759b5b8c`. Both Wine Tahoma TTFs and their SFDs were byte-identical to `tahoma` and `tahomabd` in [Wine 11.0](https://github.com/wine-mirror/wine/tree/wine-11.0/fonts). These are comparisons to distributed files. Font recompilation remains open. The sticker credits refer to [Yuri Litvinenko, CC0](https://commons.wikimedia.org/wiki/File:HP_iPAQ_h4150,_front_view.png) and [Evan-Amos, public domain](https://commons.wikimedia.org/wiki/File:Gizmondo.jpg).

The isolated [builder extension](../../tools/remote-build/Dockerfile.portable) pins four Linux and Android archives against the [Rust 1.91.1 manifest](https://static.rust-lang.org/dist/channel-rust-1.91.1.toml) with SHA-256 `483bb8b271168ee654e3be4f111beefa23b9d0c8b7f4a563a8278978dbe982e5`. Shell syntax and these four pins were checked. After kit restoration, [the builder](../../tools/remote-build/build-portable.sh) uses new work and stage directories. Each command uses `cargo rustc --frozen -j1 --release --target aarch64-linux-android --lib -p pocket-android-jni --no-default-features --features sky` with API 29 Clang. No private frontend build step is used.

```sh
python3 -B engines/wince-portable/build.py android pc \
    build/portable/pocketpc build/wince-work-pc build/pocketpc-portable
python3 -B engines/wince-portable/build.py android giz \
    build/portable/gizmondo build/wince-work-giz build/gizmondo-portable
```

| Shelf | Stage-relative library | Stage-relative notice |
| --- | --- | --- |
| Pocket PC | `jniLibs/arm64-v8a/libabysspocketpc_portable.so` | `assets/licenses/pocketpc-portable.txt` |
| Gizmondo | `jniLibs/arm64-v8a/libabyssgizmondo_portable.so` | `assets/licenses/gizmondo-portable.txt` |

The builder image, full Rust JNI compilation, Gradle, SDK, APK, JNI loading, import UI, existing games and saves, installation, relaunch, audio output, controls, Show FPS, backup and physical-device checks remain open. So do shared file views, deferred memory delivery, full scheduling, VFP, Thumb-2 and performance. An instruction fault is terminal and earlier transfers in a multi-register operation may have completed. No game, device or release acceptance is claimed. Live release and distribution permission were not rechecked.
