// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7;

import android.app.Application;
import java.io.File;
import java.util.concurrent.Callable;

/** The portable activity is part of the app. The guest is only ever read as data. */
final class EngineLoader {
    static final String ENTRY = "io.github.eriark.abyssme.wp7.runtime.Player";

    static ClassLoader load(Application host, String id, Callable<File> game) {
        return host.getClassLoader();
    }
}
