// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7.runtime;

import static io.github.eriark.abyssme.wp7.runtime.Bytes.require;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;

/** A single private dictionary in the installed card. Guest keys are never filenames. */
final class Settings {
    private static final int MAGIC = 0x57503701;
    private static final String FILENAME = "portable-settings.bin";
    private final Path file;
    private final Map<String, Object> values = new LinkedHashMap<>();
    private boolean dirty;

    static boolean hasOnlyWprData(File card) throws IOException {
        Path root = card.toPath();
        // Leave even an unknown portable file to the normal settings reader.
        if (!Files.notExists(root.resolve(FILENAME), LinkOption.NOFOLLOW_LINKS)) return false;
        Path saved = root.resolve("saved");
        if (!Files.isDirectory(saved, LinkOption.NOFOLLOW_LINKS)) return false;
        // WPR creates this directory at launch. Check for an entry without opening any files.
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(saved)) {
            return entries.iterator().hasNext();
        }
    }

    Settings(File card) throws IOException {
        file = card.toPath().resolve(FILENAME);
        if (Files.notExists(file, LinkOption.NOFOLLOW_LINKS)) return;
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > 65536)
            throw new IOException("Cannot read portable XNA settings");
        try (DataInputStream in = new DataInputStream(Files.newInputStream(file))) {
            if (in.readInt() != MAGIC) throw new IOException("Unknown portable XNA save format");
            int count = in.readUnsignedShort();
            for (int i = 0; i < count; i++) {
                String key = in.readUTF();
                Object value;
                switch (in.readUnsignedByte()) {
                    case 1: value = in.readInt(); break;
                    case 2: value = in.readUTF(); break;
                    case 3: value = in.readFloat(); break;
                    default: throw new IOException("Unknown portable XNA setting");
                }
                require(!values.containsKey(key), "Duplicate XNA setting");
                put(key, value);
            }
            if (in.read() != -1) throw new IOException("Unexpected portable XNA settings data");
            dirty = false;
        }
    }

    boolean contains(String key) { return values.containsKey(key); }
    Object get(String key) {
        require(contains(key), "Missing XNA setting");
        return values.get(key);
    }

    void put(String key, Object value) {
        require(key != null && key.length() <= 128 && (values.size() < 128 || contains(key)),
                "XNA settings limit reached");
        require(value instanceof Integer || value instanceof Float ||
                (value instanceof String && ((String) value).length() <= 4096), "Unsupported XNA setting type");
        if (!value.equals(values.put(key, value))) dirty = true;
    }

    void save() throws IOException {
        if (!dirty) return;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(buffer)) {
            out.writeInt(MAGIC);
            out.writeShort(values.size());
            for (Map.Entry<String, Object> item : values.entrySet()) {
                out.writeUTF(item.getKey());
                Object value = item.getValue();
                if (value instanceof Integer) {
                    out.writeByte(1);
                    out.writeInt((Integer) value);
                } else if (value instanceof String) {
                    out.writeByte(2);
                    out.writeUTF((String) value);
                } else {
                    out.writeByte(3);
                    out.writeFloat((Float) value);
                }
                if (buffer.size() > 65536) throw new IOException("Portable XNA save exceeds 64 KiB");
            }
        }
        Path staged = Files.createTempFile(file.getParent(), ".wp7-", ".tmp");
        try {
            Files.write(staged, buffer.toByteArray());
            Files.move(staged, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            dirty = false;
        } finally {
            Files.deleteIfExists(staged);
        }
    }
}
