// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;
import java.util.zip.CheckedOutputStream;

/** Transfer regular game files once, before the selected phone player opens its storage. */
final class Gp2xPhoneSaves {
    private static final String CHANGED = "The phone card changed. Keep both histories and open the virtual SD in the original build.";
    private static final String CONFLICT = "The virtual SD and standalone phone saves have no matching import record. Keep both and check your backup.";
    private static final String INCOMPLETE = "Incomplete phone save transfer. Restore the matching card, import record and standalone files.";
    private static final String INVALID = "These standalone files are damaged or belong to another phone game.";
    private static final String BUSY = "The virtual SD is busy. Close the original phone player first.";
    private static final String EMPTY = "No supported in-game files were found. Only the original build can load a QEMU checkpoint.";
    private static final int GSF1 = 0x31465347;

    // Nokia needs the checked root including home/ and the configured marker.
    // The GamePark launch-directory API deliberately excludes both.
    interface NokiaFiles {
        Map<String, byte[]> read(Gp2xLegacyExt4 volume) throws IOException;
    }

    static boolean prepareNokia(File saves, File card, Properties meta) throws IOException {
        return prepareNokia(saves, card, meta, Gp2xLegacyExt4::phoneFiles);
    }

    static boolean prepareNokia(File saves, File card, Properties meta, NokiaFiles reader) throws IOException {
        if (reader == null) throw new IOException("The Nokia home directory reader is unavailable.");
        return prepare(saves.toPath(), card.toPath(), meta, null, reader);
    }

    /** Supply the exact image returned by MotoProgram.create, before MotoCore.start. */
    static boolean prepareMotorola(File saves, File payload, Properties meta, File image) throws IOException {
        return prepare(saves.toPath(), payload.toPath(), meta, image.toPath(), null);
    }

    static boolean present(Path path, boolean directory) throws IOException {
        try {
            BasicFileAttributes a = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (directory ? !a.isDirectory() : !a.isRegularFile())
                throw new IOException("Linked or unexpected phone storage entry: " + path.getFileName());
            return true;
        } catch (NoSuchFileException absent) {
            return false;
        }
    }

    static FileChannel open(Path path) throws IOException {
        return FileChannel.open(path, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS);
    }

    static byte[] digest(FileChannel file, CRC32 crc, long maximum) throws IOException {
        MessageDigest hash;
        try { hash = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
        long length = file.size();
        if (length <= 0 || length > maximum) throw new IOException("Invalid virtual SD or phone package size.");
        ByteBuffer buffer = ByteBuffer.allocate(65536);
        for (long offset = 0; offset < length;) {
            buffer.clear();
            int n = file.read(buffer, offset);
            if (n <= 0 || n > length - offset) throw new IOException("Phone data changed while reading.");
            hash.update(buffer.array(), 0, n);
            if (crc != null) crc.update(buffer.array(), 0, n);
            offset += n;
        }
        if (file.size() != length) throw new IOException("Phone data changed while reading.");
        return hash.digest();
    }

    private static void checkContents(Path dir, String... names) throws IOException {
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(dir)) {
            for (Path item : entries) {
                if (!Arrays.asList(names).contains(item.getFileName().toString()))
                    throw new IOException("Unexpected files in the phone save directory. Keep the original folder and check your backup.");
            }
        }
    }

    private static synchronized boolean prepare(Path saves, Path source, Properties meta,
                                                Path image, NokiaFiles reader) throws IOException {
        boolean nokia = reader != null;
        Path sd = saves.resolve("sd.qcow2"), record = saves.resolve("phone.legacy");
        Path dir = nokia ? saves.resolve("nokia-arm-v1") : saves;
        Path target = dir.resolve(nokia ? "gph.files" : "moto.files");
        Path slot = dir.resolve(nokia ? "slot.gphstate" : "slot.motostate");
        if (!present(saves, true)) return false;
        if (present(saves.resolve("sd.new"), false)) throw new IOException(INCOMPLETE);
        boolean imported = present(record, false);
        boolean directory = present(dir, true);
        boolean progress = directory && present(target, false);
        boolean checkpoint = directory && present(slot, false);
        if (!present(sd, false)) {
            if (imported) throw new IOException(INCOMPLETE);
            return false;
        }
        if (!imported && (progress || checkpoint)) throw new IOException(CONFLICT);
        if (imported && !progress) throw new IOException(INCOMPLETE);
        if (nokia) {
            checkContents(saves, "sd.qcow2", "phone.legacy", "nokia-arm-v1");
            if (directory) checkContents(dir, "gph.files", "slot.gphstate");
        } else checkContents(saves, "sd.qcow2", "phone.legacy", "moto.files", "slot.motostate");

        try (FileChannel card = open(sd); FileLock lock = card.tryLock(0, Long.MAX_VALUE, true)) {
            if (lock == null) throw new IOException(BUSY);
            byte[] hash = digest(card, null, Gp2xLegacyCard.MAX_IMAGE);
            if (imported) {
                try (FileChannel receipt = open(record)) {
                    ByteBuffer bytes = ByteBuffer.allocate(hash.length);
                    if (receipt.size() != hash.length) throw new IOException(INCOMPLETE);
                    while (bytes.hasRemaining()) if (receipt.read(bytes) <= 0) throw new IOException(INCOMPLETE);
                    if (!Arrays.equals(hash, bytes.array())) throw new IOException(CHANGED);
                }
            }
            Gp2xPhoneProgram game = new Gp2xPhoneProgram(saves, source, meta, image);
            if (imported) {
                // The current files may contain newer progress. Never regenerate them.
                verifyOverlay(target, game);
                return true;
            }
            Gp2xLegacyExt4 volume = new Gp2xLegacyExt4(new Gp2xLegacyCard(card).readDisk());
            // With a bare launcher name, saves() strips only "upper/".
            Map<String, byte[]> files = nokia ? home(reader.read(volume)) : volume.saves("program");
            if (files.isEmpty()) throw new IOException(EMPTY);
            game.validateImport(files.keySet());
            // Closing a second descriptor for the same inode can drop process-wide
            // advisory locks. Keep both open until publication is complete.
            try (FileChannel current = open(sd)) {
                if (!Arrays.equals(hash, digest(current, null, Gp2xLegacyCard.MAX_IMAGE))) throw new IOException(CHANGED);
                if (!directory) Files.createDirectory(dir);
                if (!present(dir, true) || present(record, false) || present(target, false) ||
                        present(slot, false) || present(saves.resolve("sd.new"), false)) throw new IOException(CONFLICT);
                publish(target, record, game, files, hash);
            }
            return true;
        } catch (OverlappingFileLockException e) {
            throw new IOException(BUSY, e);
        } catch (UnsupportedOperationException e) {
            throw new IOException("This storage cannot safely read the phone card.", e);
        }
    }

    private static Map<String, byte[]> home(Map<String, byte[]> root) throws IOException {
        byte[] marker = root.get("configured");
        if (marker == null || marker.length != 0)
            throw new IOException("Missing or invalid Nokia configuration marker. Keep the original card.");
        Map<String, byte[]> files = new TreeMap<>();
        for (Map.Entry<String, byte[]> item : root.entrySet()) {
            String path = item.getKey();
            if (path.equals("configured")) continue;
            if (!path.startsWith("home/"))
                throw new IOException("The Nokia card has changes outside the user home. Use the original Linux build.");
            files.put("home/user/" + path.substring(5), item.getValue());
        }
        return files;
    }

    private static FileChannel create(Path path) throws IOException {
        return FileChannel.open(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
    }

    // Both writes are exclusive. A short or missing second file blocks a retry.
    private static void publish(Path target, Path record, Gp2xPhoneProgram game,
                                Map<String, byte[]> files, byte[] hash) throws IOException {
        try {
            writeOverlay(target, game, files);
            try (FileChannel receipt = create(record)) {
                ByteBuffer bytes = ByteBuffer.wrap(hash);
                while (bytes.hasRemaining()) if (receipt.write(bytes) <= 0) throw new IOException(INCOMPLETE);
                receipt.force(true);
            }
        } catch (IOException failure) {
            throw new IOException(INCOMPLETE, failure);
        }
    }

    private static void bytes(DataOutputStream out, byte[] bytes) throws IOException {
        out.writeInt(Integer.reverseBytes(bytes.length));
        out.write(bytes);
    }

    // Both players use portable/storage.cpp with different game identities.
    private static void writeOverlay(Path target, Gp2xPhoneProgram game, Map<String, byte[]> files) throws IOException {
        CRC32 crc = new CRC32();
        try (FileChannel file = create(target);
             DataOutputStream out = new DataOutputStream(new CheckedOutputStream(Channels.newOutputStream(file), crc))) {
            out.writeInt(Integer.reverseBytes(GSF1));
            out.writeInt(Integer.reverseBytes(game.model));
            out.writeInt(Integer.reverseBytes(game.identity));
            out.writeInt(Integer.reverseBytes(files.size()));
            for (Map.Entry<String, byte[]> item : files.entrySet()) {
                bytes(out, item.getKey().getBytes(StandardCharsets.UTF_8));
                bytes(out, item.getValue());
            }
            out.writeInt(Integer.reverseBytes((int)crc.getValue()));
            out.flush();
            file.force(true);
        }
    }

    private static void verifyOverlay(Path target, Gp2xPhoneProgram game) throws IOException {
        CRC32 crc = new CRC32();
        try (FileChannel file = open(target);
             DataInputStream in = new DataInputStream(new CheckedInputStream(
                     new BufferedInputStream(Channels.newInputStream(file)), crc))) {
            if (Integer.reverseBytes(in.readInt()) != GSF1 || Integer.reverseBytes(in.readInt()) != game.model ||
                    Integer.reverseBytes(in.readInt()) != game.identity) throw new IOException(INVALID);
            int count = Integer.reverseBytes(in.readInt()), remaining = 8 << 20;
            if (count < 1 || count > 64) throw new IOException(INVALID);
            byte[] buffer = new byte[32768];
            Set<String> names = new HashSet<>();
            for (int i = 0; i < count; i++) {
                int length = Integer.reverseBytes(in.readInt());
                if (length <= 0 || length > 1024) throw new IOException(INVALID);
                in.readFully(buffer, 0, length);
                String name = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(buffer, 0, length)).toString();
                if (!names.add(name)) throw new IOException(INVALID);
                game.validateSavedName(name);
                int size = Integer.reverseBytes(in.readInt());
                if (size < 0 || size > 2 << 20 || size > remaining) throw new IOException(INVALID);
                remaining -= size;
                while (size > 0) {
                    int chunk = Math.min(size, buffer.length);
                    in.readFully(buffer, 0, chunk);
                    size -= chunk;
                }
            }
            if ((int)crc.getValue() != Integer.reverseBytes(in.readInt()) || in.read() != -1)
                throw new IOException(INVALID);
        } catch (EOFException | CharacterCodingException damaged) {
            throw new IOException(INVALID, damaged);
        }
    }

    private Gp2xPhoneSaves() {}
}
