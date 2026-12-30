// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.espboy;

import android.content.Context;
import java.io.File;

final class EspboyLibrary {
    static File siliconRom(Context context) {
        return new File(context.getFilesDir(), "espboy/system/esp8266.rom");
    }
}
