// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.nspire;

import android.content.Context;
import android.net.Uri;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.*;
import java.util.Locale;
import java.util.Properties;
import ru.playsoftware.j2meloader.catalog.NspireDocument;
import ru.playsoftware.j2meloader.handheld.CartridgeLibrary;

public final class NspireLibrary extends CartridgeLibrary {
    public NspireLibrary() { super("nspire", NspireActivity.class); }
    // PlatformControls supplies TI keypad bindings, including shoulder keys and Home.
    @Override protected void configureProfile(ru.playsoftware.j2meloader.config.ProfileModel profile) {}
    @Override protected int firstCardId() { return -489000000; }
    @Override protected int platformId(Properties info) { return 89; }
    @Override protected String platformName(Properties info) { return "TI-Nspire"; }
    @Override protected String variant(Properties info) { return "TNS"; }
    @Override protected String filename(Properties info) { return "game.tns"; }
    @Override protected boolean cartridge(String name) { return NspireDocument.filename(name); }
    @Override protected void inspectImage(File file, String name, Properties info) throws IOException {
        if (!cartridge(name) || file.length() == 0) throw new IOException("Choose a TI-Nspire .tns game document");
    }
    static File system(Context context) { return new File(StoragePaths.library(context), "nspire/system"); }
    @Override public void installSystemFile(Context c, Uri uri, String model) throws IOException {
        Path root = system(c).toPath();
        Files.createDirectories(root);
        String name = displayName(c, uri).toLowerCase(Locale.ROOT);
        Path tmp = Files.createTempFile(root, "import-", ".tmp");
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Cannot read calculator system file");
            long size = Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
            String target;
            if ((size == 512 * 1024 || size == 128 * 1024) && !name.endsWith(".tcc2")) target = "boot.rom";
            else if (size == 138412032 || size == 34603008) target = "flash.img";
            else if (name.endsWith(".tcc2") && size > 0) target = "system.tcc2";
            else throw new IOException("Choose a CX boot ROM, a Firebird NAND image or a CX II CAS .tcc2 update");
            Files.move(tmp, root.resolve(target), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }
}
