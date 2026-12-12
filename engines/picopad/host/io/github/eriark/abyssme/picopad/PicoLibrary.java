/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.picopad;

import io.github.eriark.abyssme.thumby.ThumbyLibrary;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.util.Properties;
import java.io.*;
import java.util.zip.*;
import org.json.*;
import ru.playsoftware.j2meloader.catalog.ThumbyPackage;
import ru.playsoftware.j2meloader.util.IOUtils;

public final class PicoLibrary extends ThumbyLibrary {
    public PicoLibrary() { super("picopad", true, PicoActivity.class); }
    private static final android.util.LruCache<String, String> legacyDigests = new android.util.LruCache<>(128);

    @Override protected String archiveDigest(File directory, Properties info) {
        String hash = super.archiveDigest(directory, info);
        if (hash != null || !"game.zip".equals(filename(info))) return hash;
        // Legacy installs retained the ZIP, but their directory ID also included its name.
        File zip = new File(directory, filename(info));
        if (!zip.isFile()) return null;
        String key = zip.getAbsolutePath() + ":" + zip.lastModified() + ":" + zip.length();
        String cached = legacyDigests.get(key);
        if (cached != null) return cached;
        try {
            hash = ru.playsoftware.j2meloader.catalog.SourceIdentity.sha256(zip);
            legacyDigests.put(key, hash);
            return hash;
        } catch (IOException unavailable) {
            return null;
        }
    }

    @Override protected String inspect(Context context, File file, String name, Properties info) throws IOException {
        String id = super.inspect(context, file, name, info);
        try (ZipFile zip = new ZipFile(file)) {
            ThumbyPackage game = ThumbyPackage.read(zip, true, info.getProperty("directory"), true);
            String variant = ThumbyPackage.picoVariant(zip.getInputStream(game.files.get(game.main)));
            if (variant != null) info.setProperty("runtime", variant);
            String icon = "icon.bmp";
            ZipEntry metadata = game.files.get("metadata.json");
            if (metadata != null && metadata.getSize() <= 65536) {
                try (InputStream in = zip.getInputStream(metadata)) {
                    JSONObject meta = new JSONObject(new String(IOUtils.toByteArray(in), java.nio.charset.StandardCharsets.UTF_8));
                    icon = meta.optString("icon", icon);
                    String title = meta.optString("title", "").trim();
                    if (!title.isEmpty()) info.setProperty("title", title);
                } catch (JSONException ignored) { /* Package metadata is optional. */ }
            }
            ZipEntry art = game.files.get(icon);
            if (art != null) writeIcon(zip, art, file.getParentFile());
        }
        return id;
    }
    private static void writeIcon(ZipFile zip, ZipEntry art, File dir) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream in = zip.getInputStream(art)) { BitmapFactory.decodeStream(in, null, options); }
        if (options.outWidth <= 0 || options.outHeight <= 0) return;
        options.inSampleSize = 1;
        while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 512) options.inSampleSize *= 2;
        options.inJustDecodeBounds = false;
        try (InputStream in = zip.getInputStream(art)) {
            Bitmap bmp = BitmapFactory.decodeStream(in, null, options);
            if (bmp != null) try (OutputStream out = new FileOutputStream(new File(dir, "icon.png"))) {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
        }
    }
    @Override protected int platformId(Properties p) { return 46; }
    @Override protected String platformName(Properties p) { return "PicoPad / picogame"; }
    @Override protected String variant(Properties p) { return p.getProperty("runtime", "picogame Python"); }
    @Override protected int firstCardId() { return -930000000; }
}
