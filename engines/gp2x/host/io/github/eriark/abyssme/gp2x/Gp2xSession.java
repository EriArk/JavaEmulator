// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import android.content.Context;
import android.media.*;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.SystemClock;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

final class Gp2xSession {
    private final File run;
    private final ExecutorService commands = Executors.newSingleThreadExecutor();
    private final int[] latest;
    private final int width, height;
    private final boolean phone;
    private final boolean terminal;
    private long produced, shown;
    private Process process;
    private LocalSocket video, audio, monitor;
    private BufferedReader replies;
    private volatile boolean closed;
    volatile String failure;

    private static boolean cleanedPreviousProcess;

    private static synchronized File createRun(File cache) throws IOException {
        if (!cleanedPreviousProcess) {
            // This process owns both machines. Android force-stop skips onDestroy.
            File[] old = cache.listFiles(f -> f.getName().matches("gp2x[0-9]+") &&
                    !Files.isSymbolicLink(f.toPath()) && new File(f, "ramdisk").isFile());
            if (old != null) for (File directory : old) removeRun(directory);
            cleanedPreviousProcess = true;
        }
        return Files.createTempDirectory(cache.toPath(), "gp2x").toFile();
    }
    private static void removeRun(File directory) {
        File[] entries = directory.listFiles();
        if (entries != null) for (File entry : entries) entry.delete();
        directory.delete();
    }

    Gp2xSession(Context c, File game, Properties meta, File data) throws IOException {
        String machine = meta.getProperty("machine");
        phone = LinuxPhoneLibrary.handset(machine);
        boolean qt = "sailfish".equals(machine) && "qt".equals(meta.getProperty("runtime"));
        terminal = "sailfish".equals(machine) && !qt;
        width = phone ? LinuxPhoneLibrary.panelWidth(machine) : 320;
        boolean ezx = "motoezx".equals(machine);
        boolean virt = phone && !ezx;
        height = "motomagx".equals(machine) ? 240 : ezx ? 320 : phone ? 480 : 240;
        latest = new int[width * height];
        run = createRun(c.getCacheDir());
        try {
            Properties libs = GuestBoot.libraries(c,run);
            File dir = new File(c.getApplicationInfo().nativeLibraryDir);
            boolean fb = "wiz".equals(machine) || "caanoo".equals(machine);
            GuestBoot.asset(c,ezx ? "motoezx-kernel" : virt ? "phone-kernel" : "kernel",new File(run,"kernel"));
            if (!virt) GuestBoot.asset(c,"board.dtb",new File(run,"board.dtb"));
            GuestBoot.initrd(c,game,meta,new File(run,"ramdisk"));
            Files.createDirectories(data.toPath());
            File card = new File(data,"sd.qcow2");
            if (!card.exists()) {
                File tmp = new File(data,"sd.new");
                Files.deleteIfExists(tmp.toPath());
                GuestBoot.asset(c,"card.qcow2",tmp);
                Files.move(tmp.toPath(),card.toPath(),StandardCopyOption.ATOMIC_MOVE);
            }
            // Paths on the Android library volume may contain commas. Use a private link for QEMU options.
            Files.createSymbolicLink(new File(run,"sd").toPath(),card.toPath());
            List<String> args = new ArrayList<>(Arrays.asList(
                    new File(dir,"libgp2x_launch.so").toString(), new File(dir,libs.getProperty("ld-musl-aarch64.so.1")).toString(),
                    "--library-path",run.toString(),new File(dir,libs.getProperty("qemu-system-arm")).toString(),
                    "-M",virt ? "virt,highmem=off" : "versatilepb","-cpu",ezx ? "pxa270" : virt ? "cortex-a15" : "arm926","-m",qt ? "512M" : "256M","-display","none","-audio","none",
                    "-nic","none","-no-reboot","-monitor","none","-serial","file:guest.log","-kernel","kernel",
                    "-initrd","ramdisk","-append","console=ttyAMA0 rdinit=/init panic=-1" + (fb ? " video=vfb:320x240-16" : ""),
                    "-drive","if=none,id=card,file=sd,format=qcow2","-device","virtio-blk-pci,drive=card",
                    "-device","virtio-serial-pci"));
            if (!virt) Collections.addAll(args,"-dtb","board.dtb");
            for (String port : new String[]{"display","audio"}) {
                Collections.addAll(args,"-chardev","socket,id="+port+",path="+port+",server=on,wait=off",
                        "-device","virtserialport,chardev="+port+",name="+port);
            }
            Collections.addAll(args,"-qmp","unix:monitor,server=on,wait=off");
            ProcessBuilder pb = new ProcessBuilder(args).directory(run).redirectErrorStream(true)
                    .redirectOutput(new File(run,"host.log"));
            pb.environment().remove("LD_PRELOAD");
            process = pb.start();
            video = connect("display"); audio = connect("audio"); monitor = connect("monitor");
            monitor.setSoTimeout(12000);
            replies = new BufferedReader(new InputStreamReader(monitor.getInputStream(),StandardCharsets.UTF_8));
            if (replies.readLine()==null) throw new IOException("GP2X monitor closed");
            command("qmp_capabilities",null);
            new Thread(this::readVideo,"GP2X display").start();
            new Thread(this::readAudio,"GP2X audio").start();
        } catch (IOException | RuntimeException e) {
            String detail = diagnostic();
            close();
            throw new IOException(detail.isEmpty() ? e.getMessage() : detail, e);
        }
    }
    private LocalSocket connect(String name) throws IOException {
        long deadline = SystemClock.elapsedRealtime()+6000;
        while (process.isAlive() && SystemClock.elapsedRealtime()<deadline) {
            LocalSocket channel = new LocalSocket();
            try {
                channel.connect(new LocalSocketAddress(new File(run,name).getPath(), LocalSocketAddress.Namespace.FILESYSTEM));
                return channel;
            } catch (IOException e) { channel.close(); SystemClock.sleep(25); }
        }
        throw new IOException("Could not open the GP2X " + name + " connection");
    }
    private String diagnostic() {
        for (String name : new String[]{"host.log","guest.log"}) try (RandomAccessFile log=new RandomAccessFile(new File(run,name),"r")) {
            long len = log.length();
            if (len==0) continue;
            byte[] tail=new byte[(int)Math.min(len,1400)];
            log.seek(len-tail.length); log.readFully(tail);
            String message=new String(tail,StandardCharsets.UTF_8).trim();
            android.util.Log.w("AbyssGP2X",message);
            if (!message.isEmpty()) return message;
        } catch (IOException ignored) {}
        return "";
    }
    private String guestExit() {
        try (RandomAccessFile log = new RandomAccessFile(new File(run,"guest.log"),"r")) {
            log.seek(Math.max(0, log.length() - 1024));
            String line;
            while ((line = log.readLine()) != null)
                if (line.startsWith("GP2X game exited with status ") || line.startsWith("Handset launch failed")) return line;
        } catch (IOException ignored) {}
        return null;
    }
    void awaitExit() {
        try { process.waitFor(); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }
    boolean exited() {
        if (closed || process.isAlive()) return false;
        if (failure == null) {
            String detail = guestExit();
            if (detail != null) failure = detail;
        }
        if (failure==null && (produced==0 || process.exitValue()!=0)) {
            String detail=diagnostic();
            failure=detail.isEmpty() ? "GP2X guest stopped (exit "+process.exitValue()+")" : detail;
        }
        return failure==null;
    }
    private void readVideo() {
        byte[] raw = new byte[latest.length*2];
        int[] pixels = new int[latest.length];
        try {
            DataInputStream in = new DataInputStream(video.getInputStream());
            SailfishConsole console = terminal ? new SailfishConsole() : null;
            while (!closed) {
                if (console != null) console.read(in,pixels);
                else readRgb565(in,raw,pixels);
                synchronized (latest) { System.arraycopy(pixels,0,latest,0,pixels.length); produced++; }
            }
        } catch (IOException e) { if (!closed) android.util.Log.d("AbyssGP2X","Display disconnected",e); }
    }
    private static void readRgb565(DataInputStream in, byte[] raw, int[] pixels) throws IOException {
        in.readFully(raw);
        for (int i=0;i<pixels.length;i++) {
            int value=(raw[i*2]&255) | ((raw[i*2+1]&255)<<8);
            int r=value>>11, g=(value>>5)&63, b=value&31;
            pixels[i]=0xff000000 | ((r<<3 | r>>2)<<16) | ((g<<2 | g>>4)<<8) | (b<<3 | b>>2);
        }
    }
    boolean frame(int[] pixels) {
        synchronized (latest) {
            if (shown==produced) return false;
            System.arraycopy(latest,0,pixels,0,latest.length);
            shown=produced; return true;
        }
    }
    private static int axis(float value) {
        return Math.round((Math.max(-1f, Math.min(1f, value)) + 1f) * 16383.5f);
    }
    void axes(float x, float y) { buttons(0x40000000 | axis(x) | (axis(y) << 15)); }
    void touch(int x, int y, boolean down) {
        if (phone) {
            buttons(0x80000000 | (down ? 1 << 24 : 0) |
                    (Math.max(0,Math.min(height-1,y)) << 10) | Math.max(0,Math.min(width-1,x)));
            return;
        }
        int point = 0x80000000 | (down ? 1 << 24 : 0) | (Math.max(0, Math.min(239, y)) << 9)
                | Math.max(0, Math.min(319, x));
        buttons(point);
    }
    synchronized void buttons(int mask) {
        if (closed) return;
        try { video.getOutputStream().write(new byte[]{(byte)mask,(byte)(mask>>8),(byte)(mask>>16),(byte)(mask>>24)}); }
        catch (IOException e) { if (!closed) android.util.Log.d("AbyssGP2X","Input disconnected",e); }
    }
    private void readAudio() {
        AudioTrack track = null;
        try {
            DataInputStream in = new DataInputStream(audio.getInputStream());
            byte[] pcm = new byte[4096]; int previousRate=0, previousMask=0, previousEncoding=0;
            while (!closed) {
                int n=Integer.reverseBytes(in.readInt()), rate=Integer.reverseBytes(in.readInt());
                int channels=Integer.reverseBytes(in.readInt()), fmt=Integer.reverseBytes(in.readInt());
                if (n<=0 || n>pcm.length || rate<4000 || rate>96000 || channels<1 || channels>2 || fmt!=8 && fmt!=16)
                    throw new IOException("Invalid GP2X audio block");
                in.readFully(pcm,0,n);
                int mask = channels==2 ? AudioFormat.CHANNEL_OUT_STEREO : AudioFormat.CHANNEL_OUT_MONO;
                int encoding = fmt==8 ? AudioFormat.ENCODING_PCM_8BIT : AudioFormat.ENCODING_PCM_16BIT;
                if (rate!=previousRate || mask!=previousMask || encoding!=previousEncoding) {
                    if (track!=null) track.release();
                    track=new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
                            .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate).setChannelMask(mask).setEncoding(encoding).build())
                            .setBufferSizeInBytes(Math.max(8192,AudioTrack.getMinBufferSize(rate,mask,encoding))).build();
                    track.play(); previousRate=rate; previousMask=mask; previousEncoding=encoding;
                }
                for (int off=0; off<n && !closed;) {
                    int count=track.write(pcm,off,n-off,AudioTrack.WRITE_BLOCKING);
                    if (count<=0) throw new IOException("Android audio output stopped");
                    off+=count;
                }
            }
        } catch (IOException | RuntimeException e) { if (!closed) android.util.Log.w("AbyssGP2X","Audio disconnected",e); }
        finally { if (track!=null) track.release(); }
    }
    private String command(String action,String line) throws IOException {
        try {
            JSONObject request=new JSONObject().put("execute",action);
            if (line!=null) request.put("arguments",new JSONObject().put("command-line",line));
            monitor.getOutputStream().write((request+"\n").getBytes(StandardCharsets.UTF_8));
            for (String s; (s=replies.readLine())!=null;) {
                JSONObject reply=new JSONObject(s);
                if (reply.has("error")) throw new IOException(reply.getJSONObject("error").optString("desc"));
                if (reply.has("return")) return reply.optString("return");
            }
            throw new EOFException();
        } catch (JSONException e) { throw new IOException("Invalid emulator response",e); }
    }
    void pause(boolean paused) {
        if (!closed) commands.execute(()->{
            try { command(paused ? "stop" : "cont",null); }
            catch (IOException e) { if (!closed) android.util.Log.w("AbyssGP2X","Pause failed",e); }
        });
    }
    void checkpoint(boolean save, java.util.function.Consumer<String> result) {
        if (closed) return;
        commands.execute(()->{
            try {
                String message=command("human-monitor-command",(save?"savevm ":"loadvm ")+"user").trim();
                if (phone && !save && message.isEmpty()) buttons(0x10000000);
                result.accept(message.isEmpty()? null:message);
            } catch (IOException e) { result.accept(e.toString()); }
        });
    }
    void close() {
        closed=true;
        commands.shutdownNow();
        for (LocalSocket channel : new LocalSocket[]{video,audio,monitor})
            if (channel!=null) try { channel.close(); } catch (IOException ignored) {}
        if (process!=null) {
            process.destroy();
            try { if (!process.waitFor(900,TimeUnit.MILLISECONDS)) process.destroyForcibly(); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); process.destroyForcibly(); }
        }
        removeRun(run);
    }
}
