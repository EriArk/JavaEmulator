/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gamewatch;

import android.content.Context;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.catalog.BallSet;
import android.net.Uri;
import java.io.*;
import java.util.Locale;
import java.util.Properties;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.handheld.LibretroKeys;
import ru.playsoftware.j2meloader.input.PlatformControls;
import ru.playsoftware.j2meloader.handheld.ManagedGameLibrary;

public final class WatchLibrary extends ManagedGameLibrary {
    public WatchLibrary() { super("gamewatch",WatchActivity.class); }
    @Override public ExternalLibrary.Item install(Context c,Uri uri) throws IOException {
        try (InputStream stream=c.getContentResolver().openInputStream(uri)) {
            if (stream==null) throw new IOException("Could not open simulator");
            BufferedInputStream in=new BufferedInputStream(stream);
            in.mark(4);
            boolean collection=in.read()=='P' && in.read()=='K' && in.read()==3 && in.read()==4;
            in.reset();
            if (collection) try (ZipInputStream zip=new ZipInputStream(in)) {
                ExternalLibrary.Item first=null;
                String source=SourceIdentity.key(uri);
                BallSet ball=null;
                for (ZipEntry entry; (entry=zip.getNextEntry())!=null;) {
                    String path=entry.getName().replace('\\','/');
                    if (entry.isDirectory()) continue;
                    if (BuildConfig.MAME_HANDHELDS_PROBE && BallSet.region(path)) {
                        if (ball==null) ball=new BallSet();
                        ball.read(path,zip);
                        continue;
                    }
                    if (!path.toLowerCase(Locale.ROOT).endsWith(".mgw")) continue;
                    String key=first==null ? source : source+"#entry="+Uri.encode(path);
                    ExternalLibrary.Item item=installStream(c,path.substring(path.lastIndexOf('/')+1),key,zip);
                    if (first==null) first=item;
                }
                if (ball!=null) {
                    String key=first==null ? source : source+"#entry="+BallSet.MACHINE;
                    ExternalLibrary.Item item=installStream(c,BallSet.ARCHIVE,key,ball.archive());
                    if (first==null) first=item;
                }
                if (first==null) throw new IOException("No supported Game & Watch game was found in the ZIP.");
                return first;
            }
            String name=displayName(c,uri);
            if (BallSet.ARCHIVE.equalsIgnoreCase(name)) throw new IOException("Invalid Ball ZIP.");
            return installStream(c,name,SourceIdentity.key(uri),in);
        }
    }
    @Override protected String inspect(Context c, File file,String name, Properties info) throws IOException {
        if (BallSet.ARCHIVE.equals(name)) {
            info.setProperty("title","Ball");
            info.setProperty("machine",BallSet.MACHINE);
            info.setProperty("controlLayout","gamewatch-ball");
            return SourceIdentity.sha256(file);
        }
        String title=name.replaceFirst("(?i)\\.mgw$","");
        // Keep the model/edition in the title: several simulators share the same short name.
        info.setProperty("title",title);
        WatchArtwork.inspect(file,file.getParentFile());
        return SourceIdentity.sha256(file);
    }
    @Override protected boolean refreshContentOnImport(Properties info) { return !isBall(info); }
    File installed(Context c,String id) throws IOException {
        if (id==null || !id.matches("[a-f0-9]{64}")) throw new IOException("Invalid simulator ID");
        File file=new File(new File(root(c),id),"game.mgw");
        if (!file.isFile()) {
            if (new File(file.getParentFile(),BallSet.ARCHIVE).isFile())
                throw new IOException("Open Ball in a build with the SM5A hardware core.");
            throw new IOException("Import this simulator first.");
        }
        return file;
    }
    static void defaultMappings(ProfileModel p) {
        LibretroKeys.defaultMappings(p, PlatformControls.DELETE, PlatformControls.INSERT);
    }
    @Override protected void configureProfile(ProfileModel p) {
        if (p.platformControls == PlatformControls.forEngine("gamewatch-ball")) LibretroKeys.defaultMappings(p);
        else defaultMappings(p);
    }
    private boolean isBall(Properties p) { return BallSet.MACHINE.equals(p.getProperty("machine")); }
    @Override protected String activityName(Properties p) {
        return isBall(p) && BuildConfig.MAME_HANDHELDS_PROBE ? "io.github.eriark.abyssme.gameking.BallActivity" : super.activityName(p);
    }
    @Override protected String filename(Properties p) { return isBall(p) ? BallSet.ARCHIVE : "game.mgw"; }
    @Override protected String variant(Properties p) { return isBall(p) ? "Nintendo AC-01" : "MADrigal simulator"; }
    @Override protected int firstCardId() { return -1060000000; }
    @Override protected int platformId(Properties p) { return 40; }
    @Override protected String platformName(Properties p) { return "Game & Watch"; }
}
