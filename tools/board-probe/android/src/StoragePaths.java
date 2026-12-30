// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.storage;

import android.content.Context;
import java.io.File;

public final class StoragePaths {
    public static File library(Context context) { return context.getFilesDir(); }
}
