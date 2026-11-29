// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.io;

import java.io.*;
import javax.microedition.io.*;
import javax.microedition.util.ContextHolder;
import org.microemu.microedition.io.ConnectorAdapter;

public final class Resources extends ConnectorAdapter {
    public Connection open(String name,int mode,boolean timeouts) throws IOException {
        if (!name.startsWith("resource:///")) throw new IOException("Invalid resource path");
        String path = name.substring(11);
        return new InputConnection() {
            private boolean closed;
            public InputStream openInputStream() throws IOException {
                if (closed) throw new IOException("Resource closed");
                InputStream in = ContextHolder.getResourceAsStream(null,path);
                if (in == null) throw new FileNotFoundException(path);
                return in;
            }
            public DataInputStream openDataInputStream() throws IOException { return new DataInputStream(openInputStream()); }
            public void close() { closed = true; }
        };
    }
}
