// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.palm;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Populate a private SD card using the paths distributed by the game's author. */
final class ZodiacCard {
    private ZodiacCard() {}

    static void install(ZipFile zip, Path card) throws IOException {
        Map<String, ZipEntry> files = new HashMap<>();
        List<ZipEntry> manifests = new ArrayList<>();
        for (ZipEntry e : Collections.list(zip.entries())) {
            if (e.isDirectory())
                continue;
            String name = e.getName().replace('\\', '/');
            String key = name.toLowerCase(Locale.ROOT);
            files.put(key, e);
            if (key.endsWith(".ini"))
                manifests.add(e);
            int palm = ("/" + key).indexOf("/palm/");
            if (palm >= 0)
                installFile(zip, e, card, name.substring(palm));
        }
        for (ZipEntry ini : manifests) {
            if (ini.getSize() > 1024 * 1024)
                continue;
            String prefix = ini.getName().replace('\\', '/');
            prefix = prefix.substring(0, prefix.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
            try (BufferedReader in = new BufferedReader(
                     new InputStreamReader(zip.getInputStream(ini), StandardCharsets.ISO_8859_1))) {
                Map<String, String> values = new HashMap<>();
                boolean palm = false;
                String line;
                while ((line = in.readLine()) != null) {
                    line = line.trim();
                    if (line.startsWith("[")) {
                        if (palm)
                            installEntry(zip, card, files, prefix, values);
                        values.clear();
                        palm = line.toLowerCase(Locale.ROOT).matches("\\[palmfile[0-9]+\\]");
                    } else if (palm && !line.startsWith(";")) {
                        int eq = line.indexOf('=');
                        if (eq > 0)
                            values.put(line.substring(0, eq).trim().toLowerCase(Locale.ROOT),
                                line.substring(eq + 1).trim().replace('\\', '/'));
                    }
                }
                if (palm)
                    installEntry(zip, card, files, prefix, values);
            }
        }
    }
    private static void installEntry(ZipFile zip, Path card, Map<String, ZipEntry> files, String prefix,
        Map<String, String> values) throws IOException {
        if (!"card".equalsIgnoreCase(values.get("target")))
            return;
        String name = values.get("source");
        if (name == null)
            return;
        ZipEntry entry = files.get(prefix + name.toLowerCase(Locale.ROOT));
        if (entry == null)
            return;
        String dir = values.getOrDefault("folder", "").replaceFirst("^/+", "");
        installFile(
            zip, entry, card, (dir.isEmpty() ? "" : dir + "/") + name.substring(name.lastIndexOf('/') + 1));
    }
    private static void installFile(ZipFile zip, ZipEntry e, Path card, String path) throws IOException {
        Path dest = card.resolve(path).normalize();
        if (!dest.startsWith(card) || dest.equals(card) || Arrays.asList(path.split("/")).contains(".."))
            return;
        for (Path current = dest; current != null && current.startsWith(card); current = current.getParent()) {
            if (Files.isSymbolicLink(current))
                throw new IOException("Linked Zodiac card path");
        }
        if (!Files.exists(dest))
            copy(zip, e, dest);
    }
    static void copy(ZipFile z, ZipEntry e, Path dest) throws IOException {
        Files.createDirectories(dest.getParent());
        Path tmp = Files.createTempFile(dest.getParent(), ".install-", ".tmp");
        try (InputStream in = z.getInputStream(e)) {
            Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
            Files.move(tmp, dest, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
