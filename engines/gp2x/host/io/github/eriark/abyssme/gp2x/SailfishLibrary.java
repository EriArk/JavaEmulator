// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import android.content.Context;
import java.io.*;
import java.util.Properties;
import ru.playsoftware.j2meloader.catalog.SailfishRpm;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

public final class SailfishLibrary extends Gp2xLibrary {
    public SailfishLibrary() { super("sailfish"); }
    @Override protected int platformId(Properties p) { return SailfishRpm.SHELF; }
    @Override protected String platformName(Properties p) { return "Sailfish OS"; }
    @Override protected String variant(Properties p) { return p.getProperty("arch","RPM"); }
    @Override protected int firstCardId() { return -865000000; }
    @Override protected String activityName(Properties p) {
        return !ru.playsoftware.j2meloader.BuildConfig.GP2X_PROBE || "web".equals(p.getProperty("runtime")) ? SailfishWebActivity.class.getName() : super.activityName(p);
    }
    @Override protected String inspect(Context c, File file, String name, Properties info) throws IOException {
        boolean nativeQt = false;
        if (ru.playsoftware.j2meloader.BuildConfig.GP2X_PROBE) {
            try (InputStream ignored = c.getAssets().open("gp2x/sailfish-qt.img")) { nativeQt = true; }
            catch (FileNotFoundException missing) { /* Optional guest component. */ }
        }
        new SailfishRpm(file).install(file.getParentFile(), info, nativeQt);
        if (!ru.playsoftware.j2meloader.BuildConfig.GP2X_PROBE && !"web".equals(info.getProperty("runtime"))) {
            throw new IOException("This RPM needs the native Sailfish guest. This edition runs local web games.");
        }
        return SourceIdentity.sha256(file);
    }
}
