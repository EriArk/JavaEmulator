// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui;

import android.app.Activity;
import android.view.WindowManager;
import javax.microedition.util.ContextHolder;

public final class PhoneSystem {
    private PhoneSystem() {}

    public static void setAttribute(int device, int value) {
        if (device != 0) return;
        if (value != 0 && value != 1) throw new IllegalArgumentException("Invalid backlight value");
        Activity host = ContextHolder.getActivity();
        if (host == null) return;
        host.runOnUiThread(() -> {
            int flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
            if (value == 1) host.getWindow().addFlags(flag);
            else host.getWindow().clearFlags(flag);
        });
    }
}
