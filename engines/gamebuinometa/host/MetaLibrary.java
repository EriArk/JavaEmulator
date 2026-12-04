/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gamebuinometa;

import ru.playsoftware.j2meloader.handheld.SamdLibrary;

public final class MetaLibrary extends SamdLibrary {
    public MetaLibrary() { super("gamebuinometa", MetaActivity.class, false); }
}
