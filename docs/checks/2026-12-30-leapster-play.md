# Leapster and Leapster 2 video DMA across mirrored RAM, 30 December 2026

Local Linux x86-64 host check for #95 and #161 on the shared `main` checkout. The baseline [portable board](2026-12-29-leapster-portable.md) at `90266da9` maps a 64 MiB RAM window onto 2 MiB on Original and 16 MiB on Second. The CPU could read two consecutive words across a mirror boundary. DMA command `0x1b` required a single host pointer for both words and stopped the frame with `LeapsterFault::Transfer`.

[io.cpp](../../engines/gameking/portable/leapster/io.cpp) now checks the entire source against the RAM window and the destination against VRAM, charges the full transfer once and copies the remaining bytes from the start of RAM when necessary. The 64 KiB VRAM limit allows at most one mirror crossing. The public API, RAM mapping, checkpoint layout, version and battery files are unchanged.

## Generated input and observations

The [focused probe](../../tools/leapster-probe/check.cpp) builds both images from [the repository ARC generator](../../tools/leapster-probe/program.h). It adds a timer handler to the generated system program and uses the existing moving cursor and looping waveform cartridge. All generated media and states stayed under ignored `build/continuation-leapster/`. No network, third-party test input, player file or real firmware was used.

1. With no buttons pressed, the guest copies eight RGB332 pixels ending exactly at the first mirror boundary, then the probe saves frame 1.
2. Up + A shifts the source by one word to `0x3c1ffffc` on Original or `0x3cfffffc` on Second. Before the fix both stopped at `PC=400003a0 op=1e0073c0` with fault 3 in frame 2. After the fix the second word matches the CPU read of the mirrored button pins. The cursor moves from row 80 to row 77 and turns blue. Releasing the buttons turns it white in frame 3. Both stereo channels match and the positive peak is 2,016.
3. B requests eight bytes from `0x3ffffffc` across the end of the RAM window. Both corrected boards reject this with `Transfer`, retain all eight previous strip pixels and keep the completed frame count at three.

Each corrected board loaded the corresponding pre-fix frame 1 state in a fresh process. Immediate resave and an independent frame 1 capture from a fresh start both matched the old bytes exactly. Fresh start and restore produced the same CRC32 values over each complete 160 × 160 XRGB8888 buffer and 800 stereo pairs.

| Model | Board state bytes | Up + A video / audio | Release video / audio |
| --- | ---: | --- | --- |
| Original | 2,324,372 | `a82e93c5` / `19c5db3e` | `c4f02b12` / `dd1d2cce` |
| Second | 17,004,436 | `29c7e486` / `19c5db3e` | `45195c51` / `dd1d2cce` |

## Focused reproduction

Run from the repository root in Bash on this workstation. GCC 13.3.0 compiled only the probe and the two versions of the I/O unit. The unchanged objects come from the preceding standalone host check. The local helper supplies zlib paths, the common lock, nice 18 and short thermal bursts. The two baseline assertions are expected after the state files are written.

```bash
set -e
ulimit -c 0
p=engines/gameking/portable
cache=build/continuation-leapster/test
o=$(mktemp -d build/continuation-leapster/play-XXXXXXXX)
mkdir "$o"/{before-data,after-data}
short_probe() {
    d=build/continuation-1229
    source "$d/environment"
    python3 -B "$d/gentle.py" "$@"
}
flags=(-std=c++17 -O0 -Wall -Wextra -Wpedantic -Werror -I"$p")
short_probe git show "90266da9:$p/leapster/io.cpp" > "$o/old-io.cpp"
short_probe g++ "${flags[@]}" -I"$p/leapster" -c "$o/old-io.cpp" -o "$o/before-io.o"
short_probe g++ "${flags[@]}" -c "$p/leapster/io.cpp" -o "$o/after-io.o"
short_probe g++ "${flags[@]}" -c tools/leapster-probe/check.cpp -o "$o/check.o"
for version in before after; do
    short_probe g++ "$o/check.o" "$o/$version-io.o" \
        "$cache"/{audio,cpu,flash,storage,leapster,components}.o -lz -o "$o/$version"
done
for model in dma-original dma-second; do
    if short_probe env --chdir="$o/before-data" ../before create "$model" 2>"$o/$model.log"; then
        exit 1
    fi
    grep -F 'Fault 3 PC=400003a0 op=1e0073c0' "$o/$model.log"
    short_probe env --chdir="$o/before-data" ../after replay "$model"
    short_probe env --chdir="$o/after-data" ../after create "$model"
    short_probe cmp "$o/before-data/$model.state" "$o/after-data/$model.state"
done
```

Coverage is limited to these two board models, generated programs, injected buttons and board checkpoints with volatile storage. The checks omit CIP3, Connected, persistent saves, older private formats, the outer player slot, JNI, Android, Retroid, visible Show FPS, physical controls, audible output and real games. No full suite, package, live issue or release check ran.
