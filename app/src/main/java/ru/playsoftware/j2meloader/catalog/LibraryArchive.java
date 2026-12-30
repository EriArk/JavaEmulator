package ru.playsoftware.j2meloader.catalog;

import android.content.SharedPreferences;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.eriark.abyssme.storage.StoragePaths;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.StandardOpenOption;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.*;
import javax.microedition.util.ContextHolder;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.R;

/** Portable data only: never restore databases, DEX files, or filesystem permissions. */
public final class LibraryArchive {
    public static final String MANIFEST = "abyssme-backup.json";
    static final String LOADER_MANIFEST = "backup.json";
    private static final long MAX_BYTES = 2L * 1024 * 1024 * 1024;
    private static final int MAX_FILES = 50000;
    private final AtomicBoolean cancelled;
    private final FirmwarePreferences preferences;
    private long bytes;
    private int files;

    private ru.playsoftware.j2meloader.applist.GameGenres genres;
    LibraryArchive(AtomicBoolean cancelled, android.content.Context context) {
        this(cancelled); genres = ru.playsoftware.j2meloader.applist.GameGenres.get(context);
    }
    public LibraryArchive(AtomicBoolean cancelled) {
        this(cancelled, (root, name) -> {
            android.content.Context context = ContextHolder.getAppContext();
            if (context == null || !StoragePaths.library(context).getCanonicalFile().equals(root.getCanonicalFile()))
                return null;
            return context.getSharedPreferences(name, 0);
        });
    }
    interface FirmwarePreferences {
        SharedPreferences get(File root, String name) throws IOException;
    }
    LibraryArchive(AtomicBoolean cancelled, FirmwarePreferences preferences) {
        this.cancelled = cancelled;
        this.preferences = preferences;
    }

    interface Destination { OutputStream open() throws IOException; }

    /** Do all source validation before opening (and potentially truncating) a provider document. */
    int export(File root, List<AppItem> games, File cache, Destination destination) throws IOException {
        File staged = File.createTempFile("library-export-", ".zip", cache);
        try {
            int count;
            try (OutputStream output = new FileOutputStream(staged)) {
                count = write(root, games, output);
            }
            check();
            try (InputStream input = new FileInputStream(staged);
                 OutputStream output = destination.open()) {
                if (output == null) throw LibraryTransferFailure.of(R.string.library_transfer_storage_failure,"Cannot write backup");
                byte[] buffer = new byte[65536];
                int n;
                while ((n = input.read(buffer)) != -1) {
                    check();
                    output.write(buffer, 0, n);
                }
                output.flush();
            }
            return count;
        } finally {
            if (!staged.delete()) staged.deleteOnExit();
        }
    }

    public int write(File root, List<AppItem> games, OutputStream output) throws IOException {
        bytes = 0; files = 0;
        JsonObject manifest = new JsonObject(), hashes = new JsonObject(), catalog = new JsonObject();
        manifest.addProperty("version", 1);
        manifest.addProperty("id", UUID.randomUUID().toString());
        manifest.add("files", hashes); manifest.add("games", catalog);
        int count = 0;
        try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(output))) {
            HandheldBackup.checkPath(root, root);
            for (AppItem game : games) {
                check();
                String id = game.getPath();
                if (HandheldFormat.indexedPlatform(id)!=0 && "indexed".equals(game.getPreparationState())) continue;
                safeName(id);
                File app = new File(root, "converted/" + id);
                if (!new File(app, "res.jar").isFile() && !new File(app, AdditionalGames.MANIFEST).isFile())
                    throw LibraryTransferFailure.of(R.string.library_transfer_launch_once,"Launch " + game.getTitle() + " once before backing up the library",game.getTitle());
                JsonObject info = new JsonObject();
                info.addProperty("title", game.getTitle());
                info.addProperty("favorite", game.isFavorite());
                info.addProperty("playCount", game.getPlayCount());
                info.addProperty("lastPlayedAt", game.getLastPlayedAt());
                if (genres != null) genres.backup(info,game,null);
                catalog.add(id, info);
                for (String dir : new String[]{"converted", "data", "configs"})
                    pack(root, new File(root, dir + "/" + id), zip, hashes, 0);
                count++;
            }
            List<HandheldBackup> handhelds = HandheldBackup.list(root);
            if (!handhelds.isEmpty()) manifest.addProperty("version", 2);
            for (HandheldBackup card : handhelds) {
                if (genres != null) {
                    JsonObject info = new JsonObject();
                    genres.backup(info,null,card.engine + "/" + card.id);
                    if (info.size() > 0) catalog.add(card.card(),info);
                }
                pack(root, new File(root, card.card()), zip, hashes, 0);
                pack(root, new File(root, card.data()), zip, hashes, 0);
                pack(root, new File(root, card.config()), zip, hashes, 0);
                count++;
            }
            for (String engine : HandheldBackup.ENGINES)
                if (!HandheldBackup.firmwareEngine(engine))
                    pack(root, new File(root, engine + "/system"), zip, hashes, 0);
            if (count == 0) throw LibraryTransferFailure.of(R.string.library_transfer_no_games,"No installed games to back up");
            packFirmware(root, handhelds, zip, hashes, manifest);
            pack(root, new File(root, "fs"), zip, hashes, 0);
            ru.playsoftware.j2meloader.config.SharedProfiles.read(root); // Validate before publishing the archive.
            pack(root, new File(root, ru.playsoftware.j2meloader.config.SharedProfiles.FILE), zip, hashes, 0);
            ru.playsoftware.j2meloader.config.SharedProfiles.GRAPHICS.read(root);
            pack(root, new File(root, ru.playsoftware.j2meloader.config.SharedProfiles.GRAPHICS_FILE), zip, hashes, 0);
            ru.playsoftware.j2meloader.config.SharedProfiles.PHYSICAL.read(root);
            pack(root, new File(root, ru.playsoftware.j2meloader.config.SharedProfiles.PHYSICAL_FILE), zip, hashes, 0);
            byte[] metadata = new Gson().toJson(manifest).getBytes(StandardCharsets.UTF_8);
            if (metadata.length > 16 * 1024 * 1024 || ++files > MAX_FILES) throw LibraryTransferFailure.of(R.string.library_transfer_import_limit,"Backup metadata too large");
            limit(metadata.length);
            zip.putNextEntry(new ZipEntry(MANIFEST));
            zip.write(metadata);
            zip.closeEntry();
        }
        return count;
    }

    private void packFirmware(File root, List<HandheldBackup> cards, ZipOutputStream zip,
                              JsonObject hashes, JsonObject manifest) throws IOException {
        JsonObject selections = new JsonObject();
        Set<String> visited = new HashSet<>();
        for (HandheldBackup card : cards) {
            String engine = card.engine;
            if (card.firmwarePackage == null || !visited.add(engine)) continue;
            Firmware firmware = new Firmware(engine);
            for (File file : HandheldBackup.firmwareFiles(root, engine, false)) {
                check();
                String hash = HandheldBackup.firmwareHash(engine, file, null, cancelled);
                String path = engine + "/firmware/" + file.getName();
                packFile(file, path, zip, hashes);
                if (!hash.equals(hashes.get(path).getAsString())) throw new IOException("Firmware changed during backup");
                firmware.images.put(file.getName(), hash);
            }
            if (firmware.images.isEmpty()) continue;
            firmware.bind(cards, hashes);
            firmware.capture(root, preferences);
            selections.add(engine, firmware.choices);
        }
        if (selections.size() != 0) {
            manifest.addProperty("version", 3);
            manifest.add("firmware", selections);
        }
    }

    /** Only installer-created identities and the selectors that point to them travel with a card. */
    private static final class Firmware {
        final String engine;
        final Map<String, String> images = new HashMap<>();
        final Map<String, String> games = new HashMap<>();
        final JsonObject choices = new JsonObject();

        Firmware(String engine) { this.engine = engine; }

        void bind(List<HandheldBackup> cards, JsonObject hashes) throws IOException {
            for (HandheldBackup card : cards) {
                if (!engine.equals(card.engine) || card.firmwarePackage == null) continue;
                JsonElement payload = hashes.get(card.card() + "/" + card.firmwarePackage);
                JsonElement metadata = hashes.get(card.card() + "/card.properties");
                if (metadata == null || payload == null || !card.id.equals(payload.getAsString()))
                    throw new IOException("Missing or mismatched " + engine + " package for firmware");
                games.put("game-" + card.id, metadata.getAsString());
            }
            if (games.isEmpty()) throw new IOException("No matching " + engine + " game for firmware");
        }

        private SharedPreferences settings(File root, FirmwarePreferences preferences) throws IOException {
            if (engine.equals("zodiac")) return null;
            return preferences.get(root, engine.equals("psion") ? "psion-epoc" : "newton");
        }

        private List<String> romKeys() {
            switch (engine) {
                case "newton": return Collections.singletonList("rom");
                case "psion": return Arrays.asList("rom-7", "rom-5mx");
                default: return Collections.emptyList();
            }
        }

        private static String modelKey(String model) {
            return "rom-" + (model.equals("5mx-gray16") ? "5mx" : model);
        }

        private boolean model(String key, String value, JsonObject selectors) {
            return engine.equals("psion") && games.containsKey(key)
                    && (value.equals("7") || value.equals("5mx") || value.equals("5mx-gray16"))
                    && selectors.has(modelKey(value));
        }

        void capture(File root, FirmwarePreferences preferences) throws IOException {
            SharedPreferences local = settings(root, preferences);
            if (local == null) return;
            for (String key : romKeys()) {
                String hash = local.getString(key, "");
                if (images.containsKey(hash + ".rom")) choices.addProperty(key, hash);
            }
            if (engine.equals("psion")) for (String key : games.keySet()) {
                String value = local.getString(key, "");
                if (model(key, value, choices)) choices.addProperty(key, value);
            }
        }

        void read(JsonObject selectors) throws IOException {
            for (Map.Entry<String, JsonElement> entry : selectors.entrySet()) {
                String key = entry.getKey();
                JsonElement item = entry.getValue();
                if (!item.isJsonPrimitive() || !item.getAsJsonPrimitive().isString())
                    throw new IOException("Invalid firmware selection");
                String value = item.getAsString();
                if (!(romKeys().contains(key) && images.containsKey(value + ".rom")) && !model(key, value, selectors))
                    throw new IOException("Unknown firmware selection");
                choices.addProperty(key, value);
            }
        }

        void restore(File destination, String id, FirmwarePreferences preferences) throws IOException {
            if (choices.size() == 0) return;
            SharedPreferences local = settings(destination, preferences);
            if (local == null) return;
            Map<String, String> missing = new HashMap<>();
            for (String key : romKeys()) {
                if (choices.has(key) && !local.contains(key)) missing.put(key, choices.get(key).getAsString());
            }
            String game = "game-" + id;
            if (choices.has(game) && !local.contains(game)) {
                String model = choices.get(game).getAsString(), rom = modelKey(model);
                if (!local.contains(rom) || choices.get(rom).getAsString().equals(local.getString(rom, "")))
                    missing.put(game, model);
            }
            if (missing.isEmpty()) return;
            SharedPreferences.Editor edit = local.edit();
            for (Map.Entry<String, String> item : missing.entrySet()) edit.putString(item.getKey(), item.getValue());
            if (!edit.commit()) throw new IOException("Cannot save firmware selection. Choose the ROM on launch.");
        }
    }

    // File is the existing scanBackup contract. Retain only the verified set and its typed choices
    // until the user selects a card. Extracting or previewing a ZIP must never update preferences.
    private static final class Stage extends File implements HandheldBackup.VerifiedStage {
        private static final long serialVersionUID = 1L;
        private final transient Map<String, Firmware> firmware;
        private final transient Map<String, Map<String, String>> machines;
        private final transient FirmwarePreferences preferences;

        Stage(File path, Map<String, Firmware> firmware, Map<String, Map<String, String>> machines,
              FirmwarePreferences preferences) {
            super(path.getPath());
            this.firmware = firmware;
            this.machines = machines;
            this.preferences = preferences;
        }
        @Override public Map<String, String> zaurusHashes(String id) {
            return machines.getOrDefault(id, Collections.emptyMap());
        }
        @Override public Map<String, String> firmwareHashes(HandheldBackup card, AtomicBoolean cancelled) throws IOException {
            Firmware set = firmware.get(card.engine);
            if (set == null) return Collections.emptyMap();
            String expected = set.games.get("game-" + card.id);
            if (expected == null || !expected.equals(card.metadataHash(cancelled)))
                throw new IOException("Firmware card changed after backup preview");
            return set.images;
        }
        @Override public void restoreSelection(HandheldBackup card, File destination) throws IOException {
            firmware.get(card.engine).restore(destination, card.id, preferences);
        }
    }

    private void pack(File root, File file, ZipOutputStream zip, JsonObject hashes, int depth) throws IOException {
        check();
        if (depth == 0) HandheldBackup.checkPath(root, file);
        if (depth > 24 || Files.isSymbolicLink(file.toPath())) throw LibraryTransferFailure.of(R.string.library_transfer_unsafe_path,"Unsupported backup path");
        if (!file.exists()) return;
        safeName(file.getName());
        if (depth == 1 && file.getName().equalsIgnoreCase("machine")
                && root.toPath().relativize(file.getParentFile().toPath()).toString()
                        .replace(File.separatorChar, '/').matches("zaurus/packages/[0-9a-f]{64}")) {
            if (!file.getName().equals("machine")) throw new IOException("Ambiguous Zaurus machine path");
            HandheldBackup.checkZaurusMachine(file, true);
        }
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children == null) throw LibraryTransferFailure.of(R.string.library_transfer_source_access,"Cannot read " + file.getName());
            if (children.length == 0) {
                String rel = root.toPath().relativize(file.toPath()).toString();
                if (HandheldBackup.handheldPath(rel.split("/"))) {
                    if (++files > MAX_FILES) throw new IOException("Too many backup entries");
                    zip.putNextEntry(new ZipEntry(rel + "/")); zip.closeEntry();
                    hashes.addProperty(rel + "/", "directory");
                }
            }
            for (File child : children) pack(root, child, zip, hashes, depth + 1);
            return;
        }
        String path = root.toPath().relativize(file.toPath()).toString().replace(File.separatorChar, '/');
        if (path.startsWith("converted/") && !Arrays.asList("res.jar", "converted.dex.conf",
                AdditionalGames.MANIFEST, "game.mpn", SourceHints.FILE).contains(file.getName())
                && !Arrays.asList(ru.playsoftware.j2meloader.applist.GameArtwork.FILES).contains(file.getName())) return;
        if (path.matches("zaurus/packages/[0-9a-f]{64}/machine/microdrive\\.img")) {
            File compact = File.createTempFile("zaurus-backup-", ".tmp");
            long modified = file.lastModified();
            try {
                ZaurusDiskBackup.encode(file, compact, cancelled, MAX_BYTES - bytes);
                if (file.lastModified() != modified) throw new IOException("Zaurus disk changed during backup");
                packFile(compact, path.substring(0,path.lastIndexOf('/') + 1) + ZaurusDiskBackup.PORTABLE, zip, hashes);
            } finally { compact.delete(); }
            return;
        }
        if (file.getName().equals(ZaurusDiskBackup.PORTABLE)
                && path.matches("zaurus/packages/[0-9a-f]{64}/machine/microdrive\\.extents")) {
            // A launch may have installed the raw disk before removing the old compact copy.
            if (new File(file.getParentFile(), "microdrive.img").isFile()) return;
            ZaurusDiskBackup.validate(file, cancelled);
        }
        packFile(file, path, zip, hashes);
    }

    private void packFile(File file, String path, ZipOutputStream zip, JsonObject hashes) throws IOException {
        if (!Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS))
            throw LibraryTransferFailure.of(R.string.library_transfer_unsafe_path, "Expected a regular backup file");
        if (++files > MAX_FILES) throw LibraryTransferFailure.of(R.string.library_transfer_import_limit,"Too many backup files");
        long length = file.length(), modified = file.lastModified(), written = 0;
        java.security.MessageDigest digest = digest();
        zip.putNextEntry(new ZipEntry(path));
        byte[] portable = path.startsWith("configs/") && file.getName().equals("config.json")
                ? ru.playsoftware.j2meloader.config.SharedProfiles.portableConfig(file) : null;
        if(portable!=null)length=portable.length;
        try (InputStream input = portable==null ? Files.newInputStream(file.toPath(), LinkOption.NOFOLLOW_LINKS)
                : new ByteArrayInputStream(portable)) {
            byte[] buffer = new byte[65536]; int n;
            while ((n = input.read(buffer)) != -1) {
                check(); limit(n); written += n; digest.update(buffer, 0, n); zip.write(buffer, 0, n);
            }
        }
        zip.closeEntry();
        if (length != written || portable==null && length != file.length() || modified != file.lastModified())
            throw LibraryTransferFailure.of(R.string.library_transfer_backup_changed,"Game data changed during backup. Exit the game and retry.");
        hashes.addProperty(path, hex(digest.digest()));
    }

    /** Extraction is private staging; nothing is installed until all hashes have been checked. */
    public File unpack(InputStream input, File cache) throws IOException {
        bytes = 0; files = 0;
        HandheldBackup.checkPath(cache, cache);
        File stage = Files.createTempDirectory(cache.toPath(), "library-backup-").toFile();
        boolean complete = false;
        Map<String, String> hashes = new HashMap<>();
        Map<String, Firmware> firmware = new HashMap<>();
        Set<String> names = new HashSet<>();
        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(input))) {
            boolean loader = false;
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                check();
                String path = entry.getName();
                String[] parts = (entry.isDirectory() ? path.substring(0,path.length()-1) : path).split("/", -1);
                if (parts.length > 26) throw LibraryTransferFailure.of(R.string.library_transfer_import_limit,"Backup folders are too deep");
                for (String part : parts) safeName(part);
                if (!names.add(path) || ++files > MAX_FILES) throw LibraryTransferFailure.of(R.string.library_transfer_source_invalid,"Duplicate or excessive backup entries");
                if (files == 1 && path.equals(LOADER_MANIFEST)) {
                    // The upstream 1.9.1 exporter writes its format marker before any library files.
                    byte[] metadata = new byte[8193];
                    int size = 0, n;
                    while (size < metadata.length && (n = zip.read(metadata, size, metadata.length - size)) != -1) size += n;
                    if (size == metadata.length) throw new IOException("J2ME Loader backup header is too large");
                    JsonObject header = JsonParser.parseString(new String(metadata, 0, size, StandardCharsets.UTF_8)).getAsJsonObject();
                    if (!"j2me-loader-backup".equals(header.get("format").getAsString()))
                        throw new IOException("Unrecognized J2ME Loader backup");
                    if (!"1".equals(header.get("version").getAsString()))
                        throw LibraryTransferFailure.of(R.string.library_transfer_backup_version, "Unsupported J2ME Loader backup version");
                    Files.write(new File(stage, LOADER_MANIFEST).toPath(), Arrays.copyOf(metadata, size));
                    loader = true;
                    continue;
                }
                if (loader && path.equals(MANIFEST)) throw new IOException("Conflicting backup formats");
                if (loader && !loaderFile(parts, entry.isDirectory())) {
                    byte[] buffer = new byte[65536];
                    int n;
                    while ((n = zip.read(buffer)) != -1) { check(); limit(n); }
                    continue;
                }
                if (!loader && !path.equals(MANIFEST) && !path.equals(ru.playsoftware.j2meloader.config.SharedProfiles.FILE) && !path.equals(ru.playsoftware.j2meloader.config.SharedProfiles.GRAPHICS_FILE) && !path.equals(ru.playsoftware.j2meloader.config.SharedProfiles.PHYSICAL_FILE) && !(parts.length >= 3 && Arrays.asList("converted", "data", "configs").contains(parts[0]))
                        && !HandheldBackup.handheldPath(parts) && !(parts.length >= 2 && parts[0].equals("fs")))
                    throw LibraryTransferFailure.of(R.string.library_transfer_source_invalid,"Unexpected backup file: " + path);
                boolean image = !loader && parts.length == 3 && parts[1].equals("firmware")
                        && HandheldBackup.firmwareName(parts[0], parts[2]);
                if (entry.isDirectory()) {
                    if (image || !HandheldBackup.handheldPath(parts) || zip.read() != -1)
                        throw new IOException("Unexpected backup directory");
                    Files.createDirectories(new File(stage,path).toPath()); hashes.put(path,"directory"); continue;
                }
                File target = new File(stage, path);
                if (!target.getParentFile().isDirectory() && !target.getParentFile().mkdirs()) throw LibraryTransferFailure.of(R.string.library_transfer_storage_failure,"Cannot unpack backup");
                java.security.MessageDigest digest = digest();
                try (OutputStream out = Files.newOutputStream(target.toPath(), StandardOpenOption.CREATE_NEW)) {
                    byte[] buffer = new byte[65536]; int n; long size = 0;
                    while ((n = zip.read(buffer)) != -1) {
                        check(); limit(n); size += n;
                        if (image && size > HandheldBackup.firmwareLimit(parts[0]))
                            throw new IOException("Oversized firmware in backup");
                        if (path.equals(MANIFEST) && size > 16 * 1024 * 1024) throw LibraryTransferFailure.of(R.string.library_transfer_import_limit,"Backup metadata too large");
                        digest.update(buffer, 0, n); out.write(buffer, 0, n);
                    }
                }
                if (!loader && !path.equals(MANIFEST)) hashes.put(path, hex(digest.digest()));
                if (image) {
                    HandheldBackup.validateFirmware(parts[0], target, hashes.get(path));
                    firmware.computeIfAbsent(parts[0], Firmware::new).images.put(parts[2], hashes.get(path));
                }
            }
            if (loader) { complete = true; return stage; }
            JsonObject manifest = readManifest(stage);
            JsonObject expected = manifest.getAsJsonObject("files");
            if (expected.size() != hashes.size()) throw LibraryTransferFailure.of(R.string.library_transfer_source_invalid,"Backup is incomplete");
            Map<String, Map<String, String>> machines = new HashMap<>();
            for (Map.Entry<String, String> file : hashes.entrySet()) {
                JsonElement hash = expected.get(file.getKey());
                if (hash == null || !hash.isJsonPrimitive() || !hash.getAsJsonPrimitive().isString()
                        || !file.getValue().equals(hash.getAsString()))
                    throw LibraryTransferFailure.of(R.string.library_transfer_source_invalid,"Backup checksum mismatch: " + file.getKey());
                if (file.getKey().startsWith("zaurus/packages/")) {
                    String[] parts = file.getKey().split("/", 5);
                    if (parts[3].equalsIgnoreCase("machine")) {
                        if (!parts[3].equals("machine") || parts.length != 5)
                            throw new IOException("Invalid Zaurus machine path");
                        machines.computeIfAbsent(parts[2], id -> new HashMap<>()).put(parts[4], file.getValue());
                    }
                }
            }
            for (String id : machines.keySet()) {
                File machine = new File(stage, "zaurus/packages/" + id + "/machine");
                HandheldBackup.checkZaurusMachine(machine, false);
                File compact = new File(machine, ZaurusDiskBackup.PORTABLE);
                if (compact.isFile()) ZaurusDiskBackup.validate(compact, cancelled);
            }
            if (manifest.get("version").getAsInt() == 3) {
                JsonObject selections = manifest.getAsJsonObject("firmware");
                if (firmware.isEmpty() || selections == null || !selections.keySet().equals(firmware.keySet()))
                    throw new IOException("Incomplete firmware backup");
                for (String engine : HandheldBackup.FIRMWARE_ENGINES)
                    if (new File(stage, engine + "/system").exists())
                        throw new IOException("Unexpected system directory in firmware backup");
                List<HandheldBackup> cards = HandheldBackup.list(stage);
                for (Firmware set : firmware.values()) {
                    set.bind(cards, expected);
                    set.read(selections.getAsJsonObject(set.engine));
                }
            } else if (!firmware.isEmpty() || manifest.has("firmware")) {
                throw new IOException("Unexpected firmware in a legacy backup");
            }
            complete = true;
            return new Stage(stage, firmware, machines, preferences);
        } catch (RuntimeException e) {
            if (e instanceof CancellationException) throw e;
            throw LibraryTransferFailure.caused(R.string.library_transfer_source_invalid,"Invalid AbyssME backup", e);
        } finally { if (!complete) remove(stage); }
    }

    private static boolean loaderFile(String[] parts, boolean directory) {
        if (directory || parts.length < 2) return false;
        if (parts[0].equals("fs")) return true;
        if (parts.length < 3) return false;
        if (parts[0].equals("data")) return true;
        if (parts.length != 3) return false;
        if (parts[0].equals("configs"))
            return parts[2].equals("config.json") || parts[2].equals("VirtualKeyboardLayout");
        return parts[0].equals("converted") && !parts[1].equals(".tmp")
                && (parts[2].equals("res.jar") || parts[2].equals("converted.dex.conf"));
    }

    static JsonObject readManifest(File stage) throws IOException {
        try (Reader reader = new FileReader(new File(stage, MANIFEST))) {
            JsonObject manifest = JsonParser.parseReader(reader).getAsJsonObject();
            JsonElement version = manifest.get("version");
            if (!version.isJsonPrimitive() || !version.getAsJsonPrimitive().isNumber()
                    || !version.getAsString().matches("[123]"))
                throw LibraryTransferFailure.of(R.string.library_transfer_backup_version,"Unsupported backup version");
            UUID.fromString(manifest.get("id").getAsString());
            if (!manifest.get("files").isJsonObject() || !manifest.get("games").isJsonObject())
                throw new IOException("Incomplete backup manifest");
            return manifest;
        } catch (RuntimeException e) { throw LibraryTransferFailure.caused(R.string.library_transfer_source_invalid,"Invalid backup metadata", e); }
    }

    static void safeName(String name) throws IOException {
        if (name == null || name.isEmpty() || name.equals(".") || name.equals("..") || name.contains("/")
                || name.contains("\\") || name.contains(":") || name.indexOf('\0') >= 0) throw LibraryTransferFailure.of(R.string.library_transfer_unsafe_path,"Unsafe backup path");
    }

    static void remove(File file) throws IOException {
        if (Files.isSymbolicLink(file.toPath())) throw LibraryTransferFailure.of(R.string.library_transfer_unsafe_path,"Unexpected link in backup staging");
        File[] children = file.listFiles();
        if (children != null) for (File child : children) remove(child);
        if (file.exists() && !file.delete()) throw LibraryTransferFailure.of(R.string.library_transfer_cleanup,"Cannot remove backup staging");
    }
    private void check() { if (cancelled.get() || Thread.currentThread().isInterrupted()) throw new CancellationException("Cancelled"); }
    private void limit(int n) throws IOException { bytes += n; if (bytes > MAX_BYTES) throw LibraryTransferFailure.of(R.string.library_transfer_import_limit,"Backup exceeds 2 GiB"); }
    private static java.security.MessageDigest digest() { try { return java.security.MessageDigest.getInstance("SHA-256"); } catch (Exception e) { throw new AssertionError(e); } }
    private static String hex(byte[] bytes) { StringBuilder out = new StringBuilder(); for (byte b : bytes) out.append(String.format(Locale.ROOT, "%02x", b & 255)); return out.toString(); }
}
