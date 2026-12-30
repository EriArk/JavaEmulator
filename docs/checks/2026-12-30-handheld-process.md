# Handheld audio during saves and exit, 30 December 2026

Local Linux JVM evidence on `main`. The original
[NativeHandheldProcess](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/NativeHandheldProcess.java)
matched `c79081cdf2eb` byte for byte. The [earlier lifecycle checks](2026-12-30-handheld-lifecycle.md)
covered a pause held until acknowledgement and short nonblocking writes.
This check interrupts a write and queues a resume before the guest replies.

## Packet order

The [portable Zodiac host](../../engines/zodiac/portable/host.c) flushes storage
on entering pause and sends one `P` for that transition. A failure can send
[`E` instead](../../engines/zodiac/portable/runner.c). A separate save returns
`s`. The [Didj](../../engines/didj/native/host.cpp),
[Palm](../../engines/palm/native/runner.cpp), [Zaurus](../../engines/zaurus/runner.cpp)
and [other Zodiac](../../engines/zodiac/native/android_host.cpp) runners also
acknowledge pauses. These are source observations.

Previously a resume immediately allowed writes from the old stream, including
the tail of a nonblocking write. The reader now counts outstanding pause
transitions under the command lock. It drains packets while muted and clears
queued PCM on each acknowledgement. Playback needs both a resume and all
outstanding replies. The lock is released before calling AudioTrack.

Blocking writes now advance by the accepted byte count and check pause and
close before retrying. Zero progress drops the remaining block so the reader
can reach the next packet. A negative result disables audio for the session.
The realtime path still makes one nonblocking attempt per eligible PCM packet.
The command format, callbacks and save formats are unchanged.

## Host results

**3 of 11 passed before the edit and 11 of 11 afterwards.** Each number in a
sample sequence identifies a generated four-byte stereo frame. The first
write in each pause case accepts frame 1 while the test issues commands.

| Generated case | Original reader | Updated reader |
| --- | --- | --- |
| Blocking writes accept 4 then 8 bytes of a 16-byte block, followed by a save reply and another block | 1, 5 | 1, 2, 3, 4, 5 |
| Blocking write accepts 4 bytes then returns zero | 1 | 1, 3 |
| Negative result on the second blocking call | Offered frame 3 | Offered the tail starting at frame 2, released once |
| Resume before one or two pause replies, blocking | Also wrote 3 or 3, 4 | Only 1, 5 in both cases |
| Same two cases, nonblocking | Also wrote 2, 3 or 2, 3, 4 | Only 1, 5 in both cases |
| Fatal save error before the pause reply | 1, 2, 3 | Only 1 and the failure callback after ready |
| Nonblocking backlog across a save, duplicate pause with one reply and recoverable save error, close during a short write | 3 passed | 3 passed |

The eight ordinary completion cases checked callback order, a single
delivery of pixel 42 and track release. The close case suppressed pending
callbacks. The save errors used generated text. Logs are local under
`build/continuation-1229/handheld-process.bOmOs5/{before,after}/final.log`.

## Duplicate pause commands

Four runners answer each pause packet. Portable Zodiac answers only a
transition. A duplicate request followed by a resume and another pause could
therefore let the extra reply consume the next pending transition. The final
reader sends only one pause command until resume. An explicit save between
them still goes through.

A twelfth check recorded the asynchronous command pipe as well as the
simulated replies. With the first audio fix it received a second pause where
it expected a save. With the duplicate suppressed it received pause, save,
resume and pause in order. The full updated probe passed 12 of 12. Both logs
are in `build/continuation-1229/handheld-master-eEq5` under `before.log` and
`after.log`. The two runs shared the same probe and stubs. Only the real
reader was recompiled for the second run.

## Reproduction

From the project root with the maintainer's local Ubuntu OpenJDK 17.0.21.1
environment, use separate short jobs. The local `gentle.py` takes the shared
CPU lock at nice 18, starts bursts below 73500 millidegrees on thermal zone 0
and suspends at 77000. Each JVM uses CPU 3, one active processor, a 160 MiB
heap limit and Serial GC. Compilation targets Java 11.

```bash
d=build/continuation-1229
source "$d/environment"
out=$(mktemp -d "$d/handheld-process.XXXXXX")
probe=tools/handheld-process-probe
src=app/src/main/java/ru/playsoftware/j2meloader/handheld/NativeHandheldProcess.java
pkg=ru.playsoftware.j2meloader.handheld
mkdir "$out/before"
git show "c79081cdf2eb:$src" > "$out/before/NativeHandheldProcess.java"
python3 -B "$d/gentle.py" taskset -c 3 python3 -B "$probe/compile.py" "$out/before" "$out/before/NativeHandheldProcess.java"
# The original reader returns 1.
python3 -B "$d/gentle.py" taskset -c 3 java -XX:+UseSerialGC -cp "$out/before/classes" "$pkg.ProcessProbe"
python3 -B "$d/gentle.py" taskset -c 3 python3 -B "$probe/compile.py" "$out/after"
python3 -B "$d/gentle.py" taskset -c 3 java -XX:+UseSerialGC -cp "$out/after/classes" "$pkg.ProcessProbe"
```

The commands above compile the complete probe in each directory. For the
recorded comparison the first nine cases ran before adding the two error
cases. I then recompiled only the probe and used that same class first on
both classpaths. The generated stand-in sources matched byte for byte.

```bash
python3 -B "$d/gentle.py" taskset -c 3 javac -J-XX:+UseSerialGC -proc:none --release 11 -encoding UTF-8 \
    -cp "$out/before/classes" -d "$out/probe" "$probe/ProcessProbe.java"
python3 -B "$d/gentle.py" taskset -c 3 java -XX:+UseSerialGC -cp "$out/probe:$out/before/classes" "$pkg.ProcessProbe"
python3 -B "$d/gentle.py" taskset -c 3 java -XX:+UseSerialGC -cp "$out/probe:$out/after/classes" "$pkg.ProcessProbe"
```

## Limits

The [probe](../../tools/handheld-process-probe/ProcessProbe.java) invokes the
reader with generated little-endian packets. Its [stand-ins](../../tools/handheld-process-probe/compile.py)
simulate AudioTrack and the callback queue. A hook inside the first write
issues real Java commands to a dummy process. There is no guest, OS pipe
timing, actual storage write or Palm `S` checkpoint test. A write already in
progress cannot be recalled. The check assumes ordered pause acknowledgements.
No downloads, game, firmware, user data, Gradle, SDK, APK, device, audible
playback, screen, FPS or live release checks.
