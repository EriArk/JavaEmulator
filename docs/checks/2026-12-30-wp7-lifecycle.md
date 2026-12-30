# Windows Phone 7 playback during suspension, 30 December 2026

Local Linux JVM work for #136 and #77 on main, starting at `b3cf7edca2e4`.
This covers the portable XNA player. The private WPR player, launcher,
close receiver and isolated `:wp7` process selection are unchanged.

## Reproduction of the race

[Player](../../engines/winphone/bridge/src/portable/java/Player.java)
clears its volatile playback flag and removes the pending tick on the UI
thread. It then waits for [PlayerSession](../../engines/winphone/bridge/src/portable/java/PlayerSession.java)
to finish a synchronized batch before it can release tracks and save.
The previous loop could still run the rest of that batch. A static PCM
write that was already in progress could also start playback.

The [host regression](../../tools/wp7-probe/lifecycle/LifecycleProbe.java)
uses [Meter](../../tools/wp7-probe/csharp/Meter.cs), an original diagnostic
with a 20 ms step, a beat counter in the red channel and one sound request
per Update. Latches hold the worker in a PCM write or pixel copy until
the UI thread reaches `removeCallbacks`. There are no timing guesses
about when the two threads will run.

Two fresh JVM runs reproduced the failures on the starting revision.

* At 80 ms, four steps were due. Losing focus during beat 2 left just
  the first frame on screen. The save already contained beat 5. There
  were two calls to `play()`, including the one after cancellation.
* In the second run, after 52 posts, the UI requested pause during the
  copy of beat 56. The player still submitted the buffer. The frame
  count correctly followed that extra post to 53.

## What changed

The session checks the activity's playback flag before each step. An
Update already in progress can finish with its Draw and save that beat.
Later steps in the batch are skipped. The activity checks the flag again
after writing PCM and copying pixels, before calling `play()` or acquiring
a canvas. A cancelled write releases its track. A skipped submission
returns false to XNA, which keeps the shared frame count unchanged.

These checks cannot retract a buffer once the canvas has been locked
or undo a call to `play()` that has already started. A request can still
arrive after the last flag read. Pause waits for the current step before
releasing active tracks. The test covers the two controlled interleavings.

## Host results

Both scenarios passed with the two updated classes. In the audio run
each suspension left zero live tracks and no pending tick. The table
uses cumulative counts before each resume. Each resume followed ten
seconds of simulated inactivity and presented exactly the next beat.

| PCM write interrupted by | Saved beat | Calls to play | Releases | Posts | Beat on resume |
| --- | ---: | ---: | ---: | ---: | ---: |
| Focus loss | 2 | 1 | 2 | 1 | 3 |
| Activity pause | 4 | 2 | 4 | 2 | 5 |
| Surface loss | 6 | 3 | 6 | 3 | 7 |

The frame run began with one post. A cancelled exit tap had no effect
and a wake at 19 ms left 1 ms to wait. Through 1,000 ms there were 50
more posts. Four due steps at 1,080 ms produced one post at beat 55.
Pause during the next copy saved beat 56 with both counts still at 52.
A stale tick during the pause changed neither count. Resume posted
beat 57. A refused canvas skipped beat 58 and beat 59 reached post 54.
The source inventory check passed for 19 Java files, the portable
manifest, notice and sticker.

The existing [MeterProbe](../../tools/wp7-probe/csharp/MeterProbe.java)
also passed in two fresh JVMs without the activity model. It exercised
the default output implementation, the 16-voice limit, refused playback,
slot reuse, a rate change and pause. The second invocation reopened
at beat 26 and exited during catch-up at beat 27.

## Inputs and limits

The [recorded generated Meter XAP](2026-12-30-wp7-compat.md#inputs-and-limits)
matched the SHA-256 below. Each run uses a fresh card with a symlink
to that unchanged input and separate generated settings. The test reuses the
[host activity model](2026-12-30-wp7-saves.md#focused-reproduction),
[audio](2026-12-30-wp7-audio.md#focused-reproduction),
[rendering](2026-12-30-wp7-rendering.md#focused-reproduction) and
[game clock](2026-12-30-wp7-gameplay.md#inputs-and-reproduction) classes
from the shared workstation. The [four test doubles](../../tools/wp7-probe/lifecycle)
control the queue, audio writes, pixel copies and canvas submissions.
The test clock replaces `System.nanoTime()` only in the activity model.
All generated files and logs stay in ignored `build/continuation-wp7-lifecycle`.

The host checks count calls to `unlockCanvasAndPost` and compare them
with `abyssme.wp7.frames`, the source used by the [shared FPS overlay](../../engines/winphone/host/Wp7Controls.java).
The [earlier Android check](2026-12-30-wp7-android.md) predates this work.
No SDK, Gradle, APK, Android scheduling, visible HUD, audible output,
physical input, Retroid, installed library, upgrade, retail game or
release check. No downloads or distribution changes.

## Focused reproduction

Use Bash at the repository root with JDK 17 and the local caches above.
The recorded run is `build/continuation-wp7-lifecycle/run-y2SYHt`. Use a
fresh directory for each repeat. Each short command uses the shared CPU
lock at nice 18, starts below 73.5 °C and pauses at 77 °C. The JVM uses
one processor, Serial GC and a 160 MiB heap cap.

```bash
set -e
root=build/continuation-wp7-lifecycle
mkdir -p "$root"
w=$(mktemp -d "$root/run-XXXXXX")
mkdir "$w"/{baseline,before,fixed,model,checked}
wp=build/continuation-wp7-compat
audio=build/continuation-wp7-audio/run-Y5e6U4
bridge=engines/winphone/bridge/src/portable/java
probe=tools/wp7-probe/lifecycle
main=io.github.eriark.abyssme.wp7.runtime
id=e10a55c31d15bf677dc6b14e9e6aa2eec97779c657d6883c70817a9b98820dc3
cp="$audio/after:build/continuation-wp7-render/classes:build/continuation-wp7-gameplay/after:$wp/saves-1230-test/classes:$wp/unmodified/classes"
model="$audio/model:$wp/bridge/review/after"
jc=(javac -J-XX:+UseSerialGC -proc:none --release 8 -implicit:none -Xlint:all -Werror)
wp7_check() {
    d=build/continuation-1229; source "$d/environment"; python3 -B "$d/gentle.py" "$@"
}
wp7_check sha256sum -c - <<EOF
$id  $wp/meter-final/game.xap
EOF
git show b3cf7edca2e4:$bridge/Player.java > "$w/baseline/Player.java"
git show b3cf7edca2e4:$bridge/PlayerSession.java > "$w/baseline/PlayerSession.java"
wp7_check "${jc[@]}" -cp "$cp:$model" -d "$w/before" "$w"/baseline/{PlayerSession,Player}.java
wp7_check "${jc[@]}" -cp "$model" -d "$w/model" "$probe"/{Handler,AudioTrack}.java
wp7_check "${jc[@]}" -cp "$w/model:$w/before:$cp:$model" -d "$w/checked" \
    "$probe"/{Bitmap,SurfaceHolder,LifecycleProbe}.java

run_lifecycle() {
    local version=$1 mode=$2
    local run="$w/$version-$mode"
    mkdir -p "$run/$id"
    ln -s "$PWD/$wp/meter-final/game.xap" "$run/$id/game.xap"
    wp7_check java -XX:+UseSerialGC -cp "$w/checked:$w/model:$w/$version:$cp:$model" \
        "$main.LifecycleProbe" "$run/$id/game.xap" "$mode" > "$run/result.log" 2>&1
}
run_lifecycle before frames && exit 1
grep -F 'copy at pause saved=56 posts=53 FPS source=53' "$w/before-frames/result.log"
grep -F 'AssertionError: FPS source 52' "$w/before-frames/result.log"
run_lifecycle before audio && exit 1
grep -F 'focus loss saved=5 plays=2 releases=2 posts=1' "$w/before-audio/result.log"
grep -F 'AssertionError: extra updates after focus loss' "$w/before-audio/result.log"
wp7_check "${jc[@]}" -cp "$cp:$model" -d "$w/fixed" "$bridge"/{PlayerSession,Player}.java
run_lifecycle fixed frames
run_lifecycle fixed audio
cat "$w"/fixed-{frames,audio}/result.log
wp7_check python3 -B tools/wp7-probe/check.py
mkdir "$w/meter"
ln -s "$PWD/$wp/meter-final/game.xap" "$w/meter/game.xap"
wp7_check java -XX:+UseSerialGC -cp "$w/fixed:$cp" "$main.MeterProbe" "$w/meter" first
wp7_check java -XX:+UseSerialGC -cp "$w/fixed:$cp" "$main.MeterProbe" "$w/meter" second
```
