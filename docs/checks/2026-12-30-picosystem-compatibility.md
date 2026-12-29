# PicoSystem colour cartridges on Linux, 30 December 2026

**Local portable core only.** On x86-64 Linux, InkTide and OrbitStop now
display gameplay and respond to injected buttons. The previous host probe
returned zero frames and exit code 6 for both complete scripts. Its SHA-256
was `36708012cb03ad614eceb5783154911db1b971ba66250c399c731adeb3665156`.
The working tree started at `a725e2b55ea3` on main.

## Inputs and fault

The two [existing MIT homebrew editions](../../archive/games/EDITION_SOURCES.md#four-colour-shelves-2026-12-12)
and the [separate GPL-2.0-only guest](../../engines/rp2040-boot/README.md)
matched the [catalogue](../../archive/packages/baseline.json). All inputs
were already local. No game, firmware or upstream source was downloaded.

| Input | SHA-256 |
| --- | --- |
| [InkTide.uf2](../../archive/games/ink-tide/) | `36b0f307570da606680061831d4b3c93bdefbd3bbb113c12d7919c17c955bad0` |
| [OrbitStop.uf2](../../archive/games/orbit-stop/) | `dffaa7351735a171f0937cf920a266251ff4fa86ee8f9a21f33357df968a3645` |
| rp2040/guest.rom | `424025ac8f22c269e77ce60465360df5fa4ae728a2bc49711232c68fd380d750` |

The [cartridge driver](../../archive/games/microkit/colour.h) polls the
PIO0 SM0 transmit FIFO. Its program pulls pairs of RGB444 pixels without
selecting GPIO 7, so the original display hook missed the writes and the
FIFO filled. The [portable adapter](../../engines/picosystem/portable/board.c)
now recognizes the enabled state machine with no output pins and a
`PULL BLOCK` followed by 14 NOPs. It doubles each pixel horizontally.
The guest already repeats rows. This models the display protocol used by
these emulator cartridges. It does not check game names or hashes.

With just that change, OrbitStop showed 01 above 00 at 816 ms. The next
transfer had started overwriting the completed image within the same 16 ms
step. Full windows now swap buffers and partial windows copy only the
visible rectangle. The second 240 × 240 buffer costs 230,400 bytes.

## Observations

| Script | Guest time | Steps with video | Result |
| --- | ---: | ---: | --- |
| [InkTide](../../tools/picosystem-probe/ink-tide.seq) | 880 ms | 18 | Holding Right and A flooded green and selected cyan. A second A advanced the turn count to 02. Left changed the selection and B dealt a different board at 00. |
| [OrbitStop](../../tools/picosystem-probe/orbit-stop.seq) | 1,792 ms | 40 | A scored a hit, moved the target and reversed the cursor. Three misses led to retry. A restored the opening image and three lives. |

All 14 captures were inspected. The 96 and 448 ms InkTide frames matched
both [reference images](../../archive/games/ink-tide/frames/) at every RGB
pixel. OrbitStop showed 00 in both fields at 816 ms and 01 in both at
864 ms. The [capture test](../../tools/picosystem-probe/test-colour.py)
rejected the original blank images and the intermediate mixed frame.
Both final runs passed, including flush and reopen in the same process.
Neither game implements sound or saves. Both had zero PCM changes and
created no `flash.pages`.

The [board test](../../tools/picosystem-probe/test-board.c) passed with
generated Thumb code. It checks FIFO handling, doubled and full-size
RGB444, packed RGB565, SPI borders and clipping, a partial next transfer,
idle steps, keys, timer, ROM flash services and PWM and PIO waveforms.
The [flash test](../../tools/picosystem-probe/test-flash.cpp) separately
passed synthetic page persistence, malformed inputs and failed writes.

## Reproduction

The 92 local upstream files passed `runtime.validate_sources('pico', files)`
against the [existing pin](../../engines/boards/runtime.py). The new patch
passed `git apply --check`. With GCC 13.3.0 the incremental host link reused
the December 26 objects for unchanged units and `machine.cpp`. The cached
sources matched the original patched subset except for the letter case
of two hexadecimal constants in `clocks.h`. The incremental build compiled
the patched `pio.c`, `board.c`, `portable.cpp` and tests under the ignored
`build/continuation-pico/` directory.
The local `build/continuation-1229/job` launcher gated each CPU command
separately under the shared lock at nice 18.

Use a [portable host probe](../../tools/picosystem-probe/README.md#portable-core)
linked with the updated patch, the staged guest and Python with Pillow.
On this workstation the following commands reuse the incremental binaries
and the local thermal gate. The board test source has the standalone link
recipe. The launcher and compiled outputs are local and untracked.

```sh
s=build/continuation-pico
p=tools/picosystem-probe
rom=build/rp2040-boot/assets/rp2040/guest.rom
job=build/continuation-1229/job
out=$(mktemp -d "$s/replay-XXXXXXXX")
mkdir "$out/ink" "$out/orbit"
"$job" "$s/probe" "$rom" archive/games/ink-tide/InkTide.uf2 "$p/ink-tide.seq" "$out/ink"
"$job" "$s/probe" "$rom" archive/games/orbit-stop/OrbitStop.uf2 "$p/orbit-stop.seq" "$out/orbit"
"$job" python3 -B "$p/test-colour.py" "$out/ink" "$out/orbit"
"$job" "$s/test-board"
"$job" "$s/test-flash" "$out/pages"
```

No clean engine rebuild, Android build, device, physical input, Show FPS,
audible playback, real save migration or complete game test. The four
[December 26 game runs](2026-12-26-board-runtimes.md#picosystem-replacement)
were not repeated. Build selection, source pins and notices are unchanged.
No release, publication or live release check.
