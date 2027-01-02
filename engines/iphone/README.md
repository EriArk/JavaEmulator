# Early iPhone OS on Android ARM64

The ARM64 iPhone OS module imports an IPA into a managed library card. It runs its ARM executable inside the combined app using touchHLE and SDL2. No system firmware is required. Compatibility depends on the game's CPU, frameworks and device requirements. The guest sandbox is under `iphone/data/<card SHA-256>`.

## Frame-sampled input

The Android host forwards historical coordinates in each
[batched move](https://developer.android.com/reference/android/view/MotionEvent#batching).
The iPhone window groups simultaneous fingers without merging two moves
from the same finger. The final point goes to SDL2 before release, even
if Android delivered it only with the lift. See the [gesture tests](../../docs/checks/2027-01-02-iphone-gestures.md)
for a reproducible test of the path and tap count.

UNO Free samples button state from its game loop and takes two updates to clear a release. Its bundled profile enables `--frame-sampled-touch`. It delivers the first press immediately, then gives the game an update with the finger down and two updates after release before the next press by that contact. Moves and independent contacts keep their input order. Overdue events drain without waiting for a frame when rendering stalls or input outpaces the game.

For a comparison run, use `--no-frame-sampled-touch` on the game's line in its sandbox's `touchHLE_options.txt`. The optional `--trace-touch-frames` logs the presentation number and coordinates at dispatch. Other bundles use standard UIKit dispatch by default.

## Playback and suspension

The Android menu suspends the player and the audio clock while preserving
each guest source state. See [the playback checks](../../docs/checks/2027-01-01-iphone-audio.md)
for five standalone test guests and the limits of the device measurements.

For AVAudioPlayer the decoder can reach the end of a short clip before
the mixer even starts. The host waits for the submitted audio, then
retires the queue before sending the delegate its completion message.
The [completion and replay tests](../../docs/checks/2027-01-02-iphone-player.md)
include a blocked guest run loop and a seek during a finite repeat.

## Display updates

On Android each OpenGL context now keeps its function addresses until it
is destroyed. Switching contexts still restores the matching ES1 or ES2
entry points. The compositor can reuse one opaque EAGL layer if its
contents and plain ancestors have not changed. A new frame, animation,
cursor or geometry change triggers a redraw. The host counts SDL swaps
for copying. Show FPS continues to count guest presentations.

## Preparing the module

Use an external checkout of [touchHLE v0.3.0](https://github.com/touchHLE/touchHLE/releases/tag/v0.3.0) at `8eb3418b3343bc1e3d1a330b55cb1d708a015721` with its recursive submodules. Use the Android AArch64 ZIP from that release. The patches in this directory target that revision and its pinned SDL, Dynarmic and OpenAL Soft submodules. Keep the checkout, generated assets, game files and native libraries outside source control.

1. Set `frontend` to this directory's absolute path. In a fresh touchHLE checkout, apply the Android changes in order.

   ```sh
   git apply "$frontend/arguments.patch" "$frontend/compatibility.patch" "$frontend/armv7.patch" "$frontend/playback.patch" "$frontend/display.patch"
   git -C vendor/SDL apply "$frontend/sdl-host.patch"
   git -C vendor/dynarmic apply "$frontend/dynarmic.patch" "$frontend/arm64-halt.patch"
   git -C vendor/openal-soft apply "$frontend/opensl-pause.patch"
   cp "$frontend/android_host.rs" src/abyss_android.rs
   ```

2. Provide Boost headers at `vendor/boost/boost` as described in upstream's build instructions. By default, extract `lib/arm64-v8a/libSDL2.so` from the official APK into `android-sdl/libSDL2.so` in the checkout. For the optional source build, follow [the SDL instructions below](#optional-16-kib-sdl2-build) for steps 2–4.
3. Set `ANDROID_NDK_HOME` (tested with 28.2.13676358). Install the Rust target `aarch64-linux-android` and upstream's CMake and native build prerequisites. Run `sh "$frontend/build-core.sh"` from the checkout.
4. Run `python3 "$frontend/prepare.py" "$PWD" /path/to/official-Android-AArch64.zip /path/to/AbyssME`. This stages the native core, matching SDL Java and binary, guest libraries, fonts, upstream configuration and notices under the project's ignored build directory.
5. Add `-PiphoneProbe=true` to the combined ARM64 debug build. The combined app supplies the NDK C++ shared runtime.

The SDL host presents a guest surface. The common handheld UI composites its frames, maps touches into the game area and handles overlays, controller mapping and display settings. The D-pad moves a cursor and the Touch action holds/releases a finger. Device acceptance is recorded in the [project check](../../docs/checks/2026-11-21-iphone.md).

### Optional 16 KiB SDL2 build

The staged upstream `libSDL2.so` has three 4 KiB-aligned load segments. To try a replacement on the Linux builder, use the patched checkout and prerequisites above, NDK 28.2.13676358, CMake 3.22.1 and Ninja. Skip the official SDL extraction. Run these commands from the touchHLE root with `ANDROID_NDK_HOME` and `frontend` set.

```sh
sh "$frontend/build-sdl.sh"
sh "$frontend/build-core.sh"
python3 "$frontend/prepare.py" "$PWD" /path/to/official-Android-AArch64.zip /path/to/AbyssME \
    --sdl-lib "$PWD/android-sdl/libSDL2.so"
```

The first command builds only the shared SDL2 target for `arm64-v8a` at API 29. It exports the pinned [SDL 2.26.4 commit](https://github.com/libsdl-org/SDL/tree/07d0f51fa292895443f563f0cbde4cb3802d87fa) from `vendor/SDL`. The AbyssME changes in `sdl-host.patch` affect only Java. The native build uses the unmodified Android sources and enables flexible page sizes. Keep the SDL license and Java patch with the corresponding source.

For an offline build from the [pinned source supplement](../../tools/remote-build/platform-archives.sha256), replace the first command with `sh "$frontend/build-sdl.sh" /path/to/AbyssME-0.8.0-beta.1-platform-sources.zip`. This verifies the ZIP digest, extracts only the SDL subtree and supplies an empty RPM template in the temporary copy for CMake. Preparing the full module still requires the checkout and official release resources.

Before replacing `android-sdl/libSDL2.so`, the script checks the ARM64 ELF type, SONAME, every load segment, revision string and JNI exports. With `--sdl-lib`, preparation repeats those checks and verifies the patched Java files and the core's SDL imports using the NDK's `llvm-readelf` or host `readelf`. Without the flag, preparation always stages the official library. Use the same library for linking and staging.

The [RC 15 server rebuild](../../docs/checks/2027-01-01-iphone-gles20.md) and
[signed APK checks](../../docs/checks/2027-01-01-rc15-candidates.md) cover
the selected pair on Retroid. ELF alignment alone cannot establish runtime
compatibility on a 16 KiB page device.

### Offline source and asset preparation

Use the [offline tool](offline.py) when the reviewed platform inputs and
Beta 1 source supplement are already available. The archive omits two
text files used by Rust at compile time. Obtain
[touchHLE_apps/README.txt](https://github.com/touchHLE/touchHLE/blob/8eb3418b3343bc1e3d1a330b55cb1d708a015721/touchHLE_apps/README.txt)
and [touchHLE_options.txt](https://github.com/touchHLE/touchHLE/blob/8eb3418b3343bc1e3d1a330b55cb1d708a015721/touchHLE_options.txt)
from that revision in a separate directory `templates` with both relative
paths intact. The restorer checks their hashes, applies the engine
patches above and copies the Android host. For this archive it also
[guards the OpenAL example helper](openal-archive.patch) with the existing
examples option. The archive omits those example sources. The optional Boost archive comes from the
[locked Symbian bundle](../symbian/source-lock.json). Without it, provide
the headers separately as above.

Use absolute paths. Choose an unused checkout, a fresh Cargo work directory
and a new candidate directory. Run the build steps on the builder with the
required NDK, CMake, Rust targets and the [locked Cargo archives](../../docs/checks/2026-12-30-iphone-cargo.md).
Prepare the Cargo home at its final location inside the builder. Its directory
sources contain absolute paths. The unfiltered metadata query also checks
the dependencies seen by the upstream license generator.

```sh
set -eu
frontend="$PWD/engines/iphone"
probe="$PWD/tools/iphone-probe"
python3 -B "$frontend/offline.py" restore "$beta1_sources" "$templates" "$checkout" --boost "$boost_zip"
python3 -B "$frontend/offline.py" check "$inputs" "$inputs_sha256" "$checkout"
python3 -B "$probe/cargo_graph.py" "$checkout" "$cargo_archives" "$cargo_work"
(
    cd "$checkout" || exit 1
    set -eu
    unset CARGO_TARGET_DIR
    export CARGO_HOME="$cargo_work/cargo-home"
    export JOBS=1 CMAKE_BUILD_PARALLEL_LEVEL=1 CARGO_BUILD_JOBS=1 CARGO_NET_OFFLINE=true
    cargo metadata --frozen --format-version 1 > "$cargo_work/notice-metadata.json"
    sh "$frontend/build-sdl.sh" "$beta1_sources"
    sh "$frontend/build-core.sh"
)
python3 -B "$frontend/offline.py" stage "$inputs" "$inputs_sha256" "$checkout" "$candidate/build/iphone"
```

The [Linux link probe](tests/check_link.py) exercises the final Rust linker
options with a small host library. Check both Android libraries in the stage
and verify the final APK separately. See the [OpenAL and link checks](../../docs/checks/2026-12-30-iphone-audio-build.md).

The check compares the reviewed resources, Java files, notices and
default options before native compilation. The stage command verifies
the two fresh libraries and writes an isolated tree. Keep the build log,
the two extra source files, all source pins and the original supplement
including the GNU guest sources. Repack only after reviewing the new
libraries, source coverage and notices. The [host record](../../docs/checks/2026-12-30-iphone-offline.md)
lists what was exercised and what still requires the builder.

### Optional native credits for the 16 KiB candidate

After restoring the checkout, use the [credit helper](../../tools/iphone-probe/credits.py)
from the project root with Python 3.11 or newer. Choose a fresh directory
under the ignored `build/` tree, separate from the checkout and the stage.
Creating this two-file bundle needs only the original SDL and OpenAL texts
and their [existing pins](../../tools/iphone-probe/notice-inputs.sha256).
No Cargo resolution or native build is needed.

```sh
umask 077
credits="$PWD/build/iphone-16k-credits"
python3 -B tools/iphone-probe/credits.py create "$checkout" "$credits"
python3 -B tools/iphone-probe/credits.py verify "$checkout" "$credits"
```

Open `SDL-yuv2rgb.txt` and `OpenAL-Soft-BSD-3Clause.txt` directly in that
private directory. Both commands print the SHA-256 and destination archive
path for each file. The helper checks the original bytes, including line
endings, and refuses to overwrite an existing directory.

Keep the [verified bundle](../../docs/checks/2026-12-30-iphone-credits.md)
outside `build/iphone` and leave its contents unchanged. After reviewing a
real rebuild and its sources, use `--iphone-credits` with `--iphone-candidate`
to include five notices in a new private platform pair. Use the locked
historical archives, a reviewed board kit and a fresh output path.

```sh
python3 -B tools/remote-build/prepare_platform.py \
    --archives "$history" --boards "$board_kit" \
    --iphone-candidate "$candidate/build/iphone" "$checkout" "$boost_zip" "$cargo_archives" \
    --iphone-credits "$credits" "$new_pair"
```

The [assembler](../../tools/remote-build/iphone_candidate.py) checks the two
bundle files against the checkout. It also [extracts](../../tools/iphone-probe/bindings_notices.py)
`Khronos-GL-registry.txt`, `gl-rs-2015.txt` and `gl-rs-2015-2016.txt` from
`khronos_api-3.1.0.crate` and `gl_generator-0.14.0.crate` in `$cargo_archives`.
Do not add any files to the stage or supply the three extracts in the bundle.

All five additions go under `build/iphone/assets/licenses/iphone/` in the
input ZIP. The source ZIP includes both helpers and the notice pin list
under `supplements/iphone-16k/tools/iphone-probe/` alongside the existing
recipe. The assembler verifies both ZIPs against the recorded paths and hashes.
Omitting `--iphone-credits` preserves the original candidate inventory.
The [five-credit fixture check](../../docs/checks/2026-12-30-iphone-five.md)
covers archive contents. In **About → Licenses**, scroll past the app icon credit
to see the additional texts when packaged. A [private Android check](../../docs/checks/2026-12-30-iphone-dialog.md)
used the real dialogs and these five files. Verify the final assembled APK
and its corresponding sources separately before distribution.

### Source and compatibility checks

The staging tool compares the guest libraries, fonts, notices and source manifests in the upstream APK with all 28 entries in the pinned Git directories. For the GNU guest libraries, run `bash engines/iphone/prepare-guest-sources.sh /path/to/release-sources` to produce the Apple source archives and checksums identified by touchHLE. The Android host, modified touchHLE/SDL code and other native dependencies still belong in the corresponding-source package for the final APK.

To build the guest compatibility check, run `sh tests/build.sh /path/to/touchHLE /path/to/common-3.0.sdk /tmp/Compatibility.ipa` from this directory and import the IPA. The guest writes a pass or a failing source line to its touchHLE log. [Android ARM64 check](../../docs/checks/2026-12-02-iphone-compatibility.md)

## Community compatibility leads (2026-12-03)

AbyssME Beta 4 uses the v0.3.0 base and local patches listed above. The following are source-level leads from the community for future game reports. None were incorporated into Beta 4.

| Suggested project | What to compare |
| --- | --- |
| [HyperHLE](https://github.com/HyperHLE/HyperHLE/tree/e8fd37b5937391d018bce2855a88f5ba95abe5cf) and [HyperHLE-Reborn](https://github.com/KlugKlugTG/HyperHLE-Reborn/commit/4e8066db3ac735d9e4edd2ebf0c7b7829e6b0a82) | HyperHLE directs readers to Reborn. Its Green Lantern work includes diagnostic frames. Compare the actual rendering changes against the same edition of the game. |
| [XaView fork](https://github.com/XaViewDnK/touchHLE-XaView-fork/commit/cd1afa989730696fbcc98f1f78b770616457faa1) | The inspected revision changes CADisplayLink. Compare callback timing against the AbyssME guest animation test when investigating a timing report. |
| [RadekHLE ARM64 derivative](https://github.com/KlugKlugTG/RadekHLE-arm64/commit/71e3c4bdf8b5545443b6917bd80cefedcd81d196) | The suggested RadekParek/RadekHLE URL returned HTTP 404. This separate accessible derivative documents an ARM64 Android build. Its build script alone establishes no game compatibility improvement. |
| [UFtouchHLE, now PomeHLE](https://github.com/shawnw67/PomeHLE/commit/e0f923a63562886b993346b789759f2c15da4546) | The Red Alert music fix touches AudioFile and AudioQueue, which AbyssME also patches. Compare the audio format and test decoded samples before adopting the change. |
| [MoleWorld 5.5.0 offline](https://github.com/moleworld-dev/MoleWorld-5.5.0-touchHLE-offline/tree/2d910e3da1182d254b56c64b6f53c36edc0ab0b3) | Title-specific offline restoration and input handling. Keep game-specific behaviour scoped to the matching title. |
