// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Map;
import java.util.Properties;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;
import java.util.zip.CheckedOutputStream;

/** Import once, before the native player opens the save directory. */
final class Gp2xLegacySaves {
    private static final String CHANGED = "The GamePark virtual SD changed after import. Keep both saves and use the original build for the card.";
    private static final String CONFLICT = "The virtual SD and standalone saves have no matching import record. Keep both and check your backup.";
    private static final String INCOMPLETE = "Incomplete GamePark virtual SD transfer. Restore a matching backup before continuing.";

    private static boolean present(Path path) throws IOException {
        try {
            if (!Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS).isRegularFile())
                throw new IOException("Expected regular GamePark save files and virtual SD card. Links are unsupported.");
            return true;
        } catch (NoSuchFileException absent) {
            return false;
        }
    }

    private static FileChannel open(Path path) throws IOException {
        return FileChannel.open(path, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS);
    }

    private static byte[] digest(FileChannel file) throws IOException {
        MessageDigest sha;
        try { sha = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
        long length = file.size();
        if (length <= 0 || length > Gp2xLegacyCard.MAX_IMAGE)
            throw new IOException("Invalid GamePark virtual SD or package size.");
        ByteBuffer buffer = ByteBuffer.allocate(65536);
        long offset = 0;
        while (offset < length) {
            buffer.clear();
            int n = file.read(buffer, offset);
            if (n <= 0 || n > length - offset) throw new IOException(CHANGED);
            sha.update(buffer.array(), 0, n);
            offset += n;
        }
        if (file.size() != length) throw new IOException(CHANGED);
        return sha.digest();
    }

    private static void verifyPackage(Path saves, Path source, Properties meta) throws IOException {
        String id = saves.getFileName().toString();
        String expected = meta.getProperty("archiveSha256", id);
        if (!present(source)) throw new IOException("The original GamePark package is missing.");
        if (!expected.matches("[a-f0-9]{64}"))
            throw new IOException("Cannot verify the installed game package for this virtual SD card.");
        StringBuilder hash = new StringBuilder();
        try (FileChannel input = open(source)) {
            for (byte b : digest(input))
                hash.append(Character.forDigit((b >>> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
        }
        if (!expected.contentEquals(hash) || (id.matches("[a-f0-9]{64}") && !id.contentEquals(hash)))
            throw new IOException("This game package does not match the virtual SD save directory.");
    }

    // Recovery receives the decoded in-memory disk, never a writable handle to the card.
    interface Recovery { void recover(byte[] disk) throws IOException; }

    static final class EmptyCard extends IOException {
        private static final long serialVersionUID = 1L;
        final byte[] digest;
        EmptyCard(byte[] hash) {
            super("No in-game saves were found on the virtual SD. Only the original build can load a QEMU checkpoint.");
            digest = hash.clone();
        }
    }

    static boolean prepare(Path saves, File source, Properties meta, File image) throws IOException {
        return prepareGame(saves, source, meta, image, null);
    }

    static boolean prepareGame(Path saves, File source, Properties meta, File image, byte[] confirmedEmpty)
            throws IOException {
        return prepare(saves, source, meta, image, Gp2xLegacyJournal::recover, confirmedEmpty);
    }

    static boolean prepare(Path saves, File source, Properties meta, File image, Recovery recovery)
            throws IOException {
        return prepare(saves, source, meta, image, recovery, null);
    }

    private static synchronized boolean prepare(Path saves, File source, Properties meta, File image,
                                                Recovery recovery, byte[] confirmedEmpty) throws IOException {
        Path sd = saves.resolve("sd.qcow2"), record = saves.resolve("gph.legacy");
        Path target = saves.resolve("gph.files"), slot = saves.resolve("slot.gphstate");
        if (Files.isSymbolicLink(saves) || present(saves.resolve("sd.new"))) throw new IOException(INCOMPLETE);
        boolean imported = present(record);
        if (confirmedEmpty != null && (imported || !present(sd))) throw new IOException(CHANGED);
        if (!present(sd)) {
            if (imported) throw new IOException(INCOMPLETE);
            return false;
        }
        boolean existing = present(target), checkpoint = present(slot);
        if (!imported && (existing || checkpoint)) throw new IOException(CONFLICT);
        if (imported && !existing) throw new IOException(INCOMPLETE);
        // The native frontend receives this path through JNI GetStringUTFChars.
        if (saves.toString().chars().anyMatch(c -> Character.isSurrogate((char)c)))
            throw new IOException("The GamePark player cannot open the virtual SD save path with this folder name.");
        try (FileChannel card = open(sd); FileLock lock = card.tryLock(0, Long.MAX_VALUE, true)) {
            if (lock == null) throw new IOException("The virtual SD is busy. Close the original GamePark player.");
            byte[] hash = digest(card);
            if (confirmedEmpty != null && !Arrays.equals(confirmedEmpty, hash)) throw new IOException(CHANGED);
            if (imported) {
                try (FileChannel receipt = open(record)) {
                    ByteBuffer buffer = ByteBuffer.allocate(hash.length);
                    if (receipt.size() != hash.length) throw new IOException(INCOMPLETE);
                    while (buffer.hasRemaining()) if (receipt.read(buffer) <= 0) throw new IOException(INCOMPLETE);
                    if (!Arrays.equals(buffer.array(), hash)) throw new IOException(CHANGED);
                }
                // storage.cpp checks the current portable CRC, model and game identity.
                return true;
            }
            verifyPackage(saves, source.toPath(), meta);
            byte[] disk = new Gp2xLegacyCard(card).readDisk();
            Gp2xLegacyExt4 volume;
            try {
                volume = new Gp2xLegacyExt4(disk);
            } catch (Gp2xLegacyExt4.NeedsRecovery pending) {
                if (recovery == null) throw pending;
                recovery.recover(disk);
                volume = new Gp2xLegacyExt4(disk);
            }
            String entry = meta.getProperty("entry");
            Map<String, byte[]> files = volume.gameFiles(entry);
            if (files.isEmpty() && confirmedEmpty == null) throw new EmptyCard(hash);
            long identity = identify(image, entry.substring(entry.lastIndexOf('/') + 1), files);
            try (FileChannel current = open(sd)) {
                if (!Arrays.equals(hash, digest(current))) throw new IOException(CHANGED);
            }
            // CREATE_NEW also guards against concurrent imports. If interrupted, a lone
            // output or short receipt stops the next launch. Never repair by replacing it.
            if (present(slot) || present(record) || present(target)) throw new IOException(CONFLICT);
            try {
                write(target, identity, files);
                try (FileChannel out = FileChannel.open(record, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                    ByteBuffer bytes = ByteBuffer.wrap(hash);
                    while (bytes.hasRemaining()) out.write(bytes);
                    out.force(true);
                }
            } catch (IOException failure) {
                throw new IOException(INCOMPLETE, failure);
            }
            return true;
        } catch (OverlappingFileLockException e) {
            throw new IOException("The GamePark virtual SD is already in use.", e);
        } catch (UnsupportedOperationException e) {
            throw new IOException("This storage cannot safely open the GamePark virtual SD card.", e);
        }
    }

    // loader.cpp identifies the complete GPH1 byte stream, including its model.
    private static long identify(File image, String launcher, Map<String, byte[]> files) throws IOException {
        CRC32 crc = new CRC32();
        try (DataInputStream in = new DataInputStream(new CheckedInputStream(
                new BufferedInputStream(Files.newInputStream(image.toPath())), crc))) {
            int magic = Integer.reverseBytes(in.readInt());
            int model = Integer.reverseBytes(in.readInt()), count = Integer.reverseBytes(in.readInt());
            if (magic != 0x31485047 || model < 56 || model > 58 || count < 1 || count > 2048)
                throw new IOException("Invalid GamePark program for virtual SD import.");
            byte[] buffer = new byte[32768];
            for (int i = 0; i < count; i++) {
                int length = Integer.reverseBytes(in.readInt()), size = Integer.reverseBytes(in.readInt());
                if (length <= 0 || length > 1024 || size < 0) throw new IOException("Invalid GamePark program member.");
                in.readFully(buffer, 0, length);
                String member = new String(buffer, 0, length, StandardCharsets.UTF_8);
                for (String save : files.keySet()) {
                    if (save.equals(launcher) || (i == 0 && save.equals(member)) ||
                            save.startsWith(member + "/") || member.startsWith(save + "/"))
                        throw new IOException("A virtual SD file conflicts with the GamePark program or directory.");
                }
                while (size > 0) {
                    int n = Math.min(buffer.length, size);
                    in.readFully(buffer, 0, n);
                    size -= n;
                }
            }
            if (in.read() != -1) throw new IOException("Invalid GamePark program length.");
            return ((long) model << 32) | crc.getValue();
        }
    }

    private static void bytes(DataOutputStream out, byte[] value) throws IOException {
        out.writeInt(Integer.reverseBytes(value.length));
        out.write(value);
    }

    // portable/storage.cpp writeOverlay followed by the little-endian CRC32.
    private static void write(Path target, long identity, Map<String, byte[]> files) throws IOException {
        CRC32 crc = new CRC32();
        try (FileChannel file = FileChannel.open(target, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
             DataOutputStream out = new DataOutputStream(new CheckedOutputStream(Channels.newOutputStream(file), crc))) {
            out.writeInt(Integer.reverseBytes(0x31465347));
            out.writeInt(Integer.reverseBytes((int)(identity >>> 32)));
            out.writeInt(Integer.reverseBytes((int) identity));
            out.writeInt(Integer.reverseBytes(files.size()));
            for (Map.Entry<String, byte[]> save : files.entrySet()) {
                bytes(out, save.getKey().getBytes(StandardCharsets.UTF_8));
                bytes(out, save.getValue());
            }
            out.writeInt(Integer.reverseBytes((int)crc.getValue()));
            out.flush();
            file.force(true);
        }
    }

    private Gp2xLegacySaves() {}
}
