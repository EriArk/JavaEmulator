# V.Smile Pocket palette access at a 16-bit boundary, 30 December 2026

Local Linux host work on the standalone board for #95 and #161. The
[unSP interpreter](../../engines/gameking/portable/vsmile/cpu.cpp) used a
wide address for `[++r2]` when `r2` was `0xffff`. The register wrapped to
zero but the bus saw cartridge word `0x10000`. This discarded a write to
RAM and fetched a different color on the following read. The interpreter
now wraps the address before the access, at 16 bits for plain indirect
addressing and 22 bits for the DS form. Instruction cost, interfaces and
checkpoint layout are unchanged.

## Generated guest

The [wrap probe](../../tools/vsmile-probe/probe.cpp) extends the existing
[original diagnostic](../../tools/vsmile-probe/program.h) in memory. Its
vertical interrupt reads a green marker through `ds:[++r2]` (`0x92fa`),
then stores and retrieves the sprite color through `[++r2]` (`0xd2da`,
`0x92da`). Each access starts at `r2 = 0xffff`. The guest records the
two plain pointer results and DS in RAM before running the original
movement handler. The probe opens the generated files with
`pocket::vsmile` and uses the actual board frame and checkpoint callbacks.

The addressing reference was the local ISC-licensed veesem copy identified
in the [board notice](../../engines/gameking/portable/vsmile/NOTICE.txt)
and [29 December record](2026-12-29-vsmile-portable.md). In
`src/core/spg200/cpu.h` line 42 the registers are 16 bits. In `cpu.cc`
lines 334–374, case 27 increments the register before using its value and
case 31 also increments DS on wrap. The local `cpu.cc` SHA-256 was
`fd9c547873d94225e4499787d4eb65e22e34a01db54564753f5f00886ccbb96f`.
The upstream revision was not rechecked online. No reference code was
linked and no external program, firmware or cartridge was used.

## Results

The first frame ran without input. The next two held Right, OK and Red
(`0x181`). On frame three the guest saw Red (`0x98`) and OK (`0xa1`)
and advanced the sprite twice in both runs. Both plain increments left
`r2` at zero. The segmented read returned `0x03e0` and DS remained 1.

| Interpreter | RAM word 0 | Pixel (157, 125) | Result |
| --- | --- | --- | --- |
| Original | `0000` | `00ff00` green | Failed the RAM and palette assertion |
| Corrected | `7c00` | `ff0000` red | Passed, 60 red pixels |

The corrected board replayed the next held frame from the frame-three
checkpoint with identical state, 76,800 pixels and 800 stereo pairs.
Two frames with no buttons left `0x7fff` in RAM and a white pixel at
(159, 125). A separate process also loaded the original 32,956-byte
checkpoint from 29 December and matched its saved next frame, stereo
block and state byte for byte. Both corrected checks exited 0.

The local run used `build/continuation-vsmile/play-vAX7YGrK`. The new
inputs matched across both runs. The previous system image, cartridge
and checkpoint matched the earlier record.

| Generated file | SHA-256 |
| --- | --- |
| Both system images | `5e6eb7466bf1c2e38ea09b15802551c6bf506941f5b1efa2efef6704e9ccd56d` |
| `wrap-game.bin` | `00166f568b4c09cbfcb2e0d77727936e0365199a0da30ce4d608df1c12b71255` |
| Previous `game.bin` | `0e375ffe59b9c5a11025f593858c3758edc8eb23872f6fe26bf842a329373427` |
| Previous `saved.state` | `416bb79a89d5faf38d0b569cad6e3c7f1fad50dfa644bde49d410a30083bbc6c` |
| Previous `expected.bin` | `dab672fca9607f646f6eebd338f92d7c797a4cf956a5dff35465f2d60c9f0a34` |

## Reproduction

From the repository root in Bash on the maintainer workstation with GCC
13.3.0 and the local thermal guard. The original CPU file was compiled
before editing on `main` at `1242dde398e2`. The commands retrieve that
file into a fresh ignored directory to repeat the comparison. Compile
one file per invocation. The linker needs `units.o`, but neither selected
probe mode calls the unit suite.

```bash
umask 077
ulimit -c 0
p=engines/gameking/portable/vsmile
t=tools/vsmile-probe
o=$(mktemp -d "$PWD/build/continuation-vsmile/play-XXXXXXXX")
mkdir "$o/pre" "$o/post"
git show "1242dde398e2:$p/cpu.cpp" > "$o/before.cpp"
flags=(-std=c++17 -Wall -Wextra -Wpedantic -Werror -I"$p")
d=build/continuation-1229
source "$d/environment"
for u in audio io video vsmile
do
    python3 -B "$d/gentle.py" g++ "${flags[@]}" -c "$p/$u.cpp" -o "$o/$u.o" || exit
done
for u in units probe
do
    python3 -B "$d/gentle.py" g++ "${flags[@]}" -c "$t/$u.cpp" -o "$o/$u.o" || exit
done
python3 -B "$d/gentle.py" g++ "${flags[@]}" -c "$o/before.cpp" -o "$o/before.o"
python3 -B "$d/gentle.py" g++ "${flags[@]}" -c "$p/cpu.cpp" -o "$o/after.o"
for cpu in before after
do
    python3 -B "$d/gentle.py" g++ "$o"/{audio,"$cpu",io,video,vsmile,units,probe}.o -o "$o/$cpu" || exit
done
python3 -B "$d/gentle.py" "$o/before" "$o/pre" wrap  # expected assertion failure
python3 -B "$d/gentle.py" "$o/after" "$o/post" wrap
old="$PWD/build/continuation-vsmile/host/run-cakQBfFy"
python3 -B "$d/gentle.py" sha256sum "$o"/{pre,post}/wrap-*.bin "$old"/{system.bin,game.bin,saved.state,expected.bin}
python3 -B "$d/gentle.py" env -C "$old" "$o/after" "$old" restore
```

The final restore needs the retained local generated files from 29 December.
The two wrap runs need no previous images or checkpoints.

## Limits

Only injected board masks and generated data on Linux. No full suite,
sanitizers, real title, private core, Android build, Retroid, physical
input, audio playback, Show FPS, library upgrade or release checks.
No hardware timing or complete game compatibility claim.
