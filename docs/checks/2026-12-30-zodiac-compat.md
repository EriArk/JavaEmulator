# Zodiac game compatibility, 30 December 2026

Local Linux x86-64 checks for #161 and #85, shelf 49. The [standalone runner](../../engines/zodiac/portable/) now answers the periodic battery read used by ScummVM 0.11.1. The previous runner could exit during play or while choosing a save slot.

## Reproduction and fix

The [previous check](2026-12-29-zodiac-portable.md) recorded an unverified live test through a prepared ZIP. I kept the saved host in `build/zodiac-portable/host/` unchanged. Its executable SHA-256 was `35dee25eec387708942439ec25ddaaff4dd87ad2e79a2cc7a4a87474f0fd7b7b`. All run paths below are relative to the ignored directory `build/zodiac-portable/compat-1230/`.

- The prepared ZIP reproduced SHA-256 `aa6986fb182d1c27a05553033ccdb4d94ef16a5e80897d41b458ac2170009136`. The baseline timed out after 15 seconds in the middle of the title transition (`base/title-8x5yudlb/last.png`). With more wall time for host suspension, the same tap reached the skyline at frame 29 (`base/title-rq_0u4co/`).
- In `base/save-_lnwbg3d/`, Fn opened the menu. The saved runner returned an E packet with `Unsupported Zodiac service 1527` after five frames. The [Palm backend](https://github.com/scummvm/scummvm/blob/5d6afdd765c24f58741843c757b9a8752c32f135/backends/platform/PalmOS/Src/be_base.cpp) sets a 15-second interval for the [battery check](https://github.com/scummvm/scummvm/blob/5d6afdd765c24f58741843c757b9a8752c32f135/backends/platform/PalmOS/Src/base_event.cpp). The local SCUMM module calls the stub at offset `0x1dadb0` from `0x1b573c` in the expanded ARMZ. It loads the boot table from r9 minus 8 and calls offset `0x7dc`, entry 503. The runner numbers boot services from 1024.
- The [service](../../engines/zodiac/portable/services.c) reports simulated external power, voltage 400 and thresholds 350 and 330. The values are fixed test defaults. It accepts null output pointers, writes the two 16-bit thresholds and the one-byte connected flag through the guest bus and rejects settings changes and unimplemented extra outputs. It never reads or changes host power settings.
- The [generated ARM guest](../../tools/zodiac-probe/power.s) isolates the same call without a timed wait. The identical `read-power.prc` returned E and status 1 with service 1527 on the saved host, then X and status 0 on the new host. The guest checks the values and adjacent sentinel bytes. The separate set request returned the expected explicit error.

## Inputs

I rechecked the local archives and the SkyEmu pair against the [prior provenance record](2026-12-29-zodiac-portable.md#inputs-and-redistribution-boundary). The [host tests](../../tools/zodiac-probe/check.py) pin the ScummVM 0.11.1 PalmOS Zodiac ZIP and SCUMM module by SHA-256. The [OpenQuest fixture](../../tools/zodiac-probe/openquest.py) pins Michael Sheail's OpenQuest ScummC 0.1.0 archive. The included README grants GPL-2.0-or-later for the game binaries and sources. I checked it and the included licence locally. The port uses the identifier `tentacle` and ScummVM reports an unknown version. Only the three OpenQuest bin files supply game data. The prepared PRC reuses the native module and status bitmaps. The import starts through the host Java scanner, card installer and launch builder.

## Guest execution

- The new executable SHA-256 was `66ff877b04df945bd9ce0503dac4e459d6b5df4d32e57f0bf39d9144c259fd6d`. The staged notice still matched `9edfb6212aabfc5bb8a75c32ceb53e4ff388c210cae640d0f729a820be17dc72`. In `stage/probe-voood2hb/`, `probe.arm` matched the saved `probe-uoichkqr` guest byte for byte. The Java import, card isolation and reimport, both complete 480 by 320 frame comparisons, press and release, pause, resume, PCM, cold preferences, 16 negative cases, damaged preference and rejected firmware argument passed.
- One earlier module run exceeded the four-second wall limit during host throttling. With 120 seconds allowed per command all 16 supported Zodiac modules listed the expected game counts. AGI and SCUMM also returned their versions and configured targets. Segmented Kyra and the 68k launcher still failed as expected.
- In `oq/intro-f8f5c5k9/`, the unmodified test INI started at the title. A pen tap reached the skyline and two Home presses skipped the two cutscenes. The test checked four image regions and reached the interactive office at frame 42. Of 580 stereo PCM blocks, 23 had nonzero samples. An earlier exploratory run reached the office background before its 155-second wall limit expired.
- The [AGI fixture](../../tools/zodiac-probe/agi.py) generated a small v2 script, directory files and two vector pictures. The unchanged `Mods/agi.engine` ran through the host module argument. Its log reported fallback detection, AGI v2.917 and script execution. A pen tap changed the outline from red at frame 2 to green at frame 4. All four edges and the blue interior matched in `stage/agi-d0h6sbdh/`. The 102 PCM blocks were silent. This fixture contains no sound resource and tests neither an existing AGI title nor Java import.

## Save and recovery

With the new build and the same prepared ZIP, the following checks ran in separate processes under `oq/`. They shared one isolated portable card. The test injected touch and key commands through the pipe. The office shortcut and cold load change only the test card's INI.

| Run | Observed result |
| --- | --- |
| `save-snhnvyag` | OpenQuest's `boot_param=1` entered the office. Fn and taps selected Save, slot 1 and Save. The test paused during the write and verified that the save request reported work in progress. After resume the file appeared, with 10,364 compressed bytes and 88,382 expanded bytes, SCVM version 73 and name Save 1. |
| `interrupt-4ywnk1_z`, `interrupt-8dne5648` | The test repeated those inputs and closed the pipe during the pending replacement. Slot 1 stayed byte-identical and the temporary file disappeared in both runs. |
| `load-iruew7gs` | A new process with `save_slot=1` and no room shortcut displayed the office with its command bar. The original slot remained intact. |
| `cabinet-fswfx_ph`, `cabinet-gagjvve_` | Two more cold loads continued play. Taps at (268,225) and (220,138) selected Open and the cabinet. The command changed to Open Cabinet and the character walked over. The open drawer matched at frame 36 both times. Two of 262 PCM blocks in the first run and one of 261 in the second contained nonzero samples. The test checked the command text regions, pixels below the pointer, PCM after the second tap, successful flush and unchanged save bytes. |

The slot SHA-256 was `ac2721fb10726eb5c19dff9c37a4a569b0c130f7c01f98112981e6b362798f3f`. Save sizes and hashes can vary with game timing. Power loss and unrelated filesystem failures were not tested.

The [storage test](../../tools/zodiac-probe/slot.c) previously omitted the last argument of the enumeration call. After that correction `slot-glCcIhHl/` passed replacement on close, case matching, last-entry enumeration, link exclusion, preservation on an oversized write and the empty RAM directory check.

## Repeat on the shared host

Use the local caches recorded on 29 December. Run the commands separately from the repository root, one leaf at a time. The local job controller uses the shared lock, nice 18, starts below 68 °C and suspends at 77 °C. Each invocation has a budget of about 21 seconds of active time. The play limit includes time suspended by that controller. The save, interruption and initial cold load used 180 seconds. The commands allow 480 seconds throughout to cover busy periods. Java uses one active processor and a 160 MiB heap.

```bash
d=build/continuation-1229
source "$d/environment"
export PATH="$PWD/build/arm-review/tools/usr/bin:$PATH"
export ABYSSME_SKYEMU_SOURCES="$PWD/build/arm-review/sky"
ref="$PWD/build/continuation-zodiac"
work=$(mktemp -d "$PWD/build/zodiac-portable/compat-XXXXXXXX")
export ZODIAC_STAGE="$work/stage"
port=engines/zodiac/portable
probe=tools/zodiac-probe

"$d/job" bash "$port/build.sh" host
"$d/job" python3 -B "$probe/check.py" "$ZODIAC_STAGE" --scummvm "$ref/ScummVM.zip" --module-seconds 120
"$d/job" python3 -B "$probe/agi.py" "$ZODIAC_STAGE" --scummvm "$ref/ScummVM.zip" --wall-seconds 480

"$d/job" cc -std=gnu11 -O0 -Wall -Wextra -Werror -I"$port" \
    "$port/storage.c" "$probe/slot.c" -o "$work/slot"
"$d/job" bash -ec 'cd "$(mktemp -d "$1/slot-XXXXXXXX")"; "$1/slot"; test -z "$(ls -A ram)"' _ "$work"

"$d/job" python3 -B "$probe/openquest.py" "$ZODIAC_STAGE" "$work/oq" prepare \
    --scummvm "$ref/ScummVM.zip" --demo "$ref/graphics/ref/openquest.tar.gz"
"$d/job" python3 -B "$probe/openquest.py" "$ZODIAC_STAGE" "$work/oq" intro --wall-seconds 480
"$d/job" python3 -B "$probe/openquest.py" "$ZODIAC_STAGE" "$work/oq" save --wall-seconds 480
"$d/job" python3 -B "$probe/openquest.py" "$ZODIAC_STAGE" "$work/oq" interrupt --wall-seconds 480
"$d/job" python3 -B "$probe/openquest.py" "$ZODIAC_STAGE" "$work/oq" load --wall-seconds 480
"$d/job" python3 -B "$probe/openquest.py" "$ZODIAC_STAGE" "$work/oq" cabinet --wall-seconds 480
```

For a deterministic comparison with the saved runner, use the original host hash above and the generated guest from the new probe. The following assumes a single probe directory in the fresh stage.

```bash
old="$PWD/build/zodiac-portable/host/libzodiac_portable.so"
"$d/job" python3 -B - "$old" "$ZODIAC_STAGE"/probe-*/read-power.prc <<'PY'
from pathlib import Path
import hashlib
import subprocess
import sys
old, guest = map(Path, sys.argv[1:])
assert hashlib.sha256(old.read_bytes()).hexdigest() == '35dee25eec387708942439ec25ddaaff4dd87ad2e79a2cc7a4a87474f0fd7b7b'
for host, status, reply in [
    (old, 1, b'E\x1f\0\0\0Unsupported Zodiac service 1527'),
    (guest.parents[1] / 'host' / old.name, 0, b'X' + bytes(4)),
]:
    r = subprocess.run([host, guest], cwd=guest.parent, stdin=subprocess.DEVNULL, capture_output=True)
    assert (r.returncode, r.stdout) == (status, reply)
    print(host, r.returncode, r.stdout)
PY
```

## Limits

No network, GitHub, APK, Gradle, SDK, Android, Retroid, private runner, user ROM, BIOS or device test. No source pins, notices or package selection changed. All guest archives, saves, build products and captures stay local. No complete-game, physical input, audible playback, Show FPS, performance, upgrade, backup or public release claim. Live release state and the historical private results were not rechecked.
