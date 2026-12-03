// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.palm;

import java.io.File;
import ru.playsoftware.j2meloader.handheld.NativeHandheldProcess;

final class NativePalm extends NativeHandheldProcess {
    NativePalm(File state, Listener listener) { super(state, listener); }
    NativePalm(Listener listener) { super(listener); }
}
