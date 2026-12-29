# Isolated replacement cores, 26 December 2026

**Local, unreleased.** Five native modules target nine tester shelves covered by the [component work](https://github.com/EriArk/JavaEmulator/issues/161) and the [prior platform audit](2026-12-01-public-platform-audit.md). No release switch was enabled. This is a separate debug configuration, with no automatic installation, signing for production or publication. The [public ARM64 preparation](2026-12-26-platform-restoration.md) has a different input set.

| Selector and inventory | Component evidence | Test boundary |
| --- | --- | --- |
| `picosystemCore=portable`, 92 files | [PicoSystem](2026-12-26-board-runtimes.md#picosystem-replacement). Selected pico-emulator source and MIT license, hardware patch, original controls and artwork. | Four short firmware scenarios on Linux. PiKart ran slowly. The guest ROM and corresponding source are separate kit inputs. |
| `gamekingCore=portable`, 18 files | [GameKing, Game Master, Epoch, Microvision and Brick Game](2026-12-26-standalone-handhelds.md). Selected CPU files, licenses and a pinned LunaSVG archive. Uses five credited stickers and the CC0 software list. | Both GameKings, Game Master and Epoch have synthetic checks. Two GameKing cartridges used a test launcher. Epoch boot and demo checked. Both LCD machines have synthetic coverage only. |
| `gp32Core=portable`, 2 files | [GamePark GP32](2026-12-26-gp32-portable.md). SkyEmu ARM interpreter and MIT license. | Firmware and direct raw GXB paths with Gtris. Legacy states and packaged formats have limits. |
| `mreCore=portable`, 6 files | [MediaTek MRE](2026-12-26-mre-portable.md). Independent VXP loader, SkyEmu, minimp3, glyph source and license texts. | Narrow phone API coverage. External game and application tests on Linux. No general compatibility claim. |
| `badaCore=osp`, 5 entries | [Samsung bada](2026-12-26-bada-osp.md). Three verified bada-hle files, selected Dynarmic ZIP and Boost subset. | BadaDoom reached the first level and reloaded a save on Linux. No guest audio. The Marmalade player remains separate. |

## Input boundaries

The [source verifier](../../tools/portable_cores.py) checks an exact inventory per module. Its ZIP contains upstream inputs under `portable/<module>/`. Retain the matching application source, adapters, patches, generators and artwork credits. Use the [maintainer procedure](../REMOTE_BUILDS.md#isolated-portable-debug-build) to create the builder ZIP. These artifacts are private development inputs.

| Local archive | Entries | SHA-256 |
| --- | ---: | --- |
| `portable-sources.zip` | 123 | `c7c715932639f3d6d3e4b344fdd1b16328cb91cec4443455f8b01a271519a1a2` |
| `portable-kit.zip` | 126 | `d126263acc6a1e18237ce42da8838d313f473073f80ae8cc524d534026820c1b` |

- The extra entries are the two verified RP2040 guest images and the corresponding 40-entry source ZIP used by the shared debug stage. The kit contains no player game, proprietary system file, previous save, MAME aggregate or Handyplay MRE binary.
- The [Dynarmic selector](../../engines/bada/osp/sources.py) verifies the original Symbian input before writing a 528-file ZIP of selected units, headers, build files and licenses. It excludes fmt documentation, bundled web fonts and templates. The derived archive has SHA-256 `23bd61194ff298d33d1b2d43ef86938cb741e36ad15a7aa79f281dc7c27c98ff`. Its 11-prefixed filename is retained inside the dedicated kit. Never substitute this copy in a Symbian distribution.
- [Kit restoration](../../tools/remote-build/portable_kit.py) refuses a mismatched whole-file hash, unreviewed member, missing or changed guest file, unsafe path or existing build directory. Use a clean checkout for each isolated build. The scripts bind offline inputs to the five native builders. They leave the full public and legacy stages separate.

## Host checks

The [module checks](../../engines/handheld/portable.gradle) require an ARM64 shared object per selected module, a matching SONAME, JNI entry points, 16 KiB ELF load alignment, expected system dependencies and exact runtime notices. The final package must retain the checked bytes, GPL text and matching credits. Mixed builds require an explicit private verification mode. A successful isolated check does not audit every dependency in an unrelated APK.

- Freestanding AArch64 test objects with 7, 9, 8, 10 and 6 JNI entry points respectively passed the ELF and archive checks. An unexpected Unicorn dependency and a 4 KiB load alignment failed. The objects had empty method bodies. The real native execution checks are recorded separately above.
- A Groovy harness exercised 12 module choices and five invalid selectors, plus all 31 nonempty combinations of the standalone modules. Each combination selected ARM64 and refused ARMv7. Java stubs exercised eight sets of catalogue flags with six tests each. The public catalogue still reports 59 ARM64 and two ARMv7 shelves, with 90 total in the tester.
- [Packaging tests](../../tools/test_portable_cores.py) check JNI inventories, stale inputs, art, notices, the font license, the Microvision list, guest files, mixed-build exclusions and source ZIP integrity. [Kit tests](../../tools/remote-build/test_portable_kit.py) exercise round trips, input tampering and refusal to overwrite a stage.

## Pending acceptance

The Linux workstation did not have the configured builder or an attached Retroid. The [server script](../../tools/remote-build/build-portable.sh) remains unverified under the actual Android NDK and Gradle. No new APK has been issued. Repeat the checks on real ARM64 binaries. Verify gameplay and lifecycle on the existing combined installation with a library backup, including old saves, controllers, the shared Show FPS overlay, audio and cold starts. Preserve old states alongside incompatible formats. Verify signed outputs and the exact corresponding source before any public inclusion decision.
