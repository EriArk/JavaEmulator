#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Offline Java check from the repository root. Keep all outputs in a fresh ignored directory.
set -euo pipefail
job() {
    if [[ -n ${PHONE_JOB:-} ]]; then "$PHONE_JOB" "$@"; else nice -n 18 "$@"; fi
}
base=build/continuation-phone-saves
mkdir -p "$base"
work=$(mktemp -d "$base/run-XXXXXXXX")
echo "$work"
mkdir "$work/classes" "$work/tmp"
export TMPDIR="$PWD/$work/tmp"
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=1 -Xmx160m -XX:-UsePerfData -XX:TieredStopAtLevel=1 -Djava.io.tmpdir=$TMPDIR"
host=engines/gp2x/host/io/github/eriark/abyssme/gp2x
probe=tools/gp2x-phone-saves
jars=${PHONE_JARS:-build/continuation-nokia/inputs}
pins=$PWD/tools/nokia-linux-probe/importer.sha256
(cd "$jars" && sha256sum -c "$pins")
cp="$jars/commons-compress-1.26.2.jar:$jars/commons-lang3-3.14.0.jar:$jars/commons-io-2.16.1.jar"
job javac -classpath "$cp" --release 8 -Xlint:all -Werror -encoding UTF-8 -d "$work/classes" \
    "$host"/Gp2x{LegacyCard,LegacyExt4,PhoneProgram,PhoneSaves}.java \
    engines/gp2x/motorola-portable/java/MotoProgram.java
job javac --release 11 -Xlint:all -Werror -encoding UTF-8 -classpath "$work/classes:$cp" \
    -d "$work/classes" "$probe"/*.java
for group in compressed import replay mapping conflicts identity; do
    job java -cp "$work/classes:$cp" io.github.eriark.abyssme.gp2x.PhoneSaveProbe "$work" "$group"
done
