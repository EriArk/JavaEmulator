#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# Run from checkout root with a directory of existing Commons jars.
set -euo pipefail
jars=${1:?Specify the folder with the three pinned Commons jars}
pins="$PWD/tools/nokia-linux-probe/importer.sha256"
(cd "$jars" && sha256sum -c "$pins")
work=$(mktemp -d build/sailfish-probe.XXXXXXXX)
trap 'rm -rf -- "$work"' EXIT
cp="$work"
while read -r hash jar; do cp+=":$jars/$jar"; done < "$pins"
host=engines/gp2x/host/io/github/eriark/abyssme/gp2x
catalog=app/src/main/java/ru/playsoftware/j2meloader/catalog

cat > "$work/BuildConfig.java" <<'JAVA'
package ru.playsoftware.j2meloader;
public final class BuildConfig {
    public static final boolean GP2X_PROBE = Boolean.getBoolean("probe");
    public static final boolean GP2X_PORTABLE = Boolean.getBoolean("portable");
}
JAVA
cat > "$work/Context.java" <<'JAVA'
package android.content;
import java.io.*;
public class Context {
    public boolean allowAssets, qt;
    public Context getAssets() {
        if (!allowAssets) throw new AssertionError("Guest lookup in a web-only build");
        return this;
    }
    public InputStream open(String path) throws IOException {
        if (!path.equals("gp2x/sailfish-qt.img")) throw new AssertionError(path);
        if (!qt) throw new FileNotFoundException(path);
        return InputStream.nullInputStream();
    }
}
JAVA
cat > "$work/ManagedGameLibrary.java" <<'JAVA'
package ru.playsoftware.j2meloader.handheld;
import android.content.Context;
import java.io.*;
import java.util.Properties;
public abstract class ManagedGameLibrary {
    private final Class<?> activity;
    protected ManagedGameLibrary(String name, Class<?> activity) { this.activity = activity; }
    protected String activityName(Properties p) { return activity.getName(); }
    protected abstract int platformId(Properties p);
    protected abstract String platformName(Properties p);
    protected abstract String variant(Properties p);
    protected abstract String filename(Properties p);
    protected abstract int firstCardId();
    protected abstract String inspect(Context c, File f, String name, Properties p) throws IOException;
    protected File root(Context c) { return new File(System.getProperty("cards")); }
    protected static Properties load(File dir) throws IOException {
        Properties p = new Properties();
        try (InputStream in = new FileInputStream(new File(dir, "card.properties"))) { p.load(in); }
        return p;
    }
}
JAVA
cat > "$work/PackagedWebActivity.java" <<'JAVA'
package ru.playsoftware.j2meloader.handheld;
import java.io.*;
public abstract class PackagedWebActivity extends android.content.Context {
    protected abstract String engine();
    protected abstract String platformTitle();
    protected abstract String originSuffix();
    protected abstract boolean directTouchFirst();
    protected abstract int[][] sizes();
    protected abstract String openGame(String id) throws IOException;
    protected abstract InputStream openResource(String path) throws IOException;
    protected abstract void closeGame();
}
JAVA
cat > "$work/SourceIdentity.java" <<'JAVA'
package ru.playsoftware.j2meloader.catalog;
import java.io.*;
import java.nio.file.Files;
import java.security.*;
public class SourceIdentity {
    public static String sha256(File file) throws IOException {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file.toPath()));
            return String.format("%064x", new java.math.BigInteger(1, hash));
        } catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }
}
JAVA
javac --release 11 -proc:none -cp "$cp" -d "$work" "$work"/*.java \
    "$catalog"/{LinuxPhoneDeb,SailfishRpm}.java \
    "$host"/{Gp2xProgram,Gp2xLibrary,SailfishLibrary,SailfishWebActivity}.java \
    tools/sailfish-probe/RoutingProbe.java
run() {
    java -ea -cp "$cp" -Dcards="$work" -Dprobe="$1" -Dportable="$2" \
        io.github.eriark.abyssme.gp2x.RoutingProbe "$3"
}
run true false private
run true true preview
run false false public
run false true portable-only
