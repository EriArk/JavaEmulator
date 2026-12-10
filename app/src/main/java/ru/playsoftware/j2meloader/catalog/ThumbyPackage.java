/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.catalog;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** Maps a single arcade game folder to the paths its MicroPython code expects. */
public final class ThumbyPackage {
    public final String title, main;
    public final SortedMap<String, ZipEntry> files = new TreeMap<>();
    public ZipEntry movie, cover;
    private static final java.util.regex.Pattern COLOR_IMPORT = java.util.regex.Pattern.compile(
            "(?m)^\\s*(?:from\\s+engine(?:_\\w+)?\\s+import|import\\s+(?:[\\w.]+\\s*,\\s*)*engine(?:_\\w+)?\\b)");

    private static final java.util.regex.Pattern PEW_IMPORT = java.util.regex.Pattern.compile(
            "(?m)^\\s*(?:from\\s+pew\\s+import|import\\s+(?:[\\w.]+\\s*,\\s*)*pew\\b)");
    private static final java.util.regex.Pattern PICO_IMPORT = java.util.regex.Pattern.compile(
            "(?m)^\\s*(?:from\\s+picogame(?:_\\w+)?\\s+import|import\\s+(?:[\\w.]+\\s*,\\s*)*picogame(?:_\\w+)?\\b)");
    static final String STAGE_VARIANT = "CircuitPython Stage";

    public static String picoVariant(InputStream in) throws IOException {
        boolean stage = false, ugame = false, switches = false, display = false, otherBoard = false;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.split("#", 2)[0].trim();
                if (PICO_IMPORT.matcher(line).find()) return "picogame Python";
                otherBoard |= imports(line, "pew") || imports(line, "thumby") || COLOR_IMPORT.matcher(line).find();
                stage |= imports(line, "stage");
                ugame |= imports(line, "ugame");
                switches |= line.contains("board.SW_");
                display |= imports(line, "displayio") || line.contains("board.DISPLAY");
            }
        }
        if (switches && display) return "CircuitPython displayio";
        if (stage && ugame && !otherBoard) return STAGE_VARIANT;
        return null;
    }

    private static boolean imports(String line, String module) {
        if (line.startsWith("from " + module + " import ")) return true;
        if (!line.startsWith("import ")) return false;
        for (String item : line.substring(7).split(",")) {
            String name = item.trim();
            if (name.equals(module) || name.startsWith(module + " as ")) return true;
        }
        return false;
    }

    static String picoArchive(ZipFile zip) throws IOException {
        ThumbyPackage game;
        try { game = read(zip, true, "main", true); }
        catch (IllegalArgumentException invalid) { return null; }
        String candidate = null;
        for (Map.Entry<String, ZipEntry> file : game.files.entrySet()) {
            String name = file.getKey();
            if (!name.endsWith(".py") || name.startsWith("lib/")) continue;
            String variant = picoVariant(zip.getInputStream(file.getValue()));
            if (variant != null) {
                if (!STAGE_VARIANT.equals(variant)) return variant;
                candidate = variant;
            }
        }
        return candidate;
    }
    public static boolean pewScript(InputStream in) throws IOException { return script(in, PEW_IMPORT); }
    public static boolean colorScript(InputStream in) throws IOException { return script(in, COLOR_IMPORT); }
    private static boolean script(InputStream in, java.util.regex.Pattern pattern) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) if (pattern.matcher(line).find()) return true;
        }
        return false;
    }

    static boolean colorArchive(ZipFile zip) throws IOException {
        return archiveImports(zip, COLOR_IMPORT);
    }
    static boolean pewArchive(ZipFile zip) throws IOException { return archiveImports(zip, PEW_IMPORT); }
    private static boolean archiveImports(ZipFile zip, java.util.regex.Pattern pattern) throws IOException {
        ThumbyPackage game;
        try { game = read(zip, true, "main", pattern != COLOR_IMPORT); } catch (IllegalArgumentException invalid) { return false; }
        for (ZipEntry entry : game.files.values()) {
            if (entry.getName().endsWith(".py") && script(zip.getInputStream(entry),pattern)) return true;
        }
        return false;
    }

    private ThumbyPackage(String title, String main) { this.title = title; this.main = main; }

    public static boolean recognizes(ZipFile zip) throws IOException {
        ThumbyPackage game;
        try { game = read(zip); } catch (IllegalArgumentException invalid) { return false; }
        for (ZipEntry entry : game.files.values()) {
            if (!entry.getName().endsWith(".py")) continue;
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8))) {
                char[] prefix = new char[8192];
                int n = reader.read(prefix);
                if (n > 0 && new String(prefix, 0, n).matches("(?s).*\\b(?:import|from)\\s+thumby\\w*\\b.*")) return true;
            }
        }
        return game.movie != null;
    }

    public static ThumbyPackage read(ZipFile zip) throws IOException {
        return read(zip, false, "");
    }

    public static ThumbyPackage read(ZipFile zip, boolean color, String archiveTitle) throws IOException {
        return read(zip, color, archiveTitle, false);
    }

    public static ThumbyPackage read(ZipFile zip, boolean color, String archiveTitle, boolean pew) throws IOException {
        List<String> python = new ArrayList<>(), named = new ArrayList<>();
        for (Enumeration<? extends ZipEntry> it = zip.entries(); it.hasMoreElements();) {
            String path = it.nextElement().getName();
            if (path.startsWith("__MACOSX/") || !path.endsWith(".py")) continue;
            python.add(path);
            String filename = path.substring(path.lastIndexOf('/') + 1);
            String dir = path.substring(0, path.length() - filename.length());
            if (dir.endsWith("/" + filename.substring(0, filename.length()-3) + "/")
                    || dir.equals(filename.substring(0, filename.length()-3) + "/")) named.add(path);
        }
        if (color) {
            List<String> mains = new ArrayList<>();
            for (String path : python) if (path.equals("main.py") || path.endsWith("/main.py")) mains.add(path);
            if (!mains.isEmpty()) named = mains;
        }
        if (pew) {
            List<String> entries = new ArrayList<>();
            for (String path : python)
                if (path.equals("code.py") || path.endsWith("/code.py")) entries.add(path);
            if (!entries.isEmpty()) named = entries;
        }
        if (named.isEmpty() && python.size() == 1) named.add(python.get(0));
        if (named.isEmpty()) for (String path : python) {
            if (path.equals("main.py") || path.endsWith("/main.py")) named.add(path);
        }
        if (named.isEmpty() && python.size() > 1) {
            // Arcade ZIPs can place the entry script and its helper modules side by side.
            Set<String> helpers = new HashSet<>();
            java.util.regex.Pattern imports = java.util.regex.Pattern.compile("(?m)^\\s*(?:from|import)\\s+([a-zA-Z_][a-zA-Z_0-9]*)");
            for (String path : python) {
                ZipEntry entry = zip.getEntry(path);
                if (entry.getSize() < 0 || entry.getSize() > 0x160000) continue;
                String dir = path.substring(0, path.lastIndexOf('/') + 1);
                try (BufferedReader in = new BufferedReader(new InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = in.readLine()) != null) {
                        java.util.regex.Matcher match = imports.matcher(line);
                        if (match.find()) helpers.add(dir + match.group(1) + ".py");
                    }
                }
            }
            for (String path : python) if (!helpers.contains(path)) named.add(path);
        }
        if (named.size() != 1) throw new IllegalArgumentException("Choose one game folder with its main Python script");
        String entry = named.get(0), root = entry.substring(0, entry.lastIndexOf('/') + 1);
        String main = entry.substring(root.length()), title = main.substring(0, main.length()-3);
        boolean generic = "main".equals(title) || pew && "code".equals(title);
        if (generic && !root.isEmpty()) {
            String folder = root.substring(0, root.length()-1);
            title = folder.substring(folder.lastIndexOf('/')+1);
        }
        if (color && root.isEmpty() && generic) title = archiveTitle;
        if (title.contains("/") || title.isEmpty() || title.equals(".") || title.equals("..") || title.contains("\\"))
            throw new IllegalArgumentException("Invalid game directory");
        ThumbyPackage game = new ThumbyPackage(title, main);
        long total = 0;
        for (Enumeration<? extends ZipEntry> it = zip.entries(); it.hasMoreElements();) {
            ZipEntry e = it.nextElement();
            if (e.isDirectory() || !e.getName().startsWith(root)) continue;
            String name = e.getName().substring(root.length());
            if (name.startsWith("__MACOSX/") || name.equals("arcade_description.txt")) continue;
            if (color && name.equals("arcade_title_image.png")) { game.cover = e; continue; }
            if (name.startsWith("arcade_") && (name.endsWith(".webm") || color && name.endsWith(".mp4"))) { game.movie = e; continue; }
            if (name.contains("\\") || Arrays.stream(name.split("/", -1)).anyMatch(s -> s.isEmpty() || s.equals(".") || s.equals("..")))
                throw new IllegalArgumentException("Invalid game file path");
            if (game.files.put(name, e) != null) throw new IllegalArgumentException("Duplicate game file");
            total += e.getSize();
            if (e.getSize() < 0 || (!color && total > 0x160000)) throw new IllegalArgumentException("Game exceeds Thumby flash capacity");
        }
        return game;
    }
}
