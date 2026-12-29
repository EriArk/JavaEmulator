# Independent ExEn runtime, 29 December 2026

**Local Linux checks on main for [#60](https://github.com/EriArk/JavaEmulator/issues/60) and [#161](https://github.com/EriArk/JavaEmulator/issues/161).** Crazy Cobra finished level 001, saved through the game's own dialog and opened level 002 in a fresh process. This continues the [27 December prototype](2026-12-27-platform-handoff.md) on the existing ExEn shelf. Handyplay remains the default.

## Inputs and scope

The [C++20 implementation](../../engines/exen/portable/) uses the public [format notes](https://github.com/zdiemer/exen-reloaded/blob/182627df7ed9d12cd9299e17e639cd520c9b05d9/docs/FORMAT.md) and [native API observations](https://github.com/zdiemer/exen-reloaded/blob/182627df7ed9d12cd9299e17e639cd520c9b05d9/docs/re/NATIVES.md) at revision `182627df`. Sections 2.2–2.3 describe the Gamelet, DialogBox, List and PlayField. Sections 3.1–3.2 and 4.2 cover EEPROM, note events, timers and keys. I used the local copies of these observations, the existing AbyssME VM, the Java host contract and the [earlier audio observations](2026-12-05-exen-audio.md). No external emulator code, executable, game, font or save was added to the implementation.

The three local test inputs matched the [fixture ledger](https://github.com/zdiemer/exen-reloaded/blob/182627df7ed9d12cd9299e17e639cd520c9b05d9/vendor/gensimu/PROVENANCE.md) before the run. The player reads the simulator as data and interprets the external framework and game bytecode. The Windows executable was never launched. No download was needed.

| External input | SHA-256 |
| --- | --- |
| V2 `gensimu.exe` | `4a07fa5ee8961497c8e323e077867fdfd0ff7ce7001797bfe8dcb2ce9f3d2189` |
| Crazy Cobra `flash/download1.exn` | `1b99017473850da0c36a1b6fa07ec0974d6f6b57932f3d272273cfbbe6e495bb` |
| Plain `flash/eeprom.dat` | `4bd57db8a650a716bdaa1dcfeaa69e669bdcd72549cdedb8ea47d17cc338df4e` |

## What ran

- Eight generated suites passed for codecs, execution, graphics, language, the playfield, program loading, resources and runtime services. The [original smoke test](../../tools/exen-probe/smoke.cpp) also passed with 63 classes and a 242,611-byte snapshot. Natives 101 and 102 now measure and paint wrapped text. Natives 46–53 cover cells, scrolling, stable sprite order and removal. The generated tests also check list selection, clipping, overlapping moves and malformed input.
- The [gameplay test](../../tools/exen-probe/gameplay.cpp) uses 125 ms guest ticks at 132 × 176. It presses 5 at steps 10, 34, 50 and 64, then steers with 2, 6, 8, 4, 2, 4, 8, 6 and 2. Each press lasts three ticks. I inspected the level selector, moving snake, obstacles, pickups and end-of-level dialog. Choosing No at step 225 produced the game's save confirmation.
- I also checked the menu, selector, moving banner and field at 128 × 128, 101 × 80 and 128 × 160. The narrowest LCD crops the sides of the title artwork. The menu labels and level number remained readable. The final display checks repeated the run through tick 76 and compared the playfield CRC at each size. These are guest LCDs rendered on Linux.
- A separate checkpoint was taken 37 ms into step 87, at 10,912 guest milliseconds, during the first pickup melody. The test compared the continuation with a new process loading that slot. A third process used only the game's stored EEPROM to reach the level 002 banner and a moving snake in a different maze. The two restore routes are independent.
- [Native and file tests](../../tools/exen-probe/test-storage.cpp) used two generated EXNs with the same title and internal ID but different resource bytes. They retained distinct contexts. The tests rejected swapped editions, truncated and damaged files, an invalid seed and loading a 132 × 176 slot at 128 × 128. A 127-byte file size limit forced partial writes during save and load. The previous files and live state survived, with no temporary file left. Dummy legacy files were unchanged.
- The [clock and sound tests](../../tools/exen-probe/test-runtime.cpp) cover timer rearming, stop, unsigned wrap, two guest clock APIs, volume, balance, note length, tempo, restart, odd tails, oversized arrays and a 65,535-byte command stream. A generated A4 note crossed zero in the positive direction 212 times in 480 ms. Splitting one interval and restoring mid-note reproduced identical samples. An EXP1-format synthetic snapshot loaded with silent audio. CRC checks detect accidental changes and are not an authenticity check.
- The [Java probe](../../tools/exen-probe/JniProbe.java) uses the existing [ExenCore](../../engines/exen/host/ExenCore.java) with a stand-in for the generated bridge constant. It exercises the icon, geometry, duplicate frame polls, keypad, speed, pause, release and checkpoint calls under `-Xcheck:jni`. The first run counted 87 submitted buffers after startup. In a new JVM the first 125 ms of PCM matched byte for byte and movement resumed. A separate run exercised the real timer thread across pause and resume. The ordinary Linux bridge exported all ten host methods without the deterministic test hooks. Compiling with the selector off retained the original library and slot names.

The level 001 snapshot occupied 281,991 bytes. The independent EEPROM file held 2,048 data bytes plus 16 bytes of header and checksum. Each row below covers the continuation from the checkpoint to guest time 28,750 ms. CRC32 values cover the sampled ARGB frames, interleaved PCM and final serialized state payload respectively. Repeated images count as submissions only when delivered by the guest.

| Run | LCD CRC32 | PCM CRC32 | State CRC32 | Submissions | Nonzero signed samples | Absolute peak |
| --- | --- | --- | --- | ---: | ---: | ---: |
| Original process | `2a107ba3` | `308b399f` | `f90c94cc` | 142 | 528,232 | 8,224 |
| Fresh process | `2a107ba3` | `308b399f` | `f90c94cc` | 142 | 528,232 | 8,224 |

## Reproduction

From the repository root, use Bash, Linux, GCC 13 with C++20, the zlib development files and a host JDK 17. The second command needs the external directory listed above. The runner creates and removes its own private directory. The ordinary build never needs those test inputs.

```sh
nice -n 18 bash tools/exen-probe/check.sh
nice -n 18 bash tools/exen-probe/check.sh /path/to/private/simulator
```

For the shared workstation I used the existing local JDK and zlib headers with the system zlib library. All compilation and tests ran one job at a time at niceness 18. The runner limits Java to one CPU and a 150 MiB heap. It takes the shared lock per command and waits for a temperature below 75,000 millidegrees before starting work.

```sh
export JAVA_HOME="$PWD/build/board-review/java-test/jre/usr/lib/jvm/java-17-openjdk-amd64"
export CPLUS_INCLUDE_PATH="$PWD/build/pocket-review/zlib/usr/include"
export EXEN_ZLIB=-l:libz.so.1
export EXEN_TEST_ROOT="$PWD/build/continuation-exen"
export EXEN_CPU_LOCK="$PWD/build/continuation-1229/cpu.lock"
nice -n 18 bash tools/exen-probe/check.sh build/exen-review/files
```

The focused `SourceTest.test_rc11_adapter` in [test_sources.py](../../engines/exen/tests/test_sources.py) passed against the existing RC 11 application source ZIP. It compares the unchanged files directly and checks the original archive digests of the bridge script, ExenCore and ExenActivity, which now select the backend. The other Handyplay preparation tests were not repeated. Both new shell scripts passed `bash -n`.

## Integration and limits

The [bridge](../../engines/exen/bridge/build.gradle) selects `-PexenProbe=true -PexenCore=portable` for an ARM64 debug build. The existing app source set and module include suffice. The [portable target](../../tools/remote-build/container-build.sh) stages the independent library and notice with [build-android.sh](../../engines/exen/portable/build-android.sh) before Gradle. The public selection rejects this option. It needs no extra kit sources. The local package checks use synthetic ELF reports and fixture ZIPs. They require the expected library name, ten JNI methods, sticker and notice, and reject Handyplay, simulator files, saves and games. All 12 tests in `python3 -B tools/test_portable_cores.py` and both `python3 -B tools/remote-build/test_portable_kit.py` tests passed. The three affected build scripts passed `bash -n`.

- The [session](../../engines/exen/portable/session.cpp) uses the library's game directory and LCD setting. Only the independent player reads or writes `portable/eeprom.bin` and `portable/slot.exnstate`. A plain system seed is optional. No automatic migration of Handyplay snapshots or EEPROM is attempted.
- The [synthesizer](../../engines/exen/portable/melody.cpp) produces signed 16-bit stereo PCM at 48 kHz with one triangle voice. It honors game melody requests even with the simulator's default sound flag off. It supports duration and tempo changes, without instrument or drum emulation. Speed changes use nearest-neighbour resampling. No handset timbre, Android mixer output or speaker quality was measured.
- The [JNI path](../../engines/exen/portable/jni/bridge.cpp) returns true from `frame` for a pending LCD submission or restored buffer. Repeated polls return false. The shared Android Show FPS display, real audio routing, physical and touch controls, import, backup, upgrade and old save access still need device tests. Only Crazy Cobra was played. Other games, the remaining levels, SMS, network requests, vibration, 3D and other missing natives are outside this check.
- No Gradle, SDK, Android build, APK, signing, device, publication or live release check was performed. The Linux results do not establish Android or release acceptance.
