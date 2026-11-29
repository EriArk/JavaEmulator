/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import java.io.*;
import java.util.*;
import java.util.zip.CRC32;

/** The same software list identifies imports and supplies the cartridge wiring to MAME. */
public final class MicrovisionCatalog {
    public static final String ASSET = "microvision/catalog.xml";
    public final String software, rom, title;
    private static Map<Long, MicrovisionCatalog> entries;

    private MicrovisionCatalog(String software, String rom, String title) {
        this.software = software;
        this.rom = rom;
        this.title = title;
    }

    public static boolean size(long length) { return length == 1024 || length == 2048; }

    public static synchronized MicrovisionCatalog find(Context context, long crc) throws IOException {
        if (entries == null) {
            Map<Long, MicrovisionCatalog> parsed = new HashMap<>();
            try (InputStream in = context.getAssets().open(ASSET)) {
                XmlPullParser xml = Xml.newPullParser();
                xml.setInput(in, "UTF-8");
                String software = null, title = null;
                while (xml.next() != XmlPullParser.END_DOCUMENT) {
                    if (xml.getEventType() != XmlPullParser.START_TAG) continue;
                    switch (xml.getName()) {
                        case "software": software = xml.getAttributeValue(null, "name"); break;
                        case "description": title = xml.nextText(); break;
                        case "rom":
                            long key = Long.parseLong(xml.getAttributeValue(null, "crc"), 16);
                            parsed.put(key, new MicrovisionCatalog(software, xml.getAttributeValue(null, "name"), title));
                            break;
                    }
                }
            } catch (XmlPullParserException e) {
                throw new IOException("Invalid Microvision software list", e);
            }
            entries = parsed;
        }
        return entries.get(crc);
    }

    public static MicrovisionCatalog identify(Context context, File file) throws IOException {
        if (!size(file.length())) throw new IOException("Choose a 1 KiB or 2 KiB Microvision cartridge");
        CRC32 crc = new CRC32();
        crc.update(java.nio.file.Files.readAllBytes(file.toPath()));
        return find(context, crc.getValue());
    }
}
