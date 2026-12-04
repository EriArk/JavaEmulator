// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.util.Locale;

public final class NspireDocument {
    private NspireDocument() {}
    public static boolean filename(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".tns") && !lower.endsWith(".img.tns") && !lower.endsWith(".rom.tns");
    }
}
