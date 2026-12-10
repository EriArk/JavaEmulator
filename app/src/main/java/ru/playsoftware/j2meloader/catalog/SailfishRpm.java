// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;
import org.apache.commons.compress.archivers.cpio.*;
import org.apache.commons.compress.compressors.*;

/** Reads RPM v3/v4 headers and the compressed newc payload without installing an RPM on Android. */
public final class SailfishRpm {
    public static final int SHELF = 65;
    private static final int MAX_HEADER = 16 << 20;
    private static final int LIMIT = 256 << 20;
    private final File file;
    private final int offset;
    public final String arch;
    public final Properties desktop = new Properties();
    private static final Pattern QT_QUICK = Pattern.compile("(?m)^\\s*import[ \\t]+QtQuick(?:[.\\s]|$)");
    private final Set<String> armPrograms = new HashSet<>();
    private final Map<String,String> qml = new HashMap<>();
    private final Set<String> paths = new HashSet<>();
    private final Map<String,byte[]> icons = new LinkedHashMap<>();

    public SailfishRpm(File file) throws IOException {
        this.file = file;
        try (RandomAccessFile in = new RandomAccessFile(file,"r")) {
            if (in.readInt() != 0xedabeedb) throw new IOException("Select a Sailfish RPM package");
            in.seek(96);
            header(in, false);
            in.seek((in.getFilePointer()+7) & ~7L);
            arch = header(in,true);
            offset = (int)in.getFilePointer();
        }
    }

    private static String header(RandomAccessFile in, boolean main) throws IOException {
        if (in.readInt() != 0x8eade801) throw new IOException("Invalid RPM header");
        in.readInt();
        int count = in.readInt(), size = in.readInt();
        if (count < 0 || count > 65536 || size < 0 || size > MAX_HEADER)
            throw new IOException("Invalid RPM header length");
        long endOfHeader = in.getFilePointer() + 16L * count + size;
        if (endOfHeader > in.length()) throw new EOFException("Truncated RPM header");
        if (!main) {
            in.seek(endOfHeader);
            return "";
        }
        byte[] index = new byte[count*16], store = new byte[size];
        in.readFully(index);
        in.readFully(store);
        ByteBuffer tags = ByteBuffer.wrap(index);
        while (tags.hasRemaining()) {
            int tag = tags.getInt(), type = tags.getInt(), start = tags.getInt(), items = tags.getInt();
            if (tag != 1022 || type != 6 || items != 1 || start < 0 || start >= size) continue;
            int end = start;
            while (end < size && store[end] != 0) end++;
            return new String(store,start,end-start,StandardCharsets.US_ASCII);
        }
        throw new IOException("Missing RPM architecture");
    }

    public InputStream payload() throws IOException {
        FileInputStream stream = new FileInputStream(file);
        try {
            stream.getChannel().position(offset);
            BufferedInputStream input = new BufferedInputStream(stream);
            input.mark(6);
            byte[] magic = new byte[6];
            new DataInputStream(input).readFully(magic);
            input.reset();
            if (new String(magic,StandardCharsets.US_ASCII).startsWith("07070")) return input;
            return new CompressorStreamFactory(false,65536).createCompressorInputStream(input);
        } catch (CompressorException | IOException | LinkageError e) {
            stream.close();
            throw new IOException("Unsupported RPM payload compression", e);
        }
    }

    public void inspect() throws IOException { scan(null,null); }

    private void scan(ZipOutputStream web, String prefix) throws IOException {
        long total = 0;
        int count = 0;
        long metadataBytes = 0;
        try (CpioArchiveInputStream in = new CpioArchiveInputStream(payload())) {
            CpioArchiveEntry entry;
            while ((entry = in.getNextCPIOEntry()) != null) {
                String name = entry.getName().replaceFirst("^(?:\\./)+","");
                long size = entry.getSize();
                if (++count > 32768 || size < 0 || size > LIMIT-total)
                    throw new IOException("RPM payload exceeds import limits");
                total += size;
                if (!entry.isRegularFile() || name.startsWith("/") || name.contains("\\") ||
                        Arrays.asList(name.split("/")).contains("..")) continue;
                if (web != null) {
                    if (!name.startsWith(prefix)) continue;
                    web.putNextEntry(new ZipEntry(name));
                    byte[] buffer = new byte[32768];
                    for (int n; (n=in.read(buffer))!=-1;) web.write(buffer,0,n);
                    web.closeEntry();
                    continue;
                }
                if (!paths.add(name)) throw new IOException("Duplicate RPM resource");
                if ((name.startsWith("usr/bin/") || name.startsWith("usr/games/")) && size >= 52) {
                    byte[] h = bytes(in, 52);
                    if (h[0] == 127 && h[1] == 'E' && h[2] == 'L' && h[3] == 'F' &&
                            h[4] == 1 && h[5] == 1 && (h[16] == 2 || h[16] == 3) &&
                            h[17] == 0 && h[18] == 40 && h[19] == 0) armPrograms.add("/" + name);
                }
                if (size > 512*1024) continue;
                if (name.startsWith("usr/share/applications/") && name.endsWith(".desktop") && desktop.isEmpty()) {
                    String text = new String(bytes(in,size),StandardCharsets.UTF_8);
                    boolean active = false;
                    Properties item = new Properties();
                    for (String line : text.split("\\r?\\n")) {
                        if (line.startsWith("[")) active = line.equals("[Desktop Entry]");
                        int eq = line.indexOf('=');
                        if (active && !line.startsWith("#") && eq > 0) item.setProperty(line.substring(0,eq),line.substring(eq+1).trim());
                    }
                    if (item.containsKey("Exec") && !"true".equals(item.getProperty("NoDisplay"))) desktop.putAll(item);
                } else if (name.startsWith("usr/share/") && name.endsWith(".qml") && metadataBytes + size <= 8L << 20) {
                    metadataBytes += size;
                    qml.put(name,new String(bytes(in,size),StandardCharsets.UTF_8));
                } else if (name.startsWith("usr/share/icons/") && name.endsWith(".png") && icons.size()<32) {
                    icons.put(name,bytes(in,size));
                }
            }
        }
    }
    private static byte[] bytes(InputStream in, long size) throws IOException {
        byte[] data=new byte[(int)size];
        new DataInputStream(in).readFully(data);
        return data;
    }

    public void install(File dir, Properties info) throws IOException {
        install(dir, info, false);
    }

    public void install(File dir, Properties info, boolean nativeQt) throws IOException {
        inspect();
        String exec = desktop.getProperty("Exec","");
        String title = desktop.getProperty("Name","");
        if (title.isEmpty() || exec.isEmpty()) throw new IOException("RPM contains no desktop application");
        info.setProperty("title",title);
        info.setProperty("arch",arch);
        String icon = "/" + new File(desktop.getProperty("Icon","")).getName().replaceFirst("\\.png$","") + ".png";
        for (Map.Entry<String,byte[]> image : icons.entrySet()) if (image.getKey().endsWith(icon)) {
            java.nio.file.Files.write(new File(dir,"icon.png").toPath(),image.getValue());
            break;
        }
        Matcher terminal = Pattern.compile("^(?:/usr/bin/)?fingerterm\\s+-e\\s+(.+)$").matcher(exec);
        if (terminal.matches() || "true".equalsIgnoreCase(desktop.getProperty("Terminal"))) {
            if (!"armv7hl".equals(arch) && !"noarch".equals(arch))
                throw new IOException("The terminal runtime requires an ARMv7 hard-float package");
            String command = terminal.matches() ? terminal.group(1) : exec;
            // Use the same Desktop Entry quoting and field-code handling as the Debian importer.
            info.setProperty("entry",LinuxPhoneDeb.arguments(command,desktop));
            info.setProperty("runtime","terminal");
            return;
        }
        String base = new File(exec.split("\\s+")[0]).getName();
        String prefix = "usr/share/"+base+"/";
        String main = qml.get(prefix+"qml/"+base+".qml");
        if (main != null) {
            Matcher page = Pattern.compile("initialPage\\s*:\\s*(?:Component\\s*\\{\\s*)?(\\w+)\\s*\\{").matcher(main);
            if (page.find()) {
                String source = qml.get(prefix+"qml/pages/"+page.group(1)+".qml");
                if (source != null && source.contains("SilicaWebView")) {
                    Matcher url = Pattern.compile("(?m)^\\s*url\\s*:\\s*[\"']file:///([^\"']+)[\"']").matcher(source);
                    if (url.find() && url.group(1).startsWith(prefix) && paths.contains(url.group(1))) {
                        try (ZipOutputStream out = new ZipOutputStream(new FileOutputStream(new File(dir,"web.zip")))) { scan(out,prefix); }
                        info.setProperty("entry",url.group(1));
                        info.setProperty("runtime","web");
                        return;
                    }
                }
            }
        }
        boolean quick = false, portraitRotated = false;
        for (Map.Entry<String, String> component : qml.entrySet()) {
            if (!component.getKey().startsWith(prefix)) continue;
            String source = component.getValue();
            quick |= QT_QUICK.matcher(source).find();
            portraitRotated |= source.matches("(?s).*contentOrientation\\s*:\\s*Qt\\.LandscapeOrientation\\b.*")
                    && source.matches("(?s).*rotation\\s*:\\s*90\\b.*");
        }
        if (quick) {
            String args = LinuxPhoneDeb.arguments(exec, desktop);
            String command = args.split("\n", 2)[0];
            String program = command.contains("/") ? command : "/usr/bin/" + command;
            if (!nativeQt || !"armv7hl".equals(arch) || !armPrograms.contains(program))
                throw new IOException("This game requires the native Sailfish Qt Quick runtime: " + title);
            info.setProperty("entry", program + args.substring(command.length()));
            info.setProperty("runtime", "qt");
            info.setProperty("qtDisplay", portraitRotated ? "portrait-rotated" : "landscape");
            return;
        }
        throw new IOException("This Sailfish launcher needs native graphics or services not available in this build: " + exec);
    }
    public void unpackPayload(File target) throws IOException {
        try (InputStream in = payload(); OutputStream out = new BufferedOutputStream(new FileOutputStream(target))) {
            byte[] buffer = new byte[65536];
            long total = 0;
            for (int n; (n=in.read(buffer))!=-1;) {
                total += n;
                if (total > LIMIT + (16 << 20)) throw new IOException("RPM payload exceeds guest storage");
                out.write(buffer,0,n);
            }
        }
    }
}
