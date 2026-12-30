// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.GZIPInputStream;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.apache.commons.compress.archivers.tar.TarConstants;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import org.apache.commons.io.input.BoundedInputStream;

import static io.github.eriark.abyssme.gp2x.Gp2xPhoneSaves.digest;
import static io.github.eriark.abyssme.gp2x.Gp2xPhoneSaves.open;
import static io.github.eriark.abyssme.gp2x.Gp2xPhoneSaves.present;

/** Reconstruct the standalone storage key from the inputs used by each phone loader. */
final class Gp2xPhoneProgram {
    private static final String MISMATCH = "The installed phone package does not match this save directory.";
    private static final String PROGRAM = "The Motorola program, payload and selected launcher do not match.";
    private static final String PATH = "Invalid or oversized phone save or package path.";
    private static final String COLLISION = "A phone file conflicts with the program, a directory or another spelling of its name.";
    private static final int EZX = 87, MAGX = 88;
    final int model, identity;
    private final String entry;
    private final Map<String, String> paths = new HashMap<>();
    private boolean companion;

    Gp2xPhoneProgram(Path saves, Path source, Properties meta, Path image) throws IOException {
        String machine = meta.getProperty("machine", "");
        switch (machine) {
            case "maemo": model = 63; break;
            case "meego": model = 64; break;
            case "motoezx": model = EZX; break;
            case "motomagx": model = MAGX; break;
            default: throw new IOException("Choose a supported Nokia or Motorola phone.");
        }
        boolean nokia = image == null;
        if (nokia != (model == 63 || model == 64)) throw new IOException(MISMATCH);
        saves = saves.toAbsolutePath();
        source = source.toAbsolutePath();
        Path data = saves.getParent(), root = data == null ? null : data.getParent();
        String id = saves.getFileName() == null ? "" : saves.getFileName().toString();
        if (root == null || root.getFileName() == null || !root.getFileName().toString().equals(machine) ||
                !data.getFileName().toString().equals("data") || !id.matches("[a-f0-9]{64}") ||
                !saves.equals(saves.normalize()) || !present(root, true) || !present(data, true))
            throw new IOException(MISMATCH);
        Path packages = root.resolve("packages"), installed = packages.resolve(id);
        if (!source.equals(installed.resolve(nokia ? "card.pkg" : "payload.zip")) ||
                !present(packages, true) || !present(installed, true) || !present(source, false))
            throw new IOException(MISMATCH);
        // JNI paths use modified UTF-8. Guest strings below use standard UTF-8.
        if (saves.toString().chars().anyMatch(c -> Character.isSurrogate((char)c)))
            throw new IOException("The phone player cannot open this library path.");
        String archive = meta.getProperty("archiveSha256", id);
        if (!archive.matches("[a-f0-9]{64}") || (nokia && !archive.equals(id))) throw new IOException(MISMATCH);
        entry = meta.getProperty("entry", "");
        CRC32 crc = new CRC32();
        // Motorola's archiveSha256 may describe an outer ZIP that was not retained.
        // EZX keys the normalized payload. MAGX keys the unwrapped installer.
        Path key = model == MAGX ? installed.resolve("game.mgx") : source;
        if (!present(key, false)) throw new IOException(MISMATCH);
        boolean gzip = false;
        try (FileChannel file = open(key)) {
            if (nokia) {
                checkLauncher(file);
                crc.update(entry.getBytes(StandardCharsets.UTF_8));
            } else if (model == MAGX) {
                ByteBuffer magic = ByteBuffer.allocate(2);
                while (magic.hasRemaining()) if (file.read(magic) <= 0) throw new IOException(MISMATCH);
                gzip = magic.getShort(0) == 0x1f8b;
                if (!gzip && magic.getShort(0) != 0x504b)
                    throw new IOException("Save transfer requires a ZIP or gzip tar MAGX installer. Keep the original card.");
            }
            byte[] hash = digest(file, nokia ? crc : null, nokia ? 32 << 20 : Gp2xLegacyCard.MAX_IMAGE);
            for (int i = 0; i < hash.length; ++i) {
                if (Character.digit(id.charAt(i * 2), 16) != ((hash[i] & 255) >>> 4) ||
                        Character.digit(id.charAt(i * 2 + 1), 16) != (hash[i] & 15))
                    throw new IOException(MISMATCH);
            }
        }
        checkMetadata(installed.resolve("card.properties"), archive, id);
        identity = nokia ? (int)crc.getValue() : motorola(source, key, image, gzip);
    }

    private void checkMetadata(Path path, String archive, String id) throws IOException {
        if (!present(path, false)) throw new IOException(MISMATCH);
        Properties stored = new Properties();
        try (FileChannel file = open(path)) {
            if (file.size() > (1 << 20)) throw new IOException(MISMATCH);
            stored.load(new BufferedInputStream(Channels.newInputStream(file)));
        } catch (IllegalArgumentException malformed) {
            throw new IOException("Invalid installed phone metadata.", malformed);
        }
        if (!entry.equals(stored.getProperty("entry")) || !archive.equals(stored.getProperty("archiveSha256", id)))
            throw new IOException("The launcher or archive does not match the installed phone metadata.");
    }

    private void checkLauncher(FileChannel file) throws IOException {
        byte[] header = "!<arch>\ndebian-binary".getBytes(StandardCharsets.US_ASCII);
        ByteBuffer magic = ByteBuffer.allocate(header.length);
        while (magic.hasRemaining()) if (file.read(magic) <= 0) throw new IOException(MISMATCH);
        if (!Arrays.equals(header, magic.array())) throw new IOException("Expected the original Nokia Debian package.");
        if (entry.length() > 4096 || entry.getBytes(StandardCharsets.UTF_8).length > 4096 ||
                !StandardCharsets.UTF_8.newEncoder().canEncode(entry)) throw new IOException("Invalid Nokia launcher.");
        String[] args = entry.split("\n", -1);
        if (args.length > 32) throw new IOException("Too many Nokia launcher arguments.");
        for (String arg : args) {
            if (arg.isEmpty() || arg.getBytes(StandardCharsets.UTF_8).length > 1024 ||
                    arg.chars().anyMatch(c -> c < 32 || c == 127)) throw new IOException("Invalid Nokia launcher argument.");
        }
        String command = args[0];
        if (command.contains("/") && !command.startsWith("/opt/") &&
                !command.startsWith("/usr/games/") && !command.startsWith("/usr/bin/"))
            throw new IOException("Unsupported Nokia launcher location for save transfer.");
        checkName(command.startsWith("/") ? command.substring(1) : command);
    }

    private static void checkName(String name) throws IOException {
        if (name.isEmpty() || name.getBytes(StandardCharsets.UTF_8).length > 1024 ||
                name.indexOf('\\') >= 0 || name.chars().anyMatch(c -> c < 32 || c == 127))
            throw new IOException(PATH);
        for (String part : name.split("/", -1))
            if (part.isEmpty() || part.equals(".") || part.equals("..")) throw new IOException(PATH);
    }

    // MAGX guest fopen can retry a read with another spelling. Its HLE player also
    // resolves writes this way. Do not collapse two distinct files or directories.
    private void add(String name) throws IOException {
        checkName(name);
        String key = name;
        if (model == MAGX) {
            StringBuilder folded = new StringBuilder(name);
            for (int i = 0; i < name.length(); i++) {
                char c = name.charAt(i);
                if (c >= 'A' && c <= 'Z') folded.setCharAt(i, (char)(c + 32));
            }
            key = folded.toString();
        }
        for (int end = name.indexOf('/');; end = name.indexOf('/', end + 1)) {
            String spelling = end < 0 ? name : name.substring(0, end + 1);
            String old = paths.putIfAbsent(end < 0 ? key : key.substring(0, end), spelling);
            if (old != null && !old.equals(spelling)) throw new IOException(COLLISION);
            if (paths.size() > 8192) throw new IOException(PATH);
            if (end < 0) return;
        }
    }

    private static Map<String, ZipEntry> entries(ZipFile zip, boolean installer) throws IOException {
        Map<String, ZipEntry> files = new HashMap<>();
        Enumeration<? extends ZipEntry> all = zip.entries();
        while (all.hasMoreElements()) {
            ZipEntry item = all.nextElement();
            if (item.isDirectory()) continue;
            String name = item.getName();
            if (installer) while (name.startsWith("./")) name = name.substring(2);
            checkName(name);
            if (files.size() >= 2048 || files.put(name, item) != null) throw new IOException(PROGRAM);
        }
        return files;
    }

    // Some MAGX .pep installers use gzip tar. Compare the regular files in
    // streaming order without writing another archive or any guest pathname.
    private static void verifyTar(Path key, ZipFile game, Map<String, ZipEntry> members) throws IOException {
        Map<String, ZipEntry> remaining = new HashMap<>(members);
        try (FileChannel channel = open(key);
             GZIPInputStream gzip = new GZIPInputStream(Channels.newInputStream(channel));
             // Also bound tar headers, padding and any members skipped by the parser.
             BoundedInputStream expanded = BoundedInputStream.builder().setInputStream(gzip)
                     .setMaxCount(272L << 20).get();
             TarArchiveInputStream tar = new TarArchiveInputStream(expanded)) {
            byte[] buffer = new byte[32768], other = new byte[buffer.length];
            long capacity = 256L << 20;
            int count = 0;
            TarArchiveEntry item;
            while ((item = tar.getNextEntry()) != null) {
                if (++count > 8192 || !item.isCheckSumOK() || item.isSparse()) throw new IOException(PROGRAM);
                // Commons Compress can classify a FIFO as a file or a link ending in '/' as a directory.
                byte type = item.getLinkFlag();
                if (type != TarConstants.LF_NORMAL && type != TarConstants.LF_OLDNORM && type != TarConstants.LF_DIR)
                    throw new IOException("Save transfer requires regular files and directories in the MAGX tar installer. Keep the original card.");
                if (item.isDirectory()) {
                    if (item.getSize() != 0) throw new IOException(PROGRAM);
                    continue;
                }
                String name = item.getName();
                while (name.startsWith("./")) name = name.substring(2);
                checkName(name);
                ZipEntry staged = remaining.remove(name);
                long left = item.getSize();
                if (staged == null || staged.getSize() != left || left < 0 || left > capacity)
                    throw new IOException(PROGRAM);
                capacity -= left;
                try (DataInputStream member = new DataInputStream(game.getInputStream(staged))) {
                    while (left > 0) {
                        int n = tar.read(buffer, 0, (int)Math.min(left, buffer.length));
                        if (n <= 0) throw new IOException(PROGRAM);
                        compare(member, buffer, other, n);
                        left -= n;
                    }
                    if (member.read() != -1) throw new IOException(PROGRAM);
                }
            }
            if (expanded.getCount() >= expanded.getMaxCount() || !remaining.isEmpty())
                throw new IOException(PROGRAM);
        }
    }

    private int motorola(Path payload, Path key, Path image, boolean gzip) throws IOException {
        Path card = payload.resolveSibling("carddata.zip");
        companion = present(card, false);
        if ((model == MAGX && companion) || !present(image, false)) throw new IOException(PROGRAM);
        // Compare every prepared member with its source. This also proves that
        // a MAGX payload was produced from the installer whose SHA-256 names the card.
        try (ZipFile game = new ZipFile(payload.toFile());
             ZipFile data = companion ? new ZipFile(card.toFile()) : null;
             ZipFile original = model == MAGX && !gzip ? new ZipFile(key.toFile()) : null;
             FileChannel channel = open(image);
             DataInputStream in = new DataInputStream(new BufferedInputStream(Channels.newInputStream(channel)))) {
            Map<String, ZipEntry> base = entries(game, false);
            if (gzip) verifyTar(key, game, base);
            Map<String, ZipEntry> extra = data == null ? new HashMap<>() : entries(data, false);
            Map<String, ZipEntry> raw = original == null ? null : entries(original, true);
            if (!base.containsKey(entry) || (raw != null && !raw.keySet().equals(base.keySet())) ||
                    Integer.reverseBytes(in.readInt()) != 0x31544f4d || Integer.reverseBytes(in.readInt()) != model)
                throw new IOException(PROGRAM);
            int count = Integer.reverseBytes(in.readInt()), remaining = 256 << 20;
            if (count != base.size() + extra.size() || count < 1 || count > 2048) throw new IOException(PROGRAM);
            byte[] buffer = new byte[32768], other = new byte[buffer.length];
            CRC32 program = new CRC32();
            for (int i = 0; i < count; i++) {
                int length = Integer.reverseBytes(in.readInt()), size = Integer.reverseBytes(in.readInt());
                if (length < 1 || length > 1024 || size < 0 || size > remaining) throw new IOException(PROGRAM);
                remaining -= size;
                in.readFully(buffer, 0, length);
                String name = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(buffer, 0, length)).toString();
                add(name);
                ZipEntry item = base.remove(name);
                boolean fromCard = item == null;
                if (fromCard) {
                    if (!name.startsWith("games/data/")) throw new IOException(PROGRAM);
                    item = extra.remove(name);
                } else if (extra.containsKey(name)) throw new IOException(PROGRAM);
                if (item == null || item.getSize() != size || (i == 0 &&
                        (!entry.equals(name) || size < 52 || size > (16 << 20)))) throw new IOException(PROGRAM);
                try (DataInputStream member = new DataInputStream((fromCard ? data : game).getInputStream(item));
                     DataInputStream installer = raw == null ? null :
                             new DataInputStream(original.getInputStream(raw.get(name)))) {
                    for (int offset = 0; offset < size;) {
                        int n = Math.min(buffer.length, size - offset);
                        in.readFully(buffer, 0, n);
                        compare(member, buffer, other, n);
                        if (installer != null) compare(installer, buffer, other, n);
                        if (i == 0) {
                            if (offset == 0 && (buffer[0] != 127 || buffer[1] != 'E' || buffer[2] != 'L' ||
                                    buffer[3] != 'F' || buffer[4] != 1 || buffer[5] != 1 || buffer[6] != 1 ||
                                    buffer[16] != 2 || buffer[17] != 0 || buffer[18] != 40 || buffer[19] != 0 ||
                                    (model == EZX ? buffer[39] != 0 : buffer[39] != 4 && buffer[39] != 5)))
                                throw new IOException(PROGRAM);
                            program.update(buffer, 0, n);
                        }
                        offset += n;
                    }
                    if (member.read() != -1 || (installer != null && installer.read() != -1)) throw new IOException(PROGRAM);
                }
            }
            if (!base.isEmpty() || !extra.isEmpty() || in.read() != -1) throw new IOException(PROGRAM);
            return (int)program.getValue();
        } catch (ZipException | EOFException | CharacterCodingException e) {
            throw new IOException("Damaged Motorola archive or prepared program. Keep the original card.", e);
        }
    }

    private static void compare(DataInputStream in, byte[] expected, byte[] buffer, int n) throws IOException {
        in.readFully(buffer, 0, n);
        for (int i = 0; i < n; i++) if (expected[i] != buffer[i]) throw new IOException(PROGRAM);
    }

    // Native calls can create other valid paths after migration. Apply the
    // guest working-directory restrictions only when importing the old disk.
    void validateSavedName(String name) throws IOException {
        add(name);
        if ((model == EZX || model == MAGX) && name.equals(entry)) throw new IOException(COLLISION);
    }

    void validateImport(Set<String> names) throws IOException {
        if (model != MAGX && model != EZX) {
            for (String name : names) validateSavedName(name);
            return;
        }
        String home = entry.substring(0, entry.lastIndexOf('/') + 1);
        String stem = entry.substring(home.length());
        if (stem.endsWith(".ezx") && stem.length() > 4) stem = stem.substring(0, stem.length() - 4);
        String card = "games/data/" + stem + "/";
        boolean cardDir = card.equals(paths.get(card.substring(0, card.length() - 1)));
        boolean hiddenData = paths.containsValue(home + ".data/");
        if (model == EZX && cardDir && !companion)
            throw new IOException("The EZX working directory differs without a companion card.");
        for (String name : names) {
            validateSavedName(name);
            if (!name.startsWith(home) && !(model == EZX && companion && cardDir && name.startsWith(card)))
                throw new IOException("The Motorola card has changes outside the launch and game data directories.");
            if ((model == EZX && companion && !cardDir && name.startsWith(card)) ||
                    (model == MAGX && !hiddenData && name.startsWith(home + ".data/")))
                throw new IOException("The virtual SD changes the Motorola working or data directory.");
        }
    }
}
