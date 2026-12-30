# Epoch speaker output after a portable restore

30 December 2026 · #100 and #161 · local Linux x86-64 on shared `main` at
`f695b1185cec`. Follow-up to the [portable slot checks](2026-12-30-early-handheld-saves.md).

The Epoch timer resets its output to zero and toggles bit 0 on expiry.
The [adapter](../../engines/gameking/portable/epoch.cpp) treats any nonzero
output as high. A v1 slot with `m_to = 2` and a recomputed payload CRC32
passed both `retro_unserialize` and `pocket_can_replace_state`. The timer
then alternated between 2 and 3. All 800 stereo pairs in the next frame
were 16,384 on both channels. The unmodified slot produced 97 transitions
between 0 and 16,384 within that frame.

The board validator now rejects values above 1 on both paths. The v1 file
still has 3,024 bytes. The output byte is at offset 154, including the
28-byte header. I checked `offsetof(EpochCpu, m_to)` in the cached header.
This case requires a matching checksum. No ordinary save was observed to
produce an invalid output.

The [regression test](../../tools/gameking-probe/test_epoch_restore.py) uses
only [generated Epoch instructions](../../tools/gameking-probe/fixtures.py).
It checks every value from 2 through 255 with a fresh CRC32. All 254 were
rejected for load and replacement. The live state stayed byte-identical.
The first two frames produced valid slots with output 1 and 0 respectively.
Both loaded and resaved exactly after closing and reopening the core.
Right + button 2 and release matched uninterrupted execution for all pixels,
stereo samples and state bytes. Both the candidate and the previous library
provided the reference slots in separate runs.

## Reproduction

Use Bash at the checkout root with the [cached Linux objects](2026-12-30-gameking-mix.md#reproduction).
The 13 GMaestro and MAME CPU inputs matched the [manifest](../../engines/gameking/portable/inputs.sha256).
Offline generation with `prepare.epoch_cpu` matched the cached `epoch/`
directory. Before editing, compiling just `epoch.cpp` with the flags below
matched the cached `candidate/epoch.o` byte for byte. The baseline test
should fail with `TO=2 replace=True load=True PCM levels=[16384]`.

```bash
set -euo pipefail
umask 077
d=build/continuation-1229
source "$d/environment"
p=engines/gameking/portable
t=tools/gameking-probe/test_epoch_restore.py
a=build/continuation-early-save/candidate
r=build/review-gameking-agent/obj
m=build/continuation-gameking-mix
lib=libabyssgameking_portable.so
o=$(mktemp -d "$PWD/build/continuation-early-restore.XXXXXX")
export TMPDIR="$o"
python3 -B "$d/gentle.py" bash -e -o pipefail -c '
    grep -E " (maestro/|mame/src/devices/cpu/upd7810/)" "$1/inputs.sha256" |
        (cd build/gameking-portable/sources && sha256sum -c --quiet -)
' _ "$p"
if python3 -B "$d/gentle.py" python3 -B "$t" --lib "$m/$lib" >"$o/before.log" 2>&1
then
    exit 1
fi
grep -Fx 'AssertionError: TO=2 replace=True load=True PCM levels=[16384]' "$o/before.log"
python3 -B "$d/gentle.py" g++ -std=c++17 -O1 -Wall -Wextra -Werror -Wpedantic -fPIC \
    -I"$r" -Ibuild/gameking-portable/sources/maestro/src -c "$p/epoch.cpp" -o "$o/epoch.o"
python3 -B "$d/gentle.py" g++ -shared -Wl,--gc-sections,-z,defs,-soname,"$lib" \
    -o "$o/$lib" "$a"/{machine,frontend}.o "$m/timetop.o" "$a/hartung.o" "$o/epoch.o" \
    build/continuation-leapster/integration/leapster-*.o build/continuation-vsmile/join/vsmile-*.o \
    build/continuation-gamecom-play/gamecom.o build/gamecom-check/bin/{sm8521,audio}.o \
    build/tiger-check/{sharp,segments,microvision,brick}.o build/continuation-gameking-audio/run.J1w54A/core65.o \
    "$r"/{cpu-*,epoch-*,src-machine.cpp}.o build/review-segments-agent/obj/liblcd.a -lz -lm -pthread
python3 -B "$d/gentle.py" python3 -B "$t" --lib "$o/$lib"
python3 -B "$d/gentle.py" python3 -B "$t" --lib "$o/$lib" --previous "$m/$lib"
```

The ignored directory `build/continuation-early-restore/run.28eECM/` holds
`baseline.log`, `local.log`, `cross.log` and `digests`. Library SHA-256 values
were `030cb1e8de9acbdee60f95b7a3ff174c9ca037f27fff0aef661f282817f9b5e7`
before and `fa8ccb7203f805cd44976ea9827fb6cce333492a002eacb6f1e7490002369a7b`
after.

Only the Epoch machine API and its decision to allow slot replacement were
tested in one process per invocation. No actual slot writes, user data,
firmware, games, Hartung, JNI, Android, device, speaker playback, physical
controls, Show FPS, upgrade or release checks.
