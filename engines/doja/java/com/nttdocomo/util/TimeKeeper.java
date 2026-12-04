// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.util;

public interface TimeKeeper {
    int getMinTimeInterval();
    int getResolution();
    void start();
    void stop();
    void dispose();
}
