# Samsung bada OSP saves on worker return, 30 December 2026

Local Linux x86-64 checks for [#75](https://github.com/EriArk/JavaEmulator/issues/75)
and [#161](https://github.com/EriArk/JavaEmulator/issues/161). The OSP sources
started at the state of `65bf30f1` on main. Only [phone.cpp](../../engines/bada/osp/phone.cpp)
changed in the player.

## Missing progress

The [generated ARM guest](../../tools/bada-probe/storage.c) starts an OSP
application and one worker. Left-side presses advance through red, green
and blue. The worker returns at level 3. Only `OnAppTerminating` writes
the level and cumulative callback count as two bytes to `progress.tmp`,
closes it and renames it to `/Home/progress.bin`.

Previously `Phone::frame` marked the game as exited when `Run` returned.
The subsequent `stop()` skipped the termination callback. Reopening the
game after finishing would restore level 1. Normal returns now go through
the same single call to the termination handler as a host close. The later
probe or JNI stop remains safe to repeat. Explicit C `exit(0)` still
prevents re-entry. The storage API, file paths and save format are unchanged.

| Sequence | Before | After |
| --- | --- | --- |
| Host close on green | Level 1, count 1 | Level 1, count 1 |
| Fresh process, green then blue, worker returns at frame 3 | Stale level 1, count 1 | Level 3, count 2 |
| Another process loads the completed slot | Blocked by stale slot | No frame, level 3, count 3 |
| Right-side press calls explicit exit at frame 2 | Seeded bytes 1, 7 unchanged | Same |

The two new [native probe tests](../../tools/bada-probe/test.py) produced
one failure before and both passed after. The existing `test_hard_and_soft`
also passed on the changed player, including separate launches, tap,
save and restore for both calling conventions.

The [desktop test](../../tools/bada-probe/OspStorageTest.java) used the
real [OspPlayer](../../engines/bada/host/OspPlayer.java) and JNI. It queued
a tap during a requested 80 ms pause and allowed one frame already in flight.
No slot appeared during the pause. It resumed to green, closed while paused,
then started a second player in the same JVM with the same home. That player
restored green, reached blue and finished without a host close. The original
JNI run failed with `Unexpected checkpoint [1, 1]`. The changed run reported
`[1, 1]` and then `[3, 2]` with no temporary file left.

## Reproduction

Only original, generated guests were run. The new hard-float `storage.exe`
had 12 imports, 12 relocations and SHA-256
`97e2b17085aa9315303ffa1f5cc719c559b4c380f97881aab68fc3742ff231b5`.
I rechecked the three [bada-hle hashes](../../engines/bada/osp/prepare.py),
the [combined notice](2026-12-26-bada-osp.md), the pinned Dynarmic 6.6.2
archive of compiled objects from the [drawing check](2026-12-30-osp-playback.md)
and the previous Linux probe, JNI and two ABI fixtures against
`build/continuation-osp/final-binaries.log`. The initial failure also occurred
with that older probe. The comparison below links identical cached objects
except for `phone.o`. The original drawing build's `phone.o` had SHA-256
`54b643e9381ed162015e48f3e14810e015e35ba04435c5dcaeeb8c8a52aae9d7`.

Run from the checkout root with the [compatibility](2026-12-30-bada-compatibility.md)
and [input](2026-12-30-bada-input.md) caches, serial LLD, Clang 17, OpenJDK 17
and the workstation cooling wrapper. No download or SDK is needed with those
local inputs. Use a new ignored directory. This run used
`build/continuation-osp-storage`.

```bash
d=build/continuation-1229
source "$d/environment"
w=$(mktemp -d "$PWD/build/continuation-osp-storage-XXXXXXXX")
mkdir -p "$w"/{tmp,samples,before,after}
old=build/wave-review/adapter
prev=build/continuation-osp
play=build/continuation-osp-play
export TMPDIR="$w/tmp" pkg="$PWD/build/wave-review/pkg/usr"
export LD_LIBRARY_PATH="$pkg/lib/x86_64-linux-gnu"
export LIBRARY_PATH="$LD_LIBRARY_PATH:$LIBRARY_PATH"
export LP_NUM_THREADS=1 EGL_PLATFORM=surfaceless LIBGL_ALWAYS_SOFTWARE=1 MESA_SHADER_CACHE_DISABLE=true
export ARM_CLANG="$pkg/bin/clang-17" ARM_LLD="$PWD/$prev/ld-serial"
export JAVA_TOOL_OPTIONS="$JAVA_TOOL_OPTIONS -XX:+UseSerialGC -Djava.io.tmpdir=$TMPDIR"

python3 -B "$d/gentle.py" "$ARM_CLANG" --target=armv7-none-eabi -std=c11 -O1 -mthumb \
    -mfpu=vfpv3 -mfloat-abi=hard -ffreestanding -fPIC -Wall -Werror \
    -c tools/bada-probe/storage.c -o "$w/storage.o"
python3 -B "$d/gentle.py" "$ARM_LLD" -m armelf -shared --hash-style=sysv \
    -o "$w/samples/storage.exe" "$w/storage.o"
python3 -B "$d/gentle.py" g++ -std=c++20 -O1 -DNDEBUG -fPIC -Wall -Wextra -Werror -fvisibility=hidden \
    -Iengines/bada/osp -I"$old/hle/src" -I"$old/generated" -Ibuild/bada-osp/work/dynarmic/src \
    -Ibuild/wave-review/headers -c engines/bada/osp/phone.cpp -o "$w/phone.o"
python3 -B "$d/gentle.py" javac -proc:none -cp "$prev/classes" -d "$w/classes" \
    engines/bada/host/{OspCore,OspPlayer}.java tools/bada-probe/OspStorageTest.java

tail=("$play"/{cpu,surface}.o "$prev/drive.o" "$old"/{program,runtime,format}.o
      "$old"/{libdynarmic,libZydis,libZycore,libmcl,libfmt}.a -lEGL -lGLESv2)
for version in before after
do
    phone="$play/phone.o"
    [[ $version == after ]] && phone="$w/phone.o"
    python3 -B "$d/gentle.py" g++ -o "$w/$version/probe" "$old/main.o" -lz "$phone" "${tail[@]}"
    python3 -B "$d/gentle.py" g++ -shared -Wl,-z,defs,--exclude-libs,ALL,-soname,libabyssbada_osp.so \
        -o "$w/$version/libabyssbada_osp.so" "$old/frontend.o" "$phone" "${tail[@]}"
done
```

Run the two checks below once with `version=before` and again with
`version=after`. Both commands should fail on the original slot assertion
in the first run. For the separate ABI regression repeat only the Python
command with `version=after`, `samples="$prev/samples"` and `cases=test_hard_and_soft`.

```bash
version=before
samples="$w/samples"
cases="test_worker_save_on_return test_explicit_exit_preserves_slot"
python3 -B "$d/gentle.py" python3 -B - "$w/$version/probe" "$samples" $cases <<'PY'
from pathlib import Path
import sys, unittest
sys.path.insert(0, 'tools/bada-probe')
import test
test.PROBE, test.fixtures = Path(sys.argv[1]), Path(sys.argv[2])
suite = unittest.TestSuite(test.OspTests(case) for case in sys.argv[3:])
raise SystemExit(not unittest.TextTestRunner(verbosity=2).run(suite).wasSuccessful())
PY
python3 -B "$d/gentle.py" java -Djava.library.path="$w/$version" -cp "$w/classes" \
    io.github.eriark.abyssme.bada.OspStorageTest "$w/samples/storage.exe" "$w/$version/run"
```

## Limits

This covers one generated application, one worker and injected single taps.
The player offers no new background save. The game owns the write and rename.
No crash recovery, forced process death, power loss, backup, package reimport,
real game, audio, FPS, full suite, Android build, Retroid, upgrade or release
check. No changes to Marmalade, selection defaults or shared code.

## Partial game check on the same day

The [two-contact sequence](../../tools/bada-probe/gameplay.seq) continues a
local BadaDoom 1.0.0 save with the existing Linux OSP probe. A trial
confirmed movement with a second contact firing twice, reducing ammunition
from 50 to 48 at 100 health. The corrected sequence reached frame 246
(CRC32 `8e2cb463`) and created a second 25,350-byte file. The original
and the first file on the disposable card both retained SHA-256
`e8e6044bca8e6bcc534b221c2ad01d8b222c7cc422a8f855f751b62b44c02ed6`.
The second file was `6fe1ba2e38f7d50c06ceeca48408b3be0d6f8d79ad06624713f9a1741e0e574e`.
Its label and a cold load remain unverified. See the private
`build/continuation-1229/osp-progress/HANDOFF.md`, `gameplay.log` and
`card/.savegame`. No engine edits, Android run or redistribution.
