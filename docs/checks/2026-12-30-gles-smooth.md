# Smooth sampling with Java GLES frame interpolation

2026-12-30 · #191 · Local working tree on main · Linux software GLES only

## Cause and scope

The [earlier source finding](2026-12-30-graphics-effects.md#separate-source-finding-for-191)
reproduced with an 8 × 8 opaque black and white checkerboard generated in memory.
The plain [Canvas](../../app/src/main/java/javax/microedition/lcdui/Canvas.java)
draw selected linear sampling for Smooth. With interpolation enabled,
`drawEnhancedFrame` drew the returned texture directly with its nearest filters.
This also affected real frames between interpolation windows.

Canvas now reads the volatile filter flag on the GL thread and calls the existing
[EnhancementPipeline.presentTexture](../../app/src/main/java/javax/microedition/lcdui/graphics/EnhancementPipeline.java)
with `filter && !fsr`. This selects sampling only for the final draw and restores
nearest sampling on the pipeline texture. The pipeline already handles deferred
sharpening and excludes retro shaders from smoothing. The caller still rebinds
the Canvas shader for surface callbacks. The pipeline, presets, shader assets,
interpolation timing and ordinary draw code are unchanged.

## Host method

The [probe](../../tools/graphics-probe/smoothing/SmoothProbe.java) compiles the
renderer methods from `onDrawFrame` through `updateFilter` verbatim in a small
host class. It runs both branches with the production `ShaderProgram`,
`EnhancementPipeline`, `FrameInterpolationClock`, `InterpolationLoadGuard` and
repository shader sources. [Preparation](../../tools/graphics-probe/smoothing/prepare.py)
provides Android stand-ins, fixed timestamps, a controllable presentation
fence and JNI bindings to the installed GLES library. A
[32 × 32 EGL pbuffer](../../tools/graphics-probe/smoothing/probe.c) used the
surfaceless platform with softpipe, OpenGL ES 2.0, Mesa 25.2.8-0ubuntu0.24.04.5.
The two identical submissions were ready at 0 and 50 ms. The midpoint draw
used 75 ms and verified that the pipeline was animating. A late fence then
exercised the skip path. No window, downloaded data or game files were used.

## Readback

Each 4× case drew Pixel sharp, Smooth, then Pixel sharp again on the same
submission. The counts below are pixels with a red channel between 1 and 254
out of 1,024 pixels. The probe also compared all RGBA bytes against the
corresponding plain reference.

| Smooth at 32 × 32 | Before | After |
| --- | ---: | ---: |
| Interpolation off | 1,008 | 1,008 |
| Interpolation on, first frame reused | 0 | 1,008 |
| Interpolation on, midpoint | 0 | 1,008 |
| Interpolation on, late fence | 0 | 1,008 |
| Interpolation off again | 1,008 | 1,008 |

The three enhanced Smooth draws and a separate 8 × 8 to 4 × 4 Smooth
minification failed against the plain references before the fix (exit 1).
All four matched byte for byte afterwards (exit 0). Pixel sharp and the
restored image matched throughout. With FSR enabled at 4 × 4, the fallback
remained nearest in both runs. This size bypasses upscaling and sharpening.

After every draw the probe checked the active Canvas program, texture unit
zero, the expected kind of bound texture and both minification and magnification
filters. The enhanced texture always returned to nearest, including immediately
after Smooth. The plain texture kept the selected filter. No GL errors surfaced.

## Reproduction

From the repository root with the local low-heat wrappers and OpenJDK
17.0.21.1. Each compiler or test invocation used the common lock at nice 18
and short bursts starting below 73.5 °C. The JVM used one active processor
and a 160 MiB heap. The original files matched `e24a9e6cf3df`. The local comparison used
`build/continuation-1229/gles-smooth-191.8kNF76` and reused the unchanged
classes and JNI library between runs. These commands start in a fresh directory.

```bash
d=build/continuation-1229
source "$d/environment"
out=$(mktemp -d "$d/gles-smooth-191.XXXXXX")
probe=tools/graphics-probe/smoothing
j=app/src/main/java
p="$j/javax/microedition/lcdui"
git show "e24a9e6cf3df:$p/Canvas.java" > "$out/Canvas.java"
python3 -B "$d/gentle.py" python3 -B "$probe/prepare.py" "$out/before" "$out/Canvas.java"
python3 -B "$d/gentle.py" cc -std=c11 -fPIC -shared -Wall -Werror \
    -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" -I"$probe" "$out/before/bindings.c" \
    /lib/x86_64-linux-gnu/{libGLESv2.so.2,libEGL.so.1} -o "$out/mesa.so"
python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC -proc:none --release 11 \
    -d "$out/before" "$out/before/"*.java "$p/graphics/"{EnhancementPipeline,ShaderProgram}.java \
    "$j/ru/playsoftware/j2meloader/runtime/"{FrameInterpolationClock,InterpolationLoadGuard}.java
export EGL_PLATFORM=surfaceless LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=softpipe
export LP_NUM_THREADS=1 MESA_GLES_VERSION_OVERRIDE=2.0
export MESA_SHADER_CACHE_DIR=$(mktemp -d "$PWD/$out/mesa.XXXXXX")
# Expect exit 1 with four failed Smooth comparisons.
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -cp "$out/before" SmoothProbe "$PWD/$out/mesa.so"
python3 -B "$d/gentle.py" python3 -B "$probe/prepare.py" "$out/after"
python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC -proc:none --release 11 -sourcepath '' \
    -cp "$out/before" -d "$out/after" "$out/after/SmoothProbe.java"
export MESA_SHADER_CACHE_DIR=$(mktemp -d "$PWD/$out/mesa.XXXXXX")
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -cp "$out/after:$out/before" \
    SmoothProbe "$PWD/$out/mesa.so"
```

The probe sets the filter directly and uses a single GL thread. It does not
cover UI trials, profile persistence, cross-thread timing, rotated or padded
images, moving scenes, FSR shader quality, retro shaders or hardware drivers.
No Gradle, Android SDK, APK, Android runtime, device or release checks ran.
Prior device results and live release state were not rechecked.
