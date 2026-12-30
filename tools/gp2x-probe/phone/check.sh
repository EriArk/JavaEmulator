#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Run from the checkout. The stub MotoCore shadows the JNI class only on the probe classpath.
set -euo pipefail
run_probe() {
    if [[ -n "${PHONE_JOB:-}" ]]; then "$PHONE_JOB" "$@"; else nice -n 18 "$@"; fi
}
base=build/gp2x-phone-launch
mkdir -p "$base"
work=$(mktemp -d "$base/probe-XXXXXXXX")
echo "$work"
mkdir "$work/test" "$work/tmp"
export TMPDIR="$PWD/$work/tmp"
export MOTO_JARS="${MOTO_JARS:-$PWD/build/continuation-nokia/inputs}"
pins="$PWD/tools/nokia-linux-probe/importer.sha256"
(cd "$MOTO_JARS" && sha256sum -c "$pins")
run_probe bash tools/moto-linux-probe/import.sh "$work/classes"
cp="$work/classes:$MOTO_JARS/commons-compress-1.26.2.jar:$MOTO_JARS/commons-lang3-3.14.0.jar:$MOTO_JARS/commons-io-2.16.1.jar"
run_probe javac --release 11 -encoding UTF-8 -proc:none -Xlint:all -Werror -cp "$cp" -d "$work/test" \
    tools/gp2x-phone-saves/{PhoneGame,PhoneCard}.java tools/gp2x-probe/phone/{MotoCore,PhoneLaunchProbe}.java
probe=io.github.eriark.abyssme.gp2x.PhoneLaunchProbe
run_probe java -cp "$work/test:$cp" "$probe" "$work/library"
run_probe java -cp "$work/test:$cp" "$probe" "$work/library" --reopen
