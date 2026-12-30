# Samsung bada OSP input across a pause, 30 December 2026

Local Linux x86-64 investigation for [#75](https://github.com/EriArk/JavaEmulator/issues/75)
and [#161](https://github.com/EriArk/JavaEmulator/issues/161). The starting
OSP code on main matched `6a0459b0`.

## Input path

[HandheldActivity](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldActivity.java)
releases controls before pausing on menu entry or focus loss.
[BadaActivity](../../engines/bada/host/BadaActivity.java) forwards the pen
position and then the pause request to [OspPlayer](../../engines/bada/host/OspPlayer.java).
The player normally delivers one queued event per frame. The menu can
also submit text while the player is paused.

The [desktop check](../../tools/bada-probe/OspInputTest.java) injects
events at that player boundary. It groups calls under the player's lock
to reproduce input between two polls. The production worker calls
[OspCore](../../engines/bada/host/OspCore.java), JNI and the native
[phone](../../engines/bada/osp/phone.cpp). The generated hard-float
[ARM fixture](../../tools/bada-probe/fixture.c) records the press, move,
release and optional keyboard callbacks in its own `home/events.txt`.

## Failure and change

Before the change, the first pause left a complete tap in the queue.
The guest received a press at (11, 12), a move and a release at (13, 14)
on return. A second pause during a drag replayed the queued move and
lift at (27, 28) even though the previous frame had reached only (25, 26).
In a separate case with no host lift, the press at (31, 32) remained
unmatched when the next press arrived.

The player now checks the pause state and takes input under the same
lock. Entering pause discards pending touch events. If the worker already
took a press, it schedules one release at the last point it took, ahead
of keyboard events on return. A frame already in progress can finish.
The player ignores moves and lifts without an active contact. Explicit
text and new taps queued during the pause remain available on return.

The first comparison on the old player recorded 16 callbacks. I then
added a late move and lift at (29, 30) after a rapid pause, return and
second pause. The first run of the changed player recorded the expected
13 callbacks but exceeded a single ten-second worker join during cooling.
That run did not pass. The test now allows at most 1,000 short waits for
each frame target and for shutdown. Each wait requests 10 ms. Pausing the
entire JVM no longer consumes a single wall-clock deadline.

## Results

With the final test and the original player, the assertion failed on
18 callbacks. The late move and lift both reached the guest after the
earlier release. The same test passed on the changed player. It checked
the full 13-line callback log, a requested 80 ms pause allowing at most
one frame in flight, and worker shutdown without an exception. The key
pairs below are the unshifted letters the guest received for uppercase
input.

| Injected sequence | Guest callbacks in order |
| --- | --- |
| Undelivered tap, pause, submit Y, resume | y down and up |
| Press, two queued moves, another move and lift before pause, A, rapid return and late input | Press (21, 22), move (25, 26), release (25, 26), a down and up |
| Press without a host lift, pause, queue B and a new tap, resume | Press (31, 32), release (31, 32), b down and up, press and release (41, 42) |

Local files under `build/continuation-osp-input` are ignored. Both
changed-player runs produced identical callback logs.

| File | SHA-256 |
| --- | --- |
| `samples/input.exe` | `b11850c35e2a8926182ff9b2ba95c5895011f9c9e3fa6e7db589e3fdd1761e19` |
| `original-run/home/events.txt` | `aaac02450a0cea488e62a9735ca47918ac0a78fe02a92e7ffb269dc398bfe0f4` |
| `fixed-run/home/events.txt` | `6a95d8c5701198c6bf97a049a48f9a9410fe8eba685ce242172c8df6f6abc702` |

The regenerated `hard.exe`, `softfp.exe` and `keyboard.exe` matched
the previous three fixture binaries byte for byte. I did not repeat the
full native suite.

## Reproduction

Use the cached [30 December host JNI build](2026-12-30-bada-compatibility.md)
with the [26 December dependencies](2026-12-26-bada-osp.md). I matched
`libabyssbada_osp.so` to SHA-256
`d8267ce3a0727bb7d03e3dcf1b9d6f3c464d29e87768184d8bad780282461881`
in the previous local build log. I also rechecked the three
[bada-hle input hashes](../../engines/bada/osp/prepare.py) and the combined
notice hash. No downloads, native player rebuild or changes to pinned inputs.

Run from the checkout root with the local cooling wrapper, OpenJDK 17,
Clang and LLD 17. The cached Java classes supply the compile-time
`OspArchive` dimensions. The commands use only newly compiled classes at
runtime. The serial linker wrapper and build inputs are local to this
workstation. Use a new run directory for each invocation.

```bash
w=build/continuation-osp-input
prev=build/continuation-osp
export pkg="$PWD/build/wave-review/pkg/usr"
export LD_LIBRARY_PATH="$pkg/lib/x86_64-linux-gnu" LP_NUM_THREADS=1
export EGL_PLATFORM=surfaceless LIBGL_ALWAYS_SOFTWARE=1 MESA_SHADER_CACHE_DISABLE=true
export ARM_CLANG="$pkg/bin/clang-17" ARM_LLD="$PWD/$prev/ld-serial"
d=build/continuation-1229
source "$d/environment"
"$d/job" bash tools/bada-probe/fixtures.sh "$w/samples"
"$d/job" javac -proc:none -cp "$prev/classes" -d "$w/after" \
    engines/bada/host/{OspCore,OspPlayer}.java tools/bada-probe/OspInputTest.java
"$d/job" java -Djava.library.path="$prev" -cp "$w/after" \
    io.github.eriark.abyssme.bada.OspInputTest "$w/samples/input.exe" "$w/fixed-run"
```

For the failing comparison, compile the original player into a separate
directory and put it first on the class path. The local run retained
the two original player class files before editing the source.

```bash
git show 6a0459b0:engines/bada/host/OspPlayer.java > "$w/OspPlayer.java"
"$d/job" javac -proc:none -cp "$w/after:$prev/classes" -d "$w/original" "$w/OspPlayer.java"
"$d/job" java -Djava.library.path="$prev" -cp "$w/original:$w/after" \
    io.github.eriark.abyssme.bada.OspInputTest "$w/samples/input.exe" "$w/original-run"
```

## Limits

Only the single-contact player boundary was exercised. No Android focus
event, controller hardware, touch zones, simultaneous contacts, on-screen
FPS or device lifecycle test. No real game, save recovery, APK, Retroid
or release check. The OSP dispatch and JNI paths expose no guest audio
output here. Audio remains unimplemented and untested. The other player,
layout, selection defaults and shared code are unchanged.
