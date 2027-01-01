// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import org.json.JSONObject;
import org.json.JSONArray;
import org.json.JSONException;
import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.appsdb.AppRepository;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.catalog.AdditionalGames;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.ui.AppPalette;
import ru.playsoftware.j2meloader.ui.ModernPopup;

/** Offline browsing surfaces share the library's actual game records and import pipeline. */
public final class ArchiveActivity extends AppCompatActivity {
    static final String MUSEUM = "museum", ARCHIVE = "archive";
    private static final String EXHIBITS = "exhibits", GAMES = "games", SYSTEM = "system";
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private static final String TOURS = "tours", TOUR = "tour", JOURNAL = "journal", REGIONS = "regions";
    private static final String[][] ROUTES = {
            {"jsky", "doja", "ezplus"},
            {"atari-portfolio", "newton", "palm-os", "pocket-pc", "zodiac"},
            {"casio-fx9860g", "nspire", "casio-prizm"}
    };
    private static final int[] TOUR_NAMES = {R.string.museum_japan, R.string.museum_pda, R.string.museum_calc};
    static final String UPDATES = "updates";
    private static final String MATERIALS = "museum-downloads";
    private static final String DOWNLOADS = "downloads";
    private ArchiveDownloads downloads;
    private long museumRevision;
    private final Runnable downloadObserver = this::downloadsChanged;
    private String awaitingDownload;
    private static final int INSTALL_PERMISSION = 2;
    private static final int TOUR_CHILD = 3;
    private static final int RETURN_TO_MUSEUM = RESULT_FIRST_USER;
    private boolean waitingForPermission;
    private boolean foreground;
    private String requestedUpdate;
    private Intent verifiedInstaller;
    private boolean checkingInstaller;
    private boolean tester;
    private CheckBox networkSetting;
    private TextView updateStatus;
    private Spinner updateChannel;
    private Button checkUpdates;
    private Button testerFeed;
    private CheckBox dailyCheck;
    private Button notificationSettings;
    private final androidx.activity.result.ActivityResultLauncher<String> notificationPermission =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
                    granted -> refreshNotificationSettings());
    private boolean checkFailed;
    private long loadedCheck;
    private boolean readingOffers;
    private SharedPreferences.OnSharedPreferenceChangeListener checkObserver;
    private GuidedTours guidedTours;
    private long featureSeed;
    private String featuredTour;
    private int tour;
    private String region, hall, decade, edition;
    private static final String HALLS = "halls";
    private static final Map<String, Integer> HALL_NAMES = new LinkedHashMap<>();
    static {
        HALL_NAMES.put("phones", R.string.museum_hall_phones);
        HALL_NAMES.put("smartphones", R.string.museum_hall_smartphones);
        HALL_NAMES.put("pocket", R.string.museum_hall_pocket);
        HALL_NAMES.put("calculators", R.string.museum_hall_calculators);
        HALL_NAMES.put("consoles", R.string.museum_hall_consoles);
        HALL_NAMES.put("lcd", R.string.museum_hall_lcd);
        HALL_NAMES.put("education", R.string.museum_hall_education);
        HALL_NAMES.put("makers", R.string.museum_hall_makers);
        HALL_NAMES.put("media", R.string.museum_hall_media);
    }
    private TextView empty;
    private AppRepository repository;
    private ArchiveCatalogue catalogue;
    private List<AppItem> installed;
    private List<AppItem> external;
    private final Map<String, AppItem> ownedGames = new HashMap<>();
    private final List<Row> rows = new ArrayList<>();
    private ListView list;
    private ModernHome archiveHome;
    private MuseumGallery gallery;
    private int editionFrame = -1;
    private final androidx.activity.OnBackPressedCallback closeFrame = new androidx.activity.OnBackPressedCallback(false) {
        @Override public void handleOnBackPressed() { selectEditionFrame(-1); }
    };
    private boolean modern, initialListFocus, hallBrowser;
    private ArchiveCatalogue displayedMuseum;
    private SearchView search;
    private final Set<String> genres = new LinkedHashSet<>();
    private RowAdapter adapter;
    private LinearLayout root;
    private ProgressBar busy;
    private String page, query = "";
    private boolean preparing;
    private int shelfFilter;
    private File prepared;
    private JSONObject pendingRecord;

    static final String DESTINATION = "libraryDestination";
    private static final String STORE = "libraryStore";
    private boolean storeNavigation;
    static final String MUSEUM_TAB = "museumTab";
    private boolean museumNavigation;
    private int activeTab;
    private LinearLayout storeBar, header;
    private TextView heading;

    private void museumTab(int destination) {
        if (destination == R.id.library_search_toggle) { searchPage(); return; }
        if (destination == activeTab && (MUSEUM.equals(page) || HALLS.equals(page)
                || (TOURS.equals(page) && !getIntent().hasExtra("groupId")) || ARCHIVE.equals(page))) {
            if (gallery != null) gallery.scrollTo(0, 0);
            if (archiveHome != null) archiveHome.smoothScrollTo(0, 0);
            return;
        }
        // Unwind to the existing Museum home before opening a sibling tab.
        if (MUSEUM.equals(page)) {
            if (destination == R.string.museum_halls) startActivityForResult(intent(this, HALLS), 1);
            else if (destination == R.string.museum_tours) startActivityForResult(intent(this, TOURS), TOUR_CHILD);
            else if (destination == R.string.abyss_archive) openPage(intent(this, ARCHIVE));
            else if (destination != R.string.modern_home) navigate(destination);
        } else navigate(destination);
    }

    private void searchPage() {
        if (hallBrowser && EXHIBITS.equals(page) && (hall != null || region != null || decade != null
                || getIntent().getBooleanExtra("allDevices", false))) {
            openHallSearch();
        } else if (museumNavigation && activeTab != R.string.abyss_archive) {
            openPage(intent(this, EXHIBITS).putExtra("allDevices", true));
        } else if (search.getVisibility() == View.VISIBLE) {
            openHallSearch();
        } else openPage(intent(this, GAMES).putExtra("focusSearch", true));
    }

    private void headerAction(int action) {
        if (action == R.id.library_social) {
            ru.playsoftware.j2meloader.input.GameMenuDialog menu =
                    new ru.playsoftware.j2meloader.input.GameMenuDialog(this, getString(R.string.social_title));
            menu.useEdgePanel();
            menu.show();
            menu.page(getString(R.string.social_title));
            ru.playsoftware.j2meloader.input.SocialMenuPages.show(menu, this, null, this::startActivity);
        } else if (action == R.id.library_menu) browsingMenu();
        else navigate(action);
    }

    static Intent store(Context context) {
        return intent(context, ARCHIVE).putExtra(STORE, true);
    }

    private void openPage(Intent child) {
        startActivityForResult(child.putExtra(STORE, storeNavigation), 1);
    }

    private void navigate(int destination) {
        if (!museumNavigation && destination == R.string.abyss_archive && archiveHome != null) {
            archiveHome.smoothScrollTo(0, 0);
            archiveHome.requestFocus();
            return;
        }
        setResult(RESULT_OK, new Intent().putExtra(DESTINATION, destination));
        finish();
    }

    private void browsingMenu() {
        boolean archive = activeTab == R.string.abyss_archive;
        String title = getString(archive ? R.string.abyss_archive : R.string.abyss_museum);
        ru.playsoftware.j2meloader.input.GameMenuDialog menu =
                new ru.playsoftware.j2meloader.input.GameMenuDialog(this, title);
        menu.useEdgePanel();
        menu.show();
        menu.page(title);
        if (archive) addStoreActions(menu);
        menu.action(getString(R.string.settings_title), R.drawable.ic_baseline_tune_24, () -> {
            menu.dismiss();
            startActivity(new Intent(this, ru.playsoftware.j2meloader.settings.SettingsActivity.class));
        });
        menu.action(getString(R.string.library_menu_title), R.drawable.ic_library_ellipsis_vertical,
                () -> { menu.dismiss(); navigate(R.id.library_menu); });
    }

    private void addStoreActions(ru.playsoftware.j2meloader.input.GameMenuDialog menu) {
        menu.action(getString(R.string.archive_downloads), android.R.drawable.stat_sys_download,
                () -> { menu.dismiss(); openDownloads(); });
        menu.action(getString(R.string.native_notice_installed), R.drawable.ic_check,
                () -> { menu.dismiss(); openPage(intent(this, GAMES).putExtra("ownedOnly", true)); });
        if ("fdroid".equals(ru.playsoftware.j2meloader.BuildConfig.FLAVOR))
            menu.action(getString(R.string.archive_updates), R.drawable.ic_modern_update,
                    () -> { menu.dismiss(); openPage(intent(this, UPDATES)); });
        if (catalogue != null && !UPDATES.equals(page))
            menu.action(getString(R.string.archive_refresh), R.drawable.ic_modern_update,
                    () -> { menu.dismiss(); refresh(); });
    }

    static Intent intent(Context c, String page) {
        Intent target = new Intent(c, ArchiveActivity.class).putExtra("page", page);
        if (c instanceof ArchiveActivity && ((ArchiveActivity) c).museumNavigation)
            target.putExtra(MUSEUM_TAB, ((ArchiveActivity) c).activeTab);
        return target;
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (ru.playsoftware.j2meloader.storage.StorageActivity.guard(this)) return;
        AppPalette.apply(this);
        SharedPreferences preferences = getPreferences(MODE_PRIVATE);
        ArchiveUpdates.configureTester(this, preferences);
        downloads = ArchiveDownloads.get(this, preferences);
        if (saved == null) awaitingDownload = getIntent().getStringExtra("queuedInstall");
        featureSeed = saved == null ? new Random().nextLong() : saved.getLong("featureSeed");
        featuredTour = saved == null ? "" : saved.getString("featuredTour", "");
        page = getIntent().getStringExtra("page");
        tour = getIntent().getIntExtra("tour", 0);
        if (tour < 0 || tour >= ROUTES.length) tour = 0;
        hall = getIntent().getStringExtra("hall");
        region = getIntent().getStringExtra("region");
        decade = getIntent().getStringExtra("decade");
        tester = getPreferences(MODE_PRIVATE).getBoolean("testerUpdates", ArchiveUpdates.testerBuild(this));
        edition = GAMES.equals(page) ? getIntent().getStringExtra("edition") : null;
        shelfFilter = getIntent().getIntExtra("shelf", 0);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        modern = "modern".equals(ru.playsoftware.j2meloader.ui.InterfaceLayout.selected(this));
        if (modern) ru.playsoftware.j2meloader.ui.MenuBackdrop.apply(root);
        else root.setBackgroundColor(color(R.color.background));
        if (modern) {
            if (!ARCHIVE.equals(page)) {
                root.setFocusableInTouchMode(true);
                root.requestFocus();
            }
            initialListFocus = true;
        }
        if (!modern) {
            ImageButton back = new ImageButton(this);
            back.setImageResource(androidx.appcompat.R.drawable.abc_ic_ab_back_material);
            back.setColorFilter(color(R.color.text_primary));
            back.setContentDescription(getString(androidx.appcompat.R.string.abc_action_bar_up_description));
            back.setOnClickListener(v -> finish());
            bar.addView(back, dp(48), dp(48));
        } else {
            bar.setMinimumHeight(dp(46)); bar.setPadding(dp(14), 0, dp(8), 0);
        }
        int title = MUSEUM.equals(page) ? R.string.abyss_museum : EXHIBITS.equals(page) ? R.string.museum_timeline :
                SYSTEM.equals(page) ? R.string.settings_system_files : GAMES.equals(page) ? R.string.archive_games : R.string.abyss_archive;
        if (GAMES.equals(page) && getIntent().getBooleanExtra("ownedOnly", false)) title = R.string.native_notice_installed;
        if (MATERIALS.equals(page)) title = R.string.archive_museum_content;
        if (DOWNLOADS.equals(page)) title = R.string.archive_downloads;
        if (UPDATES.equals(page)) title = R.string.archive_updates;
        if (TOURS.equals(page)) title = R.string.museum_tours;
        if (TOUR.equals(page)) title = TOUR_NAMES[tour];
        if (REGIONS.equals(page)) title = R.string.museum_regions;
        if (HALLS.equals(page)) title = R.string.museum_halls;
        if (EXHIBITS.equals(page) && HALL_NAMES.containsKey(hall)) title = HALL_NAMES.get(hall);
        if (JOURNAL.equals(page)) title = R.string.museum_journal;
        heading = label(getString(title), 22, true);
        boolean modernMuseum = modern && MUSEUM.equals(page);
        if (!modern) bar.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        if (!modern && MUSEUM.equals(page)) {
            Button library = new Button(this);
            library.setText(R.string.system_library);
            library.setOnClickListener(v -> finish());
            bar.addView(library);
        }
        storeNavigation = modern && getIntent().getBooleanExtra(STORE, false);
        museumNavigation = modern && (modernMuseum || getIntent().hasExtra(MUSEUM_TAB));
        activeTab = modernMuseum ? R.string.modern_home :
                (HALLS.equals(page) || EXHIBITS.equals(page) || REGIONS.equals(page)) ? R.string.museum_halls :
                (TOURS.equals(page) || TOUR.equals(page)) ? R.string.museum_tours :
                JOURNAL.equals(page) ? R.string.modern_home : R.string.abyss_archive;
        ModernHome storeStyle = modern ? new ModernHome(this, 3) : null;
        if (museumNavigation || storeNavigation) {
            bar = storeStyle.browsingHeader(heading, museumNavigation, this::searchPage, this::headerAction);
            header = bar;
        } else if (modern) bar.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        if (header == null && (GAMES.equals(page) || UPDATES.equals(page) || MATERIALS.equals(page))) {
            Button queue = new Button(this);
            queue.setText(R.string.archive_downloads);
            queue.setOnClickListener(v -> openDownloads());
            bar.addView(queue);
        }
        if (modern && edition != null) {
            gallery = new MuseumGallery(this, saved, MuseumGallery.Page.EDITION);
            if (saved != null) editionFrame = saved.getInt("editionFrame", -1);
            getOnBackPressedDispatcher().addCallback(this, closeFrame);
        } else if (modernMuseum || (modern && TOURS.equals(page)) || (TOUR.equals(page) && (modern || getIntent().hasExtra("routeId")))) {
            gallery = new MuseumGallery(this, saved, modernMuseum ? MuseumGallery.Page.HOME : MuseumGallery.Page.TOURS);
        } else if (modern && (HALLS.equals(page) || REGIONS.equals(page) || EXHIBITS.equals(page))) {
            hallBrowser = true;
            gallery = new MuseumGallery(this, saved, MuseumGallery.Page.HALLS);
        }
        if (gallery == null || header != null) root.addView(bar);
        search = new SearchView(this);
        search.setQueryHint(getString(R.string.search));
        search.setIconifiedByDefault(false);
        if (modern) search.setImeOptions(search.getImeOptions() | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        search.setVisibility(GAMES.equals(page) || SYSTEM.equals(page) || EXHIBITS.equals(page) ? View.VISIBLE : View.GONE);
        if (hallBrowser || edition != null) search.setVisibility(View.GONE);
        if (GAMES.equals(page) && edition == null) {
            if (saved != null && saved.containsKey("genres")) genres.addAll(saved.getStringArrayList("genres"));
            if (saved == null && getIntent().hasExtra("genre")) {
                String id = getIntent().getStringExtra("genre");
                if (GameGenres.get(this).names.containsKey(id)) genres.add(id);
            }
            LinearLayout line = new LinearLayout(this);
            line.addView(search,new LinearLayout.LayoutParams(0,-2,1));
            line.addView(GenrePicker.filter(this, genres,this::render,null));
            root.addView(line);
        } else root.addView(search);
        if (UPDATES.equals(page)) {
            UpdateNotification.cancel(this);
            // A scheduled check can finish while the initial catalogue is loading.
            ArchiveUpdates.Check edition = ArchiveUpdates.testerBuild(this)
                    ? ArchiveUpdates.Check.TESTER : ArchiveUpdates.Check.PUBLIC;
            loadedCheck = preferences.getLong(edition.timeKey, 0);
            checkObserver = (prefs, key) -> {
                if (edition.observes(key)) readCheckedOffers();
            };
            LinearLayout summary = new LinearLayout(this);
            summary.setPadding(dp(16), dp(4), dp(12), dp(4));
            summary.setGravity(Gravity.CENTER_VERTICAL);
            updateStatus = label("", 15, false);
            updateStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            summary.addView(updateStatus, new LinearLayout.LayoutParams(0, -2, 1));
            checkUpdates = updateButton(R.string.archive_check_now, true);
            checkUpdates.setEnabled(false);
            checkUpdates.setOnClickListener(v -> refresh());
            summary.addView(checkUpdates);
            root.addView(summary);
            LinearLayout options = new LinearLayout(this);
            options.setGravity(Gravity.CENTER_VERTICAL);
            options.setPadding(dp(12), dp(4), dp(12), dp(4));
            updateChannel = new Spinner(this);
            String[] feeds = {getString(R.string.archive_public), getString(R.string.archive_tester)};
            if (modern) ru.playsoftware.j2meloader.input.GameMenuDialog.styleChoices(updateChannel, feeds, true);
            else updateChannel.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, feeds));
            updateChannel.setMinimumWidth(dp(120));
            updateChannel.setSelection(tester ? 1 : 0);
            updateChannel.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                public void onNothingSelected(AdapterView<?> parent) {}
                public void onItemSelected(AdapterView<?> parent, View v, int position, long id) {
                    if (tester == (position == 1)) return;
                    tester = position == 1;
                    checkFailed = false;
                    getPreferences(MODE_PRIVATE).edit().putBoolean("testerUpdates", tester).apply();
                    render();
                }
            });
            options.addView(updateChannel);
            if (ArchiveUpdates.testerBuild(this)) {
                testerFeed = updateButton(R.string.archive_tester_feed, false);
                testerFeed.setOnClickListener(v -> testerFeedDialog(false));
                options.addView(testerFeed);
            }
            root.addView(options);
            LinearLayout checks = new LinearLayout(this);
            checks.setPadding(dp(8), 0, dp(12), 0);
            if (getResources().getConfiguration().screenWidthDp < 480) checks.setOrientation(LinearLayout.VERTICAL);
            addNetworkSetting(checks);
            dailyCheck = new CheckBox(this);
            dailyCheck.setText(R.string.archive_daily_check);
            dailyCheck.setChecked(getPreferences(MODE_PRIVATE).getBoolean("dailyCatalogue", false));
            dailyCheck.setOnCheckedChangeListener((button, enabled) -> {
                SharedPreferences prefs = getPreferences(MODE_PRIVATE);
                prefs.edit().putBoolean("dailyCatalogue", enabled).apply();
                ArchiveSyncJob.configure(this, prefs);
                if (!enabled) UpdateNotification.cancel(this);
                if (enabled && android.os.Build.VERSION.SDK_INT >= 33
                        && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                                != android.content.pm.PackageManager.PERMISSION_GRANTED)
                    notificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS);
                render();
            });
            checks.addView(dailyCheck);
            root.addView(checks);
            notificationSettings = updateButton(R.string.archive_notifications_off, false);
            notificationSettings.setOnClickListener(v -> {
                Intent settings = new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName());
                if (settings.resolveActivity(getPackageManager()) != null) startActivity(settings);
            });
            root.addView(notificationSettings);
            refreshNotificationSettings();
        }
        if (MATERIALS.equals(page)) {
            CheckBox automatic = new CheckBox(this);
            automatic.setText(R.string.archive_daily_museum);
            automatic.setMinHeight(dp(48));
            SharedPreferences prefs = getPreferences(MODE_PRIVATE);
            automatic.setChecked(prefs.getBoolean("dailyMuseum", false));
            automatic.setOnCheckedChangeListener((button, enabled) -> {
                prefs.edit().putBoolean("dailyMuseum", enabled).apply();
                ArchiveSyncJob.configure(this, prefs);
            });
            root.addView(automatic);
        }
        if (DOWNLOADS.equals(page)) addNetworkSetting(root);
        busy = new ProgressBar(this);
        if (modern) busy.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(color(R.color.accent)));
        root.addView(busy, new LinearLayout.LayoutParams(-1, dp(36)));
        list = new ListView(this);
        list.setId(R.id.archive_items);
        list.setPadding(dp(8), 0, dp(8), dp(8));
        if (modern) {
            list.setDivider(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
            list.setSelector(new ru.playsoftware.j2meloader.ui.ModernPopup(this).listSelector());
            list.setDrawSelectorOnTop(false);
            list.setPadding(dp(12), dp(4), dp(12), dp(8));
        }
        list.setDividerHeight(dp(modern ? 6 : 1));
        adapter = new RowAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            Row row = rows.get(position);
            // Touch has a separate Play target. Keep a single D-pad stop per download.
            if (row.playable != null && !list.isInTouchMode()) playOwned(row.playable);
            else row.open.run();
        });
        empty = label(getString(JOURNAL.equals(page) ? R.string.museum_journal_empty : R.string.museum_no_match), 16, false);
        empty.setPadding(dp(16), dp(12), dp(16), 0);
        empty.setVisibility(View.GONE);
        root.addView(empty);
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        if (gallery != null) {
            list.setVisibility(View.GONE);
            root.addView(gallery, new LinearLayout.LayoutParams(-1, 0, 1));
        }
        if (ARCHIVE.equals(page) && modern) {
            archiveHome = storeStyle;
            list.setVisibility(View.GONE);
            root.addView(archiveHome, new LinearLayout.LayoutParams(-1, 0, 1));
        }
        if (storeNavigation || museumNavigation) {
            storeBar = museumNavigation ? storeStyle.museumNavigation(activeTab, this::museumTab)
                    : storeStyle.libraryNavigation(R.string.abyss_archive, this::navigate);
            if (gallery != null) gallery.bindBars(header, storeBar, activeTab);
            root.addView(storeBar, -1, -2);
        }
        ru.playsoftware.j2meloader.ui.MenuLayout.edgeToEdge(this, root, bar, storeBar);
        setContentView(root);
        if (saved == null && GAMES.equals(page) && getIntent().hasExtra("gameTitle")) {
            query = getIntent().getStringExtra("gameTitle");
            search.setQuery(query, false);
        }
        if (saved != null) {
            awaitingDownload = saved.getString("awaitingDownload");
            requestedUpdate = saved.getString("requestedUpdate");
            waitingForPermission = saved.getBoolean("waitingForPermission");
            query = saved.getString("search", "");
            search.setQuery(query, false);
        }
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        if (!modern) {
            list.requestFocus();
            initialListFocus = DOWNLOADS.equals(page);
        }
        search.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            public boolean onQueryTextSubmit(String s) {
                if (hallBrowser) closeHallSearch(true); else list.requestFocus();
                return true;
            }
            public boolean onQueryTextChange(String s) { query = s; render(); return true; }
        });
        if (GAMES.equals(page) || DOWNLOADS.equals(page)) {
            repository = new ViewModelProvider(this).get(AppListModel.class).getAppRepository();
            repository.observeApps(this, items -> { installed = items; indexGames(); render(); });
            repository.observeErrors(this, this::fail);
            getSupportFragmentManager().setFragmentResultListener("handheld-installed", this, (key, result) -> readExternal());
        }
        worker.execute(() -> {
            try {
                ArchiveCatalogue data = new ArchiveCatalogue(this);
                if (MATERIALS.equals(page)) {
                    for (JSONObject item : data.museum) MuseumContent.verified(this, item);
                }
                long revision = MuseumContent.revision(this);
                GuidedTours routes = gallery != null && (MUSEUM.equals(page) || TOURS.equals(page) || TOUR.equals(page)) ? new GuidedTours(this) : null;
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing()) return;
                    museumRevision = revision;
                    guidedTours = routes;
                    catalogue = data;
                    continueUpdateInstall();
                    if (GAMES.equals(page) || DOWNLOADS.equals(page)) readExternal();
                    render();
                    downloadsChanged();
                    if (saved == null && (getIntent().getBooleanExtra("allDevices", false)
                            || getIntent().getBooleanExtra("focusSearch", false))) search.post(this::openHallSearch);
                    if (saved != null) list.setSelectionFromTop(saved.getInt("row"), saved.getInt("top"));
                });
            } catch (Exception e) { runOnUiThread(() -> fail(e)); }
        });
    }

    private void render() {
        if (catalogue == null) return;
        busy.setVisibility(preparing || checkingInstaller || (GAMES.equals(page) && (installed == null || external == null)) ? View.VISIBLE : View.GONE);
        rows.clear();
        if (gallery != null && edition != null) {
            try { renderEdition(); } catch (JSONException e) { fail(e); }
            return;
        }
        if (gallery != null && (TOURS.equals(page) || TOUR.equals(page))) {
            try { populateTours(); } catch (org.json.JSONException e) { fail(e); }
            return;
        }
        if (hallBrowser) {
            try { renderHallBrowser(false); } catch (org.json.JSONException e) { fail(e); }
            return;
        }
        if (MUSEUM.equals(page)) {
            // Rotate among the full editorial catalogue offline. Keep one exhibit for the whole month.
            Calendar today = Calendar.getInstance();
            int month = today.get(Calendar.YEAR) * 12 + today.get(Calendar.MONTH);
            if (!catalogue.exhibits.isEmpty()) exhibit(catalogue.exhibits.get(month % catalogue.exhibits.size()));
            link(R.string.museum_halls, HALLS, android.R.drawable.ic_menu_gallery);
            link(R.string.museum_timeline, EXHIBITS, android.R.drawable.ic_menu_recent_history);
            link(R.string.museum_tours, TOURS, android.R.drawable.ic_menu_directions);
            link(R.string.museum_regions, REGIONS, android.R.drawable.ic_menu_mapmode);
            link(R.string.archive_museum_content, MATERIALS, android.R.drawable.stat_sys_download);
            link(R.string.museum_journal, JOURNAL, android.R.drawable.ic_menu_agenda);
            if (!catalogue.exhibits.isEmpty()) add(getString(R.string.museum_random), "", android.R.drawable.ic_menu_compass, () ->
                    openExhibit(catalogue.exhibits.get(new Random().nextInt(catalogue.exhibits.size()))));
            link(R.string.archive_games, GAMES, android.R.drawable.ic_media_play);
            link(R.string.abyss_archive, ARCHIVE, android.R.drawable.ic_menu_save);
            if (gallery != null && displayedMuseum != catalogue) {
                try { populateGallery(); displayedMuseum = catalogue; }
                catch (org.json.JSONException e) { fail(e); }
            }
        } else if (MATERIALS.equals(page)) {
            add(getString(R.string.archive_check_now), getString(R.string.archive_revision, catalogue.revision),
                    android.R.drawable.ic_popup_sync, this::refresh);
            List<JSONObject> pending = new ArrayList<>();
            for (JSONObject record : catalogue.museum)
                if (MuseumContent.supported(record.optString("id")) && !MuseumContent.installed(this, record)) pending.add(record);
            if (pending.size() > 1) add(getString(R.string.archive_download), String.valueOf(pending.size()),
                    android.R.drawable.stat_sys_download, () -> {
                        for (JSONObject record : pending) downloads.enqueue(record, ArchiveDownloads.Kind.EXHIBIT);
                        openDownloads();
                    });
            for (JSONObject record : catalogue.museum) {
                if (!MuseumContent.supported(record.optString("id"))) continue;
                boolean available = MuseumContent.installed(this, record);
                String action = getString(available ? materialAction(record) : R.string.archive_download);
                add(record.optString("title"), action + " · " + android.text.format.Formatter.formatFileSize(this,
                        record.optLong("size")), materialArt(record), () -> {
                    if (MuseumContent.installed(this, record)) openMaterial(record);
                    else {
                        downloads.enqueue(record, ArchiveDownloads.Kind.EXHIBIT);
                        openDownloads();
                    }
                });
            }
        } else if (DOWNLOADS.equals(page)) {
            empty.setText(R.string.download_empty);
            for (ArchiveDownloads.Item item : downloads.list(getIntent().getStringExtra("queuedInstall"))) {
                JSONObject record = ArchiveDownloads.record(catalogue, item);
                int icon = record == null || item.kind == ArchiveDownloads.Kind.UPDATE ? R.mipmap.ic_launcher :
                        item.kind == ArchiveDownloads.Kind.EXHIBIT ? materialArt(record) : art(record.optInt("platform"));
                JSONObject game = item.kind == ArchiveDownloads.Kind.GAME ? record : null;
                AppItem playable = game != null && item.state == ArchiveDownloads.State.READY
                        && LibraryNavigation.available(game.optInt("platform")) ? ownedGame(game) : null;
                rows.add(new Row(item.title, downloadStatus(item), icon, () -> downloadDialog(item), game, playable));
            }
        } else if (UPDATES.equals(page)) {
            renderUpdates();
        } else if (TOURS.equals(page)) {
            for (int i = 0; i < ROUTES.length; i++) {
                final int route = i;
                int seen = 0;
                for (String id : ROUTES[i]) if (visited(id)) seen++;
                add(getString(TOUR_NAMES[i]), seen + " / " + ROUTES[i].length, art(ArchiveCatalogue.shelf(ROUTES[i][0])),
                        () -> startActivity(intent(this, TOUR).putExtra("tour", route)));
            }
        } else if (TOUR.equals(page)) {
            for (String id : ROUTES[tour]) for (JSONObject record : catalogue.exhibits)
                if (id.equals(record.optString("id"))) exhibit(record);
        } else if (HALLS.equals(page)) {
            for (Map.Entry<String, Integer> entry : HALL_NAMES.entrySet()) {
                String id = entry.getKey();
                add(getString(entry.getValue()), "", catalogue.hallArt(this, id),
                        () -> startActivity(intent(this, EXHIBITS).putExtra("hall", id)));
            }
        } else if (REGIONS.equals(page)) {
            Set<String> countries = new TreeSet<>((a,b) -> {
                int c = java.text.Collator.getInstance().compare(catalogue.countries.optString(a), catalogue.countries.optString(b));
                return c == 0 ? a.compareTo(b) : c;
            });
            for (JSONObject record : catalogue.exhibits) countries.add(record.optString("country"));
            for (String country : countries) add(catalogue.countries.optString(country, country), "",
                    android.R.drawable.ic_menu_mapmode, () -> startActivity(intent(this, EXHIBITS).putExtra("region", country)));
        } else if (EXHIBITS.equals(page) || JOURNAL.equals(page)) {
            for (JSONObject record : chronologicalExhibits()) {
                if (hall != null && !hall.equals(record.optString("hall"))) continue;
                if (region != null && !region.equals(record.optString("country"))) continue;
                if (!JOURNAL.equals(page) || visited(record.optString("id"))) exhibit(record);
            }
        } else if (SYSTEM.equals(page)) {
            for (String[] resource : catalogue.resources) {
                int shelf = android.text.TextUtils.isDigitsOnly(resource[0]) ? Integer.parseInt(resource[0]) : 0;
                boolean available = LibraryNavigation.available(shelf);
                add(resource[1], available ? resourceStatus(resource[2]) : getString(R.string.archive_engine_unavailable),
                        art(shelf), () -> showResource(resource, shelf, available));
            }
        } else if (GAMES.equals(page)) {
            GameGenres index = GameGenres.get(this);
            if (getIntent().getBooleanExtra("fromExhibit", false)) addExhibitGames();
            if (!genres.isEmpty() || !query.isEmpty()) empty.setText(R.string.museum_no_match);
            for (JSONObject game : catalogue.games) {
                int shelf = game.optInt("platform");
                if (shelf <= 0 || shelf >= LibraryQuery.PLATFORMS.length) continue;
                if (shelfFilter != 0 && shelf != shelfFilter) continue;
                if (getIntent().getBooleanExtra("ownedOnly", false) && ownedGame(game) == null) continue;
                String action = !LibraryNavigation.available(shelf) ? getString(R.string.archive_engine_unavailable) :
                        installed == null || external == null ? "" : getString(gameActionLabel(ownedGame(game)));
                String title = game.optString("title"), platform = LibraryQuery.PLATFORMS[shelf];
                Set<String> tags = index.tags(game,ownedGame(game));
                if (!index.matches(tags,genres)) continue;
                if (index.search(tags,GameGenres.fold(query)) || matchesQuery(title + " " + platform + " " + game.optString("author") + " " + game.optString("version") + " " + action))
                    rows.add(new Row(title, platform + (tags.isEmpty() ? "" : " · " + index.labels(tags)) + (action.isEmpty() ? "" : " · " + action), gameArtwork(this, game, shelf), () -> showGame(game), game));
            }
        } else {
            link(R.string.archive_games, GAMES, android.R.drawable.ic_media_play);
            link(R.string.settings_system_files, SYSTEM, android.R.drawable.ic_menu_manage);
            link(R.string.archive_museum_content, MATERIALS, android.R.drawable.ic_menu_gallery);
            if ("fdroid".equals(ru.playsoftware.j2meloader.BuildConfig.FLAVOR))
                link(R.string.archive_updates, UPDATES, android.R.drawable.stat_sys_download);
            link(R.string.archive_downloads, DOWNLOADS, android.R.drawable.stat_sys_download);
            add(getString(R.string.archive_refresh), getString(R.string.archive_revision, catalogue.revision),
                    android.R.drawable.ic_popup_sync, this::refresh);
            if (archiveHome != null && displayedMuseum != catalogue) {
                displayedMuseum = catalogue;
                archiveHome.clear();
                int shown = 0;
                for (JSONObject game : catalogue.games) {
                    int shelf = game.optInt("platform");
                    if (!LibraryNavigation.available(shelf)) continue;
                    if (shown++ == 0) archiveHome.section(R.string.archive_recommended, () -> openPage(intent(this, GAMES)));
                    String name = game.optString("title");
                    archiveHome.tile(name, gameArtwork(this, game, shelf), EditionMedia.thumbnail(game), true, () -> showGame(game));
                    if (shown == 3) break;
                }
                archiveHome.entry(getString(R.string.archive_games), getString(R.string.archive_game_files),
                        R.drawable.ic_modern_pad, 0xffac7ae0, () -> openPage(intent(this, GAMES)));
                archiveHome.entry(getString(R.string.settings_system_files), getString(R.string.archive_system_description),
                        R.drawable.ic_modern_chip, 0xff80ab66, () -> openPage(intent(this, SYSTEM)));
                archiveHome.entry(getString(R.string.archive_museum_content), "",
                        R.drawable.ic_modern_museum, 0xffc99955, () -> openPage(intent(this, MATERIALS)));
                archiveHome.entry(getString(R.string.archive_downloads), "",
                        android.R.drawable.stat_sys_download, 0xff70a8e8, this::openDownloads);
                if (initialListFocus && ru.playsoftware.j2meloader.input.DeviceControls.connected(this)) {
                    initialListFocus = false;
                    archiveHome.requestFocus();
                }
            }
        }
        empty.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
        if (initialListFocus && !rows.isEmpty() && list.getVisibility() == View.VISIBLE) {
            initialListFocus = false;
            if (!search.hasFocus() && ru.playsoftware.j2meloader.input.DeviceControls.connected(this)) {
                if (DOWNLOADS.equals(page)) {
                    // A touch-opened edition can leave Android in touch mode with no selected item.
                    list.requestFocusFromTouch();
                    list.setSelection(0);
                } else list.requestFocus();
            }
        }
    }

    private JSONObject galleryItem(String id, int title) throws org.json.JSONException {
        return new JSONObject().put("id", id).put("title", getString(title));
    }

    private List<JSONObject> chronologicalExhibits() {
        List<JSONObject> exhibits = new ArrayList<>(catalogue.exhibits);
        exhibits.sort(Comparator.comparingInt((JSONObject e) -> e.optInt("sortYear", Integer.MAX_VALUE)).thenComparing(e -> e.optString("device")));
        return exhibits;
    }

    private void openHallSearch() {
        search.setVisibility(View.VISIBLE);
        search.requestFocus();
        android.view.inputmethod.InputMethodManager ime = getSystemService(android.view.inputmethod.InputMethodManager.class);
        if (ime != null && search.findFocus() != null) ime.showSoftInput(search.findFocus(), android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
    }

    private void closeHallSearch(boolean focusResults) {
        android.view.inputmethod.InputMethodManager ime = getSystemService(android.view.inputmethod.InputMethodManager.class);
        if (ime != null) ime.hideSoftInputFromWindow(search.getWindowToken(), 0);
        search.clearFocus();
        search.setVisibility(View.GONE);
        gallery.requestFocus();
        try { renderHallBrowser(focusResults); } catch (org.json.JSONException e) { fail(e); }
    }

    private String exhibitDecade(JSONObject record) {
        int year = record.optInt("sortYear", Integer.MAX_VALUE);
        if (year == Integer.MAX_VALUE) return catalogue.periods.optString(record.optString("year"), record.optString("year"));
        int start = year - year % 10;
        return start + "–" + (start + 9);
    }

    private void renderHallBrowser(boolean focusResults) throws org.json.JSONException {
        boolean countries = REGIONS.equals(page);
        boolean timeline = EXHIBITS.equals(page) && hall == null && region == null && decade == null
                && !getIntent().getBooleanExtra("allDevices", false);
        boolean index = HALLS.equals(page) || countries || timeline;
        String title;
        if (countries) title = getString(R.string.museum_regions);
        else if (region != null) title = catalogue.countries.optString(region, region);
        else if (decade != null) title = decade;
        else if (hall != null && HALL_NAMES.containsKey(hall)) title = getString(HALL_NAMES.get(hall));
        else title = getString(timeline ? R.string.museum_timeline : R.string.museum_halls);
        if (getIntent().getBooleanExtra("allDevices", false)) title = getString(R.string.abyss_museum);
        heading.setText(title);
        JSONObject model = new JSONObject().put("index", index).put("timeline", timeline).put("title", title)
                .put("search", getString(R.string.search)).put("clear", getString(R.string.controls_clear))
                .put("query", query).put("focusResults", focusResults).put("editing", search.hasFocus()).put("empty", getString(R.string.museum_no_match));
        org.json.JSONArray cards = new org.json.JSONArray();
        if (index) {
            Map<String,List<JSONObject>> groups = new LinkedHashMap<>();
            if (HALLS.equals(page)) {
                for (String id : HALL_NAMES.keySet()) groups.put(id, new ArrayList<>());
            }
            for (JSONObject record : chronologicalExhibits()) {
                String group = countries ? record.optString("country") : timeline ? exhibitDecade(record) : record.optString("hall");
                groups.computeIfAbsent(group, ignored -> new ArrayList<>()).add(record);
            }
            List<String> keys = new ArrayList<>(groups.keySet());
            if (countries) {
                java.text.Collator collator = java.text.Collator.getInstance(getResources().getConfiguration().getLocales().get(0));
                keys.sort((left, right) -> collator.compare(catalogue.countries.optString(left), catalogue.countries.optString(right)));
            }
            String filter = countries ? "region" : timeline ? "decade" : "hall";
            for (String id : keys) {
                List<JSONObject> group = groups.get(id);
                if (group.isEmpty()) continue;
                String key = filter + "-" + id;
                String name = countries ? catalogue.countries.optString(id, id) : timeline ? id : getString(HALL_NAMES.get(id));
                JSONArray images = new JSONArray();
                for (JSONObject record : group) {
                    int image = art(ArchiveCatalogue.shelf(record.optString("id")));
                    if (image != 0) images.put(gallery.image(image));
                    if (images.length() == 3) break;
                }
                JSONObject card = new JSONObject().put("id", key).put("title", name).put("art", images).put("count", group.size());
                if (timeline) {
                    JSONObject first = group.get(0);
                    card.put("device", first.getString("device"))
                            .put("deviceArt", gallery.image(art(ArchiveCatalogue.shelf(first.getString("id")))));
                }
                cards.put(card);
                gallery.route(key, () -> openPage(intent(this, EXHIBITS).putExtra(filter, id)));
            }
        } else {
            gallery.route("search", this::openHallSearch);
            gallery.route("clear", () -> { search.setQuery("", false); closeHallSearch(true); });
            for (JSONObject record : chronologicalExhibits()) {
                if (hall != null && !hall.equals(record.optString("hall"))) continue;
                if (region != null && !region.equals(record.optString("country"))) continue;
                if (decade != null && !decade.equals(exhibitDecade(record))) continue;
                String id = record.optString("id"), key = "device-" + id, name = record.optString("device");
                int shelf = ArchiveCatalogue.shelf(id);
                if (shelf == 0) continue;
                String year = catalogue.periods.optString(record.optString("year"), record.optString("year"));
                String detail = record.optString("maker") + " · " + catalogue.countries.optString(record.optString("country"))
                        + " · " + LibraryQuery.PLATFORMS[shelf];
                if (matchesQuery(name + " " + year + " · " + detail)) {
                    cards.put(new JSONObject().put("id", key).put("title", name).put("year", year)
                            .put("detail", detail).put("art", gallery.image(art(shelf))));
                    gallery.route(key, () -> {
                        if (search.getVisibility() == View.VISIBLE) closeHallSearch(false);
                        openExhibit(record);
                    });
                }
            }
        }
        gallery.show(model.put("cards", cards));
    }

    private JSONObject tourCard(JSONObject tour) throws JSONException {
        String id = tour.getString("id");
        JSONArray stops = tour.getJSONArray("stops");
        SharedPreferences journal = getSharedPreferences("museum-tours", MODE_PRIVATE);
        int seen = 0;
        for (int i = 0; i < stops.length(); i++)
            if (journal.getBoolean(stops.getJSONObject(i).getString("id"), false)) seen++;
        gallery.route(id, () -> startActivityForResult(intent(this, TOUR).putExtra("routeId", id), TOUR_CHILD));
        JSONObject card = new JSONObject().put("id", id).put("title", guidedTours.title(tour))
                .put("cover", tour.has("cover") ? gallery.museumCover(id, tour.getString("cover")) : gallery.image(guidedTours.cover(this, id)))
                .put("seen", seen).put("count", stops.length());
        JSONObject slot = guidedTours.coverLayout.optJSONObject(id);
        if (showGuide() && slot != null) {
            int pose = getResources().getIdentifier("museum_guide_" + slot.getString("pose"),
                    "drawable", getPackageName());
            int fallback = gallery.image(R.drawable.museum_reader_guide);
            card.put("pose", pose == 0 ? fallback : gallery.image(pose))
                    .put("fallback", fallback).put("edge", slot.getString("edge"))
                    .put("width", slot.getInt("width"));
        }
        return card;
    }

    private void readStop(String tourId, String stopId, boolean replace) {
        Intent reader = intent(this, TOUR).putExtra("routeId", tourId).putExtra("stopId", stopId);
        if (replace) {
            // Keep the itinerary as the result recipient when paging between stops.
            startActivity(reader.addFlags(Intent.FLAG_ACTIVITY_FORWARD_RESULT));
            finish();
        } else {
            startActivityForResult(reader, TOUR_CHILD);
        }
    }

    private void populateTours() throws JSONException {
        String groupId = getIntent().getStringExtra("groupId");
        JSONObject group = guidedTours.groups.get(groupId);
        JSONObject tour = guidedTours.tours.get(getIntent().getStringExtra("routeId"));
        JSONObject model = new JSONObject().put("visited", getString(R.string.museum_visited));
        JSONArray cards = new JSONArray(), rows = new JSONArray();
        model.put("covers", cards).put("stops", rows);
        if (tour == null) {
            tourDirectory(group, groupId, model, cards);
        } else {
            tourItinerary(tour, model, cards, rows);
        }
        heading.setText(model.optString("title"));
        gallery.show(model);
    }

    private void tourDirectory(JSONObject group, String groupId, JSONObject model, JSONArray cards) throws JSONException {
        model.put("title", group == null ? getString(R.string.museum_tours) : guidedTours.title(group));
        for (JSONObject section : guidedTours.groups.values()) {
            String id = section.getString("id");
            if (group != null && !id.equals(groupId)) continue;
            for (JSONObject route : guidedTours.tours.values()) {
                if (!id.equals(route.getString("group"))) continue;
                JSONObject card = tourCard(route);
                if (group == null) {
                    card.put("id", id).put("title", guidedTours.title(section)).remove("seen");
                    gallery.route(id, () -> startActivityForResult(intent(this, TOURS).putExtra("groupId", id), TOUR_CHILD));
                    cards.put(card);
                    break;
                }
                cards.put(card);
            }
        }
    }

    private void tourItinerary(JSONObject tour, JSONObject model, JSONArray cards, JSONArray rows) throws JSONException {
        String id = tour.getString("id");
        String selected = getIntent().getStringExtra("stopId");
        SharedPreferences journal = getSharedPreferences("museum-tours", MODE_PRIVATE);
        JSONArray stops = tour.getJSONArray("stops");
        model.put("title", guidedTours.title(tour)).put("itinerary", true)
                .put("scene", id);
        JSONObject card = tourCard(tour);
        cards.put(card);
        for (int i = 0; i < stops.length(); i++) {
            JSONObject stop = stops.getJSONObject(i);
            String key = stop.getString("id");
            JSONObject copy = guidedTours.narration(stop);
            JSONArray exhibits = stop.getJSONArray("exhibits");
            if (key.equals(selected)) {
                renderTourStop(model, stops, i, id, copy, exhibits);
                journal.edit().putBoolean(key, true).putString("last-" + id, key).apply();
                break;
            }
            JSONObject row = new JSONObject().put("id", key).put("title", copy.getString("title"))
                    .put("number", i + 1).put("seen", journal.getBoolean(key, false))
                    .put("art", gallery.image(art(ArchiveCatalogue.shelf(exhibits.getString(0)))));
            rows.put(row);
            gallery.route(key, () -> readStop(id, key, false));
        }
        model.put("last", journal.getString("last-" + id, ""))
                .put("resume", getString(R.string.museum_continue_reading));
    }

    private boolean showGuide() {
        return androidx.preference.PreferenceManager.getDefaultSharedPreferences(this).getBoolean("pref_museum_guide", true);
    }

    private void renderTourStop(JSONObject model, JSONArray stops, int i, String id,
                                JSONObject copy, JSONArray exhibits) throws JSONException {
        if (showGuide()) {
            int[] poses = {R.drawable.museum_guide_point_left, R.drawable.museum_guide_read,
                    R.drawable.museum_guide_welcome, R.drawable.museum_guide_think,
                    R.drawable.museum_guide_delighted, R.drawable.museum_guide_point_right};
            int pose = poses[i % poses.length];
            model.put("guide", gallery.image(pose))
                    .put("guideLeft", pose == R.drawable.museum_guide_welcome || pose == R.drawable.museum_guide_point_right);
        }
        model.put("step", i + 1).put("total", stops.length());
        model.put("reading", true).put("heading", copy.getString("title"))
                .put("narration", copy.getString("narration")).put("position", (i+1) + " / " + stops.length());
        JSONArray links = new JSONArray();
        for (int j = 0; j < exhibits.length(); j++) {
            String ref = exhibits.getString(j);
            for (JSONObject exhibit : catalogue.exhibits) if (ref.equals(exhibit.optString("id"))) {
                String target = "device-" + ref;
                links.put(new JSONObject().put("id", target).put("title", exhibit.getString("device"))
                        .put("art", gallery.image(art(ArchiveCatalogue.shelf(ref)))));
                gallery.route(target, () -> openExhibit(exhibit));
                break;
            }
        }
        model.put("devices", links);
        JSONArray sources = stops.getJSONObject(i).optJSONArray("sources");
        if (sources != null && sources.length() > 0) {
            model.put("sourcesLabel", catalogue.sourcesLabel);
            JSONObject stop = stops.getJSONObject(i);
            gallery.route("sources", () -> MuseumReferences.list(this, catalogue.museumLabels,
                    stop, -1, catalogue.museumLabels.optString("guideArt"),
                    url -> openWebSource(Uri.parse(url))).show());
        }
        if (i == stops.length() - 1) {
            model.put("returnLabel", getString(R.string.museum_return_home));
            gallery.route("return-museum", () -> {
                setResult(RETURN_TO_MUSEUM);
                finish();
            });
        }
        for (int step : new int[]{-1, 1}) {
            int n = i + step;
            if (n < 0 || n >= stops.length()) continue;
            JSONObject adjacent = stops.getJSONObject(n);
            String dest = adjacent.getString("id"), direction = step == 1 ? "next" : "previous";
            model.put(direction, guidedTours.narration(adjacent).getString("title"));
            gallery.route(direction, () -> readStop(id, dest, true));
        }
    }

    private void featuredTours(JSONObject model) throws JSONException {
        JSONArray slides = new JSONArray();
        for (JSONObject tour : guidedTours.featured(featureSeed)) {
            JSONObject card = tourCard(tour);
            String id = card.getString("id");
            gallery.route("feature-" + id, () -> featuredTour = id);
            slides.put(card);
        }
        model.put("slides", slides).put("featuredId", featuredTour);
    }

    private void populateGallery() throws org.json.JSONException {
        JSONObject data = new JSONObject().put("museum", getString(R.string.abyss_museum))
                .put("tours", getString(R.string.museum_tours))
                .put("hallsTitle", getString(R.string.museum_halls))
                .put("all", getString(R.string.library_all_generations)).put("month", getString(R.string.museum_featured));
        if (showGuide()) {
            data.put("guide", gallery.image(R.drawable.museum_reader_guide))
                    .put("guideLabel", getString(R.string.museum_guide_label))
                    .put("guideHint", getString(R.string.museum_guide_hint));
            gallery.route("guide", () -> new ru.playsoftware.j2meloader.ui.MenuAlertBuilder(this).setTitle(R.string.museum_guide_label)
                    .setMessage(R.string.museum_guide_hint).setPositiveButton(android.R.string.ok,null).show());
        }
        featuredTours(data);
        org.json.JSONArray halls = new org.json.JSONArray();
        for (Map.Entry<String,Integer> hall : HALL_NAMES.entrySet()) {
            String key = "hall-" + hall.getKey();
            halls.put(galleryItem(key, hall.getValue()).put("art", gallery.image(catalogue.hallArt(this, hall.getKey()))));
            gallery.route(key, () -> openPage(intent(this, EXHIBITS).putExtra("hall", hall.getKey())));
        }
        if (!catalogue.exhibits.isEmpty() && !rows.isEmpty()) {
            Row feature = rows.get(0);
            data.put("feature", new JSONObject().put("title",feature.title).put("detail",feature.detail).put("art", gallery.image(feature.art)));
            gallery.route("featured",feature.open);
        }
        org.json.JSONArray more = new org.json.JSONArray();
        gallery.route(HALLS, () -> museumTab(R.string.museum_halls));
        for (Row row : rows) {
            if (row == rows.get(0) && data.has("feature")) continue;
            if (row.title.equals(getString(R.string.museum_halls)) || row.title.equals(getString(R.string.abyss_archive))
                    || row.title.equals(getString(R.string.museum_tours))) continue;
            String key = "more-" + more.length();
            gallery.route(key, row.open);
            more.put(new JSONObject().put("id",key).put("title",row.title));
        }
        gallery.show(data.put("halls",halls).put("more",more));
    }

    private void exhibit(JSONObject exhibit) {
        int shelf = ArchiveCatalogue.shelf(exhibit.optString("id"));
        if (shelf == 0) return;
        String year = exhibit.optString("year");
        String line = catalogue.periods.optString(year, year) + " · " + exhibit.optString("maker")
                + " · " + catalogue.countries.optString(exhibit.optString("country")) + " · " + LibraryQuery.PLATFORMS[shelf];
        if (TOUR.equals(page) && visited(exhibit.optString("id"))) line += " · " + getString(R.string.museum_visited);
        add(exhibit.optString("device"), line, art(shelf), () -> openExhibit(exhibit));
    }

    private boolean visited(String id) {
        return getSharedPreferences("museum-journal", MODE_PRIVATE).contains(id);
    }

    private int materialArt(JSONObject record) {
        int shelf = MuseumContent.shelf(record.optString("id"));
        return shelf > 0 ? art(shelf) : R.drawable.ic_modern_museum;
    }

    private int materialAction(JSONObject record) {
        return ArchiveCatalogue.shelf(record.optString("id")) > 0 ? R.string.museum_read_note : R.string.museum_open_action;
    }

    private void openMaterial(JSONObject record) {
        String id = record.optString("id");
        if (id.startsWith("tour-")) {
            startActivityForResult(intent(this, TOUR).putExtra("routeId", id), TOUR_CHILD);
        } else {
            for (JSONObject exhibit : catalogue.exhibits) {
                if (MuseumContent.shelf(id) == ArchiveCatalogue.shelf(exhibit.optString("id"))) {
                    openExhibit(exhibit, ArchiveCatalogue.shelf(id) > 0, id.startsWith("photo-"));
                    return;
                }
            }
        }
    }

    private void openExhibit(JSONObject exhibit) { openExhibit(exhibit, false, false); }

    private void openExhibit(JSONObject exhibit, boolean focusNote, boolean focusPhoto) {
        String id = exhibit.optString("id");
        int shelf = ArchiveCatalogue.shelf(id);
        getSharedPreferences("museum-journal", MODE_PRIVATE).edit().putLong(id, System.currentTimeMillis()).apply();
        Intent detail = new Intent(this, PlatformHistoryActivity.class)
                .putExtra("shelf", shelf).putExtra("art", art(shelf)).putExtra("fullExhibit", true).putExtra("focusPhoto", focusPhoto).putExtra("focusNote", focusNote).putExtra("museumGames",
                        catalogue.games.stream().anyMatch(g -> g.optInt("platform") == shelf));
        if (museumNavigation) detail.putExtra(MUSEUM_TAB, activeTab);
        startActivityForResult(detail, 1);
    }

    @Override protected void onRestart() {
        super.onRestart();
        // The Downloads activity can install a handheld game while its edition and list
        // are stopped. Only the activity hosting the installer gets the fragment result.
        if (GAMES.equals(page) || DOWNLOADS.equals(page)) readExternal();
    }

    private Button updateButton(int title, boolean primary) {
        Button button = new Button(this);
        button.setText(title);
        if (modern) {
            new ModernPopup(this).action(button, primary);
            button.setAllCaps(false);
            button.setMinHeight(dp(48));
            button.setPadding(dp(12), dp(6), dp(12), dp(6));
        }
        return button;
    }

    private void renderUpdates() {
        SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        ArchiveUpdates.Check check = updateRoute(prefs);
        boolean compatible = check != ArchiveUpdates.Check.OTHER_EDITION;
        boolean idle = !preparing && requestedUpdate == null;
        updateChannel.setEnabled(idle);
        checkUpdates.setEnabled(compatible && idle);
        if (modern) checkUpdates.setAlpha(checkUpdates.isEnabled() ? 1f : .5f);
        if (testerFeed != null) {
            testerFeed.setVisibility(tester ? View.VISIBLE : View.GONE);
            testerFeed.setEnabled(idle);
        }
        dailyCheck.setEnabled(dailyCheck.isChecked() || (compatible && check != ArchiveUpdates.Check.NEEDS_ADDRESS));
        refreshNotificationSettings();
        String version = getString(R.string.archive_installed_version, ru.playsoftware.j2meloader.BuildConfig.VERSION_NAME);
        if (!compatible || check == ArchiveUpdates.Check.NEEDS_ADDRESS) {
            updateStatus.setText(version);
            empty.setText(compatible ? getString(R.string.archive_tester_address_needed) :
                    getString(R.string.archive_choose_channel, getString(ArchiveUpdates.testerBuild(this)
                            ? R.string.archive_tester : R.string.archive_public)));
            return;
        }
        long last = prefs.getLong(check.timeKey, 0);
        if (last != 0 && last != loadedCheck) {
            // Also catch a completion during initial loading or while another channel was selected.
            readCheckedOffers();
            last = tester ? 0 : loadedCheck;
        }
        String checked = last == 0 ? "" : getString(R.string.archive_checked_at,
                java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(new Date(last)));
        updateStatus.setText(version + (checkFailed ? "\n" + getString(R.string.archive_check_failed) :
                checked.isEmpty() ? "" : "\n" + checked));
        if (tester && last == 0) {
            empty.setText(R.string.archive_refresh);
            return;
        }
        try {
            long current = getPackageManager().getPackageInfo(getPackageName(), 0).getLongVersionCode();
            boolean installed = false;
            for (JSONObject update : catalogue.updates) {
                if (last != 0 && !checkFailed && update.optLong("versionCode") == current
                        && ArchiveUpdates.matches(this, update)) installed = true;
                if (!ArchiveUpdates.available(this, update, tester, current)) continue;
                add(update.optString("version"), update.optString("abi") + " · "
                        + android.text.format.Formatter.formatFileSize(this, update.optLong("size")), R.drawable.ic_theme_download,
                        () -> updateDialog(update));
            }
            empty.setText(installed ? R.string.archive_version_current :
                    last == 0 ? R.string.archive_refresh : R.string.archive_no_update);
        } catch (android.content.pm.PackageManager.NameNotFoundException e) { fail(e); }
    }

    private ArchiveUpdates.Check updateRoute(SharedPreferences prefs) {
        return ArchiveUpdates.checkFor(true, ArchiveUpdates.testerBuild(this),
                tester, prefs.getString("testerFeedUrl", ""));
    }

    private void readCheckedOffers() {
        if (!foreground || catalogue == null || preparing || isFinishing() || isDestroyed()) return;
        SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        ArchiveUpdates.Check check = updateRoute(prefs);
        if (check == ArchiveUpdates.Check.OTHER_EDITION) return;
        long checked = check == ArchiveUpdates.Check.NEEDS_ADDRESS ? 0 : prefs.getLong(check.timeKey, 0);
        if (checked == loadedCheck) return;
        if (checked == 0) {
            // The tester address was changed or cleared, possibly while we were away.
            loadedCheck = 0;
            checkFailed = false;
            render();
            return;
        }
        if (readingOffers) return;
        ArchiveCatalogue source = catalogue;
        readingOffers = true;
        worker.execute(() -> {
            List<JSONObject> offers = source.cachedUpdates(this, check == ArchiveUpdates.Check.TESTER);
            runOnUiThread(() -> {
                readingOffers = false;
                if (!foreground || preparing || isFinishing() || isDestroyed() || source != catalogue) return;
                if (check != updateRoute(prefs) || checked != prefs.getLong(check.timeKey, 0)) {
                    readCheckedOffers();
                    return;
                }
                if (offers == null) return;
                catalogue.updates.clear();
                catalogue.updates.addAll(offers);
                loadedCheck = checked;
                checkFailed = false;
                // A first offer arriving in the background must not take focus from a control.
                initialListFocus = false;
                render();
            });
        });
    }

    private void refreshNotificationSettings() {
        if (notificationSettings != null) notificationSettings.setVisibility(
                dailyCheck.isEnabled() && dailyCheck.isChecked()
                        && !UpdateNotification.allowed(this) ? View.VISIBLE : View.GONE);
    }

    @Override protected void onResume() {
        super.onResume();
        refreshNotificationSettings();
        if (guidedTours != null && museumRevision != MuseumContent.revision(this)) {
            // A download completed while this route was behind the Archive.
            recreate();
            return;
        }
        if (TOUR.equals(page) || TOURS.equals(page) || JOURNAL.equals(page) || MATERIALS.equals(page)) render();
    }

    private String resourceStatus(String policy) {
        switch (policy) {
            case "none": return getString(R.string.platform_no_system);
            case "bundled": return getString(R.string.resource_bundled);
            case "manual": return getString(R.string.resource_manual);
            case "conditional": return getString(R.string.resource_conditional);
            case "companion": return getString(R.string.resource_companion);
            default: return getString(R.string.resource_unresolved);
        }
    }

    private void showResource(String[] resource, int shelf, boolean available) {
        if (preparing) return;
        preparing = true;
        render();
        worker.execute(() -> {
            try {
                List<ArchiveSystemFile> inspected = new ArrayList<>();
                StringBuilder detail = new StringBuilder(resource[3]);
                for (JSONObject descriptor : catalogue.systems) {
                    if (descriptor.getInt("platform") != shelf) continue;
                    ArchiveSystemFile status = ArchiveSystemFile.inspect(getAssets(),
                            io.github.eriark.abyssme.storage.StoragePaths.library(this), descriptor);
                    inspected.add(status);
                    detail.append("\n\n").append(status.filename).append("\n")
                            .append(getString(status.bundled ? R.string.resource_verified : R.string.resource_unavailable));
                    switch (status.override) {
                        case ABSENT: break;
                        case PRESENT: detail.append("\n").append(getString(R.string.resource_override)); break;
                        case VALID_FORMAT: detail.append("\n").append(getString(R.string.resource_override_valid)); break;
                        case INVALID_FORMAT: detail.append("\n").append(getString(R.string.resource_override_invalid)); break;
                        case UNREADABLE: detail.append("\n").append(getString(R.string.resource_override_unreadable)); break;
                    }
                    detail.append("\n").append(descriptor.getString("license")).append("\n").append(descriptor.getString("source"));
                }
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    preparing = false;
                    render();
                    resourceDialog(resource, shelf, available, inspected, detail.toString());
                });
            } catch (Exception e) { runOnUiThread(() -> { preparing = false; render(); fail(e); }); }
        });
    }

    private void resourceDialog(String[] resource, int shelf, boolean available,
                                List<ArchiveSystemFile> inspected, String detail) {
        ArchiveSystemFile.Selection selection = ArchiveSystemFile.selection(inspected);
        String message;
        int action = R.string.change;
        if (!available) message = getString(R.string.archive_engine_unavailable);
        else if (selection.problem != null) {
            message = getString(R.string.resource_choose_replacement, selection.problem.filename);
            action = R.string.resource_choose_file;
        } else if (selection.summary != 0) {
            message = getString(selection.summary);
        } else {
            int hint = AppsListFragment.systemFilesHint(shelf);
            boolean manual = "manual".equals(resource[2]) || "companion".equals(resource[2]);
            message = manual && hint != R.string.platform_no_system ? getString(hint) : resourceStatus(resource[2]);
            if (manual) action = R.string.resource_choose_file;
        }
        AlertDialog.Builder card = new ru.playsoftware.j2meloader.ui.MenuAlertBuilder(this).setTitle(resource[1]).setMessage(message)
                .setPositiveButton(R.string.close, null)
                .setNeutralButton(R.string.native_queue_details, (d,w) -> new ru.playsoftware.j2meloader.ui.MenuAlertBuilder(this)
                        .setTitle(resource[1]).setMessage(detail).setPositiveButton(R.string.close, null).show());
        if (available && AppsListFragment.hasSystemInstaller(shelf)) {
            card.setNegativeButton(action, (d,w) -> {
                setResult(RESULT_OK, new Intent().putExtra("systemShelf", shelf));
                finish();
            });
        }
        card.show();
    }

    private File updateFolder(JSONObject update) {
        return new File(getFilesDir(), "archive/updates/" + update.optString("sha256"));
    }

    private void updateDialog(JSONObject update) {
        if (preparing || requestedUpdate != null) return;
        File folder = updateFolder(update);
        boolean downloaded = new File(folder, "update.apk").isFile();
        boolean partial = new File(folder, "update.apk.part").length() > 0;
        new ru.playsoftware.j2meloader.ui.MenuAlertBuilder(this).setTitle(update.optString("version"))
                .setMessage(update.optString("abi") + " · " + android.text.format.Formatter.formatFileSize(this, update.optLong("size")))
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.archive_notes, (d,w) -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(update.optString("notes")))))
                .setPositiveButton(downloaded ? R.string.install : partial ? R.string.archive_resume : R.string.archive_download,
                        (d,w) -> {
                            if (downloaded) {
                                requestedUpdate = update.optString("sha256");
                                continueUpdateInstall();
                            } else enqueue(update, true);
                        }).show();
    }

    private void addNetworkSetting(LinearLayout parent) {
        CheckBox wifi = new CheckBox(this);
        wifi.setText(R.string.archive_unmetered);
        wifi.setChecked(getPreferences(MODE_PRIVATE).getBoolean("unmetered", true));
        wifi.setOnCheckedChangeListener((button, checked) -> {
            getPreferences(MODE_PRIVATE).edit().putBoolean("unmetered", checked).apply();
            downloads.networkChanged();
            ArchiveSyncJob.configure(this, getPreferences(MODE_PRIVATE));
        });
        parent.addView(wifi);
        networkSetting = wifi;
    }

    private void openDownloads() {
        awaitingDownload = null;
        openPage(intent(this, DOWNLOADS));
    }

    private void enqueue(JSONObject record, boolean update) {
        ArchiveDownloads.Item item = downloads.enqueue(record, update ? ArchiveDownloads.Kind.UPDATE : ArchiveDownloads.Kind.GAME);
        if (!DOWNLOADS.equals(page) && (update ? item.state != ArchiveDownloads.State.READY : !catalogue.bundled(record))) {
            awaitingDownload = null;
            openPage(intent(this, DOWNLOADS).putExtra("queuedInstall", item.key));
            return;
        }
        awaitingDownload = item.key;
        downloadsChanged();
    }

    private String downloadStatus(ArchiveDownloads.Item item) {
        int label;
        switch (item.state) {
            case RUNNING: label = R.string.download_active; break;
            case WAITING: label = R.string.download_waiting; break;
            case PAUSED: label = R.string.download_paused; break;
            case FAILED: label = R.string.download_failed; break;
            case READY: label = R.string.download_ready; break;
            case REMOVING: label = R.string.system_remove; break;
            default: label = R.string.download_queued;
        }
        String size = android.text.format.Formatter.formatShortFileSize(this, item.size);
        if (item.done > 0 && item.done < item.size) size =
                android.text.format.Formatter.formatShortFileSize(this, item.done) + " / " + size;
        return getString(label) + " · " + size;
    }

    private void downloadDialog(ArchiveDownloads.Item item) {
        String status = downloadStatus(item);
        AlertDialog.Builder dialog = new ru.playsoftware.j2meloader.ui.MenuAlertBuilder(this).setTitle(item.title)
                .setMessage(item.state == ArchiveDownloads.State.FAILED && item.error != null ? status + "\n" + item.error : status)
                .setNegativeButton(android.R.string.cancel, null);
        if (item.state != ArchiveDownloads.State.REMOVING)
            dialog.setNeutralButton(R.string.download_remove, (d,w) -> downloads.remove(item));
        switch (item.state) {
            case QUEUED: case WAITING: case RUNNING:
                dialog.setPositiveButton(R.string.archive_pause, (d,w) -> downloads.pause(item)); break;
            case PAUSED: case FAILED:
                dialog.setPositiveButton(item.state == ArchiveDownloads.State.FAILED ? R.string.system_retry : R.string.native_resume,
                        (d,w) -> downloads.resume(item)); break;
            case READY:
                JSONObject record = ArchiveDownloads.record(catalogue, item);
                if (record == null) break;
                if (item.kind == ArchiveDownloads.Kind.UPDATE) {
                    if (record.optLong("versionCode") > ru.playsoftware.j2meloader.BuildConfig.VERSION_CODE
                            && "fdroid".equals(ru.playsoftware.j2meloader.BuildConfig.FLAVOR))
                        dialog.setPositiveButton(R.string.install, (d,w) -> {
                            requestedUpdate = item.digest;
                            continueUpdateInstall();
                        });
                } else if (item.kind == ArchiveDownloads.Kind.EXHIBIT) {
                    dialog.setPositiveButton(materialAction(record), (d,w) -> openMaterial(record));
                } else if (installed != null && external != null && LibraryNavigation.available(record.optInt("platform"))) {
                    dialog.setPositiveButton(gameActionLabel(ownedGame(record)), (d,w) -> gameAction(record));
                }
                break;
        }
        dialog.show();
    }

    private void downloadsChanged() {
        if (!foreground || catalogue == null || isFinishing() || isDestroyed()) return;
        if (DOWNLOADS.equals(page) || MATERIALS.equals(page)) render();
        if (awaitingDownload == null || getSupportFragmentManager().isStateSaved()) return;
        ArchiveDownloads.Item item = downloads.find(awaitingDownload);
        if (item == null || item.state == ArchiveDownloads.State.REMOVING || item.state == ArchiveDownloads.State.PAUSED) {
            awaitingDownload = null;
        } else if (item.state == ArchiveDownloads.State.FAILED) {
            awaitingDownload = null;
            fail(new IOException(item.error));
        } else if (item.state == ArchiveDownloads.State.READY && !preparing) {
            if (item.kind == ArchiveDownloads.Kind.UPDATE) {
                awaitingDownload = null;
                requestedUpdate = item.digest;
                continueUpdateInstall();
            } else {
                JSONObject game = ArchiveDownloads.record(catalogue, item);
                if (game == null) { awaitingDownload = null; fail(new IOException(getString(R.string.download_unavailable))); }
                else verifyGame(game, item);
            }
        }
    }

    /** Only the digest survives Android settings or activity recreation. Resolve it against the signed feed again. */
    private void continueUpdateInstall() {
        if (!foreground || catalogue == null || requestedUpdate == null || waitingForPermission
                || checkingInstaller || isFinishing() || isDestroyed()) return;
        if (verifiedInstaller != null) {
            Intent installer = verifiedInstaller;
            verifiedInstaller = null;
            try {
                if (getPackageManager().canRequestPackageInstalls()) {
                    requestedUpdate = null;
                    startActivity(installer);
                } else {
                    waitingForPermission = true;
                    Toast.makeText(this, R.string.archive_install_permission, Toast.LENGTH_LONG).show();
                    startActivityForResult(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + getPackageName())), INSTALL_PERMISSION);
                }
            } catch (android.content.ActivityNotFoundException | SecurityException e) {
                waitingForPermission = false;
                requestedUpdate = null;
                fail(e);
            }
            return;
        }
        String digest = requestedUpdate;
        checkingInstaller = true;
        render();
        worker.execute(() -> {
            try {
                JSONObject record = catalogue.currentUpdate(this, digest);
                if (record == null) throw new IOException(getString(R.string.archive_no_update));
                File file = new File(updateFolder(record), "update.apk");
                Intent installer = ArchiveUpdates.installer(this, record, file);
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing()) return;
                    checkingInstaller = false;
                    verifiedInstaller = installer;
                    render();
                    continueUpdateInstall();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing()) return;
                    checkingInstaller = false;
                    requestedUpdate = null;
                    render();
                    fail(e);
                });
            }
        });
    }

    private void testerFeedDialog(boolean checkAfterSave) {
        SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        EditText address = new EditText(this);
        address.setSingleLine(true);
        address.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        address.setHint("https://…");
        address.setText(prefs.getString("testerFeedUrl", ""));
        AlertDialog dialog = new ru.playsoftware.j2meloader.ui.MenuAlertBuilder(this).setTitle(R.string.archive_tester_feed)
                .setView(address).setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(checkAfterSave ? R.string.archive_check_now : android.R.string.ok,null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String value = address.getText().toString().trim();
            if ((checkAfterSave || !value.isEmpty()) && !ArchiveUpdates.validAddress(value)) {
                address.setError("https://…");
                return;
            }
            if (ArchiveUpdates.saveTesterAddress(prefs, value)) checkFailed = false;
            dialog.dismiss();
            if (checkAfterSave) refresh();
            else render();
        });
    }

    private void refresh() {
        if (preparing) return;
        SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        String endpoint = prefs.getString("testerFeedUrl", "");
        ArchiveUpdates.Check check = ArchiveUpdates.checkFor(UPDATES.equals(page), ArchiveUpdates.testerBuild(this), tester, endpoint);
        if (check == ArchiveUpdates.Check.OTHER_EDITION) return;
        if (check == ArchiveUpdates.Check.NEEDS_ADDRESS) { testerFeedDialog(true); return; }
        boolean privateCheck = check == ArchiveUpdates.Check.TESTER;
        preparing = true;
        render();
        worker.execute(() -> {
            try {
                boolean changed = privateCheck ? ArchiveFeed.tester(this).refresh(new java.net.URL(endpoint)) : catalogue.feed.refresh();
                long beforeLoad = prefs.getLong(check.timeKey, 0);
                ArchiveCatalogue updated = new ArchiveCatalogue(this);
                boolean relevant;
                long checked;
                // A job that finished during loading may have saved newer offers.
                // In that case let the page read just those offers again.
                synchronized (ArchiveUpdates.class) {
                    boolean current = beforeLoad == prefs.getLong(check.timeKey, 0);
                    relevant = !privateCheck || ArchiveUpdates.recordTesterCheck(prefs, endpoint);
                    if (!privateCheck) ArchiveUpdates.recordPublicCheck(prefs);
                    checked = current && relevant ? prefs.getLong(check.timeKey, 0) : 0;
                }
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    checkFailed = false;
                    loadedCheck = checked;
                    catalogue = updated;
                    preparing = false;
                    render();
                    if (relevant) Toast.makeText(this, changed ? R.string.archive_refreshed : R.string.archive_current, Toast.LENGTH_SHORT).show();
                });
            } catch (Exception e) {
                if (privateCheck) android.util.Log.w("Archive", "Tester catalogue check failed");
                else android.util.Log.w("Archive", "Catalogue check failed", e);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    preparing = false;
                    checkFailed = true;
                    render();
                    if (!UPDATES.equals(page)) Toast.makeText(this, R.string.archive_check_failed, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void addExhibitGames() {
        empty.setText(query.isEmpty() ? R.string.library_no_games : R.string.museum_no_match);
        if (installed == null || external == null) return;
        Set<AppItem> catalogued = new HashSet<>();
        for (JSONObject game : catalogue.games) catalogued.add(ownedGame(game));
        for (List<AppItem> items : Arrays.asList(installed, external)) for (AppItem item : items) {
            if (LibraryQuery.platform(item) == shelfFilter && !catalogued.contains(item)
                    && GameShortcuts.launchable(this, item, shelfFilter)) {
                GameGenres index = GameGenres.get(this);
                Set<String> tags = index.tags(item);
                String detail = LibraryQuery.PLATFORMS[shelfFilter] + " · " + getString(R.string.play);
                if (index.matches(tags, genres) && (matchesQuery(item.getTitle()+" "+detail+" "+item.getAuthor())
                        || index.search(tags,GameGenres.fold(query))))
                    rows.add(new Row(item.getTitle(),detail,art(shelfFilter),()->playOwned(item)));
            }
        }
    }

    private void readExternal() {
        if (catalogue == null) return;
        external = null;
        Set<Integer> platforms = new HashSet<>();
        if (getIntent().getBooleanExtra("fromExhibit", false) && LibraryNavigation.usesExternalLibrary(shelfFilter))
            platforms.add(shelfFilter);
        for (JSONObject game : catalogue.games) {
            int shelf = game.optInt("platform");
            if (!LibraryNavigation.usesExternalLibrary(shelf)) continue;
            // Only scan shelves represented in Downloads, including in-flight installs.
            if (DOWNLOADS.equals(page) && downloads.find("game:" + game.optString("sha256")) == null) continue;
            platforms.add(shelf);
        }
        worker.execute(() -> {
            List<AppItem> items = new ArrayList<>();
            try {
                for (int shelf : platforms) items.addAll(ExternalLibrary.readPlatform(this, shelf));
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) { external = items; indexGames(); render(); }
                });
            } catch (Exception e) { runOnUiThread(() -> fail(e)); }
        });
    }

    private void indexGames() {
        ownedGames.clear();
        if (installed == null || external == null) return;
        for (List<AppItem> source : Arrays.asList(installed, external)) for (AppItem item : source) {
            String hash = item.getSourceHash();
            if (hash == null || hash.isEmpty()) continue;
            int shelf = LibraryQuery.platform(item);
            if (GameShortcuts.launchable(this, item, shelf)) ownedGames.putIfAbsent(shelf + "/" + hash, item);
        }
    }

    private AppItem ownedGame(JSONObject game) {
        return ownedGames.get(game.optInt("platform") + "/" + game.optString("sha256"));
    }

    static int gameArtwork(Context context, JSONObject game, int shelf) {
        switch (game.optString("id")) {
            case "agneay.lost-keep": return R.drawable.archive_lost_keep;
            case "abyssme.sky-drop": return R.drawable.archive_sky_drop;
            case "abyssme.step-tower": return R.drawable.archive_step_tower;
            case "abyssme.lamp-grid": return R.drawable.archive_lamp_grid;
            case "abyssme.moon-vault": return R.drawable.archive_moon_vault;
            case "abyssme.prism-pass": return R.drawable.archive_prism_pass;
            case "abyssme.petal-pairs": return R.drawable.archive_petal_pairs;
            case "abyssme.tide-lock": return R.drawable.archive_tide_lock;
            case "abyssme.sun-dial": return R.drawable.archive_sun_dial;
            case "makerclass.picoracer": return R.drawable.archive_picoracer;
            case "makerclass.picowing": return R.drawable.archive_picowing;
            case "tinycircuits.annelid": return R.drawable.archive_annelid;
            case "abyssme.beacon-run": return R.drawable.archive_beacon_run;
            case "agneay.retro-snake": return R.drawable.archive_retro_snake;
            case "netpress.sudoku-j2me": return R.drawable.archive_sudoku;
            case "abyssme.pocket-lights": return R.drawable.archive_pocket_lights;
            case "beepydev.donut-clicker": return R.drawable.archive_donut;
            default: return PlatformGridView.stickerResource(context, shelf);
        }
    }

    private void openWebSource(Uri source) {
        if (!("https".equals(source.getScheme()) || "http".equals(source.getScheme()))
                || source.getHost() == null || source.getUserInfo() != null) return;
        try { startActivity(new Intent(Intent.ACTION_VIEW, source)); }
        catch (android.content.ActivityNotFoundException e) { fail(e); }
    }

    private void selectEditionFrame(int index) {
        editionFrame = index;
        closeFrame.setEnabled(index >= 0);
        gallery.evaluateJavascript("showFrame(" + index + ")", null);
    }

    private void renderEdition() throws JSONException {
        for (JSONObject game : catalogue.games) {
            if (!edition.equals(game.optString("id"))) continue;
            int shelf = game.getInt("platform");
            boolean available = LibraryNavigation.available(shelf);
            boolean ready = installed != null && external != null && !preparing && available;
            JSONObject model = new JSONObject().put("title", game.getString("title"))
                    .put("platform", LibraryQuery.PLATFORMS[shelf]).put("version", game.getString("version"))
                    .put("author", game.getString("author")).put("license", game.getString("license"))
                    .put("cover", gallery.cover(game)).put("art", gallery.image(gameArtwork(this, game, shelf))).put("notice", game.getString("notice"))
                    .put("size", android.text.format.Formatter.formatShortFileSize(this, game.getLong("size")))
                    .put("ready", ready).put("available", available)
                    .put("action", getString(!available ? R.string.archive_engine_unavailable :
                            gameActionLabel(ownedGame(game))))
                    .put("licenseLabel", getString(R.string.archive_license));
            GameGenres genreIndex = GameGenres.get(this);
            JSONArray links = new JSONArray();
            for (String id : genreIndex.tags(game,ownedGame(game))) {
                links.put(new JSONObject().put("id",id).put("name",genreIndex.names.get(id)));
                gallery.route("genre-"+id, () -> openPage(intent(this,GAMES).putExtra("genre",id)));
            }
            model.put("genres",links);
            JSONArray frames = gallery.editionFrames(game);
            if (editionFrame >= frames.length()) editionFrame = -1;
            closeFrame.setEnabled(editionFrame >= 0);
            model.put("frames", frames).put("frame", editionFrame)
                    .put("galleryLabel", getString(R.string.library_gallery)).put("close", getString(R.string.close));
            for (int i = 0; i < frames.length(); i++) {
                final int index = i;
                gallery.route("frame-" + i, () -> selectEditionFrame(index));
            }
            gallery.route("close-frame", () -> selectEditionFrame(-1));
            String exhibitId = PlatformHistoryActivity.cardId(shelf);
            for (JSONObject record : catalogue.exhibits) {
                if (record.optString("id").equals(exhibitId)) {
                    model.put("device", record.getString("device"));
                    gallery.route("device", () -> openExhibit(record));
                    break;
                }
            }
            model.put("description", editionDescription(game));
            Uri source = Uri.parse(game.optString("source"));
            if ("https".equals(source.getScheme()) && source.getHost() != null && source.getUserInfo() == null) {
                model.put("source", catalogue.sourcesLabel);
                gallery.route("source", () -> showEditionSources(game));
            }
            gallery.route("game-action", () -> {
                if (foreground && !preparing && installed != null && external != null && available) gameAction(game);
            });
            gallery.show(model);
            return;
        }
        finish();
    }

    private String editionDescription(JSONObject game) {
        JSONObject prose = game.optJSONObject("description");
        return prose == null ? "" : prose.optString(PlatformHistoryActivity.language(this, prose), prose.optString("en"));
    }

    private void showEditionSources(JSONObject game) {
        String credits = game.optString("author") + " · " + game.optString("license");
        String medium = catalogue.museumLabels.optString(game.optString("imageCredit"));
        if (!medium.isEmpty()) credits += "\n" + medium;
        if (game.has("imageAttribution")) credits += "\n" + game.optString("imageAttribution");
        MuseumReferences.list(this, catalogue.museumLabels, game, -1, credits,
                url -> openWebSource(Uri.parse(url))).show();
    }

    private void showGame(JSONObject game) {
        if (modern) {
            openPage(intent(this, GAMES).putExtra("edition", game.optString("id")));
            return;
        }
        if (installed == null || external == null || preparing) return;
        boolean available = LibraryNavigation.available(game.optInt("platform"));
        AppItem owned = ownedGame(game);
        String description = editionDescription(game);
        AlertDialog.Builder dialog = new ru.playsoftware.j2meloader.ui.MenuAlertBuilder(this).setTitle(game.optString("title"))
                .setMessage(LibraryQuery.PLATFORMS[game.optInt("platform")] + " · " + game.optString("version")
                        + "\n" + game.optString("author") + " · " + game.optString("license") + " · "
                        + android.text.format.Formatter.formatShortFileSize(this, game.optLong("size"))
                        + "\n" + GameGenres.get(this).labels(GameGenres.get(this).tags(game,owned))
                        + (description.isEmpty() ? "" : "\n\n" + description)
                        + (available ? "" : "\n\n" + getString(R.string.archive_engine_unavailable)))
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.archive_license, (d,w) -> {
                    try {
                        String license = game.getString("notice");
                        new ru.playsoftware.j2meloader.ui.MenuAlertBuilder(this).setTitle(game.optString("license")).setMessage(license + "\n" + game.optString("source"))
                                .setNeutralButton(catalogue.sourcesLabel, (inner, which) -> showEditionSources(game))
                                .setPositiveButton(android.R.string.ok, null).show();
                    } catch (Exception e) { fail(e); }
                });
        if (available) dialog.setPositiveButton(gameActionLabel(owned), (d,w) -> gameAction(game));
        dialog.show();
    }

    private void gameAction(JSONObject game) {
        AppItem owned = ownedGame(game);
        if (owned == null) enqueue(game, false);
        else playOwned(owned);
    }

    private int gameActionLabel(AppItem item) {
        return item == null ? R.string.install : SetupDialog.playLabel(this, item, R.string.play);
    }

    private void playOwned(AppItem owned) {
        playOwned(this, repository, owned);
    }

    static void playOwned(AppCompatActivity host, AppRepository repository, AppItem owned) {
        if (owned instanceof ExternalLibrary.Item) ((ExternalLibrary.Item) owned).launch(host, false);
        else {
            repository.recordLaunch(owned);
            Config.startApp(host, owned.getTitle(), owned.getPathExt(), false);
        }
    }

    static File verifiedFile(Context host, ArchiveDownloads downloads, ArchiveDownloads.Item item) throws IOException {
        File file = item.file(host);
        if (!file.isFile() || file.length() != item.size ||
                !item.digest.equals(ru.playsoftware.j2meloader.catalog.SourceIdentity.sha256(file))) {
            downloads.invalidate(item);
            throw new IOException(host.getString(R.string.archive_download_again));
        }
        return file;
    }

    private void verifyGame(JSONObject game, ArchiveDownloads.Item item) {
        pendingRecord = game;
        preparing = true;
        render();
        worker.execute(() -> {
            try {
                File file = verifiedFile(this, downloads, item);
                runOnUiThread(() -> {
                    preparing = false;
                    if (isFinishing() || isDestroyed()) return;
                    render();
                    prepared = file;
                    handOffPrepared();
                });
            } catch (Exception e) { runOnUiThread(() -> { awaitingDownload = null; preparing = false; render(); fail(e); }); }
        });
    }

    @Override protected void onPostResume() {
        super.onPostResume();
        foreground = true;
        if (checkObserver != null) {
            getPreferences(MODE_PRIVATE).registerOnSharedPreferenceChangeListener(checkObserver);
            readCheckedOffers();
        }
        if (networkSetting != null) networkSetting.setChecked(getPreferences(MODE_PRIVATE).getBoolean("unmetered", true));
        if (downloads != null) downloads.observe(downloadObserver);
        continueUpdateInstall();
        handOffPrepared();
        downloadsChanged();
    }

    @Override protected void onPause() {
        foreground = false;
        if (checkObserver != null)
            getPreferences(MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(checkObserver);
        if (downloads != null) downloads.detach(downloadObserver);
        super.onPause();
    }

    private void handOffPrepared() {
        if (prepared == null || getSupportFragmentManager().isStateSaved() || !getLifecycle().getCurrentState()
                .isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) return;
        File file = prepared;
        prepared = null;
        awaitingDownload = null;
        AdditionalGames.install(this, getSupportFragmentManager(), Uri.fromFile(file), false, false, pendingRecord.optInt("platform"));
    }

    private void link(int name, String page, int art) {
        add(getString(name), "", art, () -> startActivityForResult(intent(this, page), 1));
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == TOUR_CHILD && result == RETURN_TO_MUSEUM) {
            if (!MUSEUM.equals(page)) {
                setResult(RETURN_TO_MUSEUM);
                finish();
            }
            return;
        }
        if (request == INSTALL_PERMISSION && waitingForPermission) {
            waitingForPermission = false;
            if (!getPackageManager().canRequestPackageInstalls()) {
                requestedUpdate = null;
                Toast.makeText(this, R.string.archive_install_later, Toast.LENGTH_SHORT).show();
            }
            render();
            continueUpdateInstall();
        }
        if ((request == 1 || request == TOUR_CHILD) && result == RESULT_OK && data != null && data.hasExtra(DESTINATION)) {
            int destination = data.getIntExtra(DESTINATION, 0);
            if (museumNavigation) museumTab(destination);
            else navigate(destination);
            return;
        }
        if (request == 1 && result == RESULT_OK && data != null && data.hasExtra("systemShelf")) {
            setResult(result, data);
            finish();
        }
    }
    private final ru.playsoftware.j2meloader.ui.EdgeBackGesture edgeBack = new ru.playsoftware.j2meloader.ui.EdgeBackGesture();
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        android.view.MotionEvent cancel = modern ? edgeBack.cancelIfBack(event, getWindow().getDecorView()) : null;
        if (cancel == null) return super.dispatchTouchEvent(event);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();
        getOnBackPressedDispatcher().onBackPressed();
        return true;
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putStringArrayList("genres",new ArrayList<>(genres));
        out.putLong("featureSeed", featureSeed);
        out.putString("featuredTour", featuredTour);
        if (gallery != null) gallery.save(out);
        if (edition != null) out.putInt("editionFrame", editionFrame);
        if (list != null) {
            out.putString("search", query);
            out.putString("awaitingDownload", awaitingDownload);
            out.putString("requestedUpdate", requestedUpdate);
            out.putBoolean("waitingForPermission", waitingForPermission);
            out.putInt("row", list.getFirstVisiblePosition());
            View first = list.getChildAt(0);
            out.putInt("top", first == null ? 0 : first.getTop());
        }
    }
    @Override protected void onDestroy() {
        if (gallery != null) { root.removeView(gallery); gallery.destroy(); }
        worker.shutdownNow();
        super.onDestroy();
    }
    private final MuseumModeKeys modeKeys = new MuseumModeKeys(this);

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (!focus) modeKeys.reset();
    }

    @Override public boolean dispatchGenericMotionEvent(android.view.MotionEvent event) {
        if (modern) modeKeys.motion(event, MUSEUM.equals(page));
        return super.dispatchGenericMotionEvent(event);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int button = event.getKeyCode();
        if (modern && modeKeys.key(event, MUSEUM.equals(page))) return true;
        // After a touch launch the full-screen root can own focus. Android
        // cannot find a directionally adjacent child from those bounds.
        if (modern && UPDATES.equals(page) && (root.isFocused() || getCurrentFocus() == null)
                && event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0
                && (button == KeyEvent.KEYCODE_DPAD_UP || button == KeyEvent.KEYCODE_DPAD_DOWN
                || button == KeyEvent.KEYCODE_DPAD_LEFT || button == KeyEvent.KEYCODE_DPAD_RIGHT)) {
            if (!rows.isEmpty() && list.isShown() && list.requestFocusFromTouch()) {
                list.setSelection(0);
                return true;
            }
            View target = checkUpdates.isEnabled() ? checkUpdates : updateChannel;
            if (target.isEnabled() && target.requestFocusFromTouch()) return true;
        }
        if (DOWNLOADS.equals(page) && list.hasFocus() && (button == KeyEvent.KEYCODE_BUTTON_X
                || button == KeyEvent.KEYCODE_MENU)) {
            int index = list.getSelectedItemPosition();
            if (index >= 0 && index < rows.size()) {
                if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) rows.get(index).open.run();
                return true;
            }
        }
        if (gallery != null && TOUR.equals(page)
                && getIntent().hasExtra("stopId") &&
                (button == KeyEvent.KEYCODE_BUTTON_L1 || button == KeyEvent.KEYCODE_BUTTON_R1)) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0)
                gallery.evaluateJavascript(button == KeyEvent.KEYCODE_BUTTON_L1 ? "turnPage(-1)" : "turnPage(1)", null);
            return true;
        }
        if (gallery != null && MUSEUM.equals(page) &&
                (button == KeyEvent.KEYCODE_BUTTON_L1 || button == KeyEvent.KEYCODE_BUTTON_R1)) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0)
                gallery.evaluateJavascript(button == KeyEvent.KEYCODE_BUTTON_L1 ? "shiftSlide(-1)" : "shiftSlide(1)", null);
            return true;
        }
        if (hallBrowser && search.hasFocus()) {
            int key = event.getKeyCode();
            if (key == KeyEvent.KEYCODE_BUTTON_B || key == KeyEvent.KEYCODE_BUTTON_A || key == KeyEvent.KEYCODE_ENTER
                    || key == KeyEvent.KEYCODE_NUMPAD_ENTER || key == KeyEvent.KEYCODE_DPAD_CENTER) {
                if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) closeHallSearch(key != KeyEvent.KEYCODE_BUTTON_B);
                return true;
            }
            return super.dispatchKeyEvent(event);
        }
        if (modern && event.getKeyCode() == KeyEvent.KEYCODE_BUTTON_B) {
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) getOnBackPressedDispatcher().onBackPressed();
            return true;
        }
        if (gallery != null && gallery.navigationKey(event)) return true;
        if (modern && event.getKeyCode() == KeyEvent.KEYCODE_BUTTON_A)
            return super.dispatchKeyEvent(new KeyEvent(event.getDownTime(), event.getEventTime(), event.getAction(),
                    KeyEvent.KEYCODE_DPAD_CENTER, event.getRepeatCount(), event.getMetaState(), event.getDeviceId(),
                    event.getScanCode(), event.getFlags(), event.getSource()));
        return super.dispatchKeyEvent(event);
    }
    private void fail(Throwable e) {
        if (isDestroyed() || isFinishing()) return;
        busy.setVisibility(View.GONE);
        ru.playsoftware.j2meloader.ui.MenuAudio.play(R.raw.menu_error);
        new ru.playsoftware.j2meloader.ui.MenuAlertBuilder(this).setTitle(R.string.error).setMessage(e.getLocalizedMessage()).setPositiveButton(android.R.string.ok, null).show();
    }
    private int art(int shelf) { return ArchiveCatalogue.deviceArt(this, shelf); }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private int color(int id) { return AppPalette.color(this, id); }
    private TextView label(String value, int sp, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value); view.setTextSize(sp); view.setTextColor(color(bold ? R.color.text_primary : R.color.text_secondary));
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }
    private static final class Row {
        final String title, detail;
        final int art;
        final Runnable open;
        final JSONObject game;
        Row(String t, String d, int a, Runnable r) { this(t,d,a,r,null); }
        final AppItem playable;
        Row(String t, String d, int a, Runnable r, JSONObject g) { this(t,d,a,r,g,null); }
        Row(String t, String d, int a, Runnable r, JSONObject g, AppItem playable) {
            title=t; detail=d; art=a; open=r; game=g; this.playable=playable;
        }
    }
    private boolean matchesQuery(String text) {
        return text.toLowerCase(Locale.ROOT).contains(query.trim().toLowerCase(Locale.ROOT));
    }
    private void add(String title, String detail, int art, Runnable open) {
        if (matchesQuery(title + " " + detail))
            rows.add(new Row(title, detail, art, open));
    }
    private Button playButton() {
        Button play = new Button(this);
        play.setText(R.string.play);
        play.setAllCaps(false);
        play.setTextSize(15);
        play.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        play.setFocusable(false);
        play.setMinHeight(dp(48));
        play.setMinimumHeight(dp(48));
        play.setPadding(dp(14), 0, dp(14), 0);
        int accent = modern ? ModernHome.accent(this) : color(R.color.accent);
        play.setTextColor(AppPalette.onAccent(accent));
        android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
        pill.setColor(accent);
        pill.setCornerRadius(dp(24));
        play.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(AppPalette.onAccent(accent) & 0x33ffffff), pill, null));
        return play;
    }

    private final class RowAdapter extends BaseAdapter {
        public int getCount() { return rows.size(); }
        public Row getItem(int i) { return rows.get(i); }
        public long getItemId(int i) { return i; }
        public int getViewTypeCount() { return 2; }
        public int getItemViewType(int i) { return i == 0 && MUSEUM.equals(page) && !catalogue.exhibits.isEmpty() ? 1 : 0; }
        public View getView(int index, View recycled, ViewGroup parent) {
            LinearLayout row = (LinearLayout) recycled;
            boolean featured = getItemViewType(index) == 1;
            if (row == null) {
                row = new LinearLayout(ArchiveActivity.this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(modern ? 12 : 8), dp(6), dp(modern ? 12 : 8), dp(6));
                ImageView image = new ImageView(ArchiveActivity.this);
                image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                if (UPDATES.equals(page)) image.setColorFilter(color(R.color.text_primary));
                row.addView(image, dp(featured ? 108 : 64), dp(featured ? 100 : 56));
                LinearLayout copy = new LinearLayout(ArchiveActivity.this);
                copy.setOrientation(LinearLayout.VERTICAL);
                copy.setPadding(dp(14), 0, 0, 0);
                if (featured) copy.addView(label(getString(R.string.museum_featured), 14, false));
                copy.addView(label("", featured ? 21 : 17, true));
                copy.addView(label("", 14, false));
                row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
                if (DOWNLOADS.equals(page)) {
                    LinearLayout.LayoutParams action = new LinearLayout.LayoutParams(-2, -2);
                    action.setMarginStart(dp(6));
                    row.addView(playButton(), action);
                }
            }
            Row item = getItem(index);
            ImageView illustration = (ImageView) row.getChildAt(0);
            android.graphics.Bitmap cover = EditionMedia.thumbnail(item.game);
            if (cover != null) illustration.setImageBitmap(cover);
            else illustration.setImageResource(item.art);
            LinearLayout copy = (LinearLayout) row.getChildAt(1);
            ((TextView) copy.getChildAt(featured ? 1 : 0)).setText(item.title);
            TextView detail = (TextView) copy.getChildAt(featured ? 2 : 1);
            detail.setText(item.detail);
            detail.setVisibility(item.detail.isEmpty() ? View.GONE : View.VISIBLE);
            if (DOWNLOADS.equals(page)) {
                Button play = (Button) row.getChildAt(2);
                play.setVisibility(item.playable == null ? View.GONE : View.VISIBLE);
                play.setText(SetupDialog.playLabel(ArchiveActivity.this, item.playable, R.string.play));
                play.setOnClickListener(item.playable == null ? null : v -> playOwned(item.playable));
            }
            return row;
        }
    }
}
