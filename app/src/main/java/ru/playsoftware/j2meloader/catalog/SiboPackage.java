// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipFile;

/** The M: drive layout used by Series 3 software distributed on desktop disks. */
public final class SiboPackage {
    private static final byte[] MAGIC = "OPLObjectFile**\0".getBytes(StandardCharsets.US_ASCII);
    public static boolean executable(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".opa") || lower.endsWith(".opo");
    }
    public static boolean epocInstaller(InputStream input) throws IOException {
        DataInputStream data = new DataInputStream(input);
        try {
            data.readInt();
            // EPOC release 3/5 installer UID pair, in little endian order.
            return data.readInt() == 0x6d000010 && data.readInt() == 0x19040010;
        } catch (EOFException shortHeader) { return false; }
    }
    static boolean header(InputStream input) throws IOException {
        byte[] bytes = new byte[MAGIC.length];
        try { new DataInputStream(input).readFully(bytes); }
        catch (EOFException end) { return false; }
        return Arrays.equals(bytes, MAGIC);
    }
    public static boolean archive(File source) throws IOException {
        try (ZipFile zip = new ZipFile(source)) {
            Enumeration<ZipArchiveEntry> entries = zip.getEntries();
            while (entries.hasMoreElements()) {
                ZipArchiveEntry e = entries.nextElement();
                if (e.isDirectory() || !executable(e.getName()) || !zip.canReadEntryData(e)) continue;
                try (InputStream in = zip.getInputStream(e)) { if (header(in)) return true; }
            }
            return false;
        }
    }
    private static String target(String name) throws IOException {
        String path = name.replace('\\','/').toUpperCase(Locale.ROOT);
        if (path.startsWith("M:/")) path = path.substring(3);
        String[] parts = path.split("/");
        for (String part : parts) if (part.equals("..") || part.contains(":") || part.isEmpty())
            throw new IOException("Invalid Psion package path");
        for (int i = 0; i < parts.length - 1; i++) {
            if (Arrays.asList("APP","OPO","OPD","SYSTEM","WRD","DAT").contains(parts[i]))
                return String.join("/", Arrays.copyOfRange(parts,i,parts.length));
        }
        String leaf = parts[parts.length-1];
        String dir = leaf.endsWith(".OPA") ? "APP" : leaf.endsWith(".OPO") ? "OPO" : "OPD";
        return dir + "/" + leaf;
    }
    public static String install(File source, String filename, Path drive) throws IOException {
        Files.createDirectories(drive);
        if (executable(filename)) {
            try (InputStream in = Files.newInputStream(source.toPath())) {
                if (!header(in)) throw new IOException("Expected a Series 3 OPL program");
            }
            String name = target(filename);
            Files.createDirectories(drive.resolve(name).getParent());
            Files.copy(source.toPath(), drive.resolve(name));
            return name;
        }
        String entry = null;
        long extracted = 0;
        try (ZipFile zip = new ZipFile(source)) {
            Enumeration<ZipArchiveEntry> entries = zip.getEntries();
            while (entries.hasMoreElements()) {
                ZipArchiveEntry e = entries.nextElement();
                if (e.isDirectory() || e.getName().startsWith("__MACOSX/")) continue;
                String name = target(e.getName());
                Path output = drive.resolve(name).normalize();
                if (!output.startsWith(drive) || e.isUnixSymlink()) throw new IOException("Invalid Psion package entry");
                Files.createDirectories(output.getParent());
                try (InputStream in = zip.getInputStream(e);
                     OutputStream out = Files.newOutputStream(output, java.nio.file.StandardOpenOption.CREATE_NEW)) {
                    byte[] buffer = new byte[8192];
                    int n;
                    while ((n = in.read(buffer)) != -1) {
                        extracted += n;
                        if (extracted > 128L * 1024 * 1024) throw new IOException("Psion package exceeds 128 MiB");
                        out.write(buffer, 0, n);
                    }
                }
                if (executable(name) && (entry == null || entry.endsWith(".OPO") && name.endsWith(".OPA"))) {
                    try (InputStream in = Files.newInputStream(output)) { if (header(in)) entry = name; }
                }
            }
        }
        if (entry == null) throw new IOException("No Series 3 OPA or OPO program in this archive");
        return entry;
    }
    private SiboPackage() {}
}
