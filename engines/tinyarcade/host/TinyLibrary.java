/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.tinyarcade;

import ru.playsoftware.j2meloader.handheld.SamdLibrary;

public final class TinyLibrary extends SamdLibrary {
    public TinyLibrary() { super("tinyarcade", TinyActivity.class, true); }
}
