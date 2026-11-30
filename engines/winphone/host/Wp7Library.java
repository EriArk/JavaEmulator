// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7;

import android.content.Context;
import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;

public final class Wp7Library extends ManagedGameLibrary {
    public Wp7Library() { super("wp7", Wp7Launch.class); }
    @Override protected String platformName(Properties p) { return "Windows Phone 7"; }
    @Override protected int platformId(Properties p) { return 66; }
    @Override protected String variant(Properties p) { return "XNA"; }
    @Override protected String filename(Properties p) { return "game.xap"; }
    @Override protected int firstCardId() { return -866000000; }

    File game(Context context, String id) throws IOException {
        if (id == null || !id.matches("[0-9a-f]{64}")) throw new IOException("Choose an installed XNA game");
        File file = new File(new File(root(context), id), "game.xap");
        if (!file.isFile()) throw new IOException("The XAP is missing");
        return file;
    }

    @Override protected String inspect(Context context, File file, String name, Properties info) throws IOException {
        try (ZipFile zip = new ZipFile(file)) {
            ZipEntry manifest = zip.getEntry("WMAppManifest.xml");
            if (manifest == null || zip.getEntry("AppManifest.xaml") == null)
                throw new IOException("Choose a Windows Phone XNA XAP");
            try (InputStream in = zip.getInputStream(manifest)) {
                XmlPullParser xml = Xml.newPullParser();
                xml.setInput(in, null);
                boolean xna = false;
                for (int e = xml.next(); e != XmlPullParser.END_DOCUMENT; e = xml.next()) {
                    if (e != XmlPullParser.START_TAG) continue;
                    if ("App".equals(xml.getName())) {
                        if (!"XNA".equals(xml.getAttributeValue(null, "RuntimeType")))
                            throw new IOException("This Windows Phone runtime supports XNA games");
                        String title = xml.getAttributeValue(null, "Title");
                        if (title != null && !title.isEmpty()) info.setProperty("title", title);
                        xna = true;
                    } else if ("IconPath".equals(xml.getName())) {
                        ZipEntry icon = zip.getEntry(xml.nextText().trim().replace('\\', '/'));
                        if (icon != null && icon.getSize() > 0 && icon.getSize() < 4 * 1024 * 1024) {
                            try (InputStream image = zip.getInputStream(icon)) {
                                java.nio.file.Files.copy(image, new File(file.getParentFile(), "icon.png").toPath(),
                                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                            }
                        }
                    }
                }
                if (!xna) throw new IOException("The XAP has no application declaration");
            } catch (XmlPullParserException e) { throw new IOException("Invalid Windows Phone manifest", e); }
        }
        return SourceIdentity.sha256(file);
    }
}
