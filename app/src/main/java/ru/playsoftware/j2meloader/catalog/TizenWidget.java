/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import android.net.Uri;
import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import java.io.*;
import java.util.zip.*;

/** Manifest shared by the catalog detector, installer and mobile web runtime. */
public final class TizenWidget {
    public static final int SHELF = 35;
    private static final String WIDGET = "http://www.w3.org/ns/widgets", TIZEN = "http://tizen.org/ns/widgets";
    public String title = "", version = "", appId = "", packageId = "", icon = "";
    public int width, height;
    public String launch = "index.html", orientation = "", profile = "", policy = "";

    public static TizenWidget read(ZipFile zip) throws IOException {
        ZipEntry config = zip.getEntry("config.xml");
        if (config == null || config.isDirectory() || config.getSize() > 1024 * 1024) return null;
        TizenWidget widget = new TizenWidget();
        try (InputStream in = zip.getInputStream(config)) {
            XmlPullParser xml = Xml.newPullParser();
            xml.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
            xml.setInput(in, null);
            for (int event = xml.nextToken(); event != XmlPullParser.END_DOCUMENT; event = xml.nextToken()) {
                if (event == XmlPullParser.DOCDECL) throw new IOException("Unexpected widget document type");
                if (event != XmlPullParser.START_TAG) continue;
                String name = xml.getName(), ns = xml.getNamespace();
                if (xml.getDepth() == 1) {
                    if (!WIDGET.equals(ns) || !"widget".equals(name)) return null;
                    widget.version = attr(xml, "version");
                    widget.width = size(attr(xml,"width"));
                    widget.height = size(attr(xml,"height"));
                } else if (xml.getDepth() == 2 && WIDGET.equals(ns)) {
                    switch (name) {
                        case "name":
                            if (widget.title.isEmpty() || xml.getAttributeValue("http://www.w3.org/XML/1998/namespace","lang") == null)
                                widget.title = xml.nextText().trim();
                            break;
                        case "content": widget.launch = attr(xml,"src"); break;
                        case "icon": if (widget.icon.isEmpty()) widget.icon = attr(xml,"src"); break;
                    }
                } else if (xml.getDepth() == 2 && TIZEN.equals(ns)) {
                    switch (name) {
                        case "application":
                            widget.appId = attr(xml,"id");
                            widget.packageId = attr(xml,"package");
                            break;
                        case "setting": widget.orientation = attr(xml,"screen-orientation"); break;
                        case "profile": widget.profile = attr(xml,"name"); break;
                        case "content-security-policy": widget.policy = xml.nextText().trim(); break;
                    }
                }
            }
        } catch (XmlPullParserException invalid) { throw new IOException("Invalid widget config.xml", invalid); }
        if (widget.appId.isEmpty()) return null;
        if (widget.title.isEmpty()) widget.title = widget.appId;
        return widget;
    }

    private static int size(String value) {
        try { return Integer.parseInt(value); } catch (NumberFormatException unspecified) { return 0; }
    }

    private static String attr(XmlPullParser xml, String key) {
        String value = xml.getAttributeValue(null, key);
        return value == null ? "" : value.trim();
    }

    public String entryPoint(ZipFile zip) throws IOException {
        Uri url = Uri.parse(launch);
        String path = resourcePath(url);
        if (path == null || zip.getEntry(path) == null || zip.getEntry(path).isDirectory())
            throw new IOException("Widget start page is missing: " + launch);
        return new Uri.Builder().path("/" + path).encodedQuery(url.getEncodedQuery())
                .encodedFragment(url.getEncodedFragment()).build().toString();
    }
    public static String resourcePath(Uri url) {
        String path = url.getPath();
        if (!url.isRelative() || url.getAuthority() != null || path == null || path.contains("\\")
                || java.util.Arrays.asList(path.split("/")).contains("..")) return null;
        return path.replaceFirst("^/+", "").replaceFirst("^(?:\\./)+", "");
    }
}
