# WinCE four-voice PCM mixing, 30 December 2026

**Local Linux x86-64 evidence for #66 and #161.** On both portable CPU
profiles, five loud positive samples became negative before a guest could
submit them to Windows CE. The [WinCE adapter](../../engines/wince-portable/sky.c)
now keeps the full 64-bit accumulator for ARM `SMLALBB`, `SMLALTB`,
`SMLALBT` and `SMLALTT`. All 32 samples matched on each profile.

## Why an internal guest

The [Pocket PC](2026-11-21-pocketpc.md) and [Gizmondo](2026-11-21-gizmondo.md)
game reports cover earlier private engines. Their local evidence directories
were absent here. I found no authorized copy of the original Age of Empires
CAB, the documented Carmageddon beta card or another suitable game in the
checked test and archive game folders, local fixture and sample directories,
WinCE cache or desktop, download and document folders. The two WinCE PEs in
the cache were the [29 December diagnostics](2026-12-29-wince-portable.md).
A wider build-tree search hit the short job limit. This was a targeted
inventory, with no claim about every archive or other storage.

The new [ARM guest](../../tools/wince-probe/probe.rs) isolates a mixer
that needs all four packed halfword combinations. At `0x11000` it reads
four signed PCM16 triangle waves offset by 0, 1, 2 and 4 samples. It
accumulates their products with Q15 gains 32767, 28672, 30720 and 24576
in R5:R4, shifts right 17 places and stores one mono sample per iteration.
It calls a synthetic `coredll.dll!waveOutWrite` slot through the import
table. The probe uses the pinned hook installer and `CallCtx` to check
the arguments, the 32-byte header's pointer and length, the 64-byte PCM
buffer and four guard bytes. It supplies a success return and checks
the exit hook and restored stack pointer. Both pinned coredll sources
register this call. The actual audio handler and playback queue did not run.

## Cause and result

In the [pinned SkyEmu handler](https://github.com/skylersaleh/SkyEmu/blob/c40cef7797143a37ae57dc771cd32899e02191f9/src/arm7.h#L1160-L1198),
inspected locally, the low accumulator word passed through a signed 32-bit
conversion. Its sign extension could overwrite the high word with ones.
For sample 0 the first three products sum to `0x000000009dff0001`. The
fourth should bring this to `0x00000000b5ff0001`. The old path produced
`0xffffffffb5ff0001`. The adapter now combines both words as unsigned,
multiplies the selected signed halves and adds modulo 2⁶⁴. The upstream
header, Rust ABI, source pins and public selection are unchanged.

PocketHLE 0.3.2 (`25d13039`) and Reborn 0.4.9 (`d243f1da`) produced the
same five discrepancies. The other 27 samples matched throughout.

| Sample index | Before | After and reference |
| ---: | ---: | ---: |
| 0 | −9473 | 23295 |
| 1 | −13121 | 19647 |
| 29 | −10177 | 22591 |
| 30 | −8065 | 24703 |
| 31 | −7873 | 24895 |

The Rust reference uses signed 64-bit products and Euclidean division by
131072. A separate Python calculation matched the logged results for
both profiles. SHA-256 of the 32 little-endian signed samples changed from
`93f3e9068859d94edc0bc5449c831ba2d401c0683900b8748ce5bd38c0c00a6b`
to `94b16bc6c8a153a984ea2f315eed772c25067b2060aa8620f7b8d5c18cd8ced1`.

* Both baseline runs exited 101. The mixer and single-step tests failed.
  With word `0xe1454786` and seed `0x1234567880000000`, R5:R4 was
  `0xffffffff40008000` instead of `0x1234567840008000`.
* Both updated runs exited 0 with three tests passed each. Four lane
  combinations and five seeds exercised carry, borrow and wrap. Each of
  the 20 operations was followed by a skipped EQ operation. PC advanced
  four bytes per step and CPSR stayed at `0xa8000010`.
* The third test was added after the baseline. Four neighboring single-result
  multiply encodings retained their expected values. Six invalid forms
  stopped at the original PC with R4 and R5 intact.

## Offline reproduction

Used GCC 13.3.0, rustc 1.91.1 (`ed61e7d7e`) and Python 3.12.3.
The baseline C source was Git blob `d23c2f4095366e71b5ef7c1ad8dca64be9f98a22`.
Its rebuilt archive matched the [previous Thumb check](2026-12-30-wince-runtime.md)
at SHA-256 `ea80e165b4adb99a481bee92f2869cb4bc6a52b9a4ac6c945b546f2944809d6e`.
The new archive was `28330d8b5b94d7b5c54dafc1e332ee702b504148275348cdf32fc709f4f7b03a`.
Both builds verified the local SkyEmu header and MIT license. The nine
overlay inputs and three probe inputs per profile matched the manifests.
The generated Rust contracts matched the previous pair.

Run in Bash from the checkout root with the saved local inputs. The
commands reuse the matching baseline archive and omit the later decode
test only on that baseline. Each compilation and run is a separate leaf.

```sh
d=build/continuation-1229
source "$d/environment"
W=build/continuation-wince
B="$W/runtime-1230-W393GC"
mkdir -p "$d/wince-guest"
D=$(mktemp -d "$d/wince-guest/repro-XXXXXX")
export TMPDIR="$PWD/$D" ABYSSME_SKYEMU_SOURCES="$PWD/$B/sky" RAYON_NUM_THREADS=1
wince_short() { python3 -B "$d/gentle.py" "$@"; }
wince_short python3 -B - "$W" "$B" "$D" <<'PY'
from pathlib import Path
import hashlib, sys
w, b, out = map(Path, sys.argv[1:])
sys.path.insert(0, 'tools/wince-probe')
import run
assert hashlib.sha256((b / 'libwince_sky.a').read_bytes()).hexdigest() == (
    'ea80e165b4adb99a481bee92f2869cb4bc6a52b9a4ac6c945b546f2944809d6e')
for p in ('pc', 'giz'):
    dst = out / p
    extra = run.prepare.inputs(p, w / p, manifest=Path('tools/wince-probe/inputs.sha256'))
    assert 'd.register_handler(dll, "waveOutWrite", wave_out_write);' in extra['crates/pocket-winceapi/src/coredll.rs']
    run.prepare.overlay(p, w / p, dst)
    contract = run.contract(dst, p == 'giz', extra)
    assert contract == (b / p / 'contract.rs').read_text()
    (dst / 'contract.rs').write_text(contract)
    (dst / 'sky.rs').write_bytes((run.ENGINE / 'sky.rs').read_bytes())
PY
wince_short sh engines/wince-portable/build-host.sh "$D/after"
for p in pc giz
do
    cp tools/wince-probe/probe.rs "$D/$p/"
    flags=(--cfg 'feature="sky"')
    if [[ $p == giz ]]; then flags+=(--cfg 'feature="sky-reborn"'); fi
    for stage in before after
    do
        native="$D/after"
        args=()
        if [[ $stage == before ]]; then
            native="$B"
            args=(--skip arm_mixer_decode)
        fi
        wince_short "$W/tool/bin/rustc" --edition=2021 --test -Ccodegen-units=1 \
            -Clinker-features=-lld -Dwarnings -Adead_code -Lnative="$native" \
            "${flags[@]}" "$D/$p/probe.rs" -o "$D/$stage-$p" || break 2
        status=0
        wince_short "$D/$stage-$p" --test-threads=1 --nocapture arm_mixer "${args[@]}" \
            > "$D/$stage-$p.log" 2>&1 || status=$?
        echo "$stage $p exit $status"
        cat "$D/$stage-$p.log"
    done
done
```

The ignored `build/continuation-1229/wince-guest/` contains `inputs.log`,
`baseline.log`, `host.log`, `{before,after}-{pc,giz}.log` and `compare.log`.
Only the focused CPU contracts ran. The probe supplies the memory layout,
import binding and stand-ins for unrelated kernel and dispatcher state.
No game, PE loader, full Cargo build, speaker output, Android package,
device, input, saves, Show FPS or release check. Use of these instructions
by any specific game and actual hardware behavior remain unverified.
