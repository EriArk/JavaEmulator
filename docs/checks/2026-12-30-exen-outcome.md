# Crazy Cobra V2 keeps five points after quitting, 30 December 2026

At the level 001 quit prompt, press **4** to select **Yes**, then **5**.
Dismiss the result with **5** to record the score. The game returns to
**New game**. A fresh process with just the resulting EEPROM showed
**Score 5, Level 0** as entry 1 in **Scores → My scores**. This is the
guest's level field. The round ended before the first stage was cleared.

## Starting point

Linux x86-64, independent ExEn player, #60 and #161. The starting main
revision was `aa4496f5cbf0`, portable tree `0a628523cd97`. The host used
the [cached C++ objects](2026-12-30-exen-followup.md#reproduction).
I checked all 12 objects, the 12 corresponding sources and both headers
against the [session run](2026-12-30-exen-session.md#evidence-and-focused-reproduction).

The owner's 100,192-byte plaintext EXN (`CrazyCobra.GameTopLevel`) and
405,504-byte V2 simulator matched the [recorded SHA-256 values](2026-12-29-exen-runtime.md#inputs-and-scope).
Their sizes and Git blob IDs, the local provenance ledger and the native
API notes matched the cached tree at `182627df7ed9`. The ledger lists
15 May 2003 for the simulator. The player read it as data. This is an
offline identity check. It establishes no redistribution rights.

I used a disposable copy of the [opening dialog checkpoint](2026-12-30-exen-session.md)
and its EEP1 file. The 281,981-byte EXP2 and 2,064-byte EEP1 passed their
checksums. The slot's embedded 2,048-byte EEPROM matched the separate
payload byte for byte (CRC32 `294259a9`). Its 300-byte game context starts
at offset 608. No system seed, user save or Handyplay file was needed.

## Which input commits the score

All times are guest milliseconds. I injected keys through
[Session](../../engines/exen/portable/session.cpp) at normal speed, with
125 ms ticks on the 132 × 176 LCD. CRC32 values in the table cover the
raw 32-bit guest LCD on little-endian Linux.

| Time | Input or observation | LCD CRC32 |
| ---: | --- | --- |
| 11,375 | Restored the opening prompt during the first pickup cue. | `45fe27f8` |
| 11,625 | The prompt settled with No selected. | `3a7d2dd2` |
| 12,000–12,125 | Pressed and released 4 (button 6). | `3a7d2dd2` |
| 12,250 | The highlight moved from No to Yes. | `4588dd57` |
| 12,375–12,500 | Pressed and released 5 (button 0). | `4588dd57` |
| 12,625 | The result replaced the field. 21,890 pixels changed. | `2a238ac9` |
| 14,125–14,250 | Pressed and released 5 again. | `2a238ac9` |
| 14,375 | The byte at game context offset +3 changed from 0 to 5. | `2a238ac9` |
| 14,500 | New game appeared with the VM still running. | `6537c559` |

With no direction first, 5 and Select (−8) both resumed play. For each
key the raw LCD CRCs at all 17 samples from 11,375 through 13,375 ms
matched the earlier Clear run. I used that existing trace as the control.
The left selection changed 111 pixels around Yes and 81 around No.
The first 12 audio blocks after confirmation contained 143,022 nonzero
signed samples at 48 kHz stereo. The EEPROM still matched the slot at
14,125 ms. The subsequent change was already on disk before host stop.

## Reading the result

In the initial exploration I saved a test slot at 14,125 ms, resumed it
to dismiss the result and stopped at New game. A fresh process used only
that card's EEP1 file. Keys 5, 8, 5, 5 opened Scores → My scores from
the title. The first row said 5 points and level 0. The font draws zero
and capital O identically, so I checked the digits in the guest dialog
text as well. I compared the raw screen (`fbdbbf9e`) to the earlier
zero-score table (`a08b9805`). Only nine pixels changed, all in the
first score digit at x = 96–100, y = 30–34. From a checkpoint on that
table, Clear twice, 2 and 5 took me back to New game. All 23,232
pixels matched the return from the
quit sequence. I checked the menu letters against the V2 font in memory.

## Starting another round before the cold launch

The [gameplay probe](../../tools/exen-probe/gameplay.cpp) now covers the
whole branch without an intermediate checkpoint. Its `outcome` mode loads
a copy of the [10,912 ms pickup slot](2026-12-30-exen-compat.md#host-results)
and holds Clear for the remaining 88 ms of that tick. It reaches the
same dialog, confirms Yes and compares the live EEPROM with the on-disk
payload immediately after dismissing the result. It then selects New game
and opens level 001 (`2c4893f4` at 16,250 ms). After pressing 2 during
the banner, the field changed from `6a010f72` at 19,250 ms to `1b119878`
at 19,500 ms. The score was still 5. The pickup slot stayed byte-identical.

I copied only `portable/eeprom.bin` after stopping that process. In
`scores`, a new Session checked the saved score at startup and opened
the table. Both the guest dialog text and the rendered screen matched
the earlier reading. The two cold paths finished with identical EEP1
files, including their checksums.

| After host stop | Changed bytes relative to the opening game context | EEPROM payload CRC32 |
| --- | --- | --- |
| Return to New game | +3 from 0 to 5 | `03d3d3a4` |
| Play another round | Above, +288 from 0 to 5 and +289 from 5 to 0 | `a7845bc3` |
| Open My scores in either cold process | Above, +298 from 6 to 7 | `8424b6d4` |

These are cumulative differences. No other record or settings byte
changed in the final images. During the first cold launch, byte +299
went from 1 to 2 on startup and back to 1 when opening My scores.
The table visit can change stored data. Only the displayed score was
verified against a specific byte. No meaning is assigned to the others.

| Focused run | End ms | Intervals | Submissions | ARGB CRC32 | PCM CRC32 | State CRC32 |
| --- | ---: | ---: | ---: | --- | --- | --- |
| `outcome` | 19,625 | 70 | 70 | `a0d29654` | `ffb8eb04` | `c5571b6c` |
| `scores` | 5,875 | 47 | 46 | `2663e80c` | `2298217d` | `82949a4b` |

ARGB covers every sampled interval including a repeated buffer when
the guest made no submission. State covers the EXP2 payload before
`Session::stop`. The two runs exercise different parts of the game.

## Evidence and focused reproduction

GCC 13.3.0, C++20 and zlib 1.3. The [host runner](../../tools/exen-probe/check.sh)
now gives the two modes separate directories. I ran the two modes directly
with the verified cache and checked the runner with `bash -n`. The original
level 002 test card and both external inputs passed the final digest check.

Private files remain under `build/continuation-1229/exen-outcome/`.
`pins.sha256`, `pickup.sha256` and `provenance.log` identify inputs.
`yes.log`, `return.log` and `cold.log` contain the split observations.
`compare.log` covers the controls, `digits.log` the score cells and
`result.log` the final EEP1 differences.
The uninterrupted run and the following cold launch each have a
`.log` summary and a per-tick `.trace`. The zero-score reference was
`build/continuation-exen-play/score/2.rgba`.

Use Bash from this checkout with the existing private inputs and cache.
The following commands run just the new checks. Each command that uses
the shared CPU lock runs separately.

```bash
set -euo pipefail
umask 077
ulimit -c 0
d=build/continuation-1229
source "$d/environment"
root="$d/exen-outcome"
work=$(mktemp -d "$root/recheck.XXXXXXXX")
export TMPDIR="$PWD/$work"
fixture=build/exen-review/files
game="$fixture/flash/download1.exn"
prior=build/continuation-exen/verified/data/cpp/portable
cache=build/continuation-exen-followup
exen_leaf() { python3 -B "$d/gentle.py" taskset -c 3 "$@"; }
exen_leaf sha256sum --quiet -c "$root"/{pins,pickup}.sha256
exen_leaf c++ -std=c++20 -O0 -fPIC -pthread -Wall -Wextra -Werror -Iengines/exen/portable \
    -c tools/exen-probe/gameplay.cpp -o "$work/gameplay.o"
exen_leaf c++ -pthread "$work/gameplay.o" "$cache"/obj/*.o -l:libz.so.1 -o "$work/gameplay"
mkdir -p "$work"/{outcome,scores}/portable
exen_leaf cp "$prior"/{eeprom.bin,slot.exnstate} "$work/outcome/portable/"
exen_leaf env -u EXEN_CAPTURE EXEN_TRACE=1 "$work/gameplay" outcome \
    "$game" "$work/outcome" "$fixture" 2>"$work/outcome.trace"
exen_leaf cp "$work/outcome/portable/eeprom.bin" "$work/scores/portable/"
exen_leaf env -u EXEN_CAPTURE EXEN_TRACE=1 "$work/gameplay" scores \
    "$game" "$work/scores" "$fixture" 2>"$work/scores.trace"
exen_leaf cmp "$prior/slot.exnstate" "$work/outcome/portable/slot.exnstate"
exen_leaf sha256sum --quiet -c "$root"/{pins,pickup}.sha256
```

The next gap is a second qualifying score. Check ordering and ties
after a cold launch with two populated entries. This run covers one
edition, one display and injected keys. No VM change, full suite, full
playthrough, JNI, Android, device input, Show FPS, speaker playback,
upgrade, network access, live release check or publication.
