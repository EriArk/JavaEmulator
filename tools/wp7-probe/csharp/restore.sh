#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Run only with the generated Signal Dock package. No APK or device needed.
set -euo pipefail
: "${ANDROID_JAR:?Set ANDROID_JAR to an existing Android API 34 jar}"
: "${KXML_JAR:?Set KXML_JAR to an existing kXML2 jar}"
xap=${1:?Supply the Signal Dock game.xap}
dir=${2:?Use a new temporary directory}
mkdir "$dir"
dir=$(cd "$dir" && pwd)
mkdir "$dir"/{classes,empty,restored,src}
src="$dir/src"
bridge=engines/winphone/bridge/src
java=app/src/main/java/ru/playsoftware/j2meloader
probe=tools/wp7-probe
# A local wrapper may rate-limit each JVM independently.
job() {
    if [[ -n ${WP7_JOB:-} ]]; then "$WP7_JOB" "$@"; else "$@"; fi
}
cat > "$src/ManagedGameLibrary.java" <<'JAVA'
package ru.playsoftware.j2meloader.handheld;
import android.content.Context;
import java.io.*;
import java.util.Properties;
public abstract class ManagedGameLibrary {
    protected ManagedGameLibrary(String name, Class<?> activity) {
        if (!name.equals("wp7")) throw new AssertionError(name);
    }
    protected File root(Context c) { return new File(System.getProperty("probe.root"),"wp7/packages"); }
    protected abstract String platformName(Properties p);
    protected abstract int platformId(Properties p);
    protected abstract String variant(Properties p);
    protected abstract String filename(Properties p);
    protected abstract int firstCardId();
    protected abstract String inspect(Context c, File file, String name, Properties p) throws IOException;
}
JAVA
cat > "$src/LibraryArchive.java" <<'JAVA'
package ru.playsoftware.j2meloader.catalog;
import java.io.*;
import java.nio.file.*;
final class LibraryArchive {
    static void remove(File f) throws IOException {
        if (Files.isSymbolicLink(f.toPath())) throw new IOException("Unexpected link");
        File[] children = f.listFiles();
        if (children != null) for (File item : children) remove(item);
        Files.deleteIfExists(f.toPath());
    }
}
JAVA
cat > "$src/Xml.java" <<'JAVA'
package android.util;
public final class Xml {
    public static org.xmlpull.v1.XmlPullParser newPullParser() {
        return new org.kxml2.io.KXmlParser();
    }
}
JAVA
cat > "$src/CoreComponentFactory.java" <<'JAVA'
package androidx.core.app;
public class CoreComponentFactory extends android.app.AppComponentFactory {}
JAVA
cat > "$src/Wp7Controls.java" <<'JAVA'
package io.github.eriark.abyssme.wp7;
import android.app.Activity;
import android.os.Bundle;
final class Wp7Controls implements android.app.Application.ActivityLifecycleCallbacks {
    static Activity active;
    public void onActivityCreated(Activity a, Bundle b) {}
    public void onActivityStarted(Activity a) {}
    public void onActivityResumed(Activity a) {}
    public void onActivityPaused(Activity a) {}
    public void onActivityStopped(Activity a) {}
    public void onActivitySaveInstanceState(Activity a, Bundle b) {}
    public void onActivityDestroyed(Activity a) {}
}
JAVA
deps="$KXML_JAR:$ANDROID_JAR"
common=("$src"/*.java "$java/catalog"/{SourceIdentity,HandheldBackup}.java
        engines/winphone/host/{EngineFactory,Wp7Close,Wp7Launch,Wp7Library}.java)
job javac --release 11 -cp "$deps" -d "$dir/classes" "${common[@]}" \
        "$java/input"/{ControllerInput,ControllerZones}.java \
        "$bridge/portable/java"/*.java engines/winphone/portable/*.java \
        "$probe/Probe.java" "$probe/csharp"/{CardProbe,SignalProbe,RestoreProbe}.java
job javac --release 11 -cp "$deps" -d "$dir/wpr" "${common[@]}" "$bridge/wpr/java/EngineLoader.java"
vm=(java -Djava.awt.headless=true -cp "$dir/classes:$deps")
play() {
    job "${vm[@]}" -Dprobe.root="$dir/$1" io.github.eriark.abyssme.wp7.CardProbe "$dir/$1" "$xap" "$2"
}
restore() {
    job "${vm[@]}" ru.playsoftware.j2meloader.catalog.RestoreProbe "$dir/empty" "$dir/restored"
}
play empty first
restore
play restored second
restore
