package io.github.eriark.abyssme.symbian;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.hardware.input.InputManager;
import android.os.Bundle;
import android.net.Uri;
import android.graphics.Color;
import android.text.InputFilter;
import android.view.*;
import android.widget.*;
import com.github.eka2l1.emu.Emulator;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.BuildConfig;

/** Opt-in environment/session prototype. It does not expose arbitrary host paths. */
public final class SymbianActivity extends Activity implements Emulator.Host, InputManager.InputDeviceListener,
        ru.playsoftware.j2meloader.util.AppLanguage.NativeScreen {
    @Override protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(ru.playsoftware.j2meloader.util.AppearanceContext.wrap(base));
    }

    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    // Accessed only on worker: a destroyed activity must not stop its successor's session.
    private static SymbianActivity sessionOwner;
    private final Map<Integer, Integer> held = new HashMap<>();
    private LinearLayout page;
    private TextView status;
    private ProgressBar progressBar;
    private TextureView surface;
    private volatile boolean running;
    private volatile long sessionGeneration;
    private boolean attached, busy, returnRequested, menuOpen;
    private boolean resumed;
    private String pageLanguage;
    private volatile boolean closing;
    private InputManager inputManager;
    private int pendingUid;
    private AlertDialog inputDialog;
    private GameMenuDialog systemChoice;
    private String[] devices = new String[0];
    static final String OPEN_NGAGE_LAUNCHER = "symbian.openNgageLauncher";
    private String[] apps = new String[0];
    private SystemFileCatalog catalog;
    private File runtimeRoot;
    private List<SystemFileCatalog.Entry> systems = Collections.emptyList();
    private PendingGameImport pendingImport;
    private GameInstallFlow installFlow;
    private PlatformStore platforms;
    private ComponentStore components;
    private ArchiveBatch archives;
    private ArchiveQueue archiveQueue;
    private boolean archivePage;
    private ArchiveBatchView archiveView;
    private volatile boolean pauseArchive;
    private Runnable afterTask;
    private boolean hasPendingImport;
    private boolean installingInGuest;
    private SystemFileCatalog.Entry removingInGuest;
    private boolean directLaunch;
    private SymbianLibraryIndex libraryIndex;
    private SymbianSessionUi sessionUi;
    private boolean platformSaved;
    private String platformError;
    private String backupSystem;
    private File restoreArchive;
    private Eka2l1Transfer ekaTransfer;
    private PhoneTransferQueue ekaQueue;
    private volatile boolean cancelEka;
    private boolean ekaWorking;
    private static final int SAVE_PHONE = 10, RESTORE_PHONE = 11, EKA_FOLDER = 12, EKA_ZIP = 13;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (ru.playsoftware.j2meloader.storage.StorageActivity.guard(this)) return;
        ru.playsoftware.j2meloader.ui.AppPalette.apply(this);
        if (!BuildConfig.HANDHELD_MODE) setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
        catalog = new SystemFileCatalog(this);
        if (saved != null) backupSystem = saved.getString("backupSystem");
        libraryIndex = new SymbianLibraryIndex(this);
        pendingImport = new PendingGameImport(new File(io.github.eriark.abyssme.storage.StoragePaths.phones(SymbianActivity.this), "symbian-game-import"));
        platforms = new PlatformStore(new File(io.github.eriark.abyssme.storage.StoragePaths.phones(SymbianActivity.this), "symbian-platforms"));
        components = new ComponentStore(new File(io.github.eriark.abyssme.storage.StoragePaths.phones(SymbianActivity.this), "symbian-components"));
        installFlow = new GameInstallFlow(pendingImport, catalog, new GameInstallFlow.Backend() {
            private SystemFileCatalog.Entry installingPhone;
            @Override public void open(SystemFileCatalog.Entry entry) throws Exception { openSystem(entry); installingPhone=entry; }
            @Override public boolean hasPlatform() { return Arrays.asList(Emulator.getCatalogApps()).contains(Integer.toString(GameInstallFlow.PLATFORM_UID)); }
            @Override public SisMetadata.Version installedVersion(long uid) {
                int[] version=Emulator.installedPackageVersion(uid);
                return version==null ? null : new SisMetadata.Version(version[0],version[1],version[2]);
            }
            @Override public void status(String message) throws Exception {
                checkImportOpen(); runOnUiThread(() -> { if(!closing) status.setText(message); });
            }
            @Override public void status(SystemProgress step,Object... arguments) throws Exception {
                status(SystemTransferText.progress(SymbianActivity.this,step,arguments));
            }
            @Override public void install(File file, GameImport.Kind kind) throws Exception {
                checkImportOpen();
                int code = kind == GameImport.Kind.CARD ? Emulator.installNGageGame(file.getAbsolutePath())
                        : Emulator.installApp(file.getAbsolutePath());
                if (code != 0) throw new IOException(getString(R.string.native_install_failed, code));
                Emulator.prepare(runtimeRoot.getAbsolutePath());
                // A batch may switch phones before refresh(), so publish each completed installation.
                libraryIndex.publish(installingPhone,Emulator.getLibraryApps(),true);
            }
            @Override public void stage(File file, String hash) throws Exception {
                checkImportOpen();
                String drive = Emulator.driveE();
                if (drive == null) throw new IOException(getString(R.string.native_no_card));
                String name = hash + ".n-gage";
                File destination = new File(drive, "n-gage/" + name);
                if (!destination.exists()) SymbianFiles.stageCardPackage(runtimeRoot, new File(drive), file, name);
                else if (!SystemFileCatalog.hash(destination).equals(hash)) throw new IOException(getString(R.string.native_staged_changed));
            }
        }, platforms, components);
        archives=new ArchiveBatch(new File(io.github.eriark.abyssme.storage.StoragePaths.phones(SymbianActivity.this),"symbian-archive-import"));
        archiveQueue=new ArchiveQueue(archives,pendingImport,installFlow,components,platforms);
        runtimeRoot = SymbianFiles.root(this);
        directLaunch = getIntent().hasExtra(SymbianLibraryIndex.UID_EXTRA);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        inputManager = (InputManager) getSystemService(INPUT_SERVICE);
        inputManager.registerInputDeviceListener(this, null);
        library();
        task(getString(R.string.native_preparing), () -> {
            if(getIntent().getBooleanExtra(SymbianLibraryIndex.REMOVE_EXTRA,false)
                    && sessionOwner!=null && sessionOwner.running)
                throw new IOException(getString(R.string.native_close_running_removal));
            Emulator.stopSession();
            sessionOwner = this;
            Emulator.host = this;
            catalog.recoverInterruptedImports();
            File[] interruptedTransfers=getCacheDir().listFiles(f -> f.getName().startsWith("phone-backup-") || f.getName().startsWith("phone-restore-"));
            if(interruptedTransfers!=null) for(File file:interruptedTransfers) removeTransfer(file);
            File[] interruptedEka=getCacheDir().listFiles(f -> f.getName().startsWith("eka-transfer-"));
            if(interruptedEka!=null) for(File file:interruptedEka) Eka2l1Transfer.remove(file);
            pendingImport.recover();
            archives.recover();
            CompressedGameArchive.recover(new File(SymbianFiles.root(this),"imports"));
            runtimeRoot = catalog.activeRoot(runtimeRoot);
            if(getIntent().getBooleanExtra("symbian.ekaTransfer",false)) {
                getIntent().removeExtra("symbian.ekaTransfer"); refreshStopped(null); afterTask=this::chooseEkaSource; return;
            }
            if(getIntent().getBooleanExtra("symbian.backups",false)) {
                getIntent().removeExtra("symbian.backups"); refreshStopped(null); afterTask=this::phoneBackups; return;
            }
            String selectedSystem = getIntent().getStringExtra(SymbianLibraryIndex.SYSTEM_EXTRA);
            if (selectedSystem != null) {
                SystemFileCatalog.Entry entry = catalog.read(selectedSystem);
                long recovered=openSystem(entry,getIntent().getBooleanExtra(SymbianLibraryIndex.REMOVE_EXTRA,false));
                if(getIntent().getBooleanExtra(SymbianLibraryIndex.REMOVE_EXTRA,false)) {
                    long uid=getIntent().getLongExtra(SymbianLibraryIndex.UID_EXTRA,0);
                    // Remove the launch request before showing any dialog or handling an error.
                    getIntent().removeExtra(SymbianLibraryIndex.REMOVE_EXTRA);
                    getIntent().removeExtra(SymbianLibraryIndex.UID_EXTRA);
                    directLaunch=false;
                    if(uid!=0 && uid==recovered) showRemovalComplete(entry);
                    else reviewRemoval(entry,uid);
                    return;
                }
                if (getIntent().getBooleanExtra(OPEN_NGAGE_LAUNCHER, false)) {
                    refresh(getString(R.string.native_starting_game));
                    String launcher = Integer.toString(GameInstallFlow.PLATFORM_UID);
                    boolean installed = false;
                    for (int i = 0; i + 1 < apps.length; i += 2) installed |= launcher.equals(apps[i]);
                    if (!installed) throw new IOException(getString(R.string.system_ngage2_needed_body));
                    directLaunch = true;
                    afterTask = () -> play(GameInstallFlow.PLATFORM_UID);
                    return;
                }
                if (getIntent().hasExtra(SymbianLibraryIndex.UID_EXTRA)) {
                    long uid = getIntent().getLongExtra(SymbianLibraryIndex.UID_EXTRA, 0);
                    boolean found = false;
                    String[] installed = Emulator.getLibraryApps();
                    for (int i = 0; i + 2 < installed.length; i += 3) found |= installed[i].equals(Long.toString(uid));
                    if (!found) throw new IOException(getString(R.string.native_game_not_installed));
                    directLaunch = true;
                    refresh(getString(R.string.native_starting_game));
                    afterTask = () -> play((int) uid);
                } else refresh();
                return;
            }
            String incoming = getIntent().getStringExtra("symbian.importFile");
            if (incoming != null) {
                String name = getIntent().getStringExtra("symbian.importName");
                getIntent().removeExtra("symbian.importFile");
                File staged=SymbianFiles.claimStaged(this,incoming);
                if(ImportKind.inspect(staged,name)==ImportKind.Kind.BACKUP) {
                    try { refreshStopped(null); previewRestore(staged); }
                    catch(Exception error) { removeTransfer(staged); throw error; }
                    return;
                }
                SymbianFiles.prepareAssets(this, runtimeRoot);
                Emulator.prepare(runtimeRoot.getAbsolutePath());
                refresh(getString(R.string.native_inspecting_selected));
                afterTask = () -> importInputs(4, Collections.emptyList(), incoming, name);
                return;
            }
            // Upgrade existing installations into the shared launcher without booting every ROM.
            try {
                for (SystemFileCatalog.Entry entry : catalog.boundSystems()) {
                    checkImportOpen();
                    try {
                        Emulator.stopSession();
                        File root = catalog.runtime(entry);
                        SymbianFiles.prepareAssets(this, root);
                        Emulator.prepare(root.getAbsolutePath());
                        libraryIndex.publish(entry, Emulator.getLibraryApps(), true);
                    } catch (IOException | RuntimeException error) {
                        android.util.Log.w("AbyssSymbian", "Library refresh failed: " + entry.id, error);
                    }
                }
            } finally {
                Emulator.stopSession();
                if (!closing) {
                    SymbianFiles.prepareAssets(this, runtimeRoot);
                    Emulator.prepare(runtimeRoot.getAbsolutePath());
                }
            }
            checkImportOpen();
            refresh();
        });
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private TextView label(String text, int size) {
        TextView view = new TextView(this); view.setText(text); view.setTextSize(size);
        view.setTextColor(ru.playsoftware.j2meloader.ui.AppPalette.color(this, ru.playsoftware.j2meloader.R.color.text_primary)); view.setPadding(dp(12), dp(8), dp(12), dp(8));
        return view;
    }
    private void action(LinearLayout parent, String title, Runnable run) {
        Button b = new Button(this); b.setText(title); b.setAllCaps(false); b.setTextColor(ru.playsoftware.j2meloader.ui.AppPalette.color(this, ru.playsoftware.j2meloader.R.color.text_primary));
        b.setTextSize(15); b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setPadding(dp(14),dp(8),dp(14),dp(8));
        ru.playsoftware.j2meloader.ui.ConsoleSurface.apply(b, ru.playsoftware.j2meloader.ui.ConsoleSurface.Kind.KEY);
        b.setMinHeight(dp(48)); b.setOnClickListener(v -> { if (!busy) run.run(); });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1,-2); params.topMargin=dp(4);
        parent.addView(b,params);
    }
    private void library() {
        pageLanguage = getResources().getConfiguration().getLocales().toLanguageTags();
        archiveView=null;
        archivePage=false;
        page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL);
        ru.playsoftware.j2meloader.ui.ConsoleSurface.apply(page, ru.playsoftware.j2meloader.ui.ConsoleSurface.Kind.CHASSIS);
        page.setPadding(dp(10), dp(8), dp(10), dp(8));
        page.addView(label(getString(R.string.system_files_title), 22));
        status = label("", 14); page.addView(status);
        progressBar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progressBar.setIndeterminate(true);
        progressBar.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(ru.playsoftware.j2meloader.ui.AppPalette.color(this, ru.playsoftware.j2meloader.R.color.accent)));
        progressBar.setVisibility(busy?View.VISIBLE:View.GONE);
        page.addView(progressBar,new LinearLayout.LayoutParams(-1,dp(4)));
        if (directLaunch) {
            action(page, getString(R.string.system_library), this::finish);
            setContentView(page); ru.playsoftware.j2meloader.ui.MenuLayout.apply(this, page); hideBars();
            return;
        }
        ScrollView scroll = new ScrollView(this);
        ru.playsoftware.j2meloader.ui.ConsoleSurface.apply(scroll, ru.playsoftware.j2meloader.ui.ConsoleSurface.Kind.SCREEN);
        LinearLayout list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list); page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        if (hasPendingImport) action(list, getString(R.string.system_pending_import), this::pendingActions);
        if (archives.exists()) action(list,getString(R.string.system_archive_queue),this::openArchive);
        if (ekaQueueFile().isFile()) action(list,getString(R.string.eka_transfer_title),this::chooseEkaSource);
        action(list, getString(R.string.system_add_files), () -> pick(1,true));
        for (SystemRequirements.Row row : SystemRequirements.rows(systems, platformSaved)) {
            action(list, SystemRequirementsUi.title(this,row) + "\n" + SystemRequirementsUi.status(this,row,platformSaved), () -> requirements(row));
        }
        if (platformError != null) list.addView(label(platformError,14));
        action(list, getString(R.string.system_what_files), () -> notice(getString(R.string.system_phone_files),getString(R.string.system_formats_help),getString(R.string.system_add_files),() -> pick(1,true),getString(R.string.system_close)));
        action(list, getString(R.string.system_installed_phones), this::systemFiles);
        action(list, getString(R.string.system_phone_backups), this::phoneBackups);
        action(list, getString(R.string.system_saved_components), this::savedComponents);
        action(list, getString(R.string.system_add_game), () -> { if (hasPendingImport) pendingActions(); else pick(2, true); });
        if (apps.length > 0) action(list, getString(R.string.system_phone_tools), () -> {
            GameMenuDialog menu = dialog(getString(R.string.system_phone_tools));
            for (int i = 0; i + 1 < apps.length; i += 2) {
                final int uid = (int) Long.parseLong(apps[i]);
                menu.action(apps[i + 1],0,() -> { menu.dismiss(); play(uid); });
            }
        });
        action(page, getString(R.string.system_library), this::finish);
        setContentView(page); ru.playsoftware.j2meloader.ui.MenuLayout.apply(this, page);
        hideBars();
    }
    private void savedComponents() {
        task(getString(R.string.native_reading_components),() -> {
            List<ComponentStore.Item> saved=components.list();
            afterTask=() -> {
                status.setText(saved.isEmpty() ? getString(R.string.native_no_components) : getResources().getQuantityString(R.plurals.native_components_count,saved.size(),saved.size()));
                GameMenuDialog menu=dialog(getString(R.string.system_saved_components));
                menu.message(saved.isEmpty() ? getString(R.string.native_components_empty)
                        : getString(R.string.native_components_help));
                menu.action(getString(R.string.system_add_installer),android.R.drawable.ic_input_add,() -> { menu.dismiss(); pick(6,false); });
                for(ComponentStore.Item item:saved) menu.action(item.metadata.name+"  "+item.metadata.version,android.R.drawable.ic_menu_delete,() -> {
                    menu.dismiss(); notice(getString(R.string.native_remove_component_title),getString(R.string.native_remove_component_body,item.metadata.name),
                            getString(R.string.system_remove),() -> task(getString(R.string.native_removing_component),() -> { components.remove(item.hash); refresh(getString(R.string.native_component_removed)); }),getString(R.string.system_cancel));
                });
                menu.action(getString(R.string.native_remove_components),android.R.drawable.ic_menu_delete,() -> {
                    menu.dismiss(); notice(getString(R.string.native_remove_components_title),getString(R.string.native_remove_components_body),
                            getString(R.string.system_remove),() -> task(getString(R.string.native_removing_components),() -> { components.clear(); refresh(getString(R.string.native_components_removed)); }),getString(R.string.system_cancel));
                });
                menu.action(getString(R.string.system_close),0,menu::dismiss);
            };
        });
    }
    private void requirements(SystemRequirements.Row row) {
        GameMenuDialog menu = dialog(SystemRequirementsUi.title(this,row));
        menu.message(SystemRequirementsUi.description(this,row,platformSaved));
        if (row.phoneReady && (!row.platform || platformSaved))
            menu.action(getString(R.string.system_back_library),android.R.drawable.ic_media_play,() -> { menu.dismiss(); finish(); });
        if (row.kind != null) {
            if (row.platform && row.phoneReady && !platformSaved)
                menu.action(getString(R.string.system_add_ngage2),android.R.drawable.ic_input_add,
                        () -> { menu.dismiss(); pick(3,false); });
            menu.action(row.phoneReady ? getString(R.string.system_add_another_phone) : getString(R.string.system_add_phone_files), android.R.drawable.ic_input_add,
                    () -> { menu.dismiss(); pick(1,true); });
            if (row.platform && (!row.phoneReady || platformSaved)) menu.action(getString(R.string.system_add_ngage2),android.R.drawable.ic_input_add,
                    () -> { menu.dismiss(); pick(3,false); });
            menu.action(getString(R.string.system_about_dumps),android.R.drawable.ic_menu_info_details,() -> {
                menu.dismiss(); notice(getString(R.string.system_phone_files),getString(R.string.system_formats_help),getString(R.string.system_back),() -> requirements(row),null);
            });
        }
        menu.action(getString(R.string.system_close),0,menu::dismiss);
    }
    private void hideBars() {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.systemBars());
            }
            return;
        }
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus); if (focus) hideBars();
        if (sessionUi != null) sessionUi.focused(focus);
    }
    private interface Work { void run() throws Exception; }
    private void task(String text, Work work) {
        if (busy || closing) return;
        busy = true; pauseArchive=false; afterTask = null; status.setText(text);
        if(archiveView!=null)archiveView.working(true);
        if(progressBar!=null) progressBar.setVisibility(View.VISIBLE);
        worker.execute(() -> {
            try { if (!closing) work.run(); }
            catch (Exception error) {
                afterTask = null;
                android.util.Log.e("AbyssSymbian", text, error);
                runOnUiThread(() -> { if (!closing) {
                    if (!running) { hasPendingImport = pendingImport.exists(); library(); }
                    String message=SystemFailureText.message(this,error);
                    status.setText(message);
                    if (error instanceof ScreenLaunchFailure) afterTask = () -> showScreenRecovery((ScreenLaunchFailure)error);
                    else if (error instanceof GameLaunchFailure) afterTask = () -> showLaunchFailure((GameLaunchFailure)error);
                    else if (!(error instanceof java.io.InterruptedIOException))
                        notice(getString(R.string.system_could_not_finish), message == null ? text : message, getString(R.string.system_close), null, null);
                } });
            } finally { runOnUiThread(() -> {
                busy = false;
                if(archiveView!=null)archiveView.working(false);
                if(progressBar!=null) progressBar.setVisibility(View.GONE);
                if (returnRequested) { returnRequested = false; returnToLibrary(); }
                else if (!closing && afterTask != null) { Runnable next = afterTask; afterTask = null; next.run(); }
            }); }
        });
    }
    private void refresh() throws IOException {
        refresh(null);
    }
    private void refresh(String message) throws IOException {
        refresh(message,true);
    }
    private void refreshStopped(String message) throws IOException { refresh(message,false); }
    private void refresh(String message,boolean prepared) throws IOException {
        systems = catalog.list();
        platformError = null;
        try (GameImport saved = platforms.open()) { platformSaved = saved != null; }
        catch (IOException error) { platformSaved = false; platformError = SystemFailureText.message(this,error); }
        devices = prepared ? Emulator.getDevices() : new String[0];
        apps = devices.length == 0 ? new String[0] : Emulator.getCatalogApps();
        for (SystemFileCatalog.Entry entry : systems) if (prepared && catalog.runtime(entry).equals(runtimeRoot)) {
            libraryIndex.publish(entry, Emulator.getLibraryApps(), true);
            PhoneScreenOptions.record(io.github.eriark.abyssme.storage.StoragePaths.phones(SymbianActivity.this), entry.id, Emulator.guestScreenOptions());
            break;
        }
        hasPendingImport = pendingImport.exists();
        runOnUiThread(() -> {
            if (closing) return;
            library();
            status.setText(message != null ? message : systems.isEmpty() ? getString(R.string.native_no_phones)
                    : getResources().getQuantityString(R.plurals.native_phones_count,systems.size(),systems.size()));
        });
    }
    private void systemFiles() {
        GameMenuDialog menu = dialog(getString(R.string.system_installed_phones));
        for (SystemFileCatalog.Entry entry : systems) menu.action(entry.label(),0,() -> {
            menu.dismiss(); task(getString(R.string.native_opening_phone), () -> { openSystem(entry); refresh(); });
        });
        menu.action(getString(R.string.system_add_files),android.R.drawable.ic_input_add,() -> { menu.dismiss(); pick(1,true); });
        menu.action(getString(R.string.system_close),0,menu::dismiss);
    }
    private void phoneBackups() {
        GameMenuDialog menu = dialog(getString(R.string.system_phone_backups));
        menu.message(getString(R.string.native_backups_help));
        if (!systems.isEmpty()) menu.action(getString(R.string.native_backup_phone),android.R.drawable.ic_menu_save,() -> {
            menu.dismiss(); GameMenuDialog choose=dialog(getString(R.string.native_backup_choose));
            for(SystemFileCatalog.Entry entry:systems) choose.action(entry.label(),0,() -> {
                choose.dismiss(); requestPhoneBackup(entry);
            });
            choose.action(getString(R.string.system_cancel),0,choose::dismiss);
        });
        menu.action(getString(R.string.native_restore_backup),android.R.drawable.ic_menu_revert,() -> { menu.dismiss(); pick(RESTORE_PHONE,false); });
        menu.action(getString(R.string.eka_transfer_title),android.R.drawable.ic_menu_upload,() -> { menu.dismiss(); chooseEkaSource(); });
        menu.action(getString(R.string.system_close),0,menu::dismiss);
    }
    private void requestPhoneBackup(SystemFileCatalog.Entry entry) {
        notice(getString(R.string.native_backup_phone),getString(R.string.native_backup_preview,entry.label()),getString(R.string.native_save_location),() -> {
            backupSystem=entry.id;
            Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip")
                    .putExtra(Intent.EXTRA_TITLE,"AbyssME-phone-"+entry.firmware+"-"
                            +new java.text.SimpleDateFormat("yyyy-MM-dd-HHmm",Locale.ROOT).format(new Date())+".zip");
            startActivityForResult(intent,SAVE_PHONE);
        },getString(R.string.system_cancel));
    }
    private PreparedSystemArchive.Progress transferProgress() {
        final long[] last={0};
        return new PreparedSystemArchive.Progress() {
            public void update(SystemProgress step,Object... arguments) throws IOException {
                update(SystemTransferText.progress(SymbianActivity.this,step,arguments));
            }
            public void update(String text) throws IOException {
                if(closing) throw new java.io.InterruptedIOException(getString(R.string.native_transfer_cancelled));
                long now=android.os.SystemClock.uptimeMillis();
                if(now-last[0]>=150) { last[0]=now; runOnUiThread(() -> { if(!closing) status.setText(text); }); }
            }
        };
    }
    private void exportPhone(Uri destination) {
        String selected=backupSystem; backupSystem=null;
        task(getString(R.string.native_backing_up),() -> {
            if(running || selected==null) throw new IOException(getString(R.string.native_close_select_phone));
            File archive=File.createTempFile("phone-backup-",".zip",getCacheDir());
            boolean saved=false;
            try {
                Emulator.stopSession();
                SystemFileCatalog.Entry entry=catalog.read(selected);
                PreparedSystemArchive.Progress progress=transferProgress();
                PhoneLibraryTitles.migrate(io.github.eriark.abyssme.storage.StoragePaths.phones(SymbianActivity.this),entry.id,getSharedPreferences("symbian-library-presentation",MODE_PRIVATE));
                new PhoneBackup(io.github.eriark.abyssme.storage.StoragePaths.phones(SymbianActivity.this)).exportPhone(entry,archive,Emulator.portablePhoneSettings(catalog.runtime(entry).getAbsolutePath()),progress,
                        config -> new String(ru.playsoftware.j2meloader.config.SharedProfiles.portableConfig(config),java.nio.charset.StandardCharsets.UTF_8));
                progress.update(getString(R.string.native_saving_backup));
                try(java.io.InputStream input=new java.io.FileInputStream(archive);
                    java.io.OutputStream output=getContentResolver().openOutputStream(destination,"wt")) {
                    if(output==null) throw new IOException(getString(R.string.native_cannot_write));
                    byte[] bytes=new byte[65536]; long copied=0;
                    for(int n;(n=input.read(bytes))!=-1;) { progress.update(getString(R.string.native_saving_megabytes,copied/(1024*1024))); output.write(bytes,0,n); copied+=n; }
                    output.flush();
                }
                saved=true;
                afterTask=() -> notice(getString(R.string.native_backup_saved),getString(R.string.native_backup_saved_body),getString(R.string.system_close),null,null);
            } finally {
                Files.deleteIfExists(archive.toPath());
                // A provider can return an existing document; never delete it on failure.
                if(!closing) refreshStopped(saved?getString(R.string.native_backup_saved):null);
            }
        });
    }
    private void inspectRestore(Uri source) {
        task(getString(R.string.native_reading_backup),() -> {
            File archive=SymbianFiles.stage(this,source,PhoneBackup.MAX_INPUT,transferProgress());
            try { previewRestore(archive); }
            catch(Exception error) { Files.deleteIfExists(archive.toPath()); throw error; }
        });
    }
    private File ekaRoot() { return new File(io.github.eriark.abyssme.storage.StoragePaths.phones(SymbianActivity.this),"symbian-eka-transfer"); }
    private File ekaQueueFile() { return new File(ekaRoot(),"queue.bin"); }
    private File ekaSnapshot() { return new File(ekaRoot(),"snapshot.json"); }
    private PreparedSystemArchive.Progress ekaProgress() {
        PreparedSystemArchive.Progress delegate=transferProgress();
        return SystemTransferText.localize(this,text -> {
            if(cancelEka) throw new java.io.InterruptedIOException(getString(R.string.native_transfer_cancelled));
            delegate.update(text);
        });
    }
    private void ekaTask(String title,Work work) {
        if(busy || closing) return;
        cancelEka=false; ekaWorking=true;
        Button cancel=new Button(this); cancel.setText(R.string.system_cancel);
        cancel.setOnClickListener(v -> { cancelEka=true; cancel.setEnabled(false); status.setText(R.string.native_pausing_queue); });
        page.addView(cancel,new LinearLayout.LayoutParams(-1,dp(48)));
        task(title,() -> {
            try { work.run(); }
            finally { runOnUiThread(() -> {
                ekaWorking=false;
                if(cancel.getParent() instanceof ViewGroup) ((ViewGroup)cancel.getParent()).removeView(cancel);
            }); }
        });
    }
    private void chooseEkaSource() {
        if(busy || closing) return;
        GameMenuDialog menu=dialog(getString(R.string.eka_transfer_title));
        if(ekaQueueFile().isFile()) {
            menu.message(getString(R.string.eka_batch_saved));
            menu.action(getString(R.string.native_queue_continue),0,() -> {
                menu.dismiss(); task(getString(R.string.eka_transfer_reading),() -> {
                    ekaQueue=PhoneTransferQueue.load(ekaQueueFile()); afterTask=this::showEkaQueue;
                });
            });
            menu.action(getString(R.string.eka_batch_discard),0,() -> { menu.dismiss(); confirmDiscardEka(); });
        } else {
            menu.message(getString(R.string.eka_transfer_help));
            menu.action(getString(R.string.eka_transfer_folder),android.R.drawable.ic_menu_upload,() -> {
                menu.dismiss(); startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),EKA_FOLDER);
            });
            menu.action(getString(R.string.eka_transfer_zip),android.R.drawable.ic_menu_upload,() -> { menu.dismiss(); pick(EKA_ZIP,false); });
        }
        menu.action(getString(R.string.system_close),0,menu::dismiss);
    }
    private void inspectEka(Uri source,boolean folder) {
        ekaTask(getString(R.string.eka_transfer_reading),() -> {
            if(running) throw new IOException(getString(R.string.native_close_before_restore));
            if(ekaQueueFile().exists()) { afterTask=this::chooseEkaSource; return; }
            Emulator.stopSession();
            Eka2l1Transfer.remove(ekaRoot()); Files.createDirectories(ekaRoot().toPath());
            Eka2l1Transfer transfer=new Eka2l1Transfer(ekaRoot(),ekaProgress());
            try {
                if(folder) transfer.readFolder(this,source);
                else {
                    File archive=SymbianFiles.stage(this,source,PhoneBackup.MAX_INPUT,ekaProgress());
                    try { transfer.readZip(archive); } finally { removeTransfer(archive); }
                }
                PhoneTransferQueue queue=new PhoneTransferQueue(ekaQueueFile());
                for(Eka2l1Transfer.Phone phone:transfer.phones) {
                    PhoneTransferQueue.Item item;
                    try { item=new PhoneTransferQueue.Item(phone.firmware,phone.label(),transfer.size(phone)); }
                    catch(IOException error) {
                        item=new PhoneTransferQueue.Item(phone.firmware,phone.label(),0);
                        item.state=PhoneTransferQueue.State.FAILED;
                        item.error=error.getMessage()==null?"":error.getMessage(); item.failureRecord=SystemTransferText.phoneFailureRecord(error);
                    }
                    queue.items.add(item);
                }
                transfer.retain(ekaSnapshot()); queue.save();
                ekaTransfer=transfer; ekaQueue=queue; afterTask=this::showEkaQueue;
            } catch(Exception error) {
                closeEka(transfer);
                if(error instanceof java.io.InterruptedIOException) throw error;
                throw new IOException(getString(R.string.eka_transfer_incomplete)+"\n\n"+SystemFailureText.message(this,error),error);
            }
        });
    }
    private void saveEkaSelection() {
        PhoneTransferQueue queue=ekaQueue;
        worker.execute(() -> {
            try { queue.save(); }
            catch(IOException error) {
                runOnUiThread(() -> { if(!closing) status.setText(SystemFailureText.message(this,error)); });
            }
        });
    }
    private void showEkaQueue() {
        if(closing || ekaQueue==null) return;
        PhoneTransferQueue queue=ekaQueue;
        GameMenuDialog menu=dialog(getString(queue.started?R.string.eka_batch_results:R.string.eka_transfer_choose));
        menu.message(getString(R.string.eka_transfer_selection));
        int failed=0;
        for(PhoneTransferQueue.Item item:queue.items) if(item.state==PhoneTransferQueue.State.FAILED) failed++;
        menu.message(getString(R.string.eka_batch_counts,queue.completed(),queue.items.size(),failed));
        Button review=menu.primaryAction(getString(R.string.eka_batch_review),0,() -> {
            menu.dismiss(); task(getString(R.string.eka_transfer_reading),() -> {
                queue.save(); afterTask=this::confirmEkaSelection;
            });
        });
        review.setEnabled(queue.selected()>0);
        if(queue.completed()<queue.items.size()) menu.action(getString(R.string.eka_batch_select_remaining),0,() -> {
            for(PhoneTransferQueue.Item item:queue.items) if(item.state!=PhoneTransferQueue.State.DONE) item.selected=true;
            saveEkaSelection(); menu.dismiss(); showEkaQueue();
        });
        for(PhoneTransferQueue.Item item:queue.items) {
            if(item.state==PhoneTransferQueue.State.DONE) menu.message(getString(R.string.eka_batch_completed,item.label));
            else {
                menu.toggle(getString(R.string.eka_batch_phone,item.label,(item.bytes+1048575)/1048576),item.selected,value -> {
                    item.selected=value; review.setEnabled(queue.selected()>0); saveEkaSelection();
                });
                if(item.state==PhoneTransferQueue.State.FAILED) menu.message(SystemTransferText.phoneFailure(this,item));
                if(!item.destination.isEmpty()) menu.message(getString(R.string.eka_batch_copied));
            }
        }
        if(queue.completed()==queue.items.size()) menu.action(getString(R.string.system_library),0,() -> {
            menu.dismiss(); discardEka(this::openSharedLibrary);
        });
        menu.action(getString(R.string.eka_batch_discard),0,() -> { menu.dismiss(); confirmDiscardEka(); });
        menu.action(getString(R.string.system_close),0,menu::dismiss);
    }
    private void confirmEkaSelection() {
        PhoneTransferQueue queue=ekaQueue;
        if(queue==null || queue.selected()==0) { showEkaQueue(); return; }
        long bytes=0; StringBuilder names=new StringBuilder();
        for(PhoneTransferQueue.Item item:queue.items) if(item.selected && item.state!=PhoneTransferQueue.State.DONE) {
            names.append(item.label).append('\n'); if(item.destination.isEmpty()) bytes+=item.bytes;
        }
        GameMenuDialog menu=dialog(getString(R.string.eka_transfer_title));
        menu.message(getString(R.string.eka_batch_preview,queue.selected(),(bytes+1048575)/1048576,names.toString().trim()));
        menu.primaryAction(getString(R.string.eka_transfer_copy),android.R.drawable.ic_menu_save,() -> {
            menu.dismiss(); importEkaSelection();
        });
        menu.setBackAction(() -> { menu.dismiss(); showEkaQueue(); });
        menu.action(getString(R.string.system_cancel),0,() -> { menu.dismiss(); showEkaQueue(); });
    }
    private void importEkaSelection() {
        ekaTask(getString(R.string.native_restoring),() -> {
            File previous=runtimeRoot;
            try {
                Emulator.stopSession();
                if(ekaTransfer==null) ekaTransfer=Eka2l1Transfer.reopen(ekaSnapshot(),ekaProgress());
                ekaQueue.run(new PhoneTransferQueue.Backend() {
                    public String copy(PhoneTransferQueue.Item item) throws Exception {
                        for(Eka2l1Transfer.Phone phone:ekaTransfer.phones) if(phone.firmware.equals(item.firmware))
                            return ekaTransfer.install(io.github.eriark.abyssme.storage.StoragePaths.phones(SymbianActivity.this),phone,SymbianActivity.this::validateTransferredPhone).id;
                        throw new SystemFailure(SystemFailure.Code.PHONE_METADATA);
                    }
                    public void publish(String id) throws Exception {
                        checkImportOpen();
                        SystemFileCatalog.Entry entry=catalog.read(id);
                        File root=catalog.runtime(entry);
                        try {
                            Emulator.stopSession(); SymbianFiles.prepareAssets(SymbianActivity.this,root);
                            Emulator.prepare(root.getAbsolutePath());
                            libraryIndex.publish(entry,Emulator.getLibraryApps(),true);
                            PhoneScreenOptions.record(io.github.eriark.abyssme.storage.StoragePaths.phones(SymbianActivity.this),entry.id,Emulator.guestScreenOptions());
                        } finally { Emulator.stopSession(); }
                    }
                    public String message(Exception error) { return error.getMessage(); }
                    public String presentation(Exception error) { return SystemTransferText.phoneFailureRecord(error); }
                },() -> cancelEka || closing);
                afterTask=this::showEkaQueue;
            } finally {
                Emulator.stopSession(); runtimeRoot=previous;
                if(!closing) refreshStopped(null);
            }
        });
    }
    private void confirmDiscardEka() {
        notice(getString(R.string.eka_batch_discard),getString(R.string.eka_batch_discard_body),
                getString(R.string.eka_batch_discard),() -> discardEka(this::chooseEkaSource),getString(R.string.system_cancel));
    }
    private void discardEka(Runnable next) {
        task(getString(R.string.native_removing_queue),() -> {
            // Only the private source snapshot and queue are removed, never installed phones.
            Eka2l1Transfer.remove(ekaRoot()); ekaTransfer=null; ekaQueue=null;
            afterTask=next;
        });
    }
    private static void closeEka(Eka2l1Transfer transfer) {
        try { if(transfer!=null) transfer.close(); }
        catch(IOException error) { android.util.Log.w("AbyssSymbian","Cannot remove temporary EKA2L1 copy",error); }
    }
    private void openSharedLibrary() {
        startActivity(new Intent(this,ru.playsoftware.j2meloader.MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }
    private void validateTransferredPhone(File runtime,org.json.JSONObject metadata) throws Exception {
        checkImportOpen();
        String[] settings=Emulator.portablePhoneSettings(runtime.getAbsolutePath());
        Files.write(new File(runtime,"config.yml").toPath(),settings[0].getBytes(java.nio.charset.StandardCharsets.UTF_8));
        Files.write(new File(runtime,"data/devices.yml").toPath(),settings[1].getBytes(java.nio.charset.StandardCharsets.UTF_8));
        SymbianFiles.prepareAssets(this,runtime);
        try {
            Emulator.prepare(runtime.getAbsolutePath());
            String[] info=Emulator.getDeviceInfo();
            if(info==null || info.length!=3 || !info[0].equals(metadata.getString("firmware"))
                    || !info[1].equals(metadata.getString("model")) || !info[2].equals(metadata.getString("os")))
                throw new IOException(getString(R.string.native_restore_mismatch));
            Emulator.getLibraryApps();
        } finally { Emulator.stopSession(); }
        checkImportOpen();
    }
    private void previewRestore(File archive) throws IOException {
        PhoneBackup.Preview preview=PhoneBackup.inspect(archive);
        File retained=File.createTempFile("phone-restore-",".zip",getCacheDir());
        try { Files.move(archive.toPath(),retained.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
        catch(IOException error) { removeTransfer(retained); throw error; }
        restoreArchive=retained;
        afterTask=() -> {
            GameMenuDialog menu=dialog(getString(R.string.native_restore_backup)); menu.message(SystemTransferText.backup(this,preview));
            menu.action(getString(R.string.native_restore_new),android.R.drawable.ic_menu_revert,() -> {
                restoreArchive=null; menu.dismiss(); restorePhone(retained);
            });
            menu.action(getString(R.string.system_cancel),0,menu::dismiss);
            menu.setOnDismissListener(d -> {
                if(restoreArchive==retained) { restoreArchive=null; worker.execute(() -> removeTransfer(retained)); }
            });
        };
    }
    private void restorePhone(File archive) {
        task(getString(R.string.native_restoring),() -> {
            if(running) throw new IOException(getString(R.string.native_close_before_restore));
            File previous=runtimeRoot;
            try {
                Emulator.stopSession();
                SystemFileCatalog.Entry restored=new PhoneBackup(io.github.eriark.abyssme.storage.StoragePaths.phones(SymbianActivity.this)).restore(archive,this::validateTransferredPhone,transferProgress());
                ru.playsoftware.j2meloader.config.SharedProfiles.restorePhoneProfiles(PhoneBackup.profiles(io.github.eriark.abyssme.storage.StoragePaths.phones(SymbianActivity.this),restored.id));
                openSystem(restored); refresh(getString(R.string.native_restored_status));
                afterTask=() -> notice(getString(R.string.native_restored),getString(R.string.native_restored_body),getString(R.string.system_library),this::openSharedLibrary,getString(R.string.system_close));
            } catch(Exception error) {
                Emulator.stopSession(); runtimeRoot=previous;
                if(!closing) refreshStopped(null);
                throw error;
            } finally { removeTransfer(archive); }
        });
    }
    private static void removeTransfer(File file) {
        try { if(file!=null) Files.deleteIfExists(file.toPath()); }
        catch(IOException error) { android.util.Log.w("AbyssSymbian","Cannot remove temporary backup",error); }
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        state.putString("backupSystem",backupSystem); super.onSaveInstanceState(state);
    }
    private GameMenuDialog dialog(String title) { GameMenuDialog menu = new GameMenuDialog(this, "Symbian / N-Gage"); menu.useEdgePanel(); menu.show(); menu.page(title); return menu; }
    private void notice(String title,String text,String action,Runnable run,String cancel) {
        GameMenuDialog menu = dialog(title); menu.message(text);
        menu.action(action,0,() -> { menu.dismiss(); if (run != null) run.run(); });
        if (cancel != null) menu.action(cancel,0,menu::dismiss);
    }
    private void openSystem(SystemFileCatalog.Entry entry) throws Exception {
        openSystem(entry,false);
    }
    private long openSystem(SystemFileCatalog.Entry entry,boolean removalReview) throws Exception {
        checkImportOpen();
        Emulator.stopSession();
        runtimeRoot = catalog.runtime(entry);
        SymbianFiles.prepareAssets(this, runtimeRoot);
        Emulator.prepare(runtimeRoot.getAbsolutePath());
        catalog.activate(entry);
        PhoneScreenOptions.record(io.github.eriark.abyssme.storage.StoragePaths.phones(SymbianActivity.this), entry.id, Emulator.guestScreenOptions());
        GameRemoval removal=removal(entry);
        long recovered=removal.recoverUid();
        if(removal.pending() && !removalReview)
            throw new IOException(getString(R.string.native_pending_removal));
        return recovered;
    }
    private GameRemoval removal(SystemFileCatalog.Entry entry) throws IOException {
        String runtime=catalog.runtime(entry).getAbsolutePath();
        return new GameRemoval(new File(io.github.eriark.abyssme.storage.StoragePaths.phones(SymbianActivity.this),"symbian-library"),entry.id,new GameRemoval.Backend() {
            public String[] inspect(long uid) throws Exception { return Emulator.inspectRemoval(uid,runtime); }
            public String[] apps() { return Emulator.getLibraryApps(); }
            public void remove(long uid,long owner,int index) throws Exception {
                checkImportOpen();
                if(running) throw new IOException(getString(R.string.native_close_before_removal));
                Emulator.uninstallGame(uid,owner,index,runtime);
            }
            public void reload() { Emulator.prepare(runtime); }
            public boolean complete(GameRemoval.Plan plan) throws Exception { return Emulator.removalComplete(plan.rows,runtime); }
            public void publish(String[] apps,Set<Long> removed) throws Exception { libraryIndex.publishRemoval(entry,apps,removed); }
        });
    }
    private void reviewRemoval(SystemFileCatalog.Entry entry,long uid) throws Exception {
        GameRemoval.Plan plan=removal(entry).inspect(uid);
        refreshStopped(getString(R.string.native_review_removal));
        afterTask=() -> {
            GameMenuDialog menu=dialog(getString(R.string.native_removal_title));
            menu.confirmationPage(getString(R.string.native_removal_title));
            String phone=entry.label()+" ["+entry.id.substring(0,8)+"]";
            menu.message(plan.platform ? getString(R.string.ngage_removal_instructions,plan.rows[2],phone)
                    : SystemTransferText.removal(this,plan,phone));
            menu.setBackAction(() -> { menu.dismiss(); finish(); });
            menu.action(getString(R.string.system_cancel),0,() -> { menu.dismiss(); finish(); });
            menu.action(getString(R.string.native_backup_this_phone),android.R.drawable.ic_menu_save,() -> { menu.dismiss(); requestPhoneBackup(entry); });
            menu.action(getString(plan.platform ? R.string.ngage_open_my_games : R.string.native_uninstall),android.R.drawable.ic_menu_delete,() -> {
                menu.dismiss(); task(getString(R.string.native_uninstalling),() -> {
                    if(running) throw new IOException(getString(R.string.native_close_before_removal));
                    openSystem(entry,true);
                    if(plan.platform) {
                        removal(entry).beginPlatform(plan);
                        removingInGuest=entry;
                        afterTask=() -> play(GameInstallFlow.PLATFORM_UID);
                        return;
                    }
                    removal(entry).remove(plan);
                    showRemovalComplete(entry);
                });
            });
        };
    }
    private void showRemovalComplete(SystemFileCatalog.Entry entry) throws IOException {
        refresh(getString(R.string.native_uninstalled_from,entry.displayName()));
        afterTask=() -> notice(getString(R.string.native_uninstalled),getString(R.string.native_uninstalled_body,entry.displayName()),
                getString(R.string.system_library),this::finish,getString(R.string.system_close));
    }
    private void checkImportOpen() throws java.io.InterruptedIOException {
        if (closing) throw new java.io.InterruptedIOException(getString(R.string.native_import_paused));
    }
    private void openArchive() {
        task(getString(R.string.native_reading_queue),this::showArchive);
    }
    private void showArchive() throws Exception {
        ArchiveBatch.Batch batch=archives.read();
        refresh(getString(R.string.native_queue_saved));
        if(batch!=null) afterTask=()->archiveScreen(batch);
    }
    private void archiveScreen(ArchiveBatch.Batch batch) {
        if(closing) return;
        archivePage=true;
        ArchiveBatchView view=new ArchiveBatchView(this,batch,new ArchiveBatchView.Host() {
            public void changed() {
                if(busy || closing || batch.started) return;
                ArchiveBatch.Batch snapshot=ArchiveBatch.snapshot(batch);
                worker.execute(()-> {
                    try { archives.save(snapshot); }
                    catch(IOException error) { runOnUiThread(()-> { if(!closing) status.setText(SystemFailureText.message(SymbianActivity.this,error)); }); }
                });
            }
            public void row(int id) { if(!busy && id>=0 && id<batch.items.size()) archiveItem(batch.items.get(id),batch.started); }
            public void start() {
                if(busy) return; pauseArchive=false;
                ArchiveBatch.Batch snapshot=ArchiveBatch.snapshot(batch);
                task(getString(R.string.native_importing_selected),()-> {
                    if(!snapshot.started) archives.save(snapshot);
                    else if(!pendingImport.exists() && snapshot.items.stream().noneMatch(i->i.state==ArchiveBatch.State.READY || i.state==ArchiveBatch.State.ACTIVE))
                        for(ArchiveBatch.Item item:snapshot.items) if(item.state==ArchiveBatch.State.WAITING) {archiveQueue.retry(item.id);break;}
                    runArchive(null,false);
                });
            }
            public void others() {
                if(busy) return; pauseArchive=false;
                task(getString(R.string.native_continuing_others),()-> { archiveQueue.defer(); runArchive(null,false); });
            }
            public void close() { onBackPressed(); }
            public void done() {
                if(busy)return;
                task(getString(R.string.native_finishing_queue),()-> {archiveQueue.discard(); refresh(); afterTask=SymbianActivity.this::finish;});
            }
            public void remove() {
                if(busy) return;
                notice(getString(R.string.native_remove_queue_title),getString(R.string.native_remove_queue_body),
                        getString(R.string.system_remove),()->task(getString(R.string.native_removing_queue),()-> { archiveQueue.discard(); refresh(); }),getString(R.string.system_cancel));
            }
        });
        status=view.status; progressBar=view.progress;
        archiveView=view;
        setContentView(view); ru.playsoftware.j2meloader.ui.MenuLayout.apply(this, view); hideBars();
    }
    private void archiveItem(ArchiveBatch.Item item,boolean started) {
        GameMenuDialog menu=dialog(item.label());
        menu.message(item.name+"\n\n"+(!item.problem.isEmpty() ? SystemTransferText.problem(this,item) : item.detail.isEmpty()
                ? item.role==ArchiveBatch.Role.GAME ? getString(R.string.native_install_game_help) : getString(R.string.native_save_component_help) : SystemTransferText.detail(this,item)));
        if(started && item.problem.isEmpty() && (item.state==ArchiveBatch.State.WAITING || item.state==ArchiveBatch.State.FAILED))
            menu.action(getString(R.string.system_retry),android.R.drawable.ic_menu_rotate,()-> {
                menu.dismiss(); notice(getString(R.string.native_retry_file_title),getString(R.string.native_retry_file_body),
                        getString(R.string.system_retry),()->task(getString(R.string.native_retrying_file),()-> { pauseArchive=false; archiveQueue.retry(item.id); runArchive(null,true); }),getString(R.string.system_cancel));
            });
        if(started && item.state!=ArchiveBatch.State.DONE && item.state!=ArchiveBatch.State.SKIPPED)
            menu.action(getString(R.string.native_skip),android.R.drawable.ic_media_next,()-> { menu.dismiss(); task(getString(R.string.native_skipping_file),()-> { archiveQueue.skip(item.id); showArchive(); }); });
        menu.action(getString(R.string.system_close),0,menu::dismiss);
    }
    private void runArchive(String selected,boolean retry) throws Exception {
        GameInstallFlow.Result result=archiveQueue.run(selected,retry,SystemTransferText.localize(this,message-> {
            checkImportOpen(); if(pauseArchive) throw new java.io.InterruptedIOException(getString(R.string.native_queue_paused));
            runOnUiThread(()-> { if(!closing) status.setText(message); });
        }));
        if(result==null) showArchive(); else showImportResult(result);
    }
    private void resumeImport(String selected, boolean retry) {
        task(getString(R.string.system_continuing_import), () -> {
            if(archiveQueue.ownsPending()) runArchive(selected,retry);
            else showImportResult(installFlow.resume(selected,retry));
        });
    }
    private void showImportResult(GameInstallFlow.Result result) throws Exception {
        if(archiveQueue.ownsPending()) {
            archiveQueue.accept(result);
            if(result.action==GameInstallFlow.Action.DONE) { runArchive(null,false); return; }
        }
        PendingGameImport.Entry job = pendingImport.read();
        refresh(result.action == GameInstallFlow.Action.DONE ? getString(R.string.system_install_complete) : getString(R.string.native_import_saved,job.name));
        afterTask = () -> {
            switch (result.action) {
                case SYSTEM:
                    notice(getString(R.string.system_needed_title), getString(R.string.system_needed_help,
                            SystemRequirementsUi.needed(this,job.kind),getString(R.string.system_formats_help)),
                            getString(R.string.system_add_files), () -> pick(1,true), getString(R.string.system_later));
                    break;
                case CHOOSE: chooseSystem(result.choices); break;
                case PLATFORM:
                    notice(getString(R.string.system_ngage2_needed_title), getString(R.string.system_ngage2_needed_body),
                            getString(R.string.system_add_platform), () -> pick(3,false), getString(R.string.system_later));
                    break;
                case RETRY:
                    notice(getString(R.string.system_interrupted_title), getString(R.string.system_interrupted_body),
                            getString(R.string.system_retry), () -> resumeImport(null,true), getString(R.string.system_later));
                    break;
                case COMPONENT:
                    notice(getString(R.string.system_component_needed),getString(R.string.system_component_help,SystemTransferText.component(this,result.component)),
                            getString(R.string.system_add_installer),() -> pick(5,false),getString(R.string.system_later));
                    break;
                case OPEN_PLATFORM: installingInGuest = true; play(GameInstallFlow.PLATFORM_UID); break;
                case DONE: notice(getString(R.string.system_install_complete), getString(R.string.system_installed_body),getString(R.string.system_library),this::finish,null); break;
                default: break;
            }
        };
    }
    private void pendingActions() {
        GameMenuDialog menu = dialog(getString(R.string.system_pending_import));
        menu.action(getString(R.string.system_continue_import),android.R.drawable.ic_media_play,() -> { menu.dismiss(); resumeImport(null,false); });
        menu.action(getString(R.string.system_remove_import),android.R.drawable.ic_menu_delete,() -> {
            menu.dismiss(); notice(getString(R.string.system_remove_import_title),getString(R.string.system_remove_import_body),
                    getString(R.string.system_remove),() -> task(getString(R.string.system_removing_import),() -> {
                        if(archiveQueue.ownsPending()) {
                            ArchiveBatch.Batch batch=archives.read(); archiveQueue.skip(batch.owned(pendingImport.read().owner).id);
                        } else pendingImport.discard();
                        refresh();
                    }),getString(R.string.system_cancel));
        });
        menu.action(getString(R.string.system_close),0,menu::dismiss);
    }
    private void pick(int request, boolean multiple) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
                .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple);
        startActivityForResult(intent, request);
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if(request==EKA_FOLDER || request==EKA_ZIP) {
            if(result==RESULT_OK && data!=null && data.getData()!=null)
                whenReady(() -> inspectEka(data.getData(),request==EKA_FOLDER));
            else whenReady(this::chooseEkaSource);
            return;
        }
        if(request==SAVE_PHONE || request==RESTORE_PHONE) {
            if(result==RESULT_OK && data!=null && data.getData()!=null) {
                Uri uri=data.getData();
                whenReady(() -> { if(request==SAVE_PHONE) exportPhone(uri); else inspectRestore(uri); });
            } else backupSystem=null;
            return;
        }
        if (request < 1 || request == 4 || request > 6) return;
        if (result != RESULT_OK || data == null) return;
        List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) uris.add(data.getClipData().getItemAt(i).getUri());
        } else if (data.getData() != null) uris.add(data.getData());
        importInputs(request, uris, null, null);
    }
    private void whenReady(Runnable action) {
        if(closing) return;
        if(busy) new android.os.Handler(getMainLooper()).postDelayed(() -> whenReady(action),100);
        else action.run();
    }
    private void importInputs(int request, List<Uri> uris, String incoming, String incomingName) {
        task(request == 1 ? getString(R.string.native_adding_systems) : request == 3 ? getString(R.string.native_adding_platform) : request>=5 ? getString(R.string.native_adding_component) : getString(R.string.native_inspecting_game), () -> {
            List<File> staged = new ArrayList<>();
            GameImport game = null;
            try {
                PreparedSystemArchive.Progress progress = SystemTransferText.localize(this,text -> {
                    if (closing) throw new java.io.InterruptedIOException(getString(R.string.native_import_cancelled));
                    runOnUiThread(() -> { if (!closing) status.setText(text); });
                });
                if (incoming != null) staged.add(SymbianFiles.claimStaged(this, incoming));
                else {
                    if(uris.size()>256) throw new IOException(getString(R.string.native_selection_limit));
                    long total=0;
                    for(Uri uri:uris) {
                        File file=SymbianFiles.stage(this,uri,request==1 ? PreparedSystemArchive.MAX_INPUT : ArchiveBatch.LIMIT,progress);
                        staged.add(file); total+=file.length();
                        if(request==2 && total>ArchiveBatch.LIMIT) throw new IOException(getString(R.string.native_games_too_large));
                    }
                }
                for(int i=0;i<staged.size();i++) {
                    File source=staged.get(i);
                    if(CompressedGameArchive.accepts(source) && !(CompressedGameArchive.isSeven(source)
                            && (request==1 || (request==4 && CompressedGameArchive.sevenHasSystemFiles(source))))) {
                        File decoded=CompressedGameArchive.toZip(source,progress); staged.set(i,decoded); Files.deleteIfExists(source.toPath());
                    }
                }
                if(request==2 && staged.size()>1) {
                    if(pendingImport.exists()) throw new IOException(getString(R.string.native_finish_pending));
                    List<String> names=new ArrayList<>(); for(Uri uri:uris) names.add(SymbianFiles.name(this,uri));
                    archives.beginFiles(staged,names,progress); showArchive(); return;
                }
                if(staged.size()==1 && GameImport.isZip(staged.get(0))) {
                    try(java.util.zip.ZipFile zip=new java.util.zip.ZipFile(staged.get(0))) {
                        if(zip.getEntry(PhoneBackup.MANIFEST)!=null) {
                            previewRestore(staged.get(0)); staged.remove(0); return;
                        }
                    }
                }
                int route = request;
                if (route == 4) {
                    ImportKind.Kind kind = ImportKind.inspect(staged.get(0), incomingName == null ? incoming : incomingName);
                    if (kind == ImportKind.Kind.EXISTING) throw new IOException(getString(R.string.native_java_archive));
                    route = kind == ImportKind.Kind.SYSTEM ? 1 : kind == ImportKind.Kind.PLATFORM ? 3 : 2;
                    if(kind==ImportKind.Kind.BACKUP) {
                        File archive=staged.get(0); previewRestore(archive); staged.remove(0); return;
                    }
                }
                if (route == 1) {
                    File previous = runtimeRoot;
                    Emulator.stopSession();
                    try {
                        List<List<File>> sets = new ArrayList<>();
                        boolean allArchives = !staged.isEmpty();
                        for (File file : staged) allArchives &= PreparedSystemArchive.isArchive(file);
                        if (allArchives) for (File file : staged) sets.add(Collections.singletonList(file));
                        else sets.add(staged);
                        SystemFileCatalog.Entry last = null;
                        List<String> reports = new ArrayList<>();
                        boolean hadSystems = !catalog.list().isEmpty();
                        boolean importWarnings = false;
                        for (List<File> inputs : sets) {
                            SystemFileCatalog.ImportResult imported = inputs.size() == 1 && PreparedSystemArchive.isArchive(inputs.get(0))
                                    ? catalog.addArchive(this, inputs.get(0), progress) : null;
                            if (imported == null) {
                                last = catalog.add(this, inputs);
                                reports.add(getString(R.string.native_phone_ready,last.label()));
                            } else {
                                reports.add(SystemTransferText.imported(this,imported));
                                importWarnings |= !imported.failures.isEmpty();
                                if (!imported.entries.isEmpty()) last = imported.entries.get(0);
                            }
                        }
                        if (hadSystems || last == null || catalog.list().size() > 1) {
                            Emulator.stopSession(); runtimeRoot = previous;
                            Emulator.prepare(runtimeRoot.getAbsolutePath());
                        } else openSystem(last);
                        refresh(last == null ? getString(R.string.native_no_systems_added) : getString(R.string.native_systems_updated));
                        String report = String.join("\n\n", reports);
                        boolean resume = pendingImport.exists();
                        if (resume && last != null && !importWarnings) afterTask = () -> resumeImport(null, false);
                        else afterTask = () -> notice(getString(R.string.native_system_import),report,resume ? getString(R.string.system_continue_import) : getString(R.string.system_close), () -> {
                                    if (resume) resumeImport(null, false);
                                }, null);
                    } catch (Exception error) {
                        Emulator.stopSession();
                        runtimeRoot = previous;
                        Emulator.prepare(runtimeRoot.getAbsolutePath());
                        refresh();
                        throw error;
                    }
                } else {
                    if(route==2 && staged.size()==1 && ArchiveBatch.multiple(staged.get(0))) {
                        if(pendingImport.exists()) throw new IOException(getString(R.string.native_finish_pending));
                        archives.beginZip(staged.get(0),incoming==null ? SymbianFiles.name(this,uris.get(0)) : incomingName,progress);
                        showArchive(); return;
                    }
                    if (staged.size() != 1) throw new IOException(getString(R.string.native_select_one));
                    game = GameImport.inspect(staged.get(0));
                    checkImportOpen();
                    if(route==5) showImportResult(installFlow.addComponent(game));
                    else if(route==6) {
                        SisMetadata metadata=components.save(game,null);
                        PendingGameImport.Entry job=pendingImport.read();
                        if(job!=null && job.step==PendingGameImport.Step.COMPONENT) showImportResult(installFlow.resume(null,false));
                        else {
                            refresh(getString(R.string.native_saved_component,metadata.name));
                            afterTask=() -> notice(getString(R.string.native_component_saved),getString(R.string.native_component_saved_body,metadata.name),getString(R.string.system_close),null,null);
                        }
                    }
                    else if (route == 3) {
                        platforms.save(game);
                        PendingGameImport.Entry job = pendingImport.read();
                        if (job != null && job.kind == GameImport.Kind.NGAGE2)
                            showImportResult(installFlow.resume(null, false));
                        else {
                            refresh(getString(R.string.native_platform_saved_status));
                            afterTask = () -> notice(getString(R.string.native_platform_saved), getString(R.string.native_platform_saved_body),getString(R.string.system_close),null,null);
                        }
                    }
                    else {
                        pendingImport.begin(game, incoming == null ? SymbianFiles.name(this, uris.get(0)) : incomingName);
                        showImportResult(installFlow.resume(null, false));
                    }
                }
            } finally { releaseImport(game, staged); }
        });
    }
    private static void releaseImport(GameImport game, List<File> staged) throws IOException {
        IOException failure = null;
        try { if (game != null) game.close(); } catch (IOException error) { failure = error; }
        for (File file : staged) {
            try { Files.deleteIfExists(file.toPath()); }
            catch (IOException error) { if (failure == null) failure = error; else failure.addSuppressed(error); }
        }
        if (failure != null) throw failure;
    }
    private void chooseSystem(List<SystemFileCatalog.Entry> matches) {
        systemChoice = dialog(getString(R.string.native_choose_phone));
        GameMenuDialog choice = systemChoice;
        boolean queued;
        try {queued=archiveQueue.ownsPending();}catch(IOException error){queued=false;}
        final boolean archive=queued; final boolean[] reuse={true};
        choice.message(getString(R.string.native_choose_phone_help));
        if(archive)choice.toggle(getString(R.string.native_reuse_phone),true,value->reuse[0]=value);
        for (SystemFileCatalog.Entry entry : matches) choice.action(entry.model + " (" + entry.firmware + ")",0,() -> {
                    if (busy || closing) return;
                    choice.dismiss();
                    if(archive)task(getString(R.string.native_choosing_phone),()-> {archiveQueue.rememberPhone(entry.id,reuse[0]);runArchive(entry.id,false);});
                    else resumeImport(entry.id, false);
                });
        choice.action(getString(R.string.system_later),0,choice::dismiss);
        choice.setOnDismissListener(d -> systemChoice = null);
    }
    private String sessionTitle(String system, long uid) {
        String title = getString(R.string.native_game_fallback);
        for (int i = 0; i + 1 < apps.length; i += 2) if (Long.toString(uid).equals(apps[i])) title = apps[i + 1];
        try {
            for (SymbianLibraryIndex.Entry entry : libraryIndex.read())
                if (entry.system.equals(system) && entry.uid == uid) { title = entry.title; break; }
            title = PhoneLibraryTitles.read(io.github.eriark.abyssme.storage.StoragePaths.phones(SymbianActivity.this), system).getJSONObject("titles").optString(Long.toString(uid), title);
        } catch (IOException | org.json.JSONException error) {
            android.util.Log.w("AbyssSymbian", "Could not read library title for game menu", error);
        }
        return title;
    }
    private static class GameLaunchFailure extends IOException {
        final File phone;
        final int uid;
        final String title;
        GameLaunchFailure(String message, Exception cause, File phone, int uid, String title) {
            super(message, cause); this.phone = phone; this.uid = uid; this.title = title;
        }
    }
    private static final class ScreenLaunchFailure extends GameLaunchFailure {
        ScreenLaunchFailure(String message, IOException cause, File phone, int uid, String title) {
            super(message, cause, phone, uid, title);
        }
    }
    private GameMenuDialog launchFailureDialog;
    private void showLaunchFailure(GameLaunchFailure failure) {
        if (closing) return;
        if (launchFailureDialog != null) launchFailureDialog.dismiss();
        launchFailureDialog = ru.playsoftware.j2meloader.input.GameFailureDialog.show(this,
                failure.title, failure.getMessage(), () -> {
                    if (!closing && !busy && !running && failure.phone.equals(runtimeRoot)) play(failure.uid);
                }, () -> { if (directLaunch) finish(); });
    }
    private void failRunningLaunch(int uid, String title, Exception error) {
        if (closing || !running) return;
        returnRequested = false;
        sessionGeneration++;
        if (sessionUi != null) { sessionUi.close(); sessionUi = null; }
        detach(); running = false; pendingUid = 0; menuOpen = false;
        library();
        Runnable stop = () -> task(getString(R.string.native_closing), () -> {
            Emulator.stopSession();
            Emulator.lastGuestExit = null;
            afterTask = () -> showLaunchFailure(new GameLaunchFailure(
                    SystemFailureText.message(this, error), error, runtimeRoot, uid, title));
        });
        if (busy) afterTask = stop; else stop.run();
    }
    private void showScreenRecovery(ScreenLaunchFailure failure) {
        GameMenuDialog menu = new GameMenuDialog(this, failure.title);
        menu.useEdgePanel(); menu.show();
        menu.confirmationPage(getString(R.string.symbian_screen_recovery_title));
        menu.message(getString(R.string.symbian_screen_recovery_body, getString(R.string.menu_keep)));
        menu.action(getString(R.string.symbian_screen_try_original), android.R.drawable.ic_media_play, () -> {
            if (busy || closing || running || !failure.phone.equals(runtimeRoot)) return;
            menu.dismiss(); play(failure.uid, true);
        });
        menu.action(getString(R.string.system_close), 0, menu::dismiss);
    }
    public void play(int uid) { play(uid, false); }
    private void play(int uid, boolean originalScreen) {
        task(getString(R.string.native_starting_game), () -> {
            String identity = "legacy";
            for (SystemFileCatalog.Entry entry : systems) if (catalog.runtime(entry).equals(runtimeRoot)) identity = entry.id;
            final String sessionTitle = sessionTitle(identity, Integer.toUnsignedLong(uid));
            try {
                ru.playsoftware.j2meloader.config.ProfileModel preparedProfile =
                        originalScreen ? SymbianGameSettings.originalScreenTrial(io.github.eriark.abyssme.storage.StoragePaths.phones(SymbianActivity.this), identity, Integer.toUnsignedLong(uid))
                                : SymbianSessionUi.loadSessionProfile(this, identity, Integer.toUnsignedLong(uid));
                Emulator.stopSession();
                try { Emulator.prepareGame(runtimeRoot.getAbsolutePath(), preparedProfile.getSymbianScreenPreset()); }
                catch (IOException error) {
                    Emulator.stopSession();
                    if (preparedProfile.getSymbianScreenPreset() != 0)
                        throw new ScreenLaunchFailure(getString(R.string.symbian_screen_unavailable), error,
                                runtimeRoot, uid, sessionTitle);
                    throw error;
                }
                PhoneScreenOptions.record(io.github.eriark.abyssme.storage.StoragePaths.phones(SymbianActivity.this), identity, Emulator.guestScreenOptions());
                Emulator.lastGuestExit = null;
                if (!Emulator.startSession()) throw new IOException(getString(R.string.native_phone_start_failed));
                runOnUiThread(() -> {
                    if (closing) return;
                    sessionGeneration++;
                    running = true; pendingUid = uid;
                    TextureView sessionSurface = new TextureView(this);
                    surface = sessionSurface;
                    sessionSurface.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
                        private Surface output;
                        @Override public void onSurfaceTextureAvailable(android.graphics.SurfaceTexture texture, int w, int height) {
                            output = new Surface(texture); onSurfaceTextureSizeChanged(texture,w,height);
                        }
                        @Override public void onSurfaceTextureSizeChanged(android.graphics.SurfaceTexture texture, int w, int height) {
                            if (surface != sessionSurface || !running || closing) return;
                            Emulator.setScreenParams(Color.BLACK, 100, sessionUi == null ? 1 : sessionUi.scale(), 2, "", 0, true);
                            Emulator.surfaceChanged(output, w, height); attached = true;
                            Emulator.pauseSession(!resumed || menuOpen);
                            if (pendingUid != 0) {
                                int uid = pendingUid; pendingUid = 0;
                                if (!Emulator.launchGame(uid)) {
                                    failRunningLaunch(uid, sessionTitle, new IOException(getString(R.string.native_game_start_failed)));
                                }
                            }
                        }
                        @Override public boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture texture) {
                            if (surface == sessionSurface) detach();
                            if (output != null) output.release();
                            output = null; return true;
                        }
                        @Override public void onSurfaceTextureUpdated(android.graphics.SurfaceTexture texture) {
                            if (surface == sessionSurface && sessionUi != null) sessionUi.frameAvailable();
                        }
                    });
                    try {
                        sessionUi = new SymbianSessionUi(this, surface, preparedProfile, sessionTitle, new SymbianSessionUi.Host() {
                            public int[] displayGeometry() {
                                return running && attached && !closing ? Emulator.displayGeometry() : null;
                            }
                            public android.graphics.RectF touchBounds() {
                                if (!running || !attached || closing || menuOpen) return null;
                                int[] bounds = Emulator.touchBounds();
                                return bounds == null ? null : new android.graphics.RectF(bounds[0],bounds[1],bounds[2],bounds[3]);
                            }
                            public void touch(int x, int y, int pressure, int action, int pointer) {
                                if (running && attached && !closing) Emulator.touchScreen(x,y,pressure,action,pointer);
                            }
                            public void key(int scan, boolean down) { if (running && attached && !closing) Emulator.pressKey(scan, down ? 0 : 1); }
                            public void pause(boolean paused) { menuOpen = paused; if (running && attached && !closing) Emulator.pauseSession(!resumed || paused); }
                            public void display(int scale) { if (running && attached && !closing) Emulator.setScreenParams(Color.BLACK,100,scale,2,"",0,true); }
                            public void frameRate(int fps) { if (running && !closing) Emulator.setFrameRateLimit(fps); }
                            public void speed(int percent) { if (running && !closing) Emulator.setEmulationSpeed(percent); }
                            public void leave() { returnToLibrary(); }
                            public void restart() { restartGame(uid); }
                            public android.graphics.Bitmap capture() throws IOException {
                                if (!running || !attached || closing || menuOpen) return null;
                                // The upstream capture queues GPU readback. Keep pause/teardown on this
                                // same UI thread until it returns; gallery storage happens off-thread.
                                File png = File.createTempFile("symbian-frame-", ".png", getCacheDir());
                                try {
                                    if (!Emulator.saveScreenshotTo(png.getAbsolutePath())) return null;
                                    android.graphics.Bitmap bitmap = android.graphics.BitmapFactory.decodeFile(png.getAbsolutePath());
                                    if (bitmap == null) throw new IOException(getString(R.string.native_screenshot_failed));
                                    return bitmap;
                                } finally { Files.deleteIfExists(png.toPath()); }
                            }
                        }, originalScreen);
                        setContentView(ru.playsoftware.j2meloader.input.GameChrome.wrapSession(sessionUi.root)); hideBars();
                    } catch (IOException error) { failRunningLaunch(uid, sessionTitle, error); }
                });
            } catch (Exception error) {
                Emulator.stopSession();
                if (error instanceof ScreenLaunchFailure) throw error;
                throw new GameLaunchFailure(SystemFailureText.message(this, error), error, runtimeRoot, uid, sessionTitle);
            }
        });
    }
    private void releaseKeys() {
        if (sessionUi != null) sessionUi.clear();
        if (running) for (int key : new HashSet<>(held.values())) Emulator.pressKey(key, 1);
        held.clear();
    }
    private void key(int source, int scan, boolean down) {
        if (down) {
            if (held.containsKey(source)) return;
            boolean alreadyPressed = held.containsValue(scan);
            held.put(source, scan);
            if (!alreadyPressed) Emulator.pressKey(scan, 0);
        } else {
            Integer old = held.remove(source);
            if (old != null && !held.containsValue(old)) Emulator.pressKey(old, 1);
        }
    }
    private void detach() {
        releaseKeys();
        if (attached) { Emulator.surfaceDestroyed(); attached = false; }
    }
    private static int scan(int key) {
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_UP: return 0x10;
            case KeyEvent.KEYCODE_DPAD_DOWN: return 0x11;
            case KeyEvent.KEYCODE_DPAD_LEFT: return 0x0e;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return 0x0f;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_BUTTON_A: case KeyEvent.KEYCODE_ENTER: return 0xa7;
            case KeyEvent.KEYCODE_BUTTON_B: case KeyEvent.KEYCODE_BUTTON_R1: return 0xa5;
            case KeyEvent.KEYCODE_BUTTON_SELECT: case KeyEvent.KEYCODE_BUTTON_START: case KeyEvent.KEYCODE_BUTTON_L1: return 0xa4;
            case KeyEvent.KEYCODE_BUTTON_X: return '5';
            case KeyEvent.KEYCODE_BUTTON_Y: return '0';
            default: return key >= KeyEvent.KEYCODE_0 && key <= KeyEvent.KEYCODE_9 ? '0' + key - KeyEvent.KEYCODE_0 : 0;
        }
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (sessionUi != null) return sessionUi.key(event) || super.dispatchKeyEvent(event);
        int key = scan(event.getKeyCode());
        if (running && attached && !menuOpen && key != 0) {
            int source = ((event.getDeviceId() & 0xffff) << 16) | event.getKeyCode();
            if (event.getAction() == KeyEvent.ACTION_DOWN) key(source, key, true);
            if (event.getAction() == KeyEvent.ACTION_UP) key(source, key, false);
            return true;
        }
        return super.dispatchKeyEvent(event);
    }
    @Override public boolean onGenericMotionEvent(MotionEvent event) {
        if (sessionUi != null) return sessionUi.motion(event) || super.onGenericMotionEvent(event);
        if (running && attached && !menuOpen && (event.getSource() & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK) {
            float x = event.getAxisValue(MotionEvent.AXIS_X), y = event.getAxisValue(MotionEvent.AXIS_Y);
            float hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X), hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y);
            int source = Integer.MIN_VALUE | ((event.getDeviceId() & 0xffff) << 4);
            key(source, 0x0e, x < -0.5f || hatX < -0.5f);
            key(source + 1, 0x0f, x > 0.5f || hatX > 0.5f);
            key(source + 2, 0x10, y < -0.5f || hatY < -0.5f);
            key(source + 3, 0x11, y > 0.5f || hatY > 0.5f);
            return true;
        }
        return super.onGenericMotionEvent(event);
    }
    @Override public void onBackPressed() {
        if(ekaWorking) { cancelEka=true; status.setText(R.string.native_pausing_queue); return; }
        if(archivePage) {
            if(busy) { pauseArchive=true; status.setText(getString(R.string.native_pausing_queue)); }
            else library();
            return;
        }
        if (sessionUi != null) { sessionUi.showMenu(); return; }
        if (!running) { super.onBackPressed(); return; }
        if (menuOpen) return;
        menuOpen = true;
        releaseKeys(); Emulator.pauseSession(true);
        new ru.playsoftware.j2meloader.ui.NativeMenuAlertBuilder(this).setTitle(getString(R.string.native_leave_title))
                .setMessage(getString(R.string.native_leave_body))
                .setPositiveButton(getString(R.string.system_library), (d, w) -> returnToLibrary())
                .setNegativeButton(getString(R.string.native_resume), (d, w) -> resumeGame())
                .setOnCancelListener(d -> resumeGame()).show();
    }
    private void resumeGame() { menuOpen = false; if (running && attached && !closing) Emulator.pauseSession(!resumed); }
    private void restartGame(int uid) {
        if (closing || !running || busy) throw new IllegalStateException("Game is not ready to restart");
        sessionGeneration++;
        if (sessionUi != null) { sessionUi.close(); sessionUi = null; }
        detach(); running = false; menuOpen = false; pendingUid = 0;
        library();
        task(getString(R.string.native_restarting), () -> {
            Emulator.stopSession();
            Emulator.lastGuestExit = null;
            afterTask = () -> play(uid);
        });
    }

    private void returnToLibrary() {
        if (closing || !running) return;
        if (busy) { returnRequested = true; return; }
        sessionGeneration++;
        if (sessionUi != null) { sessionUi.close(); sessionUi = null; }
        menuOpen = false;
        detach(); running = false; library();
        task(getString(R.string.native_closing), () -> {
            Emulator.stopSession();
            File log = new File(runtimeRoot, "EKA2L1.log");
            if (log.isFile()) Files.copy(log.toPath(), new File(runtimeRoot, "last-session.log").toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            Emulator.prepare(runtimeRoot.getAbsolutePath());
            if(removingInGuest != null) {
                SystemFileCatalog.Entry entry=removingInGuest;
                removingInGuest=null;
                GameRemoval operation=removal(entry);
                boolean removed=operation.recover();
                if(operation.pending()) throw new SystemFailure(SystemFailure.Code.REMOVAL_INCOMPLETE);
                if(removed) showRemovalComplete(entry);
                else {
                    refresh(null);
                    afterTask=() -> notice(getString(R.string.native_removal_title),getString(R.string.ngage_game_kept),
                            getString(R.string.system_library),this::finish,getString(R.string.system_close));
                }
                return;
            }
            refresh(Emulator.lastGuestExit == null ? null : getString(R.string.native_game_stopped,Emulator.lastGuestExit));
            if (directLaunch) {
                directLaunch = false;
                afterTask = () -> {
                    if (Emulator.lastGuestExit != null && !Emulator.lastGuestExit.startsWith("Kill (0)"))
                        Toast.makeText(this, getString(R.string.native_game_stopped,Emulator.lastGuestExit), Toast.LENGTH_LONG).show();
                    finish();
                };
                return;
            }
            if (installingInGuest) {
                installingInGuest = false;
                afterTask = () -> notice(getString(R.string.native_ngage_installation),
                        getString(R.string.native_platform_finished_question),
                        getString(R.string.native_finished),() -> task(getString(R.string.native_finishing_import), () -> {
                            if(archiveQueue.ownsPending()) {
                                PendingGameImport.Entry job=pendingImport.read(); pendingImport.update(job,job.system,PendingGameImport.Step.COMPLETE);
                                archiveQueue.accept(new GameInstallFlow.Result(GameInstallFlow.Action.DONE)); runArchive(null,false);
                            } else { pendingImport.discard(); refresh(); }
                        }),getString(R.string.native_keep_later));
            }
        });
    }
    @Override protected void onPause() {
        resumed = false;
        if (sessionUi != null) sessionUi.visible(false);
        releaseKeys(); if (running) Emulator.pauseSession(true); super.onPause();
    }
    @Override protected void onResume() {
        super.onResume();
        if (ru.playsoftware.j2meloader.storage.StorageActivity.guard(this)) return;
        resumed = true;
        if (!running) {
            android.view.ViewGroup content = findViewById(android.R.id.content);
            ru.playsoftware.j2meloader.ui.MenuLayout.apply(this, content.getChildAt(0));
        }
        onAppLanguageChanged();
        if (running && attached && !menuOpen && !closing) Emulator.pauseSession(false);
        if (sessionUi != null) sessionUi.visible(true);
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration configuration) {
        super.onConfigurationChanged(configuration);
        onAppLanguageChanged();
    }
    @Override public void onAppLanguageChanged() {
        // Rebuild only the idle setup page. A locale switch must not discard an
        // import selection, input dialog, preview draft or running guest session.
        String current = getResources().getConfiguration().getLocales().toLanguageTags();
        if (page != null && !Objects.equals(pageLanguage, current) && !closing && !running && !busy
                && !archivePage && (inputDialog == null || !inputDialog.isShowing())
                && (systemChoice == null || !systemChoice.isShowing())) library();
    }
    @Override protected void onDestroy() {
        closing = true;
        if (launchFailureDialog != null) launchFailureDialog.dismiss();
        sessionGeneration++;
        if (sessionUi != null) { sessionUi.close(); sessionUi = null; }
        detach(); running = false;
        if (systemChoice != null) systemChoice.dismiss();
        if (inputManager != null) inputManager.unregisterInputDeviceListener(this);
        if (Emulator.host == this) Emulator.host = null;
        worker.execute(() -> {
            if (sessionOwner == this) { Emulator.stopSession(); sessionOwner = null; }
            removeTransfer(restoreArchive); restoreArchive=null;
            // Retained EKA2L1 snapshots and completed results survive Activity/process death.
            ekaTransfer=null; ekaQueue=null;
        });
        super.onDestroy();
    }
    @Override public void openNgageAfterFailure() {
        long generation = sessionGeneration;
        runOnUiThread(() -> {
            if (closing || !running || returnRequested || generation != sessionGeneration) return;
            Runnable recover = () -> {
                if (closing || !running || generation != sessionGeneration) return;
                Toast.makeText(this, R.string.ngage_game_failed_open_launcher, Toast.LENGTH_LONG).show();
                restartGame(GameInstallFlow.PLATFORM_UID);
            };
            if (busy) afterTask = recover; else recover.run();
        });
    }
    @Override public void exited() {
        long generation = sessionGeneration;
        if (!running || closing) return;
        runOnUiThread(() -> { if (generation == sessionGeneration) returnToLibrary(); });
    }
    @Override public void onInputDeviceAdded(int id) { }
    @Override public void onInputDeviceChanged(int id) { releaseKeys(); }
    @Override public void onInputDeviceRemoved(int id) { releaseKeys(); }
    @Override public void question(String text, String yes, String no) {
        runOnUiThread(() -> {
            if (closing) { Emulator.submitQuestionDialogResponse(0); return; }
            new ru.playsoftware.j2meloader.ui.NativeMenuAlertBuilder(this).setMessage(text)
                    .setPositiveButton(yes, (d, w) -> Emulator.submitQuestionDialogResponse(1))
                    .setNegativeButton(no, (d, w) -> Emulator.submitQuestionDialogResponse(0))
                    .setOnCancelListener(d -> Emulator.submitQuestionDialogResponse(0)).show();
        });
    }
    @Override public void input(String text, int maxLength) {
        runOnUiThread(() -> {
            if (closing) { Emulator.submitInput(""); return; }
            EditText edit = new EditText(this); edit.setText(text);
            edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(Math.max(0, maxLength))});
            inputDialog = new ru.playsoftware.j2meloader.ui.NativeMenuAlertBuilder(this).setView(edit)
                    .setPositiveButton(getString(R.string.native_ok), (d, w) -> Emulator.submitInput(edit.getText().toString()))
                    .setNegativeButton(getString(R.string.system_cancel), (d, w) -> Emulator.submitInput(""))
                    .setOnCancelListener(d -> Emulator.submitInput("")).show();
        });
    }
    @Override public void closeInput() { runOnUiThread(() -> { if (inputDialog != null) inputDialog.dismiss(); }); }
}
