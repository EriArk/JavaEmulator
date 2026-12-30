# Crazy Cobra V2 in-game exit prompt and cold restore, 30 December 2026

**Linux x86-64 only, #60 and #161.** On level 001, Crazy Cobra resumed
from a checkpoint taken as the quit prompt opened. After cancelling the
prompt I steered down and left and captured a new audio cue. The independent
VM needed no change. The [earlier gameplay probe](../../tools/exen-probe/gameplay.cpp)
tested host suspension and the [end-of-level choice](2026-12-29-exen-runtime.md#what-ran).
Here the guest timer kept running while the prompt was visible.

## What happened on the 132 × 176 LCD

I loaded a disposable copy of the [first pickup slot](2026-12-30-exen-compat.md#host-results)
at 10,912 guest ms. The raw LCD CRC32 was `4d6867b9` and the note was active.
All input went through [Session](../../engines/exen/portable/session.cpp).
Clear is button 2 (guest key −7). I never called `Session::pause`.

| Guest ms | Action or observation |
| ---: | --- |
| 10,912–11,000 | Held Clear for the remaining 88 ms of the tick, then released it. |
| 11,375 | Saved a new EXP2 slot during the opening animation with the note still active. Raw LCD CRC32 `45fe27f8`. |
| 11,500 | The prompt expanded. The last 10,560 nonzero signed samples of the pickup cue were in this block. |
| 11,625–12,625 | Nine successive submissions showed the same quit confirmation, raw CRC32 `3a7d2dd2`. The timer continued at 125 ms and PCM was silent. |
| 12,375–12,500 | Pressed and released Clear again to cancel. |
| 12,750–13,000 | The prompt disappeared. The next update changed 127 pixels in the playfield. |

I identified the question and yes/no choices by comparing the rendered
letter shapes to simple 5 × 7 templates. The functional check was cancellation
and further play. I did not confirm quitting.

## Cold replay and steering

The recording continued in the process that wrote the new slot. A fresh
process loaded it at 11,375 ms. The initial frame, all 16 subsequent ARGB
buffers, clock values, periods, submission flags, 384,000 PCM bytes and
281,977 final VM bytes matched directly. Each submitted frame could be
consumed once. The final state was captured before `Session::stop`.

I then loaded the same slot in a third process. At 13,125 ms I held 8 for
three ticks, released for one and held 4 for three ticks. The first 14
intervals matched the recording byte for byte. At 13,250 ms the two LCDs
differed by 112 pixels. The changed area moved down, then left. At
14,000 ms the game started another melody. Its first four 125 ms blocks
contained 47,034 nonzero signed samples. Only this branch ran to 14,500 ms.

| From 11,375 ms | Submissions | ARGB CRC32 | PCM CRC32 | State CRC32 | Nonzero samples | Peak |
| --- | ---: | --- | --- | --- | ---: | ---: |
| Cancel, no steering | 16 | `746ef1fc` | `f6722611` | `e43cae53` | 10,560 | 8,223 |
| Cold replay | 16 | `746ef1fc` | `f6722611` | `e43cae53` | 10,560 | 8,223 |
| Cold restore and steer | 25 | `c016c903` | `a4ed903c` | `ad3ed479` | 57,594 | 8,223 |

The stream CRCs exclude the initial restored image. Audio is interleaved
signed 16-bit stereo at 48 kHz. State CRCs cover the EXP2 payload.

## Evidence and focused reproduction

Starting main revision `197a06d84248`, portable tree `0a628523cd97`,
GCC 13.3.0, C++20 and zlib 1.3. I checked the owner's EXN and simulator
against the [recorded hashes](2026-12-29-exen-runtime.md#inputs-and-scope)
and local ledger. The simulator supplied data only. The 29 December slot
matched the prior SHA-256 and its EEP1 file matched the 30 December copy.
The slot load restores its own EEPROM on the disposable card. I rechecked
the original pair and inputs afterwards. Relinking the [previous host probe](2026-12-30-exen-followup.md#reproduction)
with the cached objects yielded the identical executable without running it.

Private evidence under `build/continuation-1229/exen-session` includes
`explore/return.log`, `explore/restart.log`, `turn/steer.log`, `check.log`
and `labels.log`. The new 281,981-byte slot has SHA-256
`4989fb48ab649f8a29cc47c85dd45c01a4e8f8f8dafbef175fdf51d71eb124b7`.
The following Bash commands require this workstation's private probe and
cache. Each invocation loads the card's slot first. Numbers count 125 ms
ticks, `m88` advances 88 ms and `+` and `-` press and release a key.

```bash
set -euo pipefail
umask 077
ulimit -c 0
d=build/continuation-1229
source "$d/environment"
out="$d/exen-session"
exen_leaf() { python3 -B "$d/gentle.py" taskset -c 3 "$@"; }
work=$(mktemp -d "$out/recheck.XXXXXXXX")
export TMPDIR="$PWD/$work"
prior=build/continuation-exen/verified/data/cpp/portable
fixture=build/exen-review/files
cache=build/continuation-exen-followup
exen_leaf sha256sum --quiet -c "$out"/{inputs,cache,extra,results}.sha256
exen_leaf c++ -std=c++20 -O0 -fPIC -pthread -Wall -Wextra -Werror -Iengines/exen/portable \
    -c "$out/probe.cpp" -o "$work/probe.o"
exen_leaf c++ -pthread "$work/probe.o" "$cache"/obj/*.o -l:libz.so.1 -o "$work/probe"
mkdir -p "$work"/{explore,turn}/portable
exen_leaf cp "$prior"/{eeprom.bin,slot.exnstate} "$work/explore/portable/"
exen_run() {
    local card=$1
    shift
    exen_leaf "$work/probe" "$fixture/flash/download1.exn" "$work/$card" "$fixture" "$@"
}
exen_run explore +C m88 -C 3 save record 8 +C 1 -C 7
exen_run explore verify 8 +C 1 -C 7
exen_leaf cp "$work/explore/portable"/{eeprom.bin,slot.exnstate} "$work/turn/portable/"
exen_run turn record 8 +C 1 -C 5 +8 3 -8 1 +4 3 -4 4
exen_leaf cp "$out/check.py" "$work/"
exen_leaf python3 -B "$work/check.py"
```

This covers one edition, one LCD and injected keys. No plain seed,
migration, menu route, full level replay, speaker playback, JNI, Android,
device controls, Show FPS, upgrade, release or other game was checked.
The probe, captures and saves remain private. No player or build change.
