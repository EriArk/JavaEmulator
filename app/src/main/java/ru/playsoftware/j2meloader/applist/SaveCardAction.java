// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.Executor;

import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import ru.playsoftware.j2meloader.storage.LibraryMove;

/** Optional private media for a stopped game. Never create files while building the menu. */
final class SaveCardAction {
    private final GameMenuDialog menu;
    private final Context app;
    private final Runnable back;
    private final String path, title;
    private final Handler main = new Handler(Looper.getMainLooper());

    private SaveCardAction(GameMenuDialog menu, ExternalLibrary.Item game, Runnable back) {
        this.menu = menu;
        this.app = menu.getContext().getApplicationContext();
        this.back = back;
        this.path = game.getPath();
        this.title = game.getTitle();
    }

    static void offer(GameMenuDialog menu, ExternalLibrary.Item game, Executor worker, Runnable back) {
        if (!"gxb".equals(game.getVersion()) && !"fxe".equals(game.getVersion())) return;
        SaveCardAction setup = new SaveCardAction(menu, game, back);
        Button action = menu.action(menu.text(R.string.gp32_create_card), android.R.drawable.ic_menu_save, () -> {});
        action.setVisibility(View.GONE);
        int platform = game.platformId();
        worker.execute(() -> {
            try {
                File library = StoragePaths.library(setup.app);
                ExternalLibrary.PackageProvider provider = ExternalLibrary.packageProvider(platform);
                if (!provider.canCreateSaveCard(setup.app, setup.path)) return;
                setup.main.post(() -> {
                    if (!menu.isShowing() || action.getParent() == null) return;
                    action.setOnClickListener(v -> setup.confirm(library, provider));
                    action.setVisibility(View.VISIBLE);
                });
            } catch (IOException | RuntimeException | LinkageError unavailable) {
                // Optional media. Leave all other library actions in place.
            }
        });
    }

    private void confirm(File library, ExternalLibrary.PackageProvider provider) {
        menu.confirmationPage(menu.text(R.string.gp32_create_card));
        menu.message(menu.getContext().getString(R.string.gp32_create_card_prompt, title));
        menu.action(menu.text(R.string.game_cancel), android.R.drawable.ic_menu_close_clear_cancel, back);
        menu.action(menu.text(R.string.gp32_create_card), android.R.drawable.ic_menu_save, () -> {
            menu.page(menu.text(R.string.gp32_create_card));
            menu.message(menu.text(R.string.gp32_card_progress));
            menu.setCancelable(false);
            // The fragment's scan executor is interrupted on rotation. A confirmed write must finish.
            new Thread(() -> create(library, provider), "GP32 save card").start();
        });
        menu.setBackAction(back);
    }

    private void create(File library, ExternalLibrary.PackageProvider provider) {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
        int result;
        try {
            new LibraryMove(app).withCurrentLibrary(library, () -> provider.createSaveCard(app, path));
            result = R.string.gp32_card_ready;
        } catch (Exception | LinkageError error) {
            android.util.Log.w("SaveCard", "Could not create private media (" + error.getClass().getSimpleName() + ")");
            result = R.string.gp32_card_failed;
        }
        int message = result;
        main.post(() -> {
            if (!menu.isShowing()) return;
            menu.setCancelable(true);
            menu.page(menu.text(R.string.gp32_create_card));
            menu.message(menu.text(message));
            menu.action(menu.text(R.string.transfer_done), R.drawable.ic_check, back);
            menu.setBackAction(back);
        });
    }
}
