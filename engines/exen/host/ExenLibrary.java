// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.exen;

import android.content.Context;
import android.net.Uri;
import android.graphics.Bitmap;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.applist.GameArtwork;
import ru.playsoftware.j2meloader.catalog.ExenPackage;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.handheld.CartridgeLibrary;

public final class ExenLibrary extends CartridgeLibrary {
    private static final String SIMULATOR = "4a07fa5ee8961497c8e323e077867fdfd0ff7ce7001797bfe8dcb2ce9f3d2189";
    public ExenLibrary() { super("exen", ExenActivity.class); }
    @Override protected String platformName(Properties p) { return "In-Fusio ExEn"; }
    @Override protected int platformId(Properties p) { return 73; }
    @Override protected int firstCardId() { return -900000000; }
    @Override protected String variant(Properties p) { return "ExEn V2"; }
    @Override protected String filename(Properties p) { return "game.exn"; }
    @Override protected void configureProfile(ProfileModel p) { /* Shared phone keypad. */ }
    @Override protected boolean cartridge(String name) { return name.toLowerCase(Locale.ROOT).endsWith(".exn"); }
    @Override protected ZipEntry selectImage(ZipFile zip) throws IOException {
        ZipEntry entry = super.selectImage(zip);
        if (entry != null && (entry.getSize() < 0 || entry.getSize() > ExenPackage.MAX_BYTES))
            throw new IOException("Invalid ExEn package size");
        return entry;
    }
    @Override protected void inspectImage(File file, String name, Properties info) throws IOException {
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            String title = ExenPackage.name(in, file.length());
            if (title == null) throw new IOException("Invalid ExEn game header or resource directory");
            info.setProperty("title", title.replaceAll("(?<=[a-z])(?=[A-Z])", " "));
            info.setProperty("format", variant(info));
        }
    }
    @Override protected void extractInstalledArt(File game, File directory) throws IOException {
        File out = new File(directory,"icon.png");
        if (out.isFile() || game.length() > ExenPackage.MAX_BYTES) return;
        int[] icon = ExenCore.icon(game.getPath());
        if (icon == null) return;
        Bitmap bitmap = Bitmap.createBitmap(icon, 2, icon[0], icon[0], icon[1], Bitmap.Config.ARGB_8888);
        try { GameArtwork.writeBitmap(out, bitmap); } finally { bitmap.recycle(); }
    }
    @Override public void installSystemFile(Context c, Uri uri, String model) throws IOException {
        Path dir = new File(StoragePaths.library(c), "exen/system").toPath();
        Files.createDirectories(dir);
        String name = displayName(c,uri).toLowerCase(Locale.ROOT);
        try (InputStream input = c.getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IOException("Cannot open system file");
            if (!name.endsWith(".zip")) { install(dir,input,name); return; }
            try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(input))) {
                boolean found = false;
                for (ZipEntry e; (e=zip.getNextEntry())!=null;) {
                    String base = new File(e.getName().replace('\\','/')).getName().toLowerCase(Locale.ROOT);
                    if (!e.isDirectory() && (base.equals("gensimu.exe") || base.equals("eeprom.dat"))) {
                        install(dir,zip,base);
                        found=true;
                    }
                }
                if (!found) throw new IOException("The ZIP contains no ExEn V2 system files");
            }
        }
    }
    private static void install(Path dir, InputStream in, String name) throws IOException {
        boolean eeprom = name.equals("eeprom.dat");
        int length = eeprom ? 2048 : 405504;
        Path tmp = Files.createTempFile(dir,".install-", ".tmp");
        try {
            int total=0;
            byte[] buf=new byte[8192];
            try (OutputStream out=Files.newOutputStream(tmp)) {
                for (int n; (n=in.read(buf))!=-1;) {
                    total+=n;
                    if (total>length) throw new IOException("Unexpected ExEn system file size");
                    out.write(buf,0,n);
                }
            }
            if (total!=length || !eeprom && !SourceIdentity.sha256(tmp.toFile()).equals(SIMULATOR))
                throw new IOException("Choose the original ExEn V2 gensimu.exe or 2048-byte eeprom.dat");
            Files.move(tmp,dir.resolve(eeprom ? "eeprom.dat" : "gensimu.exe"),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }
}
