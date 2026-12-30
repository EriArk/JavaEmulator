# Leapster and Leapster 2 standalone board and GameKing integration, 29 December 2026

**Local Linux host only.** Shelf 53, [#95](https://github.com/EriArk/JavaEmulator/issues/95) and [#161](https://github.com/EriArk/JavaEmulator/issues/161). The [C++17 board](../../engines/gameking/portable/leapster/leapster.h) now uses the shared GameKing dispatcher, JNI frontend, activity, asset selection and build scripts. Integration started with `b5c65ed5` on the shared `main` checkout. This pass did not build an APK, install an application, change any player file or publish anything. The [original](2026-11-29-leapster.md) and [second-generation](2026-11-29-leapster2.md) results concern the earlier private MAME build. I did not repeat those tests or recheck the live release or issue state.

## Inputs and provenance

I used only test images emitted by [program.h](../../tools/leapster-probe/program.h). The local test collection, build and user download inventory and a search for openly licensed original Leapster or Leapster 2 homebrew provided no authorized runnable example for this pass. No external firmware, game, SDK, save or speech table was used as test input. Artwork checks read the existing repository sticker and credits. The generated system program boots at byte address `0x40000000`, checks the slot and selects a system display or jumps to the generated cartridge at `0x80000000`. This demonstrates the memory bus and player file path. Production firmware startup, cartridge recognition inside that firmware and game compatibility are unverified.

The new code uses the repository GPL-3.0-only terms. [NOTICE.txt](../../engines/gameking/portable/leapster/NOTICE.txt) includes the BSD-3-Clause credits and terms. [Reference hashes](../../engines/gameking/portable/leapster/references.sha256) identify 23 individually marked BSD-3-Clause sources, their license text and the CC0-1.0 catalogue at MAME revision `b3e964c2f12e78b6ab250a69f21bca74beec4f3a`. I checked the [ARCompact instruction and DSP descriptions](https://github.com/mamedev/mame/tree/b3e964c2f12e78b6ab250a69f21bca74beec4f3a/src/devices/cpu/arcompact), [board map and wiring](https://github.com/mamedev/mame/blob/b3e964c2f12e78b6ab250a69f21bca74beec4f3a/src/mame/leapfrog/leapster.cpp), [sound device](https://github.com/mamedev/mame/blob/b3e964c2f12e78b6ab250a69f21bca74beec4f3a/src/mame/leapfrog/leapster_a.cpp) and [slot](https://github.com/mamedev/mame/tree/b3e964c2f12e78b6ab250a69f21bca74beec4f3a/src/devices/bus/leapster). The code uses the existing [AbyssME patch](../../engines/gameking/patches/leapster-driver.patch) for the second board and local observations, SHA-256 `0f349236c42f4af34a6c90dfbaae47eb1d4cd8b5db44abe09e07f1dcf9d35373`. Initial Leapster 2 calibration comes from [LeapsterActivity.freshFlash](../../engines/gameking/host/io/github/eriark/abyssme/gameking/LeapsterActivity.java). Controls were compared with the [original guide](https://t7.leapfrog.com/images/l/Leapster.pdf#page=2), [Leapster 2 guide](https://t7.leapfrog.com/images/p/ParentGuide-Leapster2.pdf#page=1) and existing input map. No upstream sources or aggregate emulator are needed to build this board.

## Standalone reproduction

Use Linux x86-64 with Bash, flock, a C++17 compiler and zlib headers and library. I used GCC 13.3.0. On this host the existing zlib development files were available through the two exports below. Omit the exports with a system zlib development installation.

```sh
export CPATH="$PWD/build/pocket-review/zlib/usr/include"
export LIBRARY_PATH="$PWD/build/pocket-review/zlib/usr/lib/x86_64-linux-gnu"
bash tools/leapster-probe/check.sh
SANITIZE=1 bash tools/leapster-probe/check.sh
```

Each command builds six small translation units and two test files serially in `build/continuation-leapster/`. A fresh run directory holds the generated files, battery data and checkpoints. The script uses `nice -n 18`, the existing `build/continuation-1229/cpu.lock` and a start temperature below 68000 millidegrees on thermal zone 0. The earlier isolated board tests used the original 75000 limit. All integration jobs used the lower limit. Exit 75 signals contention or heat. A rerun reuses completed object files. On another checkout without the shared lock it uses a lock in its scratch directory. No download, JNI, JVM, SDK or device is involved.

The [read-only player probe](../../tools/leapster-probe/player.cpp) accepts a model (`original`, `second`, `cip3`, `connected`), system file, cart file or `-` for the system, and optional frame count (1–120), button mask and x/y coordinates. Use only authorized files. To reproduce the file checks, set `run` to the run directory printed by the first command above.

```sh
bash tools/leapster-probe/check.sh original "$run/first.bin" "$run/game.bin" 4 0x310 159 80
bash tools/leapster-probe/check.sh cip3 "$run/second.bin" "$run/two.leapster" 4 0x310 159 80
```

Both read-only runs returned fault 0 and a peak of 2,016. Original firmware and cartridge CRC32 were `b5bf6bdc` and `970bd042`, with final video `75892d2c`. CIP3 gave `4c76f9f8`, `faacc824` and `8ac00af5`. These runs held the same inputs for all four frames. The probe uses volatile storage and does not export player data.

## Standalone host results

The normal and AddressSanitizer plus UndefinedBehaviorSanitizer runs passed with matching results. The test starts a fresh process for replay. Each generation ran two frames with Up, A, Hint and a pen press, saved, then ran two more frames including a drag, simultaneous pins and release. The ARC timer handler moved a two-by-two marker up from row 80 to row 75 and changed its color on release. The test checked marker pixels, old position, GPIO levels and ADC-derived pixels. Restart first checked persistent data on a fresh boot, then restored the two-frame state and compared both subsequent video CRCs, audio CRCs and the final full checkpoint CRC.

| Generated machine | Instructions in four frames | IRQ entries | Frame 3 and 4 video CRC32 | Final state CRC32 | Board bytes |
| --- | ---: | ---: | --- | --- | ---: |
| Original | 486 | 16 | `c7609c49`, `d7c06a96` | `bf7ef7fd` | 2,324,372 |
| Leapster 2 CIP3 | 2,716 | 272 | `510272f2`, `56291dd5` | `15d5cc70` | 18,087,832 |

Both used 160 × 160 XRGB8888, 800 stereo pairs per frame at 48 kHz, a generated looping A-law signal with peaks ±2,016 and audio CRC32 values `dd1d2cce` and `60e161ef`. The program sleeps between interrupts. A separate busy branch retired 800,000 instructions in one nominal frame. These counts give no physical throughput or audio fidelity measurement.

- The [component checks](../../tools/leapster-probe/components.cpp) exercised carry, borrow, overflow, literals, a conditional move, stack and signed loads, delayed calls, hardware loops including a taken branch to the loop end, XY memory, multiply, priority and returns. A deterministic single-step sweep covered all 65,536 first halfwords with one follow-up per case and 18,732 stops. It checks progress and bounds. It cannot establish complete instruction semantics.
- Generated graphics covered RGB332 with DMA and a separate packed RGB444 pair, a bad stride and oversized transfers. Audio checks covered pitched and linear A-law, PCM capture and playback, ring wrap and interrupt acknowledgement, noise and pulse records in all three speech modes with generated tables.
- The [file tests](../../tools/leapster-probe/check.cpp) covered system-only startup with 8 MiB images on Original, Second and Connected, 2 MiB original and 8 MiB CIP3 cartridge runs, a second cartridge sharing only console data, and refused missing, odd, directory and incompatible inputs. Device-level tests covered warm reset, serial NOR ID, write enable, page wrap, erase, NAND spare bytes and block erase. Reopening retained writes. A stale writer and a damaged save failed safely.
- A changed cartridge, firmware identity, console, corrupted payload and six recomputed-checksum cases with invalid indices or sizes were refused. Rejected snapshots left the current board unchanged. The snapshot is an internal little-endian layout with no host pointers, paths or complete program images. The caller must check exact byte length. Bump its version on any layout or semantics change.

## GameKing module integration

- The [builder](../../engines/gameking/portable/build.sh) compiles six C++17 units under `leapster/` with distinct `leapster-*.o` names. It links them into `libabyssgameking_portable.so` with the existing zlib dependency. No new upstream build inputs, private core, JNI method or separate native library are required. The host branch now runs [dispatch.cpp](../../tools/leapster-probe/dispatch.cpp) against that shared API.
- The existing [library](../../engines/gameking/host/io/github/eriark/abyssme/gameking/LeapsterLibrary.java) accepts BIN, LEAPSTER and ZIP entries through `CartridgeFirmwareLibrary`. Installed firmware names and CRCs still come from [LeapsterMedia](../../app/src/main/java/ru/playsoftware/j2meloader/catalog/LeapsterMedia.java). The setup dialog and [activity](../../engines/gameking/host/io/github/eriark/abyssme/gameking/LeapsterActivity.java) now use the same `console-model` marker for each game. Without a marker the original model wins unless only Leapster 2 is installed. The first installed revision in the selected family's existing list wins.
- `gamekingCore=portable` selects the standalone board for both generations. `mame` retains the original command and `slot.gamekingstate`. In `both` a new game uses MAME. A `slot.pocketstate` in the current game's selected model directory opts that model into portable. This matches the existing V.Smile selection rule. There is no conversion of private saves. The [portable manifest](../../engines/gameking/bridge/src/portable/AndroidManifest.xml) declares `io.github.eriark.abyssme.gameking.LeapsterActivity` in `:leapster` with export disabled. The external filters go to MainActivity.
- `leapster.portable` and `leapster2.portable` each contain four LF-terminated fields. These are the driver (`leapster` or `leapster2`), installed system path, raw `game.bin` path or empty line for the system card, and `leapster/system/portable` under the library root. The [dispatcher](../../engines/gameking/portable/machine.cpp) requires absolute paths without empty, dot or parent components. The board accepts regular files and opens them with `O_NOFOLLOW` on the final component. Original accepts 2 or 8 MiB, second generation requires 8 MiB. A cart must have even size from 2 bytes to 16 MiB. Unknown images of these sizes are useful for diagnostics. Size alone cannot identify or authorize software.
- `pocket_open_with_saves` receives `leapster/data/<id>` for Original and its `leapster2` child for Second. `slot.pocketstate` and `leapster-v1-*.cart` are distinct from private files. Portable console data (`.console` and CIP3 `.nand`) is separate from the private `system/console` directory. The portable activity skips private NVRAM setup and writeback. `pocket_open` with no save path is volatile for both kinds of storage. The shared runner calls `pocket_flush` periodically and at stop before `pocket_close`. Failed final writes are logged. Files are checked against the version read on open, then individually replaced by fsync and rename. This assumes a single writer. Restoring a checkpoint also restores battery contents and can rewind newer portable settings on the next flush.
- The 28-byte outer header uses model 13, version 1, firmware CRC32, cartridge length and CRC32, and the board payload checksum. Models 1 through 12 retain their IDs. The board checks the resolved model too. Known M9 and B5 revisions select CIP3 and Connected under `leapster2`. Version 0.6 uses Second. Original 2.1 and Spanish images stay on Original even with a `leapster2_` filename. Known mismatched families, TV and L-MAX are refused.
- The [frontend](../../engines/gameking/portable/frontend.c) queues `(row << 8) | column`, each in 0–159, or −1 for release. The activity routes direct touch and controller touch zones through the selected backend. The standalone runner holds a new press for six frames, release for eight and movement for one. It samples the current pen after a restore. Game.com keeps its own matrix bounds and timing. Button bits 0, 2, 3, 4, 5, 6, 7, 8 and 9 are B, Home, Pause, Up, Down, Left, Right, A and Hint. Additional board bits 1, 10, 11, 12 and 13 expose volume down, volume up, brightness down, brightness up and contrast pins only.
- A fault pauses the runner and skips presentation, PCM delivery and serialization. `PocketCore.error()` preserves a full 32-bit byte PC and instruction for Leapster and the previous word address and 16-bit opcode for V.Smile. Only completed video buffers set `fresh`. [HandheldScreen](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldScreen.java) increments the presentation serial on successful frame copies. [HandheldActivity](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldActivity.java) already supplies that serial to shared Show FPS. The host checked delivery up to the activity callback. The screen and overlay were inspected only in source.

## Pins and shared application checks, 30 December

[bridge.py](../../tools/leapster-probe/bridge.py) verified all 24 existing offline inputs, ran only [the notice writer](../../engines/gameking/portable/prepare.py) and matched the resulting hashes to [the bridge preflight](../../engines/gameking/bridge/build.gradle). The Leapster notice follows V.Smile. The portable art credits append [ART.txt](../../engines/gameking/portable/leapster/ART.txt) with one blank line. The private art file and manifest are unchanged. These checks cover source files and generated text. They do not verify packaged Android resources.

| Package path or source | SHA-256 |
| --- | --- |
| `assets/licenses/gameking-portable.txt` | `a4bfca42f1775b45975824c955f782c1c0fd05c083bd88d1f04c5263011c6ba3` |
| `assets/licenses/gameking-art.txt` | `17aa399cc773d9462be54527a52596267deee3a2222530647dff323644489366` |
| `assets/leapster-cart-crcs.txt` | `f0820d1e94704eadf264e03bf81a74e4b77a5bd64314a132ffc9fb17af05bc63` |
| `res/drawable-nodpi*/sticker_leapster.webp` from `design-concepts/platform-stickers/leapster.webp` | `0affe9be610de0601e0328ed3fb503d184fede635120ffcdc96da6fa2feea61e` |
| Standalone `leapster/NOTICE.txt` | `58f2382ee652b9df85992d5847413eef035e1983d43267a94f5a53e7960450bc` |

The original [photograph by Raimond Spekking](https://commons.wikimedia.org/wiki/File:LeapFrog_Leapster-0593.jpg) and the existing adaptation are CC BY-SA 4.0. The separate [CC0-1.0 software list](https://github.com/mamedev/mame/blob/b3e964c2f12e78b6ab250a69f21bca74beec4f3a/hash/leapster.xml) has 136 unique CRCs. We verified all 25 pinned references and compared the list directly to the XML. The missing entry was `dd80e783` for Noddy – Rainbow Adventure (UK). It now joins the 135 existing identifiers for file recognition. All 136 entries in that revision are marked unsupported. Import recognition does not establish execution.

The application includes `Leapster*.java` and keeps `Ball*.java` out of the portable build. Shelf 53, its library provider, setup, direct files and ZIP recognition use `GAMEKING_PROBE`. The model selector, profile names, game directories and backups remain shared with the existing private installation. The verifier checks all four package pins above, accepts the old art notice only in mixed mode and rejects stray firmware, games, state, system markers and saves.

With Android services stubbed, the Linux Java harness ran 12 shelf, format and routing checks in each of four configurations. The GameKing flag enabled the Leapster provider and a ZIP entry ending in `.leapster` with and without MAME. Both an empty configuration and the synthetic MAME-only configuration kept the shelf disabled. Six catalogue tests, seven source matrix tests and 19 packaging tests passed. These used generated build flags and synthetic packaging fixtures. The local projection reached 23 extra ARM64 shelves of 31. The current [matrix](../../tools/portable_matrix.py) counts the original and second generation together.

## Integration checks on Linux

For reruns after the provider change on 30 December 2026, include the
[current folder provider declarations](2026-12-30-folder-builds.md)
in the isolated activity classpath. The later check covers compilation
and managed storage. The original driver results below are unchanged.

The focused link used GCC 13.3.0 and the previous host objects for the other boards and renderer. Only the six Leapster units, dispatcher, JNI frontend and targeted tests were compiled. No whole-core build ran. This does not retest the current Game.com sources. All compilation, links and probes ran serially at nice 18 with `build/continuation-1229/cpu.lock`. Jobs deferred at or above 68000 millidegrees, including after lock acquisition. Java used JDK 17, `--release 11` for compilation, a single active processor and a 144 MiB heap. The native runner, serialization and JNI calls were real. Android, audio output, logging, private core calls and UI widgets were host stand-ins.

| Generated driver | Model | Outer state bytes | Next frame CRC32 | Stereo CRC32 |
| --- | --- | ---: | --- | --- |
| `leapster` | Original | 2,324,400 | `c7609c49` | `dd1d2cce` |
| `leapster2` | Second | 17,004,464 | `510272f2` | `dd1d2cce` |

The generated 8 MiB system file has CRC32 `4c76f9f8`, so automatic selection exercises Second. The earlier explicit CIP3 test includes the extra NAND state.

- [Dispatcher](../../tools/leapster-probe/dispatch.cpp) passed create and restore in fresh processes. Both models checked the system-only launch, battery writes, full 28-byte header, generated motion and sound. A restored second-frame slot reproduced the next complete frame, stereo buffer and state byte for byte. Invalid commands, relative paths, an extra line, truncation, wrong model, changed media, checksum damage and a second simultaneous start were refused. The volatile entry point left console data alone.
- [JniSession](../../tools/leapster-probe/JniSession.java) passed create and restore in two JVMs with `-Xcheck:jni`. Checks covered buttons, edge coordinates, drag, release, queued taps, invalid coordinates, pause, frame freshness, wrong save directory, immediate byte-identical resave, separate private markers and release of a saved contact on a cold restart. A generated unsupported instruction preserved byte address `0x80000000` and opcode `0x5abcdeff`, with no frame or replacement slot.
- [ActivitySession](../../tools/leapster-probe/ActivitySession.java) passed in `portable`, `both` and `mame` order. The actual installer deduplicated a nested uppercase LEAPSTER ZIP entry and the same BIN. It refused the generated BIOS as an unknown revision. The harness then placed only generated files under the expected installed names in a new test library. It checked the missing BIOS prompt, second-only default, model marker, command paths with spaces, stylus clamping and A through the guest display, switch to Leapster 2 and back, separate slots, absence of private NVRAM writes during portable use and the original MAME command and pen route through a stand-in. The second model's activity checkpoint was taken while paused. Its execution was tested separately in JNI and the dispatcher.
- [PortableCoreTest](../../engines/gameking/tests/io/github/eriark/abyssme/gameking/PortableCoreTest.java) passed `onlySupportedMachinesUseTheNewCoreAndKeepOldSessions` under all three configurations and `vSmilePresentsCompletedFramesAndProtectsLastSaveOnFault` under portable. The latter checked the unchanged V.Smile diagnostic and slot handling. No Game.com-specific test was run. The bridge check matched all 12 `PocketCore` native methods against the Linux symbols and found BIN and LEAPSTER in both cases in each launcher path filter.

### Reproduce the focused link

From the repository root, use the zlib exports above. These commands are for this workstation's existing Linux caches. Run one command at a time. Retry the deferred step on exit 75. Use a fresh directory for each complete run. The checks require no network and never run the full build script.

```bash
set -eu
export TMPDIR="$PWD/build/continuation-leapster"
p=engines/gameking/portable
o=$(mktemp -d "$TMPDIR/recheck-XXXXXXXX")
test=tools/leapster-probe
host=engines/gameking/host/io/github/eriark/abyssme/gameking
export JAVA_HOME="$PWD/build/board-review/java-test/jre/usr/lib/jvm/java-17-openjdk-amd64"
export JAVA_TOOL_OPTIONS="-Xmx144m -XX:ActiveProcessorCount=1 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:-UsePerfData -Djava.io.tmpdir=$o"
flags=(-std=c++17 -fPIC -O1 -Wall -Wextra -Werror -I"$p")
old=build/review-gameking-agent/obj
ulimit -c 0

run_checked() {
    nice -n 18 flock -w 4 -E 75 build/continuation-1229/cpu.lock bash -ec '
        read -r t < /sys/class/thermal/thermal_zone0/temp
        ((t < 68000)) || exit 75
        exec "$@"
    ' _ "$@"
}
run_checked bash -n "$p/build.sh"
run_checked bash -n "$test/check.sh"
run_checked g++ "${flags[@]}" -c "$p/machine.cpp" -o "$o/machine.o"
run_checked cc -std=gnu11 -fPIC -fvisibility=hidden -O1 -Wall -Werror -Wno-unused-function -Wno-sign-compare \
    -Ibuild/pocket-review/jni -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" -c "$p/frontend.c" -o "$o/frontend.o"
for u in audio cpu flash io leapster storage; do
    run_checked g++ "${flags[@]}" -fvisibility=hidden -c "$p/leapster/$u.cpp" -o "$o/leapster-$u.o"
done
run_checked g++ -shared -Wl,--gc-sections,-z,defs,-soname,libabyssgameking_portable.so \
    -o "$o/libabyssgameking_portable.so" "$o"/{machine,frontend,leapster-*}.o \
    build/continuation-vsmile/join/vsmile-*.o build/gamecom-check/bin/{gamecom,sm8521,audio}.o \
    build/tiger-check/{sharp,segments,microvision,brick}.o "$old"/{core65,cpu-*,epoch*,hartung,src-machine.cpp,timetop}.o \
    build/review-segments-agent/obj/liblcd.a -lz -lm -pthread
run_checked g++ "${flags[@]}" "$test/dispatch.cpp" \
    -L"$o" -labyssgameking_portable -Wl,-rpath,"$o" -lz -o "$o/test-leapster"
run_checked "$o/test-leapster" create "$o/leap test"
run_checked "$o/test-leapster" restore "$o/leap test"
run_checked python3 -B "$test/bridge.py" build/gameking-portable/sources "$o/libabyssgameking_portable.so"
run_checked "$JAVA_HOME/bin/javac" --release 11 -d "$o/classes" "$host/PocketCore.java" "$test/JniSession.java"
for step in create restore; do
    run_checked "$JAVA_HOME/bin/java" -Xcheck:jni -ea -Djava.library.path="$o" -cp "$o/classes" \
        io.github.eriark.abyssme.gameking.JniSession "$step" "$o/leap test"
done
```

### Leapster activity compilation

The following optional activity and routing checks use the existing host stand-ins and JUnit 4.13.2. The local copies redirect all temporary paths to this run. They add file reads, menu callbacks and a pen recorder. These stand-ins and cached objects are local dependencies outside the repository. The two independent Java launchers above and below consume the generated directory from the dispatcher in the order shown.

**Addendum, 30 December 2026.** Copy the current declarations through the
closing brace of `PackageProvider`, then append the V.Smile fixture's `Item`.
This keeps the real default methods and stops before `reserveGp32Saves`,
which requires both the application flags and the registry. The
[focused rerun](2026-12-30-folder-builds.md#provider-addendum-30-december-2026)
uses only the Java compilation block below.

```bash
mkdir -p "$o/stubs"
stubs=build/continuation-vsmile/stubs
for file in Context HandheldActivity Config StoragePaths; do
    sed "s|build/continuation-vsmile/tmp|$o|g" "$stubs/$file.java" > "$o/stubs/$file.java"
done
sed 's/public AtomicFile(File f)/public File getBaseFile(){return f;} public byte[] readFully()throws IOException{return java.nio.file.Files.readAllBytes(f.toPath());} public AtomicFile(File f)/' "$stubs/AtomicFile.java" > "$o/stubs/AtomicFile.java"
sed 's/public void action(String s,int icon,Runnable r){}/public java.util.Map<String,Runnable> actions=new java.util.HashMap<>(); public void action(String s,int icon,Runnable r){actions.put(s,r);} public void setBackAction(Runnable r){}/' "$stubs/GameMenuDialog.java" > "$o/stubs/GameMenuDialog.java"
sed 's/static void pen(int i){}/static int cell; static void pen(int i){cell=i;}/' "$stubs/GameKingCore.java" > "$o/stubs/GameKingCore.java"
echo 'package ru.playsoftware.j2meloader; public class R {public static class string { public static int platform_files_leapster=3, setup_wrong_system=1; }}' > "$o/stubs/R.java"
app=app/src/main/java/ru/playsoftware/j2meloader
{
    awk '/^import .*\.BuildConfig;$/ { next }
         { print }
         /^    public interface PackageProvider / { provider = 1 }
         provider && /^    }$/ { exit }' "$app/catalog/ExternalLibrary.java"
    sed -n '/public static abstract class Item extends AppItem/,$p' "$stubs/ExternalLibrary.java"
} > "$o/stubs/ExternalLibrary.java"
python3 -B build/continuation-1229/gentle.py "$JAVA_HOME/bin/javac" -proc:none --release 11 -encoding UTF-8 -cp "build/continuation-vsmile/classes" -d "$o/classes" \
    "$o"/stubs/*.java \
    "$host"/{PocketCore,GameKingGameActivity,GameKingLibrary,LeapsterActivity,LeapsterLibrary,CartridgeFirmwareLibrary}.java \
    "$app"/catalog/{LeapsterMedia,SourceIdentity,GameComMedia}.java \
    "$app"/handheld/{ManagedGameLibrary,CartridgeLibrary}.java "$test/ActivitySession.java"
```

### Activity and routing runs

```bash
for step in portable both mame; do
    run_checked "$JAVA_HOME/bin/java" -ea -Xcheck:jni -Djava.library.path="$o" -Dcore="$step" \
        -Dlibrary="$o/test library" -cp "$o/classes:build/continuation-vsmile/classes" \
        io.github.eriark.abyssme.gameking.ActivitySession "$o/leap test"
done
cat > "$o/Route.java" <<'JAVA'
import org.junit.runner.*;
import io.github.eriark.abyssme.gameking.PortableCoreTest;
public class Route {
    public static void main(String[] names) {
        for (String name : names) {
            Result r = new JUnitCore().run(Request.method(PortableCoreTest.class, name));
            if (!r.wasSuccessful() || r.getRunCount() != 1 || r.getAssumptionFailureCount() != 0)
                throw new AssertionError(r.getFailures());
            System.out.println("PASS " + System.getProperty("core") + " " + name);
        }
    }
}
JAVA
cp="$o/classes:build/continuation-vsmile/classes:build/pocket-review/jni/*"
run_checked "$JAVA_HOME/bin/javac" --release 11 -cp "$cp" -d "$o/classes" "$o/Route.java" \
    engines/gameking/tests/io/github/eriark/abyssme/gameking/PortableCoreTest.java
for step in portable both mame; do
    methods=(onlySupportedMachinesUseTheNewCoreAndKeepOldSessions)
    if [[ "$step" == portable ]]; then methods+=(vSmilePresentsCompletedFramesAndProtectsLastSaveOnFault); fi
    run_checked "$JAVA_HOME/bin/java" -ea -Xcheck:jni -Djava.library.path="$o" -Dcore="$step" -cp "$cp" Route "${methods[@]}"
done
```

## Limits

- This is a guest interpreter and board model for testing. Timing uses one instruction per nominal 48 MHz slot, three 16 MHz peripheral timers and 60 Hz presentation. Clock divider writes are latched. The ARC auxiliary timer registers do not generate ticks. Cache, bus waits, exception delivery, some arithmetic extensions including DIVAW, other custom instructions and unobserved DSP modes are incomplete. Unknown instructions and unmapped instruction fetches stop with a diagnostic. Some unsupported device registers read zero or ignore writes.
- The 64 MiB RAM window mirrors 2 MiB on Original and 16 MiB on the second generation. The LCD has 64 KiB of VRAM and two formats. DMA command `0x1b` accepts a bounded contiguous copy into VRAM. Block transfers and warm reset work share a 4 MiB per-frame limit. Disabled or out-of-range scanlines render black. The ADC uses a 64-word queue. Pen filtering, conversion rates, interrupt behavior and panel calibration have no physical comparison in this pass.
- The original console uses 512 bytes of EEPROM, cartridge storage is 2 KiB and second-generation serial flash is 128 KiB. CIP3 models 65,536 addressable NAND pages of 2,112 bytes including spare data, limited to 512 programmed pages in a fixed-size checkpoint. A full store reports program failure. There is no SD card, USB transport, network service or TV or L-MAX profile.
- The mono mix duplicates to stereo. Legacy 8 kHz samples use linear interpolation to the 32 kHz PCM path and sample hold for the 48 kHz host. Speech uses guest-provided tables and floating-point synthesis with bounded history. Analog filtering, other rates, real recordings and timing on physical hardware are unverified.
- Remaining work includes Android application and actual package verification, authorized real software, actual firmware import and calibration, physical controls and sound, cold remaps, touch zones, visible Show FPS, library and save visibility after upgrade, backup and restore, and release review. No Android or Retroid acceptance follows from these results.
