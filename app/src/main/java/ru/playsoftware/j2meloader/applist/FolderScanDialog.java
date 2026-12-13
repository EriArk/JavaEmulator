// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.app.Dialog;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import androidx.fragment.app.DialogFragment;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.appsdb.AppRepository;
import ru.playsoftware.j2meloader.catalog.GameFolderIndexer;
import ru.playsoftware.j2meloader.input.GameMenuDialog;

/** Folder indexing is transactional, unlike a queue of independent shelf installs. */
public final class FolderScanDialog extends DialogFragment {
    private Scan scan;

    static FolderScanDialog create(Uri folder) {
        FolderScanDialog dialog = new FolderScanDialog();
        Bundle args = new Bundle();
        args.putParcelable("folder", folder);
        dialog.setArguments(args);
        return dialog;
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setCancelable(false);
        scan = new ViewModelProvider(this).get(Scan.class);
        if (state == null) start();
        else if (scan.thread == null) scan.message.setValue(getString(R.string.setup_interrupted));
        scan.message.observe(this, text -> { if (isResumed()) render(); });
    }

    private void start() {
        AppRepository repository = new ViewModelProvider(requireActivity()).get(AppListModel.class).getAppRepository();
        scan.start(requireContext().getApplicationContext(), repository, requireArguments().getParcelable("folder"));
    }

    @Override public Dialog onCreateDialog(Bundle state) {
        GameMenuDialog menu = new GameMenuDialog(requireContext(), getString(R.string.library_add_folder));
        menu.useEdgePanel();
        return menu;
    }

    @Override public void onResume() { super.onResume(); render(); }

    private void render() {
        GameMenuDialog menu = (GameMenuDialog) requireDialog();
        String text = scan.message.getValue();
        menu.page(getString(text == null ? R.string.folders_scanning : R.string.library_add_folder));
        if (text == null) {
            Runnable cancel = () -> { scan.thread.interrupt(); dismiss(); };
            menu.action(getString(android.R.string.cancel), android.R.drawable.ic_menu_close_clear_cancel, cancel);
            menu.setBackAction(cancel);
            return;
        }
        menu.message(text);
        if (scan.retry) {
            menu.action(getString(R.string.system_retry), android.R.drawable.ic_popup_sync, this::start);
            menu.action(getString(R.string.library_add_folder), R.drawable.ic_setting_folder, () -> {
                dismiss();
                getParentFragmentManager().setFragmentResult("choose-folder", new Bundle());
            });
        }
        menu.action(getString(R.string.menu_close), android.R.drawable.ic_menu_close_clear_cancel, this::dismiss);
        menu.setBackAction(this::dismiss);
    }

    public static final class Scan extends ViewModel {
        final MutableLiveData<String> message = new MutableLiveData<>();
        Thread thread;
        boolean retry;

        void start(Context context, AppRepository repository, Uri folder) {
            thread = new Thread(() -> {
                try {
                    GameFolderIndexer.Result result = GameFolderIndexer.scan(context, folder);
                    if (Thread.currentThread().isInterrupted()) return;
                    int added = repository.indexGames(result.games);
                    GameFolderIndexer.rememberFolder(context, folder);
                    retry = result.skippedFolders > 0 || result.limited || result.games.isEmpty();
                    message.postValue(result.summary(context, added));
                } catch (Exception error) {
                    if (Thread.currentThread().isInterrupted()) return;
                    retry = true;
                    message.postValue(context.getString(R.string.folders_add_failed, error.getMessage()));
                }
            }, "library-folder-scan");
            message.setValue(null);
            thread.start();
        }

        @Override protected void onCleared() { if (thread != null) thread.interrupt(); }
    }
}
