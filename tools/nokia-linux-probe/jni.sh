#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Build the host module with build.sh first. Uses the existing host-only
# AAudio and logging stand-ins, with the real Java package reader and JNI.
set -euo pipefail
if [[ -f build/continuation-1229/environment ]]; then
    source build/continuation-1229/environment
else
    cold_job() { nice -n 18 "$@"; }
fi
mobile=engines/gp2x/mobile
probe=tools/nokia-linux-probe
out=build/continuation-nokia
jars=${ABYSSME_NOKIA_JARS:-"$PWD/$out/inputs"}
mkdir -p "$out/java" "$out/tmp"
export TMPDIR="$PWD/$out/tmp"
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=1 -Xmx160m -XX:-UsePerfData -XX:TieredStopAtLevel=1 -Djava.io.tmpdir=$TMPDIR"
cold_job bash -ec 'cd "$1"; sha256sum -c "$2"' _ "$jars" "$PWD/$probe/importer.sha256"
classpath="$jars/commons-compress-1.26.2.jar:$jars/commons-io-2.16.1.jar:$jars/commons-lang3-3.14.0.jar"
cold_job cc -std=gnu11 -O1 -fPIC -fvisibility=hidden -ffunction-sections -fdata-sections \
    '-D__android_log_vprint(level,tag,fmt,args)=vfprintf(stderr,fmt,args)' \
    -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" -Itools/gp2x-probe/include \
    -c "$mobile/frontend.c" -o "$out/java/frontend.o"
cold_job c++ -shared -Wl,--gc-sections,-z,defs,--version-script="$mobile/exports.map" \
    "$out/obj"/*.o "$out/java/frontend.o" -pthread -lm -lz -o "$out/java/libabyssnokia_portable.so"
pkg=io/github/eriark/abyssme/gp2x
cold_job javac --release 11 -cp "$classpath" -d "$out/java" \
    app/src/main/java/ru/playsoftware/j2meloader/catalog/LinuxPhoneDeb.java \
    "engines/gp2x/host/$pkg"/Gp2x{Player,Phones,LegacyCard,LegacyExt4,PhoneProgram,PhoneSaves}.java "$mobile/java/$pkg/NokiaPlayer.java" "$probe/PlayerProbe.java"
work=$(mktemp -d "$out/tmp/probe-XXXXXXXX")
trap 'rm -rf -- "$work"' EXIT
cold_job python3 -B "$probe/fixture.py" "$work"
cold_job java -Djava.library.path="$out/java" -cp "$out/java:$classpath" \
    io.github.eriark.abyssme.gp2x.PlayerProbe "$work" "$@"
