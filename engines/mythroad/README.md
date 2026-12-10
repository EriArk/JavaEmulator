# Mythroad / Sky-Mobi MRP

The optional ARM64 debug module embeds SkyEngine in the shared handheld activity. Open an MRP or import a ZIP containing one outer game and its companion files. The library reads the GBK title from the package. A raw game and its single-file ZIP share an entry. A bundle with companion files retains its own identity. Original directory names under the game are preserved in its guest filesystem. The platform's system-file picker accepts optional MRP plug-ins. Bundled game-specific plug-ins take precedence.

The engine receives phone keys, touchscreen events and remapped controller inputs. Its dirty guest framebuffer feeds the shared FPS display and artwork capture. Android plays stereo PCM through AAudio. Guest files, including in-game saves, live in the game's backup directory. SkyEngine exposes no machine-state serialization or emulation-speed control in this ABI.

## Private build

Download the [v1.2.2 Android ARM64 artifact](https://github.com/open-skyengine/skyengine-flutter/releases/tag/v1.2.2) and the [matching C header](https://github.com/open-skyengine/skyengine-v2/blob/d91245b4c2743dbe539908d4912067f64377b62f/include/skyengine.h). With NDK r28c, run the following from the repository root.

```sh
engines/mythroad/build-native.sh /path/to/skyengine-v1.2.2-arm64-v8a.apk /path/to/skyengine.h
./gradlew -PmythroadProbe=true :app:assembleFdroidDebug
```

The script verifies the upstream APK hash and extracts its standalone engine and two guest fonts. The original Flutter application is not installed. The SkyEngine source is MIT licensed. The upstream binary dependencies and bitmap font rights still need a public distribution review. This build path serves the private combined installation. [Retroid verification](../../docs/checks/2026-11-30-mythroad.md)

## Public ARM64 build

Build 329 uses the pinned SkyEngine sources and locked Rust crates. Set
`ANDROID_NDK_HOME` to NDK r28c and install the Rust `aarch64-linux-android`
target. Use a dedicated SkyEngine source checkout. The build script applies the
AbyssME heap and text compatibility patch there before compiling. Use this source
build for current public and tester APKs. From the repository root run:

```sh
bash engines/mythroad/build-public-core.sh /path/to/skyengine build/mythroad-public
python3 engines/mythroad/build-fonts.py /path/to/unifont-15.1.05.tar.gz build/mythroad-public/assets/mythroad
```

The two Unicode tables use GNU Unifont glyphs. Compile-time registry sources and
their notices accompany the release. The ready-to-use build inputs include the
native libraries, converted fonts and Cargo dependency notices.
