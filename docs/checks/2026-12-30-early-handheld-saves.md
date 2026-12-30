# GameKing, Hartung and Epoch save preservation

30 December 2026 · #161 · Local Linux x86-64 host on `main`, starting at `c465885f`.

## Startup and exit

The [shared activity](../../engines/gameking/host/io/github/eriark/abyssme/gameking/GameKingGameActivity.java)
keeps the installed ID and `<engine>/data/<id>`. For these three shelves a dual
build routes a lone `slot.gamekingstate` to MAME. A portable-only build explains
that the original core is required and offers its own `slot.pocketstate`.
With both regular files present, portable takes priority even if its file
later fails validation. This routing and the existing generic save failure
message were reviewed in source only. Neither changed.

The [portable frontend](../../engines/gameking/portable/frontend.c) also serves
other machines. The new file checks apply only to GM-218, GM-220, Game Master
and Game Pocket Computer. Stop closes these machines without an automatic
checkpoint. Save now checks the previous portable file against the running
[session](../../engines/gameking/portable/machine.cpp) and runs the board's
validator on a copy. An incompatible or unreadable file stays in place.
Saving requires a compatible slot or an absent one. There is no automatic
conversion, recovery or deletion.

The adapter gives the [shared writer](../../engines/handheld/native/checkpoint.h)
a unique same-directory temporary file. It uses the writer's mutable path
buffer for rename and cleanup. It leaves an existing `slot.pocketstate.tmp`
untouched, including links to older data. The shared checkpoint header now exposes a scoped
`FRONTEND_OPEN_CHECKPOINT` hook. Other frontends keep the default `fopen`
calls. The IDs, v1 layout, source pins and MAME implementation are unchanged.

The tested adapter initially used a temporary macro for `fopen`. After
switching to the explicit hook, compiling just `frontend.c` with the flags
below produced the identical 19,104-byte object, SHA-256
`d5c3890c7e0d4b0b82d52a146711a95f98abcda52dad64e663cbe4e0ca2f80ae`.
For the default path the preprocessed shared header matched the original
at `8919ab03` byte for byte with `cc -E -P -x c` and a fixed state filename.
The comparisons are in `build/continuation-early-save/hooks-x7Why`.

## Observations

The [JNI probe](../../tools/gameking-probe/EarlySaveFiles.java) found nine
failures per model on the [previous host library](2026-12-30-checkpoint-frames.md).
All 36 passed after the change.

- Changing one byte of the generated system image allowed Save to overwrite
  the old slot before any Load attempt. The candidate refused and retained
  both files through stop.
- Save previously replaced five rejected inputs in the portable slot. These
  were a four-byte legacy marker, a different version, a bad checksum, an
  invalid board with a recomputed checksum and one extra byte. All survived
  Load and Save unchanged.
- A leftover temporary file was consumed. A symbolic link there redirected
  the write into the old MAME file. A hard link let a failed save truncate
  the same file even when a directory blocked the final rename. The new
  writer saved independently in the first two cases and rejected the last.
  The four-byte marker stayed intact in all three.

A failed start and stop left the legacy-only directory without a portable
slot. A normal start, rejected Load and first Save then created one. The probe
also loaded a copy of an earlier generated checkpoint and saved over a
different compatible state. The resulting file matched the loaded state
byte for byte. Both GameKing files had 43,232 bytes, Hartung 3,836 and
Epoch 3,024.

A separate JVM with a 1 KiB file size limit forced each save to fail. Each
prior slot still loaded. Both files matched their original bytes after exit
and no new staging file remained.

## Reproduction

Run in Bash on the maintainer workstation with OpenJDK 17.0.21.1 and the
cached objects below. The 23 entries in [inputs.sha256](../../engines/gameking/portable/inputs.sha256)
matched. All nine outputs of [fixtures.py](../../tools/gameking-probe/fixtures.py)
matched the earlier diagnostics. Only copies of the four generated warm slots
were used. Five native units and two Java classes were rebuilt. The remaining
objects and generated CPU headers were reused. The baseline should report
nine failures for each driver. The next two invocations should pass.

```bash
set -euo pipefail
umask 077
ulimit -c 0
d=build/continuation-1229
source "$d/environment"
h=engines/gameking/host/io/github/eriark/abyssme/gameking
p=engines/gameking/portable
v=tools/gameking-probe
root=build/continuation-early-save
mkdir -p "$root"
o=$(mktemp -d "$root/recheck.XXXXXX")
mkdir -p "$o"/{tmp,classes,candidate}
export TMPDIR="$PWD/$o/tmp"
export JAVA_TOOL_OPTIONS="${JAVA_TOOL_OPTIONS% -Djava.io.tmpdir=*} -XX:+UseSerialGC -Djava.io.tmpdir=$TMPDIR"
before=build/continuation-1229/checkpoint-frames.FoXlqX
old=build/review-gameking-agent/obj
dep=build/gameking-portable/sources
lib=libabyssgameking_portable.so
python3 -B "$d/gentle.py" bash -e -o pipefail -c '
    (cd "$1" && sha256sum --quiet -c -) <"$2/inputs.sha256"
    python3 -B "$3/fixtures.py" "$4/images"
    for file in "$4"/images/*
    do
        cmp "$file" "$5/images/${file##*/}"
    done
    sha256sum "$5/$6"
' _ "$dep" "$p" "$v" "$o" "$before" "$lib"
for unit in machine timetop hartung epoch
do
    python3 -B "$d/gentle.py" g++ -std=c++17 -O1 -Wall -Wextra -Werror -Wpedantic -fPIC \
        -I"$old" -I"$dep/maestro/src" -c "$p/$unit.cpp" -o "$o/candidate/$unit.o"
done
python3 -B "$d/gentle.py" cc -std=gnu11 -fPIC -fvisibility=hidden -O1 -Wall -Werror \
    -Wno-unused-function -Wno-sign-compare -Itools/moto-linux-probe/include -Itools/gp2x-probe/include \
    -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" -c "$p/frontend.c" -o "$o/candidate/frontend.o"
python3 -B "$d/gentle.py" g++ -shared -Wl,--gc-sections,-z,defs,-soname,"$lib" \
    -o "$o/candidate/$lib" "$o/candidate"/{machine,frontend,timetop,hartung,epoch}.o \
    build/continuation-leapster/integration/leapster-*.o build/continuation-vsmile/join/vsmile-*.o \
    build/continuation-gamecom-play/gamecom.o build/gamecom-check/bin/{sm8521,audio}.o \
    build/tiger-check/{sharp,segments,microvision,brick}.o "$old"/{core65,cpu-*,epoch-*,src-machine.cpp}.o \
    build/review-segments-agent/obj/liblcd.a -lz -lm -pthread
python3 -B "$d/gentle.py" sha256sum "$o/candidate/$lib"
python3 -B "$d/gentle.py" javac -proc:none --release 11 -d "$o/classes" "$h/PocketCore.java" "$v/EarlySaveFiles.java"
jvm=(java -XX:+UseSerialGC -Xcheck:jni -ea -cp "$o/classes")
probe=io.github.eriark.abyssme.gameking.EarlySaveFiles
if python3 -B "$d/gentle.py" "${jvm[@]}" -Djava.library.path="$before" "$probe" \
    "$o/images" "$o/original" "$before/warm" >"$o/original.log" 2>&1
then
    echo "Unexpected baseline pass"
    exit 1
fi
grep -Eo '(gameking|gamekin3|gmaster|gamepock) (replaced|failed|followed)' "$o/original.log" |
    cut -d' ' -f1 | uniq -c
python3 -B "$d/gentle.py" "${jvm[@]}" -Djava.library.path="$o/candidate" "$probe" \
    "$o/images" "$o/result" "$before/warm" 2>&1 | tee "$o/result.log"
python3 -B "$d/gentle.py" bash -ec '
    trap "" XFSZ
    ulimit -f 1
    exec "$@"
' _ "${jvm[@]}" -Djava.library.path="$o/candidate" "$probe" --short-write "$o/result" 2>&1 | tee "$o/short.log"
```

The original run is under ignored `build/continuation-early-save` in
`provenance.log`, `candidate.sha256`, `original.log`, `result.log` and
`short.log`. The baseline library SHA-256 was
`a5f6f0365d78b3db62c1c42a30989b4c4d0625af959f6746f778893d50515063`.
The candidate was
`9ebc695b932c4e77b7b29359cdbda14ed97853d8a9cc5debdcfbab3fa0f4288f`.

## Limits

One writer, paused JNI sessions and generated data only. No concurrent
directory changes, power loss, actual MAME state, user files, games, firmware,
Android build, UI, upgrade, backup, device or release checks. Other models,
hardware behavior, timing and Show FPS were outside this run. The earlier
[handheld results](2026-12-30-early-handhelds.md) remain separate.
