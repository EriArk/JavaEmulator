# LeapFrog Didj

The optional Android ARM64 process runs native Didj games with didjemu and Unicorn. It presents the 320 × 240 framebuffer through EGL and gl4es, mixes decoded game audio, and routes the original controls to the shared Android game view. The library keeps each cartridge's writable guest overlay alongside its installed files. The platform uses the shared playtime counter, Show FPS, screen controls and controller profiles.

## Playing

1. In the Didj library choose **Install system files**. Select the original LF1000 firmware LFP containing `erootfs.jffs2`, the Brio LFP and the Base_lib LFP. Add Fonts and any other system packages from the same version. JetPack Heroes uses the original Avatar1 LFP at character selection. Alternatively, import a stock Didj OS FAT16 partition plus the root filesystem LFP, or a prepared ZIP containing both `firmware/rootfs/` and `firmware/os/Base/`.
2. Choose **Add games**. Use an application LFP, the unpacked game directory inside a ZIP, or a FAT cartridge image. The importer reads the game's own metadata and artwork. An extensionless FAT dump can also be named `.didj`. A ZIP may wrap the game LFP or FAT image.
3. Play with the direction pad, A, B and the shoulders. The overlay also provides Home, Pause, Hint and Brightness. The shared Android menu handles controller remapping, display settings and backups. Saving within a game writes its normal Didj data.

## Building

On the Android build server, set `ANDROID_NDK_HOME` to NDK 28.2.13676358 and `DIDJ_SOURCES` to an absolute directory containing the repositories below. Use CMake, Git, patchelf and GNU patch. The script archives each pinned revision into a temporary build directory. Run `engines/didj/build-native.sh`, then add `-PdidjProbe=true` to the combined debug build. The standalone runner uses a private Unicorn SONAME to coexist with other engines.

| Checkout | Source |
| --- | --- |
| didjemu | [vs-sr-dev/didjemu](https://github.com/vs-sr-dev/didjemu) |
| gl4es | [ptitSeb/gl4es](https://github.com/ptitSeb/gl4es) |
| unicorn | [unicorn-engine/unicorn](https://github.com/unicorn-engine/unicorn) |
| ogg, vorbis, theora | [Xiph.Org](https://github.com/xiph) |

The pins and notice copy steps are in [build-native.sh](build-native.sh). Firmware, game assets and compiled binaries are maintainer inputs. [License scope](../../docs/LICENSING.md)

## Source candidate

The private profile above remains the default (`didjCore=unicorn`). The separate
`-PdidjProbe=true -PdidjCore=portable` profile accepts only the interpreter
stage in `build/didj-portable`. It uses the [pinned sources](portable/sources.sha256),
the shared [SkyEmu adapter](../arm/sky/arm.c), an original vector sticker and
the same player-supplied system and game directories. The source recipe
excludes Unicorn and QEMU. See the [host checks and manual server steps](../../docs/checks/2026-12-29-linux-portable.md)
for the synthetic guest and the remaining hardware checks.
