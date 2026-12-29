// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gameking;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public final class VSmileActivity extends GameKingGameActivity {
    @Override protected String engine() { return "vsmile"; }
    @Override protected int width() { return 320; }
    @Override protected int height() { return 240; }
    @Override protected int displayWidth() { return width(); }
    @Override protected String error() { return portableCore() ? PocketCore.error() : super.error(); }
    @Override protected File prepareCommand(String id) throws IOException {
        String revision = VSmileLibrary.bios(this);
        File cart = new VSmileLibrary().cart(this,id);
        if (portableCore()) {
            File bios = new File(VSmileLibrary.biosRoot(this), "vsmile_" + revision + ".bin");
            return writeCommand("vsmile", bios, cart);
        }
        String command = "vsmile -skip_gameinfo -nothrottle -bios " + revision + " -rompath " +
                quoted(VSmileLibrary.biosRoot(this).getParentFile());
        if (cart != null) command += " -cart " + quoted(cart);
        File file = new File(getFilesDir(),"vsmile.cmd");
        Files.write(file.toPath(),command.getBytes(StandardCharsets.UTF_8));
        return file;
    }
}
