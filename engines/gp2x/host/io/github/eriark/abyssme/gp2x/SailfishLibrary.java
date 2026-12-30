// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import android.content.Context;
import java.io.*;
import java.util.Properties;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.catalog.SailfishRpm;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

public final class SailfishLibrary extends Gp2xLibrary {
    // The combined preview includes the portable GamePark player without a Linux guest.
    private static final boolean NATIVE_GUEST = BuildConfig.GP2X_PROBE && !BuildConfig.GP2X_PORTABLE;
    private static final String GUEST_REQUIRED =
            "This RPM needs the native Sailfish guest. This edition runs local web games.";

    public SailfishLibrary() { super("sailfish"); }
    @Override protected int platformId(Properties p) { return SailfishRpm.SHELF; }
    @Override protected String platformName(Properties p) { return "Sailfish OS"; }
    @Override protected String variant(Properties p) { return p.getProperty("arch","RPM"); }
    @Override protected int firstCardId() { return -865000000; }
    private static boolean nativeGame(Properties info) {
        String runtime = info.getProperty("runtime");
        return "terminal".equals(runtime) || "qt".equals(runtime);
    }

    @Override protected String activityName(Properties info) {
        return NATIVE_GUEST && nativeGame(info) ? super.activityName(info) : SailfishWebActivity.class.getName();
    }

    // Gp2xActivity can also be recreated from an old intent without going through the shelf.
    @Override Properties metadata(File dir) throws IOException {
        if (!NATIVE_GUEST) throw new IOException(GUEST_REQUIRED);
        Properties info = super.metadata(dir);
        if (!nativeGame(info)) throw new IOException("Choose a Sailfish terminal or Qt Quick game.");
        return info;
    }

    String webEntry(File dir) throws IOException {
        Properties info = super.metadata(dir);
        if (!"web".equals(info.getProperty("runtime"))) {
            throw new IOException(NATIVE_GUEST ? "This game needs the native Sailfish guest." : GUEST_REQUIRED);
        }
        return info.getProperty("entry");
    }

    @Override protected String inspect(Context c, File file, String name, Properties info) throws IOException {
        boolean nativeQt = false;
        if (NATIVE_GUEST) {
            try (InputStream ignored = c.getAssets().open("gp2x/sailfish-qt.img")) { nativeQt = true; }
            catch (FileNotFoundException missing) { /* Optional guest component. */ }
        }
        new SailfishRpm(file).install(file.getParentFile(), info, nativeQt);
        if (!NATIVE_GUEST && !"web".equals(info.getProperty("runtime"))) throw new IOException(GUEST_REQUIRED);
        return SourceIdentity.sha256(file);
    }
}
