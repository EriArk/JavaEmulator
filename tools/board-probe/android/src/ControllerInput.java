// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.input;

public interface ControllerInput {
    interface Sink {
        void press(int code);
        void release(int code);
        void repeat(int code);
    }
}
