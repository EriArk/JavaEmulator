// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.handheld;

import android.content.res.AssetManager;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import org.junit.Test;
import ru.playsoftware.j2meloader.BuildConfig;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

public class BoardAssetsTest {
    private void verify(File rom) throws IOException {
        AssetManager assets = InstrumentationRegistry.getInstrumentation().getTargetContext().getAssets();
        BoardWebActivity.requireRuntime(assets::open, rom);
        String dir = rom != null ? "boards/esp/" : "boards/pico/";
        for (String name : new String[]{"LICENSE.txt", "NOTICE.txt", "emscripten.txt"}) {
            try (InputStream stream = assets.open(dir + name)) {
                assertTrue(name, stream.read() >= 0);
            }
        }
    }

    @Test public void espboyHasNativeFirmwareRuntime() throws IOException {
        assumeTrue(BuildConfig.ESPBOY_PROBE);
        File cache = InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir();
        File rom = File.createTempFile("board", ".rom", cache);
        try (RandomAccessFile file = new RandomAccessFile(rom, "rw")) {
            for (long size : new long[]{0, 65535, 65537}) {
                file.setLength(size);
                IOException error = assertThrows(IOException.class, () -> verify(rom));
                assertTrue(error.getMessage(), error.getMessage().contains("64 KiB ESP8266"));
            }
            file.setLength(65536);
            verify(rom);
        } finally {
            rom.delete();
        }
    }

    @Test public void thumbyColorHasNativeFirmwareRuntime() throws IOException {
        assumeTrue(BuildConfig.THUMBY_COLOR_PROBE);
        verify(null);
    }

    @Test public void missingRuntimeTakesPriorityOverSystemFiles() {
        for (File rom : new File[]{null, new File("missing.rom")}) {
            String dir = rom == null ? "boards/pico/" : "boards/esp/";
            String board = rom == null ? "Thumby Color" : "ESPboy";
            for (String missing : new String[]{"webgames/session.js", "boards/common/board.html",
                    "boards/common/screen.js", "boards/common/worker.js", dir + "core.js", dir + "core.wasm"}) {
                IOException error = assertThrows(IOException.class, () -> BoardWebActivity.requireRuntime(path -> {
                    if (missing.equals(path)) throw new FileNotFoundException(path);
                    return new ByteArrayInputStream(new byte[]{1});
                }, rom));
                assertEquals(missing, error.getCause().getMessage());
                assertTrue(error.getMessage(), error.getMessage().contains("APK"));
                assertTrue(error.getMessage(), error.getMessage().contains(board));
            }
        }
    }

    @Test public void incompleteModulesFailBeforeLaunch() {
        for (File rom : new File[]{null, new File("missing.rom")}) {
            for (byte[] bad : new byte[][]{new byte[0], new byte[9],
                    {0, 97, 115, 109, 1, 0, 0, 0}, {0, 97, 115, 109, 2, 0, 0, 0, 1}}) {
                IOException error = assertThrows(IOException.class, () -> BoardWebActivity.requireRuntime(
                        path -> new ByteArrayInputStream(path.endsWith(".wasm") ? bad : new byte[]{1}), rom));
                assertTrue(error.getMessage(), error.getMessage().contains("APK"));
            }
        }
    }
}
