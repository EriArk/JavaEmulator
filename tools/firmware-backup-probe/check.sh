#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-only
# From the checkout root. Use the maintainer's existing offline dependencies and CPU wrapper.
set -euo pipefail
source build/continuation-1229/environment
umask 077
mkdir -p build/firmware-backup-185
out=$(mktemp -d build/firmware-backup-185/run-XXXXXXXX)
echo "$out"
mkdir "$out"/{classes,tmp,src}
export TMPDIR="$PWD/$out/tmp"
export JAVA_TOOL_OPTIONS="-XX:ActiveProcessorCount=1 -Xmx160m -XX:-UsePerfData -XX:TieredStopAtLevel=1 -Djava.io.tmpdir=$TMPDIR"
android=build/retroid-check/tools/android.jar
gson=build/touch-check/gson.jar
junit=build/review-lcd-java-agent/junit-4.13.2.jar
hamcrest=build/review-lcd-java-agent/hamcrest-core-1.3.jar
"$d/job" sha256sum -c - <<HASHES
6cea1df3efb77103ac3e2beb9bf4718964b0e0869ab16d39d29d5cbae1c147ad  $android
c96d60551331a196dac54b745aa642cd078ef89b6f267146b705f2c2cbef052d  $gson
8e495b634469d64fb8acfa3495a065cbacc8a0fff55ce1e31007be4c16dc57d3  $junit
66fdef91e9739348df7a096aa384a5685f4e875584cce89386a7a47251c4d8e9  $hamcrest
HASHES
cp="$gson:$junit:$hamcrest:$android"
src="$out/src"
cat > "$src/ContextHolder.java" <<'JAVA'
package javax.microedition.util;
public class ContextHolder {
    public static android.content.Context getAppContext() { return null; }
}
JAVA
cat > "$src/R.java" <<'JAVA'
package ru.playsoftware.j2meloader;
public class R {
    public static class string {
        public static int library_transfer_backup_changed, library_transfer_backup_version,
            library_transfer_cleanup, library_transfer_import_limit, library_transfer_launch_once,
            library_transfer_no_games, library_transfer_source_access, library_transfer_source_invalid,
            library_transfer_storage_failure, library_transfer_unsafe_path, transfer_cancelled, transfer_read_failed;
    }
}
JAVA
cat > "$src/AppItem.java" <<'JAVA'
package ru.playsoftware.j2meloader.applist;
public abstract class AppItem {
    public abstract String getPath();
    public abstract String getPreparationState();
    public abstract String getTitle();
    public abstract boolean isFavorite();
    public abstract int getPlayCount();
    public abstract long getLastPlayedAt();
}
JAVA
cat > "$src/GameArtwork.java" <<'JAVA'
package ru.playsoftware.j2meloader.applist;
public class GameArtwork {
    public static final String[] FILES = {"icon.png","cover.png","user-icon.png","user-cover.png","artwork-v1"};
}
JAVA
cat > "$src/GameGenres.java" <<'JAVA'
package ru.playsoftware.j2meloader.applist;
public abstract class GameGenres {
    public static GameGenres get(android.content.Context c) { throw new AssertionError(); }
    public abstract void backup(com.google.gson.JsonObject o, AppItem item, String id);
}
JAVA
cat > "$src/SharedProfiles.java" <<'JAVA'
package ru.playsoftware.j2meloader.config;
import java.io.File;
public class SharedProfiles {
    public static final String FILE = "shared-profiles.json", GRAPHICS_FILE = "graphics-profiles.json",
        PHYSICAL_FILE = "physical-profiles.json";
    public static final Store GRAPHICS = new Store(), PHYSICAL = new Store();
    public static class Store { public void read(File root) {} }
    public static void read(File root) {}
    public static byte[] portableConfig(File file) { throw new AssertionError(); }
}
JAVA
cat > "$src/AdditionalGames.java" <<'JAVA'
package ru.playsoftware.j2meloader.catalog;
class AdditionalGames { static final String MANIFEST = "additional-game.json"; }
JAVA
cat > "$src/HandheldFormat.java" <<'JAVA'
package ru.playsoftware.j2meloader.catalog;
class HandheldFormat { static int indexedPlatform(String id) { throw new AssertionError(); } }
JAVA
main=app/src/main/java/ru/playsoftware/j2meloader/catalog
test=app/src/test/java/ru/playsoftware/j2meloader/catalog
"$d/job" "$JAVA_HOME/bin/javac" --release 11 -Xlint:all,-serial -Werror -cp "$cp" -d "$out/classes" \
    "$src"/*.java storage-core/src/main/java/io/github/eriark/abyssme/storage/StoragePaths.java \
    "$main"/{LibraryArchive,HandheldBackup,SourceIdentity,SourceHints,LibraryTransferFailure,ZaurusDiskBackup,ZodiacMedia}.java \
    "$test"/{FirmwareBackupTest,GameParkBackupTest}.java
"$d/job" "$JAVA_HOME/bin/java" -cp "$out/classes:$cp" org.junit.runner.JUnitCore \
    ru.playsoftware.j2meloader.catalog.{FirmwareBackupTest,GameParkBackupTest} | tee "$out/results"
