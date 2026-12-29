/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;
import java.io.*;
import java.util.*;
import java.util.zip.CRC32;

/** The same software list identifies imports and supplies cartridge wiring to both cores. */
public final class MicrovisionCatalog {
    public static final String ASSET = "microvision/catalog.xml";
    public final String software, rom, title;
    public final int clock, pla, butmask;
    public final boolean paddle;
    private static Map<Long, MicrovisionCatalog> entries;

    private MicrovisionCatalog(String software, String rom, String title,
                               int clock, int pla, boolean paddle, int butmask) {
        this.software = software;
        this.rom = rom;
        this.title = title;
        this.clock = clock;
        this.pla = pla;
        this.paddle = paddle;
        this.butmask = butmask; // Active-low as recorded in the software list.
    }

    public static boolean size(long length) { return length == 1024 || length == 2048; }

    public static synchronized MicrovisionCatalog find(Context context, long crc) throws IOException {
        if (entries == null) {
            Map<Long, MicrovisionCatalog> parsed = new HashMap<>();
            try (InputStream in = context.getAssets().open(ASSET)) {
                XmlPullParser xml = Xml.newPullParser();
                xml.setInput(in, "UTF-8");
                String software = null, title = null;
                int clock = 0, pla = 0, butmask = 0;
                boolean paddle = false;
                while (xml.next() != XmlPullParser.END_DOCUMENT) {
                    if (xml.getEventType() != XmlPullParser.START_TAG) continue;
                    switch (xml.getName()) {
                        case "software":
                            software = xml.getAttributeValue(null, "name");
                            title = null;
                            clock = pla = butmask = 0;
                            paddle = false;
                            break;
                        case "description": title = xml.nextText(); break;
                        case "feature":
                            String value = xml.getAttributeValue(null, "value");
                            switch (xml.getAttributeValue(null, "name")) {
                                case "clock": clock = Integer.parseInt(value); break;
                                case "pla": pla = Integer.parseInt(value); break;
                                case "paddle": paddle = "1".equals(value); break;
                                case "butmask": butmask = Integer.decode(value); break;
                            }
                            break;
                        case "rom":
                            long key = Long.parseLong(xml.getAttributeValue(null, "crc"), 16);
                            parsed.put(key, new MicrovisionCatalog(software, xml.getAttributeValue(null, "name"),
                                    title, clock, pla, paddle, butmask));
                            break;
                    }
                }
            } catch (XmlPullParserException | NumberFormatException e) {
                throw new IOException("Invalid Microvision software list", e);
            }
            entries = parsed;
        }
        return entries.get(crc);
    }

    public static MicrovisionCatalog identify(Context context, File file) throws IOException {
        long length = file.length();
        if (!file.isFile() || !size(length)) throw new IOException("Choose a 1 KiB or 2 KiB Microvision cartridge");
        byte[] image = new byte[(int) length];
        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
            in.readFully(image);
            if (in.read() != -1) throw new IOException("Microvision cartridge size changed during loading");
        }
        CRC32 crc = new CRC32();
        crc.update(image);
        return find(context, crc.getValue());
    }
}
