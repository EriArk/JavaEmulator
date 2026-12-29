// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static javax.microedition.lcdui.Canvas.KEY_FIRE;
import static javax.microedition.lcdui.Canvas.KEY_RIGHT;

/** Exercise the exact input packets emitted by Gp2xActivity for LinuxPhoneKeys. */
final class JniProbe {
    private static final int BLUE=0xff0000ff, GREEN=0xff00ff00, RED=0xffff0000, BOTH=0xffff00ff;

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    private static MotoPortable open(File cache, File payload, Properties meta, File saves) throws IOException {
        String machine=meta.getProperty("machine");
        boolean ezx="motoezx".equals(machine);
        check(Gp2xPhones.supports(machine,false,ezx,!ezx),"Motorola shelf unavailable");
        check(!Gp2xPhones.supports(machine,true,!ezx,ezx),"Incorrect handset gate");
        return (MotoPortable)Gp2xPhones.open(cache,payload,meta,saves);
    }

    private static void expect(MotoPortable player, int color) throws Exception {
        int[] screen=new int[320*240];
        for (int i=0;i<250;i++) {
            if (player.exited()) throw new AssertionError("Guest stopped " + player.failure);
            if (player.frame(screen) && screen[0]==color && screen[screen.length-1]==color) return;
            Thread.sleep(5);
        }
        throw new AssertionError("Expected " + Integer.toHexString(color) + ", got " + Integer.toHexString(screen[0]));
    }

    private static void slot(MotoPortable player, boolean write, boolean success) throws Exception {
        CountDownLatch latch=new CountDownLatch(1);
        AtomicReference<String> result=new AtomicReference<>();
        player.checkpoint(write,error -> { result.set(error); latch.countDown(); });
        check(latch.await(4,TimeUnit.SECONDS),"Timed out waiting for a checkpoint");
        check((result.get()==null)==success,"Unexpected checkpoint status " + result.get());
    }

    private static LinuxPhoneKeys keys(MotoPortable player, Properties meta, boolean ezx) {
        return new LinuxPhoneKeys((sym,down) ->
                player.buttons(0x20000000 | (down ? 0x01000000 : 0) | sym),ezx ? null : meta);
    }

    private static void exercise(Path root, String machine, File input) throws Exception {
        boolean ezx=machine.equals("motoezx");
        Path work=Files.createDirectory(root.resolve("run-"+machine));
        File cache=Files.createDirectory(work.resolve("cache")).toFile();
        File stage=work.resolve("installed").toFile();
        Properties info=Import.install(machine,input,stage);
        if (!ezx) check("F".equals(info.getProperty("key.Center")),"Missing mySDL.cfg mapping");
        File payload=new File(stage,"payload.zip");
        File saves=work.resolve("saves").toFile();
        MotoPortable player=open(cache,payload,info,saves);
        try {
            check(cache.list().length==0,"Temporary program retained");
            check(!player.frame(new int[5]),"Unexpected buffer size");
            slot(player,false,false);
            LinuxPhoneKeys keys=keys(player,info,ezx);
            player.pause(false);
            expect(player,BLUE);
            if (ezx) {
                player.touch(212,240,true);
                expect(player,0xffffffff);
                player.touch(212,240,false);
                expect(player,BLUE);
            }
            keys.press(KEY_RIGHT);
            expect(player,RED);
            keys.press(ezx ? 'f' : KEY_FIRE);
            expect(player,BOTH);
            keys.release(ezx ? 'f' : KEY_FIRE);
            expect(player,RED);
            player.pause(true);
            slot(player,true,true);
            int[] image=new int[320*240];
            player.frame(image);
            Thread.sleep(85);
            check(!player.frame(image),"Paused screen advanced");
            player.pause(false);
            expect(player,BLUE);
        } finally { player.close(); }

        check(new File(saves,"moto.files").isFile(),"Missing guest files");
        File again=work.resolve("reimport").toFile();
        Properties fresh=Import.install(machine,input,again);
        check(info.getProperty("id").equals(fresh.getProperty("id")),"Changed source identity");
        player=open(cache,new File(again,"payload.zip"),fresh,saves);
        try {
            player.pause(false);
            expect(player,GREEN);
            if (!ezx) {
                LinuxPhoneKeys keys=keys(player,fresh,false);
                keys.press(KEY_FIRE);
                expect(player,0xffffff00);
                keys.release(KEY_FIRE);
                expect(player,GREEN);
            }
            player.pause(true);
            slot(player,false,true);
            expect(player,RED);
            player.pause(false);
            expect(player,BLUE);
        } finally { player.close(); }

        Path disk=saves.toPath().resolve("sd.qcow2");
        byte[] marker={11,22,33};
        Files.write(disk,marker);
        try {
            open(cache,payload,info,saves).close();
            throw new AssertionError("Silently ignored a virtual disk");
        } catch (IOException expected) {
            check(expected.getMessage().contains("virtual SD"),expected.toString());
        }
        check(Arrays.equals(marker,Files.readAllBytes(disk)),"Modified the old disk");
        System.out.println(machine+" import, input, pause, files, reimport, restore and old disk guard passed");
    }

    private static void rejected(File game, Properties meta, File cache) throws Exception {
        try {
            MotoProgram.create(game,meta,cache);
            throw new AssertionError("Accepted an invalid Motorola package");
        } catch (IOException expected) {
            check(cache.list().length==0,"Temporary file after refusal");
        }
    }

    // Optional real package. KEY_FIRE corresponds to Return in the EZX profile.
    // Read the board through the activity adapter and compare the whole saved
    // frame with an independently opened session before resuming execution.
    private static void colorLines(Path root, File input) throws Exception {
        Path work=Files.createDirectory(root.resolve("color-lines"));
        File cache=Files.createDirectory(work.resolve("cache")).toFile();
        File stage=work.resolve("installed").toFile();
        Properties meta=Import.install("motoezx",input,stage);
        File payload=new File(stage,"payload.zip");
        File saves=work.resolve("saves").toFile();
        MotoPortable player=open(cache,payload,meta,saves);
        int[] screen=new int[240*320];
        try {
            LinuxPhoneKeys keys=keys(player,meta,true);
            player.pause(false);
            boolean pressed=false, board=false;
            for (int i=0;i<400;i++) {
                if (player.exited()) throw new AssertionError("Guest stopped " + player.failure);
                if (player.frame(screen)) {
                    if (!pressed) {
                        keys.press(KEY_FIRE);
                        keys.release(KEY_FIRE);
                        pressed=true;
                    } else {
                        // Most cells along the diagonal should be grey.
                        int grey=0;
                        for (int p : new int[]{49, 67, 85, 103, 121, 139, 157, 175, 193}) {
                            int rgb=screen[(p+45)*240+p];
                            int r=(rgb>>16)&255, g=(rgb>>8)&255, b=rgb&255;
                            if (r>100 && r<220 && Math.abs(r-g)<8 && Math.abs(r-b)<8) ++grey;
                        }
                        if (grey>=6) { board=true; break; }
                    }
                }
                Thread.sleep(5);
            }
            check(board,"EZX board did not appear after Return");
            player.pause(true);
            player.frame(screen);
            slot(player,true,true);
        } finally { player.close(); }
        player=open(cache,payload,meta,saves);
        try {
            slot(player,false,true);
            int[] restored=new int[screen.length];
            check(player.frame(restored) && Arrays.equals(screen,restored),"Different EZX board on restore");
            check(!player.frame(restored),"Repeated frame while paused");
        } finally { player.close(); }
        System.out.println("Color Lines opened by KEY_FIRE and restored the same board after closing");
    }

    public static void main(String[] args) throws Exception {
        Path root=Path.of(args[0]);
        if (args.length==2) {
            colorLines(root,new File(args[1]));
            return;
        }
        exercise(root,"motoezx",root.resolve("motoezx.zip").toFile());
        exercise(root,"motomagx",root.resolve("motomagx.zip").toFile());
        File cache=Files.createDirectory(root.resolve("test-cache")).toFile();
        for (String name : new String[]{"test.mpkg","test.mgx","test.pep"}) {
            File stage=root.resolve("direct-"+name).toFile();
            boolean ezx=name.endsWith(".mpkg");
            Properties meta=Import.install(ezx ? "motoezx" : "motomagx",root.resolve(name).toFile(),stage);
            File payload=new File(stage,"payload.zip");
            File pack=MotoProgram.create(payload,meta,cache);
            Files.move(pack.toPath(),new File(stage,"game.mot").toPath());
            meta.setProperty("machine",ezx ? "motomagx" : "motoezx");
            rejected(payload,meta,cache);
            if (ezx) {
                meta.setProperty("machine","motoezx");
                try (ZipOutputStream zip=new ZipOutputStream(Files.newOutputStream(stage.toPath().resolve("carddata.zip")))) {
                    zip.putNextEntry(new ZipEntry("games/data/../outside"));
                    zip.write(1);
                }
                rejected(payload,meta,cache);
            }
        }
        System.out.println("Direct MPKG, MGX, PEP, wrong ABI and invalid card path checks passed");
    }
}
