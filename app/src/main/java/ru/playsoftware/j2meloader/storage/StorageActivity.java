/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.storage;

import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.ui.AppPalette;
import ru.playsoftware.j2meloader.ui.ConsoleSurface;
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
    private String pickerVolume, restoreTree, ejectedVolume;
    private boolean waiting, opening, started, quiescing, quiesced;
    private int retries;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable retryMount = () -> { if (started && waiting && locations) showLocations(); };
    private static final int PICK = 160, RW = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private final BroadcastReceiver media = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_MEDIA_MOUNTED.equals(intent.getAction())) {
                if (intent.getData() != null && java.util.Objects.equals(ejectedVolume,intent.getData().getPath())) ejectedVolume = null;
                retries = 6;
            }
            if (locations && !opening) showLocations();
        }
    };
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            pickerVolume = state.getString("pickerVolume");
            restoreTree = state.getString("restoreTree");
        }
        waiting = getIntent().getBooleanExtra(CardMonitor.WAIT,false);
        ejectedVolume = getIntent().getStringExtra(CardMonitor.EJECTED);
        locations = true;
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent.getBooleanExtra(CardMonitor.WAIT,false) && !opening && worker == null) {
            waiting = true;
            ejectedVolume = intent.getStringExtra(CardMonitor.EJECTED);
            if (started) showLocations();
        }
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("pickerVolume",pickerVolume);
        state.putString("restoreTree",restoreTree);
    }
    @Override protected void onStart() {
        super.onStart();
        started = true;
        registerReceiver(media,CardMonitor.events());
        retries = 6;
        if (locations) showLocations();
    }
    @Override protected void onStop() { started = false; ejectedVolume = null; handler.removeCallbacks(retryMount); unregisterReceiver(media); super.onStop(); }
    public static boolean guard(Activity activity) {
        if(StoragePaths.available(activity)&&!StoragePaths.moving(activity))return false;
        activity.startActivity(new Intent(activity,StorageActivity.class).putExtra(CardMonitor.WAIT,true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        activity.finish();return true;
    }
    private void page(String title) {
        generation++; locations=false;
        ScrollView scroll=new ScrollView(this);content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(16*getResources().getDisplayMetrics().density);content.setPadding(pad,pad,pad,pad);scroll.addView(content);screenContent.removeAllViews();screenContent.addView(scroll);screenTitle(title);
    }
    private TextView text(String label) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextColor(AppPalette.color(this, R.color.text_primary));
        view.setPadding(0, dp(7), 0, dp(7));
        content.addView(view);
        return view;
    }
    private void button(String label, Runnable action) {
        Button button = new Button(this);
        ConsoleSurface.apply(button, ConsoleSurface.Kind.KEY);
        button.setTextColor(AppPalette.color(this, R.color.text_primary));
        button.setAllCaps(false);
        button.setMinHeight(dp(48));
        button.setPadding(dp(12), dp(10), dp(12), dp(10));
        button.setText(label);
        button.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(5);
        content.addView(button, params);
    }
    private void showLocations() {
        page(getString(R.string.storage_location));
        locations=true;
        if(StoragePaths.moving(this)) {
            offerRestore(StoragePaths.read(StoragePaths.journal(this)));
            offerRestore(StoragePaths.read(StoragePaths.pointer(this)));
            text(getString(R.string.storage_recover));
            button(getString(R.string.storage_resume),()->work(()->{stopOtherProcesses();new LibraryMove(this).run(StoragePaths.read(StoragePaths.journal(this)),this::status);}));
            button(getString(R.string.storage_keep),()->work(()->{new LibraryMove(this).cancelUncommitted();}));
            return;
        }
        if (waiting && !quiesced) {
            text(getString(R.string.storage_waiting));
            if (!quiescing) {
                quiescing = true;
                new Thread(() -> {
                    try {
                        stopOtherProcesses();
                        runOnUiThread(() -> {
                            quiescing = false;
                            quiesced = true;
                            if (started && !isDestroyed()) showLocations();
                        });
                    } catch (IOException e) {
                        runOnUiThread(() -> { quiescing = false; failure(e); });
                    }
                },"Close disconnected library").start();
            }
            return;
        }
        JSONObject currentSelection = StoragePaths.read(StoragePaths.pointer(this));
        boolean present = StoragePaths.available(this,currentSelection);
        if (ejectedVolume != null && retries <= 3 && present &&
                Environment.MEDIA_MOUNTED.equals(Environment.getExternalStorageState(new File(ejectedVolume))))
            ejectedVolume = null;
        if (waiting && ejectedVolume == null && present) {
            switchTo(current -> current);
            return;
        }
        if (!present || (waiting && ejectedVolume != null)) {
            waiting = true;
            JSONObject other = CardLibraries.replacement(this,currentSelection);
            if (other != null) { switchTo(current -> {
                JSONObject found = CardLibraries.replacement(this,current);
                if (found == null) throw new IOException(getString(R.string.storage_missing));
                return found;
            }); return; }
            offerRestore(currentSelection);
            text(getString(R.string.storage_insert));
            if (!StoragePaths.hasTreeAccess(this,currentSelection)) text(getString(R.string.storage_restore));
            addHome(currentSelection);
            addCardChoices(currentSelection);
            button(getString(R.string.system_retry),() -> { ejectedVolume = null; showLocations(); });
            handler.removeCallbacks(retryMount);
            if (retries-- > 0) handler.postDelayed(retryMount,600);
            return;
        }
        text(getString(R.string.storage_paths, StoragePaths.library(this), StoragePaths.phones(this)));
        text(getString(R.string.storage_help));
        addHome(currentSelection);
        int token = generation;
        TextView checking = text(getString(R.string.storage_checking));
        new Thread(() -> {
            java.util.ArrayList<Runnable> entries = new java.util.ArrayList<>();
            StorageManager sm = getSystemService(StorageManager.class);
            String current = StoragePaths.read(StoragePaths.pointer(this)).optString("volume",StoragePaths.primary(this).getPath());
            for (boolean shared : new boolean[]{false,true}) {
                Context probe = createConfigurationContext(getResources().getConfiguration());
                File[] dirs = shared ? probe.getExternalMediaDirs() : probe.getExternalFilesDirs(null);
                for (File dir : dirs) {
                    if (!LibraryDestination.usable(dir)) continue;
                    StorageVolume volume = sm.getStorageVolume(dir);
                    if (volume == null) continue;
                    String medium = volume.isRemovable() ? getString(R.string.storage_card)
                            : volume.isPrimary() ? getString(R.string.storage_internal) : volume.getDescription(this);
                    String label = medium + " · " + getString(shared ? R.string.storage_shared : R.string.storage_app)
                            + "\n" + getString(R.string.storage_free,
                                    android.text.format.Formatter.formatFileSize(this, dir.getUsableSpace()));
                    entries.add(() -> {
                        if (current.equals(dir.getPath())) text(label + " · " + getString(R.string.storage_current));
                        else button(label,() -> estimate(dir,shared,""));
                    });
                    if (shared && volume.isRemovable() && volume.getUuid() != null)
                        entries.add(() -> cardButton(dir,volume,currentSelection));
                    if (shared && volume.createOpenDocumentTreeIntent().resolveActivity(getPackageManager()) != null) {
                        // Android 10 exposes no StorageVolume.getDirectory(). Its app media
                        // directory is Android/media/<package> below the public mount.
                        File root = Build.VERSION.SDK_INT >= 30 ? volume.getDirectory() :
                                dir.getParentFile().getParentFile().getParentFile();
                        if (root != null) entries.add(() -> button(getString(R.string.eka_transfer_folder) + " · " + medium,() -> {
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
                text(getString(R.string.storage_shared_help));
                button(getString(R.string.storage_back),this::openLibrary);
            });
        },"Storage destinations").start();
    }
    private void addHome(JSONObject record) {
        JSONObject home = record.optJSONObject("home");
        if (home != null && StoragePaths.available(this,home))
            button(getString(R.string.storage_original),() -> switchTo(current -> current.getJSONObject("home")));
    }
    private void addCardChoices(JSONObject record) {
        int token = generation;
        new Thread(() -> {
            StorageManager manager = getSystemService(StorageManager.class);
            boolean anotherMounted = false;
            for (StorageVolume volume : manager.getStorageVolumes()) {
                if (volume.isRemovable() && Environment.MEDIA_MOUNTED.equals(volume.getState()) &&
                        volume.getUuid() != null && !volume.getUuid().equals(record.optString("cardId"))) anotherMounted = true;
            }
            if (!anotherMounted) return;
            // Android holds a ContextImpl lock while vold prepares media directories.
            // Keep that lock independent of the activity's internal journal reads.
            Context probe = createConfigurationContext(getResources().getConfiguration());
            for (File dir : probe.getExternalMediaDirs()) {
                if (dir == null) continue;
                StorageVolume volume = manager.getStorageVolume(dir);
                if (volume == null || !volume.isRemovable() || volume.getUuid() == null || !LibraryDestination.usable(dir)) continue;
                runOnUiThread(() -> { if (token == generation && !isDestroyed()) cardButton(dir,volume,record); });
            }
        },"Check library cards").start();
    }
    private void cardButton(File dir,StorageVolume volume,JSONObject record) {
        String id = volume.getUuid();
        if (id.equals(record.optString("cardId")) || id.equals(activeVolumeId(record))) return;
        JSONObject known = CardLibraries.registered(record,id);
        if (known != null && !StoragePaths.available(this,known)) { offerRestore(known); return; }
        button((known == null ? getString(R.string.storage_separate) : getString(R.string.storage_open_card)) + " · " + volume.getDescription(this),() -> {
            if (known != null) { switchTo(current -> current.getJSONObject("cards").getJSONObject(id)); return; }
            page(getString(R.string.storage_ask_card));
            text(getString(R.string.storage_card_help));
            button(getString(R.string.storage_use),() -> switchTo(current -> CardLibraries.openOrCreate(this,dir,id)));
            button(getString(R.string.game_cancel),this::showLocations);
        });
    }
    private String activeVolumeId(JSONObject record) {
        return record.has("root") ? CardLibraries.id(this,new File(record.optString("root"))) : null;
    }
    private void switchTo(LibraryMove.Selection target) {
        if (opening) return;
        opening = true;
        handler.removeCallbacks(retryMount);
        page(getString(R.string.storage_opening));
        text(getString(R.string.storage_loading));
        worker = new Thread(() -> {
            try {
                new LibraryMove(this).switchLibrary(this::stopOtherProcesses,target);
                runOnUiThread(() -> { opening = false; waiting = false; openLibrary(); });
            } catch (Exception e) {
                runOnUiThread(() -> { opening = false; destinationFailure(e); });
            } finally { worker = null; }
        },"Open card library");
        worker.start();
    }
    private void pick(Intent intent) {
        try { startActivityForResult(intent.addFlags(RW | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION),PICK); }
        catch (ActivityNotFoundException e) { failure(e); }
    }
    private void offerRestore(JSONObject record) {
        String tree = record.optString("tree");
        if (tree.isEmpty() || StoragePaths.hasTreeAccess(this,record)) return;
        button(getString(R.string.storage_restore),() -> {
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
        if ((data.getFlags() & RW) != RW) { failure(new IOException(getString(R.string.storage_rw))); return; }
        if (restoreTree != null) {
            try {
                if (!restoreTree.equals(uri.toString())) throw new IOException(getString(R.string.storage_choose_original));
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
        page(getString(R.string.storage_prepare));progress=text(getString(R.string.storage_calculate));
        worker=new Thread(()->{
            try {JSONObject plan=estimate.plan();runOnUiThread(()->confirm(plan));}
            catch(Exception e){runOnUiThread(()->destinationFailure(e));}
            finally{worker=null;}
        },"Storage estimate");worker.start();
    }
    private void confirm(JSONObject plan) {
        page(getString(R.string.storage_ask));
        text(getString(R.string.storage_estimate,
                android.text.format.Formatter.formatFileSize(this, plan.optLong("requiredBytes")),
                plan.optString("volume")));
        button(getString(R.string.storage_move),()->work(()->{
            String tree = plan.optString("tree");
            if (!tree.isEmpty()) getContentResolver().takePersistableUriPermission(android.net.Uri.parse(tree),RW);
            new LibraryMove(this).beginQuiescent(plan,this::stopOtherProcesses,this::status);
        }));
        button(getString(R.string.game_cancel),this::showLocations);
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
        throw new IOException(getString(R.string.storage_stop_game));
    }
    private void work(Job job) {
        page(getString(R.string.storage_moving));progress=text(getString(R.string.storage_prepare));button(getString(R.string.storage_stop),()->{if(worker!=null)worker.interrupt();});
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        worker=new Thread(()->{
            try{job.run();runOnUiThread(()->{page(getString(R.string.storage_ready));text(getString(R.string.storage_done));button(getString(R.string.storage_open),this::openLibrary);});}
            catch(Exception e){runOnUiThread(()->failure(e));}
            finally{worker=null;runOnUiThread(()->getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON));}
        },"Library move");worker.start();
    }
    private void status(String s){runOnUiThread(()->{if(progress!=null)progress.setText(s);});}
    private void destinationFailure(Exception e) {
        page(getString(R.string.storage_unavailable));
        text(e.getMessage() == null ? e.toString() : e.getMessage());
        button(getString(R.string.storage_another),this::showLocations);
    }
    private void failure(Exception e){page(getString(R.string.storage_paused));text(e.getMessage()==null?e.toString():e.getMessage());text(getString(R.string.storage_paused_help));button(getString(R.string.storage_recovery),this::showLocations);}
    private void openLibrary(){if(StoragePaths.moving(this)||!StoragePaths.available(this)){showLocations();return;}startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));finishAndRemoveTask();}
    @Override public void onBackPressed(){if(worker!=null){worker.interrupt();return;}if(StoragePaths.moving(this)||!StoragePaths.available(this))finishAndRemoveTask();else openLibrary();}
    @Override protected void onDestroy(){if(worker!=null)worker.interrupt();super.onDestroy();}
}
