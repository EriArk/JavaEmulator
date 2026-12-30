# Dock Push on the portable WinCE hosts, 30 December 2026

Local Linux x86-64 work for #66, #84 and #161, started on shared `main`
at `bbe14fd86c58`. No change to the public selection or the private CPU
builds. The [November Pocket PC](2026-11-21-pocketpc.md) and
[Gizmondo](2026-11-21-gizmondo.md) device results belong to other engines.

With the ARM key return fixed, Dock Push cleared its three boards in
**3, 9 and 10 moves** and looped to board 1 on both host paths. Before
the fix the game never moved. This covers a source port on Pocket PC
and a reduced Reborn check with a stand-in display.

## Edition and coverage

The title is [Dock Push](../../archive/games/dock-push/game.c), the
AbyssME contributors' [MIT](../../archive/games/dock-push/LICENSE)
homebrew for Gamebuino META. The [original edition](../../archive/games/EDITION_SOURCES.md)
has no separate version number. This is a new local WinCE port. It does
not demonstrate compatibility with a historical Pocket PC or Gizmondo title.

The [previous local search](2026-12-30-wince-guest.md#why-an-internal-guest)
found no authorized game for either profile. A follow-up checked filenames
and 440 ZIP directories in selected local continuation, board, engine
review, portable and sample trees. The only CAB name found was a libarchive
test seed. This was a limited name search. Seventeen large ZIPs and one
unreadable ZIP were skipped. A generic executable name or a nested archive
could conceal another candidate. No commercial guest, personal library,
firmware, external service or download was used.

[The guest builder](../../tools/wince-probe/dock/game.py) checks and copies
`game.c` (SHA-256 `e75436efb86a0545ee973ef5c3b7f9a7463b0656da1cdf4abed1dae25309de55`),
`draw.h`, the original edge detector and both MIT notices. The replacement
[board driver](../../tools/wince-probe/dock/gapi.h) opens GAPI, queries
the key table and linear RGB565 display, polls six keys through coredll
and draws the original 80 × 64 playfield at 2×. Clang's struct copy uses
a local byte loop. The guest has no SDK, external CRT, audio, save service
or test-specific branches in the game rules.

The [linker script](../../tools/wince-probe/dock/game.ld) places the ARM
entry at `0x11000`, IAT at `0x13080` and zero-initialized data at `0x14000`.
The resulting fixed-base ARM PE32 has subsystem 9, two sections and seven
imports by name. Both runs use the same 3,584-byte `DockPush.exe`, SHA-256
`90fd0695cd02a47a0e1139b0cdeee6ba8db2d61121236154746bf6dadf8cf387`.

## Input failure

The [host probe](../../tools/wince-probe/dock/play.rs) checked 336 polls
per profile. Each returned the requested state in bit 15, yet all 56 calls
to `GXEndDraw` showed the same opening screen. Pocket PC's framebuffer
counter stayed at 1. The first Right press should have advanced the move
counter from 00 to 01. The first mismatch was at (144, 4) in the crop.
Both 2,293,760-byte RGB565 streams had SHA-256
`139282085c4abbc880cdabfcc1691addc9d0517cb6267f522d3a6837c93c0171`.

Windows CE 5.0 documents a signed `SHORT` result for
[GetAsyncKeyState](https://learn.microsoft.com/en-us/previous-versions/windows/embedded/ms929204%28v%3Dmsdn.10%29)
and [GetKeyState](https://learn.microsoft.com/en-us/previous-versions/windows/embedded/aa453132%28v%3Dmsdn.10%29).
The [AAPCS32 result rule](https://github.com/ARM-software/abi-aa/blob/main/aapcs32/aapcs32.rst#result-return)
extends such a result to a word in R0. The instructions below establish
what this guest actually expects. Other historical compilers were not tested.

The guest declares a signed 16-bit return and tests it against zero.
LLVM 17 disassembly of the PE shows `blx r1` at `0x1113c`, `cmn r0, #1`
at `0x11140` and conditional loads followed by `orrle` at `0x11150`.
This checks the sign of the entire register. PocketHLE passed a positive
`0x00008000` or `0x00008001` through to R0. The
[portable overlay](../../engines/wince-portable/prepare.py) sign-extends
the result of `coredll.dll!GetAsyncKeyState` and `GetKeyState` at the ARM
return boundary. The handlers keep their original key flags and press
history. The guest calls only the asynchronous API.

### Return-value controls

The generated helper was byte-identical in both overlays. Four
[focused tests](../../tools/wince-probe/dock/returns.rs) passed with
`sky` and four without it, using the cached Pocket PC public types.
Each configuration covered all 65,536 low words for both names and
their resolved ordinal equivalents (262,144 comparisons), plus 32
controls. In particular zero, `1` (only the low press-history bit set)
and `0x7fff` remained unchanged. SkyEmu produced `0xffff8000`
and `0xffff8001` from `0x8000` and `0x8001`. Without the feature both
original words survived. Unresolved ordinals, a different DLL, another
function, an overriding friendly name, full words, register pairs and
control flow stayed intact.

The ordinal tests provide the friendly names for 826 and 860 directly.
They exercise neither ordinal lookup nor a particular OS image. The plain
test disables the conversion in isolation. It does not run a second CPU.

## Observed play

[The route](../../tools/wince-probe/dock/route.py) specifies positions and
move counts by hand. The references use the original [opening](../../archive/games/dock-push/frames/01.png)
and [solved](../../archive/games/dock-push/frames/02.png) captures, converted
to RGB565. Frames 0 and 10 matched those entire captures. For the other
frames the checker uses their tiles and captions with the cartridge's
digit glyphs. It compares all 20,480 pixels in every 160 × 128 game crop.
The host also checks the black margins on the 240 × 320 and 320 × 240
screens. Tile numbers are row × 10 + column, both starting at one.

| Frame | Action | Board | Moves | Player / crate | Crop SHA-256 prefix |
| ---: | --- | ---: | ---: | --- | --- |
| 0 | Start | 1 | 0 | 22 / 23 | `3c5f725ef4f8db27` |
| 1–3 | Right, hold, release | 1 | 1 | 23 / 24 | `e85243cf90de2fa8` |
| 4 | B resets the board | 1 | 0 | 22 / 23 | `3c5f725ef4f8db27` |
| 10 | Third push docks the crate | 1 | 3 | 25 / 26 | `e684361332ef19ba` |
| 11 | A while still holding Right | 2 | 0 | 12 / 22 | `e8bdc163b444f9cd` |
| 29 | Push down, walk around, push right to dock | 2 | 9 | 46 / 47 | `fcac3c0cf091b74f` |
| 31–33 | Fresh A and Right together, hold, release | 3 | 1 | 32 / 33 | `63b7d13a1650c3de` |
| 36 | Wall at 35 prevents another push | 3 | 2 | 33 / 34 | `4b4a5be58646e130` |
| 52 | Push up and right to dock | 3 | 10 | 15 / 16 | `d99c73a86b222e58` |
| 54–55 | A, then release | 1 | 0 | 22 / 23 | `3c5f725ef4f8db27` |

Each updated run completed 452 calls including 336 key polls and 56
presents. The 56-byte input stream had SHA-256
`14a4d803f96ba0d660d6bbf999c7e553b9da09fd358b0f005169ae8350731aad`.
Both captured game crops matched byte for byte across the sequence, SHA-256
`ed918d66cbffac42766ec55b56f9c4a2fc36997bf3a8da02291ff88294d6793b`.
There were 27 changes including the first picture, matching the Pocket PC
framebuffer counter. This counter does not measure frame rate.

## What ran

The [host preparation](../../tools/wince-probe/dock/host.py) verifies
the source fragments against the [manifest](../../engines/wince-portable/sources.sha256).
Both profiles use the cached `pocket-pe` loader, `pocket-cpu/sky`, upstream
`CallCtx` and a focused dispatcher which checks the DLL, symbol, IAT
target and call order. No full WinCeDispatcher or Emulator was built.

* **Pocket PC 0.3.2** (`25d13039d8f0ad3755b441215745a53e382edb1b`).
  The existing Linux kernel supplies `Process::map_into`, stack, import
  installation, framebuffer, state and clock. All six GAPI handlers
  and `GetAsyncKeyState` use the pinned Rust bodies. The old run used
  the cached main loop. A standalone attempt to compile a whole updated
  kernel rlib reached the short job limit (exit 75). The focused check
  compiles the generated `run_main_loop`, `run_main_loop_with_hook`,
  Thumb-entry decision and framebuffer sync bodies against that same
  cache. It uses the actual new dispatch expression. No frame hook is set.
* **Gizmondo, PocketHLE Reborn 0.4.9** (`d243f1da20c5e4b382b2b2cc84af5d832f9b60ba`).
  The [reduced host](../../tools/wince-probe/dock/reborn.rs) uses
  Reborn's PE reader, CPU, hook installer, key list and press history.
  `GXOpenInput`, `GXGetDefaultKeys`, `GXGetDisplayProperties` and
  `GetAsyncKeyState` use its handler bodies. The probe maps the sections,
  binds imports, drives the loop, supplies a small kernel state and
  substitutes linear memory for `GXOpenDisplay`, `GXBeginDraw` and
  `GXEndDraw`. It calls the generated return helper itself. Reborn's
  full kernel, dynamic import path, display readback and pacing remain
  unexecuted.

Both hosts inject only key transitions into the pending queue, with
Return mapped through the GAPI action-key helper and APP2 delivered as
`0xc2` while the game polls `0xd2`. The host stops at the last present.
This exercises no window message pump, physical keys, controller mapping,
stylus, save, cold restore, real-time cadence or Show FPS. Neither a
device nor Android packaging, installation, a release or live issue
state was checked.

The later [whole-kernel type check](2026-12-30-wince-kernel.md)
passed for Pocket PC. Reborn lacked the complete set of compiled
dependencies for that check.

## Offline reproduction

Used Python 3.12.3, Pillow 10.2.0, the [cached Clang and LLD 17.0.6](2026-12-30-gp32-gpem.md#offline-reproduction)
and [rustc 1.91.1, ed61e7d7e](2026-12-29-wince-portable.md#generated-pe-execution).
The rlib suffixes below identify this specific Linux cache. Both CPU
rlibs contained an older `sky.o`. In scratch copies only, the probe
used the [30 December object](2026-12-30-wince-guest.md#offline-reproduction)
for both the baseline and updated runs. Its SHA-256 was
`3d4366c45b4bd23b5ee680d269dd8135f57ac9937860eef0464c817d606bb61f`.
The link maps selected those copies. No Cargo invocation was needed.

Run in Bash at the checkout root with those local inputs. Each `dock_leaf`
uses the workstation's shared short-job limit. Use a fresh output directory.

```bash
set -eo pipefail
d=build/continuation-1229
source "$d/environment"
umask 077
mkdir -p "$d/wince-title"
D=$(mktemp -d "$PWD/$d/wince-title/repro-XXXXXX")
W="$PWD/build/continuation-wince"
T="$PWD/tools/wince-probe/dock"
deps="$W/target/debug/deps"
pkg="$PWD/build/wave-review/pkg/usr"
export TMPDIR="$D" RAYON_NUM_THREADS=1
dock_leaf() { python3 -B "$d/gentle.py" taskset -c 6 "$@"; }
dock_leaf env LD_LIBRARY_PATH="$pkg/lib/x86_64-linux-gnu" python3 -B "$T/game.py" \
    "$D/game" --clang "$pkg/bin/clang-17" --lld "$pkg/bin/ld.lld-17"
dock_leaf python3 -B "$T/route.py" --inputs "$D/keys.bin"
obj="$d/wince-guest/after/sky.o"
echo "3d4366c45b4bd23b5ee680d269dd8135f57ac9937860eef0464c817d606bb61f  $obj" | dock_leaf sha256sum -c -
for suffix in 8b30499c4f60398b 5935e4edcb78f70c; do
    lib=libpocket_cpu-$suffix.rlib
    dock_leaf cp "$deps/$lib" "$D/$lib"
    dock_leaf ar r "$D/$lib" "$obj"
done

dock_play() {
    local profile="$1" dest="$D/$2-$1" cpu pe
    local args=() flags=()
    if [[ $2 == old ]]; then args+=(--baseline); fi
    if [[ $profile == pc ]]; then
        cpu=8b30499c4f60398b
        pe=87e233eec1d39892
        flags+=(--extern pocket_kernel="$deps/libpocket_kernel-f28f782f4da83eb9.rlib")
    else
        cpu=5935e4edcb78f70c
        pe=68b4441627e454a0
        flags+=(--cfg reborn)
    fi
    dock_leaf python3 -B "$T/host.py" "$profile" "$W/src/$profile" "$dest" "${args[@]}"
    dock_leaf "$W/tool/bin/rustc" --edition=2021 -Ccodegen-units=1 -Clinker-features=-lld \
        --cfg 'feature="sky"' -Dwarnings -Adead_code -Ldependency="$deps" "${flags[@]}" \
        --extern log="$deps/liblog-ccda2b9b3215e984.rlib" \
        --extern anyhow="$deps/libanyhow-7980b3f5546a5f78.rlib" \
        --extern pocket_cpu="$D/libpocket_cpu-$cpu.rlib" \
        --extern pocket_pe="$deps/libpocket_pe-$pe.rlib" \
        -Clink-arg="-Wl,-Map=$dest/link.map" "$dest/play.rs" -o "$dest/play"
    dock_leaf "$dest/play" "$D/game/DockPush.exe" "$D/keys.bin" "$dest.rgb"
    if [[ $2 == old ]]; then
        echo "139282085c4abbc880cdabfcc1691addc9d0517cb6267f522d3a6837c93c0171  $dest.rgb" | dock_leaf sha256sum -c -
    else
        dock_leaf python3 -B "$T/route.py" --verify "$dest.rgb"
    fi
}
for p in pc giz; do
    dock_play "$p" old
    dock_play "$p" loop
done
```

Run the result checks with the same variables and generated sources.

```bash
for p in pc giz; do
    dock_leaf sed -n '/^fn arm_key_result(/,/^}/p' \
        "$D/loop-$p/overlay/crates/pocket-kernel/src/lib.rs" > "$D/result-$p.rs"
done
dock_leaf cmp "$D/result-pc.rs" "$D/result-giz.rs"
dock_leaf cat "$T/returns.rs" "$D/result-pc.rs" > "$D/returns.rs"
for mode in sky plain; do
    flags=()
    if [[ $mode == sky ]]; then flags+=(--cfg 'feature="sky"'); fi
    dock_leaf "$W/tool/bin/rustc" --test --edition=2021 -Ccodegen-units=1 -Clinker-features=-lld \
        -Dwarnings -Ldependency="$deps" "${flags[@]}" \
        --extern pocket_kernel="$deps/libpocket_kernel-f28f782f4da83eb9.rlib" \
        --extern pocket_pe="$deps/libpocket_pe-87e233eec1d39892.rlib" \
        "$D/returns.rs" -o "$D/returns-$mode"
    dock_leaf "$D/returns-$mode" --test-threads=1
done
```

Private evidence is under `build/continuation-1229/wince-title/`. Inventory
counts are in `continuation.log` and `collections.log`. See `cache.log`,
`relink.log`, `image.log`, `disasm.txt`, `base-compare.log`, the
`loop-{pc,giz}/link.map` files, `loop-{pc,giz}-{run,frames}.log` and
`returns-{sky,plain}.log`. The first baseline runs used the old kernel
and direct Reborn return before the equivalent `--baseline` option was
added. `final.log` records the comparison of the baseline handler bodies
and the two pairs of captures. Generated executables, copies of upstream
code and raw captures stay outside the repository's tracked files.
