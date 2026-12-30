# Original Thumby reimport and saved flash, 30 December 2026

Local Linux check for #113 and #161. The earlier [card repair](2026-12-30-board-life.md)
covered ESPboy BIN and Thumby Color UF2. The [storage check](2026-12-30-board-storage.md)
and [Android callbacks](2026-12-30-boards-android.md) covered individual flash
sectors. This check follows an original Thumby script from import through
a new JVM reading the same library.

## Failure and change

The [original importer](../../engines/thumby/host/io/github/eriark/abyssme/thumby/ThumbyLibrary.java)
hashes the title, sorted guest paths, lengths and bytes. A loose script and
its wrapped copy can have identical game IDs but different source hashes.
[ManagedGameLibrary](../../app/src/main/java/ru/playsoftware/j2meloader/handheld/ManagedGameLibrary.java#L109)
previously kept the installed ZIP for an existing game. It required identical
package bytes to refresh the source hash. If only the metadata survived,
it attempted to rename a directory over a nonempty one.
[Archive lookup](../../app/src/main/java/ru/playsoftware/j2meloader/applist/ArchiveActivity.java#L1427)
uses the platform and source hash.

The original Thumby provider now opts into the shared atomic replacement of
`game.zip` when the game ID matches and `card.properties` exists. The source
digest follows the new import. The previous wrapper and any excluded archive
extras may be replaced. The save path and guest layout stay the same.
Color has its own override. Both CircuitPython providers pass `color=true`.

| Same game, first installed from a nested ZIP | Before at `ccd550e0` | After |
| --- | --- | --- |
| Import the Archive script | ZIP digest remained | Script digest on return and library reread |
| Truncate `game.zip` to 17 bytes and import the ZIP | `ZipException: zip END header not found` on open | Restored the script from the ZIP |
| Delete `game.zip` and import the script | Card hidden, then `Cannot install game` | One visible card opened again |

The [probe](../../tools/board-probe/ThumbySaveProbe.java) also used the changed
provider on the actual incomplete fixture left by the failed baseline.
Reimport and a further JVM restart recovered the original ID
`36ba6d1e4b7820244ae29e49a77fb8596b95417945ff5729846587462da9808b`,
custom title and favorite flag. The [player](../../engines/thumby/host/io/github/eriark/abyssme/thumby/ThumbyGameActivity.java)
served the unchanged script, both overrides and all 4,096 bytes written
through `thumby-write` to `flash-v1/351`. The overrides were generated
16,384-byte boot and 512-byte UF2 headers imported under the same neutral
filename. Neither contains a program.

All six phases passed in a second, fresh library. A generated one-line
script also named `DonutClicker.py` produced a second card with an empty
sector list. A disk comparison after that import found the original script,
both system files and sector 351 unchanged. The local fixtures and three
baseline failure logs are under ignored `build/continuation-thumby-saves`.

## What Donut Clicker saves

The [Archive record](../../archive/packages/baseline.json#L139) and
[license](../../archive/games/donut-clicker/LICENSE) identify Donut Clicker
2.5 by Taco_pwr (BeepyDev), CC BY-SA 4.0. The tracked script matched SHA-256
`d3e57fac64e4f7af450d1d2a3940089c1a50643e4162b4557511d605a8027fc4`.
[Lines 17–31](../../archive/games/donut-clicker/DonutClicker.py#L17) save
`donuts`, `perClick`, `perSec`, `pcPrice`, `psPrice` and `buff`, then save
their `Backup` keys. [Lines 62–96](../../archive/games/donut-clicker/DonutClicker.py#L62)
select `DonutClicker`, read the six primary keys and count ten qualifying
timer samples outside the shop before saving. A click alone does not
establish a committed save. On a future device check, stay out of the shop
through the save indicator and completed write before closing the game.

The sector is a generated pattern. The earlier [guest test](2026-12-26-board-runtimes.md#web-runtime-checks)
observed a restored counter. This run exercised Java file handling only.
The Android services, WebView base, preferences, artwork, prompts and JSON
containers were stand-ins. The manifest stub exposes only the sector list.
Each JVM gets fresh in-memory preferences. The stable ID checked here is
the package directory hash. No new test of gameplay, MicroPython, LittleFS,
legacy local storage, UI, FPS, backup transfer, app update, device, APK or
live release. Recovery needs a matching reimport and surviving metadata.
No binary inputs, pins or save formats changed.

## Reproduction

After #196 the common compile below also needs the current ExternalLibrary
interface. The [classpath check](2026-12-30-folder-builds.md) exercised the
changed provider types separately. The game save cases above used the
earlier revision.

**Addendum, 30 December 2026.** The cached ESPboy flags predate the use of
`GP32_PORTABLE` in `ExternalLibrary.reserveGp32Saves`. Regenerate the flags
from the current registry in a separate directory. Compile only the new
`BuildConfig.java` from that directory alongside the full registry and keep
`common` ahead of the cache. The [focused rerun](2026-12-30-folder-builds.md#provider-addendum-30-december-2026)
uses the compilation block below without the baseline or game data.

Use Bash from the checkout root. The local run used Ubuntu OpenJDK 17.0.21.1
targeting Java 11. The wrapper shares the lock at nice 18, starts bursts
below 73,500 millidegrees and pauses at 77,000. It caps each invocation at
four active seconds. The environment limits the JVM to one CPU and 160 MiB
of heap. The base class directory comes from the
[ESPboy setup probe](../../tools/espboy-probe/check.py) with `--compile`.
This run reused its existing local output. With no cached classes, set
`dep="$w/base"` after defining `w` and prepare that directory with
`"$d/job" python3 -B tools/espboy-probe/check.py --compile "$dep"`.

```bash
d=build/continuation-1229
source "$d/environment"
export JAVA_TOOL_OPTIONS="$JAVA_TOOL_OPTIONS -XX:+UseSerialGC"
w=$(mktemp -d "$PWD/build/thumby-save-check-XXXXXXXX")
dep="$PWD/$d/esp-jtynh1/classes-stage"
pkg=io/github/eriark/abyssme/thumby
p=engines/thumby/host/$pkg
a=ru/playsoftware/j2meloader
j=app/src/main/java/$a
probe=io.github.eriark.abyssme.thumby.ThumbySaveProbe
mkdir "$w"/{baseline,after,common,before}
git show "ccd550e0:$p/ThumbyLibrary.java" > "$w/before/ThumbyLibrary.java"
```

### Thumby provider compilation

```bash
python3 -B "$d/gentle.py" python3 -B - "$w" <<'PY'
import runpy, sys
from pathlib import Path
work = Path(sys.argv[1])
runpy.run_path('tools/espboy-probe/check.py')['stubs'](work / 'flags')
src = work / 'src'
stubs = runpy.run_path('tools/board-storage-probe/check.py')['stubs']
stubs(src)
base = src / 'ru/playsoftware/j2meloader/handheld/PackagedWebActivity.java'
body = base.read_text().split('protected PackagedWebActivity getAssets()')[0]
base.write_text(body.replace('class PackagedWebActivity {',
                             'class PackagedWebActivity extends android.app.Activity {') + '}\n')
PY
python3 -B "$d/gentle.py" javac -proc:none --release 11 -encoding UTF-8 -cp "$dep/classes" -d "$w/common" \
    "$w/flags/src/$a/BuildConfig.java" \
    "$w/src"/{org/json/*.java,android/webkit/JsPromptResult.java,android/util/{Base64,AtomicFile}.java} \
    "$w/src/$a/handheld/PackagedWebActivity.java" tools/espboy-probe/reimport/MediaMetadataRetriever.java \
    "$j"/catalog/{ThumbyPackage,Rp2040Boot,Rp2040SystemImage,SourceIdentity,ExternalLibrary}.java \
    "$j"/handheld/{ManagedGameLibrary,BoardRuntime}.java "$p"/{ThumbyFirmware,ThumbyGameActivity}.java
python3 -B "$d/gentle.py" javac --release 11 -proc:none -encoding UTF-8 -cp "$w/common:$dep/classes" -d "$w/after" "$p/ThumbyLibrary.java"
```

### Save comparison with the earlier provider

```bash
python3 -B "$d/gentle.py" javac --release 11 -proc:none -encoding UTF-8 -cp "$w/common:$dep/classes" -d "$w/baseline" "$w/before/ThumbyLibrary.java"
python3 -B "$d/gentle.py" javac -proc:none --release 11 -encoding UTF-8 -cp "$w/baseline:$w/common:$dep/classes" -d "$w/common" tools/board-probe/ThumbySaveProbe.java
```

Each phase runs in a new JVM. The three baseline failures are expected.
The first two commands with the changed provider reuse the incomplete
baseline library. The last loop starts from a fresh directory.

```bash
set -e
run_thumby_phase() {
    python3 -B "$d/gentle.py" java -ea -cp "$w/$1:$w/common:$dep/classes" "$probe" "$2" "$w/$3"
}
run_thumby_phase baseline seed previous
for step in loose short missing; do
    if run_thumby_phase baseline "$step" previous > "$w/before-$step.log" 2>&1; then
        echo "Unexpected pass for $step"; exit 1
    fi
    grep '^Exception in thread' "$w/before-$step.log"
done
run_thumby_phase after loose previous
run_thumby_phase after restart previous
for step in seed loose short missing restart different; do
    run_thumby_phase after "$step" current
done
```
