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
        copy(menu, summary(shelf, error));
    }

    public static void launch(GameMenuDialog menu, String reason) {
        copy(menu, summary(0, null) + " · " + failureType(reason));
    }

    // Only fixed labels can reach the clipboard, even if the game supplies the whole message.
    static String failureType(String reason) {
        if (reason != null) {
            for (String type : new String[]{"OutOfMemoryError", "NoClassDefFoundError", "NoSuchMethodError",
                    "ClassNotFoundException", "UnsatisfiedLinkError", "SecurityException", "IOException",
                    "NullPointerException", "IllegalArgumentException", "IllegalStateException",
                    "IndexOutOfBoundsException", "ArithmeticException", "VerifyError"}) {
                if (reason.contains(type)) return type;
            }
        }
        return "Game failure";
    }

    private static void copy(GameMenuDialog menu, String report) {
        Context context = menu.getContext();
        menu.action(menu.text(R.string.setup_copy), android.R.drawable.ic_menu_share, () -> {
            ClipboardManager clipboard = context.getSystemService(ClipboardManager.class);
            clipboard.setPrimaryClip(ClipData.newPlainText("AbyssME", report));
            if (Build.VERSION.SDK_INT < 33)
                Toast.makeText(context, R.string.setup_copied, Toast.LENGTH_SHORT).show();
        });
    }
}
