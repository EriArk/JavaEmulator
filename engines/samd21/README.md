# Standalone SAMD21 adapters

Local, optional debug sources for Gamebuino META (82) and Tiny Arcade (83).
Each board builds directly from this checkout. Neither needs a guest bootloader,
a BIOS, a firmware download or an external CPU library. The two existing
private build scripts still select gm0.

| Board | Debug properties | Staged library |
| --- | --- | --- |
| Gamebuino META | `-PgamebuinometaProbe=true -PgamebuinometaCore=portable` | `libabyssgamebuinometa_portable.so` |
| Tiny Arcade | `-PtinyarcadeProbe=true -PtinyarcadeCore=portable` | `libabysstinyarcade_portable.so` |

The selectors work independently. The [bridge](bridge.gradle) sets the Java
loader and source directories from the same property. A missing property
selects the private core for that enabled probe. The [remote debug target](../../docs/REMOTE_BUILDS.md#isolated-portable-debug-build)
selects the two portable cores explicitly. Keep the source, library, device
sticker and notice together. The [META notice](gamebuinometa.txt) includes the
MIT grant for the device illustration. [Tiny Arcade](tinyarcade.txt) uses the
project's own illustration.

## Execution and storage

- [Thumb](thumb.h) interprets ARMv6-M instructions from flash and SRAM. It
  supports exception frames, priorities, SysTick and selected special registers.
- [Machine](machine.cpp) maps a 256 KiB flash and 32 KiB SRAM. META starts
  at `0x4000`. Tiny Arcade starts at `0x10000`. The board supplies GPIO,
  SPI, selected DMA operations, the sample timer and DAC. The 160 × 128
  ST7735 and the [96 × 64 SSD1331](../tinyarcade/native/tiny-board.h) use the
  same [Android frontend](../gamebuinometa/native/frontend.c). The frontend
  publishes video only on guest pixel writes. Unchanged polling does not
  advance the shared FPS counter.
- Keep the original ZIP for games with resources. [SamdLibrary](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/SamdLibrary.java)
  resolves the META sketch directory. It also keeps Tiny Arcade companions.
  [Card](card.cpp) seeds a sparse 96 MiB FAT16 image once from that directory
  tree. The game accesses sectors, never arbitrary host paths.
- The per-game data paths remain `sd.img` and `flash.bin`. A nonempty sector-aligned
  image of up to 128 MiB is reused as supplied. The full flash file is written
  only after a guest modification. A short flash or partial-sector card fails
  to open. There is no automatic migration, repair or deletion. Make a backup
  before comparing different engines on a player's installation.
- A keyed `SYSRESETREQ` restarts the application from its flash vectors.
  The CPU and peripheral registers reset. SRAM, programmed flash and complete
  card writes survive. A new launch starts with fresh SRAM and opens the
  per-game files again. Neither path emulates a bootloader.
- In the [tested Gruniożerca META build](../../docs/checks/2026-12-29-samd21-score.md)
  the game reads its record before SD setup. A retry keeps the record in
  memory. After relaunch a lower positive score can replace an older record.
  Use disposable card copies for compatibility checks.
- Timing is approximate. Peripheral coverage targets the Arduino libraries
  exercised by the probes. USB, arbitrary boards, boot menus, full hardware
  fault handling and cycle accuracy are outside the verified scope. A guest
  using an unimplemented instruction can stop producing frames.

## Small Linux checks

Run one process at a time from the project root. These commands need C++17
and Python 3. The diagnostic program is generated in a temporary directory.
To isolate host libraries and temporary replays, set `SAMD21_HOST_DIR` to
the same private build directory for both the host build and Python probe.

```sh
bash engines/samd21/build.sh host
python3 -B tools/samd21-probe/verify.py
c++ -std=c++17 -O0 -fsanitize=address,undefined -fno-sanitize-recover=all \
  tools/samd21-probe/board_tests.cpp engines/samd21/card.cpp -o build/samd21-tests
build/samd21-tests build/samd21-test-card
```

Pass `gamebuinometa` or `tinyarcade` after `host` and use `--board` for a
single-board run. Compile the board test again with `-DABYSS_TINY_ARCADE`
for the Tiny Arcade reset vector. The test creates and removes its own new directory.
The optional [game replays](../../tools/samd21-probe/verify.py) require local
copies of the specified [fixtures](../../docs/checks/2026-12-29-samd21-portable.md).
Each input must be a game.bin beside its imported sd/ tree. Saves are kept
under the temporary test directory. The replays compare score labels and
save contents after a record, an in-game retry and a new launch. With
`--reopen-card`, the probe uses a temporary copy of a previous 96 MiB test
image, runs just the new launch and compares the entire card afterwards.

```sh
python3 -B tools/samd21-probe/verify.py \
  --gruniozerca /path/to/meta/game.bin --jumprope /path/to/tiny/game.bin
python3 -B tools/samd21-probe/verify.py --board gamebuinometa \
  --gruniozerca /path/to/meta/game.bin --reopen-card /path/to/probe/sd.img
```

The [JNI probe](../../tools/samd21-probe/JniProbe.java) additionally requires
the real C frontend linked against host JNI and Android audio/log stand-ins,
and both Java core classes with their portable bridge constants. Run Java
with `-ea -Xcheck:jni`. Supply two diagnostic directories in META, Tiny order,
then optionally two disposable imported game directories in the same order.
Each diagnostic directory needs an empty `sd/` and a `game.bin` generated by
`diagnostic(board)` in verify.py. The JNI probe writes to `data/` in each
supplied directory. Never pass a player's live data.

For ARM64, the server runs `bash engines/samd21/build.sh android` in the
isolated portable target. It writes separate `build/<board>-portable` stages.
Do not move a host library into an Android stage. Verify final artifacts and
run the device checks before considering a public selection.
