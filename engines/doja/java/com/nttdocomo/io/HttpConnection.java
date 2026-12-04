// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.io;

import java.io.IOException;

public interface HttpConnection extends javax.microedition.io.HttpConnection {
    default void connect() throws IOException { getResponseCode(); }
}
