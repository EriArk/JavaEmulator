# WinCE ARM data preloads, 30 December 2026

**Local Linux x86-64 check for #161, Pocket PC and Gizmondo.** A guest copying
the last word of a buffer could stop on a preload past its end or branch to
the value of a byte inside the buffer. The pinned ARM9 decoder routed ARM
`PLD` to the byte load handler with PC as the destination. The
[WinCE adapter](../../engines/wince-portable/sky.c) now consumes one instruction
for an immediate or shifted register preload without touching guest memory.
The upstream header and the Rust ABI are unchanged.

## Before and after

The [generated ARM guest](../../tools/wince-probe/probe.rs) starts at
`0x11500` with R0 pointing to the final word at `0x12ffc` and R2 set to 4.
Both old profiles stopped at the first hint with `BadMemory` for one byte
at `0x1300c`. Both updated profiles stepped through all four hints with
CPSR unchanged at `0xa0000010`, copied `0x11223344` to `0x12380` and reached
the exit hook at `0xf000ff00`.

For the individual comparisons, place each word separately at `0x11500`
in an RX page, map one RW page at `0x12000`, write `0xa5` at `0x12fec` and
call `wce_run` with the registers above, budget 1 and timeout 0. The local
LLVM 20 ARM disassembler confirmed the four PLD encodings.

| ARM words | Cached CPU | Updated CPU |
| --- | --- | --- |
| `f5d0f010`, `f7d0f102` (+16) | Read fault at `0x1300c` | ARM PC `0x11504` |
| `f550f010`, `f750f102` (−16) | Thumb PC `0xa4` | ARM PC `0x11504` |
| `e5d03010`, `e7503102` (LDRB) | Read fault, then R3 = `0xa5` in the separate mapped case | Same results |

Both updated probes rejected `f750f112` with bit 4 set in the register
form. Existing ARM/Thumb, import, stack, page and CPU isolation checks passed.
Pocket PC also passed code publication and Reborn passed protection, unmap
and the slice timeout check.

## Offline reproduction

Used GCC 13.3.0 and rustc 1.91.1 with the [29 December cache](2026-12-29-wince-portable.md).
The 9 overlay and 3 probe inputs per profile matched their SHA-256 manifests.
Regenerating the two Rust contracts from them matched the cached copies.
The SkyEmu header and MIT license passed the pinned verifier. Local outputs
are under `build/continuation-wince/execution-1230-OcfbS6`. The cached archive
SHA-256 was `e69560f42e636a3fa2dc6d276843c2b124367ffe4b5ea11a136b9a44ea2f9439`.

Run in Bash from the project root with the same cache. Each before run
should exit 101 on the first preload. Each after run should exit 0.

```sh
d=build/continuation-1229
source "$d/environment"
wince_short() {
    python3 -B "$d/gentle.py" "$@"
}
W=build/continuation-wince
B="$W/check-yem_crcn"
D=$(mktemp -d "$W/execution-XXXXXX")
export ABYSSME_SKYEMU_SOURCES="$B/native/sky"
wince_short python3 -B engines/arm/sky/prepare.py "$D/sky"
wince_short cc -std=c11 -fPIC -fwrapv -pthread -Wall -Wextra -Werror -Wno-unused-function \
    -isystem "$D/sky/src" -c engines/wince-portable/sky.c -o "$D/sky.o"
wince_short ar rcs "$D/libwince_sky.a" "$D/sky.o"
for p in pc giz
do
    mkdir "$D/$p"
    cp "$B/$p/contract.rs" engines/wince-portable/sky.rs tools/wince-probe/probe.rs "$D/$p/"
    flags=(--cfg 'feature="sky"')
    if [[ $p == giz ]]
    then
        flags+=(--cfg 'feature="sky-reborn"')
    fi
    for stage in before after
    do
        native="$D"
        [[ $stage == before ]] && native="$B/native"
        wince_short "$W/tool/bin/rustc" --edition=2021 -Ccodegen-units=1 -Clinker-features=-lld \
            -Dwarnings -Adead_code -Lnative="$native" "${flags[@]}" "$D/$p/probe.rs" -o "$D/$stage-$p"
        wince_short "$D/$stage-$p"
    done
done
```

This used generated instructions and the small CPU contracts with stand-ins
for unrelated kernel and dispatcher state. No game, PE loader, full Cargo
build, Android package, device, FPS or release check ran. Cache timing,
real-game impact and distribution readiness remain unverified.
