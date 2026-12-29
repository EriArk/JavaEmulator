# Thumby Color and ESPboy execution, 29 December 2026

**Linux host only.** These tests cover the native UF2 and BIN paths from the
[December 27 handoff](2026-12-27-platform-handoff.md). The maintainer applied
the [page](../../app/src/main/assets/boards/common/screen.js) and
[worker](../../app/src/main/assets/boards/common/worker.js) changes. Both
files matched the tested copies byte for byte. All six page tests failed
with the old scripts and passed from the working tree. Both short Formula 1
runs passed from the working tree with the December 26 modules.
No Android build, installation, release or live release check.

## Startup and input

The old page sent only the current mask. When A down and up were both delivered
between worker slices, the CPU received zero blocks with A down. This reproduced
on both real Wasm modules. It explains a lost tap under load. It does not prove
when the December 27 wall-clock script pressed A relative to firmware startup.

The page keeps presses during asset fetch and module startup. The worker drives
each pin for at least 64 guest milliseconds from its first CPU slice. This
gives firmware time to poll but can delay a quick release. A held key stays
down. Repeated taps within the same window can merge. Pause clears held
and pending inputs and discards timing debt. A late slice with work due runs
at least one block and at most 128, with the existing host time budget.

[Formula 1 v1.0](2026-12-10-native-boards.md) came from the existing local
fixture directory. Both game hashes matched the recorded release files.
The separately supplied 64 KiB ROM matched the [ESP8266 pin](../../engines/boards/README.md).
Both original loaders and modules matched the [December 26 digests](2026-12-26-board-runtimes.md).
No inputs were fetched or added to the repository.

The [worker test](../../engines/boards/test-worker.mjs) booted each game from
empty saves at 200% requested speed. It sent A down and up without a CPU step
between them at the first block crossing 4,000 guest ms. Each subsequent
8,192-step block cost 26 simulated host ms. Both five-digit fields had to
show a single zero before 5,400 guest ms. A blank display and the intro with
all segments lit fail this check.

| Board | Blocks with A down | Distinct LCD captures after the tap | Both zeros visible at guest ms |
| --- | ---: | ---: | ---: |
| ESPboy, December 26 | 63 | 20 | 4250.754 |
| Thumby Color, December 26 | 16 | 99 | 4702.071 |
| Thumby Color, rebuilt December 29 | 16 | 99 | 4702.071 |

These are sampled LCD buffers, including partial SPI writes. They do not
measure game FPS. A separate short replay of the same pre-input memory on
the original worker kept one unchanged image per board. The cold runs above
used no memory snapshots.

## Exiting and restoring

The old page terminated the worker immediately on `pagehide`. A queued pause
or a change since the last 1,500 ms flash scan could be lost. The page now
flushes on visibility loss and waits for an ordered worker acknowledgement
after sector messages on a non-cached page exit. Visibility alone cannot
resume a game paused by the host.

The [page test](../../engines/boards/test-browser.mjs) runs the actual session,
page and worker scripts in separate Node contexts with a synthetic CPU,
canvas, prompts, message queues and flash. It checks a chord, release, pause
and resume, hiding before the first scan, immediate close, restoration in a
new instance, an input during fetch and deletion after reverting to original
bytes. The synthetic writes used sectors 1019 and 4094. A live handler must
still process the messages. Destroying a WebView or killing its process can
prevent that. No actual browser shutdown or Android file durability was verified.

## Color timer handler and #113

A separate short diagnostic on the December 26 Color module read core 0's
`current_irq` after each block. From 9,588 to 10,090 guest ms, all 145 samples
were exception 19 (TIMER0 alarm 3), all 145 PCM blocks varied and the pixel
write counter stayed at 59,393. This points to time spent servicing the timer.
Sampling cannot prove uninterrupted execution there. A local experiment
reducing TIMER0 ticks during handlers did not establish a fix.

For that diagnostic, open the pinned UF2, release all keys and call
`_board_step(8192)`, reading the generation and draining PCM after each call.
Hold mask 16 only while the guest clock is in [4000, 4064) ms. Sample the
first core's exception field from the pinned emulator's `cpu_state_dual_t`
layout after each block. The local `probe.cjs` used short segments and
reloaded Wasm linear memory between them. This is a diagnostic approximation
that omits Wasm globals. It is separate from the cold startup tests.

The pinned Pico source binds and unbinds a core for each instruction in
`dual_core_step`. The old code saved the caller's floating-point registers
and restored them after the step. It neither loaded nor saved the guest's
registers. A value written by one guest instruction disappeared before the
next instruction could read it, even if the peer was asleep.

In the pinned local Color UF2, the handler loads a 64-bit minus one into D8
at `0x10006346` from `0x100065b0`. At `0x10006542` it tests the cancellation
bit, then stores D8 into the deadline at `0x10006548` on the cancelled path.
The sign check at `0x10006388` skips a negative deadline. Storing zero instead
allows the callback to run and a repeating alarm to advance from time zero
at `0x100063b4`. This explains how the display can wait while audio continues.
These addresses describe the fixture only. The [Pico patch](../../engines/boards/pico.patch)
preserves each core's VFP, VPR and DCP state across steps, clears it on reset
and clears the peer's state on launch. No game detection, clock change or
timer exception was added.

The [standalone regression](../../engines/boards/test-pico.mjs) generates one
UF2 block in memory. Core 0 arms TIMER0 alarm 3 for 64 microseconds later.
The handler loads D8, waits while core 1 loads and stores a different D8,
then stores its own D8 and returns. The main loop sends both values to the
LCD over SPI. The test recovers all 16 bytes from eight RGB565 pixels after
one 8,192-step block using only the board API. Both builds completed the
handshake and returned from the interrupt. The old module produced 16 zero
bytes. The rebuilt one produced `ffffffffffffffff7856341201efcdab`.
A small host C check linked the patched `cpu.c` with stubs for memory
mapping and reset vectors. Both guest banks and the caller retained all
32 single-precision registers, FPSCR, VPR and DCP fields independently. Reset zeroed
each bank and the halted peer refused binding. This checks state storage
only. It does not verify the full floating-point instruction set.

For the game check the real worker starts with an empty flash overlay,
at 100% speed, with host time starting at 10 ms and advancing by 48 ms per
callback. It holds A only when simulated host time is strictly between
4,000 and 4,400 ms. The December 26 diagnostic log for this input schedule
recorded the first sector at 81,418 simulated host ms. A separate browser
run on December 27 stopped at capture 328 with a visible 60 and varying PCM.
That wall-clock run was not repeated. Frame delivery depends on the host
schedule and can include partially drawn buffers.

The first new run reached sector 4094 with 60 points and CRC 163 at
19,986.222 guest ms within the first 20,000 simulated host ms.
The local 220-second cooling deadline interrupted
the subsequent cold start. The repeat uses the same input schedule, a
24,000 ms simulated host limit for the Color race and a 12,000 ms limit
for the cold start. It stops on success. The previous 180,000 ms race
limit let the old module pass despite extended LCD stalls.

The repeat again produced 86 distinct LCD buffers, varying PCM and the
same score, CRC and guest timestamp. After the first matching counters,
the greatest sampled age of the last changed LCD buffer was 1,248
simulated host ms. The check samples after each callback. This bounds
the observed pauses for this run only. A fresh worker restored the full
4,096-byte sector and matched the previous high-score display alongside
a new zero at 4,722.537 guest ms. Both pause checks held the guest clock
still. This does not establish the cause of every browser stall or
reproduce the original count of 328 frames.

## Local Color module

The 92-file MIT subset of pico-emulator at
`b83786f856eafee9158300234145747169643dec` matched the existing
[source pin](../../engines/boards/runtime.py). Applying the complete patch
to a fresh copy produced the same tree as the tested edits. Only the Pico
module was compiled. The local Linux Emscripten 4.0.21 compiler used the
existing frozen cache, one CPU, one compile job and one linker thread.
The build used 16.67 CPU seconds. The local limiter paused the job after
roughly 220 ms per burst or a reading of 78,500 millidegrees, with
25 ms sampling. The first reading was 66,000 and the
highest sample was 82,000. Upstream macro, logical negation and format
warnings remain. There was no independent second rebuild.

| File or set | SHA-256 |
| --- | --- |
| Unchanged `core.js` | `e0c86081115741b511d73141edcfbab2bbc3ab20dd85a182e6bf46d1353e7b53` |
| New `core.wasm` | `860cede73afcf98a007716280a93db70f339934e7704c8e943a80e3a1ebe4da4` |
| All five Pico files, using `runtime.digest` | `26ac3b86385c0a150bd58eb855c3862965226d1b7950f1433382c978d3b99d3f` |

The reviewed files are under
`build/continuation-boards/staged/thumby-color/assets/boards/pico/`.
Only `core.wasm` differs from the December 26 set. The shared local kit now contains the new module under
`build/thumby-color/assets/boards/pico/`. Both `runtime.py verify` and
`kit.py verify` passed on that kit. The updated verifier rejects the old module. The Pico pin, source patch and rebuilt module belong together.

## Reproduction

Use the three pinned fixture files and the existing December 26 ESP files.
On this host start each job alone below 75,000 millidegrees with the common
CPU lock. The local `tap.py` wrapper paces the tap test in short bursts and
yields the lock during cooling. `race.py` uses the same pacing with a
420-second wall limit for the repeat. Both wrappers check for a cooling
break after about 13 ms of CPU work, wait 53 ms between those intervals
and yield the lock after 300 ms of CPU work or a reading of 80,000.
The optional Java harness uses JDK 17, one processor and a 144 MiB heap.

```sh
d=build/continuation-boards
fixtures=build/board-review/fixtures
board_check() {
    nice -n 18 flock build/continuation-1229/cpu.lock taskset -c 3 bash -c '
        [ "$(cat /sys/class/thermal/thermal_zone0/temp)" -lt 75000 ] || exit 77
        export TMPDIR="$PWD/build/continuation-boards"
        exec "$@"
    ' board-check "$@"
}
board_check python3 -B engines/boards/runtime.py verify --board esp
board_check python3 -B engines/boards/test_runtime.py
board_check python3 -B engines/boards/test_kit.py
board_check node --single-threaded engines/boards/test-browser.mjs
board_check node --single-threaded engines/boards/test-pico.mjs "$d/staged/thumby-color/assets/boards/pico"
board_check bash "$d/contexts.sh"
board_check python3 -B "$d/check.py"
BOARD_BUILD="$d/staged" nice -n 18 python3 -B "$d/limited.py" bash "$d/select.sh"
nice -n 18 python3 -B "$d/tap.py" esp
nice -n 18 python3 -B "$d/race.py" pico --tap
nice -n 18 python3 -B "$d/race.py" pico
```

The wrappers, Java stand-ins and comparison copies are local scratch files.
`check.py` points `runtime.BUILD` at the isolated staging tree, runs both
board selections and calls `kit.check_inputs()`. The Node 24.24.0 race
wrapper uses the checkout scripts and that same staging tree. The fixture-free page
test also accepts `"$d/original"` for the failing comparison.

For a fresh offline build on a builder with the pinned compiler, set
`EMCC_CORES=1`, `BINARYEN_CORES=1`, `EMCC_CFLAGS=-Wl,--threads=1` and
`ABYSSME_BOARD_SOURCES` to the verified parent of the `pico` and `esp`
source subsets and run `bash engines/boards/prepare.sh pico` in an isolated
checkout. After staging both boards and companion runtimes, run the following
commands from the root. The local tap wrapper runs the same worker test with
cooling intervals between blocks.

```sh
python3 -B engines/boards/runtime.py verify
python3 -B engines/boards/kit.py verify
node engines/boards/test-pico.mjs
node engines/boards/test-browser.mjs
node engines/boards/test-worker.mjs "$fixtures" esp --tap
node engines/boards/test-worker.mjs "$fixtures" pico --tap
node engines/boards/test-worker.mjs "$fixtures" pico
```

Both native selections, the complete staged kit and 13 Python tests passed.
With host stand-ins for Android, storage and the ROM path, the checkout's
`EspboyActivity` and `ThumbyColorActivity` opened prepared cards through
`BoardWebActivity`. Both selected `/board.html` and read the matching game,
system image, loader and Wasm. Missing assets and invalid headers produced
the board-specific component error. A missing ESP8266 ROM produced the separate
system-file prompt. The reported generic exception did not occur. This checks
staged files and source routing only. The [RC 11 missing payload diagnosis](2026-12-26-board-runtimes.md)
was not repeated on an APK. Retroid controls, Show FPS, audio, upgrade,
backup and library visibility remain unchecked.
