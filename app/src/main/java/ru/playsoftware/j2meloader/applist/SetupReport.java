// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.widget.Toast;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.input.GameMenuDialog;

public final class SetupReport {
    private SetupReport() {}

    // Never copy exception messages, stacks, user-visible titles, URIs or device identifiers.
    static String summary(int shelf, Throwable error) {
        String operation = shelf == 0 ? "Launch" : "Import · " + LibraryQuery.PLATFORMS[shelf];
        return "AbyssME " + BuildConfig.VERSION_NAME + " · API " + Build.VERSION.SDK_INT
                + " · " + Build.SUPPORTED_ABIS[0] + "\n" + operation
                + (error == null ? "" : " · " + error.getClass().getSimpleName());
    }

    public static void add(GameMenuDialog menu, int shelf, Throwable error) {
        Context context = menu.getContext();
        menu.action(menu.text(R.string.setup_copy), android.R.drawable.ic_menu_share, () -> {
            ClipboardManager clipboard = context.getSystemService(ClipboardManager.class);
            clipboard.setPrimaryClip(ClipData.newPlainText("AbyssME", summary(shelf, error)));
            if (Build.VERSION.SDK_INT < 33)
                Toast.makeText(context, R.string.setup_copied, Toast.LENGTH_SHORT).show();
        });
    }
}
