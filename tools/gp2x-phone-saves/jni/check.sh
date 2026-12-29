#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Reuse host-only JNI libraries, verified import jars and four authorized local packages.
set -euo pipefail
: "${MOTO_JARS:?Supply the checked importer jars}"
: "${PHONE_NATIVE:?Supply both host JNI directories separated by a colon}"
: "${ANDROID_JAR:?Supply Android compile stubs for HandheldBackup}"
[[ $# == 4 ]] || { echo 'Supply Maemo and N9 Debian packages, EZX MPKG and MAGX PEP' >&2; exit 2; }
job() {
    if [[ -n ${PHONE_JOB:-} ]]; then "$PHONE_JOB" "$@"; else nice -n 18 "$@"; fi
}
source=tools/gp2x-phone-saves
mkdir -p build/continuation-phone-saves
out=$(mktemp -d build/continuation-phone-saves/jni-XXXXXXXX)
echo "$out"
mkdir "$out"/{library,restore,tmp}
export TMPDIR=$PWD/$out/tmp
catalog=app/src/main/java/ru/playsoftware/j2meloader/catalog
cat >"$out/LibraryArchive.java" <<'JAVA'
package ru.playsoftware.j2meloader.catalog;
import java.io.*;
import java.nio.file.*;
final class LibraryArchive {
    static void remove(File f) throws IOException {
        if (Files.isSymbolicLink(f.toPath())) throw new IOException("Unexpected link");
        File[] children = f.listFiles();
        if (children != null) for (File child : children) remove(child);
        Files.deleteIfExists(f.toPath());
    }
}
JAVA
job bash tools/moto-linux-probe/import.sh "$out/players"
job javac --release 11 -cp "$ANDROID_JAR" -d "$out/backup" "$out/LibraryArchive.java" \
    "$catalog"/{SourceIdentity,HandheldBackup}.java "$source/jni/RestorePhones.java"
cp="$out/backup:$out/players:$MOTO_JARS/*:$ANDROID_JAR"
job javac --release 11 -cp "$cp" -d "$out/players" "$catalog/LinuxPhoneDeb.java" \
    engines/gp2x/mobile/java/io/github/eriark/abyssme/gp2x/NokiaPlayer.java \
    "$source"/{PhoneCard,PhoneGame}.java "$source/jni/NativeTransfer.java" \
    tools/nokia-linux-probe/PlayerProbe.java
runner=(java -Xcheck:jni -Djava.library.path="$PHONE_NATIVE" -cp "$cp")
player=io.github.eriark.abyssme.gp2x.NativeTransfer
job "${runner[@]}" "$player" import "$out/library" "$@"
job java -cp "$out/backup:$ANDROID_JAR" ru.playsoftware.j2meloader.catalog.RestorePhones "$out/library" "$out/restore"
job "${runner[@]}" "$player" reopen "$out/restore"
