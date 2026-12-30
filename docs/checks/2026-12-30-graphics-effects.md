# LCD intensity at the bottom of the slider

2026-12-30 · #191 · Local working tree on main · Linux JVM only

## What reached the renderer

The display menu (`GameSettingsPages.screenEffectChoice`) passes an integer
from 0 to 100 to `screenEffectIntensity`. The default is 70 and the mode
defaults to Off. [Shared graphics profiles](../SHARED_PROFILES.md#graphics-contents-and-engine-support)
store the mode and intensity separately. `SharedProfiles.Store.resolve`
applies game overrides and `DisplayPreview.copyPicture` copies both fields
for a reversible trial. Java Canvas, HandheldScreen and the optional
`ScreenshotEffect` export all call [LcdEffect.draw](../../app/src/main/java/ru/playsoftware/j2meloader/ui/LcdEffect.java).
These callers were inspected in source. The probe starts at draw.

The gray wash used to round to alpha zero at 1–6% for LCD Soft and 1–2%
for LCD Classic. The grid intentionally disappears at 2× or less to prevent
aliasing. At higher scales its own alpha can also round to zero. In those
cases an enabled effect submitted only transparent paint.

The wash now has a minimum alpha of 1/255 after the existing Off and zero
checks. This applies at every scale, including when the grid already contributes.
All previously positive wash values, grid strengths and positions are unchanged.
The change leaves the preset definitions, defaults and saved values intact.

## Host comparison

The [probe](../../tools/graphics-probe/LcdEffectProbe.java) calls the production
method on a generated 8 × 6 source area at zero rotation. Four small Java
stand-ins record the paint arguments for the rectangle and lines. Each cell
counts fully transparent draws among all 100 positive integer strengths.

| Mode | 1× before | 2× before | 3× before | 4× before | After at each scale |
| --- | ---: | ---: | ---: | ---: | ---: |
| LCD Soft | 6 | 6 | 2 | 1 | 0 |
| LCD Classic | 2 | 2 | 1 | 0 | 0 |

The original class failed with 20 transparent draws out of 800 (exit 1).
The changed class had zero (exit 0). The wash never decreased with increasing
strength. The grid stayed absent at 1× and 2×. Fourteen additional cases
checked exact paint values or absent calls for Off, an invalid mode, zero,
out-of-range values, low strengths, the default and full intensity.

## Separate source finding for #191

With Smooth selected and interpolation enabled, `ImagePresets.apply` keeps
interpolation on and sets `screenFilter`. The Java GLES
[enhanced draw](../../app/src/main/java/javax/microedition/lcdui/Canvas.java#L1234)
binds the returned texture directly. [EnhancementPipeline.configure](../../app/src/main/java/javax/microedition/lcdui/graphics/EnhancementPipeline.java#L286)
sets nearest sampling. The Java caller skips `presentTexture`, where the
pipeline can select linear sampling. A comparison of the same enlarged
checkerboard with interpolation on and off would isolate this path. This check did not change the GLES caller or measure GPU output.

## Reproduction

Run from the repository root. The local environment supplied OpenJDK
17.0.21.1 with one active processor and a 160 MiB heap. Each invocation
used the shared lock at nice 18 with short bursts below the workstation
thermal limits. The baseline file matched the working copy before editing.
The final comparison used `build/continuation-1229/graphics-effects-191.lzMQGM`.

```bash
d=build/continuation-1229
source "$d/environment"
out=$(mktemp -d "$d/graphics-effects-191.XXXXXX")
f=app/src/main/java/ru/playsoftware/j2meloader/ui/LcdEffect.java
git show "c7adb310:$f" > "$out/LcdEffect.java"
python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC -proc:none --release 11 \
    -d "$out/before" "$out/LcdEffect.java" tools/graphics-probe/android/graphics/*.java \
    tools/graphics-probe/LcdEffectProbe.java
# Expect the assertion about 20 fully transparent draws.
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -cp "$out/before" LcdEffectProbe
python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC -proc:none --release 11 \
    -cp "$out/before" -d "$out/after" "$f"
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -cp "$out/after:$out/before" LcdEffectProbe
```

The test measures submitted alpha. Blending and display rounding can still
leave individual pixels unchanged, and adjacent slider values can share the
same alpha. Perceptibility, Android rasterization, exported images, UI trials,
profile persistence, GPU shaders and other scales were outside this check.
No game files, external assets, Gradle, SDK, APK, emulator or device were used.
Release state and prior device results were not rechecked.
