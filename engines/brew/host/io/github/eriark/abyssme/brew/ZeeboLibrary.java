// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.brew;

import java.util.Properties;

public final class ZeeboLibrary extends BrewLibrary {
    public ZeeboLibrary() { super("zeebo", ZeeboActivity.class); }
    @Override protected int platformId(Properties p) { return 55; }
    @Override protected String platformName(Properties p) { return "Zeebo"; }
    @Override protected String variant(Properties p) { return "Zeebo console"; }
    @Override protected int firstCardId() { return -880000000; }
}
