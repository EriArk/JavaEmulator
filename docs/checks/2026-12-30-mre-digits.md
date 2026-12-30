# MRE Calculator 1.2.0 button highlights, 30 December 2026

Linux x86-64 host check for #58 and #161 against existing private Android
x86-64 observations. The two CRC differences come from sampling the guest's
button highlights while their colours are still changing. Both answers are
already visible on the first frame after pressing `=`. No engine change.

| Input and result | Linux tick 6 | Linux split ticks 30–40 | Last recorded Android change |
| --- | --- | --- | --- |
| `7+5` → `12` | `04cfd378` | `d6d2b129` | `c-answer.log`, frame 80, `d6d2b129` |
| `7/5` → `1.4` | `ed03574a` | `16379f9b` | `c-div.log`, frame 160, `16379f9b` |

Keep the six-frame checks for the original input sequence. For these two
comparisons with the final Android samples, use tick 30 or compare the
expression and result rows separately.

## Input and timing

The [existing check](../../tools/mre-probe/test.py#L637) samples after six
frames. In the [frontend](../../engines/mre/portable/frontend.c),
`run_machine_frame` consumes at most one queued event per frame. The
[Linux probe](../../tools/mre-probe/digits.py) held the down times fixed
and varied only the releases. Each trial opened the original VXP on fresh
drives, ran six frames, then sent key 55, pen at
(212, 235) for addition or (212, 134) for division, key 53 and pen at
(212, 271). Down events were six frames apart. Paired input sent up before
the same frame. Split input sent up before the next frame. Tick 1 in the
table is the first frame after equals down. No more input followed its release.

The initial paired addition trace ended at tick 24, still changing. The
other three ran through tick 40. The paired and split traces matched at
all 43 shared CRC samples for addition and 59 for division. Raw pixels
matched at the sixth frame of each preceding input and on all 24 or 40
shared equals frames. Only split addition and both division runs reached
tick 30. This isolates the effect of delaying release by one frame. Exact Android input
times are unknown.

## Pixel evidence

Compared every split frame from tick 1 through 40 with tick 30. For
both calculations the only changing pixels were in the rightmost column
of buttons at x = 193–235. Coordinates are zero-based and inclusive.

| Button | Rows | Pixels differing at tick 6 | First tick matching through 40 |
| --- | --- | ---: | ---: |
| CE | 82–113 | 1,372 | 11 |
| + or / | 222–253 or 117–148 respectively | 1,372 | 23 |
| = | 257–288 | 1,360 | 30 |

That accounts for all 4,104 changed pixels in each case. All 18,240
bytes of display rows 39–76 stayed identical after equals down. Their
CRC32 was `52cb9709` for addition and `02583e74` for division. Reading
the native glyphs confirmed the expressions and answers in the table.
Before equals, the answer strip (rows 60–76) had CRC32 `687be0a7` for
both expressions. Pressing equals changed it to `93ab7d8f` for `12` and
`fdff884d` for `1.4`.

## Comparison with the saved Android run

The [Android sampler](../../tools/mre-probe/android/VxpScreen.java#L41)
packs presented pixels back to little-endian RGB565 and logs changed
CRC32 values at roughly 150 ms intervals. The comparisons use the native
240 × 320 image, excluding outer controls and FPS. The scaled PNGs were
inspected separately. A screenshot and the last log sample can show
different points in the animation.

The opening CRC was `b9ede572`. Addition ticks 20, 24 and 28 matched
Android frames 75, 77 and 79 (`c7192b97`, `3ae1160a`, `545a0a38`).
Division ticks 18, 21 and 27 matched frames 148, 151 and 156
(`f09a1571`, `c3cdf860`, `a3d13536`). The last addition match before
the plateau is the last sample in `c-add.log`. It already includes `12`,
so that log endpoint cannot serve as an expression-only reference.

## Offline reproduction

Linux x86-64, Python 3.12.3, glibc 2.39. Source inspection started at
`c72d78710538` on `main`. The frontend changed independently during this
check. Both versions read one event at most per frame. No frontend was
linked into this host test.

Use the [previously verified control library](2026-12-30-mre-type.md#offline-reproduction)
and the [pinned Calculator](2026-12-26-mre-portable.md#host-results).
The local host library SHA-256 was
`8998e5b41088c533474e9d4b6f546956694d746886cec1900ea875db4a616eb7`.
The unmodified 132,033-byte VXP SHA-256 was
`a768d24c21f06964d75879d3744e298a6855bebd98583c40b6979435c16d2f30`.
Private logs and raw frames are under `build/continuation-1229/mre-digits`.
`inputs.log` records the input hashes, `compare.log` the pixel checks
and `reference.log` the log matches and glyph inspection.
The read-only reference was the `evidence` directory of local test run
`20261230-181518-_96ecp7d`. Neither program nor captures are included.

From the checkout root with the local guard, recheck the saved pixels
without loading a library or VXP. Run each command while Godot is idle.

```bash
d=build/continuation-1229
source "$d/environment"
digits_leaf() {
    python3 -B "$d/gentle.py" taskset -c 0 python3 -B tools/mre-probe/digits.py "$@"
}
digits_leaf compare "$d/mre-digits"
```

For a fresh reproduction with the same verified inputs and shell, use
the following four short trials. The 24-frame option preserves the
original shorter trace. The default is 40. The recording function ran
once per case. After adding the `record` and `compare` subcommands, only
`compare` ran against the saved data.

```bash
export MRE_LIB="$PWD/$d/mre-type/control.so"
vxp=build/review-mre-agent/fixtures/Calculator.vxp
w=$(mktemp -d "$d/mre-digits/replay-XXXXXXXX")
digits_leaf record "$vxp" "$w" add paired --tail 24
digits_leaf record "$vxp" "$w" add split
digits_leaf record "$vxp" "$w" divide paired
digits_leaf record "$vxp" "$w" divide split
digits_leaf compare "$w"
```

Only host frames were compared byte for byte. Matching Android checksums
support the same image at the sampled points. No fresh Android run, input
queue test, hardware validation, other arithmetic, audio, packaging or
release check was performed.
