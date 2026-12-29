# Standalone V.Smile Pocket board, 29 December 2026

**Local source and Linux host checks only.** This is an opt-in candidate for
[shelf 52 and #95](https://github.com/EriArk/JavaEmulator/issues/95) and
[component replacement #161](https://github.com/EriArk/JavaEmulator/issues/161).
Work began on the shared `main` checkout at `d6fe2f8d`. The module now
includes a source-built board, dispatcher, JNI frontend, activity route,
portable manifest, asset selection and host checks. The shared app and package checks now cover shelf 52. The
[earlier Retroid result](2026-11-29-vsmile.md) belongs to the private MAME
path. Its firmware and game were neither acquired nor run here.

## Integration contract

Compile `audio.cpp`, `cpu.cpp`, `io.cpp`, `video.cpp` and `vsmile.cpp` from
[portable/vsmile](../../engines/gameking/portable/vsmile/) as C++17 and
include [vsmile/vsmile.h](../../engines/gameking/portable/vsmile/vsmile.h).
The board has no external core or asset dependencies.

- `pocket::vsmile(const char *firmware, const char *cartridge, VSmileMedia &identity)`
  returns a [Board](../../engines/gameking/portable/board.h). A null
  `frame` means open failed. Pass absolute file paths, with `""` in the
  cartridge field for the system card. The machine owns the bytes. Only
  one session can be active. Call `pocket::vsmile_close()` on close.
- [VSmileActivity](../../engines/gameking/host/io/github/eriark/abyssme/gameking/VSmileActivity.java)
  passes three newline-terminated fields to `vsmile.portable`. They are
  `vsmile`, the installed system file and the cartridge path or empty line.
  [pocket_open and pocket_open_with_saves](../../engines/gameking/portable/machine.cpp)
  select model 12. The 28-byte version 1 header uses `identity.firmware`,
  `identity.cartBytes` and `identity.cartCRC`. Models 1 through 11 keep
  their original IDs. `pocket_close()` releases both images.
- `-PgamekingProbe=true -PgamekingCore=portable` selects the standalone path
  for the ARM64 F-Droid debug source set. The default `mame` still uses
  `vsmile.cmd` and `slot.gamekingstate`. In `both`, V.Smile uses the
  portable path only if a `slot.pocketstate` already exists for this card.
  This keeps new sessions on the previously exercised core in combined
  testers. The previous eight shelves retain their own routing rules.
- Each `frame` consumes the shelf button mask and fills 320 × 240 XRGB8888
  pixels and 800 signed stereo pairs at 48 kHz. Bits 0 through 11 are Red,
  Yellow, Quit, ABC, Up, Down, Left, Right, OK, Blue, Green and Help.
  The [existing key table](../../engines/gameking/native/frontend.c) and
  [pad bindings](../../engines/gameking/patches/vsmile-input.patch) correspond
  to Enter, Exit, Help, Learning Zone, four directions and four colors in
  the [VTech Pocket manual, printed pages 3–4](https://www.vtechkids.com/assets/data/products/%7B0B07DE75-3862-42A3-93F1-7C1A80159D3D%7D/manuals/Vsmile_Pocket.pdf#page=4).
  `pocket::vsmile_status()` returns `pc`, `opcode` and `halted`. On an
  unsupported instruction execution stops with black video and silence.
  The PC then points to the offending word. The [frontend](../../engines/gameking/portable/frontend.c)
  checks `pocket_fault(unsigned *word_address, unsigned *opcode)` after each
  frame. On failure it pauses the runner, skips both output callbacks and
  reports the address and opcode via `PocketCore.error()` to the shared error
  dialog. Saving a halted machine fails before writing a file.
- Successful `video()` calls mark a fresh frame. Only a successful copy
  from `PocketCore.frame(int[])` advances the [screen presentation serial](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldScreen.java).
  The [shared Show FPS setting](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldActivity.java)
  uses that serial through `presentedFrames()`. The activity inherits this
  counter and pause handling. This was traced in source and exercised up
  to the activity's frame callback on the host.
- Supply exactly `Board.bytes` to the callbacks. The 32,956-byte version 1
  checkpoint has its own media identity and CRC32. Restore validates a
  temporary state before replacing the current one. It excludes image
  buffers, host pointers and output queues. It assumes the same little-endian
  layout. The shared frontend checks the exact length of the 32,984-byte
  `slot.pocketstate` and writes through a temporary file. There is no
  battery file or conversion from MAME states.

[Media identification](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/VSmileMedia.java),
[system installation](../../engines/gameking/host/io/github/eriark/abyssme/gameking/VSmileLibrary.java)
and [cartridge installation](../../engines/gameking/host/io/github/eriark/abyssme/gameking/CartridgeFirmwareLibrary.java)
were reviewed in source. BIN, U1, U3 and VSMILE files or ZIP members are
handled there. The library selects `vsmile_v103.bin`, then v102, then v100
under `vsmile/system/vsmile`. The installer swaps the 1.03 variant with
CRC32 `11f1b416` once. The board reads normalized little-endian words and
requires a 2 MiB system file. It leaves revision identification to the
importer. The generated system image is deliberately outside that CRC
allowlist. The host activity test placed it in an isolated test library
after verifying that the system file importer rejected it.
A present `game.bin` must have even length, contain
the reset vector at word `0xfff7` and fit in 16 MiB. The selected reset
target must be in the image and in `0x4000..0xfffe`. The importer itself
permits smaller even files. Reads beyond a mapped image return `0xffff`.

## References and terms

The [notice](../../engines/gameking/portable/vsmile/NOTICE.txt) lists
individual files, copyright holders and terms. The [notice generator](../../engines/gameking/portable/prepare.py)
includes it in `gameking-portable.txt`. New AbyssME code and tests are
[GPL-3.0-only](../../LICENSE).

- [Simon Eriksson's veesem v0.2](https://github.com/sp1187/veesem/commit/42fb8f07e7418f16ccfb7364127aef2217dda641)
  has an [ISC license](https://github.com/sp1187/veesem/blob/42fb8f07e7418f16ccfb7364127aef2217dda641/LICENSE).
  The [SPG200 sources](https://github.com/sp1187/veesem/tree/42fb8f07e7418f16ccfb7364127aef2217dda641/src/core/spg200)
  and [V.Smile controller](https://github.com/sp1187/veesem/blob/42fb8f07e7418f16ccfb7364127aef2217dda641/src/core/vsmile/vsmile_joy.cc)
  informed instruction behavior, register layout, scanlines, sound and
  serial reports. The implementation has its own C++17 state and scheduler.
- Checked the [board map](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/src/mame/vtech/vsmile.cpp#L183-L205),
  [slot loader](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/src/devices/bus/vsmile/vsmile_slot.cpp#L124-L148),
  [bank offset](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/src/devices/bus/vsmile/rom.cpp#L73-L78)
  and [direction bytes](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/src/devices/bus/vsmile/pad.cpp#L66-L84).
  Those files carry individual [BSD-3-Clause terms](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/docs/legal/BSD-3-Clause).
  The V.Smile implementation excludes the MAME aggregate and unSP core,
  placeholder firmware, extracted game data and vendor SDKs.
- The existing [cartridge list](../../engines/gameking/bridge/src/main/assets/vsmile-cart-crcs.txt)
  matches the 424 distinct CRC32 values in the union of the pinned CC0-1.0
  [V.Smile](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/hash/vsmile_cart.xml)
  and [V.Smile Motion](https://github.com/libretro/mame/blob/5f5a07748ce5c239c4118463ce8e6473743d4859/hash/vsmilem_cart.xml)
  metadata lists. The XML files contain 319 and 112 ROM entries with a
  CRC respectively. Only identifiers enter the bridge.
- The existing sticker adapts [Miguel Durán's Cyber Pocket photograph](https://commons.wikimedia.org/wiki/File:V.Smile_Cyber_Pocket_WP_20221020_09_59_00_Pro.jpg)
  (Museo8bits, [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)).
  The [portable credits](../../engines/gameking/bridge/src/portable/assets/licenses/gameking-art.txt)
  identify the adaptation and both metadata sources. Private assets and
  the private manifest are unchanged.

## Reproduction and results

From the repository root on Linux with GCC 13.3.0, Bash and flock, run

```sh
bash tools/vsmile-probe/check.sh host
bash tools/vsmile-probe/check.sh sanitize
```

The [runner](../../tools/vsmile-probe/check.sh) uses one compiler or probe at
a time, `nice -n 18` and `build/continuation-1229/cpu.lock`. It returns 75
when the thermal sensor stays at or above 75,000 millidegrees. Retry the
same command when cool. Objects are reused within each mode. All generated
files are in ignored `build/continuation-vsmile/` directories. Both modes
use `-Wall -Wextra -Wpedantic -Werror`. The second adds ASan and UBSan.
Both commands completed with exit code 0 after thermal deferrals. There
were no sanitizer diagnostics. The two final runs, `host/run-cakQBfFy`
and `sanitize/run-rvXUZDjr`, produced identical input images, checkpoints
and replay output. The SHA-256 of the 32,956-byte `saved.state` was
`416bb79a89d5faf38d0b569cad6e3c7f1fad50dfa644bde49d410a30083bbc6c`.

[Original guest programs](../../tools/vsmile-probe/program.h) generate a
2 MiB system image and 128 KiB cartridge. The first rendered a wrapped
RGB555 bitmap in system-only mode. The cartridge called a palette routine
in system ROM, transferred sprite data via both DMA paths, polled UART,
moved the sprite on vertical interrupts and played a 16-bit PCM loop.

| Generated input | SHA-256 |
| --- | --- |
| `system.bin` | `5e6eb7466bf1c2e38ea09b15802551c6bf506941f5b1efa2efef6704e9ccd56d` |
| `game.bin` | `0e375ffe59b9c5a11025f593858c3758edc8eb23872f6fe26bf842a329373427` |

- [Board checks](../../tools/vsmile-probe/probe.cpp) measured 60 white
  sprite pixels over 76,740 blue background pixels and identical stereo
  channels ranging from −1488 to +1488 in the second frame. Held Right,
  OK and Red changed position and color. All 12 actions, release, multiple
  colors, a diagonal and opposing directions passed via injected bit masks.
- A fresh process reopened both files, loaded the fourth-frame checkpoint
  and matched the next full frame, stereo block and state byte for byte.
  It also matched an in-process replay. A different system image,
  same-length altered cartridge, wrong media selection, bad checksum and
  invalid queue, shift, audio and clock fields with recomputed CRCs were
  rejected. Invalid state left the active session unchanged.
- [Focused checks](../../tools/vsmile-probe/units.cpp) covered signed and
  unsigned flags, shifts, stack, segmented wrap, multiplication and FIR,
  timer B and nested IRQ/FIQ, ADC, 16 MiB bank boundaries, DMA recursion
  and wrap, packed 6-bit graphics, flip, blending, PCM8, ADPCM, wave input
  and beat IRQ. A fixed-register pass through 65,536 first words checked
  bounded single-step execution or a reported fault. It cannot establish
  correctness for every encoding. Invalid media and a deliberate unsupported
  opcode were also exercised.

## Machine entry, Java and previous saves

The file search covered the working tree including local build directories,
Downloads, Documents, Desktop, Public, the AbyssDeck checkout and its local
data. The bounded search used names for V.Smile, VSmiles, VTech Smartridges,
U3, unSP, SPG24x, veesem and the previously documented title. It did not
inspect unrelated archives or identify any further authorized test firmware
or cartridge. All inputs executed by the new board came from these original
diagnostics. No boot image, guest, save, private component or reference
checkout is added to the standalone package.

The focused Linux link compiled the five board translation units and
`machine.cpp` with GCC C++17, `-fPIC -O1 -Wall -Wextra -Werror`. It reused
the earlier local host objects for the other eight shelves, the LCD renderer
and zlib. The separate JNI check compiled `frontend.c` with C11, JDK 17
headers and local AAudio and log stand-ins. No SDK or Android build ran.
The commands below repeat the checks on this workstation using those
cached host objects. Run one step at a time and retry a deferred step after
cooling. Use a fresh output directory for each run.

```bash
set -eu
d="$PWD/build/continuation-vsmile"
export TMPDIR="$d"
p=engines/gameking/portable
o=$(mktemp -d "$d/recheck-XXXXXXXX")
export CPATH="$PWD/build/pocket-review/zlib/usr/include"
export LIBRARY_PATH="$PWD/build/pocket-review/zlib/usr/lib/x86_64-linux-gnu"
export JAVA_HOME="$PWD/build/board-review/java-test/jre/usr/lib/jvm/java-17-openjdk-amd64"
export JAVA_TOOL_OPTIONS="-Xmx144m -XX:ActiveProcessorCount=1 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:-UsePerfData -Djava.io.tmpdir=$o"
run_checked() {
    nice -n 18 flock -w 18 build/continuation-1229/cpu.lock bash -ec '
        read -r t < /sys/class/thermal/thermal_zone0/temp
        ((t < 75000)) || exit 75
        exec "$@"
    ' _ "$@"
}
flags=(-std=c++17 -fPIC -O1 -Wall -Wextra -Werror -I"$p")
for u in audio cpu io video vsmile
do
    run_checked g++ "${flags[@]}" -fvisibility=hidden -c "$p/vsmile/$u.cpp" -o "$o/vsmile-$u.o"
done
run_checked g++ "${flags[@]}" -c "$p/machine.cpp" -o "$o/machine.o"
old=build/review-gameking-agent/obj
run_checked g++ -shared -Wl,-z,defs -o "$o/trial.so" "$o"/{machine,vsmile-*}.o \
    build/gamecom-check/bin/{gamecom,sm8521,audio}.o build/tiger-check/{sharp,segments,microvision,brick}.o \
    "$old"/{core65,cpu-*,epoch*,hartung,src-machine.cpp,timetop}.o build/review-segments-agent/obj/liblcd.a -lz -lm
run_checked g++ "${flags[@]}" tools/gameking-probe/test-vsmile.cpp "$o/trial.so" -o "$o/test-vsmile"
run_checked "$o/test-vsmile" create "$o/v smile"
run_checked "$o/test-vsmile" restore "$o/v smile"
run_checked python3 -B tools/gameking-probe/test.py --lib "$o/trial.so"
run_checked python3 -B tools/gameking-probe/test_gamecom.py --lib "$o/trial.so"
run_checked python3 -B tools/gameking-probe/test_previous.py build/gamecom-check/bin/trial.so "$o/trial.so"
run_checked cc -std=gnu11 -fPIC -fvisibility=hidden -O1 -Ibuild/review-gameking-agent/jni \
    -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" -c "$p/frontend.c" -o "$o/frontend.o"
run_checked cc -shared -Wl,-z,defs "$o/frontend.o" "$o/trial.so" -pthread -o "$o/libabyssgameking_portable.so"
host=engines/gameking/host/io/github/eriark/abyssme/gameking
run_checked "$JAVA_HOME/bin/javac" --release 11 -d "$o/classes" "$host/PocketCore.java" tools/vsmile-probe/JniSession.java
for step in create restore
do
    run_checked "$JAVA_HOME/bin/java" -ea -Xcheck:jni -Djava.library.path="$o" -cp "$o/classes" \
        io.github.eriark.abyssme.gameking.JniSession "$step" "$o/v smile"
done
ABYSSME_POCKET_SOURCES="$PWD/build/gameking-portable/sources" run_checked python3 -B "$p/prepare.py" \
    "$o/offline" --notice "$o/gameking-portable.txt"
```

- [Machine test](../../tools/gameking-probe/test-vsmile.cpp) passed via both
  entry points with and without the cartridge. Checks cover malformed
  commands, a second start, changed media, a different model, damaged
  state and opcode `0x5040` at word `0x004000`. A second process loaded
  the fourth-frame snapshot and matched the next 76,800 pixels, 800 stereo
  pairs and state byte for byte. This also passed after a focused relink
  with the host builder's SONAME, section collection and runtime search
  path. The bytes after the outer header matched the standalone checkpoint.
  SHA-256 of `slot.pocketstate` was
  `84d269ed54c0fdc248cecc11d36c78e3d3f7acae7e45202f8d10d9cf9d49ea98`.
  SHA-256 of the next checkpoint, screen and PCM concatenated in that order
  was `edf8a5d234393c99ea2a0c51267682b75136e2a8167f85cbb81019460b2371cf`.
- [JniSession](../../tools/vsmile-probe/JniSession.java) passed in two JVMs.
  These used the actual `PocketCore`, native runner and checkpoint file
  operations. They checked pause, frame freshness, press and release, sprite
  movement, wrong save directory, reload, a byte-identical immediate resave
  and preservation of a separate legacy marker.
- [PortableCoreTest](../../engines/gameking/tests/io/github/eriark/abyssme/gameking/PortableCoreTest.java)
  passed under JUnit 4.13.2 with host Android stand-ins and `-Xcheck:jni`.
  Six tests ran in each of `portable` and `both`. In `mame` only the routing
  test applied. The fault case delivered an error string and no video frame
  and left both slots unchanged. A local Java harness also used the actual
  managed library, firmware and cartridge importer and activity classes.
  Reimporting the generated U3 inside a ZIP and the same loose BIN gave
  one card on shelf 52. It checked missing firmware, the revision selector
  with generated files under all three names, the portable command and
  restore in `both`. A stub recorded the private command in `mame`.
  No MAME code ran. No real BIOS normalization was performed.
- Both existing Python host suites passed. The [cross-version test](../../tools/gameking-probe/test_previous.py)
  loaded generated saves for all 11 earlier model IDs, including both
  Microvision lengths, from the pre-integration Linux library with SHA-256
  `a965f418679a0311ab0bd80a2473632f9befd2e82bbc3fdd8e425dceb3dd00d6`.
  All matched on immediate resave and replay. Game.com rebuilds the audio
  pipeline on load. In the previous library 2,542 PCM bytes differed
  between continuous execution and the third frame after restore. Comparing
  restored sessions in both libraries matched the frame, PCM, state and
  8 KiB SRAM file. No Game.com code or save format changed.

## Shared integration

The module uses `libabyssgameking_portable.so` and the existing 24 offline
inputs. No new upstream source download or separate V.Smile library is
required. The portable manifest uses an unexported `:vsmile` process.
The activity receives installed IDs. External files go to MainActivity.
Source checks matched all 12 Java native methods to host JNI exports,
verified the following four hashes against the module preflight and found
both case variants of BIN, U1, U3 and VSMILE in both launcher filters.

| Standalone package path | SHA-256 |
| --- | --- |
| `assets/licenses/gameking-portable.txt` | `bba6dfacf942efd915478f6a0917001a1ce23da6c50366a62a760d3e11d2ceb3` |
| `assets/licenses/gameking-art.txt` | `ef32a59628072ba486ccbbd88f77e026e645a3542c4169bd2dc7922e89853536` |
| `assets/vsmile-cart-crcs.txt` | `9da6a6500d2dcc27f799628d67b71c43b4c8b90531fff5ca5e3c9b8e48a33afe` |
| `res/drawable-nodpi*/sticker_vsmile.webp` | `fcb307ca384eb4479f2819932b6de52dfc0de0296ee118258bb943b40c3681b3` |

The shared application now includes the cartridge installer and V.Smile
activity in portable debug builds. Shelf visibility, providers, direct
files, ZIPs and the system-file dialog use the GameKing selector for
shelf 52. The separate MAME selector still governs shelf 53. The CRC
lookup skips absent metadata and retains Hartung U1 handling. The JNI
inventory includes the error callback. Packaging requires the reviewed
list, notice and artwork bytes and rejects guest files.

The host routing harness compiled the current catalogue with JDK 17
(`--release 11`), Android stand-ins and updated expectations for shelf 52.
Each of four configurations passed 12 tests, including GameKing alone,
both flags and neither. MAME alone was a defensive routing test, outside
the Gradle variants. The focused Python package, remote kit and catalogue
suites passed 16, 2 and 6 tests respectively in the working tree. The
archive fixtures used inert native payloads. No Android package was made.

## Remaining limits

The 27 MHz model advances 262 lines of 1,716 ticks per call. IRQ positions
and display changes are sampled by line. DMA copies synchronously and
charges two ticks per word. UART timing, the controller handshake, timers,
audio envelopes, interpolation and interrupt timing remain approximations.
There is no PAL profile, horizontal compression, full fade and peripheral
model, watchdog, complete DSP validation, Art Studio NVRAM, microphone or
second controller. The standard single-pad model uses fixed US region
pins. Pocket-specific wiring and real compatibility are open.

No real firmware, commercial cartridge, complete game, Android build,
Retroid, physical input, actual audio playback, visible HUD, save migration,
backup, update or release was checked. Android integration still needs package verification and
the [platform lifecycle checks](../PLATFORM_ISSUES.md#checking-a-platform-with-a-real-game)
including Show FPS, controller and touch inputs and existing library and
save visibility after an in-place update. Live release state was not queried.
