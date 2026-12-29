/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gameking;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.input.GameMenuDialog;

public final class GameComActivity extends GameKingGameActivity {
    private File data;
    private boolean systemCard;
    private int frames;
    private String secondary;
    private final GameComLibrary library = new GameComLibrary();

    @Override protected String engine() { return "gamecom"; }
    @Override protected File sessionData(String id) throws IOException {
        data = super.sessionData(id);
        File marker = new File(data,"slot2");
        if (marker.isFile() && marker.length() == 64) {
            String hash = new String(Files.readAllBytes(marker.toPath()),StandardCharsets.US_ASCII);
            if (hash.matches("[a-f0-9]{64}")) {
                try { if (library.cartridge(this,hash) != null) secondary = hash; }
                catch (IOException missing) { secondary = null; }
            }
        }
        return secondary == null ? data : new File(data,"pairs/" + secondary);
    }
    @Override protected File prepareCommand(String id) throws IOException {
        File bios = GameComLibrary.biosDir(this);
        for (String part : new String[]{"internal.bin","external.bin"})
            if (!new File(bios,part).isFile()) throw new IOException("Use Install system files on the Game.com shelf to add " + part + ".");
        File game = library.cartridge(this,id);
        File second = secondary == null ? null : library.cartridge(this,secondary);
        systemCard = game == null;
        if (portableCore()) {
            File command = new File(getFilesDir(),"gamecom.portable");
            Files.write(command.toPath(), portableCommand(bios, game, second).getBytes(StandardCharsets.UTF_8));
            return command;
        }
        String args = "gamecom -skip_gameinfo -nothrottle -rompath " + quoted(bios.getParentFile());
        if (game != null) args += " -cart1 " + quoted(game);
        if (second != null) args += " -cart2 " + quoted(second);
        File command = new File(getFilesDir(),"gamecom.cmd");
        Files.write(command.toPath(),args.getBytes(StandardCharsets.UTF_8));
        return command;
    }
    static String portableCommand(File bios, File game, File second) throws IOException {
        return "gamecom\n" + checkedPath(bios) + "\n" + (game == null ? "" : checkedPath(game))
                + "\n" + (second == null ? "" : checkedPath(second)) + "\n";
    }

    @Override protected void more(GameMenuDialog menu) {
        super.more(menu);
        menu.action("Cartridge slot 2",0,() -> {
            menu.page("Cartridge slot 2");
            menu.message("Choosing a cartridge restarts the console.");
            menu.action("Empty slot",0,() -> choose(menu,null));
            try {
                for (AppItem item : library.read(this)) {
                    String id = item.getPath().substring("gamecom/".length());
                    if (library.cartridge(this,id) != null && !id.equals(getIntent().getStringExtra("installed")))
                        menu.action(item.getTitle(),id.equals(secondary) ? android.R.drawable.checkbox_on_background : 0,() -> choose(menu,id));
                }
            } catch (IOException error) { menu.message(error.getMessage()); }
        });
    }
    private void choose(GameMenuDialog menu, String id) {
        if (java.util.Objects.equals(id, secondary)) { menu.dismiss(); return; }
        try {
            Path marker = new File(data,"slot2").toPath();
            if (id == null) Files.deleteIfExists(marker);
            else {
                Path tmp = Files.createTempFile(data.toPath(),".slot-",null);
                try {
                    Files.write(tmp,id.getBytes(StandardCharsets.US_ASCII));
                    Files.move(tmp,marker,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                } finally { Files.deleteIfExists(tmp); }
            }
            menu.dismiss(); recreate();
        } catch (IOException error) { menu.message(error.getMessage()); }
    }
    @Override protected int width() { return 200; }
    @Override protected int height() { return 160; }
    @Override protected int displayWidth() { return width(); }
    @Override protected boolean usesStylus() { return true; }
    @Override protected boolean directTouchFirst() { return true; }
    @Override protected void stylus(float x,float y,boolean down) {
        int cell = down ? (Math.min(159, Math.max(0, (int)y)) / 16 << 4)
                | (Math.min(199, Math.max(0, (int)x)) / 16) : -1;
        if (portableCore()) PocketCore.pen(cell);
        else GameKingCore.pen(cell);
    }
    @Override protected boolean frame(int[] pixels) {
        if (!super.frame(pixels)) return false;
        frames++;
        return true;
    }
    @Override protected boolean artworkReady() {
        if (systemCard) return frames > 650;
        return (portableCore() ? PocketCore.displaySlot() : GameKingCore.displaySlot()) == 1;
    }
}
