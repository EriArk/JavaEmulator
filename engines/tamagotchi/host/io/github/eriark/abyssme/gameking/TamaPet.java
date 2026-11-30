/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gameking;

import android.content.Context;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.AtomicFile;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.channels.*;
import java.nio.file.Files;
import java.util.zip.CRC32;

/** The foreground activity and care job take turns advancing the same atomic checkpoint. */
final class TamaPet implements Closeable {
    private static final int VERSION = 0x54414D31;
    final File dir;
    private final FileChannel channel;
    private final int boot;
    private final byte[] program;
    private long cursor;
    private int fraction;
    boolean notified;
    int icons;
    static File dir(Context c, String id) throws IOException {
        if (id == null || !id.matches("[a-f0-9]{64}")) throw new IOException("Invalid pet ID");
        return new File(StoragePaths.library(c), "tamagotchi/data/" + id);
    }
    static TamaPet acquire(Context c, String id) throws IOException {
        File dir = dir(c, id);
        Files.createDirectories(dir.toPath());
        FileChannel channel = new RandomAccessFile(new File(dir,"pet.lock"),"rw").getChannel();
        try {
            if (channel.tryLock() == null) { channel.close(); return null; }
            return new TamaPet(c, id, dir, channel);
        } catch (IOException | RuntimeException | Error e) {
            channel.close();
            throw e;
        }
    }
    private TamaPet(Context c, String id, File dir, FileChannel channel) throws IOException {
        this.dir=dir; this.channel=channel;
        boot=Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        File rom=new File(StoragePaths.library(c),"tamagotchi/packages/" + id + "/program.bin");
        if (rom.length()!=12288) throw new IOException("Import this pet's program first.");
        byte[] saved=null;
        cursor=SystemClock.elapsedRealtime();
        AtomicFile slot=new AtomicFile(new File(dir,"pet.state"));
        try (DataInputStream in=new DataInputStream(slot.openRead())) {
            if (in.readInt()!=VERSION) throw new IOException("Unsupported pet checkpoint");
            long wall=in.readLong(), elapsed=in.readLong();
            int lastBoot=in.readInt();
            fraction=in.readInt(); notified=in.readBoolean();
            int size=in.readInt();
            if (size<1 || size>16384 || fraction<0 || fraction>=100000) throw new IOException("Invalid pet checkpoint");
            saved=new byte[size]; in.readFully(saved);
            CRC32 crc=new CRC32(); crc.update(saved);
            if (crc.getValue()!=in.readLong()) throw new IOException("Damaged pet checkpoint");
            long away=boot>=0 && boot==lastBoot ? cursor-elapsed : System.currentTimeMillis()-wall;
            cursor-=Math.max(0,away);
        } catch (FileNotFoundException firstLaunch) {
            if (slot.getBaseFile().exists()) throw firstLaunch;
        }
        program=Files.readAllBytes(rom.toPath());
        if (!TamaCore.open(program,saved)) throw new IOException("Cannot restore this pet.");
        icons=TamaCore.run(0,0,null);
    }
    void newEgg() throws IOException {
        if (!TamaCore.open(program,null)) throw new IOException("Could not start a new egg.");
        cursor=SystemClock.elapsedRealtime(); fraction=0; notified=false; icons=0;
        persist();
    }
    long behind() { return Math.max(0,SystemClock.elapsedRealtime()-cursor); }
    void advance(long ms, int percent, int buttons, short[] audio) throws IOException {
        long ticks=ms*32768*percent+fraction;
        fraction=(int)(ticks%100000);
        icons=TamaCore.run((int)(ticks/100000),buttons,audio);
        if (icons<0) throw new IOException("The pet CPU stopped.");
        if ((icons & 128)==0) notified=false;
        cursor+=ms;
    }
    void persist() throws IOException {
        AtomicFile slot=new AtomicFile(new File(dir,"pet.state"));
        FileOutputStream file=slot.startWrite();
        try {
            DataOutputStream out=new DataOutputStream(file);
            byte[] chip=TamaCore.save();
            CRC32 crc=new CRC32(); crc.update(chip);
            out.writeInt(VERSION); out.writeLong(System.currentTimeMillis()-behind()); out.writeLong(cursor);
            out.writeInt(boot); out.writeInt(fraction); out.writeBoolean(notified);
            out.writeInt(chip.length); out.write(chip); out.writeLong(crc.getValue()); out.flush();
            slot.finishWrite(file);
        } catch (IOException | RuntimeException e) { slot.failWrite(file); throw e; }
    }
    @Override public void close() throws IOException { channel.close(); }
}
