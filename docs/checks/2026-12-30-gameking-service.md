# GameKing GM-218 sample rates and ADPCM decoding with generated tables

30 December 2026 · #94 and #161 · local Linux x86-64 · shared `main` at
`7df02126400d`. Follow-up to [sound requests](2026-12-30-gameking-mix.md)
and [DAC timing](2026-12-30-gameking-audio.md).

**All seven rates matched the generated DAC test. Game audio remains open.**
The [new header](../../engines/gameking/portable/gm218_adpcm.h) is used only
by the [host probe](../../tools/gameking-probe/test-gameking-service.cpp).
The running board, launcher, input, save layout and build selection are unchanged.

## Author evidence

I read only two new files from Inufuto's public `inufuto/Cate_examples`
repository at `fd08c61be8122dd0d157599f63c3b9d1f3c914ba`. The GitHub file
IDs and locally computed Git blob IDs agreed with the cached tree for
both `gameking/aerial` and `gameking/antiair`.

| Author file under `gameking/antiair` | Git blob | SHA-256 |
| --- | --- | --- |
| [Adpcm.csx](https://github.com/inufuto/Cate_examples/blob/fd08c61be8122dd0d157599f63c3b9d1f3c914ba/gameking/antiair/Adpcm.csx#L1-L6) | `858adefc7e5308962612763b2024f221f8e0929e` | `774ab5034043b1966d2963a80ce18625a2237702a6c5bd267d95c7071c331ebd` |
| [EncodeWav.csx](https://github.com/inufuto/Cate_examples/blob/fd08c61be8122dd0d157599f63c3b9d1f3c914ba/gameking/antiair/EncodeWav.csx#L1-L11) | `f99306521ab6c7aac6bcc2f123aada80569e53e2` | `bf07f7efca7bf742c77b290b9cba21ea9acae241e2a9f65eb4b82e8b8c3bf4c7` |

The encoder's frequency labels are approximate. Its [rate calculation](https://github.com/inufuto/Cate_examples/blob/fd08c61be8122dd0d157599f63c3b9d1f3c914ba/gameking/antiair/Adpcm.csx#L41-L57)
gives a period of `256 × (8 − index)` CPU cycles at 6 MHz for command
$44 indices 0 through 6. The [Aerial makefile](https://github.com/inufuto/Cate_examples/blob/fd08c61be8122dd0d157599f63c3b9d1f3c914ba/gameking/aerial/makefile#L17-L18)
uses index 3 (4,687.5 Hz). The [AntiAir makefile](https://github.com/inufuto/Cate_examples/blob/fd08c61be8122dd0d157599f63c3b9d1f3c914ba/gameking/antiair/makefile#L17-L18)
uses 4 (5,859.375 Hz). Both match the indices in the earlier trace.

The [author's decoder](https://github.com/inufuto/Cate_examples/blob/fd08c61be8122dd0d157599f63c3b9d1f3c914ba/gameking/antiair/Adpcm.csx#L59-L88)
starts each sound at level and row zero, consumes the low nibble first,
applies a signed distance and clamps to −128 through 127. The whole
four-bit code selects a change of row, bounded to rows 0 through 31.
The [raw preview](https://github.com/inufuto/Cate_examples/blob/fd08c61be8122dd0d157599f63c3b9d1f3c914ba/gameking/antiair/Adpcm.csx#L285-L296)
has two samples per byte. The [table writer](https://github.com/inufuto/Cate_examples/blob/fd08c61be8122dd0d157599f63c3b9d1f3c914ba/gameking/antiair/MakeSoundRom.csx#L12-L18)
describes one extra low nibble from the zero pad after the payload.
The new decoder targets that padded form and returns `2 × length + 1`
samples for a [payload of 1 through 65,535 bytes](https://github.com/inufuto/Cate_examples/blob/fd08c61be8122dd0d157599f63c3b9d1f3c914ba/gameking/antiair/MakeSoundRom.csx#L81-L82).

The author attributes the magnitude and index tables to GM-218 firmware.
I found no reuse license in the two scripts or a license file at the
repository root. I read the scripts as format references only and kept
them in ignored scratch storage. No upstream code, tables or samples were
incorporated. The independent implementation requires explicit magnitudes
and signed changes in whole rows. It supplies no defaults.

## Generated checks

All 256 single-byte payloads matched hand-derived expectations for synthetic
tables. The test also checked a sign-dependent row change, both predictor
limits, both row limits, the maximum length and rejection of missing data,
nonzero padding, empty or oversized payloads, short output and invalid rates.

The host decoded 799 samples across seven generated sounds. A small generated
65C02 program read the resulting signed samples on DAC interrupts and wrote
them to $14. The test uses PWM mode $01 at CPU/2 to produce the specified
periods. This choice does not establish the firmware's control register.
The expected waveform was calculated separately from the repeating levels
6, 1, −5, 0 and a final held 1. The timer starts at cycle 20 in this CPU
adapter. Interrupt entry and the indexed load add 11 cycles to each write.

| $44 index | Cycles per sample | Samples including pad |
| ---: | ---: | ---: |
| 0 | 2,048 | 57 |
| 1 | 1,792 | 65 |
| 2 | 1,536 | 77 |
| 3 | 1,280 | 93 |
| 4 | 1,024 | 117 |
| 5 | 768 | 157 |
| 6 | 512 | 233 |

All **11,200 stereo pairs** matched over two frames per rate. Each frame-one
v1 slot (43,232 bytes) loaded and resaved byte for byte after close and reopen
in the same process. All seven second frames (5,600 pairs) and final states
matched on replay. These slots contain the generated DAC program's progress.
Decoding finished on the host before each launch.

The next step is an independently documented or explicitly permitted basis
for the real tables and reference output. Channel mixing, repeat handling,
busy flags and stop behavior need separate evidence before implementing
the service. No firmware, game, player save, GM-220, speaker, hardware,
controller, JNI, Android, Show FPS, upgrade, packaging or release check.

## Reproduction

Run in Bash from the checkout root. The test uses the previous
[local Linux library](2026-12-30-gameking-mix.md#reproduction), SHA-256
`030cb1e8de9acbdee60f95b7a3ff174c9ca037f27fff0aef661f282817f9b5e7`.
Only the probe needs compiling. It takes a fresh absolute directory and
generates all inputs. The author scripts are unnecessary for the test.

```bash
set -euo pipefail
umask 077
ulimit -c 0
d=build/continuation-1229
source "$d/environment"
o="$PWD/build/continuation-gameking-service"
mkdir -p "$o"
run=$(mktemp -d "$o/check.XXXXXX")
export TMPDIR="$run"
a="$PWD/build/continuation-gameking-mix"
p=engines/gameking/portable
probe=tools/gameking-probe/test-gameking-service.cpp
python3 -B "$d/gentle.py" sha256sum -c "$a/candidate.sha256"
python3 -B "$d/gentle.py" g++ -std=c++17 -O0 -Wall -Wextra -Werror -Wpedantic \
    -I"$p" "$probe" -L"$a" -Wl,-rpath,"$a" -labyssgameking_portable -o "$run/service"
python3 -B "$d/gentle.py" "$run/service" "$run" | tee "$run/result.log"
```

The local record under `build/continuation-gameking-service/` includes
`check.xZ7IhN/result.log`, `host.log`, `verify.log` and `metadata.log`.
To recheck the two reference files against the cached tree offline, use
the same shell and the ignored copies in that directory.

```bash
export GIT_ALLOW_PROTOCOL= GIT_NO_LAZY_FETCH=1
pin=fd08c61be8122dd0d157599f63c3b9d1f3c914ba
python3 -B "$d/gentle.py" bash -euc '
    cd build/pocket-review/Cate_examples
    for name in Adpcm.csx EncodeWav.csx; do
        blob=$(git hash-object --no-filters "$1/$name")
        for title in aerial antiair; do
            test "$blob" = "$(git rev-parse "$2:gameking/$title/$name")"
        done
        sha256sum "$1/$name"
    done
' _ "$o" "$pin"
```
