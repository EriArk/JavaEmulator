// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gameking;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import android.util.AtomicFile;
import android.util.Log;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import io.github.eriark.abyssme.gameking.LeapsterLibrary.Console;

public final class LeapsterActivity extends GameKingGameActivity {
    private int[] latestFrame;
    private Console console;
    private Path selection;
    private File data;

    @Override protected File sessionData(String id) throws IOException {
        File original = super.sessionData(id);
        selection = original.toPath().resolve("console-model");
        console = LeapsterLibrary.selectedConsole(this, selection);
        data = console == Console.ORIGINAL ? original : new File(original, console.driver);
        return data;
    }

    @Override protected void more(GameMenuDialog menu) {
        super.more(menu);
        menu.action("Console model · " + console.label, 0, () -> {
            menu.page("Console model");
            menu.message("Switching restarts this game. Each model keeps its own saves.");
            for (Console model : Console.values()) menu.action(model.label, 0, () -> {
                if (model == console) { menu.dismiss(); return; }
                if (model.installedRevision(this) < 0) {
                    menu.message("Install the " + model.label + " BIOS from the Leapster shelf.");
                    return;
                }
                AtomicFile marker = new AtomicFile(selection.toFile());
                FileOutputStream output = null;
                try {
                    output = marker.startWrite();
                    output.write(model.driver.getBytes(StandardCharsets.US_ASCII));
                    marker.finishWrite(output);
                } catch (IOException error) {
                    if (output != null) marker.failWrite(output);
                    menu.message(error.getMessage());
                    return;
                }
                menu.dismiss();
                recreate();
            });
            menu.setBackAction(() -> more(menu));
        });
    }
    private Path sessionEeprom;
    private AtomicFile consoleEeprom;

    @Override protected String engine() { return "leapster"; }
    @Override protected int width() { return 160; }
    @Override protected int height() { return 160; }
    @Override protected int displayWidth() { return width(); }
    @Override protected String error() { return portableCore() ? PocketCore.error() : super.error(); }
    @Override protected boolean frame(int[] pixels) {
        if (!super.frame(pixels)) return false;
        latestFrame = pixels;
        return true;
    }

    @Override protected boolean artworkReady() {
        if (!super.artworkReady() || latestFrame == null) return false;
        // The common country picker has the same two-tone frame for every game.
        int field = 0, border = 0;
        for (int i = 0; i < latestFrame.length; i += 17) {
            int rgb = latestFrame[i] & 0xffffff;
            if (rgb == 0x227799) field++;
            if (rgb == 0xaaddee) border++;
        }
        return field < 250 || border < 35;
    }

    @Override protected boolean usesStylus() { return true; }
    @Override protected boolean directTouchFirst() { return true; }
    @Override protected void stylus(float x, float y, boolean down) {
        int column = Math.max(0, Math.min(159, (int) x));
        int row = Math.max(0, Math.min(159, (int) y));
        int cell = down ? (row << 8) | column : -1;
        if (portableCore()) PocketCore.pen(cell);
        else GameKingCore.pen(cell);
    }
    @Override protected File prepareCommand(String id) throws IOException {
        int index = console.installedRevision(this);
        if (index < 0) throw new IOException("Install the " + console.label + " BIOS through the Leapster shelf.");
        if (portableCore()) {
            File bios = new File(console.biosDirectory(this), console.revisions[index][1]);
            File cart = new LeapsterLibrary().cart(this, id);
            File shared = new File(LeapsterLibrary.systemRoot(this), "portable");
            Files.createDirectories(shared.toPath());
            String command = console.driver + "\n" + checkedPath(bios) + "\n"
                    + (cart == null ? "" : checkedPath(cart)) + "\n" + checkedPath(shared) + "\n";
            File file = new File(getFilesDir(), console.driver + ".portable");
            Files.write(file.toPath(), command.getBytes(StandardCharsets.UTF_8));
            return file;
        }
        String revision = console.revisions[index][0];
        String machine = index == 0 ? console.driver : console.driver + "_" + index;
        sessionEeprom = data.toPath().resolve(machine).resolve("nvram");
        File shared = new File(LeapsterLibrary.systemRoot(this), "console");
        Files.createDirectories(shared.toPath());
        consoleEeprom = new AtomicFile(new File(shared, revision + ".eeprom"));
        if (consoleEeprom.getBaseFile().isFile()) {
            byte[] eeprom = consoleEeprom.readFully();
            if (eeprom.length == console.storageSize) {
                Files.createDirectories(sessionEeprom.getParent());
                Files.write(sessionEeprom, eeprom);
            }
        }
        if (console == Console.SECOND && !Files.isRegularFile(sessionEeprom)) {
            Files.createDirectories(sessionEeprom.getParent());
            Files.write(sessionEeprom, freshFlash(revision));
        }
        File cart = new LeapsterLibrary().cart(this,id);
        String command = console.driver + " -skip_gameinfo -nothrottle -bios " + revision + " -rompath " +
                quoted(LeapsterLibrary.systemRoot(this));
        command += " -nvram_directory " + quoted(data);
        if (cart != null) command += " -cart " + quoted(cart);
        File file = new File(getFilesDir(),"leapster.cmd");
        Files.write(file.toPath(),command.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    private byte[] freshFlash(String revision) {
        // Calibration recorded from the five targets on AbyssME's 160 x 160 virtual panel.
        int[] calibration = {0x100,0x06400640,0x000c0f31,0,0x0012fdb8,0x00097edc,
                0x0012fdb8,0,0x00097edc,1,0xd1,0};
        byte[] flash = new byte[Console.SECOND.storageSize];
        java.util.Arrays.fill(flash, (byte) 0xff);
        java.nio.ByteBuffer out = java.nio.ByteBuffer.wrap(flash).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        out.position(revision.equals("connb5") ? 0 : 4096);
        for (int copy = 0; copy < 2; copy++) for (int word : calibration) out.putInt(word);
        return flash;
    }

    @Override protected void stopCore() {
        super.stopCore();
        if (portableCore() || sessionEeprom == null || !Files.isRegularFile(sessionEeprom)) return;
        FileOutputStream output = null;
        try {
            byte[] bytes = Files.readAllBytes(sessionEeprom);
            if (bytes.length != console.storageSize) return;
            output = consoleEeprom.startWrite();
            output.write(bytes);
            consoleEeprom.finishWrite(output);
        } catch (IOException e) {
            if (output != null) consoleEeprom.failWrite(output);
            Log.w("AbyssLeapster", "Could not preserve console settings", e);
        }
    }
}
