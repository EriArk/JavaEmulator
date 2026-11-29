/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import com.android.dex.Dex;
import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.config.Config;
import ru.woesss.j2me.jar.Descriptor;

public final class JskyPackages {
    public static final int SHELF = 33;
    private static final String MARKER = ".jsky";
    private static final String STANDARD = ".jsky-checked";
    private JskyPackages() {}

    public static void index(File installed, Descriptor descriptor) throws IOException {
        if (!BuildConfig.JSKY_PROBE) return;
        boolean carrier = false;
        for (Map.Entry<String, String> field : descriptor.getAttrs().entrySet()) {
            String key = field.getKey().toLowerCase(Locale.ROOT);
            String value = field.getValue().toUpperCase(Locale.ROOT);
            if (key.startsWith("j-phone-") || key.equals("midlet-ocl") && value.startsWith("JOCL-")) {
                carrier = true;
                break;
            }
        }
        if (!carrier) {
            for (String type : new Dex(new File(installed, Config.MIDLET_DEX_FILE)).typeNames()) {
                if (type.startsWith("Lcom/jblend/media/png/") || type.startsWith("Lcom/jblend/media/smaf/") || type.startsWith("Lcom/j_phone/") || type.startsWith("Lcom/jblend/graphics/sprite/")
                        || type.startsWith("Lcom/vodafone/v10/") || type.startsWith("Lcom/mexa/")) {
                    carrier = true;
                    break;
                }
            }
        }
        File obsolete = new File(installed, carrier ? STANDARD : MARKER);
        if (obsolete.exists() && !obsolete.delete()) throw new IOException("Cannot update carrier marker");
        new File(installed, carrier ? MARKER : STANDARD).createNewFile();
    }

    /** Called on the catalog database worker for titles converted before carrier shelves existed. */
    public static void indexExisting(File dir) {
        if (!BuildConfig.JSKY_PROBE || installed(dir) || new File(dir, STANDARD).isFile()) return;
        File descriptor = new File(dir, Config.MIDLET_MANIFEST_FILE);
        if (!descriptor.isFile() || !new File(dir, Config.MIDLET_DEX_FILE).isFile()) return;
        try {
            index(dir, new Descriptor(descriptor, false));
        } catch (IOException | RuntimeException e) {
            android.util.Log.w("J-SKY", "Cannot classify " + dir.getName(), e);
        }
    }

    public static boolean installed(File dir) {
        return BuildConfig.JSKY_PROBE && new File(dir, MARKER).isFile();
    }
}
