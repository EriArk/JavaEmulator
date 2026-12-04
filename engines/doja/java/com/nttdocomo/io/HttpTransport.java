// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.io;

import java.io.IOException;
import javax.microedition.io.Connection;
import org.microemu.microedition.io.ConnectorAdapter;

public final class HttpTransport extends ConnectorAdapter {
    private static final class Http extends org.microemu.cldc.http.Connection implements HttpConnection {}
    private static final class Https extends org.microemu.cldc.https.Connection implements HttpConnection {}

    public Connection open(String url, int mode, boolean timeouts) throws IOException {
        org.microemu.cldc.http.Connection connection = url.startsWith("https:") ? new Https() : new Http();
        return connection.openConnection(url, mode, timeouts);
    }
}
