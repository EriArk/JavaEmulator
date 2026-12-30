// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;

import java.util.ArrayList;
import java.util.List;

import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.applist.FolderBatch.Item;
import ru.playsoftware.j2meloader.applist.FolderBatch.State;
import ru.playsoftware.j2meloader.applist.FolderJob.Page;
import ru.playsoftware.j2meloader.applist.FolderJob.Work;
import ru.playsoftware.j2meloader.appsdb.FolderCatalog;
import ru.playsoftware.j2meloader.catalog.AdditionalGames;
import ru.playsoftware.j2meloader.input.GameMenuDialog;

/** The library and settings share one picker, scan and install queue. */
public final class FolderScanDialog extends DialogFragment {
    public static final String CHANGED = "game-folders-changed";
    private static final String TAG = "folder-scan";
    private static final int PAGE_SIZE = 24;
    private final ActivityResultLauncher<Uri> picker = registerForActivityResult(
            new ActivityResultContracts.OpenDocumentTree(), this::picked);
    private FolderJob job;
    private Work progressPage;
    private TextView progress;
    private boolean pickingFirst;
    private boolean pickerOpen;
    private Uri restoring;

    static int libraryLabel(Context context) {
        return FolderCatalog.hasFolders(context) ? R.string.settings_game_folders : R.string.library_add_folder;
    }

    static void openLibrary(Context context, FragmentManager manager) {
        open(manager, !FolderCatalog.hasFolders(context));
    }

    public static void open(FragmentManager manager) {
        open(manager, false);
    }

    private static void open(FragmentManager manager, boolean add) {
        if (manager.isStateSaved() || manager.findFragmentByTag(TAG) != null) return;
        FolderScanDialog dialog = new FolderScanDialog();
        Bundle args = new Bundle();
        args.putBoolean("add", add);
        dialog.setArguments(args);
        dialog.show(manager, TAG);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setCancelable(false);
        job = new ViewModelProvider(this).get(FolderJob.class);
        pickingFirst = state == null ? requireArguments().getBoolean("add") : state.getBoolean("picking");
        pickerOpen = state != null && state.getBoolean("pickerOpen");
        String expected = state == null ? null : state.getString("restoring");
        restoring = expected == null ? null : Uri.parse(expected);
        AppListModel model = new ViewModelProvider(requireActivity()).get(AppListModel.class);
        // A new process must wait for the pending picker result. Listing the sources
        // here would race the callback and could make the job ignore the scan.
        job.start(requireActivity().getApplication(), model.getAppRepository(),
                state != null && state.getBoolean("interrupted"), pickingFirst || pickerOpen);
        job.display.observe(this, page -> { if (isResumed()) render(); });
        if (pickingFirst && state == null) choose(null);
    }

    @Override public void onSaveInstanceState(Bundle out) {
        out.putBoolean("interrupted", job.work != null || job.batch != null);
        out.putBoolean("picking", pickingFirst);
        out.putBoolean("pickerOpen", pickerOpen);
        if (restoring != null) out.putString("restoring", restoring.toString());
        super.onSaveInstanceState(out);
    }

    private void choose(Uri source) {
        pickerOpen = true;
        restoring = source;
        picker.launch(source);
    }

    private void picked(Uri folder) {
        boolean first = pickingFirst;
        Uri expected = restoring;
        restoring = null;
        pickerOpen = false;
        pickingFirst = false;
        if (folder == null || (expected != null && !expected.equals(folder))) {
            // Only Add folder may persist a grant for a different tree.
            if (first) dismiss();
            else job.list(expected, folder != null);
            return;
        }
        try {
            requireContext().getContentResolver().takePersistableUriPermission(folder,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException temporaryGrant) {
            // Use the current read grant. A lost grant can be renewed from the source list.
        }
        job.scan(folder, false);
    }

    @Override public Dialog onCreateDialog(Bundle state) {
        GameMenuDialog menu = new GameMenuDialog(requireContext(), "");
        menu.useEdgePanel();
        menu.setCanceledOnTouchOutside(false);
        return menu;
    }

    @Override public void onResume() {
        super.onResume();
        render();
    }

    @Override public void onDestroyView() {
        progress = null;
        progressPage = null;
        super.onDestroyView();
    }

    private void render() {
        GameMenuDialog menu = (GameMenuDialog) requireDialog();
        if (job.work != null) {
            working(menu);
            return;
        }
        progress = null;
        progressPage = null;
        if (job.notifySettings) {
            getParentFragmentManager().setFragmentResult(CHANGED, new Bundle());
            job.notifySettings = false;
        }
        if (job.notifyLibrary) {
            getParentFragmentManager().setFragmentResult("setup-installed", new Bundle());
            job.notifyLibrary = false;
        }
        menu.artwork();
        switch (job.page) {
            case LIST: list(menu); break;
            case SOURCE: source(menu); break;
            case CONFIRM: confirm(menu); break;
            case SCAN: summary(menu, false); break;
            case RESULTS: summary(menu, true); break;
            case CHOOSE: games(menu, false); break;
            case REVIEW: games(menu, true); break;
            case ITEM: review(menu); break;
            case ERROR:
                menu.page(getString(R.string.settings_game_folders));
                menu.message(job.status);
                if (job.source != null) menu.action(getString(R.string.system_retry),
                        R.drawable.ic_theme_update, () -> job.scan(job.source.uri, job.requestedInstall));
                else menu.action(getString(R.string.system_retry), R.drawable.ic_theme_update, job::list);
                add(menu);
                menu.setBackAction(job.source == null ? this::dismiss : job::list);
                break;
        }
    }

    private void working(GameMenuDialog menu) {
        boolean installing = job.work == Work.INSTALL;
        if (progressPage != job.work) {
            progressPage = job.work;
            int label = installing ? R.string.setup_installing : job.work == Work.SCAN
                    ? R.string.folders_scanning : job.work == Work.LIST
                    ? R.string.settings_game_folders : R.string.folders_remove;
            menu.page(getString(label));
            progress = menu.statusMessage("");
            progress.setMaxLines(3);
            progress.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if (job.work != Work.REMOVE) {
                Runnable cancel = job.work == Work.LIST ? this::dismiss : job::stop;
                menu.action(getString(installing ? R.string.setup_stop : android.R.string.cancel),
                        R.drawable.ic_popup_close, cancel);
                menu.setBackAction(cancel);
            }
        }
        progress.setText(installing && job.stopping ? getString(R.string.folders_stopping) : job.status);
    }

    private void add(GameMenuDialog menu) {
        menu.action(getString(R.string.library_add_folder), R.drawable.ic_library_plus, () -> choose(null));
    }

    private void list(GameMenuDialog menu) {
        menu.page(getString(R.string.settings_game_folders));
        if (job.sources.isEmpty()) menu.message(getString(R.string.folders_none_selected));
        add(menu);
        if (!job.sources.isEmpty()) menu.divider();
        for (FolderSource source : job.sources) {
            String availability = getString(source.online ? R.string.folders_available : R.string.folders_offline);
            String label = source.name + " · " + availability;
            if (!source.path.isEmpty()) label += "\n" + source.path;
            menu.action(label, R.drawable.ic_setting_folder, () -> {
                job.wrongFolder = false;
                job.source = source;
                job.show(Page.SOURCE);
            });
        }
        menu.setBackAction(this::dismiss);
    }

    private void source(GameMenuDialog menu) {
        FolderSource source = job.source;
        menu.page(source.name);
        if (!source.path.isEmpty()) menu.message(source.path);
        if (source.online) {
            menu.primaryAction(getString(R.string.folders_install), R.drawable.ic_theme_download,
                    () -> job.scan(source.uri, true));
        } else {
            menu.message(getString(job.wrongFolder ? R.string.folders_wrong_source : R.string.folders_offline_help));
            menu.action(getString(R.string.folders_restore), R.drawable.ic_setting_folder,
                    () -> choose(source.uri));
        }
        menu.action(getString(R.string.folders_rescan), R.drawable.ic_theme_update,
                () -> job.scan(source.uri, false));
        menu.divider();
        menu.action(getString(R.string.folders_remove), R.drawable.ic_popup_close, () -> job.remove(false));
        menu.setBackAction(job::list);
    }

    private void confirm(GameMenuDialog menu) {
        menu.confirmationPage(getString(R.string.folders_remove));
        String count = job.removalCount == 0 ? getString(R.string.folders_no_loss)
                : getResources().getQuantityString(R.plurals.folders_disappear, job.removalCount, job.removalCount);
        menu.message(job.source.name + "\n" + (job.countsChanged ? getString(R.string.folders_changed) + "\n" : "")
                + count + " " + getString(R.string.folders_keep));
        Runnable cancel = () -> job.show(Page.SOURCE);
        menu.focusSetting(getString(android.R.string.cancel));
        menu.action(getString(android.R.string.cancel), R.drawable.ic_popup_back, cancel);
        menu.action(getString(R.string.folders_remove), R.drawable.ic_popup_close, () -> job.remove(true));
        menu.setBackAction(cancel);
    }

    private void summary(GameMenuDialog menu, boolean results) {
        FolderBatch batch = job.batch;
        int fresh = batch.count(State.NEW);
        int installed = batch.count(State.INSTALLED);
        int present = batch.count(State.PRESENT);
        int attention = batch.count(State.REVIEW) + batch.count(State.FAILED);
        int direct = batch.count(State.DIRECT);
        String title = results ? getString(R.string.folders_results)
                : job.requestedInstall ? getString(R.string.folders_install) : job.source.name;
        menu.page(title);
        String message = results
                ? getString(R.string.folders_result_counts, installed, present, batch.count(State.FAILED))
                : getString(R.string.folders_summary, fresh, present, attention);
        if (batch.items.isEmpty()) message = getString(R.string.folders_no_games);
        if (results && fresh > 0) message += "\n" + getString(R.string.folders_remaining, fresh);
        if (direct > 0) message += "\n" + getString(R.string.folders_direct, direct);
        if (batch.unreadable > 0) message += "\n" + getResources().getQuantityString(
                R.plurals.folders_unreadable, batch.unreadable, batch.unreadable);
        if (batch.limited) message += "\n" + getString(R.string.folders_scan_limit);
        menu.message(message);
        if (results && batch.retry.isEmpty()) menu.focusSetting(getString(R.string.transfer_done));
        if (!batch.retry.isEmpty()) {
            menu.primaryAction(getString(R.string.setup_retry, batch.retry.size()),
                    R.drawable.ic_theme_update, () -> job.install(batch.retry));
        }
        if (fresh > 0) {
            if (batch.retry.isEmpty()) menu.primaryAction(getString(R.string.folders_install_all),
                    R.drawable.ic_theme_download, () -> job.install(batch.list(false)));
            menu.action(getString(R.string.folders_choose), R.drawable.ic_library_list, () -> {
                job.pageIndex = 0;
                job.show(Page.CHOOSE);
            });
        }
        if (attention > 0) menu.action(getString(R.string.folders_review, attention),
                R.drawable.ic_library_search, () -> {
                    job.pageIndex = 0;
                    job.show(Page.REVIEW);
                });
        if (batch.unreadable > 0 || batch.limited || batch.items.isEmpty())
            menu.action(getString(R.string.folders_rescan), R.drawable.ic_theme_update,
                    () -> job.scan(job.source.uri, job.requestedInstall));
        menu.action(getString(!results && fresh > 0 ? R.string.folders_scan_only : R.string.transfer_done),
                R.drawable.ic_check, this::dismiss);
        menu.setBackAction(job::list);
    }

    private void games(GameMenuDialog menu, boolean review) {
        List<Item> items = job.batch.list(review);
        int pages = (items.size() + PAGE_SIZE - 1) / PAGE_SIZE;
        String heading = review ? getString(R.string.folders_review, items.size()) : getString(R.string.folders_choose);
        int first = job.pageIndex * PAGE_SIZE;
        int end = Math.min(items.size(), first + PAGE_SIZE);
        menu.page(pages > 1 ? heading + "  " + (job.pageIndex + 1) + "/" + pages : heading);
        if (!review) {
            Button install = menu.primaryAction(getString(R.string.folders_install_selected, job.selected.size()),
                    R.drawable.ic_theme_download, () -> job.install(new ArrayList<>(job.selected)));
            refreshSelection(install);
            if (first < end && job.selected.isEmpty()) menu.focusSetting(items.get(first).card.getTitle());
            for (Item item : items.subList(first, end)) {
                String label = item.card.getTitle();
                menu.toggle(label, job.selected.contains(item), checked -> {
                    if (checked) job.selected.add(item);
                    else job.selected.remove(item);
                    refreshSelection(install);
                });
            }
        } else {
            for (Item item : items.subList(first, end)) {
                String label = item.card.getTitle() + "\n" + getString(item.reason);
                menu.action(label, R.drawable.ic_setting_message, () -> {
                    job.item = item;
                    job.show(Page.ITEM);
                });
            }
        }
        if (end < items.size()) menu.action(getString(R.string.folders_next),
                R.drawable.ic_theme_arrow, () -> { job.pageIndex++; job.show(job.page); });
        if (first > 0) menu.action(getString(R.string.folders_previous),
                R.drawable.ic_popup_back, () -> { job.pageIndex--; job.show(job.page); });
        menu.setBackAction(() -> job.show(job.results ? Page.RESULTS : Page.SCAN));
    }

    private void refreshSelection(Button action) {
        action.setText(getString(R.string.folders_install_selected, job.selected.size()));
        action.setEnabled(!job.selected.isEmpty());
        action.setAlpha(action.isEnabled() ? 1f : 0.5f);
    }

    private void review(GameMenuDialog menu) {
        Item item = job.item;
        menu.page(item.card.getTitle());
        menu.artwork(item.card.getImagePathExt());
        menu.message(item.source.displayName + "\n" + getString(item.reason));
        Runnable back = () -> job.show(Page.REVIEW);
        if (item.duplicate) {
            menu.message(getString(R.string.transfer_duplicate_notice));
            menu.action(getString(R.string.menu_back), R.drawable.ic_popup_back, back);
            menu.action(getString(R.string.installer_separate), R.drawable.ic_theme_download, job::separateCopy);
        } else if (item.reason == R.string.folders_ambiguous || item.reason == R.string.folders_manual) {
            menu.action(getString(R.string.folders_review_one), R.drawable.ic_library_search, () -> {
                AdditionalGames.install(requireContext(), getParentFragmentManager(), item.source.uri,
                        false, false, item.source.platform);
                dismiss();
            });
        } else if (item.state == State.FAILED) {
            menu.action(getString(R.string.system_retry), R.drawable.ic_theme_update,
                    () -> job.install(java.util.Collections.singletonList(item)));
        } else {
            menu.action(getString(R.string.folders_rescan), R.drawable.ic_theme_update,
                    () -> job.scan(job.source.uri, false));
        }
        menu.setBackAction(back);
    }
}
