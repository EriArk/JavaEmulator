// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.nspire;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.nio.file.*;
import java.util.Locale;
import java.util.Properties;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.catalog.NspireDocument;
import ru.playsoftware.j2meloader.handheld.CartridgeLibrary;

public final class NspireLibrary extends CartridgeLibrary {
    private static final String BOOT = "boot.rom", FLASH = "flash.img", GAME = "game.tns", OS = "system.tcc2";

    public NspireLibrary() { super("nspire", NspireActivity.class); }
    // PlatformControls supplies TI keypad bindings, including shoulder keys and Home.
    @Override protected void configureProfile(ru.playsoftware.j2meloader.config.ProfileModel profile) {}
    @Override protected int firstCardId() { return -489000000; }
    @Override protected int platformId(Properties info) { return 89; }
    @Override protected String platformName(Properties info) { return "TI-Nspire"; }
    @Override protected String variant(Properties info) { return "TNS"; }
    @Override protected String filename(Properties info) { return GAME; }
    @Override protected boolean cartridge(String name) { return NspireDocument.filename(name); }
    @Override protected void inspectImage(File file, String name, Properties info) throws IOException {
        if (!cartridge(name) || file.length() == 0) throw new IOException("Choose a TI-Nspire .tns game document");
    }
    // Resolve all three paths from one library selection, including on the worker.
    static Path session(Path game) {
        Path card = game.getParent();
        return card.getParent().resolveSibling("data").resolve(card.getFileName());
    }
    private static boolean bootSize(long size) { return size == 512 * 1024 || size == 128 * 1024; }
    private static boolean flashSize(long size) { return size == 138412032 || size == 34603008; }
    private static boolean absent(Path file) {
        return Files.notExists(file, LinkOption.NOFOLLOW_LINKS);
    }
    private static long length(Path file) {
        return Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) && Files.isReadable(file)
                ? file.toFile().length() : 0;
    }
    @Override protected String missingSystemFile(Context c, String id, String format) {
        Path game = root(c).toPath().resolve(id).resolve(GAME);
        return missing(c, session(game), game);
    }

    // The runner creates runtime.lock before boot and writes game changes into flash.img.
    private static boolean started(Path session) {
        return !absent(session.resolve("runtime.lock")) || !absent(session.resolve("installed"))
                || !absent(session.resolve("session.gz")) || !absent(session.resolve("session.tmp"));
    }

    // A clean image cannot replace a lost save. Inspect only metadata on the Play path.
    private static String missing(Context c, Path session, Path game) {
        Path boot = session.resolve(BOOT), flash = session.resolve(FLASH), document = session.resolve(GAME);
        boolean needBoot = absent(boot), needFlash = absent(flash);
        if ((!absent(session) && !Files.isDirectory(session, LinkOption.NOFOLLOW_LINKS))
                || (!needBoot && !bootSize(length(boot)))
                || (!needFlash && !flashSize(length(flash)))
                || (needFlash && started(session))
                || length(absent(document) ? game : document) == 0)
            return c.getString(R.string.transfer_restore_backup);
        Path system = session.getParent().resolveSibling("system");
        if ((needBoot && !bootSize(length(system.resolve(BOOT))))
                || (needFlash && !flashSize(length(system.resolve(FLASH)))))
            return c.getString(R.string.platform_files_nspire);
        return null;
    }

    // Two launches can pass the same read-only check before either worker starts.
    static synchronized void prepare(Context c, Path session, Path game) throws IOException {
        String missing = missing(c, session, game);
        if (missing != null) throw new IOException(missing);
        Path system = session.getParent().resolveSibling("system");
        Files.createDirectories(session);
        provision(system.resolve(BOOT), session.resolve(BOOT));
        provision(system.resolve(FLASH), session.resolve(FLASH));
        provision(game, session.resolve(GAME));
        // Only the explicit Install OS command sends an update to a blank CX II CAS.
        if (length(system.resolve(OS)) > 0) provision(system.resolve(OS), session.resolve(OS));
    }
    private static void provision(Path source, Path destination) throws IOException {
        if (!absent(destination)) return;
        Path tmp = Files.createTempFile(destination.getParent(), "copy-", ".tmp");
        try {
            Files.copy(source, tmp, StandardCopyOption.REPLACE_EXISTING);
            Files.move(tmp, destination);
        } finally { Files.deleteIfExists(tmp); }
    }

    @Override public void installSystemFile(Context c, Uri uri, String model) throws IOException {
        Path root = root(c).toPath().resolveSibling("system");
        Files.createDirectories(root);
        String name = displayName(c, uri).toLowerCase(Locale.ROOT);
        Path tmp = Files.createTempFile(root, "import-", ".tmp");
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Cannot read calculator system file");
            long size = Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
            String target;
            if (bootSize(size) && !name.endsWith(".tcc2")) target = BOOT;
            else if (flashSize(size)) target = FLASH;
            else if (name.endsWith(".tcc2") && size > 0) target = OS;
            else throw new IOException("Choose a CX boot ROM, a Firebird NAND image or a CX II CAS .tcc2 update");
            Files.move(tmp, root.resolve(target), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }
}
