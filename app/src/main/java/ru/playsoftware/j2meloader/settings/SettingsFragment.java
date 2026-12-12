/*
 * Copyright 2026
 * Licensed under the Apache License, Version 2.0
 */

package ru.playsoftware.j2meloader.settings;

import ru.playsoftware.j2meloader.ui.MenuLayout;
import ru.playsoftware.j2meloader.config.SharedProfiles;
import ru.playsoftware.j2meloader.config.SharedProfileDialog;
import ru.playsoftware.j2meloader.ui.MenuBackdrop;
import ru.playsoftware.j2meloader.ui.AppPalette;
import android.view.View;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.lifecycle.ViewModelProvider;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;

import java.io.IOException;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.applist.AppListModel;
import ru.playsoftware.j2meloader.catalog.GameFolderIndexer;
import ru.playsoftware.j2meloader.config.ProfilesActivity;
import ru.playsoftware.j2meloader.info.AboutDialogFragment;
import ru.playsoftware.j2meloader.util.LogUtils;

public class SettingsFragment extends PreferenceFragmentCompat {
    private android.app.Dialog choiceDialog;
	private final ExecutorService executor = Executors.newSingleThreadExecutor();
	private Preference foldersPreference;
	private final ActivityResultLauncher<Uri> folderLauncher = registerForActivityResult(
			new ActivityResultContracts.OpenDocumentTree(), this::onFolderSelected);

	@Override
	public void onCreatePreferences(Bundle bundle, String rootKey) {
        String selectedLayout = ru.playsoftware.j2meloader.ui.InterfaceLayout.selected(requireContext());
        setPreferencesFromResource(R.xml.preferences, rootKey);
        configureBackdrop();
        Preference accent = findPreference("pref_accent_hex");
        if (accent != null) accent.setOnPreferenceClickListener(item -> {
            ru.playsoftware.j2meloader.ui.AccentDialog.show(requireActivity()); return true;
        });
        androidx.preference.ListPreference interfaceLayout = findPreference(ru.playsoftware.j2meloader.ui.InterfaceLayout.KEY);
        if (interfaceLayout != null) {
            interfaceLayout.setValue(selectedLayout);
            interfaceLayout.setOnPreferenceChangeListener((pref, value) -> {
                if (!value.equals(interfaceLayout.getValue())) {
                    // Rebind the header, row layout and background controls after ListPreference persists.
                    SettingsActivity activity = (SettingsActivity) requireActivity();
                    activity.screenContent.post(() -> {
                        if (!activity.isFinishing() && !activity.isDestroyed()) activity.recreate();
                    });
                }
                return true;
            });
        }
		styleRows(getPreferenceScreen());
        for (String key : new String[]{ru.playsoftware.j2meloader.ui.MenuLayout.ORIENTATION, ru.playsoftware.j2meloader.ui.MenuLayout.MARGIN}) {
            Preference layout = findPreference(key);
            if (layout != null) layout.setOnPreferenceChangeListener((p,value) -> {
                android.content.SharedPreferences.Editor edit=getPreferenceManager().getSharedPreferences().edit();
                if(value instanceof Integer)edit.putInt(key,(Integer)value);else edit.putString(key,value.toString());
                edit.apply();ru.playsoftware.j2meloader.ui.MenuLayout.apply(requireActivity());return true;
            });
        }
        for (String key : new String[]{"game_area_portrait", "game_area_landscape"}) {
            Preference area = findPreference(key);
            if (area != null) area.setOnPreferenceClickListener(p -> {
                startActivity(new Intent(requireContext(), ru.playsoftware.j2meloader.ui.GameAreaActivity.class)
                        .putExtra("portrait", key.equals("game_area_portrait")));
                return true;
            });
        }
        Preference reset=findPreference("pref_reset_menu_margin");
        if(reset!=null)reset.setOnPreferenceClickListener(p->{
            androidx.preference.SeekBarPreference margin=findPreference(ru.playsoftware.j2meloader.ui.MenuLayout.MARGIN);
            if(margin!=null)margin.setValue(0);
            ru.playsoftware.j2meloader.ui.MenuLayout.apply(requireActivity());return true;
        });
		Preference language = findPreference("pref_language");
		if (language != null) {
			language.setTitle(getString(R.string.settings_language));
			String selected = ru.playsoftware.j2meloader.util.AppLanguage.selected(requireContext());
			language.setSummary(languageName(selected));
			language.setOnPreferenceClickListener(p -> { showLanguages(); return true; });
		}
        if ("profiles".equals(rootKey)) {
            bindProfile("pref_graphics_profiles", SharedProfiles.GRAPHICS);
            bindProfile("pref_shared_profiles", SharedProfiles.CONTROLS);
            bindProfile("pref_physical_profiles", SharedProfiles.PHYSICAL);
        }
        if ("support".equals(rootKey) && ru.playsoftware.j2meloader.BuildConfig.DEBUG) {
            Intent probe = new Intent("io.github.eriark.abyssme.WIPI_PROBE").setPackage(requireContext().getPackageName());
            if (probe.resolveActivity(requireContext().getPackageManager()) != null) {
                Preference launch = new Preference(requireContext());
                launch.setTitle(R.string.setup_wipi_test);
                launch.setLayoutResource(R.layout.preference_compact);
                launch.setIntent(probe);
                getPreferenceScreen().addPreference(launch);
            }
        }
        if (rootKey == null) {
			Preference account = new Preference(requireContext()); account.setKey("pref_fluxer_account");
			account.setTitle(R.string.settings_fluxer_account); account.setIcon(R.drawable.ic_menu_account);
			account.setLayoutResource(R.layout.preference_compact); account.setOrder(20);
			account.setIntent(new Intent(requireContext(), ru.playsoftware.j2meloader.multiplayer.FluxerAccountActivity.class));
			getPreferenceScreen().addPreference(account);
		}
		Preference palette = findPreference(ru.playsoftware.j2meloader.ui.AppPalette.PREFERENCE);
		if (palette != null) {
			String selected = ru.playsoftware.j2meloader.ui.AppPalette.selected(requireContext());
			int index = java.util.Arrays.asList(ru.playsoftware.j2meloader.ui.AppPalette.VALUES).indexOf(selected);
			palette.setSummary(getResources().getStringArray(R.array.palette_names)[Math.max(0, index)]);
			palette.setOnPreferenceClickListener(p -> {
				showAppearancePicker(null);
				return true;
			});
		}
		if (ru.playsoftware.j2meloader.BuildConfig.SYMBIAN_EXPERIMENT && rootKey == null) {
			Preference systems = new Preference(requireContext()); systems.setKey("pref_system_files");
			systems.setTitle(R.string.settings_system_files);
			systems.setIcon(R.drawable.ic_modern_chip); systems.setLayoutResource(R.layout.preference_compact);
			systems.setOrder(5);
			systems.setOnPreferenceClickListener(preference -> {
				startActivity(MenuLayout.systemFilesIntent(requireContext()));
				return true;
			});
			getPreferenceScreen().addPreference(systems);
		}
		androidx.preference.SwitchPreferenceCompat screenshot = findPreference(
				ru.playsoftware.j2meloader.util.Screenshots.BUTTON_PREFERENCE);
		if (screenshot != null) {
			screenshot.setChecked(ru.playsoftware.j2meloader.util.Screenshots.isButtonVisible(requireContext()));
			screenshot.setOnPreferenceChangeListener((preference, value) -> {
				ru.playsoftware.j2meloader.util.Screenshots.setButtonVisible(requireContext(), (Boolean) value);
				return true;
			});
		}
		foldersPreference = findPreference("pref_game_folders");
		androidx.preference.SwitchPreferenceCompat display = findPreference(
				ru.playsoftware.j2meloader.util.GameShortcuts.DISPLAY_PREFERENCE);
		if (display != null) {
			display.setVisible(!ru.playsoftware.j2meloader.BuildConfig.HANDHELD_MODE);
			display.setOnPreferenceChangeListener((preference, value) -> {
				ru.playsoftware.j2meloader.util.GameShortcuts.setDisplayVisible(requireContext(), (Boolean) value);
				return true;
			});
		}
		if (foldersPreference != null) foldersPreference.setOnPreferenceClickListener(preference -> {
			folderLauncher.launch(null);
			return true;
		});
		Preference storage = findPreference("pref_library_storage");
        if (storage != null) storage.setIntent(new Intent(requireContext(), ru.playsoftware.j2meloader.storage.StorageActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        updateFolderSummary();
		if (findPreference("pref_import_library") != null) findPreference("pref_import_library").setIntent(new Intent(requireActivity(),
				ru.playsoftware.j2meloader.catalog.LibraryImportActivity.class));
		if (findPreference("pref_expert") != null) findPreference("pref_expert").setIntent(new Intent(requireActivity(), ProfilesActivity.class));
		if (findPreference("pref_local_diagnostics") != null) findPreference("pref_local_diagnostics").setOnPreferenceClickListener(preference -> {
			try {
				LogUtils.writeLog();
				Toast.makeText(requireContext(), R.string.log_saved, Toast.LENGTH_SHORT).show();
			} catch (IOException e) {
				Toast.makeText(requireContext(), R.string.error, Toast.LENGTH_SHORT).show();
			}
			return true;
		});
		if (findPreference("pref_about") != null) findPreference("pref_about").setOnPreferenceClickListener(preference -> {
			new AboutDialogFragment().show(getChildFragmentManager(), "about");
			return true;
		});
	}

    private void bindProfile(String key, SharedProfiles.Store store) {
        Preference shared = findPreference(key);
        shared.setOnPreferenceClickListener(p -> {
            SharedProfileDialog.show(requireActivity(), null, null, store);
            return true;
        });
    }

    private void configureBackdrop() {
        androidx.preference.ListPreference background = findPreference(MenuBackdrop.KEY);
        Preference strength = findPreference(MenuBackdrop.INTENSITY);
        if (background == null || strength == null) return;
        background.setVisible(modern());
        if (modern()) background.setWidgetLayoutResource(R.layout.preference_backdrop_sample);
        strength.setVisible(modern() && !"solid".equals(background.getValue()));
        background.setOnPreferenceChangeListener((pref, value) -> {
            strength.setVisible(!"solid".equals(value));
            SettingsActivity activity = (SettingsActivity) requireActivity();
            // ListPreference persists its new value after the listener returns.
            activity.screenContent.post(() -> {
                activity.refreshBackdrop();
                View sample = activity.findViewById(R.id.backdrop_sample);
                if (sample != null) MenuBackdrop.apply(sample);
            });
            return true;
        });
        strength.setOnPreferenceChangeListener((pref, value) -> {
            SettingsActivity activity = (SettingsActivity) requireActivity();
            previewStrength((View) activity.screenContent.getParent(), (int) value);
            previewStrength(activity.findViewById(R.id.backdrop_sample), (int) value);
            return true;
        });
    }

    private static void previewStrength(View view, int value) {
        if (view != null && view.getBackground() instanceof MenuBackdrop)
            ((MenuBackdrop) view.getBackground()).setIntensity(value);
    }

	private void styleRows(androidx.preference.PreferenceGroup group) {
		for (int i = 0; i < group.getPreferenceCount(); i++) {
			Preference preference = group.getPreference(i);
			if (!(preference instanceof androidx.preference.SeekBarPreference)) preference.setLayoutResource(R.layout.preference_compact);
			preference.setIconSpaceReserved(!modern());
            // Load lazy XML icons before clearing them, otherwise Preference keeps the resource ID.
            if (modern() && getPreferenceScreen().getKey() != null
                    && !"profiles".equals(getPreferenceScreen().getKey()) && preference.getIcon() != null) {
                preference.setIcon(null);
            }
			if (preference instanceof androidx.preference.PreferenceGroup) styleRows((androidx.preference.PreferenceGroup) preference);
		}
	}

    private String languageName(String tag) {
        if (tag.isEmpty()) return getString(R.string.language_system);
        if (tag.equals("en")) return getString(R.string.language_english);
        if (tag.equals("es")) return getString(R.string.language_spanish);
        if (tag.equals("pt-BR")) return getString(R.string.language_portuguese_brazil);
        if (tag.equals("ru")) return getString(R.string.language_russian);
        if (tag.equals("fr")) return getString(R.string.language_french);
        if (tag.equals("de")) return getString(R.string.language_german);
        if (tag.equals("ja")) return getString(R.string.language_japanese);
        if (tag.equals("zh-CN")) return getString(R.string.language_chinese_simplified);
        return java.util.Locale.forLanguageTag(tag).getDisplayName(java.util.Locale.forLanguageTag(tag));
    }

    private void showLanguages() {
        if (choiceDialog != null) choiceDialog.dismiss();
        String selected = ru.playsoftware.j2meloader.util.AppLanguage.selected(requireContext());
        ru.playsoftware.j2meloader.input.GameMenuDialog menu = new ru.playsoftware.j2meloader.input.GameMenuDialog(
                requireContext(), getString(R.string.settings_language));
        choiceDialog = menu; menu.useEdgePanel(); menu.show(); menu.page(getString(R.string.settings_language));
        for (String tag : ru.playsoftware.j2meloader.util.AppLanguage.TAGS) {
            menu.selectionAction(languageName(tag), tag.equals(selected), () -> {
                menu.dismiss();
                try { ru.playsoftware.j2meloader.util.AppLanguage.select(requireContext(), tag); }
                catch (RuntimeException error) { Toast.makeText(requireContext(), R.string.language_failed, Toast.LENGTH_LONG).show(); }
            });
        }
        menu.setOnDismissListener(d -> { if (choiceDialog == menu) choiceDialog = null; });
    }

    @Override public void onViewCreated(android.view.View view, Bundle state) {
        super.onViewCreated(view, state);
        androidx.recyclerview.widget.RecyclerView list = getListView();
        if (modern()) {
            setDivider(null);
            int gap = dp(4);
            list.setPadding(gap * 2, gap, gap * 2, gap);
            if (getPreferenceScreen().getKey() == null && getResources().getConfiguration().screenWidthDp >= 480) {
                list.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(requireContext(), 2));
            }
            list.addItemDecoration(new RecyclerView.ItemDecoration() {
                @Override public void getItemOffsets(android.graphics.Rect out, View child, RecyclerView parent, RecyclerView.State state) {
                    out.set(gap, gap, gap, gap);
                }
            });
        }
    }

    @Override protected RecyclerView.Adapter<?> onCreateAdapter(androidx.preference.PreferenceScreen screen) {
        // AndroidX restores the original row background on every bind. A visibility
        // change (e.g. Solid color) can rebind visible rows without detaching them.
        return new androidx.preference.PreferenceGroupAdapter(screen) {
            @Override public void onBindViewHolder(androidx.preference.PreferenceViewHolder holder, int position) {
                super.onBindViewHolder(holder, position);
                styleRow(holder.itemView);
            }
        };
    }

    private boolean modern() {
        return "modern".equals(ru.playsoftware.j2meloader.ui.InterfaceLayout.selected(requireContext()));
    }

    private int dp(int size) {
        return Math.round(size * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable rowSurface(boolean selected) {
        GradientDrawable shape = new GradientDrawable();
        int accent = AppPalette.color(requireContext(), R.color.accent);
        int card = AppPalette.color(requireContext(), R.color.config_card);
        shape.setCornerRadius(dp(14));
        shape.setColor(selected ? ColorUtils.blendARGB(card, accent, .23f) :
                ColorUtils.setAlphaComponent(card, 184));
        if (selected) shape.setStroke(dp(2), accent);
        return shape;
    }

    private void styleRow(View child) {
        if (!modern()) {
            ru.playsoftware.j2meloader.ui.ConsoleSurface.apply(child,
                    ru.playsoftware.j2meloader.ui.ConsoleSurface.Kind.ROW);
            return;
        }
        StateListDrawable surface = new StateListDrawable();
        surface.addState(new int[]{android.R.attr.state_pressed}, rowSurface(true));
        surface.addState(new int[]{android.R.attr.state_focused}, rowSurface(true));
        surface.addState(new int[0], rowSurface(false));
        child.setBackground(surface);
        View sample = child.findViewById(R.id.backdrop_sample);
        if (sample != null) {
            sample.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline outline) {
                    outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(9));
                }
            });
            sample.setClipToOutline(true);
            MenuBackdrop.apply(sample);
        }
        if (getPreferenceScreen().getKey() == null) {
            View frame = child.findViewById(R.id.icon_frame);
            GradientDrawable disc = new GradientDrawable();
            disc.setShape(GradientDrawable.OVAL);
            disc.setColor(ColorUtils.setAlphaComponent(AppPalette.color(requireContext(), R.color.accent), 28));
            if (frame != null) frame.setBackground(disc);
            child.setMinimumHeight(dp(64));
        }
    }

    private void showAppearancePicker(androidx.preference.ListPreference background) {
        if (choiceDialog != null) choiceDialog.dismiss();
        android.app.Dialog picker = new ru.playsoftware.j2meloader.ui.PaletteDialog(requireActivity(), background);
        choiceDialog = picker;
        picker.setOnDismissListener(d -> { if (choiceDialog == picker) choiceDialog = null; });
        picker.show();
    }

    @Override public void onDisplayPreferenceDialog(Preference preference) {
        if (modern() && MenuBackdrop.KEY.equals(preference.getKey())) {
            showAppearancePicker((androidx.preference.ListPreference) preference);
            return;
        }
        if (!(preference instanceof androidx.preference.ListPreference)) {
            super.onDisplayPreferenceDialog(preference); return;
        }
        androidx.preference.ListPreference list = (androidx.preference.ListPreference) preference;
        if (choiceDialog != null) choiceDialog.dismiss();
        ru.playsoftware.j2meloader.input.GameMenuDialog menu = new ru.playsoftware.j2meloader.input.GameMenuDialog(requireContext(), list.getTitle().toString());
        choiceDialog = menu; menu.useEdgePanel(); menu.show(); menu.page(list.getTitle().toString());
        CharSequence[] entries = list.getEntries(), values = list.getEntryValues();
        if ("menu_track".equals(list.getKey()) || "menu_sound_set".equals(list.getKey())) {
            android.widget.TextView hint = new android.widget.TextView(requireContext());
            hint.setText(R.string.listen_preview);
            hint.setTextColor(ru.playsoftware.j2meloader.ui.AppPalette.color(requireContext(), R.color.text_secondary));
            hint.setPadding(dp(8), dp(8), dp(8), dp(8));
            menu.addSection(hint);
            android.widget.Button[] options = new android.widget.Button[entries.length];
            String[] pending = {list.getValue()};
            for (int i = 0; i < entries.length; i++) {
                int picked = i;
                String value = values[i].toString();
                options[i] = menu.selectionAction(entries[i].toString(), value.equals(pending[0]), () -> {
                    pending[0] = value;
                    for (int k = 0; k < options.length; k++) {
                        options[k].setSelected(k == picked);
                        options[k].getCompoundDrawablesRelative()[0].setAlpha(k == picked ? 255 : 0);
                    }
                    ru.playsoftware.j2meloader.ui.MenuAudio.preview(list.getKey(), value);
                });
            }
            menu.trialDecision(getString(R.string.save), () -> {
                menu.dismiss();
                if (pending[0] != null && list.callChangeListener(pending[0])) list.setValue(pending[0]);
            });
            menu.setOnDismissListener(d -> {
                ru.playsoftware.j2meloader.ui.MenuAudio.stopPreview();
                if (choiceDialog == menu) choiceDialog = null;
            });
            return;
        }
        for (int i = 0; i < entries.length; i++) {
            String value = values[i].toString();
            menu.selectionAction(entries[i].toString(), value.equals(list.getValue()),
                    () -> { menu.dismiss(); if (list.callChangeListener(value)) list.setValue(value); });
        }
        menu.setOnDismissListener(d -> { if (choiceDialog == menu) choiceDialog = null; });
    }

    @Override public void onStop() {
        if (choiceDialog != null) { choiceDialog.dismiss(); choiceDialog = null; }
        super.onStop();
    }

	@Override public void onResume() {
		super.onResume();
		androidx.preference.SwitchPreferenceCompat display = findPreference(
				ru.playsoftware.j2meloader.util.GameShortcuts.DISPLAY_PREFERENCE);
		if (display != null) display.setChecked(ru.playsoftware.j2meloader.util.GameShortcuts.isDisplayVisible(requireContext()));
		androidx.preference.SwitchPreferenceCompat screenshot = findPreference(
				ru.playsoftware.j2meloader.util.Screenshots.BUTTON_PREFERENCE);
		if (screenshot != null) screenshot.setChecked(ru.playsoftware.j2meloader.util.Screenshots.isButtonVisible(requireContext()));
		((SettingsActivity) requireActivity()).screenTitle(getPreferenceScreen().getTitle());
		((SettingsActivity) requireActivity()).focusContentWhenReady();
        ((SettingsActivity) requireActivity()).searchVisible(getPreferenceScreen().getKey() == null);
        Bundle args = getArguments();
        if (args != null && args.containsKey("target")) {
            String target = args.getString("target");
            args.remove("target");
            RecyclerView list = getListView();
            if (list.getAdapter() instanceof androidx.preference.PreferenceGroupAdapter) {
                int pos = ((androidx.preference.PreferenceGroupAdapter)list.getAdapter()).getPreferenceAdapterPosition(target);
                if (pos >= 0) {
                    list.scrollToPosition(pos);
                    androidx.core.view.OneShotPreDrawListener.add(list, () -> {
                        RecyclerView.ViewHolder holder = list.findViewHolderForAdapterPosition(pos);
                        if (holder != null) {
                            View row = holder.itemView;
                            row.requestFocusFromTouch();
                            row.setPressed(true);
                            row.postDelayed(() -> row.setPressed(false), 400);
                        }
                    });
                }
            }
        }
	}

	private void onFolderSelected(Uri uri) {
		if (uri == null) return;
		try {
			requireContext().getContentResolver().takePersistableUriPermission(uri,
					Intent.FLAG_GRANT_READ_URI_PERMISSION);
		} catch (SecurityException ignored) {
		}
		AppListModel model = new ViewModelProvider(requireActivity()).get(AppListModel.class);
		android.content.Context context = requireContext().getApplicationContext();
		Toast.makeText(context, R.string.folders_scanning, Toast.LENGTH_SHORT).show();
		executor.execute(() -> {
			String message;
			try {
				GameFolderIndexer.Result result = GameFolderIndexer.scan(context, uri);
				int added = model.getAppRepository().indexGames(result.games);
				GameFolderIndexer.rememberFolder(context, uri);
				message = result.summary(context, added);
			} catch (Exception error) {
				if (Thread.currentThread().isInterrupted()) return;
				android.util.Log.e("GameFolders", "Folder scan failed", error);
				message = context.getString(R.string.folders_add_failed, error.getMessage());
			}
			String status = message;
			new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
				Toast.makeText(context, status, Toast.LENGTH_LONG).show();
				if (isAdded()) updateFolderSummary();
			});
		});
	}

	private void updateFolderSummary() {
		if (foldersPreference == null) return;
		int count = getPreferenceManager().getSharedPreferences()
				.getStringSet("pref_game_folders", Collections.emptySet()).size();
		foldersPreference.setSummary(count == 0 ? getString(R.string.folders_none_selected)
				: getResources().getQuantityString(R.plurals.folders_selected, count, count));
	}

	@Override
	public void onDestroy() {
		executor.shutdownNow();
		super.onDestroy();
	}
}
