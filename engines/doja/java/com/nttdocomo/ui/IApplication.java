// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui;

import javax.microedition.midlet.MIDlet;

public abstract class IApplication extends MIDlet {
    private static IApplication current;
    private boolean started;
    protected IApplication() { current = this; }
    public static IApplication getCurrentApp() { return current; }
    public final String getParameter(String key) { return getAppProperty(parameterPrefix() + key); }
    protected String parameterPrefix() { return "DoJa-"; }
    public abstract void start();
    public void resume() {}
    public final void startApp() {
        if (started) resume();
        else {
            started = true;
            org.microemu.microedition.ImplFactory.registerGCF("resource",new com.nttdocomo.io.Resources());
            org.microemu.microedition.ImplFactory.registerGCF("scratchpad",new com.nttdocomo.io.Scratchpad(getParameter("SPsize"), parameterPrefix().equals("Star-")));
            start();
        }
    }
    public final void pauseApp() { AudioPresenter.stopAll(); }
    public final void destroyApp(boolean unconditional) { AudioPresenter.stopAll(); current = null; }
    public final void terminate() { notifyDestroyed(); }
}
