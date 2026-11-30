// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Runs only in the game process. Let SDL shut down an active game before changing its save root. */
public final class Wp7Close extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        Activity active = Wp7Controls.active;
        if (active != null && active.getClass().getName().endsWith(".Player")) active.finish();
        else android.os.Process.killProcess(android.os.Process.myPid());
    }
}
