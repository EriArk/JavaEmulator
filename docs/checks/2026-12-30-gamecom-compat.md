# Game.com clip timing, 30 December 2026

Local Linux host only, #93 and #161. This follows the [standalone
adapter](2026-12-29-gamecom-portable.md) and [mixer restore
checks](2026-12-29-gamecom-restore.md). The [probe](../../tools/gameking-probe/test_gamecom_clip.py)
generates all SM8521 instructions, two system images and both 32 KiB
cartridges in a temporary directory. No original game, firmware or recorded
sound was used. All six cached Cub Spiele.Com files at
`ea2af5b1506df4ffd1fdbb64c74fe70e7fb7b7db` matched the
[input list](../../engines/gameking/portable/inputs.sha256).

## Result

The guest starts a slot 2 clip at CPU cycle 123,076 in the second frame.
It either starts from silence or interrupts a slot 1 clip. The control
rewrites the unchanged sound control register at cycle 123,060. This
advances the mixer. The other program spends the same six cycles writing
zero to R0. No 44.1 kHz sample falls between the write and clip entry.

The [adapter](../../engines/gameking/portable/gamecom.cpp) used to replace
the sample queue before mixing the elapsed part of the frame. It now
advances the mixer to the guest cycle before replacing the queue.

| Second frame | Differing 48 kHz stereo pairs before | After | Slot 2 samples consumed before | After |
| --- | ---: | ---: | ---: | ---: |
| Start after silence | 800 of 800 | 0 of 800 | 735 | 366 |
| Replace slot 1 | 800 of 800 | 0 of 800 | 735 | 366 |

Of 735 mixer samples in the second frame, 369 precede the request.
After resampling, the first audible pair in the silence case is at
zero-based index 401. For all four programs a close, reopen and reload
after frame one reproduced the entire next LCD, PCM and checkpoint.
The candidate also loaded a 66,212-byte checkpoint from the previous
library taken **after** replacement. Immediate resave and the next
LCD, PCM and checkpoint matched the previous library byte for byte.
An existing checkpoint keeps its recorded playback position.

## Reproduction

On this workstation use the cached host objects from 29 December.
Only `gamecom.cpp` was recompiled. Each short command uses the shared
lock and nice level 18 through `gentle.py`. Running the probe against the
previous library should fail both comparisons. Run the remaining commands
separately.

```bash
umask 077
ulimit -c 0
d=build/continuation-1229
source "$d/environment"
export TMPDIR="$PWD/build/continuation-gamecom-play"
mkdir -p "$TMPDIR"
base=build/continuation-gamecom-restore/trial.so
old=build/review-gameking-agent/obj
probe=tools/gameking-probe/test_gamecom_clip.py
python3 -B "$d/gentle.py" bash -ec 'grep "cub/" engines/gameking/portable/inputs.sha256 |
    (cd build/gameking-portable/sources && sha256sum -c -)'
python3 -B "$d/gentle.py" python3 -B "$probe" --lib "$base"
python3 -B "$d/gentle.py" g++ -std=c++17 -Wall -Wextra -Werror -Wpedantic -fPIC -O1 \
    -Ibuild/gameking-portable/sources/cub/src -c engines/gameking/portable/gamecom.cpp -o "$TMPDIR/gamecom.o"
python3 -B "$d/gentle.py" g++ -shared -Wl,-z,defs -o "$TMPDIR/trial.so" "$TMPDIR/gamecom.o" \
    build/gamecom-check/bin/{machine,sm8521,audio}.o build/tiger-check/{sharp,segments,microvision,brick}.o \
    "$old"/{core65,cpu-*,epoch*,hartung,src-machine.cpp,timetop}.o build/review-segments-agent/obj/liblcd.a -lz -lm
python3 -B "$d/gentle.py" python3 -B "$probe" --lib "$TMPDIR/trial.so"
```

For the separate compatibility check use the same shell and generated guest.

```bash
python3 -B "$d/gentle.py" python3 -B - "$base" "$TMPDIR/trial.so" <<'PY'
from pathlib import Path
import sys
from tempfile import TemporaryDirectory
sys.path.insert(0, 'tools/gameking-probe')
from test_gamecom import Host
from test_gamecom_clip import guest
from test_gamecom_restore import MIXER, SIZE, step
old, new = map(Host, map(Path, sys.argv[1:]))
with TemporaryDirectory() as tmp:
    folder = Path(tmp).resolve()
    path = guest(folder, playing=True, sync=False)
    assert old.start(path, folder)
    step(old, 0)
    _, _, state = step(old, 0)
    assert len(state) == SIZE and state[MIXER + 77] == 2
    expected = step(old, 0)
    old.close()
    assert new.start(path, folder) and new.load(state) and new.save() == state
    assert step(new, 0) == expected
    new.close()
PY
```

| Linux host library | SHA-256 |
| --- | --- |
| Previous | `183a7dd4e23b1816fc1a346726f4ec64722c5dcfb4c36f35a47997bd66416fb2` |
| Candidate | `f5ccc53db60b656b4eb21f0506deb9ce377d8d0c539ca8ac9b88ca951744ef93` |

One separate observation on the previous library used the [two-slot
diagnostic](../../tools/gameking-probe/test_gamecom.py). After three
frames holding A, `pocket_slot()` returned 2 at save, 0 immediately
after reopening and loading, then 2 after one more frame holding A.
The [frontend](../../engines/gameking/portable/frontend.c) samples the
slot after the frame. Slot handling was left unchanged.

This compares generated PCM in memory. No speaker, original hardware,
Pocket Pro, retail game, shared regression suite, Android build, JNI,
Retroid, packaging or release state was checked.
