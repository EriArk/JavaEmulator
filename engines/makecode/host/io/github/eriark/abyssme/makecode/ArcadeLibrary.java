/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.makecode;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.ZipFile;
import org.json.*;
import ru.playsoftware.j2meloader.catalog.MakeCodeProject;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;

public final class ArcadeLibrary extends ManagedGameLibrary {
    public ArcadeLibrary() { super("makecode",ArcadeActivity.class); }
    @Override protected String inspect(Context context,File file,String name,Properties info) throws IOException {
        String lower=name.toLowerCase(Locale.ROOT);
        try {
            JSONObject files;
            if (lower.endsWith(".png")) files=MakeCodeProject.image(file,new File(file.getParentFile(),"cover.png"));
            else if (lower.endsWith(".zip")) try (ZipFile zip=new ZipFile(file)) { files=MakeCodeProject.zipFiles(zip); }
            else try (InputStream in=new FileInputStream(file)) { files=MakeCodeProject.export(in); }
            JSONObject config=MakeCodeProject.config(files);
            String title=config.optString("name");
            if (!title.trim().isEmpty()) info.setProperty("title",title);
            JSONObject canonical=new JSONObject();
            List<String> keys=new ArrayList<>();files.keys().forEachRemaining(keys::add);Collections.sort(keys);
            for (String key:keys) canonical.put(key,files.getString(key));
            Files.write(file.toPath(),canonical.toString().getBytes(StandardCharsets.UTF_8));
            return SourceIdentity.sha256(file);
        } catch(JSONException e) { throw new IOException("Invalid MakeCode project",e); }
    }
    @Override protected String filename(Properties p) { return "game.mkcd-arcade"; }
    @Override protected int platformId(Properties p) { return 36; }
    @Override protected String platformName(Properties p) { return "MakeCode Arcade"; }
    @Override protected int firstCardId() { return -1080000000; }
    @Override protected String variant(Properties p) { return "Arcade project"; }
}
