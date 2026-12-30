# Windows Phone 7 XNA step changes during gameplay, 30 December 2026

Local Linux host check for #77 and #161 on main. The portable player
advanced its total clock by the old step but returned the new target
from `GameTime.ElapsedGameTime` as soon as a game changed the rate.
[The fix](../../engines/winphone/portable/Xna.java) records the duration
once before Update. Update and Draw both see the duration added to
`TotalGameTime`. The next deadline still uses the new target.

## Result

[StepChange](../../tools/wp7-probe/csharp/StepChange.cs) moves one unit per
millisecond. Pressing the screen switches between 20 and 50 ms before the
game integrates motion. It encodes distance, total milliseconds and the
elapsed milliseconds seen by Draw in the red, green and blue channels of
an 80 × 48 buffer. The [probe](../../tools/wp7-probe/csharp/StepChangeProbe.java)
injects contacts into PlayerSession and checks the presented pixel, post
count and time until the next step.

The baseline from `5de289fb` failed at the first switch with 70 units,
40 ms total and 50 ms elapsed. Recompiling only Xna and replaying the
same XAP passed the following checks. The first step is due on resume.

| Host time in ms | Input or schedule | Distance | Total ms | Elapsed ms | Next step in ms |
| ---: | --- | ---: | ---: | ---: | ---: |
| 0 | Resume | 20 | 20 | 20 | 20 |
| 80 | Press on the first of four due steps | 40 | 40 | 20 | 50 |
| 130 | Released, no early post at 129 ms | 90 | 90 | 50 | 50 |
| 180 | Press to switch back | 140 | 140 | 50 | 20 |
| 240 | Released, three steps with one post | 200 | 200 | 20 | 20 |

This covers the coupled Update and Draw loop, one synthetic clock and two
step sizes within the existing 16 to 1,000 ms range. The scheduler still
caps catch-up at four steps. No broad regression run, third-party game,
Android build, device, physical input, visible FPS, sound, saves or release
state was checked. No guest content, metadata, backend selection or
packaging changes.

## Inputs and reproduction

Rechecked the SHA-256 of both cached archives against the
[Roslyn 4.11.0 and .NET 8.0.12 record](2026-12-29-wp7-portable.md#host-tool-provenance).
Both cached builds of the [compile-time declarations](../../tools/wp7-probe/csharp/Framework.cs)
matched. Used the existing [runtime classes](2026-12-30-wp7-original.md#reproduction)
and [settings classes](2026-12-30-wp7-saves.md#focused-reproduction) read-only.
The original test DLL and two generated manifests are the entire XAP.
No download or SDK. All binaries and logs stayed under the ignored
`build/continuation-wp7-gameplay` directory.

| Input | SHA-256 |
| --- | --- |
| Microsoft.Xna.Framework.dll, compiler reference only | `96842cee8e488e7d8a9d99c85732a725ea28bdabbde12dece84d52dc45efcc71` |
| StepChange.dll | `8158c3545dd74ea2c56f0ba10dc221770fe1cda9644be4946755b10858ae716d` |
| game.xap | `5c2ab710ae2ba61094a5aa1e393b3b237438d379cd415d6559d03a96241e131a` |

From the repository root on the shared workstation, use a fresh directory
for each repeat. The commands use the common lock and nice 18. The short
jobs start below 73.5 °C with a 77 °C pause threshold. Each JVM uses one
processor and a 160 MiB heap limit.

```bash
set -e
d=build/continuation-1229; source "$d/environment"
root=build/continuation-wp7-gameplay
mkdir -p "$root"
out=$(mktemp -d "$root/run-XXXXXX")
mkdir -p "$out"/{home,tmp,before,after,baseline}
wp=build/continuation-wp7-compat
host="$PWD/build/continuation-wp7/csharp"
cs=tools/wp7-probe/csharp
pkg=io.github.eriark.abyssme.wp7.runtime
cp="$wp/saves-1230-test/classes:$wp/unmodified/classes"
export TMPDIR="$PWD/$out/tmp" DOTNET_CLI_HOME="$PWD/$out/home"
export DOTNET_ROOT="$host/runtime" DOTNET_PROCESSOR_COUNT=1 DOTNET_EnableDiagnostics=0 DOTNET_GCHeapHardLimit=0xa000000
export DOTNET_NOLOGO=1 DOTNET_MULTILEVEL_LOOKUP=0 DOTNET_gcServer=0 DOTNET_CLI_TELEMETRY_OPTOUT=1
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=1 -Xmx160m -XX:-UsePerfData -XX:TieredStopAtLevel=1 -Djava.io.tmpdir=$TMPDIR"

python3 -B "$d/gentle.py" sha256sum "$host"/{compilers.nupkg,runtime.tar.gz} \
    "$wp"/{stock,stock-check}/Microsoft.Xna.Framework.dll "$cs/Framework.cs"
python3 -B "$d/gentle.py" "$DOTNET_ROOT/dotnet" "$host/compiler/csc.dll" \
    -nologo -parallel- -noconfig -nostdlib+ -target:library -langversion:4 \
    -optimize+ -deterministic+ -warnaserror+ \
    -r:"$DOTNET_ROOT/shared/Microsoft.NETCore.App/8.0.12/System.Private.CoreLib.dll" \
    -r:"$wp/stock-check/Microsoft.Xna.Framework.dll" -out:"$out/StepChange.dll" "$cs/StepChange.cs"
python3 -B "$d/gentle.py" python3 -B - "$cs" "$out" <<'PY'
import sys
from pathlib import Path
sys.path.insert(0, sys.argv[1])
from compat import write_card
write_card(Path(sys.argv[2]), 'StepChange.dll', {
    'WMAppManifest.xml': b'<Deployment><App Title="Step Change" RuntimeType="XNA"/></Deployment>',
    'AppManifest.xaml': b'<Deployment EntryPointAssembly="StepChange" EntryPointType="StepChange.Runner"/>',
})
PY
git show 5de289fb:engines/winphone/portable/Xna.java > "$out/baseline/Xna.java"
python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC --release 8 -proc:none -Xlint:all -Werror \
    -cp "$cp" -d "$out/before" "$out/baseline/Xna.java" "$cs/StepChangeProbe.java"
# Only the recorded distance mismatch is expected here.
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -cp "$out/before:$cp" \
    "$pkg.StepChangeProbe" "$out/game.xap" 2>"$out/before.log" && exit 1
grep -F "expected distance/total/elapsed 40/40/20, got 70/40/50" "$out/before.log"
python3 -B "$d/gentle.py" javac -J-XX:+UseSerialGC --release 8 -proc:none -Xlint:all -Werror \
    -cp "$cp" -d "$out/after" engines/winphone/portable/Xna.java
python3 -B "$d/gentle.py" java -XX:+UseSerialGC -cp "$out/after:$out/before:$cp" \
    "$pkg.StepChangeProbe" "$out/game.xap"
```
