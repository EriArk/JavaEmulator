// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import android.content.Context;
import java.io.*;
import java.nio.file.Files;
import java.util.Properties;
import ru.playsoftware.j2meloader.catalog.LinuxPhoneDeb;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

public class LinuxPhoneLibrary extends Gp2xLibrary {
    private final boolean n9;
    public LinuxPhoneLibrary() { this(false); }
    private LinuxPhoneLibrary(boolean n9) { super(n9 ? "meego" : "maemo"); this.n9 = n9; }
    public static final class Harmattan extends LinuxPhoneLibrary {
        public Harmattan() { super(true); }
    }
    static boolean handset(String engine) { return "motomagx".equals(engine) || "motoezx".equals(engine) || "webos".equals(engine) || "sailfish".equals(engine) || "maemo".equals(engine) || "meego".equals(engine); }
    static int panelWidth(String engine) { return "motomagx".equals(engine) ? 320 : "motoezx".equals(engine) ? 240 : "webos".equals(engine) ? 640 : "meego".equals(engine) ? 854 : 800; }
    @Override protected int platformId(Properties info) { return n9 ? LinuxPhoneDeb.HARMATTAN : LinuxPhoneDeb.MAEMO; }
    @Override protected String platformName(Properties info) { return n9 ? "MeeGo Harmattan" : "Maemo 5"; }
    @Override protected String variant(Properties info) { return n9 ? "N9" : "N900"; }
    @Override protected int firstCardId() { return n9 ? -864000000 : -863000000; }
    @Override protected String inspect(Context c, File file, String name, Properties info) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            LinuxPhoneDeb game = LinuxPhoneDeb.read(in,true);
            info.setProperty("entry",game.arguments());
            info.setProperty("title",game.desktop.getProperty("Name",name));
            if (game.icon != null) Files.write(new File(file.getParentFile(),"icon.png").toPath(),game.icon);
        }
        return SourceIdentity.sha256(file);
    }
}
