#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Linux host only. No download, Android toolchain or guest installation.
set -euo pipefail
umask 077
ulimit -c 0
if (( $# > 1 )); then echo "Usage: $0 [private-simulator-directory]" >&2; exit 2; fi
fixture=
if (( $# )); then fixture=$(cd "$1" && pwd); fi
root=$(cd "$(dirname "$0")/../.." && pwd)
cd "$root"
src=engines/exen/portable
probe=tools/exen-probe
work=${EXEN_TEST_ROOT:-"$root/build/exen-host"}
mkdir -p "$work"
out=$(mktemp -d "$work/check.XXXXXXXX")
trap 'rm -rf -- "$out"' EXIT
export TMPDIR="$out"

# Shared workstations can reserve one CPU job at a time. Yield the lock
# between translation units and while the package temperature is high.
if [[ -n ${EXEN_CPU_LOCK:-} ]]; then exec 9>>"$EXEN_CPU_LOCK"; fi
run() {
    if [[ -z ${EXEN_CPU_LOCK:-} ]]; then "$@"; return; fi
    local temp=/sys/class/thermal/thermal_zone0/temp
    for ((i=0; i<90; ++i)); do
        if flock -w 2 9; then
            if [[ ! -f "$temp" || $(<"$temp") -lt 75000 ]]; then
                "$@"
                flock -u 9
                return
            fi
            flock -u 9
        fi
        sleep 1
    done
    echo 'No cool CPU interval available' >&2
    return 1
}

if [[ -n "$fixture" ]]; then
    (cd "$fixture" && run sha256sum --check - <<'HASHES'
4a07fa5ee8961497c8e323e077867fdfd0ff7ce7001797bfe8dcb2ce9f3d2189  gensimu.exe
1b99017473850da0c36a1b6fa07ec0974d6f6b57932f3d272273cfbbe6e495bb  flash/download1.exn
4bd57db8a650a716bdaa1dcfeaa69e669bdcd72549cdedb8ea47d17cc338df4e  flash/eeprom.dat
HASHES
    )
fi
cxx=("${CXX:-c++}" -std=c++20 -O0 -fPIC -pthread -Wall -Wextra -Werror -I"$src")
zlib=${EXEN_ZLIB:--lz}
objects=()
for file in "$src"/*.cpp; do
    obj="$out/$(basename "$file" .cpp).o"
    run "${cxx[@]}" -c "$file" -o "$obj"
    objects+=("$obj")
done
build() {
    run "${cxx[@]}" "$probe/$1.cpp" "${objects[@]}" "$zlib" -o "$out/$1"
}
for name in codecs execute graphics language playfield program resource runtime sms; do
    build "test-$name"
    run "$out/test-$name"
    echo "Passed $name"
done
if [[ -z "$fixture" ]]; then
    echo 'Generated cases only. Supply the private fixture for gameplay, storage and JNI.'
    exit 0
fi

game="$fixture/flash/download1.exn"
mkdir -p "$out"/{system,data/cpp,data/jni,classes,default}
ln -s "$fixture/gensimu.exe" "$out/system/gensimu.exe"
ln -s "$fixture/flash/eeprom.dat" "$out/system/eeprom.dat"
run "$out/test-program" "$fixture/gensimu.exe" "$game"
build smoke
run "$out/smoke" "$fixture"
build test-storage
run "$out/test-storage" "$out/storage" "$fixture/gensimu.exe"
build test-compat
for mode in record replay; do
    run "$out/test-compat" "$mode" "$out/diagnostic" "$out/system" >"$out/diagnostic-$mode.log"
done
cmp "$out/diagnostic-record.log" "$out/diagnostic-replay.log"
cat "$out/diagnostic-record.log"
build gameplay
for mode in record replay continue; do
    run "$out/gameplay" "$mode" "$game" "$out/data/cpp" "$out/system" >"$out/$mode.log"
    cat "$out/$mode.log"
done
cmp "$out/record.log" "$out/replay.log"
echo 'Cold replay matched. The separate guest save reached level 002.'
# Keep the level 002 card intact. Only the first process can load a slot.
mkdir -p "$out"/data/{outcome,scores}/portable
cp "$out"/data/cpp/portable/{eeprom.bin,slot.exnstate} "$out/data/outcome/portable/"
run "$out/gameplay" outcome "$game" "$out/data/outcome" "$out/system"
cp "$out/data/outcome/portable/eeprom.bin" "$out/data/scores/portable/"
run "$out/gameplay" scores "$game" "$out/data/scores" "$out/system"
check_lcd() {
    local mode=$1 lcd=$2
    local saves="$out/data/$mode-$lcd"
    mkdir "$saves"
    printf '[Manuf.003]\nEXEN_DISPLAY_WIDTH=%s\nEXEN_DISPLAY_HEIGHT=%s\n' \
        "${lcd%x*}" "${lcd#*x}" >"$saves/display.ini"
    run "$out/gameplay" "$mode" "$game" "$saves" "$out/system"
}
for lcd in 128x128 101x80 128x160; do
    check_lcd display "$lcd"
done
for lcd in 128x128 128x141; do
    check_lcd instructions "$lcd"
done

jdk=${JAVA_HOME:?Set JAVA_HOME to a host JDK 17 or newer}
export JAVA_TOOL_OPTIONS="-Xms16m -Xmx150m -XX:+UseSerialGC -XX:ActiveProcessorCount=1 -XX:TieredStopAtLevel=1 -XX:-UsePerfData -Djava.io.tmpdir=$out"
jni=(-I"$jdk/include" -I"$jdk/include/linux" -shared -Wl,-z,defs -fvisibility=hidden)
run "${cxx[@]}" "${jni[@]}" "$src/jni/bridge.cpp" "${objects[@]}" "$zlib" -o "$out/host.so"
run nm -D --defined-only "$out/host.so" >"$out/symbols"
[[ $(grep -c ' Java_io_github_eriark_abyssme_exen_ExenCore_' "$out/symbols") == 11 ]]
if grep -q JniProbe "$out/symbols"; then exit 1; fi
run "${cxx[@]}" "${jni[@]}" -DEXEN_HOST_TEST "$src/jni/bridge.cpp" "${objects[@]}" "$zlib" \
    -o "$out/libabyssexen_portable.so"

# Stand in for the one generated bridge constant. Use the actual host class.
for flag in false true; do
    cat >"$out/BuildConfig.java" <<JAVA
package io.github.eriark.abyssme.exen.bridge;
public final class BuildConfig { public static final boolean PORTABLE = $flag; }
JAVA
    if [[ "$flag" == false ]]; then
        run "$jdk/bin/javac" --release 11 -d "$out/default" "$out/BuildConfig.java" engines/exen/host/ExenCore.java
        run "$jdk/bin/javap" -classpath "$out/default" -c -constants io.github.eriark.abyssme.exen.ExenCore >"$out/binding"
        grep -q 'String abyssexen$' "$out/binding"
        grep -q 'SLOT = "slot.exnstate"' "$out/binding"
    else
        run "$jdk/bin/javac" --release 11 -d "$out/classes" "$out/BuildConfig.java" \
            engines/exen/host/ExenCore.java "$probe/JniProbe.java"
    fi
done
for mode in record replay clock progress; do
    run "$jdk/bin/java" -Xcheck:jni -Djava.library.path="$out" -cp "$out/classes" \
        io.github.eriark.abyssme.exen.JniProbe "$mode" "$game" "$out/data/jni"
done
