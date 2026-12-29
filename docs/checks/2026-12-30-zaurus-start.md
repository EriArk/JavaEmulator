# Sharp Zaurus launch, recovery and exit, 30 December 2026

Local Linux host work for [#147](https://github.com/EriArk/JavaEmulator/issues/147),
[#185](https://github.com/EriArk/JavaEmulator/issues/185) and [#136](https://github.com/EriArk/JavaEmulator/issues/136).
The [separate engines and prior sparse disk checks](2026-12-29-linux-portable.md)
still apply. Nothing was released or installed.

## Play and recovery

Both builds use the same [library](../../engines/zaurus/host/io/github/eriark/abyssme/zaurus/ZaurusLibrary.java)
and [disk preparation](../../engines/zaurus/host/io/github/eriark/abyssme/zaurus/ZaurusDisk.java).
The [runner](../../engines/zaurus/runner.cpp) extracts the kernel even on resume.
A raw 17,301,504-byte NAND or 17,317,904-byte DBK with the Sharp header is
therefore still requested. Size and header checks do not establish a bootable NAND.

| Installed card state | Play behavior |
| --- | --- |
| New card | Request missing NAND and complete HDD1 seed, accepting either installation order. Only this path prepares the Qtopia seed. |
| Existing Microdrive | Reopen the disk with NAND even if the seed is gone. |
| Compact disk backup | Restore into a temporary file and check it before publication. Keep the compact copy on validation failure. |
| Broken link, malformed disk, or session without its disk | Stop on open. Never prepare a replacement from the seed. |

The stock image has 7,999,488 sectors of 512 bytes. Opening checks the
4,095,737,856-byte size and MBR signature. It cannot certify the partitions,
journals, kernel or game. Concurrent preparation in the app process is
serialized. Keep external filesystem writers and backup operations stopped
during play. This does not provide a cross-process storage transaction.

## Exit

The [activity](../../engines/zaurus/host/io/github/eriark/abyssme/zaurus/ZaurusActivity.java)
claims the current session before running the worker. Late callbacks cannot
replace a newer game. [Save handling](../../engines/zaurus/session-save.h)
uses the existing three-word protocol. S with argument 0 replies with s
in place. S with argument 1 replies with X and returns on success, avoiding
a second write on teardown. Either S failure reports s with an error and
keeps the player open. Q still performs a final save for host shutdown.
A process being asked to quit keeps its command pipe until it exits.

## Host checks

- The [disk test](../../tools/zaurus-probe/DiskProbe.java) runs the application
  registry, card, Qtopia IPK parser, system importer, Play decision, actual
  Frond disk builder and extent decoder. Three separate JVMs used a generated
  IPK, tiny generated HDD1 tar, dummy DBK and sparse NAND. Two requests built
  one disk. The test read the EXT3 signature, wrote a marker at the last
  byte, removed HDD1 and recovered the marker and play count after reimport.
  It checked missing and malformed NAND, a dangling link, orphan session,
  damaged drive, invalid and valid extent backups and checkpoint retention.
  The activity, picker and setup offer use test doubles.
- The [exit test](../../tools/handheld-exit-probe/ExitProbe.java) exercised
  the actual activity, native packet reader and shared screen with stand-ins
  for the disk, Android views and child process. All 50 cases passed,
  including eleven for Sharp. They cover late starts, activity switching,
  failure and normal termination before and after readiness, one presented
  frame across two draws, failed save, retry and final Q.
- The [command test](../../tools/zaurus-probe/save.cpp) checked eight native
  cases with deterministic save results. The complete runner passed the
  portable host C++ syntax check. The source audit passed eleven methods
  over 126 routes and 90 shelf IDs.

## Reproduction

Use the prerequisites in the [Linux guest](2026-12-29-linux-portable.md)
and [exit](2026-12-30-handheld-exit.md) checks. Use a sparse-capable
filesystem. The [driver](../../tools/zaurus-probe/check.py) verifies the
Android stub and five local Java dependency jars. With the previously
prepared host stages and JVM stand-ins, run from the checkout root.

~~~sh
d=build/continuation-1229
source "$d/environment"
out=$(mktemp -d "$d/zaurus-check-XXXXXX")
"$d/job" python3 -B tools/zaurus-probe/check.py build/continuation-linux/host-zaurus/disk-test
"$d/job" c++ -Wall -Wextra -Werror -std=c++20 -Iengines/zaurus tools/zaurus-probe/save.cpp -o "$out/save"
"$out/save"
"$d/job" bash tools/linux-guest-probe/host.sh zaurus build/continuation-linux/verified-z "$out" runner
"$d/job" python3 -B tools/handheld-exit-probe/compile.py
"$d/job" java -cp build/continuation-hud/exit/current/classes ru.playsoftware.j2meloader.handheld.ExitProbe
"$d/job" python3 -B tools/resource-audit/test_audit.py
~~~

The recorded exit run redirected only the generated class and stub output
to a new directory under `build/continuation-1229`. No real NAND,
factory files or game was used. No guest boot, APK, Android UI, physical
input, real speaker, visible FPS, upgrade or Retroid result follows.
