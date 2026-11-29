// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.util.Properties;

public final class WizLibrary extends Gp2xLibrary {
    public WizLibrary() { super("wiz"); }
    @Override protected int platformId(Properties info) { return 57; }
    @Override protected String platformName(Properties info) { return "GP2X Wiz"; }
    @Override protected String variant(Properties info) { return "Wiz"; }
    @Override protected int firstCardId() { return -856000000; }
}
