/*
 * Copyright 2015-2016 Nickolay Savchenko
 * Copyright 2017-2020 Nikita Shakarun
 * Copyright 2018-2022 Yury Kharchenko
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package ru.playsoftware.j2meloader.applist;

import ru.playsoftware.j2meloader.ui.MenuLayout;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import static ru.playsoftware.j2meloader.util.Constants.KEY_APP_URI;
import static ru.playsoftware.j2meloader.util.Constants.KEY_MIDLET_NAME;
import static ru.playsoftware.j2meloader.util.Constants.PREF_APP_SORT;
import static ru.playsoftware.j2meloader.util.Constants.PREF_LAST_PATH;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.database.sqlite.SQLiteDiskIOException;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.appcompat.widget.PopupMenu;
import androidx.appcompat.widget.SearchView;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.widget.TextViewCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.io.InputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.reactivex.Observable;
import io.reactivex.ObservableOnSubscribe;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.disposables.Disposable;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.ui.AppPalette;
import ru.playsoftware.j2meloader.appsdb.AppRepository;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.config.ConfigActivity;
import ru.playsoftware.j2meloader.config.ProfilesActivity;
import ru.playsoftware.j2meloader.databinding.FragmentAppsListBinding;
import ru.playsoftware.j2meloader.filepicker.FilteredFilePickerFragment;
import ru.playsoftware.j2meloader.info.AboutDialogFragment;
import ru.playsoftware.j2meloader.info.HelpDialogFragment;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import ru.playsoftware.j2meloader.settings.SettingsActivity;
import ru.playsoftware.j2meloader.util.AppUtils;
import ru.playsoftware.j2meloader.util.Constants;
import ru.playsoftware.j2meloader.util.FileUtils;
import ru.playsoftware.j2meloader.util.LogUtils;
import ru.woesss.j2me.installer.InstallerDialog;
import ru.playsoftware.j2meloader.ui.ConsoleSurface;

public class AppsListFragment extends Fragment implements AppsListAdapter.Listener {
	private static final String TAG = AppsListFragment.class.getSimpleName();

	private Uri appUri;
	private SharedPreferences preferences;
	private AppRepository appRepository;
	private AppsListAdapter adapter;
	private Disposable searchViewDisposable;
	private AppItem selectedItem;
	private int artworkTargetId;
	private int artworkPlatform;
	private String artworkPath, artworkLocation;
	private boolean pickingIcon;
	private int category = AppsListAdapter.CATEGORY_LIBRARY;
	private int platform;
	private int generation;
	private LibraryNavigation navigation;
	private boolean changingPlatform;
	private boolean bothNgageGenerations;
	private boolean databaseLoaded;
	private boolean externalLoaded = !BuildConfig.CASIO_PROBE && !BuildConfig.TINYARCADE_PROBE && !BuildConfig.GAMEBUINOMETA_PROBE && !BuildConfig.BB10_PROBE && !BuildConfig.SYMBIAN_EXPERIMENT && !BuildConfig.WIPI_PROBE && !BuildConfig.DINGOO_PROBE && !BuildConfig.PIECE_PROBE && !BuildConfig.GP32_PROBE && !BuildConfig.SUPERVISION_PROBE && !BuildConfig.MEGADUCK_PROBE && !BuildConfig.CYBIKO_PROBE && !BuildConfig.FLASH_PROBE && !BuildConfig.GAMATE_PROBE && !BuildConfig.GAMEKING_PROBE && !BuildConfig.PALM_PROBE && !BuildConfig.MRE_PROBE && !BuildConfig.WEBOS_PROBE && !BuildConfig.B2G_PROBE && !BuildConfig.PORTFOLIO_PROBE && !BuildConfig.ESPBOY_PROBE && !BuildConfig.TIZEN_PROBE && !BuildConfig.MAKECODE_PROBE && !BuildConfig.THUMBY_PROBE && !BuildConfig.POCKETPC_PROBE;
	private boolean restoreLocation = true;
	private String restoredSelection;
	private boolean searchExpanded;
    private final java.util.Set<String> genreFilter = new java.util.LinkedHashSet<>();
    private android.widget.Button genreButton;
    private static final java.util.concurrent.ExecutorService GENRE_WORKER = java.util.concurrent.Executors.newSingleThreadExecutor();
    private java.util.concurrent.Future<?> migration;
    private void refreshGenres() {
        if (binding == null || !isAdded()) return;
        GenrePicker.label(genreButton,genreFilter);
        adapter.genres(GameGenres.get(requireContext()),genreFilter);
        if (modern) updateCollectionLabel();
        binding.platformGrid.genresChanged();
    }
    private void browseGenre(String id) {
        if (platformHome || (modern && (platform == 0 || category == AppsListAdapter.CATEGORY_FAVORITES))) {
            platformHome = true;
            binding.platformGrid.browseGenre(id);
        }
        else {
            searchExpanded = true;
            binding.librarySearch.setText("");
            genreFilter.clear(); genreFilter.add(id);
            refreshGenres();
        }
        updateResponsiveToolbar();
    }
    private void genreActions(GameMenuDialog dialog, AppItem item) {
        GameGenres index = GameGenres.get(requireContext());
        android.widget.LinearLayout chips = new android.widget.LinearLayout(requireContext());
        chips.setOrientation(android.widget.LinearLayout.VERTICAL);
        dialog.action(getString(R.string.genre_edit), android.R.drawable.ic_menu_edit, () ->
                GenrePicker.edit(requireContext(),item,()-> { refreshGenres(); dialog.dismiss(); }));
        dialog.addSection(chips);
        ru.playsoftware.j2meloader.catalog.GameArchiveSection.show(dialog, item, () -> {
            if (!isAdded()) return;
            refreshGenres();
            chips.removeAllViews();
            java.util.Set<String> tags = index.tags(item);
            TextView text = new TextView(chips.getContext());
            text.setText(tags.isEmpty() ? R.string.genre_unknown : index.manual(item) ? R.string.genre_manual :
                    "curated".equals(index.source(item)) ? R.string.genre_curated :
                    "inferred".equals(index.source(item)) ? R.string.genre_inferred : R.string.genre_source);
            chips.addView(text);
            for (String id : tags) {
                android.widget.Button chip = new android.widget.Button(chips.getContext());
                chip.setAllCaps(false);
                chip.setText(index.names.get(id));
                ru.playsoftware.j2meloader.ui.ModernPopup style = ru.playsoftware.j2meloader.ui.ModernPopup.forContext(chip.getContext());
                if (style != null) style.action(chip,false);
                chip.setOnClickListener(v -> { dialog.dismiss(); browseGenre(id); });
                chips.addView(chip);
            }
        });
    }
	private String restoredSearch = "";
	private OnBackPressedCallback searchBack;
	private OnBackPressedCallback platformBack;
	private boolean platformHome;
    private ModernHome modernHome;
    private TextView museumLink;
    private LinearLayout homeNavigation;
    private boolean modern, allPlatforms;
    private List<AppItem> homeGames = java.util.Collections.emptyList();
    public void openModernMuseum() {
        archiveLauncher.launch(ArchiveActivity.intent(requireContext(), ArchiveActivity.MUSEUM));
    }

    private void updateStyle() {
        modern = "modern".equals(ru.playsoftware.j2meloader.ui.InterfaceLayout.selected(requireContext()));
        if (modern && modernHome == null) {
            modernHome = new ModernHome(requireContext());
            binding.launcherTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
            binding.launcherTitle.setAutoSizeTextTypeUniformWithConfiguration(13, 18, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            museumLink = modernHome.museumLink(this::openModernMuseum);
            binding.libraryHeader.addView(museumLink, binding.libraryHeader.indexOfChild(binding.launcherTitle) + 1,
                    new LinearLayout.LayoutParams(-2, dp(44)));
            LinearLayout root = binding.getRoot();
            root.addView(modernHome, 1, new LinearLayout.LayoutParams(-1, 0, 1));
            homeNavigation = modernHome.libraryNavigation(R.string.modern_home, this::navigate);
            root.addView(homeNavigation, new LinearLayout.LayoutParams(-1, -2));
            fillHome();
        }
    }

    private void navigate(int destination) {
        if (destination == R.string.system_library) return;
        if (destination == R.id.rail_add_game) openLastDirectory();
        else if (destination == R.id.library_menu) showLibraryMenu();
        else if (destination == R.id.library_social) showSocial();
        else if (destination == R.id.library_search_toggle) binding.librarySearchToggle.performClick();
        else if (destination == R.string.modern_home) openModernHome();
        else if (destination == R.string.platform_launcher) openAllPlatforms();
        else if (destination == R.string.library_favorites) openHomeCollection(AppsListAdapter.CATEGORY_FAVORITES);
        else if (destination == R.string.abyss_archive)
            archiveLauncher.launch(ArchiveActivity.store(requireContext()));
    }

    private boolean onModernHome() {
        return modern && platformHome && !allPlatforms && !binding.platformGrid.isSearching();
    }

    private void openModernHome() {
        allPlatforms = false;
        binding.platformGrid.setSearching(false);
        showPlatforms();
        modernHome.smoothScrollTo(0, 0);
    }

    private void openHomeCollection(int category) {
        binding.platformGrid.setSearching(false);
        allPlatforms = false;
        platformHome = false;
        changeLibrary(0, category);
        updateResponsiveToolbar();
        if (ru.playsoftware.j2meloader.input.DeviceControls.connected(requireContext())) focusGame(restoredSelection);
    }

    private void openAllPlatforms() {
        binding.platformGrid.setSearching(false);
        platformHome = true;
        allPlatforms = true;
        updateResponsiveToolbar();
        focusPlatformHome();
    }

    private static final class ShelfUsage {
        long launches;
        long lastPlayed;
        int games;
    }

    private void fillHome() {
        if (modernHome == null || !modern) return;
        View focused = modernHome.findFocus();
        CharSequence previous = focused == null ? null : focused.getContentDescription();
        modernHome.clear();
        java.util.Map<Integer, ShelfUsage> usage = new java.util.HashMap<>();
        List<AppItem> recent = new java.util.ArrayList<>();
        for (AppItem game : homeGames) {
            int shelf = LibraryQuery.platform(game);
            if (!LibraryNavigation.available(shelf) || !LibraryQuery.countsAsGame(shelf, game)) continue;
            ShelfUsage stats = usage.computeIfAbsent(shelf, ignored -> new ShelfUsage());
            stats.launches += Math.max(game.getPlayCount(), game.getLastPlayedAt() > 0 ? 1 : 0);
            stats.lastPlayed = Math.max(stats.lastPlayed, game.getLastPlayedAt());
            stats.games++;
            if (game.getLastPlayedAt() > 0) recent.add(game);
        }
        List<Integer> shelves = new java.util.ArrayList<>(usage.keySet());
        shelves.sort(java.util.Comparator.<Integer>comparingLong(id -> usage.get(id).launches).reversed()
                .thenComparing(java.util.Comparator.<Integer>comparingLong(id -> usage.get(id).lastPlayed).reversed())
                .thenComparing(java.util.Comparator.<Integer>comparingLong(id -> usage.get(id).games).reversed())
                .thenComparingInt(Integer::intValue));
        recent.sort(java.util.Comparator.comparingLong(AppItem::getLastPlayedAt).reversed());
        if (!recent.isEmpty()) {
            AppItem last = recent.get(0);
            int shelf = LibraryQuery.platform(last);
            String key = last.getPath().replace('/', '-');
            android.graphics.Bitmap picture = ru.playsoftware.j2meloader.util.RecentSession.frame(requireContext(), key);
            if (picture == null) picture = IconArtUtils.decodeForDisplay(last.getCoverPathExt(), dp(140));
            if (picture == null) picture = IconArtUtils.loadLargeIcon(last.getImagePathExt(), dp(86));
            modernHome.resumeGame(last.getTitle(), LibraryQuery.PLATFORMS[shelf],
                    ru.playsoftware.j2meloader.util.RecentSession.elapsed(requireContext(), key), picture,
                    PlatformGridView.stickerResource(requireContext(), shelf), () -> {
                        enterPlatform(shelf);
                        startApp(last, false);
                    });
        }
        if (recent.size() > 1) modernHome.section(R.string.library_recent, () -> openHomeCollection(AppsListAdapter.CATEGORY_RECENT));
        for (int i = 1; i < Math.min(7, recent.size()); i++) {
            AppItem item = recent.get(i);
            int shelf = LibraryQuery.platform(item);
            android.graphics.Bitmap cover = IconArtUtils.decodeForDisplay(item.getCoverPathExt(), dp(120));
            if (cover == null) cover = IconArtUtils.loadLargeIcon(item.getImagePathExt(), dp(86));
            modernHome.tile(item.getTitle(), PlatformGridView.stickerResource(requireContext(), shelf), cover, true, () -> {
                enterPlatform(shelf);
                startApp(item, false);
            });
        }
        modernHome.section(R.string.platform_launcher, this::openAllPlatforms);
        if (!shelves.isEmpty()) modernHome.startShelfStrip();
        int count = 0;
        for (int shelf : shelves) {
            int art = PlatformGridView.stickerResource(requireContext(), shelf);
            View tile = modernHome.tile(LibraryQuery.PLATFORMS[shelf], art, null, () -> enterPlatform(shelf));
            tile.setTag(shelf);
            if (PlatformHistoryActivity.cardId(shelf) != null) {
                tile.setTooltipText(getString(R.string.platform_history_shortcut));
                tile.setOnLongClickListener(v -> {
                    startActivity(new Intent(requireContext(), PlatformHistoryActivity.class)
                            .putExtra("art", art).putExtra("shelf", shelf));
                    return true;
                });
            }
            if (++count == 6) break;
        }
        modernHome.endShelfStrip();
        if (shelves.isEmpty()) modernHome.tile(getString(R.string.library_add_game), R.drawable.ic_library_plus, null, this::openLastDirectory);
        if (previous != null) {
            java.util.ArrayList<View> targets = modernHome.getFocusables(View.FOCUS_FORWARD);
            for (View target : targets) if (previous.equals(target.getContentDescription())) { target.requestFocus(); break; }
        }
    }
	private boolean compactLibrary;
	private boolean initialGameFocus = true;
	private int pendingGameFocus = -1;

	private FragmentAppsListBinding binding;

	private final ExecutorService folderExecutor = Executors.newSingleThreadExecutor();
	private final ActivityResultLauncher<String> openFileLauncher = registerForActivityResult(
			FileUtils.getFilePicker(),
			this::onPickFileResult);
    private final ActivityResultLauncher<Uri> playdateFolderPicker = registerForActivityResult(
            new ActivityResultContracts.OpenDocumentTree(), folder -> {
                if (folder == null) return;
                pickerPlatform = 44;
                pickingSystemFiles = false;
                onHandheldFiles(java.util.Collections.singletonList(folder));
            });
    private int pickerPlatform;
    private boolean pickingSystemFiles;
    private String pickerModel;

    private final ActivityResultLauncher<String[]> handheldPicker = registerForActivityResult(
            new ActivityResultContracts.OpenMultipleDocuments(), this::onHandheldFiles);

    private void pickHandheldFiles(int id, boolean system, String model) {
        pickerPlatform = id;
        pickingSystemFiles = system;
        pickerModel = model;
        handheldPicker.launch(new String[]{"*/*"});
    }

    private void onHandheldFiles(List<Uri> files) {
        if (files.isEmpty()) return;
        SetupDialog.batch(requireActivity(), pickerPlatform, pickingSystemFiles, pickerModel, files);
    }

    private final ActivityResultLauncher<Uri> openFolderLauncher = registerForActivityResult(
			new ActivityResultContracts.OpenDocumentTree(), this::onPickFolderResult);
	private final ActivityResultLauncher<String> artworkLauncher = registerForActivityResult(
			new ActivityResultContracts.GetContent(), this::onArtworkPicked);
    private String pendingLauncherLink;
    private final ActivityResultLauncher<String> launcherLinkExporter = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("application/octet-stream"), this::onLauncherLinkExported);
    private List<AppItem> databaseItems = java.util.Collections.emptyList();
    private List<AppItem> externalItems = java.util.Collections.emptyList();
    private int externalGeneration;

	public static AppsListFragment newInstance(Uri data) {
		AppsListFragment fragment = new AppsListFragment();
		Bundle args = new Bundle();
		args.putParcelable(KEY_APP_URI, data);
		fragment.setArguments(args);
		return fragment;
	}

	@Override
	public void onCreate(@Nullable Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		Bundle args = requireArguments();
		appUri = args.getParcelable(KEY_APP_URI);
		args.remove(KEY_APP_URI);
		preferences = PreferenceManager.getDefaultSharedPreferences(requireActivity());
		navigation = new LibraryNavigation(preferences);
		platform = navigation.active();
        if (!LibraryNavigation.available(platform)) platform = 1;
        if (savedInstanceState != null && savedInstanceState.getBoolean("globalLibrary")) platform = 0;
		category = navigation.category(platform);
		generation = navigation.generation(platform);
		restoredSearch = platform == 0 ? "" : navigation.query(platform);
		searchExpanded = !restoredSearch.isEmpty() || !genreFilter.isEmpty();
		restoredSelection = navigation.selection(platform);
		if (savedInstanceState != null) {
            pendingCard = savedInstanceState.getBundle("cardSettings");
            pickerPlatform = savedInstanceState.getInt("pickerPlatform", platform);
            pickingSystemFiles = savedInstanceState.getBoolean("pickingSystemFiles");
            pickerModel = savedInstanceState.getString("pickerModel");
            pendingLauncherLink = savedInstanceState.getString("launcherLink");
			artworkTargetId = savedInstanceState.getInt("artworkTargetId");
			artworkPlatform = savedInstanceState.getInt("artworkPlatform");
			artworkPath = savedInstanceState.getString("artworkPath");
			artworkLocation = savedInstanceState.getString("artworkLocation");
			pickingIcon = savedInstanceState.getBoolean("pickingIcon");
			searchExpanded = savedInstanceState.getBoolean("searchExpanded");
			restoredSearch = savedInstanceState.getString("searchQuery", "");
			category = savedInstanceState.getInt("libraryCategory", AppsListAdapter.CATEGORY_LIBRARY);
		}
		if (savedInstanceState != null && savedInstanceState.containsKey("genres"))
            genreFilter.addAll(savedInstanceState.getStringArrayList("genres"));
        adapter = new AppsListAdapter(this);
        adapter.genres(GameGenres.get(requireContext()),genreFilter);
		adapter.restoreSelection(restoredSelection);
		adapter.setQuery(category, platform, generation, restoredSearch);
		adapter.setDisplayMode(navigation.view(platform));
		AppListModel appListModel = new ViewModelProvider(requireActivity()).get(AppListModel.class);
		appRepository = appListModel.getAppRepository();
		appRepository.observeErrors(this, this::alertDbError);
		appRepository.observeApps(this, this::onDbUpdated);
	}

	@Override
	public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
		binding = FragmentAppsListBinding.inflate(inflater, container, false);
		return binding.getRoot();
	}

	@Override
	public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
		super.onViewCreated(view, savedInstanceState);
        getParentFragmentManager().setFragmentResultListener("choose-folder", getViewLifecycleOwner(),
                (key, result) -> openFolderLauncher.launch(null));
        getParentFragmentManager().setFragmentResultListener("setup-trial-started", getViewLifecycleOwner(),
                (key, result) -> { if (contextMenu != null) contextMenu.dismiss(); });
        getParentFragmentManager().setFragmentResultListener("setup-installed", getViewLifecycleOwner(),
                (key, result) -> reloadExternalLibrary());
        getParentFragmentManager().setFragmentResultListener("handheld-installed", getViewLifecycleOwner(), (key,result)->{
            enterPlatform(result.getInt("platform")); reloadExternalLibrary();
        });
        Intent entry = requireActivity().getIntent();
        platformHome = savedInstanceState != null ? savedInstanceState.getBoolean("platformHome")
                : launcherEnabled() && appUri == null && (entry.getAction() == null || Intent.ACTION_MAIN.equals(entry.getAction()));
        allPlatforms = savedInstanceState != null && savedInstanceState.getBoolean("allPlatforms");
        updateStyle();
        MenuLayout.edgeToEdge(requireActivity(), binding.libraryRoot, binding.libraryHeader, homeNavigation);
        binding.platformShowEmpty.setChecked(preferences.getBoolean("libraryShowEmptyPlatforms", false));
        binding.platformGrid.setShowEmpty(binding.platformShowEmpty.isChecked());
        binding.platformShowEmpty.setOnCheckedChangeListener((button, checked) -> {
            preferences.edit().putBoolean("libraryShowEmptyPlatforms", checked).apply();
            binding.platformGrid.setShowEmpty(checked);
        });
        binding.platformGrid.actions(item -> showActions(binding.platformGrid,item));
        binding.platformGrid.bind(this::enterPlatform, this::showEmptyPlatform, item -> {
            if (binding.platformGrid.collectionCategory() != AppsListAdapter.CATEGORY_LIBRARY) {
                playInstalled(item, false);
            } else {
                enterPlatform(LibraryQuery.platform(item));
                startApp(item, false);
            }
        });
        binding.platformUp.setOnClickListener(v -> showPlatforms());
        platformBack = new OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() {
                if (platformHome) {
                    if (!binding.platformGrid.isSearching()) allPlatforms = false;
                    binding.platformGrid.setSearching(false);
                    updateResponsiveToolbar();
                    focusPlatformHome();
                } else showPlatforms();
            }
        };
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), platformBack);
		setHasOptionsMenu(true);
		binding.appsRecycler.setAdapter(adapter);
		binding.appsRecycler.setItemAnimator(null);
		binding.appsRecycler.setHasFixedSize(false);
		binding.appsRecycler.addOnScrollListener(new RecyclerView.OnScrollListener() {
			@Override public void onScrollStateChanged(@NonNull RecyclerView view, int state) {
				if (state == RecyclerView.SCROLL_STATE_IDLE) saveLibraryLocation();
			}
		});
		binding.appsRecycler.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
			if (binding == null || pendingGameFocus < 0) return;
			RecyclerView.ViewHolder holder = binding.appsRecycler.findViewHolderForAdapterPosition(pendingGameFocus);
			if (holder != null && binding.getRoot().hasWindowFocus() && holder.itemView.requestFocus()) {
				pendingGameFocus = -1;
			}
		});
		binding.appsRecycler.getViewTreeObserver().addOnWindowFocusChangeListener(hasFocus -> {
			if (hasFocus && binding != null && pendingGameFocus >= 0) binding.appsRecycler.requestLayout();
		});
		libraryDevices = new ru.playsoftware.j2meloader.input.DeviceControls(requireContext(), () -> {},
				this::updateLibraryControls, () -> {});
		// Older shelf tabs have stable XML IDs used by existing navigation and tests.
		for (int id = binding.libraryPlatformTabs.getChildCount() + 1; id < LibraryQuery.PLATFORMS.length; id++) {
			TextView tab = (TextView) getLayoutInflater().inflate(R.layout.library_platform_tab, binding.libraryPlatformTabs, false);
			tab.setText(LibraryQuery.PLATFORMS[id]);
			binding.libraryPlatformTabs.addView(tab);
		}
		updateLibraryControls();
		binding.getRoot().addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
			if (r-l != or-ol || b-t != ob-ot) v.post(() -> {
				if (binding != null) { updateResponsiveToolbar(); updateDetail(selectedItem); updateLibraryLayout(); }
			});
		});
		binding.appsRecycler.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
			// notifyDataSetChanged during layout can strand RecyclerView's pending updates and focus.
			v.post(() -> {
				if (binding != null) updateLibraryLayout();
			});
		});
		initialGameFocus = true;
		adapter.registerAdapterDataObserver(libraryObserver);
		binding.viewModeGallery.setOnClickListener(v -> setDisplayMode(AppsListAdapter.MODE_GALLERY));
		binding.viewModeList.setOnClickListener(v -> setDisplayMode(AppsListAdapter.MODE_LIST));
		binding.viewModeGrid.setOnClickListener(v -> setDisplayMode(AppsListAdapter.MODE_GRID));
		for (int i = 0; i < binding.libraryPlatformTabs.getChildCount(); i++) {
			final int target = i + 1;
			binding.libraryPlatformTabs.getChildAt(i).setVisibility(
					LibraryNavigation.available(target) ? View.VISIBLE : View.GONE);
			binding.libraryPlatformTabs.getChildAt(i).setOnClickListener(v -> setPlatform(target));
		}
		binding.librarySocial.setOnClickListener(v -> showSocial());
		applyConsoleSurfaces();
		binding.libraryGeneration.setOnClickListener(v -> showGenerationMenu());
		installPlatformSwipe();
		genreButton = GenrePicker.filter(requireContext(),genreFilter,this::refreshGenres, () ->
                new GenreBatch(requireContext(),LibraryQuery.select(homeGames,category,platform,generation,""),this::refreshGenres));
        if (modern) {
            modernHome.toolbarAction(genreButton);
            genreButton.setTextColor(ModernHome.accent(requireContext()));
            genreButton.setSingleLine();
            genreButton.setEllipsize(android.text.TextUtils.TruncateAt.END);
            binding.libraryTools.addView(genreButton, 2, new LinearLayout.LayoutParams(-2, dp(44)));
        } else binding.librarySearchRow.addView(genreButton,1);
        binding.librarySearch.addTextChangedListener(new TextWatcher() {
			@Override
			public void beforeTextChanged(CharSequence s, int start, int count, int after) {
			}

			@Override
			public void onTextChanged(CharSequence s, int start, int before, int count) {
				if (changingPlatform || s.toString().equals(restoredSearch)) return;
				saveLibraryLocation();
				restoredSearch = s.toString();
				restoreLocation = true;
				saveNavigation();
				adapter.setSearchQuery(s);
			}

			@Override
			public void afterTextChanged(Editable s) {
			}
		});
		binding.libraryCategory.setOnClickListener(v -> showCategoryMenu());
		binding.libraryMenu.setOnClickListener(v -> showLibraryMenu());
		binding.librarySearchToggle.setOnClickListener(v -> {
			if (platformHome) {
                binding.platformGrid.setSearching(!binding.platformGrid.isSearching());
                updateResponsiveToolbar();
                return;
            }
            if (searchExpanded) { closeSearch(); return; }
			searchExpanded = true;
			pendingGameFocus = -1;
			updateResponsiveToolbar();
			binding.librarySearch.requestFocus();
			binding.librarySearch.post(() -> {
				if (binding != null && searchExpanded) {
					android.view.inputmethod.InputMethodManager ime = (android.view.inputmethod.InputMethodManager)
							requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
					ime.showSoftInput(binding.librarySearch, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
				}
			});
		});
		if (platformHome && savedInstanceState != null && savedInstanceState.containsKey("platformSearch")) {
            binding.platformGrid.restoreSearch(savedInstanceState.getString("platformSearch", ""), savedInstanceState.getInt("homeCollection"));
            binding.platformGrid.restoreGenres(savedInstanceState.getStringArrayList("allGenres"));
        }
        binding.librarySearchClose.setOnClickListener(v -> closeSearch());
		searchBack = new OnBackPressedCallback(false) {
			@Override public void handleOnBackPressed() { closeSearch(); }
		};
		requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), searchBack);
		binding.railAddGame.setOnClickListener(v -> openLastDirectory());
		binding.emptyAddGame.setOnClickListener(v -> openLastDirectory());
		setCategory(category);
		binding.librarySearch.setText(restoredSearch);
		applyDisplayMode();
		updateDetail(adapter.getFirstItem());
		libraryObserver.onChanged();
        if (platformHome && savedInstanceState == null && ru.playsoftware.j2meloader.input.DeviceControls.connected(requireContext())) {
            binding.platformGrid.post(() -> {
                if (binding != null && platformHome && !binding.platformGrid.isSearching()) focusPlatformHome();
            });
        }
	}

	private final RecyclerView.AdapterDataObserver libraryObserver = new RecyclerView.AdapterDataObserver() {
		@Override public void onChanged() {
			updateEmptyState();
		}
	};
	@Override public void onItemsFiltered() {
			if (binding == null || platformHome || !databaseLoaded || !externalLoaded) return;
			if (restoreLocation) {
				restoreLocation = false;
				restoreLibraryLocation();
			}
			if (binding != null && ru.playsoftware.j2meloader.input.DeviceControls.connected(requireContext()) && initialGameFocus && adapter.getItemCount() > 0) {
				initialGameFocus = false;
				if (!searchExpanded) focusGame(restoredSelection);
			}
	}

	private void closeSearch() {
		searchExpanded = false;
        genreFilter.clear(); refreshGenres();
		binding.librarySearch.setText("");
		binding.librarySearch.clearFocus();
		android.view.inputmethod.InputMethodManager ime = (android.view.inputmethod.InputMethodManager)
				 requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
		ime.hideSoftInputFromWindow(binding.librarySearch.getWindowToken(), 0);
		updateResponsiveToolbar();
		if (ru.playsoftware.j2meloader.input.DeviceControls.connected(requireContext())) focusGame(selectedItem == null ? null : selectedItem.getPath());
	}

	private void openLastDirectory() {
        if (platformHome || platform == 0) {
            GameMenuDialog dialog = libraryDialog(getString(R.string.library_add_game));
            for (int i = 1; i < LibraryQuery.PLATFORMS.length; i++) {
                final int id = i;
                if (LibraryNavigation.available(id)) dialog.action(LibraryQuery.PLATFORMS[id], 0, () -> {
                    dialog.dismiss();
                    enterPlatform(id);
                    openLastDirectory();
                });
            }
            return;
        }
        if (platform == 44) {
            GameMenuDialog dialog = libraryDialog(getString(R.string.library_add_game) + " · Playdate");
            dialog.action(getString(R.string.editor_choose_zip), R.drawable.ic_add_white, () -> { dialog.dismiss(); pickHandheldFiles(44,false,null); });
            dialog.action(getString(R.string.editor_choose_pdx), R.drawable.ic_setting_folder, () -> { dialog.dismiss(); playdateFolderPicker.launch(null); });
            return;
        }
        if (platform >= 5 && platform != ru.playsoftware.j2meloader.catalog.JskyPackages.SHELF && platform != ru.playsoftware.j2meloader.catalog.DojaPackages.SHELF && platform != ru.playsoftware.j2meloader.catalog.DojaPackages.STAR_SHELF && platform != ru.playsoftware.j2meloader.catalog.EzplusPackages.SHELF) {
            pickHandheldFiles(platform, false, null);
            return;
        }
		String path = preferences.getString(PREF_LAST_PATH, null);
		if (path == null) {
			File dir = Environment.getExternalStorageDirectory();
			if (dir.canRead()) {
				path = dir.getAbsolutePath();
			}
		}
		try {
			openFileLauncher.launch(path);
		} catch (ActivityNotFoundException e) {
			Toast.makeText(getContext(), R.string.error_no_picker, Toast.LENGTH_SHORT).show();
			e.printStackTrace();
		}
	}

	private void setDisplayMode(int mode) {
		if (adapter.getDisplayMode() == mode) return;
		saveLibraryLocation();
		String anchor = preferences.getString(locationKey(), null);
		boolean restoreFocus = binding.appsRecycler.hasFocus();
		String selectedPath = selectedItem == null ? null : selectedItem.getPath();
		adapter.setDisplayMode(mode);
		if (anchor != null) preferences.edit().putString(locationKey(), anchor)
				.putInt(locationKey() + ".offset", 0).apply();
		saveNavigation();
		applyDisplayMode();
		restoreLibraryLocation();
		if (restoreFocus) focusGame(selectedPath);
	}

	private void focusGame(String path) {
		if (platformHome) return;
		int position = 0;
		for (int i = 0; i < adapter.getItemCount(); i++) {
			if (adapter.getItem(i).getPath().equals(path)) { position = i; break; }
		}
		pendingGameFocus = position;
		binding.appsRecycler.scrollToPosition(position);
		binding.appsRecycler.requestLayout();
	}

	private GameMenuDialog libraryDialog(String title) {
		int count = platformHome ? LibraryQuery.gameCount(databaseItems) + LibraryQuery.gameCount(externalItems) : adapter.gameCount();
		GameMenuDialog dialog = new GameMenuDialog(requireContext(),
				getResources().getQuantityString(R.plurals.library_games, count, count));
		dialog.useEdgePanel();
		dialog.show();
		dialog.page(title);
		return dialog;
	}

	private void showGenerationMenu() {
		GameMenuDialog dialog = libraryDialog(getString(R.string.library_generation));
		String[] labels = getResources().getStringArray(R.array.library_generations);
		for (int i = 0; i < labels.length; i++) {
			int target = i;
			dialog.action(labels[i], i == generation ? android.R.drawable.checkbox_on_background : 0, () -> {
				saveLibraryLocation(); generation = target; restoreLocation = true;
				adapter.setQuery(category, platform, generation, restoredSearch);
				saveNavigation(); updateCollectionLabel(); dialog.dismiss();
			});
		}
	}

	private void showSocial() {
		GameMenuDialog dialog = libraryDialog(getString(R.string.social_title));
		ru.playsoftware.j2meloader.input.SocialMenuPages.show(dialog, requireContext(), null, this::startActivity);
	}

	private void installPlatformSwipe() {
		binding.appsRecycler.addOnItemTouchListener(new RecyclerView.SimpleOnItemTouchListener() {
			float x, y;
			long down;
			boolean rejected, swiping;
			int direction;
			@Override public boolean onInterceptTouchEvent(@NonNull RecyclerView view, @NonNull android.view.MotionEvent e) {
				if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
					x = e.getX(); y = e.getY(); down = e.getEventTime(); rejected = false; swiping = false;
				} else if (e.getActionMasked() == android.view.MotionEvent.ACTION_POINTER_DOWN) rejected = true;
				else if (e.getActionMasked() == android.view.MotionEvent.ACTION_MOVE && !rejected) {
					float dx = e.getX() - x, dy = e.getY() - y;
					if (e.getEventTime() - down >= android.view.ViewConfiguration.getLongPressTimeout()
							|| Math.abs(dy) > android.view.ViewConfiguration.get(requireContext()).getScaledTouchSlop()) {
						rejected = true; return false;
					}
					if (Math.abs(dx) > dp(64) && Math.abs(dx) > 3 * Math.abs(dy)) {
						direction = dx < 0 ? 1 : -1; swiping = true; return true;
					}
				}
				return false;
			}
			@Override public void onTouchEvent(@NonNull RecyclerView view, @NonNull android.view.MotionEvent e) {
				if (e.getActionMasked() == android.view.MotionEvent.ACTION_POINTER_DOWN) rejected = true;
				if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
					if (swiping && !rejected) stepPlatform(direction);
					swiping = false;
				} else if (e.getActionMasked() == android.view.MotionEvent.ACTION_CANCEL) swiping = false;
			}
		});
	}

	private void showCategoryMenu() {
		GameMenuDialog dialog = libraryDialog(getString(R.string.library_collection));
		populateCollectionMenu(dialog);
	}

	private void populateCollectionMenu(GameMenuDialog dialog) {
		dialog.page(getString(R.string.library_collection));
		String[] names = {getString(R.string.library_all_games), getString(R.string.library_recent), getString(R.string.library_favorites)};
		for (int i = 0; i < names.length; i++) {
			int target = i;
			dialog.action(names[i], i == category ? android.R.drawable.checkbox_on_background : 0,
					() -> { setCategory(target); dialog.dismiss(); });
		}
        if (modern && category != AppsListAdapter.CATEGORY_FAVORITES) {
            dialog.action(getString(R.string.genre_label), 0, () -> {
                dialog.dismiss();
                genreButton.performClick();
            });
        }
	}

    private boolean launcherEnabled() {
        return preferences.getBoolean(PlatformGridView.STARTUP, true);
    }

    private void focusPlatformHome() {
        if (onModernHome()) {
            for (View target : modernHome.getFocusables(View.FOCUS_FORWARD)) {
                if (target != modernHome && target.isClickable() && target.requestFocus()) break;
            }
            return;
        }
        if (!binding.platformGrid.focusPlatform(platform)) binding.platformShowEmpty.requestFocusFromTouch();
    }

    private void showPlatforms() {
        platformHome = true;
        if (onModernHome()) fillHome();
        pendingGameFocus = -1;
        updateResponsiveToolbar();
        focusPlatformHome();
    }

    private void revealPlatformTab() {
        View tab = binding.libraryPlatformTabs.getChildAt(platform - 1);
        if (tab == null) return;
        tab.post(() -> {
            if (binding == null || platformHome || !tab.isSelected()) return;
            android.widget.HorizontalScrollView strip = binding.libraryPlatformScroll;
            int left = tab.getLeft(), right = tab.getRight() - strip.getWidth();
            strip.scrollTo(Math.max(right, Math.min(left, strip.getScrollX())), 0);
        });
    }

    static int systemFilesHint(int id) {
        switch (id) {
            case 3: return R.string.platform_files_symbian;
            case 4: return R.string.platform_files_ngage;
            case 8: return R.string.platform_files_piece;
            case 9: return R.string.platform_files_gp32;
            case 12: return R.string.platform_files_cybiko;
            case 14: return R.string.platform_files_gamate;
            case 15: return R.string.platform_files_gameking;
            case 16: return R.string.platform_files_palm;
            case 21: return R.string.platform_files_portfolio;
            case 28: return R.string.platform_files_hartung;
            case 29: return R.string.platform_files_epoch;
            case 30: return R.string.platform_files_thumby;
            case 41: return R.string.platform_files_tiger;
            case 49: return R.string.platform_files_zodiac;
            case 48: return R.string.platform_files_newton;
            case 80: return R.string.platform_files_explorer;
            case 79: return R.string.platform_files_didj;
            case 78: return R.string.platform_files_zaurus;
            case 47: return R.string.platform_files_psion;
            case 32: return R.string.platform_files_espboy;
            case 89: return R.string.platform_files_nspire;
            case 77: return R.string.platform_files_wqx;
            case 76: return R.string.platform_files_bbk;
            case 74: return R.string.platform_files_spmp8000;
            case 73: return R.string.platform_files_exen;
            case 71: return R.string.platform_files_mythroad;
            case 69: return R.string.platform_files_picosystem;
            case 68: return R.string.platform_files_hiptop;
            case 62: return R.string.platform_files_nokiageos;
            case 59: return R.string.platform_files_gnex;
            case 53: return R.string.platform_files_leapster;
            case 52: return R.string.platform_files_vsmile;
            case 43: return R.string.platform_files_gamecom;
            case 44: return R.string.platform_files_playdate;
            default: return R.string.platform_no_system;
        }
    }

    private void showEmptyPlatform(int id) {
        int hint = systemFilesHint(id);
        GameMenuDialog dialog = new GameMenuDialog(requireContext(), LibraryQuery.PLATFORMS[id]);
        dialog.useEdgePanel();
        dialog.show();
        dialog.page(LibraryQuery.PLATFORMS[id]);
        dialog.primaryAction(getString(R.string.platform_add_games), R.drawable.ic_add_white, () -> {
            dialog.dismiss();
            enterPlatform(id);
            if (id >= 5 && id != ru.playsoftware.j2meloader.catalog.JskyPackages.SHELF && id != ru.playsoftware.j2meloader.catalog.DojaPackages.SHELF && id != ru.playsoftware.j2meloader.catalog.DojaPackages.STAR_SHELF && id != ru.playsoftware.j2meloader.catalog.EzplusPackages.SHELF) openLastDirectory();
            else {
                GameMenuDialog source = libraryDialog(getString(R.string.platform_add_games));
                source.action(getString(R.string.library_add_game), R.drawable.ic_add_white,
                        () -> { source.dismiss(); openLastDirectory(); });
                source.action(getString(R.string.library_add_folder), R.drawable.ic_setting_folder,
                        () -> { source.dismiss(); openFolderLauncher.launch(null); });
            }
        });
        addSystemInstaller(dialog, id);
        dialog.message(getString(hint));
    }

    static boolean hasSystemInstaller(int id) {
        // Psion chooses the machine before requesting its ROM inside the player.
        return id != 47 && systemFilesHint(id) != R.string.platform_no_system;
    }

    private final ActivityResultLauncher<Intent> archiveLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), this::handleArchiveResult);

    private void handleArchiveResult(androidx.activity.result.ActivityResult result) {
                Intent data = result.getData();
                if (result.getResultCode() != android.app.Activity.RESULT_OK || data == null) return;
                if (modern && data.hasExtra(ArchiveActivity.DESTINATION)) {
                    navigate(data.getIntExtra(ArchiveActivity.DESTINATION, 0));
                    return;
                }
                int shelf = data.getIntExtra("systemShelf", 0);
                if (LibraryNavigation.available(shelf) && hasSystemInstaller(shelf)) openSystemInstaller(shelf);
    }

    private void addSystemInstaller(GameMenuDialog dialog, int id) {
        if (!hasSystemInstaller(id)) return;
        dialog.action(getString(R.string.platform_install_system), R.drawable.ic_setting_folder, () -> {
            dialog.dismiss();
            openSystemInstaller(id);
        });
    }

    private void openSystemInstaller(int id) {
            if (id == 44) openPlaydateCompanion();
            else if (id == 3 || id == 4) openSymbianSystemFiles();
            else if (id == 76) pickBbkFirmware();
            else if (id == 12) {
                GameMenuDialog models = libraryDialog("Cybiko");
                models.action(getString(R.string.platform_brand_cybiko_classic), 0, () -> { models.dismiss(); pickHandheldFiles(id, true, "classic"); });
                models.action(getString(R.string.platform_brand_cybiko_xtreme), 0, () -> { models.dismiss(); pickHandheldFiles(id, true, "xtreme"); });
            } else if (id == 8) {
                GameMenuDialog source = libraryDialog(getString(R.string.system_files_title) + " · P/ECE");
                source.message(getString(R.string.platform_files_piece));
                source.action(getString(R.string.system_add_files), R.drawable.ic_setting_folder,
                        () -> { source.dismiss(); pickHandheldFiles(id, true, null); });
                source.action(getString(R.string.editor_piece_update), 0, () -> {
                    source.dismiss();
                    Intent publisher = new Intent(Intent.ACTION_VIEW, Uri.parse("https://aquaplus.jp/piece/dl/index.html"));
                    try { startActivity(publisher); }
                    catch (android.content.ActivityNotFoundException e) {
                        Toast.makeText(requireContext(), publisher.getDataString(), Toast.LENGTH_LONG).show();
                    }
                });
            } else pickHandheldFiles(id, true, null);
    }

    private void pickBbkFirmware() {
        GameMenuDialog models = libraryDialog(getString(R.string.system_files_title) + " · BBK");
        for (String model : new String[]{"a4980", "a4988"}) {
            models.action(model.toUpperCase(java.util.Locale.ROOT), 0, () -> {
                models.dismiss();
                pickHandheldFiles(76, true, model);
            });
        }
    }

    private void openPlaydateCompanion() {
        startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://github.com/dodola/playdate-emu/releases/tag/v0.3.0-beta.1")));
    }

    private void openSymbianSystemFiles() {
        startActivity(MenuLayout.systemFilesIntent(requireContext()));
    }

    private void enterPlatform(int id) {
        binding.platformGrid.setSearching(false);
        platformHome = false;
        setPlatform(id);
        updateResponsiveToolbar();
        revealPlatformTab();
        if (ru.playsoftware.j2meloader.input.DeviceControls.connected(requireContext())) focusGame(restoredSelection);
    }

	private void showLibraryMenu() {
		GameMenuDialog dialog = libraryDialog(getString(R.string.library_menu_title));
		populateLibraryMenu(dialog);
	}

	private void populateLibraryMenu(GameMenuDialog dialog) {
		dialog.page(getString(R.string.library_menu_title));
		List<AppItem> all = new java.util.ArrayList<>(databaseItems);
		all.addAll(externalItems);
		AppItem last = LibraryQuery.lastPlayed(all);
		if (last != null) dialog.action(getString(R.string.library_play_last, last.getTitle()), android.R.drawable.ic_media_play,
				() -> { dialog.dismiss(); if (platformHome) enterPlatform(LibraryQuery.platform(last)); startApp(last, false); });
		if (!platformHome && platform != 0) dialog.action(getString(R.string.library_collection), R.drawable.ic_list, () -> {
			dialog.dismiss(); showCategoryMenu();
		});
        if (!platformHome && hasSystemInstaller(platform)) {
            addSystemInstaller(dialog, platform);
        } else if ((platformHome || platform == 0) && BuildConfig.SYMBIAN_EXPERIMENT) {
            dialog.action(getString(R.string.settings_system_files), R.drawable.ic_setting_folder,
                    () -> { dialog.dismiss(); openSymbianSystemFiles(); });
        }
		if (!platformHome) addGameViewActions(dialog);
		dialog.action(getString(R.string.library_add_game), R.drawable.ic_add_white, () -> { dialog.dismiss(); openLastDirectory(); });
		dialog.action(getString(R.string.library_add_folder), R.drawable.ic_setting_folder, () -> { dialog.dismiss(); openFolderLauncher.launch(null); });
		dialog.divider();
		dialog.action(getString(R.string.settings_fluxer_account), android.R.drawable.ic_menu_myplaces, () -> {
			dialog.dismiss(); startActivity(new Intent(requireActivity(),
					ru.playsoftware.j2meloader.multiplayer.FluxerAccountActivity.class));
		});
		dialog.action(getString(R.string.social_chats), android.R.drawable.ic_dialog_email, () -> {
			dialog.dismiss(); startActivity(new Intent(requireActivity(),
					ru.playsoftware.j2meloader.multiplayer.FluxerChatsActivity.class));
		});
		dialog.action(getString(R.string.social_friends), android.R.drawable.ic_menu_myplaces, () -> {
			dialog.dismiss(); startActivity(new Intent(requireContext(),
					ru.playsoftware.j2meloader.multiplayer.FluxerChatsActivity.class).putExtra("friends", true));
		});
		dialog.action(getString(R.string.social_lobbies), android.R.drawable.ic_menu_share, () -> {
			dialog.dismiss(); startActivity(new Intent(requireContext(),
					ru.playsoftware.j2meloader.multiplayer.LobbyDirectoryActivity.class));
		});
        dialog.divider();
        dialog.action(getString(R.string.help), android.R.drawable.ic_menu_help, () ->
                HelpDialogFragment.topics(dialog, text -> libraryHelp(dialog, text), () -> populateLibraryMenu(dialog)));
		dialog.action(getString(R.string.settings_title), R.drawable.ic_baseline_tune_24, () -> {
			dialog.dismiss(); startActivity(new Intent(requireActivity(), SettingsActivity.class));
		});
        dialog.action(getString(R.string.abyss_museum), android.R.drawable.ic_menu_gallery, () -> {
            dialog.dismiss();
            openModernMuseum();
        });
        dialog.action(getString(R.string.abyss_archive), android.R.drawable.ic_menu_save, () -> {
            dialog.dismiss(); archiveLauncher.launch(ArchiveActivity.store(requireContext()));
        });
	}

    private void libraryHelp(GameMenuDialog menu, String overview) {
        if (!platformHome && LibraryNavigation.available(platform)) {
            String format = importHint(platform);
            int files = systemFilesHint(platform);
            if (files != R.string.platform_no_system && !format.contains(getString(files))) {
                format += "\n\n" + getString(files);
            }
            menu.message(LibraryQuery.PLATFORMS[platform] + "\n" + format);
            addSystemInstaller(menu, platform);
        } else menu.message(overview);
        menu.action(getString(R.string.library_add_game), R.drawable.ic_add_white,
                () -> { menu.dismiss(); openLastDirectory(); });
        menu.action(getString(R.string.abyss_archive), android.R.drawable.ic_menu_save, () -> {
            menu.dismiss();
            archiveLauncher.launch(ArchiveActivity.store(requireContext()));
        });
    }

	private void addGameViewActions(GameMenuDialog dialog) {
		dialog.action(getString(R.string.library_view_value, getResources().getStringArray(R.array.library_view_modes)[adapter.getDisplayMode()]),
				android.R.drawable.ic_menu_view, () -> {
			dialog.page(getString(R.string.library_view));
			dialog.setBackAction(() -> populateLibraryMenu(dialog));
			String[] modes = {getString(R.string.library_gallery), getString(R.string.library_list), getString(R.string.library_grid)};
			for (int i = 0; i < modes.length; i++) {
				int target = i;
				dialog.action(modes[i], 0, () -> {
					setDisplayMode(target); dialog.dismiss();
					if (ru.playsoftware.j2meloader.input.DeviceControls.connected(requireContext())) focusGame(selectedItem == null ? null : selectedItem.getPath());
				});
			}
		});
		String[] coverFormats = getResources().getStringArray(R.array.library_cover_formats);
		dialog.action(getString(R.string.library_cover_format_value, coverFormats[coverFormat()]), android.R.drawable.ic_menu_gallery, () -> {
			dialog.page(getString(R.string.library_cover_format));
			dialog.setBackAction(() -> populateLibraryMenu(dialog));
			for (int i = 0; i < coverFormats.length; i++) {
				final int value = i;
				dialog.action(coverFormats[i], 0, () -> {
					preferences.edit().putInt(LibraryLayout.COVER_PREFERENCE, value).apply();
					updateLibraryLayout(); dialog.dismiss();
					if (ru.playsoftware.j2meloader.input.DeviceControls.connected(requireContext())) focusGame(selectedItem == null ? null : selectedItem.getPath());
				});
			}
		});
		dialog.action(getString(R.string.library_sort), R.drawable.ic_setting_sort, () -> {
			dialog.page(getString(R.string.library_sort));
			dialog.setBackAction(() -> populateLibraryMenu(dialog));
			dialog.choice(getString(R.string.library_sort_by), getResources().getStringArray(R.array.pref_app_sort_entries),
					appRepository.getSort() & Integer.MAX_VALUE, index -> preferences.edit()
							.putInt(PREF_APP_SORT, index | (appRepository.getSort() & Integer.MIN_VALUE)).apply());
			dialog.toggle(getString(R.string.library_reverse), appRepository.getSort() < 0, checked -> {
				int sort = appRepository.getSort() & Integer.MAX_VALUE;
				preferences.edit().putInt(PREF_APP_SORT, checked ? sort | Integer.MIN_VALUE : sort).apply();
			});
		});
	}

	private void setCategory(int category) {
		if (this.category != category) { saveLibraryLocation(); restoreLocation = true; }
		this.category = category;
        if (modern && category == AppsListAdapter.CATEGORY_FAVORITES && !genreFilter.isEmpty()) {
            genreFilter.clear();
            refreshGenres();
        }
        updateResponsiveToolbar();
        saveNavigation();
		adapter.setCategory(category);
		updateCollectionLabel();
	}

	private void setPlatform(int platform) {
		if (LibraryNavigation.available(platform)) changeLibrary(platform, navigation.category(platform));
    }

    // Zero is LibraryQuery's cross-platform scope. Keep the last real shelf for startup.
    private void changeLibrary(int platform, int collection) {
        if (binding == null) return;
        if (this.platform == platform && category == collection) {
            if (platform == 0 && searchExpanded) closeSearch();
            return;
        }
		saveLibraryLocation();
		if (!restoreLocation) rememberVisibleSelection();
		saveNavigation();
		this.platform = platform;
		restoreLocation = true;
		binding.appsRecycler.clearFocus();
		pendingGameFocus = -1;
		initialGameFocus = true;
		selectedItem = null;
		category = collection;
        if (modern) {
            genreFilter.clear();
            GenrePicker.label(genreButton, genreFilter);
            adapter.genres(GameGenres.get(requireContext()), genreFilter);
        }
        generation = bothNgageGenerations ? navigation.generation(platform) : 0;
		restoredSearch = platform == 0 ? "" : navigation.query(platform);
		restoredSelection = navigation.selection(platform);
		searchExpanded = !restoredSearch.isEmpty() || !genreFilter.isEmpty();
		changingPlatform = true;
		binding.librarySearch.setText(restoredSearch);
		changingPlatform = false;
		adapter.restoreSelection(restoredSelection);
		adapter.setDisplayMode(navigation.view(platform));
		adapter.setQuery(category, platform, generation, restoredSearch);
		saveNavigation();
		applyDisplayMode();
		updateCollectionLabel();
	}
	public void stepPlatform(int direction) {
		if (!platformHome && platform != 0) setPlatform(LibraryNavigation.next(platform, direction));
	}
	public void handleLibraryTrigger(int direction) {
		if (!modern) stepPlatform(direction);
		else if (direction > 0) openModernMuseum();
	}
	private void saveNavigation() {
		if (navigation != null && adapter != null)
			navigation.save(platform, adapter.getDisplayMode(), category, generation, restoredSearch, restoredSelection);
	}

	private void updateCollectionLabel() {
		String label = category == 0 ? getString(R.string.library_all_games) : category == 1 ? getString(R.string.library_recent) : getString(R.string.library_favorites);
		if (modern && !genreFilter.isEmpty() && genreButton != null && genreButton.getVisibility() == View.GONE)
            label = getString(R.string.genre_label) + " · " + genreFilter.size();
        binding.libraryCategory.setText(label);
		binding.libraryCategory.setContentDescription(getString(R.string.library_collection_value, label));
		binding.libraryCategory.setTooltipText(label);
		for (int i = 0; i < binding.libraryPlatformTabs.getChildCount(); i++) {
			View tab = binding.libraryPlatformTabs.getChildAt(i);
			tab.setSelected(i + 1 == platform);
		}
		if (!platformHome && platform != 0) revealPlatformTab();
		binding.libraryGeneration.setVisibility(platform == 4 && bothNgageGenerations ? View.VISIBLE : View.GONE);
		binding.libraryGeneration.setText(getResources().getStringArray(R.array.library_generations)[generation]);
		binding.libraryGeneration.setContentDescription(getString(R.string.library_generation_value, binding.libraryGeneration.getText()));
	}

	private String locationKey() { return "libraryLocation." + category + "." + platform
			+ "." + generation + "." + adapter.getDisplayMode() + "." + restoredSearch; }
	private void saveLibraryLocation() {
		if (binding == null || restoreLocation
				|| binding.appsRecycler.hasPendingAdapterUpdates()) return;
		RecyclerView.LayoutManager manager = binding.appsRecycler.getLayoutManager();
		if (!(manager instanceof LinearLayoutManager)) return;
		int first = ((LinearLayoutManager) manager).findFirstVisibleItemPosition();
		if (first < 0 || first >= adapter.getItemCount()) return;
		View child = manager.findViewByPosition(first);
		preferences.edit().putString(locationKey(), adapter.getItem(first).getPath())
				.putInt(locationKey() + ".offset", child == null ? 0 : manager.getDecoratedTop(child)
						- ((ViewGroup.MarginLayoutParams) child.getLayoutParams()).topMargin
						- binding.appsRecycler.getPaddingTop()).apply();
	}
	private void restoreLibraryLocation() {
		if (binding == null) return;
		String key = locationKey();
		if (!preferences.contains(key) && restoredSearch.isEmpty() && generation == 0)
			key = "libraryLocation." + category + "." + platform;
		String path = preferences.getString(key, null);
		int position = 0;
		for (int i = 0; i < adapter.getItemCount(); i++)
			if (adapter.getItem(i).getPath().equals(path)) { position = i; break; }
		RecyclerView.LayoutManager manager = binding.appsRecycler.getLayoutManager();
		if (manager instanceof LinearLayoutManager)
			((LinearLayoutManager) manager).scrollToPositionWithOffset(position,
					position == 0 && !java.util.Objects.equals(path, adapter.getFirstItem() == null
							? null : adapter.getFirstItem().getPath()) ? 0 : preferences.getInt(key + ".offset", 0));
	}

	private void applyDisplayMode() {
		boolean restoreFocus = !restoreLocation && binding.appsRecycler.hasFocus();
		String focusedPath = selectedItem == null ? null : selectedItem.getPath();
		updateResponsiveToolbar();
		int mode = adapter.getDisplayMode();
		if (mode == AppsListAdapter.MODE_LIST) {
			binding.appsRecycler.setLayoutManager(new LinearLayoutManager(requireContext()));
		} else {
			binding.appsRecycler.setLayoutManager(new GridLayoutManager(requireContext(), calculateSpanCount(mode)));
		}
		binding.viewModeGallery.setSelected(mode == AppsListAdapter.MODE_GALLERY);
		binding.viewModeList.setSelected(mode == AppsListAdapter.MODE_LIST);
		binding.viewModeGrid.setSelected(mode == AppsListAdapter.MODE_GRID);
		if (restoreFocus) binding.appsRecycler.post(() -> focusGame(focusedPath));
	}

	private int calculateSpanCount(int mode) {
		return libraryLayout(mode).columns;
	}

	private int coverFormat() { return LibraryLayout.format(preferences.getInt(LibraryLayout.COVER_PREFERENCE, LibraryLayout.AUTO)); }
	private LibraryLayout libraryLayout(int mode) {
		float density = getResources().getDisplayMetrics().density;
		int width = binding.appsRecycler.getWidth() - binding.appsRecycler.getPaddingLeft() - binding.appsRecycler.getPaddingRight();
		int height = binding.appsRecycler.getHeight() - binding.appsRecycler.getPaddingTop() - binding.appsRecycler.getPaddingBottom();
		return LibraryLayout.calculate(mode, coverFormat(), width > 0 ? Math.round(width / density)
				: getResources().getConfiguration().screenWidthDp - 24, height > 0 ? Math.round(height / density)
				: getResources().getConfiguration().screenHeightDp - 80, getResources().getConfiguration().fontScale);
	}
	private void updateLibraryLayout() {
		boolean restore = !restoreLocation && binding.appsRecycler.hasFocus();
		String path = selectedItem == null ? null : selectedItem.getPath();
		LibraryLayout layout = libraryLayout(adapter.getDisplayMode());
		if (binding.appsRecycler.getLayoutManager() instanceof GridLayoutManager)
			((GridLayoutManager) binding.appsRecycler.getLayoutManager()).setSpanCount(layout.columns);
		adapter.setLibraryLayout(layout);
		if (restore && !binding.appsRecycler.hasFocus()) focusGame(path);
	}


	private void applyConsoleSurfaces() {
		if (modern) {
			ru.playsoftware.j2meloader.ui.MenuBackdrop.apply(binding.libraryRoot);
			binding.libraryScreen.setBackgroundColor(android.graphics.Color.TRANSPARENT);
		} else {
			binding.libraryRoot.setBackground(new ConsoleSurface(requireContext(), ConsoleSurface.Kind.CHASSIS));
			binding.libraryScreen.setBackground(new ConsoleSurface(requireContext(), ConsoleSurface.Kind.SCREEN));
		}
		for (View control : new View[]{binding.librarySearchToggle, binding.railAddGame, binding.librarySocial,
				binding.libraryMenu, binding.librarySearchClose, binding.viewModeGallery, binding.viewModeList,
				binding.viewModeGrid, binding.emptyAddGame}) {
			control.setBackgroundTintList(null);
			control.setDefaultFocusHighlightEnabled(false);
			if (modern) modernHome.toolbarAction(control);
			else control.setBackground(new ConsoleSurface(requireContext(), ConsoleSurface.Kind.KEY));
		}
		if (modern) {
            modernHome.shelfTab(binding.viewModeGallery);
            modernHome.shelfTab(binding.viewModeList);
            modernHome.shelfTab(binding.viewModeGrid);
        }
        for (View control : new View[]{binding.libraryCategory, binding.libraryGeneration}) {
			control.setDefaultFocusHighlightEnabled(false);
			if (modern) modernHome.toolbarAction(control);
			else control.setBackground(new ConsoleSurface(requireContext(), ConsoleSurface.Kind.ROW));
		}
		for (int i = 0; i < binding.libraryPlatformTabs.getChildCount(); i++) {
			TextView tab = (TextView) binding.libraryPlatformTabs.getChildAt(i);
			tab.setDefaultFocusHighlightEnabled(false);
			if (modern) modernHome.shelfTab(tab);
			else tab.setBackground(new ConsoleSurface(requireContext(), ConsoleSurface.Kind.TAB, i));
			tab.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
		}
	}

	private void updateResponsiveToolbar() {
		float density = getResources().getDisplayMetrics().density;
		float width = binding.getRoot().getWidth() > 0 ? binding.getRoot().getWidth() / density : getResources().getConfiguration().screenWidthDp;
		float height = binding.getRoot().getHeight() > 0 ? binding.getRoot().getHeight() / density : getResources().getConfiguration().screenHeightDp;
		float fontScale = getResources().getConfiguration().fontScale;
		boolean shortScreen = width >= 440 && height < 400 && fontScale <= 1.2f;
        boolean global = platform == 0;
        boolean inline = !platformHome && (global ? width / fontScale >= 510 : shortScreen);
        ViewGroup toolsParent = (ViewGroup) binding.libraryTools.getParent();
        ViewGroup wantedParent = inline ? binding.libraryHeader : binding.libraryScreen;
        // In a single row, global collections keep their title and shelves use the category dropdown.
        if (toolsParent != wantedParent || (inline && (toolsParent.indexOfChild(binding.libraryTools) == 0) == global)) {
            toolsParent.removeView(binding.libraryTools);
            boolean expand = inline && !global;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(expand ? 0 : inline ? -2 : -1, dp(48), expand ? 1 : 0);
            if (!inline) lp.setMargins(dp(4), 0, dp(4), 0);
            int index = !inline ? 1 : global ? binding.libraryHeader.indexOfChild(binding.launcherTitle) + 1 : 0;
            wantedParent.addView(binding.libraryTools, index, lp);
        }
		boolean home = onModernHome();
        if (modernHome != null) {
            int side = dp(modern ? ModernHome.gutter(width) - 8 : 0);
            binding.libraryHeader.setPaddingRelative(side, 0, 0, 0);
        }
        if (modernHome != null) modernHome.setVisibility(home ? View.VISIBLE : View.GONE);
        if (homeNavigation != null) {
            homeNavigation.setVisibility(modern ? View.VISIBLE : View.GONE);
            int destination = !platformHome && platform == 0
                    ? (category == AppsListAdapter.CATEGORY_FAVORITES ? R.string.library_favorites : R.string.modern_home)
                    : allPlatforms || !platformHome ? R.string.platform_launcher : R.string.modern_home;
            modernHome.selectDestination(homeNavigation, destination);
        }
        binding.platformGrid.setVisibility(platformHome && !home ? View.VISIBLE : View.GONE);
        binding.platformShowEmpty.setVisibility(platformHome && !home && !binding.platformGrid.isSearching() ? View.VISIBLE : View.GONE);
        binding.libraryScreen.setVisibility(platformHome ? View.GONE : View.VISIBLE);
        binding.libraryPlatformScroll.setVisibility(platformHome || platform == 0 ? View.GONE : View.VISIBLE);
        if (museumLink != null) {
            museumLink.setVisibility(home ? View.VISIBLE : View.GONE);
            boolean caption = width / fontScale >= 420;
            museumLink.setText(caption ? getString(R.string.abyss_museum) : "");
            museumLink.setCompoundDrawablePadding(caption ? dp(4) : 0);
        }
        if (modern && genreButton != null) {
            boolean room = (width - (inline ? 144 : 0)) / fontScale >= 400 && !(platform == 4 && bothNgageGenerations);
            int visibility = !global && room && category != AppsListAdapter.CATEGORY_FAVORITES ? View.VISIBLE : View.GONE;
            if (genreButton.getVisibility() != visibility) {
                genreButton.setVisibility(visibility);
                updateCollectionLabel();
            }
            genreButton.setMaxWidth(dp(width < 400 ? 80 : 112));
        }
        binding.libraryCategory.setVisibility(global ? View.GONE : View.VISIBLE);
        boolean parentAvailable = launcherEnabled() && requireActivity().getIntent().getData() == null;
        binding.platformUp.setVisibility(!modern && !platformHome && parentAvailable ? View.VISIBLE : View.GONE);
        int collection = !platformHome && platform == 0 ? category : binding.platformGrid.collectionCategory();
        int title = collection == AppsListAdapter.CATEGORY_FAVORITES ? R.string.library_favorites
                : collection == AppsListAdapter.CATEGORY_RECENT ? R.string.library_recent : R.string.platform_launcher;
        binding.launcherTitle.setText(!home && (platformHome || platform == 0) ? title : R.string.platform_library_brand);
        binding.launcherTitle.setVisibility(shortScreen && !platformHome && platform != 0 ? View.GONE : View.VISIBLE);
		compactLibrary = LibraryLayout.compact(width, height, fontScale);
		adapter.setCompact(compactLibrary && height < 600);
		binding.libraryCount.setVisibility(global || (!shortScreen && width >= 560 && fontScale <= 1.3f) ? View.VISIBLE : View.GONE);
        LinearLayout.LayoutParams count = (LinearLayout.LayoutParams) binding.libraryCount.getLayoutParams();
        float weight = global && !inline ? 1 : 0;
        if (count.weight != weight) {
            count.weight = weight;
            count.width = weight > 0 ? 0 : -2;
            binding.libraryCount.setGravity(weight > 0 ? android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL : android.view.Gravity.CENTER);
            binding.libraryCount.setLayoutParams(count);
        }
		// Secondary commands remain in the menu when a narrow viewport cannot fit them.
		boolean roomForAdd = platformHome || (!shortScreen && width >= 340 && fontScale <= 1.5f);
        if (modern) roomForAdd = true;
        int size = dp(modern ? ModernHome.actionSize(width) : 48);
        for (View button : new View[]{binding.librarySearchToggle, binding.railAddGame, binding.librarySocial, binding.libraryMenu}) {
            if (button.getLayoutParams().width != size) {
                button.getLayoutParams().width = size;
                button.requestLayout();
            }
        }
        binding.railAddGame.setVisibility(roomForAdd ? View.VISIBLE : View.GONE);
		binding.librarySearchRow.setVisibility(searchExpanded || !restoredSearch.isEmpty() ? View.VISIBLE : View.GONE);
		if (searchBack != null) searchBack.setEnabled(!platformHome && (searchExpanded || !restoredSearch.isEmpty()));
        if (platformBack != null) platformBack.setEnabled(platformHome
                ? binding.platformGrid.isSearching() || (modern && allPlatforms)
                : parentAvailable || (modern && (global || allPlatforms)));
		binding.librarySearchToggle.setSelected(platformHome ? binding.platformGrid.isSearching() : searchExpanded || !restoredSearch.isEmpty());
		int visibleTabs = 0;
		for (int id = 1; id < LibraryQuery.PLATFORMS.length; id++)
			if (LibraryNavigation.available(id)) visibleTabs++;
		int tabWidth = dp(Math.max(112, Math.round(112 * fontScale)));
		for (int i = 0; i < binding.libraryPlatformTabs.getChildCount(); i++) {
			TextView tab = (TextView) binding.libraryPlatformTabs.getChildAt(i);
			LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) tab.getLayoutParams();
			int labelWidth = (int) Math.ceil(tab.getPaint().measureText(tab.getText().toString()))
                    + tab.getPaddingLeft() + tab.getPaddingRight();
            int desired = Math.max(labelWidth, Math.max(tabWidth, dp(Math.round((width - 24) / visibleTabs))));
			if (lp.width != desired) { lp.width = desired; lp.weight = 0; tab.setLayoutParams(lp); }
		}
		binding.launcherTitle.setTypeface("retro".equals(ru.playsoftware.j2meloader.ui.AppPalette.selected(requireContext()))
				? android.graphics.Typeface.MONOSPACE : android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD);
		binding.launcherTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
	}

	@Override
	public void onConfigurationChanged(@NonNull Configuration newConfig) {
		super.onConfigurationChanged(newConfig);
		saveLibraryLocation();
		applyDisplayMode();
		restoreLibraryLocation();
	}

	private void alertDbError(Throwable throwable) {
		Activity activity = getActivity();
		if (activity == null) {
			Log.e(TAG, "Db error detected", throwable);
			return;
		}
		if (throwable instanceof SQLiteDiskIOException) {
			Toast.makeText(activity, R.string.error_disk_io, Toast.LENGTH_SHORT).show();
		} else {
			String msg = activity.getString(R.string.error) + ": " + throwable.getMessage();
			Toast.makeText(activity, msg, Toast.LENGTH_SHORT).show();
		}
	}

	private void onPickFileResult(Uri uri) {
		if (uri == null) {
			return;
		}
		preferences.edit()
				.putString(Constants.PREF_LAST_PATH, FilteredFilePickerFragment.getLastPath())
				.apply();
		ru.playsoftware.j2meloader.catalog.AdditionalGames.install(requireContext(), getParentFragmentManager(), uri, false, false, platform);
	}

	private void onPickFolderResult(Uri uri) {
		if (uri == null) {
			return;
		}
		try {
			requireContext().getContentResolver().takePersistableUriPermission(uri,
					Intent.FLAG_GRANT_READ_URI_PERMISSION);
		} catch (SecurityException ignored) {
		}
        FolderScanDialog.create(uri).show(getParentFragmentManager(), "folder-scan");
	}

	private void selectArtworkTarget(AppItem item, boolean icon) throws IOException {
		artworkLocation = artworkDirectory(item).getAbsolutePath();
		artworkTargetId = item.getId();
		artworkPlatform = artworkPlatform(item);
		artworkPath = item.getPath();
		pickingIcon = icon;
	}

	private void onArtworkPicked(Uri uri) {
		int targetId = artworkTargetId;
		boolean icon = pickingIcon;
		int platform = artworkPlatform;
		String path = artworkPath, location = artworkLocation;
		artworkPath = null;
		artworkLocation = null;
		if (uri == null || path == null || location == null) return;
		Context context = requireContext().getApplicationContext();
		folderExecutor.execute(() -> {
			try (InputStream input = context.getContentResolver().openInputStream(uri)) {
				if (input == null) throw new IOException("Unable to open image");
				byte[] image = GameArtwork.prepareUserImage(input);
				AppItem target = findArtworkTarget(context, targetId, platform, path, location);
				File directory = artworkDirectory(target);
				GameArtwork.storeUserImage(directory, icon, image);
				artworkChanged(target, directory);
			} catch (IOException | SecurityException | IllegalStateException e) {
				showArtworkError(context, e);
			}
		});
	}

	private int artworkPlatform(AppItem item) {
		return item instanceof ExternalLibrary.Item ? ((ExternalLibrary.Item) item).platformId() : 0;
	}

	private AppItem findArtworkTarget(Context context, int id, int platform, String path, String location) throws IOException {
		if (platform != 0) {
			for (AppItem item : ExternalLibrary.readPlatform(context, platform)) {
				if (artworkPlatform(item) == platform && path.equals(item.getPath())
						&& location.equals(artworkDirectory(item).getAbsolutePath())) return item;
			}
		} else {
			AppItem item = appRepository.get(id);
			if (item != null && "ready".equals(item.getPreparationState()) && path.equals(item.getPath())
					&& artworkDirectory(item).isDirectory()
					&& location.equals(artworkDirectory(item).getAbsolutePath())) return item;
		}
		throw new IOException("Game is no longer available");
	}

	private File artworkDirectory(AppItem item) throws IOException {
		File directory = item instanceof ExternalLibrary.Item
				? ((ExternalLibrary.Item) item).getArtworkDirectory() : new File(item.getPathExt());
		if (directory == null) throw new IOException("This library does not support custom artwork");
		return directory;
	}

	private void artworkChanged(AppItem target, File directory) throws IOException {
        Context context = requireContext().getApplicationContext();
		if (target instanceof ExternalLibrary.Item) {
			new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
				if (binding == null) return;
				for (int i = 0; i < externalItems.size(); i++) {
					AppItem card = externalItems.get(i);
					if (artworkPlatform(card) == artworkPlatform(target) && card.getPath().equals(target.getPath())
							&& directory.equals(((ExternalLibrary.Item) card).getArtworkDirectory())) {
						externalItems = new java.util.ArrayList<>(externalItems);
						externalItems.set(i, target);
						publishLibrary();
						break;
					}
				}
			});
		} else {
			GameArtwork.applyPaths(target, directory);
			if (!appRepository.updateArtwork(target)) throw new IOException("Game is no longer available");
		}
        GameShortcuts.refresh(context, target);
	}

	private void showArtworkMenu(AppItem item) {
		GameMenuDialog dialog = new GameMenuDialog(requireContext(), item.getTitle());
		dialog.show();
		populateArtworkMenu(dialog, item);
	}

	private void populateArtworkMenu(GameMenuDialog dialog, AppItem item) {
		dialog.page(getString(R.string.library_artwork));
		for (boolean icon : new boolean[]{true, false}) {
			dialog.action(icon ? getString(R.string.library_icon) : getString(R.string.library_cover), android.R.drawable.ic_menu_gallery, () -> {
				dialog.page(icon ? getString(R.string.library_icon) : getString(R.string.library_cover));
				dialog.setBackAction(() -> populateArtworkMenu(dialog, item));
				dialog.action(getString(R.string.library_choose_image), android.R.drawable.ic_menu_gallery, () -> {
					dialog.dismiss();
					try {
						selectArtworkTarget(item, icon);
					} catch (IOException error) {
						showArtworkError(requireContext(), error);
						return;
					}
					artworkLauncher.launch("image/*");
				});
				dialog.action(getString(R.string.library_use_automatic), android.R.drawable.ic_menu_revert, () -> {
					dialog.dismiss(); refreshArtwork(item, icon ? GameArtwork.USER_ICON : GameArtwork.USER_COVER);
				});
			});
		}
		if (!(item instanceof ExternalLibrary.Item) && new File(item.getPathExt(), Config.MIDLET_RES_FILE).isFile()) {
			dialog.action(getString(R.string.library_refresh_art), android.R.drawable.ic_popup_sync, () -> {
				dialog.confirmationPage(getString(R.string.library_refresh_art_question));
				dialog.setBackAction(() -> populateArtworkMenu(dialog, item));
				dialog.action(getString(R.string.library_replace_legacy_art), 0, () -> {
					dialog.dismiss(); refreshArtwork(item, null);
				});
				dialog.action(getString(R.string.game_cancel), 0, dialog::dismiss);
			});
		}
	}

	private void refreshArtwork(AppItem target, String reset) {
		Context context = requireContext().getApplicationContext();
		String location;
		try {
			location = artworkDirectory(target).getAbsolutePath();
		} catch (IOException e) {
			showArtworkError(context, e);
			return;
		}
		folderExecutor.execute(() -> {
			try {
				AppItem current = findArtworkTarget(context, target.getId(), artworkPlatform(target),
						target.getPath(), location);
				File directory = artworkDirectory(current);
				if (current instanceof ExternalLibrary.Item) {
					if (reset != null) java.nio.file.Files.deleteIfExists(new File(directory, reset).toPath());
					artworkChanged(current, directory);
					return;
				}
				if (GameArtwork.USER_ICON.equals(reset) && new File(directory, Config.MIDLET_RES_FILE).isFile()
						&& !new File(directory, GameArtwork.AUTO_MARKER).exists()
						&& !new File(directory, GameArtwork.USER_COVER).exists()) {
					File cover = new File(directory, "cover.png");
					if (cover.isFile()) java.nio.file.Files.copy(cover.toPath(),
							new File(directory, GameArtwork.USER_COVER).toPath());
				}
				if (new File(directory, Config.MIDLET_RES_FILE).isFile()) GameArtwork.refresh(directory);
				if (reset != null) java.nio.file.Files.deleteIfExists(new File(directory, reset).toPath());
				artworkChanged(current, directory);
			} catch (IOException | IllegalStateException | SecurityException e) { showArtworkError(context, e); }
		});
	}

	private void showArtworkError(Context context, Exception e) {
		Log.w(TAG, "Artwork update failed", e);
		new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
				Toast.makeText(context, context.getString(R.string.library_artwork_failed), Toast.LENGTH_SHORT).show());
	}

	@Override public void onSaveInstanceState(@NonNull Bundle state) {
		saveLibraryLocation();
		if (!restoreLocation) rememberVisibleSelection();
		saveNavigation();
		super.onSaveInstanceState(state);
        Bundle settings = cardPages == null ? pendingCard : cardPages.snapshot();
        if (settings != null && cardPages != null) settings.putString("app", cardPath);
        state.putBundle("cardSettings", settings);
        state.putInt("pickerPlatform", pickerPlatform);
        state.putBoolean("pickingSystemFiles", pickingSystemFiles);
        state.putString("pickerModel", pickerModel);
        state.putBoolean("platformHome", platformHome);
        state.putBoolean("globalLibrary", platform == 0);
        state.putBoolean("allPlatforms", allPlatforms);
        if (platformHome && binding != null && binding.platformGrid.isSearching()) {
            state.putString("platformSearch", binding.platformGrid.query());
            state.putStringArrayList("allGenres",binding.platformGrid.genreSelection());
            state.putInt("homeCollection", binding.platformGrid.collectionCategory());
        }
        state.putString("launcherLink", pendingLauncherLink);
		state.putInt("artworkTargetId", artworkTargetId);
		state.putInt("artworkPlatform", artworkPlatform);
		state.putString("artworkPath", artworkPath);
		state.putString("artworkLocation", artworkLocation);
		state.putBoolean("pickingIcon", pickingIcon);
		state.putStringArrayList("genres",new java.util.ArrayList<>(genreFilter));
        state.putBoolean("searchExpanded", searchExpanded);
		state.putString("searchQuery", binding == null ? restoredSearch : binding.librarySearch.getText().toString());
		state.putInt("libraryCategory", category);
	}

	private void alertRename(AppItem item) {
		GameMenuDialog dialog = new GameMenuDialog(requireContext(), item.getTitle());
		dialog.show(); dialog.page(getString(R.string.library_card_title));
		EditText editText = dialog.textInput(getString(R.string.library_game_title), item.getTitle());
		dialog.action(getString(R.string.library_save), android.R.drawable.ic_menu_save, () -> {
					String title = editText.getText().toString().trim();
					if (title.equals("")) {
						editText.setError(getString(R.string.library_enter_title));
						editText.requestFocus();
					} else {
						if (item instanceof ExternalLibrary.Item) {
							try {
								((ExternalLibrary.Item) item).rename(title);
							} catch (java.io.IOException e) {
								editText.setError(getString(R.string.library_save_title_failed, e.getMessage()));
								return;
							}
							publishLibrary();
						} else {
							item.setTitle(title);
							appRepository.update(item);
						}
                        GameShortcuts.refresh(requireContext(), item);
						dialog.dismiss();
					}
		});
		dialog.action(getString(R.string.game_cancel), android.R.drawable.ic_menu_close_clear_cancel, dialog::dismiss);
	}

	private void alertDelete(AppItem item) {
		ru.playsoftware.j2meloader.input.GameMenuDialog dialog =
				new ru.playsoftware.j2meloader.input.GameMenuDialog(requireActivity(), item.getTitle());
		dialog.show(); dialog.confirmationPage(getString(R.string.library_delete_question));
		dialog.message(getString(R.string.library_delete_warning));
		dialog.action(getString(R.string.game_cancel), android.R.drawable.ic_menu_close_clear_cancel, dialog::dismiss);
		dialog.action(getString(R.string.library_delete), android.R.drawable.ic_menu_delete, () -> {
			dialog.dismiss();
			String shortcut = GameShortcuts.id(requireContext(), item, LibraryQuery.platform(item));
			AppUtils.deleteApp(item);
			appRepository.delete(item);
            GameShortcuts.deleted(requireContext(), shortcut);
		});
	}

	@Override
	public void onAppClicked(AppItem item) {
		startApp(item, false);
	}

	@Override
	public void onAppFocused(AppItem item) {
		updateDetail(item);
	}

	@Override
	public void onAppActionsRequested(View anchor, AppItem item) {
		showActions(anchor, item);
	}

	private void startApp(AppItem item, boolean showSettings) {
		updateDetail(item);
		rememberSelection(item);
		saveLibraryLocation();
        playInstalled(item, showSettings);
    }

    private void playInstalled(AppItem item, boolean showSettings) {
        if (item instanceof ExternalLibrary.Item) {
            ((ExternalLibrary.Item) item).launch(requireActivity(), showSettings);
            return;
        }
		if (!"ready".equals(item.getPreparationState()) && item.getSourceUri() != null) {
			ru.playsoftware.j2meloader.catalog.AdditionalGames.install(requireContext(), getParentFragmentManager(),
					Uri.parse(item.getSourceUri()), true, false, LibraryQuery.platform(item));
			return;
		}
		if (!showSettings) {
			appRepository.recordLaunch(item);
		}
		Config.startApp(requireActivity(), item.getTitle(), item.getPathExt(), showSettings);
	}

	private void toggleSelectedFavorite() {
		if (selectedItem == null) {
			return;
		}
		toggleFavorite(selectedItem);
	}
	private void toggleFavorite(AppItem item) {
		if (item instanceof ExternalLibrary.Item) {
			((ExternalLibrary.Item) item).favorite();
			publishLibrary();
		} else appRepository.toggleFavorite(item);
	}
	private void rememberSelection(AppItem item) {
		if (item == null) return;
		restoredSelection = item.getPath();
		adapter.restoreSelection(restoredSelection);
		saveNavigation();
	}
	private void rememberVisibleSelection() {
		AppItem item = selectedItem;
		if (binding != null && binding.appsRecycler.getLayoutManager() instanceof LinearLayoutManager) {
			LinearLayoutManager manager = (LinearLayoutManager) binding.appsRecycler.getLayoutManager();
			int first = manager.findFirstVisibleItemPosition(), last = manager.findLastVisibleItemPosition();
			boolean visible = false;
			for (int i = Math.max(0, first); i <= last && i < adapter.getItemCount(); i++)
				visible |= item != null && item.getPath().equals(adapter.getItem(i).getPath());
			if (!visible && first >= 0 && first < adapter.getItemCount()) item = adapter.getItem(first);
		}
		rememberSelection(item);
	}

	public boolean handleControllerKey(int keyCode) {
		if (binding == null) return false;
		if (platformHome) {
            if (!binding.platformGrid.isSearching() && binding.getRoot().findFocus() == null
                    && ru.playsoftware.j2meloader.input.ControllerInput.direction(keyCode) != 0) {
                focusPlatformHome();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_BUTTON_X) {
                View focus = binding.getRoot().findFocus();
                AppItem result = binding.platformGrid.focusedResult();
                if (result != null) { showActions(binding.platformGrid,result); return true; }
                return onModernHome() ? focus != null && focus.isLongClickable() && focus.performLongClick()
                        : binding.platformGrid.openFocusedHistory();
            }
            if (keyCode == KeyEvent.KEYCODE_BUTTON_START || keyCode == KeyEvent.KEYCODE_MENU) {
                showLibraryMenu();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_BUTTON_A) {
                if (binding.platformGrid.openSelectedResult()) return true;
                View focus = binding.getRoot().findFocus();
                if (focus == null) focusPlatformHome();
                else if (focus.isClickable()) focus.performClick();
                else return false;
                return true;
            }
            return false;
        }
        View dockFocus = homeNavigation == null ? null : homeNavigation.findFocus();
        if (modern && dockFocus != null && keyCode == KeyEvent.KEYCODE_BUTTON_A)
            return dockFocus.performClick();
        if (restoreLocation && keyCode == KeyEvent.KEYCODE_BUTTON_A) return true;
		if (binding.getRoot().findFocus() == null) {
			if (keyCode == KeyEvent.KEYCODE_BUTTON_A && selectedItem != null) {
				startApp(selectedItem, false);
				return true;
			}
			if (ru.playsoftware.j2meloader.input.ControllerInput.direction(keyCode) != 0) {
				focusGame(selectedItem == null ? null : selectedItem.getPath());
				return true;
			}
		}
		if (keyCode == KeyEvent.KEYCODE_BUTTON_START || keyCode == KeyEvent.KEYCODE_MENU) {
			showLibraryMenu();
			return true;
		}
		if (keyCode == KeyEvent.KEYCODE_BUTTON_B && binding.librarySearchRow.getVisibility() == View.VISIBLE) {
			closeSearch();
			return true;
		}
		if (keyCode == KeyEvent.KEYCODE_BUTTON_X && selectedItem != null && !restoreLocation) {
			View focus = binding.appsRecycler.findFocus();
			showActions(focus != null ? focus : binding.appsRecycler, selectedItem);
			return true;
		}
		if (keyCode == KeyEvent.KEYCODE_BUTTON_Y) {
			if (!restoreLocation) toggleSelectedFavorite();
			return true;
		}
		if (keyCode == KeyEvent.KEYCODE_BUTTON_L1 || keyCode == KeyEvent.KEYCODE_BUTTON_R1) {
			int direction = keyCode == KeyEvent.KEYCODE_BUTTON_R1 ? 1 : -1;
			int next = (adapter.getDisplayMode() + direction + 3) % 3;
			String path = selectedItem == null ? null : selectedItem.getPath();
			setDisplayMode(next);
			focusGame(path);
			return true;
		}
		return false;
	}

	private void showActions(View anchor, AppItem appItem) {
        if (!platformHome) {
            updateDetail(appItem);
            rememberSelection(appItem);
            saveLibraryLocation();
        }
        if (contextMenu != null) contextMenu.dismiss();
        GameMenuDialog dialog = new GameMenuDialog(requireContext(), appItem.getTitle());
        cardPages = null;
        contextMenu = dialog;
        dialog.useEdgePanel(); dialog.show();
        dialog.artwork(appItem.getImagePathExt(), appItem.getCoverPathExt());
        dialog.setOnDismissListener(d -> {
            if (contextMenu == dialog) { contextMenu = null; cardPages = null; }
            if (binding != null && isAdded() && ru.playsoftware.j2meloader.input.DeviceControls.connected(requireContext())) {
                if (platformHome) binding.platformGrid.focusCollection();
                else focusGame(appItem.getPath());
            }
        });
        populateGameActions(dialog, appItem);
    }

    private GameMenuDialog contextMenu;
    private ru.playsoftware.j2meloader.config.GameSettingsPages cardPages;
    private Bundle pendingCard;
    private String cardPath;
    private ru.playsoftware.j2meloader.input.MapperDialog contextMapper;

    private void populateGameActions(GameMenuDialog dialog, AppItem item) {
        cardPages = null;
        dialog.page(getString(R.string.library_actions));
        dialog.primaryAction(getString(SetupDialog.playLabel(requireContext(), item, R.string.library_play)), android.R.drawable.ic_media_play, () -> { dialog.dismiss(); startApp(item, false); });
        if (item instanceof ExternalLibrary.Item) {
            Intent launcher = ((ExternalLibrary.Item) item).platformLauncher(requireContext());
            if (launcher != null) dialog.action(getString(R.string.library_open_platform_launcher, item.getAuthor()),
                    android.R.drawable.ic_media_play, () -> { dialog.dismiss(); startActivity(launcher); });
        } else {
            ru.playsoftware.j2meloader.multiplayer.PlayTogether.action(dialog, item.getPathExt(), this::startActivity);
        }
        if (!(item instanceof ExternalLibrary.Item) || ((ExternalLibrary.Item) item).supportsGameSettings()) {
            dialog.action(getString(R.string.game_display), R.drawable.ic_quick_size, () -> showCardSettings(dialog, item, false));
            dialog.action(getString(R.string.game_controls), R.drawable.ic_action_keyboard, () -> showCardSettings(dialog, item, true));
        }
        dialog.divider();
        dialog.action(getString(R.string.library_information), android.R.drawable.ic_menu_info_details, () -> {
            dialog.page(getString(R.string.library_information));
            genreActions(dialog,item);
            dialog.setBackAction(() -> populateGameActions(dialog, item));
        });
        dialog.action(getString(R.string.genre_edit),android.R.drawable.ic_menu_edit,
                () -> GenrePicker.edit(requireContext(), item, this::refreshGenres));
        dialog.action(item.isFavorite() ? getString(R.string.library_remove_favorite) : getString(R.string.library_add_favorite), android.R.drawable.btn_star, () -> {
            toggleFavorite(item); dialog.dismiss();
        });
        dialog.action(getString(R.string.game_more), R.drawable.ic_library_ellipsis_vertical, () -> populateGameMore(dialog, item));
    }

    private void populateGameMore(GameMenuDialog dialog, AppItem appItem) {
        dialog.page(getString(R.string.game_more));
        dialog.setBackAction(() -> populateGameActions(dialog, appItem));
        dialog.action(getString(R.string.library_edit_card), android.R.drawable.ic_menu_edit, () -> populateEditCard(dialog, appItem,
                () -> populateGameMore(dialog, appItem)));
        if (ShortcutManagerCompat.isRequestPinShortcutSupported(requireContext())
                && GameShortcuts.launchable(requireContext(), appItem, LibraryQuery.platform(appItem))) {
            dialog.action(getString(R.string.action_context_shortcut), 0, () -> {
                dialog.dismiss();
                ShortcutManagerCompat.requestPinShortcut(requireContext(), GameShortcuts.info(requireContext(), appItem), null);
            });
        }
        if (appItem instanceof ExternalLibrary.Item) {
            ExternalLibrary.Item item = (ExternalLibrary.Item) appItem;
            if (item.platformId() >= 5) {
                dialog.action(getString(R.string.library_delete), android.R.drawable.ic_menu_delete, () -> {
                    dialog.confirmationPage(getString(R.string.library_delete_question));
                    dialog.message(item.getTitle());
                    dialog.action(getString(R.string.library_delete), android.R.drawable.ic_menu_delete, () -> {
                        try {
                            String key = GameShortcuts.id(requireContext(), item, item.platformId());
                            item.removePackage();
                            GameShortcuts.deleted(requireContext(), key);
                            dialog.dismiss(); reloadExternalLibrary();
                        }
                        catch (IOException error) { dialog.message(error.getMessage()); }
                    });
                    dialog.setBackAction(() -> populateGameMore(dialog, item));
                });
                return;
            }
            dialog.action(getString(R.string.library_launch_export), android.R.drawable.ic_menu_save, () -> {
                try {
                    pendingLauncherLink = ru.playsoftware.j2meloader.catalog.LauncherLink.encode(
                            requireContext().getPackageName(), item.getPath());
                    dialog.dismiss();
                    launcherLinkExporter.launch(item.getTitle().replaceAll("[/\\\\:*?\"<>|]", "_") + ".abyssme");
                } catch (IOException error) { dialog.message(error.getMessage()); }
            });
            dialog.action(getString(R.string.settings_system_files), R.drawable.ic_baseline_tune_24, () -> { dialog.dismiss(); startApp(item, true); });
            if(item.supportsUninstallReview()) dialog.action(getString(R.string.library_uninstall_phone), android.R.drawable.ic_menu_delete,
                    () -> { dialog.dismiss(); item.uninstall(requireActivity()); });
            return;
        }
        PopupMenu popup = new PopupMenu(requireContext(), binding.libraryMenu);
		popup.inflate(R.menu.context_main);
		Menu menu = popup.getMenu();
		menu.removeItem(R.id.action_context_shortcut);
		if (!new File(appItem.getPathExt() + Config.MIDLET_RES_FILE).exists()) {
			menu.findItem(R.id.action_context_reinstall).setVisible(false);
			menu.findItem(R.id.action_context_artwork).setVisible(false);
		}
		if (ru.playsoftware.j2meloader.catalog.AdditionalGames.isManaged(new File(appItem.getPathExt()))) {
			menu.findItem(R.id.action_context_artwork).setVisible(true);
		}
		PopupMenu.OnMenuItemClickListener action = item -> {
			int itemId = item.getItemId();
			if (itemId == R.id.action_context_information) {
                showGameInformation(appItem);
			} else if (itemId == R.id.action_context_rename) {
				showEditCard(appItem);
			} else if (itemId == R.id.action_context_settings) {
				startApp(appItem, true);
			} else if (itemId == R.id.action_context_artwork) {
				showArtworkMenu(appItem);
			} else if (itemId == R.id.action_context_reinstall) {
				InstallerDialog.newInstance(appItem.getId()).show(getParentFragmentManager(), "installer");
			} else if (itemId == R.id.action_context_delete) {
				alertDelete(appItem);
			} else {
				return false;
			}
			return true;
		};
		{
			dialog.action(getString(R.string.settings_title), R.drawable.ic_baseline_tune_24, () -> {
				dialog.dismiss(); startApp(appItem, true);
			});
			for (int i = 0; i < menu.size(); i++) {
				MenuItem item = menu.getItem(i);
				if (item.isVisible() && item.getItemId() != R.id.action_context_settings
						&& item.getItemId() != R.id.action_context_information
						&& item.getItemId() != R.id.action_context_rename
						&& item.getItemId() != R.id.action_context_artwork) dialog.action(item.getTitle().toString(), 0, () -> {
					dialog.dismiss(); action.onMenuItemClick(item);
				});
			}
		}
	}

	private void showEditCard(AppItem item) {
		GameMenuDialog dialog = new GameMenuDialog(requireContext(), item.getTitle());
		dialog.useEdgePanel(); dialog.show();
		populateEditCard(dialog, item, null);
	}

	private void populateEditCard(GameMenuDialog dialog, AppItem item, Runnable back) {
		dialog.page(getString(R.string.library_edit_card));
		dialog.setBackAction(back);
		dialog.action(getString(R.string.library_card_title), android.R.drawable.ic_menu_edit, () -> { dialog.dismiss(); alertRename(item); });
		boolean artworkAvailable = item instanceof ExternalLibrary.Item
				? ((ExternalLibrary.Item) item).getArtworkDirectory() != null
				: new File(item.getPathExt(), Config.MIDLET_RES_FILE).isFile()
						|| ru.playsoftware.j2meloader.catalog.AdditionalGames.isManaged(new File(item.getPathExt()));
		if (artworkAvailable)
			dialog.action(getString(R.string.library_artwork), android.R.drawable.ic_menu_gallery, () -> { dialog.dismiss(); showArtworkMenu(item); });
	}

    private void showCardSettings(GameMenuDialog dialog, AppItem item, boolean controls) {
        File app = new File(item.getPathExt());
        ExternalLibrary.Item external = item instanceof ExternalLibrary.Item ? (ExternalLibrary.Item) item : null;
        ru.playsoftware.j2meloader.config.ProfileModel profile;
        try {
            if (external != null) profile = external.loadGameSettings();
            else {
                File dir = new File(app.getParentFile().getParentFile(), "configs/" + app.getName());
                // Do not materialize a stock config before the first compatibility probe.
                if (!new File(dir, Config.MIDLET_CONFIG_FILE).isFile()
                        && !ru.playsoftware.j2meloader.catalog.AdditionalGames.isManaged(app)) {
                    dialog.dismiss();
                    Config.openGameSettings(requireActivity(), item.getTitle(), app.getPath(), controls);
                    return;
                }
                profile = ru.playsoftware.j2meloader.config.ProfilesManager.openGameConfig(dir);
            }
        } catch (IOException error) { dialog.message(getString(R.string.library_settings_load_failed)); return; }
        if (profile == null) { dialog.dismiss(); startApp(item, true); return; }
        ru.playsoftware.j2meloader.config.GameSettingsPages pages = new ru.playsoftware.j2meloader.config.GameSettingsPages(
                dialog, profile, false, external == null && !ru.playsoftware.j2meloader.catalog.AdditionalGames.isManaged(app),
                new ru.playsoftware.j2meloader.config.GameSettingsPages.Host() {
                    public boolean supportsCompactBar() { return external == null || external.platformId() == 3 || external.platformId() == 4; }
                    public void preview(ru.playsoftware.j2meloader.config.ProfileModel draft) {
                        try {
                            if (external != null && SetupDialog.offer(requireActivity(), external, draft)) return;
                            ru.playsoftware.j2meloader.config.SettingsTrial.launch(draft, () -> {
                                if (external == null) startApp(item, false);
                                else {
                                    updateDetail(item);
                                    rememberSelection(item);
                                    saveLibraryLocation();
                                    external.launchTrial(requireActivity());
                                }
                            });
                            dialog.dismiss();
                        } catch (Exception error) { dialog.message(getString(R.string.library_settings_prepare_failed)); }
                    }
                    public boolean mophunTuning() { return external == null || external.platformId() < 5; }
                    public void mapping(ru.playsoftware.j2meloader.config.ProfileModel draft, Runnable back) {
                        dialog.hide();
                        contextMapper = new ru.playsoftware.j2meloader.input.MapperDialog(requireContext(), item.getTitle(), draft, () -> {
                            contextMapper = null;
                            if (binding != null && contextMenu == dialog) { dialog.show(); back.run(); }
                        });
                        contextMapper.show();
                    }
                    public void advanced() {
                        dialog.dismiss();
                        startActivity(new Intent(Intent.ACTION_EDIT, Uri.parse(item.getPathExt()), requireContext(), ConfigActivity.class)
                                .putExtra(KEY_MIDLET_NAME, item.getTitle()));
                    }
                    public void back() { populateGameActions(dialog, item); }
                });
        pages.setHomeAction(() -> populateGameActions(dialog, item));
        cardPages = pages;
        cardPath = item.getPathExt();
        Runnable display = () -> { if (external != null) external.displaySettings(pages); else pages.display(); };
        if (pendingCard != null && cardPath.equals(pendingCard.getString("app"))) pages.restore(pendingCard, display);
        else if (controls) pages.controls();
        else display.run();
    }

    private void openPinnedGame() {
        Activity activity = requireActivity();
        Intent request = activity.getIntent();
        if (!GameShortcuts.requested(activity, request)) return;
        String key = request.getStringExtra(GameShortcuts.EXTRA);
        int shelf = GameShortcuts.shelf(key);
        Context context = activity.getApplicationContext();
        folderExecutor.execute(() -> {
            AppItem found = null;
            if (shelf != 0 && LibraryNavigation.available(shelf)) {
                try {
                    List<AppItem> items = key.startsWith("game-e")
                            ? ExternalLibrary.readPlatform(context, shelf) : appRepository.getAll().blockingFirst();
                    found = GameShortcuts.find(context, key, items);
                } catch (IOException | RuntimeException e) {
                    android.util.Log.w("GameShortcuts", "Cannot read installed library", e);
                }
            }
            AppItem target = found;
            activity.runOnUiThread(() -> {
                if (!isResumed() || activity.getIntent() != request) return;
                activity.setIntent(new Intent());
                if (target == null) {
                    Toast.makeText(activity, getString(R.string.err_missing_app, ""), Toast.LENGTH_LONG).show();
                    return;
                }
                playInstalled(target, false);
            });
        });
    }

	@Override
	public void onCreateOptionsMenu(@NonNull Menu menu, @NonNull MenuInflater inflater) {
		inflater.inflate(R.menu.main, menu);
		final MenuItem searchItem = menu.findItem(R.id.action_search);
		SearchView searchView = (SearchView) searchItem.getActionView();
		searchViewDisposable = Observable.create((ObservableOnSubscribe<String>) emitter ->
				searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
					@Override
					public boolean onQueryTextSubmit(String query) {
						emitter.onNext(query);
						return true;
					}

					@Override
					public boolean onQueryTextChange(String newText) {
						emitter.onNext(newText);
						return true;
					}
				})).debounce(300, TimeUnit.MILLISECONDS)
				.map(String::toLowerCase)
				.distinctUntilChanged()
				.observeOn(AndroidSchedulers.mainThread())
				.subscribe(adapter::setSearchQuery);
	}

	@Override
	public boolean onOptionsItemSelected(MenuItem item) {
		FragmentActivity activity = requireActivity();
		int itemId = item.getItemId();
		if (itemId == R.id.action_about) {
			AboutDialogFragment aboutDialogFragment = new AboutDialogFragment();
			aboutDialogFragment.show(getChildFragmentManager(), "about");
		} else if (itemId == R.id.action_profiles) {
			Intent intentProfiles = new Intent(activity, ProfilesActivity.class);
			startActivity(intentProfiles);
		} else if (item.getItemId() == R.id.action_settings) {
			startActivity(new Intent(activity, SettingsActivity.class));
			return true;
		} else if (itemId == R.id.action_help) {
			HelpDialogFragment helpDialogFragment = new HelpDialogFragment();
			helpDialogFragment.show(getChildFragmentManager(), "help");
		} else if (itemId == R.id.action_save_log) {
			try {
				LogUtils.writeLog();
				Toast.makeText(activity, R.string.log_saved, Toast.LENGTH_SHORT).show();
			} catch (IOException e) {
				e.printStackTrace();
				Toast.makeText(activity, R.string.error, Toast.LENGTH_SHORT).show();
			}
		} else if (itemId == R.id.action_exit_app) {
			activity.finish();
		} else if (itemId == R.id.action_sort) {
			showSortDialog();
		}
		return false;
	}

	private void showSortDialog() {
		int variant = appRepository.getSort();
		SortAdapter adapter = new SortAdapter(requireActivity(), variant);
		AlertDialog.Builder builder = new ru.playsoftware.j2meloader.ui.MenuAlertBuilder(requireActivity())
				.setTitle(R.string.pref_app_sort_title)
				.setAdapter(adapter, (d, v) -> {
					adapter.setVariant(v);
					setSort(v);
					d.dismiss();
				});
		builder.show();
	}

	private void setSort(int sortVariant) {
		if (appRepository.getSort() == sortVariant) {
			sortVariant |= 0x80000000;
		}
		preferences.edit().putInt(PREF_APP_SORT, sortVariant).apply();
	}

	@Override public void onResume() {
		super.onResume();
        updateStyle();
        if (modern) ru.playsoftware.j2meloader.ui.MenuBackdrop.apply(binding.libraryRoot);
        updateResponsiveToolbar();
        openPinnedGame();
		if (platformHome && !launcherEnabled() && !modern) enterPlatform(navigation.active());
		updateLibraryControls();
		reloadExternalLibrary();
	}
	@Override public void onPause() {
		saveLibraryLocation();
		if (databaseLoaded && externalLoaded && !restoreLocation) rememberVisibleSelection();
		saveNavigation();
		super.onPause();
	}

	private void reloadExternalLibrary() {
		if (!isAdded() || binding == null) return;
		if (!BuildConfig.CASIO_PROBE && !BuildConfig.TINYARCADE_PROBE && !BuildConfig.GAMEBUINOMETA_PROBE && !BuildConfig.BB10_PROBE && !BuildConfig.SYMBIAN_EXPERIMENT && !BuildConfig.WIPI_PROBE && !BuildConfig.DINGOO_PROBE && !BuildConfig.PIECE_PROBE && !BuildConfig.GP32_PROBE && !BuildConfig.SUPERVISION_PROBE && !BuildConfig.MEGADUCK_PROBE && !BuildConfig.CYBIKO_PROBE && !BuildConfig.FLASH_PROBE && !BuildConfig.GAMATE_PROBE && !BuildConfig.GAMEKING_PROBE && !BuildConfig.PALM_PROBE && !BuildConfig.MRE_PROBE && !BuildConfig.WEBOS_PROBE && !BuildConfig.B2G_PROBE && !BuildConfig.PORTFOLIO_PROBE && !BuildConfig.ESPBOY_PROBE && !BuildConfig.TIZEN_PROBE && !BuildConfig.MAKECODE_PROBE && !BuildConfig.THUMBY_PROBE && !BuildConfig.POCKETPC_PROBE) return;
		Context context = requireContext().getApplicationContext();
		android.app.Activity activity = requireActivity();
		int generation = ++externalGeneration;
		folderExecutor.execute(() -> {
			try {
				List<AppItem> items = ExternalLibrary.read(context);
				activity.runOnUiThread(() -> {
					if (binding == null || generation != externalGeneration) return;
					externalItems = items; externalLoaded = true; publishLibrary();
					if (selectedItem instanceof ExternalLibrary.Item) {
						for (AppItem item : items) if (item.getPath().equals(selectedItem.getPath())) {
							selectedItem = item; updateDetail(item); break;
						}
					}
				});
			} catch (IOException | RuntimeException error) {
				activity.runOnUiThread(() -> { if (binding != null && generation == externalGeneration) {
					externalLoaded = true; publishLibrary(); alertDbError(error);
				} });
			}
		});
	}

	private void publishLibrary() {
		saveLibraryLocation();
		restoreLocation = true;
		List<AppItem> items = new java.util.ArrayList<>(databaseItems);
		java.util.HashSet<String> installedSources = new java.util.HashSet<>();
		for (AppItem external : externalItems) {
			if (external.getSourceKey() != null) installedSources.add(SourceIdentity.libraryKey(external.getSourceKey()));
		}
		items.removeIf(item -> "indexed".equals(item.getPreparationState())
				&& installedSources.contains(SourceIdentity.libraryKey(item.getSourceKey())));
        items.addAll(externalItems);
        if (pendingCard != null && databaseLoaded && externalLoaded && binding != null) {
            if (contextMenu == null) for (AppItem item : items) {
                if (!pendingCard.getString("app", "").equals(item.getPathExt())) continue;
                showActions(binding.appsRecycler, item);
                showCardSettings(contextMenu, item, false);
                break;
            }
            pendingCard = null;
        }
		bothNgageGenerations = LibraryQuery.hasBothNgageGenerations(externalItems);
		if (externalLoaded && !bothNgageGenerations && generation != 0) {
			generation = 0;
			adapter.setQuery(category, platform, generation, restoredSearch);
		}
		if (binding != null) updateCollectionLabel();
		if (!externalItems.isEmpty()) {
			java.text.Collator collator = java.text.Collator.getInstance();
			int sort = appRepository.getSort();
			java.util.Comparator<AppItem> byTitle = (a, b) -> collator.compare(a.getTitle(), b.getTitle());
			java.util.Comparator<AppItem> byAuthor = (a, b) -> collator.compare(
					a.getAuthor() == null ? "" : a.getAuthor(), b.getAuthor() == null ? "" : b.getAuthor());
			java.util.Comparator<AppItem> order = (sort & 0x7fffffff) == 1
					? java.util.Comparator.comparingLong(a -> Math.abs((long) a.getId()))
					: (sort & 0x7fffffff) == 2 ? byAuthor : byTitle;
			if (sort < 0) order = order.reversed();
			items.sort(order.thenComparing(byTitle).thenComparing(AppItem::getPath));
		}
		if (binding != null && databaseLoaded && externalLoaded) {
            homeGames = items;
            if (migration != null) migration.cancel(true);
            android.content.Context app = requireContext().getApplicationContext();
            GameGenres index = GameGenres.get(requireContext());
            migration = GENRE_WORKER.submit(() -> {
                        index.migrate(app, items);
                        new android.os.Handler(android.os.Looper.getMainLooper()).post(this::refreshGenres);
                    });
            if (onModernHome()) fillHome();
            binding.platformGrid.setGames(items);
            GameShortcuts.restore(requireContext(), items);
        }
		adapter.setItems(items);
	}

	private void onDbUpdated(List<AppItem> items) {
		databaseLoaded = true;
		databaseItems = items;
		publishLibrary();
		if (appUri != null) {
			ru.playsoftware.j2meloader.catalog.AdditionalGames.install(requireContext(), getParentFragmentManager(), appUri, true, true);
			appUri = null;
		}
		updateEmptyState();
	}

	private void updateEmptyState() {
		if (binding == null) {
			return;
		}
		boolean empty = adapter.getItemCount() == 0;
		binding.empty.setText(!genreFilter.isEmpty() || !restoredSearch.isEmpty() ? getString(R.string.library_no_matches)
				: category == 2 ? getString(R.string.library_no_favorites)
				: category == 1 ? getString(R.string.library_no_recent)
				: importHint(platform));
		binding.libraryEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
		binding.emptyAddGame.setVisibility(category == 0 && genreFilter.isEmpty() && restoredSearch.isEmpty() ? View.VISIBLE : View.GONE);
		binding.appsRecycler.setVisibility(empty ? View.GONE : View.VISIBLE);
		int count = adapter.gameCount();
		binding.libraryCount.setText(getResources().getQuantityString(R.plurals.library_games, count, count));
	}

	private String importHint(int platform) {
		String format = platform == 1 ? "JAR · JAD + JAR"
				: platform == 2 ? "MPN · ZIP · 7z"
				: platform == 3 ? "SIS · SISX"
				: platform == 4 ? "N-Gage · ZIP · .n-gage"
				: platform == 5 ? "ZIP (JAR + __adf__ / app_info / MSD)"
				: platform == 6 ? "APP · ZIP"
				: platform == 7 ? "CC · C2S · C3S · ZIP"
				: platform == 33 ? "JAD · JAR"
				: platform == 34 || platform == 50 ? "JAM + JAR"
				: null;
		if (format != null) return getString(R.string.library_add_game) + " · " + format;
		return platform == 10 ? getString(R.string.library_supervision_import_hint)
				: platform == 11 ? getString(R.string.library_megaduck_import_hint)
				: platform == 12 ? getString(R.string.library_cybiko_import_hint)
				: platform == 13 ? getString(R.string.library_flash_import_hint)
				: platform == 14 ? getString(R.string.library_gamate_import_hint)
				: platform == 15 ? getString(R.string.library_gameking_import_hint)
				: platform == 25 ? getString(R.string.library_arduboy_import_hint)
				: platform == 26 ? getString(R.string.library_gamebuino_import_hint)
				: platform == 27 ? getString(R.string.library_pokitto_import_hint)
				: platform == 30 ? getString(R.string.library_thumby_import_hint)
				: platform == 57 ? getString(R.string.library_wiz_import_hint)
				: platform == 63 ? getString(R.string.library_maemo_import_hint)
                : platform == 90 ? getString(R.string.library_zune_import_hint)
                : platform == 89 ? getString(R.string.library_nspire_import_hint)
                : platform == 88 ? getString(R.string.library_motomagx_import_hint)
                : platform == 87 ? getString(R.string.library_motoezx_import_hint)
                : platform == 86 ? getString(R.string.library_prizm_import_hint)
                : platform == 85 ? getString(R.string.library_casio_import_hint)
                : platform == 84 ? getString(R.string.library_adobeflash_import_hint)
                : platform == 83 ? getString(R.string.library_tinyarcade_import_hint)
                : platform == 82 ? getString(R.string.library_gamebuinometa_import_hint)
                : platform == 81 ? getString(R.string.library_bb10_import_hint)
                : platform == 80 ? getString(R.string.platform_files_explorer)
                : platform == 79 ? getString(R.string.platform_files_didj)
                : platform == 78 ? getString(R.string.platform_files_zaurus)
                : platform == 77 ? getString(R.string.platform_files_wqx)
                : platform == 76 ? getString(R.string.platform_files_bbk)
                : platform == 75 ? getString(R.string.platform_files_lavax)
                : platform == 74 ? getString(R.string.platform_files_spmp8000)
                : platform == 73 ? getString(R.string.library_exen_import_hint)
                : platform == 72 ? getString(R.string.library_cbe_import_hint)
                : platform == 71 ? getString(R.string.library_mrp_import_hint)
                : platform == 70 ? getString(R.string.library_snowfish_import_hint)
                : platform == 69 ? getString(R.string.library_picosystem_import_hint)
                : platform == 68 ? getString(R.string.library_hiptop_import_hint)
                : platform == 67 ? getString(R.string.library_bada_import_hint)
                : platform == 66 ? getString(R.string.library_wp7_import_hint)
                : platform == 65 ? getString(R.string.library_sailfish_import_hint)
                : platform == 64 ? getString(R.string.library_meego_import_hint)
                : platform == 62 ? getString(R.string.library_nokiageos_hint)
                : platform == 61 ? getString(R.string.library_pmb_import_hint)
				: platform == 60 ? getString(R.string.library_blackberry_import_hint)
				: platform == 59 ? getString(R.string.library_gnex_import_hint)
				: platform == 58 ? getString(R.string.library_caanoo_import_hint)
				: platform == 56 ? getString(R.string.library_gp2x_import_hint)
				: platform == 55 ? getString(R.string.library_zeebo_import_hint)
				: platform == 54 ? getString(R.string.library_brew_import_hint)
				: platform == 53 ? getString(R.string.library_leapster_import_hint)
				: platform == 52 ? getString(R.string.library_vsmile_import_hint)
                : platform == 51 ? getString(R.string.library_ezplus_import_hint)
                : platform == 49 ? getString(R.string.library_zodiac_import_hint)
                : platform == 48 ? getString(R.string.library_newton_import_hint)
                : platform == 47 ? getString(R.string.library_psion_import_hint)
                : platform == 46 ? getString(R.string.library_picopad_import_hint)
                : platform == 45 ? getString(R.string.library_pewpew_import_hint)
                : platform == 44 ? getString(R.string.library_playdate_import_hint)
                : platform == 43 ? getString(R.string.library_gamecom_import_hint)
				: platform == 42 ? getString(R.string.library_rzone_import_hint)
				: platform == 41 ? getString(R.string.library_tiger_import_hint)
				: platform == 40 ? getString(BuildConfig.GAMEKING_PROBE ? R.string.library_gamewatch_ball_import_hint : R.string.library_gamewatch_import_hint)
				: platform == 39 ? getString(R.string.library_tama_import_hint)
				: platform == 38 ? getString(R.string.library_brick_import_hint)
				: platform == 37 ? getString(R.string.library_microvision_import_hint)
				: platform == 36 ? getString(R.string.library_makecode_import_hint)
				: platform == 35 ? getString(R.string.library_tizen_import_hint)
				: platform == 32 ? getString(R.string.library_espboy_import_hint)
				: platform == 31 ? getString(R.string.library_thumby_color_import_hint)
				: platform == 28 ? getString(R.string.library_hartung_import_hint)
				: platform == 29 ? getString(R.string.library_epoch_import_hint)
				: platform == 24 ? getString(R.string.library_iphone_import_hint)
				: platform == 23 ? getString(R.string.library_gizmondo_import_hint)
				: platform == 22 ? getString(R.string.library_pocketpc_import_hint)
				: platform == 21 ? getString(R.string.library_portfolio_import_hint)
				: platform == 19 || platform == 20 ? getString(R.string.library_b2g_import_hint)
				: platform == 18 ? getString(R.string.library_webos_import_hint)
				: platform == 17 ? getString(R.string.library_mre_import_hint)
				: platform == 16 ? getString(R.string.library_palm_import_hint)
				: platform == 9 ? getString(R.string.library_gp32_import_hint)
				: platform == 8 ? getString(R.string.library_piece_import_hint)
				: platform != 0 ? getString(R.string.library_no_platform_games, LibraryQuery.PLATFORMS[platform])
				: getString(R.string.library_no_games);
	}

    private void onLauncherLinkExported(Uri uri) {
        String payload = pendingLauncherLink; pendingLauncherLink = null;
        if (uri == null || payload == null) return;
        try (java.io.OutputStream output = requireContext().getContentResolver().openOutputStream(uri, "wt")) {
            if (output == null) throw new IOException("Cannot write launch file");
            output.write(payload.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            Toast.makeText(requireContext(), getString(R.string.library_launch_exported), Toast.LENGTH_SHORT).show();
        } catch (IOException | RuntimeException error) {
            GameMenuDialog dialog = new GameMenuDialog(requireContext(), "AbyssME");
            dialog.show(); dialog.page(getString(R.string.library_export_failed)); dialog.message(error.getMessage());
        }
    }

    private void showGameInformation(AppItem item) {
        GameMenuDialog dialog = new GameMenuDialog(requireContext(), item.getTitle());
        dialog.show(); dialog.page(getString(R.string.library_information));
        genreActions(dialog,item);
    }

	private void updateDetail(AppItem item) {
		selectedItem = item;
	}

	private int dp(int value) {
		return Math.round(value * getResources().getDisplayMetrics().density);
	}



	private static class SortAdapter extends ArrayAdapter<String> {
		private int variant;
		private final Drawable drawableArrowDown;
		private final Drawable drawableArrowUp;

		public SortAdapter(FragmentActivity activity, int variant) {
			super(activity,
					android.R.layout.simple_list_item_1,
					activity.getResources().getStringArray(R.array.pref_app_sort_entries));
			this.variant = variant;
			drawableArrowDown = AppCompatResources.getDrawable(activity, R.drawable.ic_arrow_down);
			drawableArrowUp = AppCompatResources.getDrawable(activity, R.drawable.ic_arrow_up);
		}

		@NonNull
		@Override
		public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
			TextView tv = (TextView) super.getView(position, convertView, parent);
			if ((variant & 0x7FFFFFFF) == position) {
				TextViewCompat.setCompoundDrawablesRelativeWithIntrinsicBounds(tv, null, null,
						variant >= 0 ? drawableArrowDown : drawableArrowUp, null);
			} else {
				tv.setCompoundDrawables(null, null, null, null);
			}
			return tv;
		}

		public void setVariant(int variant) {
			if (variant == this.variant) {
				variant |= 0x80000000;
			}
			this.variant = variant;
			notifyDataSetChanged();
		}
	}

	@Override
	public void onDestroyView() {
        cardPages = null;
        if (migration != null) migration.cancel(true);
		if (contextMapper != null) { contextMapper.setOnDismissListener(null); contextMapper.dismiss(); contextMapper = null; }
		if (contextMenu != null) { contextMenu.setOnDismissListener(null); contextMenu.dismiss(); contextMenu = null; }
		if (libraryDevices != null) { libraryDevices.close(); libraryDevices = null; }
		externalGeneration++;
		adapter.unregisterAdapterDataObserver(libraryObserver);
		pendingGameFocus = -1;
		modernHome = null;
        museumLink = null;
        homeNavigation = null;
        super.onDestroyView();
		binding = null;
	}

	private ru.playsoftware.j2meloader.input.DeviceControls libraryDevices;

	private void updateLibraryControls() {
		if (binding == null) return;
		updateResponsiveToolbar();
		boolean connected = ru.playsoftware.j2meloader.input.DeviceControls.connected(requireContext());
		if (connected && !searchExpanded && !initialGameFocus && !binding.getRoot().hasFocus())
			focusGame(selectedItem == null ? restoredSelection : selectedItem.getPath());
	}

	@Override
	public void onDestroy() {
		folderExecutor.shutdownNow();
		if (searchViewDisposable != null) {
			searchViewDisposable.dispose();
		}
		super.onDestroy();
	}
}
