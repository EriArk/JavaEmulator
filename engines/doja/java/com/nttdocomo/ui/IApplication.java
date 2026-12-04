// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui;

import javax.microedition.midlet.MIDlet;

public abstract class IApplication extends MIDlet {
    private static IApplication current;
    private boolean started;
    private final com.nttdocomo.io.HttpTransport transport = new com.nttdocomo.io.HttpTransport();
    protected IApplication() { current = this; }
    public static IApplication getCurrentApp() { return current; }
    public final String getParameter(String key) { return getAppProperty(parameterPrefix() + key); }
    public final String[] getArgs() {
        String args = getParameter("AppParam");
        return args == null || args.trim().isEmpty() ? new String[0] : args.trim().split("\\s+");
    }
    public final String getSourceURL() {
        String url = getParameter("PackageURL");
        return url == null ? "" : url;
    }
    protected String parameterPrefix() { return "DoJa-"; }
    public abstract void start();
    public void resume() {}
    public final void startApp() {
        if (started) resume();
        else {
            started = true;
            org.microemu.microedition.ImplFactory.registerGCF("resource",new com.nttdocomo.io.Resources());
            org.microemu.microedition.ImplFactory.registerGCF("scratchpad",new com.nttdocomo.io.Scratchpad(getParameter("SPsize"), parameterPrefix().equals("Star-")));
            org.microemu.microedition.ImplFactory.registerGCF("http", transport);
            org.microemu.microedition.ImplFactory.registerGCF("https", transport);
            start();
        }
    }
    public final void pauseApp() { AudioPresenter.stopAll(); }
    public final void destroyApp(boolean unconditional) {
        AudioPresenter.stopAll();
        org.microemu.microedition.ImplFactory.unregistedGCF("http", transport);
        org.microemu.microedition.ImplFactory.unregistedGCF("https", transport);
        current = null;
    }
    public final void launch(int type, String[] args) {
        if ((type != 1 && type != 13) || args == null || args.length == 0)
            throw new IllegalArgumentException("Unsupported launch target");
        android.net.Uri uri = android.net.Uri.parse(args[0]);
        if (!"https".equalsIgnoreCase(uri.getScheme()) && !"http".equalsIgnoreCase(uri.getScheme()))
            throw new IllegalArgumentException("Expected a browser URL");
        try { platformRequest(args[0]); }
        catch (javax.microedition.io.ConnectionNotFoundException e) { throw new IllegalStateException(e); }
    }
    public final void terminate() { notifyDestroyed(); }
}
