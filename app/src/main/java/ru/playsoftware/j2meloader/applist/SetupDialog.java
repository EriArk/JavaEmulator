// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.HandheldFormat;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.config.ProfilesManager;
import ru.playsoftware.j2meloader.config.SettingsTrial;

/** One retained queue for shelf imports and for repairing a missing prerequisite at Play. */
public final class SetupDialog extends DialogFragment {
    private static final String TAG = "game-setup";
    private Job job;
    // Keep potentially large document lists out of the activity saved-state transaction.
    private List<Uri> initialFiles;
    private ProfileModel initialTrial;
    private final ActivityResultLauncher<String[]> picker = registerForActivityResult(
            new ActivityResultContracts.OpenMultipleDocuments(), uris -> job.picked(uris));

    static void bbkModels(GameMenuDialog menu, java.util.function.Consumer<String> pick) {
        for (String model : new String[]{"a4980", "a4988"}) {
            menu.action(model.toUpperCase(java.util.Locale.ROOT), R.drawable.ic_setting_folder,
                    () -> pick.accept(model));
        }
    }

    static int playLabel(Context c, AppItem game, int fallback) {
        return game instanceof ExternalLibrary.Item && ((ExternalLibrary.Item) game).missingSystemFile(c) != null
                ? R.string.platform_install_system : fallback;
    }

    public static boolean offer(Activity host, ExternalLibrary.Item game) {
        return offer(host, game, null);
    }

    static boolean offer(Activity host, ExternalLibrary.Item game, ProfileModel trial) {
        if (!(host instanceof FragmentActivity)) return false;
        String missing = game.missingSystemFile(host);
        if (missing == null) return false;
        Bundle args = new Bundle();
        args.putString("missing", missing);
        args.putString("path", game.getPath());
        args.putString("title", game.getTitle());
        args.putString("source", game.getSourceHash());
        open((FragmentActivity) host, game.platformId(), true, args, null, trial);
        return true;
    }

    static void batch(FragmentActivity host, int shelf, boolean system, String model, List<Uri> files) {
        Bundle args = new Bundle();
        args.putString("model", model);
        open(host, shelf, system, args, new ArrayList<>(files), null);
    }

    private static void open(FragmentActivity host, int shelf, boolean system, Bundle args, List<Uri> files, ProfileModel trial) {
        androidx.fragment.app.FragmentManager manager = host.getSupportFragmentManager();
        if (manager.findFragmentByTag(TAG) != null || manager.isStateSaved()) return;
        args.putInt("shelf", shelf);
        args.putBoolean("system", system);
        args.putString("root", StoragePaths.library(host).getAbsolutePath());
        SetupDialog dialog = new SetupDialog();
        dialog.initialFiles = files;
        dialog.initialTrial = trial == null ? null : ProfilesManager.copy(trial);
        dialog.setArguments(args);
        dialog.show(manager, TAG);
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setCancelable(false);
        job = new ViewModelProvider(this).get(Job.class);
        if (job.context == null) {
            Bundle args = requireArguments();
            job.context = requireContext().getApplicationContext();
            job.shelf = args.getInt("shelf");
            job.system = args.getBoolean("system");
            job.model = args.getString("model");
            job.root = args.getString("root");
            job.path = args.getString("path");
            job.source = args.getString("source");
            job.trial = initialTrial;
            job.missing = args.getString("missing");
            if (initialFiles != null) job.start(initialFiles);
            else if (job.path == null || state != null) job.interrupted = true; // Never replay writes after process death.
        }
        initialFiles = null;
        initialTrial = null;
        job.changed.observe(this, ignored -> { if (isResumed()) render(); });
    }

    @Override public Dialog onCreateDialog(Bundle state) {
        GameMenuDialog menu = new GameMenuDialog(requireContext(), LibraryQuery.PLATFORMS[job.shelf]);
        menu.useEdgePanel();
        return menu;
    }

    @Override public void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        if (getParentFragmentManager().isStateSaved() || job.finished) return;
        GameMenuDialog menu = (GameMenuDialog) requireDialog();
        if (job.running) {
            menu.page(getString(R.string.setup_installing) + "  " + job.progress + "/" + job.files.size());
            if (job.progress + 1 < job.files.size() && !job.stop) {
                Runnable stop = () -> { job.stop = true; render(); };
                menu.action(getString(R.string.setup_stop), android.R.drawable.ic_menu_close_clear_cancel, stop);
                menu.setBackAction(stop);
            } else menu.setBackAction(() -> {});
            return;
        }
        if (job.selection != null) {
            menu.page(job.selection.getMessage());
            for (String title : job.selection.entries) menu.action(title, 0, () -> {
                job.entry = title;
                job.selection = null;
                job.run();
            });
            menu.setBackAction(() -> {
                job.selection = null;
                job.progress++;
                job.run();
            });
            return;
        }
        if (job.updated) {
            job.updated = false;
            getParentFragmentManager().setFragmentResult("setup-installed", new Bundle());
        }
        if (job.interrupted || !job.sameLibrary()) {
            menu.page(getString(R.string.setup_install_error));
            menu.message(getString(R.string.setup_interrupted));
        } else if (job.errors.isEmpty() && !job.stop && (job.path == null || job.ready != null)) {
            if (job.ready != null) {
                resumeGame();
                return;
            }
            job.finished = true;
            dismiss();
            if (job.files.size() > 1) Toast.makeText(requireContext(),
                    getString(R.string.native_queue_completed_counts, job.completed, 0, 0), Toast.LENGTH_LONG).show();
            else if (job.system) Toast.makeText(requireContext(), R.string.platform_files_added, Toast.LENGTH_SHORT).show();
            return;
        } else {
            menu.page(job.errors.isEmpty() ? LibraryQuery.PLATFORMS[job.shelf] : getString(R.string.setup_install_error));
            if (job.files != null) menu.message(getString(R.string.native_queue_completed_counts,
                    job.completed, job.retry.size() - job.errors.size(), job.errors.size()));
            if (job.ready != null) {
                menu.action(getString(job.trial == null ? R.string.library_play : R.string.game_try_in_game),
                        android.R.drawable.ic_media_play, this::resumeGame);
            } else if (job.path != null && job.shelf == 76) {
                // Keep both model actions in view even on a short landscape screen.
                int next = job.trial == null ? R.string.library_play : R.string.game_try_in_game;
                menu.message(requireArguments().getString("title") + "\n"
                        + getString(R.string.platform_install_system) + " → " + getString(next) + "\n"
                        + job.missing.replace("\n", " · "));
            } else if (job.path != null) {
                menu.message(requireArguments().getString("title"));
                menu.message(job.trial == null ? getString(R.string.setup_need, job.missing)
                        : getString(R.string.recovery_files) + "\n\n" + job.missing);
            }
            if (!job.retry.isEmpty()) {
                menu.action(getString(R.string.setup_retry, job.retry.size()), android.R.drawable.ic_popup_sync,
                        () -> job.start(new ArrayList<>(job.retry)));
            }
            if (job.system && job.ready == null) {
                if (job.path == null) menu.message(getString(AppsListFragment.systemFilesHint(job.shelf)));
                if (job.shelf == 76 && job.path != null) {
                    // A BBK repair hint starts with the affected model. This
                    // only moves focus. Installation still requires a choice.
                    if (job.retry.isEmpty()) {
                        int end = job.missing.indexOf('\n');
                        if (end > 0) menu.focusSetting(job.missing.substring(0, end));
                        else if (job.model != null) menu.focusSetting(job.model.toUpperCase(java.util.Locale.ROOT));
                    }
                    bbkModels(menu, model -> {
                        job.pickerModel = model;
                        picker.launch(new String[]{"*/*"});
                    });
                } else {
                    menu.action(getString(R.string.platform_install_system), R.drawable.ic_setting_folder,
                            () -> picker.launch(new String[]{"*/*"}));
                }
            }
            if (!job.errors.isEmpty()) menu.message(android.text.TextUtils.join("\n\n", job.errors));
            if (job.failure != null) SetupReport.add(menu, job.shelf, job.failure);
        }
        menu.action(getString(android.R.string.cancel), android.R.drawable.ic_menu_close_clear_cancel, this::dismiss);
        menu.setBackAction(this::dismiss);
    }

    private void resumeGame() {
        if (job.finished) return;
        job.finished = true;
        try {
            if (!job.sameLibrary() || job.ready.missingSystemFile(requireContext()) != null)
                throw new IOException("Library changed during setup");
            if (job.trial == null) job.ready.launch(requireActivity(), false);
            else {
                launchTrial(job.trial, job.ready.loadGameSettings(), () -> job.ready.launchTrial(requireActivity()));
                getParentFragmentManager().setFragmentResult("setup-trial-started", new Bundle());
            }
        } catch (IOException | RuntimeException error) {
            android.util.Log.w(TAG, "Could not resume game after setup", error);
            Toast.makeText(requireContext(), R.string.helper_launch_failed, Toast.LENGTH_LONG).show();
        }
        dismiss();
    }

    // Keep drafts in memory until the matching game and its prerequisites are available.
    static void launchTrial(ProfileModel trial, ProfileModel installed, Runnable start) throws IOException {
        if (installed == null || installed.dir == null || !installed.dir.equals(trial.dir))
            throw new IOException("Game settings changed during setup");
        SettingsTrial.launch(trial, start);
    }

    public static final class Job extends ViewModel {
        private final ExecutorService worker = Executors.newSingleThreadExecutor();
        private final MutableLiveData<Integer> changed = new MutableLiveData<>();
        private final List<Uri> retry = new ArrayList<>();
        private final List<String> errors = new ArrayList<>();
        private Context context;
        private String root, model, path, missing, source;
        // Keep the outstanding picker separate from the model of the last retry queue.
        private String pickerModel;
        private ProfileModel trial;
        private int shelf;
        private boolean system, finished;
        private volatile boolean running, stop, updated, interrupted;
        private volatile int progress;
        private int completed;
        private List<Uri> files;
        private ExternalLibrary.Item ready;
        private Throwable failure;
        private ExternalLibrary.EntrySelection selection;
        private String entry;

        void picked(List<Uri> input) {
            String selected = pickerModel;
            pickerModel = null;
            if (input.isEmpty() || interrupted || running || finished) return;
            if (shelf == 76 && path != null) {
                if (selected == null) return;
                model = selected;
            }
            start(input);
        }

        void start(List<Uri> input) {
            if (running) return;
            files = input;
            retry.clear();
            errors.clear();
            failure = null;
            ready = null;
            completed = 0;
            progress = 0;
            stop = false;
            run();
        }

        private boolean sameLibrary() {
            try { return root.equals(StoragePaths.library(context).getAbsolutePath()); }
            catch (IllegalStateException unavailable) { return false; }
        }

        private void run() {
            running = true;
            changed.setValue(progress);
            worker.execute(() -> {
                try {
                    ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(shelf);
                    while (progress < files.size()) {
                        if (stop) {
                            retry.addAll(files.subList(progress, files.size()));
                            break;
                        }
                        if (!sameLibrary()) { interrupted = true; return; }
                        Uri file = files.get(progress);
                        String selected = entry;
                        entry = null;
                        try {
                            if (system) provider.installSystemFile(context, file, model);
                            else if (selected != null) provider.installEntry(context, file, selected);
                            else provider.install(context, file);
                            updated = true;
                            completed++;
                            if (shelf == 13 || shelf == 84) HandheldFormat.remember(context, file, shelf);
                        } catch (ExternalLibrary.EntrySelection choices) {
                            selection = choices;
                            return;
                        } catch (IOException | RuntimeException error) {
                            retry.add(file);
                            failure = error;
                            String name = new java.io.File(HandheldFormat.name(context, file)).getName();
                            String detail = error.getLocalizedMessage();
                            errors.add(name + (detail == null ? "" : "\n" + detail));
                        }
                        progress++;
                        changed.postValue(progress);
                    }
                    if (path != null && !stop && sameLibrary()) {
                        for (AppItem item : provider.read(context)) {
                            if (!(item instanceof ExternalLibrary.Item) || !path.equals(item.getPath())) continue;
                            ExternalLibrary.Item game = (ExternalLibrary.Item) item;
                            if (source != null && !source.equals(game.getSourceHash())) break;
                            String needed = game.missingSystemFile(context);
                            if (needed == null) ready = game;
                            else missing = needed;
                            return;
                        }
                        interrupted = true;
                    }
                } catch (IOException | RuntimeException unavailable) {
                    interrupted = true;
                } finally {
                    running = false;
                    changed.postValue(progress);
                }
            });
        }

        @Override protected void onCleared() {
            stop = true;
            worker.shutdown();
        }
    }
}
