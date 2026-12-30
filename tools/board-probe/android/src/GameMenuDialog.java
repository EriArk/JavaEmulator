// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.input;

public interface GameMenuDialog {
    void action(String label, int icon, Runnable action);
    void dismiss();
}
