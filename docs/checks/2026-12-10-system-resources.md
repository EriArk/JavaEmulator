# Platform system files and Gamate cartridge boot

The [inventory](../catalogue/system-resources.tsv) gives the runtime dependency and a source or verification record for each of the 90 tester shelves and six planned platforms. Join numeric IDs to the [public manifests](../catalogue/published.json) for the public editions. Run `python3 tools/platform_catalogue.py` to check coverage and references. The public ARM64 and ARMv7 manifests contain 59 and two shelves respectively.

Individual file provenance, distribution permissions, remaining firmware replacements and signed package delivery are tracked in [#185](https://github.com/EriArk/JavaEmulator/issues/185) and [#183](https://github.com/EriArk/JavaEmulator/issues/183).

## Retroid Pocket Classic

Updated the existing combined tester in place. The installed APK SHA-256 was `6384a2eb0bf9a641d2c222f1e79c772ed163485efd6ac34b680124a6772b0f8b`. All eight Android library-tab tests passed. The existing game files remained installed and eleven sampled saves retained their hashes. This build was installed locally.

The [Gamate bootstrap](../../engines/gamate/boot/cartridge.s) initializes the cartridge bus and dispatches interrupts according to the cartridge ABI. It assembles to 4096 bytes with SHA-256 `d1690924125b7732481902b4ffe8bd9a114f4f086cba567840e5fd4611692eb0`. References include the [cc65 cartridge header](https://github.com/cc65/cc65/blob/master/libsrc/gamate/header.s) and [Gamate definitions](https://github.com/cc65/cc65/blob/master/include/gamate.h).

Ran the [fixture test](../../engines/gamate/tests/boot.c) on the host and on Retroid with the packaged native core. Each run supplied input over 780 emulated frames. Counts exclude the first 301 frames. Audio counts nonzero stereo samples with the speaker muted.

| Cartridge | Boot path | Changing frames | Nonzero samples |
| --- | --- | ---: | ---: |
| XGomoku | Built-in | 26 | 33,142 |
| X-T-Rex | Built-in | 150 | 6,720 |
| Brick Blaster | UMC BIOS | 78 | 354,623 |

For each homebrew game, reopening the cartridge and restoring its checkpoint reproduced the next video frame and PCM bytes exactly. Loading the same checkpoint with the factory BIOS was rejected. In the Android app, XGomoku reached the board and accepted a move with the factory BIOS temporarily removed. Brick Blaster reached the prompt to import a 4 KiB factory BIOS. Restored the original BIOS and verified its digest.

## Other firmware sources

P/ECE's system-files action opens the publisher's download page or the local importer. The examined PieceSystem 1.20 updater was 1,089,378 bytes with SHA-256 `ef75353156686a66b2c2690656a84d2ce80d4b49e563ac5c283727931252aa3e`. Distribution still goes through the publisher. [Aquaplus downloads](https://aquaplus.jp/piece/dl/index.html)

Original Thumby and PicoSystem still require a suitable RP2040 boot ROM for native firmware. Upstream excludes two math assembly files from its top-level BSD grant. Their separate terms and matching source need review before shipping a particular image. [RP2040 license](https://github.com/raspberrypi/pico-bootrom-rp2040/blob/master/LICENSE.TXT) · [Qfplib author’s distribution](https://www.quinapalus.com/qfplib-m0-full.html)

The [subsequent RP2040 check](2026-12-10-rp2040.md) replaced the manual boot ROM requirement in the local tester.
