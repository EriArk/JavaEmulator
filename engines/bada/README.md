# Samsung bada Marmalade games

The optional private ARM64 module opens original ZIP, ZIP-based OAP and RAR packages with an S3E game in the Data directory and bada application manifests in Info. It reads the manifest title and icon, keeps a game-specific save directory and uses the common game screen, settings, controller touch zones and frame counter. The S3E runner uses an offscreen EGL surface for the guest. Android receives completed frames over a pipe. Games do not need a Samsung SDK, firmware or network connection. The importer recognizes an ARM32 executable and matching Info directory in native OSP packages and explains the missing engine. [Separate Badanaut device evaluation](../../docs/checks/2026-11-30-badanaut.md).

## Preparing the private build

Use the maintainer build server for native compilation. The tested inputs were the [VectorVita host](https://github.com/PKpro4/VectorVita/tree/1dae909981e56839afe3a56f16271f4f58771b47), [miniaudio 0.11.23](https://github.com/mackron/miniaudio/tree/f40cf03f80cdb7e741d43e53b7e706e8c1394bcf) and the existing BREW libarchive and unarr build. Supply the archive headers, their ARM64 static libraries and miniaudio.h in one include directory.

Use the aarch64 Termux packages for CPython 3.14.10-1, Unicorn 2.1.4 and Capstone 5.0.9. Extract their shared-library dependencies into the same prefix, preserving their SONAMEs. The staging script lists the library names. Its runtime argument holds bin/python3.14, lib/python3.14, the native libraries in lib, and the Python packages unicorn 2.1.4 and capstone 5.0.6 in mod. Use the original Python sources for these two bindings. Omit desktop native libraries, site-packages and tests when preparing the private prefix. Retain the extracted Android packages' share/doc directory for their notices.

```sh
bash engines/bada/build-native.sh engines/bada /path/to/include /path/to/native-output
python3 engines/bada/stage-runtime.py /path/to/runtime /path/to/VectorVita/tools/emu_boot.py \
    /path/to/native-output build/bada --termux-docs /path/to/termux/share/doc \
    --rar-notices build/brew/assets/licenses/brew
```

Enable the module with `-PbadaProbe=true` in the private ARM64 debug build. The interpreter, libraries and game packages stay outside Git. Keep the same application ID and signing key when updating the Retroid. See the [device report](../../docs/checks/2026-11-30-bada.md) for tested games and outstanding work.
