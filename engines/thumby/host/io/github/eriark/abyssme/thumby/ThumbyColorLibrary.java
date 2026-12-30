/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.thumby;

import java.util.Properties;

public final class ThumbyColorLibrary extends ThumbyLibrary {
    public ThumbyColorLibrary() { super(true, ThumbyColorActivity.class); }

    @Override protected boolean refreshContentOnImport(Properties info) {
        // A native card ID is the hash of the checked UF2, even if it arrived in a ZIP.
        return "rp2350".equals(info.getProperty("board"));
    }
}
