#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Compile the real importer against a supplied Android API jar. No APK, device or network.
set -euo pipefail
: "${ANDROID_JAR:?Name an existing Android API jar}"
: "${1:?Use a new class directory}"
here=$(cd "$(dirname "$0")" && pwd)
root=$(cd "$here/../.." && pwd)
host="$root/engines/gp2x/host/io/github/eriark/abyssme/gp2x"
stubs=$(mktemp -d)
trap 'rm -rf -- "$stubs"' EXIT
cat >"$stubs/BuildConfig.java" <<'JAVA'
package ru.playsoftware.j2meloader;
public final class BuildConfig { public static final boolean GP2X_PORTABLE=true; }
JAVA
cat >"$stubs/ManagedGameLibrary.java" <<'JAVA'
package ru.playsoftware.j2meloader.handheld;
import android.content.Context;
import java.io.*;
import java.util.Properties;
public abstract class ManagedGameLibrary {
    protected ManagedGameLibrary(String engine, Class<?> activity) {}
    protected abstract int platformId(Properties info);
    protected abstract String platformName(Properties info);
    protected abstract String variant(Properties info);
    protected abstract String filename(Properties info);
    protected abstract int firstCardId();
    protected abstract String inspect(Context c, File input, String name, Properties info) throws IOException;
    protected File root(Context c) { throw new AssertionError(); }
    protected Properties load(File directory) { throw new AssertionError(); }
}
JAVA
cat >"$stubs/GameArtwork.java" <<'JAVA'
package ru.playsoftware.j2meloader.applist;
import java.io.*;
public final class GameArtwork {
    public static void extractArchive(File game, File parent, String name, boolean type) throws IOException {}
}
JAVA
cat >"$stubs/Gp2xActivity.java" <<'JAVA'
package io.github.eriark.abyssme.gp2x;
final class Gp2xActivity {}
JAVA
mkdir "$1"
javac --release 11 -classpath "$ANDROID_JAR" -d "$1" "$stubs"/*.java \
    "$root/app/src/main/java/ru/playsoftware/j2meloader/catalog/SourceIdentity.java" \
    "$host"/{Gp2xProgram,Gp2xPlayer,Gp2xPortable,Gp2xLegacyCard,Gp2xLegacyExt4,Gp2xLegacyJournal,Gp2xLegacySaves,Gp2xCore,Gp2xLibrary,WizLibrary,CaanooLibrary}.java \
    "$here/ImportProbe.java" "$here/JniProbe.java"
