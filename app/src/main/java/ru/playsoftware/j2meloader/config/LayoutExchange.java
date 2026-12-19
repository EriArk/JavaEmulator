// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;
import java.io.*;
import java.util.function.Consumer;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.ui.AppPalette;
import ru.playsoftware.j2meloader.ui.Immersive;

/** Document picker bridge for game hosts (including plain Activity) and Settings. */
public final class LayoutExchange {
    private static final String MIME="application/vnd.abyssme.layout+json";
    private static final String SUFFIX=".abysslayout";

    public static final class Provider extends androidx.core.content.FileProvider {
        @Override public String getType(Uri uri) { return MIME; }
    }

    public static final class Receive extends androidx.appcompat.app.AppCompatActivity {
        @Override protected void onCreate(Bundle state) {
            super.onCreate(state);
            AppPalette.apply(this);
            Immersive.install(getWindow());
            Intent intent=getIntent();
            Uri uri;
            try {
                Object stream = Intent.ACTION_SEND.equals(intent.getAction())
                        ? intent.getParcelableExtra(Intent.EXTRA_STREAM) : intent.getData();
                uri = stream instanceof Uri ? (Uri) stream : null;
            } catch (RuntimeException malformed) { uri = null; }
            if (!document(uri) || checkUriPermission(uri, android.os.Process.myPid(), android.os.Process.myUid(),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION)!=android.content.pm.PackageManager.PERMISSION_GRANTED) {
                error(this,R.string.template_invalid);
                finish(); return;
            }
            read(this,uri,t -> SharedProfileDialog.receive(this,t),this::finish);
        }
    }

    private static boolean document(Uri uri) {
        return uri!=null && "content".equals(uri.getScheme()) && uri.getAuthority()!=null;
    }

    private static void error(Context c,int id) {
        Toast.makeText(c,id,Toast.LENGTH_LONG).show();
    }

    private static Activity host(Context c) {
        while (c instanceof ContextWrapper && !(c instanceof Activity)) c=((ContextWrapper)c).getBaseContext();
        return c instanceof Activity ? (Activity)c : null;
    }

    private static void read(Activity host,Uri uri,Consumer<TouchTemplate> ready,Runnable cancel) {
        new Thread(() -> {
            try (InputStream in=host.getContentResolver().openInputStream(uri)) {
                if (in==null) throw new IOException();
                TouchTemplate t=TouchLayoutFile.decode(in);
                host.runOnUiThread(() -> { if (!host.isFinishing() && !host.isDestroyed()) ready.accept(t); });
            } catch (IOException | RuntimeException e) {
                host.runOnUiThread(() -> {
                    error(host,e instanceof TouchLayoutFile.Unsupported ? R.string.template_version : R.string.template_invalid);
                    cancel.run();
                });
            }
        },"read-layout").start();
    }

    public static void open(Context c, Consumer<TouchTemplate> ready) {
        picker(c,null,null,ready);
    }

    public static void export(Context c,TouchTemplate t,boolean share) {
        try {
            byte[] bytes=TouchLayoutFile.encode(t);
            String name=t.name.replaceAll("[^\\p{L}\\p{N} _-]","_")+SUFFIX;
            if (!share) { picker(c,bytes,name,null); return; }
            File dir=new File(c.getCacheDir(),"shared-layouts");
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException();
            File[] old=dir.listFiles();
            if (old!=null) for (File file:old)
                if (file.lastModified()<System.currentTimeMillis()-86400000L) file.delete();
            File file=File.createTempFile("layout-",SUFFIX,dir);
            try (OutputStream out=new FileOutputStream(file)) { out.write(bytes); }
            Uri uri=androidx.core.content.FileProvider.getUriForFile(c,c.getPackageName()+".layouts",file,name);
            Intent send=new Intent(Intent.ACTION_SEND).setType(MIME).putExtra(Intent.EXTRA_STREAM,uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(ClipData.newUri(c.getContentResolver(),name,uri));
            host(c).startActivity(Intent.createChooser(send,c.getString(R.string.template_share)));
        } catch (IOException | RuntimeException ex) { error(c,R.string.library_export_failed); }
    }

    private static void picker(Context c,byte[] bytes,String name,Consumer<TouchTemplate> callback) {
        Activity host=host(c);
        if (host==null || host.isFinishing() || host.isDestroyed() || host.getFragmentManager().isStateSaved()) {
            error(c,R.string.template_storage); return;
        }
        Picker picker=new Picker();
        picker.callback=callback;
        picker.bytes=bytes;
        host.getFragmentManager().beginTransaction().add(picker,null).commitNow();
        Intent i=new Intent(bytes==null ? Intent.ACTION_OPEN_DOCUMENT : Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType(bytes==null ? "*/*" : MIME);
        if (name!=null) i.putExtra(Intent.EXTRA_TITLE,name);
        try { picker.startActivityForResult(i,1); }
        catch (RuntimeException e) { picker.remove(); error(c,R.string.template_storage); }
    }

    public static final class Picker extends android.app.Fragment {
        private Consumer<TouchTemplate> callback;
        private byte[] bytes;
        void remove() { getFragmentManager().beginTransaction().remove(this).commitAllowingStateLoss(); }
        @Override public void onActivityResult(int request,int result,Intent data) {
            Activity host=getActivity();
            remove();
            if (result!=Activity.RESULT_OK || data==null || !document(data.getData())) return;
            Uri uri=data.getData();
            if (callback!=null) { read(host,uri,callback,()->{}); return; }
            if (bytes==null) { error(host,R.string.template_storage); return; }
            new Thread(() -> {
                try (OutputStream out=host.getContentResolver().openOutputStream(uri,"wt")) {
                    if (out==null) throw new IOException();
                    out.write(bytes);
                } catch (IOException | RuntimeException e) {
                    host.runOnUiThread(() -> error(host,R.string.library_export_failed));
                    return;
                }
                host.runOnUiThread(() -> error(host,R.string.template_saved));
            },"write-layout").start();
        }
    }
}
