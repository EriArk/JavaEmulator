/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.storage;

import android.app.*;
import android.os.*;
import android.content.*;
import android.widget.*;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import org.json.JSONObject;
import ru.playsoftware.j2meloader.MainActivity;

/** Dedicated process: moving files never races a live game VM or Room connection. */
public final class StorageActivity extends ru.playsoftware.j2meloader.settings.CompactSettingsActivity {
    private LinearLayout content;
    private TextView progress;
    private Thread worker;
    private int generation;
    private boolean locations;
    private String pickerVolume, restoreTree;
    private static final int PICK = 160, RW = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private final BroadcastReceiver media = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { if (locations) showLocations(); }
    };
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            pickerVolume = state.getString("pickerVolume");
            restoreTree = state.getString("restoreTree");
        }
        locations = true;
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("pickerVolume",pickerVolume);
        state.putString("restoreTree",restoreTree);
    }
    @Override protected void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter();
        for (String action : new String[]{Intent.ACTION_MEDIA_MOUNTED,Intent.ACTION_MEDIA_EJECT,Intent.ACTION_MEDIA_UNMOUNTED,Intent.ACTION_MEDIA_REMOVED,Intent.ACTION_MEDIA_BAD_REMOVAL})
            filter.addAction(action);
        filter.addDataScheme("file");
        registerReceiver(media,filter);
        if (locations) showLocations();
    }
    @Override protected void onStop() { unregisterReceiver(media); super.onStop(); }
    public static boolean guard(Activity activity) {
        if(StoragePaths.available(activity)&&!StoragePaths.moving(activity))return false;
        activity.startActivity(new Intent(activity,StorageActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        activity.finish();return true;
    }
    private void page(String title) {
        generation++; locations=false;
        ScrollView scroll=new ScrollView(this);content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(16*getResources().getDisplayMetrics().density);content.setPadding(pad,pad,pad,pad);scroll.addView(content);screenContent.removeAllViews();screenContent.addView(scroll);screenTitle(title);
    }
    private TextView text(String s) {TextView v=new TextView(this);v.setText(s);v.setPadding(0,12,0,12);content.addView(v);return v;}
    private void button(String s,Runnable action) {Button b=new Button(this);b.setText(s);b.setOnClickListener(v->action.run());content.addView(b);}
    private void showLocations() {
        page("Library storage location");
        locations=true;
        if(StoragePaths.moving(this)) {
            offerRestore(StoragePaths.read(StoragePaths.journal(this)));
            offerRestore(StoragePaths.read(StoragePaths.pointer(this)));
            text("A library move needs recovery. No unverified originals are deleted. Reinsert any missing card, then retry or keep the original location.");
            button("Retry / finish move",()->work(()->{stopOtherProcesses();new LibraryMove(this).run(StoragePaths.read(StoragePaths.journal(this)),this::status);}));
            button("Keep original location",()->work(()->{new LibraryMove(this).cancelUncommitted();}));
            return;
        }
        if(!StoragePaths.available(this)) {
            offerRestore(StoragePaths.read(StoragePaths.pointer(this)));
            text("The selected library storage is unavailable. Reconnect the selected storage or restore folder access, then retry. Your library and virtual phones are kept in their original location.");
            button("Retry",this::showLocations);return;
        }
        text("Current library: "+StoragePaths.library(this)+"\nVirtual phones: "+StoragePaths.phones(this));
        text("Moves installed games, saves, profiles and all virtual phones. Android app-specific storage is removed when you uninstall AbyssME. Keep a separate backup. Folders added for scanning remain in their original locations.");
        int token = generation;
        TextView checking = text("Checking available storage…");
        new Thread(() -> {
            java.util.ArrayList<Runnable> entries = new java.util.ArrayList<>();
            StorageManager sm = getSystemService(StorageManager.class);
            String current = StoragePaths.read(StoragePaths.pointer(this)).optString("volume",StoragePaths.primary(this).getPath());
            for (boolean shared : new boolean[]{false,true}) {
                File[] dirs = shared ? getExternalMediaDirs() : getExternalFilesDirs(null);
                for (File dir : dirs) {
                    if (!LibraryDestination.usable(dir)) continue;
                    StorageVolume volume = sm.getStorageVolume(dir);
                    if (volume == null) continue;
                    String medium = volume.isRemovable() ? "Removable SD card" : volume.getDescription(this);
                    String label = medium + (shared ? " · Shared folder" : " · App storage") + "\n" +
                            android.text.format.Formatter.formatFileSize(this,dir.getUsableSpace()) + " free";
                    entries.add(() -> {
                        if (current.equals(dir.getPath())) text(label + " (current)");
                        else button(label,() -> estimate(dir,shared,""));
                    });
                    if (shared && volume.createOpenDocumentTreeIntent().resolveActivity(getPackageManager()) != null) {
                        // Android 10 exposes no StorageVolume.getDirectory(). Its app media
                        // directory is Android/media/<package> below the public mount.
                        File root = Build.VERSION.SDK_INT >= 30 ? volume.getDirectory() :
                                dir.getParentFile().getParentFile().getParentFile();
                        if (root != null) entries.add(() -> button("Choose folder · " + medium,() -> {
                            pickerVolume = root.getPath();
                            restoreTree = null;
                            Intent picker = volume.createOpenDocumentTreeIntent();
                            String id = volume.isPrimary() ? "primary" : volume.getUuid();
                            if (id != null) {
                                String relative = root.toPath().relativize(dir.toPath()).toString();
                                picker.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,
                                        android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents",id + ":" + relative));
                            }
                            pick(picker);
                        }));
                    }
                }
            }
            runOnUiThread(() -> {
                if (isDestroyed() || token != generation) return;
                content.removeView(checking);
                for (Runnable entry : entries) entry.run();
                text("Shared folders are visible in file managers. Android may remove the app’s Android/media folder on uninstall. Keep a separate backup. A custom folder must support direct game-file access.");
                button("Back to library",this::openLibrary);
            });
        },"Storage destinations").start();
    }
    private void pick(Intent intent) {
        try { startActivityForResult(intent.addFlags(RW | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),PICK); }
        catch (ActivityNotFoundException e) { failure(e); }
    }
    private void offerRestore(JSONObject record) {
        String tree = record.optString("tree");
        if (tree.isEmpty() || StoragePaths.hasTreeAccess(this,record)) return;
        button("Grant access to the selected folder again",() -> {
            restoreTree = tree;
            android.net.Uri uri = android.net.Uri.parse(tree);
            android.net.Uri document = android.provider.DocumentsContract.buildDocumentUri(
                    uri.getAuthority(),android.provider.DocumentsContract.getTreeDocumentId(uri));
            pick(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                    .putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,document));
        });
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request != PICK || result != RESULT_OK || data == null || data.getData() == null) return;
        android.net.Uri uri = data.getData();
        if ((data.getFlags() & RW) != RW) { failure(new IOException("The selected folder requires read and write access.")); return; }
        if (restoreTree != null) {
            try {
                if (!restoreTree.equals(uri.toString())) throw new IOException("Choose the original library folder.");
                getContentResolver().takePersistableUriPermission(uri,RW);
                showLocations();
            } catch (Exception e) { failure(e); }
            return;
        }
        if (pickerVolume == null) { showLocations(); return; }
        File root = new File(pickerVolume);
        prepare(() -> new LibraryMove(this).plan(LibraryDestination.selected(this,uri,root),true,uri.toString()));
    }
    private interface Job {void run() throws Exception;}
    private void estimate(File destination,boolean shared,String tree) {
        prepare(() -> new LibraryMove(this).plan(destination,shared,tree));
    }
    private interface Estimate { JSONObject plan() throws Exception; }
    private void prepare(Estimate estimate) {
        page("Preparing move");progress=text("Calculating required space…");
        worker=new Thread(()->{
            try {JSONObject plan=estimate.plan();runOnUiThread(()->confirm(plan));}
            catch(Exception e){runOnUiThread(()->destinationFailure(e));}
            finally{worker=null;}
        },"Storage estimate");worker.start();
    }
    private void confirm(JSONObject plan) {
        page("Move existing library?");
        text("Estimated required space: "+android.text.format.Formatter.formatFileSize(this,plan.optLong("requiredBytes"))+" (includes filesystem allocation and 32 MiB reserve).\nDestination: "+plan.optString("volume")+"\n\nActive games and imports will close. Do not remove either storage device. Every copied file is verified before switching locations; only then are old copies deleted.");
        button("Move library",()->work(()->{
            String tree = plan.optString("tree");
            if (!tree.isEmpty()) getContentResolver().takePersistableUriPermission(android.net.Uri.parse(tree),RW);
            new LibraryMove(this).beginQuiescent(plan,this::stopOtherProcesses,this::status);
        }));
        button("Cancel",this::showLocations);
    }
    private void stopOtherProcesses() throws IOException {
        ActivityManager manager=getSystemService(ActivityManager.class);
        for(int attempt=0;attempt<30;attempt++) {
            boolean found=false;
            java.util.List<ActivityManager.RunningAppProcessInfo> list=manager.getRunningAppProcesses();
            if(list!=null)for(ActivityManager.RunningAppProcessInfo p:list)if(p.uid==android.os.Process.myUid()&&p.pid!=android.os.Process.myPid()) {
                found=true;android.os.Process.killProcess(p.pid);
            }
            if(!found)return;SystemClock.sleep(100);
        }
        throw new IOException("Could not stop an active game. Close it and retry the move.");
    }
    private void work(Job job) {
        page("Moving library");progress=text("Preparing…");button("Cancel / stop after current operation",()->{if(worker!=null)worker.interrupt();});
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        worker=new Thread(()->{
            try{job.run();runOnUiThread(()->{page("Library ready");text("The selected library and virtual phones are ready. Settings and favorites are preserved.");button("Open library",this::openLibrary);});}
            catch(Exception e){runOnUiThread(()->failure(e));}
            finally{worker=null;runOnUiThread(()->getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));}
        },"Library move");worker.start();
    }
    private void status(String s){runOnUiThread(()->{if(progress!=null)progress.setText(s);});}
    private void destinationFailure(Exception e) {
        page("Folder unavailable");
        text(e.getMessage() == null ? e.toString() : e.getMessage());
        button("Choose another location",this::showLocations);
    }
    private void failure(Exception e){page("Move paused");text(e.getMessage()==null?e.toString():e.getMessage());text("Original data is retained until its copy is verified. You can retry or recover the original location.");button("Recovery / storage locations",this::showLocations);}
    private void openLibrary(){if(StoragePaths.moving(this)||!StoragePaths.available(this)){showLocations();return;}startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));finishAndRemoveTask();}
    @Override public void onBackPressed(){if(worker!=null){worker.interrupt();return;}if(StoragePaths.moving(this)||!StoragePaths.available(this))finishAndRemoveTask();else openLibrary();}
    @Override protected void onDestroy(){if(worker!=null)worker.interrupt();super.onDestroy();}
}
