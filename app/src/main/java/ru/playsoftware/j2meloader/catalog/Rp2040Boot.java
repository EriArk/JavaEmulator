// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;

public final class Rp2040Boot {
    private Rp2040Boot() {}

    public static InputStream open(Context context, File override, String boardImage) throws IOException {
        try {
            return Files.newInputStream(override.toPath());
        } catch (NoSuchFileException missing) {
            return context.getAssets().open("rp2040/" + boardImage);
        }
    }
}
