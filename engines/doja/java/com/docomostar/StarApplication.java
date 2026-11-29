// SPDX-License-Identifier: GPL-3.0-only
package com.docomostar;

public abstract class StarApplication extends com.nttdocomo.ui.IApplication {
    public static StarApplication getThisStarApplication() { return (StarApplication)getCurrentApp(); }
    @Override protected String parameterPrefix() { return "Star-"; }
    public final void start() {
        started(0);
        activated(0);
    }
    public final void resume() { activated(-3); }
    public void started(int reason) { started(); }
    public void started() {}
    public void activated(int reason) { activated(); }
    public void activated() {}
}
