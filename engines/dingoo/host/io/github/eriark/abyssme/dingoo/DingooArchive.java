/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.dingoo;

import java.util.*;

final class DingooArchive {
    static boolean executable(String path) {
        String lower=path.toLowerCase(Locale.ROOT);
        return lower.endsWith(".app") || lower.endsWith(".cc") || lower.endsWith(".c2s") || lower.endsWith(".c3s");
    }
}
