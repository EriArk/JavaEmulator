# Standalone Tiger Game.com, 29 December 2026

**Local debug source and Linux checks.** Shelf 43 is the eighth shelf in the
standalone handheld module. It adds one candidate for
[component replacement #161](https://github.com/EriArk/JavaEmulator/issues/161)
and the original Game.com part of [#93](https://github.com/EriArk/JavaEmulator/issues/93).
No Pocket Pro profile was added.

| Local replacement module | Existing tester shelves |
| --- | --- |
| Handhelds | GameKing, Hartung Game Master, Epoch Game Pocket Computer, Microvision, Brick Game, Tiger LCD, Tiger R-Zone, Tiger Game.com |
| GP32, MRE, bada and PicoSystem | GamePark GP32, MediaTek MRE, Samsung bada, Pimoroni PicoSystem |
| SAMD21 boards | Gamebuino META, Tiny Arcade |

The [earlier modules](2026-12-26-portable-packaging.md), [Sharp LCD
extension](2026-12-29-tiger-portable.md), [two SAMD21
modules](2026-12-29-samd21-portable.md) and Game.com cover 14 of the 31
shelves outside the recorded 59-platform public ARM64 selection. Seventeen
remain outside this group. The recorded ARMv7 selection is two. Neither
the release configuration nor a live release listing was checked for a new
publication. No new public package was made.

## Components and media

The [input list](../../engines/gameking/portable/inputs.sha256) adds six
files from [Cub Spiele.Com at ea2af5b](https://github.com/ONLYUSEmeFEET/cubspielecom-libretro/tree/ea2af5b1506df4ffd1fdbb64c74fe70e7fb7b7db).
They are the [BSD-3-Clause license](https://github.com/ONLYUSEmeFEET/cubspielecom-libretro/blob/ea2af5b1506df4ffd1fdbb64c74fe70e7fb7b7db/LICENSE),
`sm8521.c`, `sm8521.h`, `sm8521_ops.inc`, `audio.c` and `audio.h`.
The combined notice includes the upstream terms for AJ Ryan, Wilbert Pol,
Robbbert and MAMEdev. The [photo credit](../../engines/gameking/bridge/src/portable/assets/licenses/gameking-art.txt)
identifies [Evan-Amos's public-domain photograph](https://commons.wikimedia.org/wiki/File:Tiger-Game-Com-FL.jpg).
The standalone core omits the shared private MAME binary, upstream libretro
frontend, ZIP loader, LCD filters, examples, firmware and cartridges.

The [GPL-3.0-only adapter](../../engines/gameking/portable/gamecom.cpp)
reads the user's 4 KiB `internal.bin` and 256 KiB `external.bin` without
patching them. It accepts an empty console or either slot, mirrors the
smaller power-of-two images and maps a 1792 KiB image after the missing
256 KiB bank range. It converts the 200 × 160 LCD to four shades and
resamples the upstream 44.1 kHz audio for the shared 48 kHz stereo frontend.
The [Android host](../../engines/gameking/host/io/github/eriark/abyssme/gameking/GameComActivity.java)
uses the existing button IDs, 13 × 10 pen matrix and second-slot picker.
File manager filters include `.tgc` and `.TGC` in both manifests.

The [importer](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/GameComMedia.java)
checks ZIP directory sizes and handles one level of nested collections.
Two reproduced errors were a BIN cartridge hidden behind a text member
and a deflated 123-byte `internal.bin` accepted as firmware. Both cases now
pass. The streaming fallback for incomplete ZIP directories still checks
complete members during import.

Battery data is 8192 bytes in `gamecom.sram`. Dirty writes use a temporary
file and rename. A shortened existing file prevents startup and stays intact.
The first card's data directory holds its single-slot session. Selecting a
second card uses `pairs/<second-card-id>/` for both battery and checkpoint.
A portable checkpoint in `slot.pocketstate` checks the firmware, ordered
cartridge bytes, model and state checksum before restoring CPU data. Host
audio buffers are reset on restore. A combined build keeps a legacy-only
session on MAME. A portable-only build leaves `slot.gamekingstate` in place.
No MAME state or battery conversion was attempted.

## Checks on Linux

- Incrementally compiled the changed C and C++ units and linked them with
  existing host objects for the other handhelds. The [synthetic program](../../tools/gameking-probe/test_gamecom.py)
  executed code from both firmware regions and both cartridges. It rendered
  the two expected bytes 27 and 228 on the LCD, checked 12 key lines and
  the opposite corners of the pen matrix, and produced matching stereo
  channels with samples from −32767 to 27977. It covered 32, 256, 512,
  1024, 1792 and 2048 KiB cartridges, empty and reversed slots, battery
  restart, incorrect lengths, changed firmware and cartridges, corrupt
  state and invalid counters with a recomputed checksum. The same run
  passed ASan and UBSan on the changed units with leak checks disabled.
- [Shared host regressions](../../tools/gameking-probe/test.py) passed for
  the two GameKing models, Hartung, Epoch, both Microvision CPUs, Brick
  Game and four Sharp configurations. No external games were passed in.
- The [JNI tests](../../engines/gameking/tests/io/github/eriark/abyssme/gameking/PortableCoreTest.java)
  ran with JDK 17, Android stand-ins and `-Xcheck:jni`. Five JUnit cases
  reported success in each of the portable, combined and MAME selections.
  The MAME-only selection skips native portable cases by assumption.
  All eleven host JNI exports matched the package inventory.
- A separate local harness exercised the real managed library, importer,
  activity and host JNI with Android services stubbed. A ZIP with generated
  system images, a TGC and a nested BIN yielded three cards. Reimport
  kept those cards. The test selected a pair, changed active slot with A,
  queued and released quick taps on both corners, paused, saved, restarted,
  restored, detached slot two and booted the system card. It checked pair
  and single-card battery isolation and preserved a legacy state marker.
- [Archive tests](../../app/src/test/java/ru/playsoftware/j2meloader/catalog/GameComMediaTest.java),
  extension checks, shelf tests and local provider probes passed 12 cases
  per configuration with neither flag, each flag alone and both flags.
  [Packaging](../../tools/test_portable_cores.py) passed 11 fixture tests,
  [catalogue](../../tools/test_platform_catalogue.py) six and
  [kit handling](../../tools/remote-build/test_portable_kit.py) two.
  The isolated package check pins the sticker and rejects known firmware
  filenames, TGC files, state files and Game.com battery files.

## Local preparation and remaining checks

The previous 123-file input set was rejected. The new local kit restored
129 verified upstream files and three RP2040 companions to an empty
directory. Offline preparation of the 24 handheld inputs reproduced the
notice and checked the artwork pins. The local evidence and input archives
are under `build/gamecom-check/` and `build/gamecom-check/verified-inputs/`.

| Input | SHA-256 |
| --- | --- |
| `portable-sources.zip` | `76a12f0d93ed9bac5c5804b4a0753225e960086def540ff5bf69cc29a102999a` |
| `portable-kit.zip` | `867094e36667b84a8f458bc4365fd12d841bb919db8a3f9728f3a2c32c55c98a` |
| `gameking-portable.txt` | `b5fda60be64b472e7673dd85c64368f25058a2c24067ee3f1c4352c02503fb87` |

No original system images or cartridges were available for this pass.
The [November Retroid checks](2026-11-28-gamecom.md) apply to the private
MAME build only. Android compilation, merged package inspection, review
of the exact source and binary distribution, and physical acceptance remain
open. No APK, server run, installation, signing or publication was performed.

Next use the [maintainer workflow](../REMOTE_BUILDS.md) and lawfully
available original files. Verify the existing Retroid installation and
saves after an in-place combined update. Test the system desktop, both
slots, artwork capture, direct touch and controller zones, audio,
Show FPS, lifecycle transitions and cold restore on the standalone core.
