// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.zaurus;

import android.content.Context;
import android.net.Uri;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.catalog.ZaurusMedia;
import ru.playsoftware.j2meloader.handheld.CartridgeLibrary;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public final class ZaurusLibrary extends CartridgeLibrary {
    public ZaurusLibrary() { super("zaurus",ZaurusActivity.class); }
    @Override protected int platformId(Properties info) { return 78; }
    @Override protected String platformName(Properties info) { return "Sharp Zaurus"; }
    @Override protected String variant(Properties info) { return "SL-C3000"; }
    @Override protected int firstCardId() { return -470000000; }
    @Override protected String filename(Properties info) { return "game.ipk"; }
    @Override protected boolean cartridge(String name) { return name.toLowerCase(Locale.ROOT).endsWith(".ipk"); }
    @Override protected void inspectImage(File game, String name, Properties info) throws IOException {
        Properties desktop = ZaurusMedia.launcher(new FileInputStream(game),new File(game.getParentFile(),"icon.png"));
        info.setProperty("title",desktop.getProperty("Name",name));
        ZaurusMedia.arguments(desktop);
    }
    static File system(Context c) { return new File(StoragePaths.library(c),"zaurus/system"); }
    @Override protected String missingSystemFile(Context c, String id, String format) {
        if (id == null || !id.matches("[0-9a-f]{64}")) return null;
        try {
            return ZaurusDisk.missing(system(c), new File(root(c), id + "/machine"));
        } catch (IOException invalid) {
            // A seed cannot repair a partial save or an inaccessible card. Explain at open.
            return null;
        }
    }
    @Override public void installSystemFile(Context c, Uri uri, String model) throws IOException {
        Path folder = system(c).toPath();
        ZaurusDisk.directory(folder.getParent().toFile());
        ZaurusDisk.directory(folder.toFile());
        Files.createDirectories(folder);
        Path tmp = Files.createTempFile(folder,".import-",null);
        try {
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException("Could not open Zaurus system file");
                Files.copy(in,tmp,StandardCopyOption.REPLACE_EXISTING);
            }
            String target;
            if (ZaurusDisk.nandImage(tmp.toFile())) {
                target = "nand.bin";
            } else {
                ZaurusMedia.checkSystem(tmp.toFile());
                target = "hdd1.tar";
            }
            Files.move(tmp,folder.resolve(target),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }
}
