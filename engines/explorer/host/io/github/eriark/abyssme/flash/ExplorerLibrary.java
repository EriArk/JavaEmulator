// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.flash;

import android.content.Context;
import android.net.Uri;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.ExplorerMedia;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

public final class ExplorerLibrary extends FlashLibrary {
    public ExplorerLibrary() { super("explorer", ExplorerActivity.class); }
    @Override protected int firstCardId() { return -470000000; }
    @Override protected String filename(Properties p) { return "game.zip"; }
    @Override protected int platformId(Properties p) { return 80; }
    @Override protected String platformName(Properties p) { return "Leapster Explorer"; }
    @Override protected String variant(Properties p) { return p.getProperty("version", "Explorer"); }

    @Override protected String inspect(Context c, File file, String name, Properties info) throws IOException {
        try (BufferedInputStream in = new BufferedInputStream(new FileInputStream(file))) {
            in.mark(2);
            boolean compressed = in.read() == 'B' && in.read() == 'Z';
            in.reset();
            if (compressed) {
                Path normalized = file.toPath().resolveSibling("application.zip");
                try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(normalized))) {
                    ExplorerMedia.readTar(in, out);
                }
                Files.move(normalized, file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        try (ZipFile zip = new ZipFile(file)) {
            Properties p = ExplorerMedia.find(zip);
            if (p == null) throw new IOException("Choose an Explorer application with a Flash entry in meta.inf");
            String prefix = p.getProperty("prefix"), entry = p.getProperty("AppSo");
            try (InputStream in = zip.getInputStream(zip.getEntry(prefix + entry))) {
                SwfMovie movie = SwfMovie.read(in);
                info.setProperty("width", Integer.toString(movie.width));
                info.setProperty("height", Integer.toString(movie.height));
            }
            info.setProperty("title", p.getProperty("Name", name));
            info.setProperty("prefix", prefix);
            info.setProperty("entry", entry);
            info.setProperty("version", p.getProperty("Version", "Explorer"));
            String icon = p.getProperty("Icon", "");
            if (ExplorerMedia.safe(icon)) {
                ZipEntry art = zip.getEntry(prefix + icon);
                if (art != null && art.getSize() > 0 && art.getSize() <= (4 << 20)) {
                    try (InputStream in = zip.getInputStream(art)) {
                        ExplorerIcon.extract(in, icon, new File(file.getParentFile(), "icon.png"));
                    } catch (IOException ignored) { /* Cards also support player-selected art. */ }
                }
            }
            String pid = p.getProperty("PackageID", "");
            if (pid.isEmpty()) return SourceIdentity.sha256(file);
            try {
                byte[] hash = MessageDigest.getInstance("SHA-256").digest(pid.getBytes(StandardCharsets.UTF_8));
                StringBuilder id = new StringBuilder();
                for (byte b : hash) id.append(String.format(Locale.ROOT,"%02x", b & 255));
                return id.toString();
            } catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
        }
    }

    static File system(Context c) { return new File(StoragePaths.library(c), "explorer/system/base.zip"); }

    @Override public void installSystemFile(Context c, Uri uri, String model) throws IOException {
        Path dest = system(c).toPath();
        Files.createDirectories(dest.getParent());
        Path tmp = Files.createTempFile(dest.getParent(), ".base-", ".zip");
        Path converted = Files.createTempFile(dest.getParent(), ".resources-", ".zip");
        try {
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException("Cannot open Explorer system ZIP");
                Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
            }
            Path selected = tmp;
            try (ZipFile zip = new ZipFile(tmp.toFile())) {
                ZipEntry meta = zip.getEntry("Firmware-Base/meta.inf");
                if (meta != null) {
                    Properties p;
                    try (InputStream in = zip.getInputStream(meta)) {
                        p = ru.playsoftware.j2meloader.catalog.DidjPackage.metadata(in);
                    }
                    if (!"LeapsterExplorer".equals(p.getProperty("Device")) || !"DiskImage".equals(p.getProperty("Type")))
                        throw new IOException("Choose firmware for the original Leapster Explorer");
                    ZipEntry ubi = zip.stream().filter(e -> e.getName().startsWith("Firmware-Base/") &&
                            e.getName().endsWith("erootfs.ubi")).findFirst().orElseThrow(() -> new IOException("Missing Explorer root filesystem"));
                    ExplorerFirmware.convert(zip, ubi, converted);
                    selected = converted;
                } else if (zip.stream().noneMatch(e -> e.getName().startsWith("LF/Base/") && !e.isDirectory())) {
                    throw new IOException("Choose the Explorer Firmware Base LFP or a ZIP containing LF/Base");
                }
            }
            Files.move(selected, dest, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
            Files.deleteIfExists(converted);
        }
    }
}
