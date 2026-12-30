# Thumby and PicoSystem resource audit, 30 December 2026

Local Linux source check on `main` at `30f3e831` with the working tree changes
to the [audit](../../tools/resource-audit/audit.py) and its
[board tests](../../tools/resource-audit/test_board_assets.py). No application
or build recipe changes.

The original audit stopped at `engines/thumby/bridge/build.gradle#rp2040/thumby.rom`.
The [bridge](../../engines/thumby/bridge/build.gradle) prefixes each guest
name with `rp2040/`. Its public list contains `thumby.rom` and
`guest-source.zip`. The joint preview adds `guest.rom`. The firmware and
notice use direct includes from a different staging directory. The audit
checks these Sync inputs separately from the preBuild file guards.

| Shelf | Archive v26 asset | Declared bytes | Optional library override |
| --- | --- | ---: | --- |
| 30 | `rp2040/thumby.rom` | 16384 | `thumby/system/bootrom.bin` |
| 30 | `thumby/firmware/micropython.uf2` | 648192 | `thumby/system/emulator-firmware.uf2` |
| 69 | `rp2040/guest.rom` | 16384 | `picosystem/system/bootrom.bin` |

Compared the [catalogue](../../archive/packages/baseline.json) with staging,
the [Thumby dependency list](../../engines/thumby/prepare.py) and player paths.
Digest references came from the [Thumby boot record](2026-12-10-rp2040.md),
[firmware record](2026-12-10-thumby-firmware.md) and
[PicoSystem pin](../../engines/boards/kit.py). Checked the declared license
strings and source URLs. Local Git revision `eef4c641` contains both referenced
engine trees and the corresponding output names.

## Results and reproduction

All 17 tests passed. The six board tests include 47 rejected in-memory edits
to names, paths, ownership, sizes, digests, provenance and source selections.
One case changed the copied UF2 while keeping the separate preBuild check.
The unmodified catalogue and routes passed both CLI modes with 126 routes
on 90 shelves, six plans separate and 16 shared setup entries including
TI-Nspire 89. The two reports agreed on the fingerprint of 224 text inputs,
`78026b2c0cc598acabbe3222d56e70756edc1ae80fc91d0b36dac439ca95c40f`.

Run from the repository root on the maintainer host, one command at a time.
The local wrapper shares the CPU lock and runs short bursts at nice level 18.

```sh
d=build/continuation-1229
source "$d/environment"
python3 -B "$d/gentle.py" python3 -B -m unittest discover -s tools/resource-audit -p 'test_*.py'
python3 -B "$d/gentle.py" python3 -B tools/resource-audit/audit.py --show 30 31 32 69 89
python3 -B "$d/gentle.py" python3 -B tools/resource-audit/audit.py --json
git show eef4c641:engines/rp2040-boot/stage.py
git show eef4c641:engines/thumby/firmware/build.sh
```

The checks recognize the reviewed source expressions. Changes to those
expressions or catalogue pins require review. No downloads, Gradle execution,
APK or binary inspection, signature verification, live release check or
device run. Actual packaged bytes, boot, mixed overrides, save reuse and
the remaining [lifecycle checks](../PLATFORM_ISSUES.md#checking-a-platform-with-a-real-game)
remain unverified here.
