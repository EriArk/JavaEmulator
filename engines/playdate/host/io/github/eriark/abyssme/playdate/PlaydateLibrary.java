/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.playdate;

import android.content.Context;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.*;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.handheld.*;

public final class PlaydateLibrary extends ManagedGameLibrary {
    public PlaydateLibrary() { super("playdate",PlaydateActivity.class); }
    @Override public ExternalLibrary.Item install(Context c,android.net.Uri uri) throws IOException {
        if (!android.provider.DocumentsContract.isTreeUri(uri) || uri.getPathSegments().contains("document"))
            return super.install(c,uri);
        androidx.documentfile.provider.DocumentFile tree=androidx.documentfile.provider.DocumentFile.fromTreeUri(c,uri);
        if (tree==null || tree.findFile("pdxinfo")==null) throw new IOException("Choose the .pdx folder containing pdxinfo.");
        Path archive=Files.createTempFile(c.getCacheDir().toPath(),"playdate-", ".zip");
        try {
            try (ZipOutputStream out=new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(archive)))) {
                PdxFolder.pack(c,tree,"",out,new HashSet<>());
            }
            try (InputStream in=Files.newInputStream(archive)) {
                return installStream(c,tree.getName()+".zip",SourceIdentity.key(uri),in);
            }
        } finally { Files.deleteIfExists(archive); }
    }
    @Override protected String inspect(Context context,File file,String name,Properties info) throws IOException {
        try (ZipFile zip=new ZipFile(file)) {
            PlaydatePackage pdx=PlaydatePackage.read(zip);
            if (pdx==null) throw new IOException("Choose a ZIP containing a .pdx game.");
            String bundle=pdx.info.getProperty("bundleID","");
            if (bundle.equals("..") || bundle.equals(".")) throw new IOException("Invalid Playdate bundle ID");
            info.setProperty("title",pdx.info.getProperty("name",name));
            info.setProperty("version",pdx.info.getProperty("version",""));
            info.setProperty("format",zip.getEntry(pdx.prefix+"pdex.bin")!=null ? "Native" : "Lua");
            String raw=SourceIdentity.sha256(file);
            if (new File(root(context),raw).isDirectory()) return raw;
            String digest=pdx.identity(zip);
            info.setProperty("pdxDigest",digest);
            File[] packages=root(context).listFiles();
            if (packages!=null) for (File card:packages) {
                if (!card.getName().matches("[a-f0-9]{64}")) continue;
                Properties previous=load(card);
                if (digest.equals(previous.getProperty("pdxDigest"))) return card.getName();
                if (previous.getProperty("pdxDigest")==null && info.getProperty("title").equals(previous.getProperty("title"))) {
                    try (ZipFile old=new ZipFile(new File(card,"game.pdx.zip"))) {
                        PlaydatePackage oldPdx=PlaydatePackage.read(old);
                        if (oldPdx!=null && digest.equals(oldPdx.identity(old))) return card.getName();
                    }
                }
            }
            String art=pdx.info.getProperty("imagePath","").replaceAll("/+$","");
            if (!art.isEmpty()) {
                PlaydateLabel.write(zip,pdx.prefix+art+"/card.pdi",new File(file.getParentFile(),"cover.png"));
                PlaydateLabel.write(zip,pdx.prefix+art+"/icon.pdi",new File(file.getParentFile(),"icon.png"));
            }
            return digest;
        }
    }
    File unpack(Context context,String id) throws IOException {
        if (id==null || !id.matches("[0-9a-f]{64}")) throw new IOException("Invalid Playdate card");
        File directory=new File(context.getCacheDir(),"pdx");
        Files.createDirectories(directory.toPath());
        File target=new File(directory,id);
        if (target.isDirectory()) return target;
        Path stage=Files.createTempDirectory(directory.toPath(),".install-");
        try (ZipFile zip=new ZipFile(new File(new File(root(context),id),"game.pdx.zip"))) {
            PlaydatePackage pdx=PlaydatePackage.read(zip);
            if (pdx==null) throw new IOException("Missing Playdate game manifest");

            for (Enumeration<? extends ZipEntry> it=zip.entries();it.hasMoreElements();) {
                ZipEntry e=it.nextElement();
                if (e.isDirectory() || !e.getName().startsWith(pdx.prefix)) continue;
                String rel=e.getName().substring(pdx.prefix.length());
                if (rel.startsWith("__MACOSX/")) continue;
                Path path=stage.resolve(rel).normalize();
                if (!path.startsWith(stage) || path.equals(stage) || rel.indexOf('\\')>=0) throw new IOException("Invalid path in PDX");
                Files.createDirectories(path.getParent());
                try (InputStream in=zip.getInputStream(e); OutputStream out=Files.newOutputStream(path,StandardOpenOption.CREATE_NEW)) {
                    byte[] buffer=new byte[16384];
                    for (int n;(n=in.read(buffer))!=-1;) {
                        out.write(buffer,0,n);
                    }
                }
            }
            Files.move(stage,target.toPath(),StandardCopyOption.ATOMIC_MOVE);
        } finally { if (Files.exists(stage)) removeTree(stage.toFile()); }
        return target;
    }
    @Override protected String platformName(Properties p) { return "Playdate"; }
    @Override protected int platformId(Properties p) { return 44; }
    @Override protected String variant(Properties p) { return p.getProperty("format","PDX"); }
    @Override protected String filename(Properties p) { return "game.pdx.zip"; }
    @Override protected int firstCardId() { return -970000000; }
    static void defaults(ProfileModel profile) {
        LibretroKeys.defaultMappings(profile, '*', '#');
        // Upgrade the original factory preset without editing user-defined bindings.
        android.util.SparseIntArray old = javax.microedition.lcdui.keyboard.KeyMapper.getDefaultKeyMap();
        old.put(android.view.KeyEvent.KEYCODE_BUTTON_L2,'*');
        old.put(android.view.KeyEvent.KEYCODE_BUTTON_R2,'#');
        old.put(android.view.KeyEvent.KEYCODE_BUTTON_SELECT,'7');
        old.put(android.view.KeyEvent.KEYCODE_BUTTON_START,'9');
        int left = ru.playsoftware.j2meloader.input.ControllerInput.RIGHT_STICK_LEFT;
        int right = ru.playsoftware.j2meloader.input.ControllerInput.RIGHT_STICK_RIGHT;
        old.put(left,'*');
        old.put(right,'#');
        for (ProfileModel.KeyMappingProfile binding : profile.keyMappingProfiles) {
            if ("Native arrows".equals(binding.name) && matches(old, binding.mappings)) {
                binding.mappings.delete(left);
                binding.mappings.delete(right);
            }
        }
    }
    private static boolean matches(android.util.SparseIntArray expected, android.util.SparseIntArray actual) {
        if (expected.size() != actual.size()) return false;
        for (int i=0; i<expected.size(); i++)
            if (expected.keyAt(i) != actual.keyAt(i) || expected.valueAt(i) != actual.valueAt(i)) return false;
        return true;
    }
    @Override protected void configureProfile(ProfileModel p) { defaults(p); }
}
