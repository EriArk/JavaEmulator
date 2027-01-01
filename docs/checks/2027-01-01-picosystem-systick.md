# PicoSystem SysTick cost on Linux, 1 January 2027

Local source and host checks for #112 and #161, starting at `897c9de020a9`
on main. The [RC 13 recipe](2026-12-31-rc13-candidates.md#builder) uses
[PicoSystem portable](../../tools/remote-build/container-build.sh) for the
public candidate. The PicoSystem sources and probes matched `3118bf03`.
The [3–6 FPS readings](2026-12-31-rc13-candidates.md#retroid-pocket-classic)
belong to the December device run. No new Android or device measurement.

## Cost and change

In a separate Formula 1 run, 137 of 1,336 host PC samples landed in
`systick_tick` (1 ms ITIMER_PROF, non-PIE host probe, symbols from `nm`).
A second diagnostic wrapped calls from `cpu.c` with GNU ld
`--wrap=systick_tick`. It classified the active core's state before
forwarding every call. Calls within `nvic.c` during sleep are outside
this count. Neither diagnostic was linked into the timed runs.

| Calls from instruction timing | Before | After |
| --- | ---: | ---: |
| Counter disabled | 74,812 | 0 |
| Enabled, cycles below current value | 26,738,819 | 0 |
| Enabled, current value zero or reached in this instruction | 45 | 45 |

The [PicoSystem patch](../../engines/picosystem/portable/pico.patch)
uses the executing core's SysTick state directly. A disabled counter
stays still. An enabled counter still decrements on each instruction.
Only a strictly positive remainder can take the shortcut. Exact expiry,
reload, COUNTFLAG, pending interrupts and zero reload keep the existing
NVIC path. The shared timer, core scheduling, sleep, input polling,
display, audio and flash code are unchanged.

## Paired measurements

Linux x86-64, GCC 13.3.0, one logical CPU. The [step probe](../../tools/picosystem-probe/step-cost.c)
sums thread CPU time inside each `pico_step`, including the PCM callback.
It excludes loading, trace and image writes, flush and reopen. Each row
used fresh processes and separate scratch directories. A is the original
patch and B includes the SysTick change. Times are milliseconds of host CPU.

| Script | Order | A | B |
| --- | --- | ---: | ---: |
| [Formula 1 cold](../../tools/picosystem-probe/formula1-cold.seq) 1 | AB | 1,370.247 | 1,444.696 |
| Formula 1 cold 2 | BA | 1,501.604 | 1,383.641 |
| Formula 1 cold 3 | AB | 1,574.574 | 1,469.426 |
| [InkTide](../../tools/picosystem-probe/ink-tide.seq) | BA | 768.152 | 738.426 |
| [OrbitStop](../../tools/picosystem-probe/orbit-stop.seq) | AB | 1,452.233 | 1,380.558 |
| Formula 1 cold 4 | BA | 1,404.228 | 1,339.960 |

Formula 1 medians were **1,452.916 → 1,414.169 ms** (2.7% less CPU time).
Three pairs improved. The first took 5.4% longer. The ranges overlap and
the other games have only one pair each. The host was shared, with cooling
pauses and five busy lock attempts during the OrbitStop baseline.
Timed processes ran at nice 19 under the shared CPU lock in short slices
starting below 77 °C. Thread time excludes stopped time. CPU frequency
and competing load could still vary. These results do not predict ARM64 FPS.

## Regression checks

All eight Formula 1 traces matched byte for byte. Each of the 112 steps
recorded the button mask, timer, cycle accumulator and clock setting,
both cores' SysTick state, registers R0–R15 and instruction counts,
all stereo PCM samples and every returned image with its step number.
Final counts were 16,424,123 and 10,386,460 instructions at 1,792,000 µs.
The five video returns occurred at steps 33, 60, 89, 95 and 110. The
86,016 stereo frames included 9,592 first-channel changes. Trace SHA-256
was `851e13ca50b75fb2ccdae7d9e65a4cfbbe223f1f77f7a4fdd04a3df5ffca3637`.

The [earlier Formula 1 inputs and frame hashes](2026-12-30-picosystem-session.md)
matched. A, B and Left reproduced centre, right and centre at 1,504,
1,616 and 1,792 ms. Each run opened its own copy of the 20-point
save. All 4,100 bytes matched the original after flush and reopen.
No new high score was attempted. The original inputs remained unchanged.

The [two MIT cartridges](2026-12-30-picosystem-compatibility.md) also had
identical paired traces. InkTide returned video on 18 of 55 steps and
OrbitStop on 40 of 112. Both passed [capture checks](../../tools/picosystem-probe/test-colour.py)
with no PCM changes or save files.

* [Board checks](../../tools/picosystem-probe/test-board.c) passed on both
  builds. Eight SysTick cases on each core compared a two-cycle Thumb
  branch against the full NVIC routine and checked the other core.
  Existing timer, GPIO, display, ROM flash, PWM and PIO checks passed.
* [Restart](../../tools/picosystem-probe/test-restart.c) passed three
  launches on B. First wake was 5,000 µs and first poll was 65,002 µs
  with A down, then released. [Flash tests](../../tools/picosystem-probe/test-flash.cpp)
  passed synthetic write, restore, malformed record and failed write cases.

## Reproduction and limits

Scratch was `build/continue-0101/picosystem-cpu/`. It holds the local
`diagnostic.c`, `sample.log`, `count.log`, `count-new.log` and paired
traces. The 92 local MIT files
passed [runtime.validate_sources](../../engines/boards/runtime.py) for
`pico` at `b83786f856eafee9158300234145747169643dec`. Apply each patch
to a fresh verified subset. Both passed `git apply --check`. Only
`src/cpu.c` differed between the prepared trees. Use the host units,
includes and flags from [build.sh](../../engines/picosystem/portable/build.sh)
in scratch. Build once and substitute the second CPU object in the same
link position. Keep the machine and original portable probe objects.
The following shows the extra host link and comparison steps. Use absolute
paths for the checkout root, object directory and fixture paths. Follow
the workstation's shared lock and temperature limits for each command.

```bash
# From the prepared source directory, using the arrays from the host recipe.
pr="$root/tools/picosystem-probe"
objs=()
for unit in "${units[@]}" board offline; do
    objs+=("$work/${unit##*/}.o")
done
c++ "${flags[@]}" -std=c++17 -c "$pr/portable.cpp" -o "$work/probe.o"
cc "${flags[@]}" "${includes[@]}" -Wall -Wextra -Werror -c "$pr/step-cost.c" -o "$work/cost.o"
c++ "${link[@]}" -Wl,--wrap=pico_step,--wrap=pico_pcm "$work/probe.o" \
    "$work/cost.o" "$work/machine.o" "${objs[@]}" -lm -o "$work/measure"
# Use a new directory per run. Only Formula 1 needs the verified save copy.
PICO_TRACE="$out/trace" "$work/measure" "$rom" "$game" "$seq" "$out" >"$out/activity" 2>"$out/log"
grep '^step ' "$out/log" | tail -n 1
cmp "$before/trace" "$after/trace"
```

No downloads, APK build, distribution or live release check. The coordinator
still needs matched Retroid runs with Show FPS, guest progress against
wall time, touch and physical controls, audible output, pause/resume and
cold save recovery after a completed race. PiKart and sustained play were
outside this check.
