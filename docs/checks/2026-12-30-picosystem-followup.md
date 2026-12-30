# PicoSystem input timing after restart, 30 December 2026

Local Linux x86-64 check for #112 and #161 on main, starting at
`5de289fbdd21`. This concerns the optional portable core. The
[earlier colour checks](2026-12-30-picosystem-compatibility.md) reopened
the image without stepping the guest on the second launch.

## Reproduction of the missed press

The [restart test](../../tools/picosystem-probe/test-restart.c) generates a
two-block UF2 with a short Thumb program. It opens the same image three
times in one process through `pico_open`, runs nine 16 ms steps per session
and calls `pico_close`. A is down from 64 to 128 ms. The guest reads the
inter-core FIFO status at boot and on its first wake. After 13 waits for
an event (WFE) it records the timer and GPIO 18, then keeps polling until
close. The unmodified core returned exit code 1.

| Launch | FIFO status before and after first wait | First wake (µs) | First button poll (µs) | A at first and last polls |
| --- | --- | ---: | ---: | --- |
| Cold | 2 → 3 | 5,000 | 65,002 | down → up |
| Second | 3 → 3 | 1,000 | 61,002 | up → up |
| Third | 2 → 3 | 2,000 | 62,002 | up → up |

Closing at 144 ms left part of the interpreter's 5 ms wake interval in
the next session. That moved the first poll ahead of the injected press.
The previous boot ROM notification timestamp also survived the timer
reset. Subtracting it from the new clock could make the readiness word
appear immediately (status 3 instead of 2). The
[patch](../../engines/picosystem/portable/pico.patch) clears elapsed sleep
time and starts the notification interval at the new guest time in
`dual_core_init`. It leaves both intervals and the input mapping unchanged.

## Result and limits

The revised patch passed `git apply --check`. Of the 92 patched source
files, only `src/cpu.c` differed from the cached tree. With that one object
replaced, the same test object returned exit code 0. All three launches
reported status 2 → 3, first wake at 5,000 µs and first poll at 65,002 µs.
All three read A down at that poll and up at the final poll.

This demonstrates a missed first sample in the generated program. It
does not establish that a whole tap was lost in a particular game.
No other game, colour, sound, save or replay runs, clean rebuild, Android
build, device, physical controls, Show FPS or release checks. No public
selection, default core, source pin or packaging change.

## Repeat on this workstation

All 92 local MIT pico-emulator files matched the [source pin](../../engines/boards/runtime.py)
at `b83786f856eafee9158300234145747169643dec` via
`runtime.validate_sources('pico', files)`. The [GPL-2.0-only guest](../../engines/rp2040-boot/README.md)
matched the [catalogue](../../archive/packages/baseline.json) SHA-256
`424025ac8f22c269e77ce60465360df5fa4ae728a2bc49711232c68fd380d750`.
Both runs generated the same 1,024-byte UF2 in fresh directories, SHA-256
`830e76e75a680513e70a285ca3a0bb76f13bb0d76e3dd1974d563f4a2b453d8c`.
Neither directory contained a save. No download, private firmware or
game collection is needed.

The following uses the local thermal gates, cached host objects and
read-only variables from the earlier check. Run in Bash from the checkout.

```bash
set -e
source build/continuation-pico/vars
d=build/continuation-1229
source "$d/environment"
mkdir -p build/continuation-pico-life
life=$(mktemp -d build/continuation-pico-life/run-XXXXXXXX)
export TMPDIR="$PWD/$life"
python3 -B "$d/gentle.py" python3 -B - "$life/fixed" <<'PY'
from pathlib import Path
from hashlib import sha256
import sys
sys.path.insert(0, 'engines/boards')
import runtime
files = runtime.read_tree(Path('build/boards/sources/pico'))
runtime.validate_sources('pico', files)
rom = Path('build/rp2040-boot/assets/rp2040/guest.rom').read_bytes()
assert sha256(rom).hexdigest() == '424025ac8f22c269e77ce60465360df5fa4ae728a2bc49711232c68fd380d750'
runtime.write_files(Path(sys.argv[1]), files)
PY
python3 -B "$d/gentle.py" git apply --check --directory="$life/fixed" "$pt/pico.patch"
python3 -B "$d/gentle.py" git apply --directory="$life/fixed" "$pt/pico.patch"
python3 -B "$d/gentle.py" cc -Wall -Wextra -Werror "${flags[@]}" "${inc[@]}" \
    -c "$pr/test-restart.c" -o "$life/test-restart.o"
python3 -B "$d/gentle.py" cc "${flags[@]}" "${inc[@]}" \
    -c "$life/fixed/src/cpu.c" -o "$life/cpu.o"
for i in "${!objs[@]}"; do
    if [[ ${objs[i]} == "$cache/obj/cpu.o" ]]; then objs[i]="$life/cpu.o"; fi
done
"$d/job" c++ "${link[@]}" "$life/test-restart.o" "$cache/machine.o" "${objs[@]}" -lm -o "$life/new"
python3 -B "$d/gentle.py" "$life/new" "$rom" "$life/restart"
```

To reproduce the failure, omit the object replacement loop and use a fresh
directory. The cached `cpu.o` predates this fix.
