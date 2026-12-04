// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.util;

public interface TimerListener extends EventListener {
    void timerExpired(Timer timer);
}
