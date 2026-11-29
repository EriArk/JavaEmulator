/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.tizen;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.catalog.TizenWidget;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;

public final class TizenLibrary extends ManagedGameLibrary {
    public TizenLibrary() { super("tizen", TizenGameActivity.class); }
    @Override protected String inspect(Context context, File file, String name, Properties info) throws IOException {
        if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) unwrap(file);
        try (ZipFile zip = new ZipFile(file)) {
            TizenWidget widget = TizenWidget.read(zip);
            if (widget == null) throw new IOException("Select a Tizen web widget with config.xml");
            if (!widget.profile.isEmpty()) info.setProperty("profile",widget.profile);
            widget.entryPoint(zip);
            info.setProperty("format", "wgt");
            info.setProperty("title", widget.title);
            info.setProperty("version", widget.version);
        }
        return SourceIdentity.sha256(file);
    }
    private static void unwrap(File file) throws IOException {
        File inner = new File(file.getParentFile(), "widget.wgt");
        try (ZipFile zip = new ZipFile(file)) {
            if (zip.getEntry("config.xml") != null && TizenWidget.read(zip) != null) return;
            ZipEntry widget = null;
            for (Enumeration<? extends ZipEntry> it = zip.entries(); it.hasMoreElements();) {
                ZipEntry e = it.nextElement();
                if (e.isDirectory() || !e.getName().toLowerCase(Locale.ROOT).endsWith(".wgt")) continue;
                if (widget != null) throw new IOException("Open the individual .wgt files in this collection");
                widget = e;
            }
            if (widget == null) throw new IOException("No Tizen widget in ZIP");
            try (InputStream in = zip.getInputStream(widget)) { Files.copy(in, inner.toPath()); }
        }
        Files.move(inner.toPath(),file.toPath(),StandardCopyOption.REPLACE_EXISTING);
    }
    @Override protected void extractInstalledArt(File game, File directory) throws IOException {
        try (ZipFile zip = new ZipFile(game)) {
            TizenWidget widget = TizenWidget.read(zip);
            if (widget == null || widget.icon.isEmpty()) return;
            String path = TizenWidget.resourcePath(Uri.parse(widget.icon));
            ZipEntry icon = path == null ? null : zip.getEntry(path);
            if (icon == null || icon.getSize() > 16 * 1024 * 1024) return;
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            try (InputStream in = zip.getInputStream(icon)) { BitmapFactory.decodeStream(in,null,options); }
            if (options.outWidth <= 0 || options.outHeight <= 0) return;
            options.inJustDecodeBounds = false;
            options.inSampleSize = 1;
            while (Math.max(options.outWidth,options.outHeight) / options.inSampleSize > 1024) options.inSampleSize *= 2;
            try (InputStream in = zip.getInputStream(icon)) {
                Bitmap bitmap = BitmapFactory.decodeStream(in,null,options);
                if (bitmap == null) return;
                try (OutputStream out = new FileOutputStream(new File(directory,"icon.png"))) {
                    bitmap.compress(Bitmap.CompressFormat.PNG,100,out);
                } finally { bitmap.recycle(); }
            }
        }
    }
    @Override protected String filename(Properties p) { return "game.wgt"; }
    @Override protected int platformId(Properties p) { return TizenWidget.SHELF; }
    @Override protected String platformName(Properties p) { return "Tizen Mobile"; }
    @Override protected int firstCardId() { return -1070000000; }
    @Override protected String variant(Properties p) { String profile = p.getProperty("profile","");
        return "WGT " + p.getProperty("version","") + (profile.isEmpty() ? "" : " · " + profile); }
}
