// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.blackberry;

import android.content.Context;
import com.chaquo.python.PyObject;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;
import java.io.*;
import java.util.Properties;
import org.json.*;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;

public final class BlackBerryLibrary extends ManagedGameLibrary {
    public BlackBerryLibrary() { super("blackberry", BlackBerryActivity.class); }
    @Override protected int platformId(Properties info) { return 60; }
    @Override protected String platformName(Properties info) { return "BlackBerry OS"; }
    @Override protected String variant(Properties info) { return "COD"; }
    @Override protected String filename(Properties info) { return "game.cod"; }
    @Override protected int firstCardId() { return -859000000; }

    static synchronized PyObject runtime(Context context) {
        if (!Python.isStarted()) Python.start(new AndroidPlatform(context.getApplicationContext()));
        return Python.getInstance().getModule("android_cod");
    }

    private static final Object IMPORT_LOCK = new Object();
    private PyObject engine;

    @Override public ru.playsoftware.j2meloader.catalog.ExternalLibrary.Item install(
            Context context, android.net.Uri source) throws IOException {
        synchronized (IMPORT_LOCK) { return super.install(context, source); }
    }

    @Override protected String inspect(Context context, File file, String name, Properties info) throws IOException {
        try {
            if (name.toLowerCase(java.util.Locale.ROOT).endsWith(".rar")) {
                if (!ru.playsoftware.j2meloader.catalog.BadaPackage.hasRarDecoder())
                    throw new IOException("Extract the COD files from the RAR and import them together as a ZIP.");
                File zip = new File(file.getParentFile(), "siblings.zip");
                ru.playsoftware.j2meloader.catalog.BadaPackage.unpack(file, zip);
                java.nio.file.Files.move(zip.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            engine = runtime(context);
            JSONObject meta = new JSONObject(engine.callAttr("metadata", file.toString()).toString());
            for (String key : new String[]{"title", "width", "height"}) info.setProperty(key, meta.getString(key));
            info.setProperty("format", "COD");
            String suite = meta.getString("id");
            info.setProperty("suite", suite);
            File[] folders = root(context).listFiles();
            if (folders != null) for (File dir : folders) {
                if (!dir.getName().matches("[a-f0-9]{64}")) continue;
                if (!new File(dir, "game.cod").isFile()) continue;
                Properties installed = load(dir);
                String previous = installed.getProperty("suite");
                if (previous == null) {
                    JSONObject old = new JSONObject(engine.callAttr("metadata",new File(dir,"game.cod").toString()).toString());
                    previous = old.getString("id");
                }
                if (suite.equals(previous)) return dir.getName();
            }
            return suite;
        } catch (RuntimeException | JSONException e) { throw new IOException("Cannot import COD: " + e.getMessage(), e); }
    }

    @Override protected void mergePackage(File stage, File target) throws IOException {
        File installed = new File(target,"game.cod");
        try {
            engine.callAttr("merge",installed.toString(),new File(stage,"import").toString());
            JSONObject meta = new JSONObject(engine.callAttr("metadata",installed.toString()).toString());
            Properties info = load(target);
            if (!info.containsKey("importedTitle")) info.setProperty("title",meta.getString("title"));
            info.setProperty("suite",meta.getString("id"));
            store(target,info);
        } catch (RuntimeException | JSONException e) { throw new IOException("Cannot merge COD modules: "+e.getMessage(),e); }
    }

    File directory(Context context, String id) throws IOException {
        if (id == null || !id.matches("[a-f0-9]{64}")) throw new IOException("Choose an installed COD game");
        return new File(root(context), id);
    }

    static Properties details(File dir) throws IOException { return load(dir); }
}
