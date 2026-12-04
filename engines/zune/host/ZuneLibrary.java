// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.zune;

import java.io.*;
import java.util.*;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.handheld.CartridgeLibrary;

public final class ZuneLibrary extends CartridgeLibrary {
    public ZuneLibrary() { super("zune", ZuneActivity.class); }
    @Override protected void configureProfile(ProfileModel p) {}
    @Override protected int firstCardId() { return -490000000; }
    @Override protected int platformId(Properties info) { return 90; }
    @Override protected String platformName(Properties info) { return "Microsoft Zune HD"; }
    @Override protected String variant(Properties info) { return "XNA"; }
    @Override protected String filename(Properties info) { return "game.ccgame"; }
    @Override protected boolean cartridge(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".ccgame") || lower.endsWith(".zcp");
    }
    @Override protected void inspectImage(File file, String name, Properties info) throws IOException {
        if (name.toLowerCase(Locale.ROOT).endsWith(".zcp"))
            throw new IOException("This player supports XNA homebrew .ccgame files. Marketplace .zcp files require a different runtime.");
        try (RandomAccessFile cab = new RandomAccessFile(file, "r")) {
            if (cab.length() < 36 || cab.readInt() != 0x4d534346) throw new IOException("Expected an XNA game cabinet.");
            cab.seek(8);
            long size = Integer.toUnsignedLong(Integer.reverseBytes(cab.readInt()));
            cab.seek(16);
            long table = Integer.toUnsignedLong(Integer.reverseBytes(cab.readInt()));
            cab.seek(28);
            int entries = Short.toUnsignedInt(Short.reverseBytes(cab.readShort()));
            if (size != cab.length() || table < 36 || table >= size) throw new IOException("Incomplete XNA game cabinet.");
            cab.seek(table);
            for (int i = 0; i < entries; i++) {
                cab.seek(cab.getFilePointer() + 16);
                StringBuilder entry = new StringBuilder();
                int c;
                while ((c = cab.readUnsignedByte()) != 0) {
                    if (entry.length() >= 255) throw new IOException("Invalid cabinet entry name.");
                    entry.append((char)c);
                }
                if ("XCabInfo.resources".equalsIgnoreCase(entry.toString())) return;
            }
        }
        throw new IOException("Missing XNA deployment manifest.");
    }
}
