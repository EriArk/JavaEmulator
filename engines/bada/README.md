# Samsung bada on shelf 67

The optional private ARM64 module opens original ZIP, ZIP-based OAP and RAR packages with an S3E game in the Data directory and bada application manifests in Info. It reads the manifest title and icon, keeps a game-specific save directory and uses the common game screen, settings, controller touch zones and frame counter. The S3E runner uses an offscreen EGL surface for the guest. Android receives completed frames over a pipe. Games do not need a Samsung SDK, firmware or network connection. The default importer recognizes an ARM32 executable and matching Info directory in native OSP packages and explains the missing engine. [Separate Badanaut device evaluation](../../docs/checks/2026-11-30-badanaut.md).

## Standalone OSP debug player

Choose `-PbadaProbe=true -PbadaCore=osp` for an OSP-only debug build. It requires the ARM64 OSP library and notice. `-PbadaCore=both` adds those to the existing private player. The default `marmalade` configuration is unchanged. All three use shelf 67. A package containing Data/*.s3e and the matching manifests keeps the Marmalade route and ID even if an ARM executable is present. Only the private player includes RAR support.

The OSP option handles a narrow set of ARM32 shared objects with `OspMain`, an exported application lifecycle and a single worker. Supply a ZIP or OAP containing `Bin/<name>.exe`, the matching `Info` and optional `Res` directories. The executable and resources are staged in a private temporary session. Writable files remain under `bada/data/<card ID>`. Use the game's own save menu. The optional **Type text** action sends printable ASCII where the application exports the supported keyboard queue. The screen is fixed at 800×480. Audio and general OSP compatibility remain open.

On Linux with a C++20 compiler, Dynarmic development files, EGL, GLES 2, zlib, Clang and LLD, run the host checks from the repository root.

```sh
bash engines/bada/osp/build.sh host
bash tools/bada-probe/fixtures.sh build/bada-osp/samples
python3 -B tools/bada-probe/test.py build/bada-osp/samples
```

Use `ARM_CLANG` and `ARM_LLD` for versioned compiler names. Add `--badadoom /path/to/package-root --captures /private/output` to exercise the exact external release in the [test report](../../docs/checks/2026-12-26-bada-osp.md). Use `--reference` only with matching Mesa rasterization. No game, artwork, SDK or firmware is needed for the synthetic test.

For the pinned build, supply the directory with `11-src_external_dynarmic.zip` and `12-src_external_ext-boost.zip` from the [Symbian source kit](../symbian/source-lock.json). The three verified bada-hle inputs can also be supplied offline under `OSP_HLE_SOURCES`. The [recipe](osp/build.sh) accepts `configure` for a CMake-only check and `host-pinned` for the native desktop probe. On the Linux Android builder, set `ANDROID_NDK_HOME` to the existing NDK 28.2.13676358 and run the following before Gradle.

```sh
BUILD_JOBS=1 bash engines/bada/osp/build.sh android /path/to/symbian-source-archives
```

Place `hard.exe` and `softfp.exe` under `badaFixtures` inside the installed app's external files directory and pass `-e badaFixtures badaFixtures` for the [Android tests](tests/OspPlayerTest.java). Verify the OSP test actually ran. Use only the combined package ID and the existing test key for an in-place Retroid update.

## Preparing the private Marmalade build

Use the maintainer build server for native compilation. The tested inputs were the [VectorVita host](https://github.com/PKpro4/VectorVita/tree/1dae909981e56839afe3a56f16271f4f58771b47), [miniaudio 0.11.23](https://github.com/mackron/miniaudio/tree/f40cf03f80cdb7e741d43e53b7e706e8c1394bcf) and the existing BREW libarchive and unarr build. Supply the archive headers, their ARM64 static libraries and miniaudio.h in one include directory.

Use the aarch64 Termux packages for CPython 3.14.10-1, Unicorn 2.1.4 and Capstone 5.0.9. Extract their shared-library dependencies into the same prefix, preserving their SONAMEs. The staging script lists the library names. Its runtime argument holds bin/python3.14, lib/python3.14, the native libraries in lib, and the Python packages unicorn 2.1.4 and capstone 5.0.6 in mod. Use the original Python sources for these two bindings. Omit desktop native libraries, site-packages and tests when preparing the private prefix. Retain the extracted Android packages' share/doc directory for their notices.

```sh
bash engines/bada/build-native.sh engines/bada /path/to/include /path/to/native-output
python3 engines/bada/stage-runtime.py /path/to/runtime /path/to/VectorVita/tools/emu_boot.py \
    /path/to/native-output build/bada --termux-docs /path/to/termux/share/doc \
    --rar-notices build/brew/assets/licenses/brew
```

Enable the module with `-PbadaProbe=true` in the private ARM64 debug build. The interpreter, libraries and game packages stay outside Git. Keep the same application ID and signing key when updating the Retroid. See the [device report](../../docs/checks/2026-11-30-bada.md) for tested games and outstanding work.
