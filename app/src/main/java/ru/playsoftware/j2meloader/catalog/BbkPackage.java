// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.IOException;
import java.io.InputStream;

public final class BbkPackage {
    private BbkPackage() {}

    public static boolean matches(InputStream input) throws IOException {
        return input.read() == 'G' && input.read() == 'A' && input.read() == 'M' && input.read() == 0;
    }
}
