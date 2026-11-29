/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.pewpew;

import io.github.eriark.abyssme.thumby.ThumbyLibrary;
import java.util.Properties;

public final class PewLibrary extends ThumbyLibrary {
    public PewLibrary() { super("pewpew", true, PewActivity.class); }
    @Override protected int platformId(Properties p) { return 45; }
    @Override protected String platformName(Properties p) { return "PewPew / Lite"; }
    @Override protected String variant(Properties p) { return "PewPew Python"; }
    @Override protected int firstCardId() { return -940000000; }
}
