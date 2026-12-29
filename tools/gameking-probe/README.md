# Standalone cartridge and LCD checks

Run on a little-endian Linux host with C11, C++17, zlib development files and Python 3. The [builder](../../engines/gameking/portable/build.sh) fetches the files in the [input list](../../engines/gameking/portable/inputs.sha256). Provide the extra LunaSVG ZIP from the extracted Symbian source bundle. For a fully offline build, set `ABYSSME_POCKET_SOURCES` to a verified `build/gameking-portable/sources` directory or the extracted `portable/gameking` directory including that ZIP.

```sh
export LUNASVG_ARCHIVE="$SYMBIAN_BUNDLE/27-src_external_lunasvg.zip"
bash engines/gameking/portable/build.sh host
python3 -B tools/gameking-probe/test.py --external /path/to/private-fixtures
```

The host build runs the self-contained tests. The last command adds optional external programs. The [Microvision](test-microvision.cpp) diagnostics use both CPU families, the membrane, paddle, LCD and speaker. [Brick](test-brick.cpp) checks the CPU, timers, wake, melody and noise with a test display. [Screen diagnostics](test-segments.cpp) exercise all 320 outputs on generated geometry. The Python runner combines the real renderer and CPU and checks removal of the temporary package, cartridge wiring and save isolation.

The [generated fixtures](fixtures.py) exercise four cartridge models and four Tiger LCD configurations. They are short test programs, unsuitable as console firmware. The [runner](test.py) exercises the machine API and state format used by the Android frontend. It replays a suffix immediately and in a new process, comparing every pixel, stereo sample and final state byte. It also checks system and cartridge lengths, broken commands, corrupted and mismatched states, and refusal to start a second session over a running one.

Run `python3 -B tools/gameking-probe/test_gamecom.py --lib build/gameking-portable/libabyssgameking_portable.so` to repeat the [Game.com diagnostic](test_gamecom.py). It generates two system images and test cartridges in a temporary directory. It checks both slots, six cartridge sizes, the button and pen matrix, 200 × 160 output, stereo samples, battery memory and checkpoint identity. No player firmware is required for this diagnostic.

The [V.Smile test](test-vsmile.cpp) runs the [generated unSP programs](../vsmile-probe/program.h)
through the machine API, then restores the saved session in another process.
The [focused instructions](../../docs/checks/2026-12-29-vsmile-portable.md)
also cover the standalone board and two separate JVMs using the JNI frontend.
To compare saved games across the eight previous shelves, run
`python3 -B tools/gameking-probe/test_previous.py /path/to/previous.so /path/to/candidate.so`
with two Linux host libraries. It creates its own cartridges, displays and saves.

Run `python3 -B tools/gameking-probe/test.py --sharp-only` against an updated host library to repeat the four Tiger cases. The [CPU tests](test-sharp.cpp) check the matrix, R-Zone serial order, wake and melody. The renderer checks exercise the 256 Sharp output indices. [Results and test limits](../../docs/checks/2026-12-29-tiger-portable.md).

The optional `--external /path/to/private-fixtures` run requires the four separately obtained files named in the [evidence record](../../docs/checks/2026-12-26-standalone-handhelds.md). Check the hashes in `test.py`. The GameKing cartridge exercise uses a generated RAM trampoline and timer callback. The missing system mixer returns immediately. Neither the launcher nor the card tests substitute this startup code for a user BIOS.

Use `--captures /path/to/private-evidence` to keep selected XRGB8888 frames. Output is little-endian, with four bytes per pixel. Image sizes are 48 × 32 for GM-218, 160 × 160 for GM-220, 61 × 64 for Game Master and 75 × 64 for Epoch. Keep all game, system, save and capture files outside the source distribution.
