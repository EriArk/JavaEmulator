// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.bb10;

import android.net.Uri;
import android.util.Xml;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import ru.playsoftware.j2meloader.catalog.TizenWidget;

final class WebWorksBar {
    final String title, version, icon, start, orientation;

    private WebWorksBar(Map<String,String> header, Map<String,String> entry, String start) {
        title = header.getOrDefault("Application-Name", header.get("Package-Name"));
        version = header.getOrDefault("Application-Version", "");
        icon = entry.get("Entry-Point-Icon");
        orientation = entry.getOrDefault("Entry-Point-Orientation", "auto");
        this.start = start;
    }

    static WebWorksBar read(ZipFile zip) throws IOException {
        ZipEntry manifest = zip.getEntry("META-INF/MANIFEST.MF");
        if (manifest == null || manifest.getSize() > 4 * 1024 * 1024)
            throw new IOException("Missing or invalid BlackBerry BAR manifest");
        Map<String,String> header = new HashMap<>(), entry = null;
        // BAR has separate package, application and launch sections before its file inventory.
        try (InputStream input = zip.getInputStream(manifest)) {
            String text = new String(ru.playsoftware.j2meloader.util.IOUtils.toByteArray(input), StandardCharsets.UTF_8)
                    .replace("\r\n", "\n").replace("\n ", "");
            for (String section : text.split("\n\n")) {
                if (section.startsWith("Archive-Asset-Name:") || section.startsWith("Name:")) break;
                Map<String,String> fields = new HashMap<>();
                for (String line : section.split("\n")) {
                    int colon = line.indexOf(": ");
                    if (colon > 0) fields.put(line.substring(0, colon), line.substring(colon + 2));
                }
                if ("Qnx/WebKit".equals(fields.get("Entry-Point-Type")) && entry == null) entry = fields;
                header.putAll(fields);
            }
        }
        if (entry == null || !header.getOrDefault("Application-Requires-System", "").startsWith("BlackBerry 10/")
                || !header.containsKey("Package-Name"))
            throw new IOException("Select a BlackBerry 10 WebWorks BAR. Native QNX, AIR and Android BARs require different runtimes.");
        ZipEntry config = zip.getEntry("native/config.xml");
        if (config == null || config.getSize() > 1024 * 1024) throw new IOException("Missing WebWorks config.xml");
        String start = "index.html";
        try (InputStream input = zip.getInputStream(config)) {
            XmlPullParser xml = Xml.newPullParser();
            xml.setInput(input, null);
            for (int event = xml.next(); event != XmlPullParser.END_DOCUMENT; event = xml.next()) {
                if (event == XmlPullParser.START_TAG && xml.getDepth() == 2 && "content".equals(xml.getName())) {
                    start = xml.getAttributeValue(null, "src");
                    break;
                }
            }
        } catch (XmlPullParserException e) { throw new IOException("Invalid WebWorks widget manifest", e); }
        Uri uri = Uri.parse(start == null ? "" : start);
        String path = TizenWidget.resourcePath(uri);
        ZipEntry page = path == null ? null : zip.getEntry("native/" + path);
        if (page == null || page.isDirectory())
            throw new IOException("This WebWorks game requires a local start page: " + start);
        return new WebWorksBar(header, entry, new Uri.Builder().path("/" + path)
                .encodedQuery(uri.getEncodedQuery()).encodedFragment(uri.getEncodedFragment()).build().toString());
    }
}
