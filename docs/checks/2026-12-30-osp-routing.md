# Samsung bada OSP input routing, 30 December 2026

Local source for #75 and #161 on main, starting at `b3cbcca4b818`.
The [native two-contact check](2026-12-30-osp-session.md) and [earlier
single-contact pause check](2026-12-30-bada-input.md) used different
runners. Neither guest was run here.

## Input and session rules

[HandheldScreen](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldScreen.java)
uses Android pointer IDs 0–31 and adds 32 to the eight possible
[controller zone](../../app/src/main/java/ru/playsoftware/j2meloader/input/ControllerZones.java)
slots. The hook on this revision is `guestTouch`.
[BadaActivity](../../engines/bada/host/BadaActivity.java) opts into that
path only for OSP. It translates host down, up and move (0, 1, 2) to
OSP press, release and move (0, 2, 1). The mapped Touch key (FIRE) keeps
its own pen at (400, 240). Its synthetic lift retains that position.
Direct lifts use the supplied final coordinates. Cancel produces one
lift at each stored finger position. Controller zones keep their own
lifetimes. The Marmalade command path is unchanged.

[OspPlayer](../../engines/bada/host/OspPlayer.java) admits two sources
in press order, using the first free point ID. A third source must press
again after a slot frees. No move or lift can claim a slot. A run of
moves keeps the newest coordinates for each point in its original
queue position. Keys and touch edges end the run. The 128-entry queue
reserves two lifts. A full queue can drop a new press, a move or a
whole key pair. Normal playback still takes one event per frame after
the first frame.

[HandheldActivity](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/HandheldActivity.java)
releases controls before pausing. The player clears pending gestures and
ownership, then puts lifts for points already taken by the worker ahead
of keyboard events. The positions come from the worker, even when the
UI has already reused an ID. An in-flight frame can finish. Explicit new
taps and text entered while paused can still run on resume. On host
close, the worker releases outstanding points before native stop without
requesting another frame. A guest return or exception goes straight to
teardown.

[OspCore.finger](../../engines/bada/host/OspCore.java) takes the point ID
first. [JNI](../../engines/bada/osp/frontend.cpp) passes it last to
[Phone::touch](../../engines/bada/osp/phone.h). The native entry point
has a new name. Rebuild Java and native code together for integration.
An older three-argument JNI library cannot handle this call.

## Linux probe

[Source preparation](../../engines/bada/tests/osp-routing/prepare.py)
uses the [lifecycle probe's stub generator](../../tools/handheld-lifecycle-probe/compile.py)
in scratch, with its own compilation suppressed. The
[Java probe](../../engines/bada/tests/osp-routing/RoutingProbe.java.in)
installs an OSP player directly into a BadaActivity subclass and starts
the shared session. The screen, activity, ControllerInput, ControllerZones,
player thread, OspCore and JNI frontend are production sources. View
events, the identity transform, UI, settings and storage dependencies are
stand-ins. Key 96 is mapped to FIRE in the test. Key 97 and the left stick
have explicit zones. Axis values enter ControllerInput directly.

The [host sink](../../engines/bada/tests/osp-routing/phone-sink.cpp)
includes the frontend with the generated JNI declarations in the same
translation unit. It implements the Phone methods against the real
header and records their arguments. Each fake frame waits for the test
to submit the next burst. The first frame is empty. Stop reports any
final releases separately. No guest instructions, EGL or archive loader
run. Keep this host-only library in scratch.

## Results

Five groups passed with `-Xcheck:jni` on
`17.0.21.1+2-1-24.04.1-Ubuntu`. The generated `finger` descriptor was
`(IIII)V`. The sink also checked the order of these four integers by
comparing point IDs, callback types and coordinates at the Phone boundary.

| Group | Observed at the sink |
| --- | --- |
| Fingers | IDs 31 and 5 took points 0 and 1. Reordered moves updated each point. ID 1 was ignored even after a lift. ID 16 reused point 0 while 5 retained point 1. A key pair separated two move bursts and cancel lifted both fingers at their last positions. |
| Controller | Held stick and FIRE occupied separate points. A rejected zone button could not release a later real finger. Cancel lifted the clamped finger at (799, 0) while the stick stayed down. Clearing the pad lifted the zone button and stick. A configuration change released a finger and FIRE. |
| Pause | Pending moves, a lift and an ID reuse were discarded. Repeated pauses, including one between releases, gave one lift each at (13, 14) and (23, 24), then A and B key pairs and a new tap. Late move and lift produced no extra events. |
| Capacity | With both contacts held, 64 requested characters yielded 63 intact key pairs followed by both lifts. A rejected press produced no later move or lift. A fresh tap worked. |
| Replacement | Preparing a second activity during a paused frame closed the old player. Its stop reported only the two releases at (400, 240) and (55, 56). The new player started with an empty frame, accepted a fresh tap on point 0 and stopped without extra events. Both workers joined. |

The first run stopped in the controller group. The expected X for
half stick deflection was 240. The shared float calculation
`(239.5f / 799) * 799` rounds to 239. The test now expects 239 for
both move and lift. I also added the two-finger cancel across a key
pair. Only the probe class was recompiled for the final run. The
original logs are `run-first.log` and `run.log` in the directory below.
`verified.sha256` records the production adapter files, Phone header,
probe sources, generated JNI header and final log. The final log SHA-256
was `b5696c41aa68325e0f5e63c1f11b8980944ec5338acd39e8001eb13f86fcc1fd`
including the workstation's temporary directory in the JVM options.

No Android build, device, physical controls, real window events, remap
persistence, display, FPS, audio, game, saves, Marmalade execution or
release state was checked. The actual native touch callbacks and guest
response to shutdown releases remain untested with this route.

## Reproduction

From the checkout root in Bash on Linux x86-64, use Ubuntu OpenJDK
17.0.21.1 targeting Java 11 and G++ 13.3.0. The only external source
header is the cached `elf_loader.h` from bada-hle
`0b3fafa406720012b81c64bae13695d4356607c1`. Its SHA-256 matched the
[local pin](../../engines/bada/osp/prepare.py). The original ignored
directory was `build/continuation-1229/osp-route`. Use a fresh directory
under it for another run. Each CPU step uses the shared lock separately.

```bash
set -eo pipefail
d=build/continuation-1229
source "$d/environment"
p=engines/bada/tests/osp-routing
mkdir -p "$d/osp-route"
w=$(mktemp -d "$PWD/$d/osp-route/verify-XXXXXXXX")
mkdir "$w"/{tmp,classes,headers}
export TMPDIR="$w/tmp"
export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS% -Djava.io.tmpdir=*} -XX:+UseSerialGC -Djava.io.tmpdir=$TMPDIR"
run=(python3 -B "$d/gentle.py" taskset -c 3)
printf '%s  %s\n' d7904ee7a9cce6d9bfd27f8a2e6f2d3da2b40b3517b212d739943721809f7ce2 \
    build/wave-review/adapter/hle/src/elf_loader.h | "${run[@]}" sha256sum -c -
"${run[@]}" python3 -B "$p/prepare.py" "$w"
"${run[@]}" javac -proc:none --release 11 -encoding UTF-8 -h "$w/headers" -d "$w/classes" @"$w/sources" 2>&1 | tee "$w/java.log"
"${run[@]}" g++ -std=c++20 -O0 -Wall -Wextra -Werror -fPIC -shared -Wl,-z,defs \
    -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" -Ibuild/wave-review/adapter/hle/src \
    -include "$w/headers/io_github_eriark_abyssme_bada_OspCore.h" \
    "$p/phone-sink.cpp" -o "$w/libabyssbada_osp.so" 2>&1 | tee "$w/native.log"
"${run[@]}" java -Xcheck:jni -Djava.library.path="$w" -cp "$w/classes" \
    io.github.eriark.abyssme.bada.RoutingProbe 2>&1 | tee "$w/run.log"
```

## Packaging

The [portable native symbol list](../../tools/portable_cores.py) now requires
`OspCore_finger` alongside inspect, start, stop, frame and key. The old
`OspCore_touch` cannot substitute for the new entry. The focused Java name
check passed on Linux with `PYTHONPATH=tools python3 -B -m unittest test_portable_cores.PortablePackaging.test_inventory_matches_java_methods`.
It examines the source declarations. The host JNI probe above additionally
checks the descriptor and argument order. The Android ELF and final DEX still
require a matching rebuild and artifact verification.
