// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.io;

public class ConnectionException extends java.io.IOException {
    private final int status;
    public ConnectionException(int status, String message) { super(message); this.status = status; }
    public int getStatus() { return status; }
}
