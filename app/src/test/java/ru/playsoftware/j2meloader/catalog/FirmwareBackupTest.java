// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import android.content.SharedPreferences;
import com.google.gson.JsonObject;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.*;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.*;

import static org.junit.Assert.*;

public class FirmwareBackupTest {
    @Rule public final TemporaryFolder temporary = new TemporaryFolder();
    private final AtomicBoolean cancel = new AtomicBoolean();
    private final Map<File, Map<String, String>> settings = new HashMap<>();
    private final LibraryArchive archive = new LibraryArchive(cancel, this::preferences);

    private Map<String, String> values(File root, String name) {
        return settings.computeIfAbsent(new File(root, name), k -> new HashMap<>());
    }

    // Only support explicit key access. A preference dump, removal or clear must fail the test.
    private SharedPreferences preferences(File root, String name) {
        assertTrue(name.equals("psion-epoc") || name.equals("newton"));
        Map<String, String> current = values(root, name);
        Map<String, String> pending = new HashMap<>();
        return (SharedPreferences) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{SharedPreferences.class, SharedPreferences.Editor.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "contains": return current.containsKey(args[0]);
                        case "getString": return current.getOrDefault(args[0], (String) args[1]);
                        case "edit": return proxy;
                        case "putString": pending.put((String) args[0], (String) args[1]); return proxy;
                        case "commit": current.putAll(pending); return true;
                        default: throw new AssertionError(method.getName());
                    }
                });
    }

    private static File put(File root, String relative, byte... data) throws IOException {
        Path path = root.toPath().resolve(relative);
        Files.createDirectories(path.getParent());
        return Files.write(path, data).toFile();
    }

    private static HandheldBackup card(File root, String engine, String runtime, int seed) throws IOException {
        String payload = engine.equals("psion") ? "source" : engine.equals("newton") ? "game.pkg" : "game.prc";
        byte[] marker = {(byte) seed, 0, 1};
        String id = SourceIdentity.hex(sha(marker));
        Properties metadata = new Properties();
        metadata.setProperty("runtime", runtime);
        HandheldBackup card = new HandheldBackup(root, engine, id, metadata);
        put(root, card.card() + "/" + payload, marker);
        put(root, card.card() + "/card.properties", ("runtime=" + runtime + "\n").getBytes(StandardCharsets.US_ASCII));
        return card;
    }

    private static byte[] sha(byte[] bytes) {
        try { return java.security.MessageDigest.getInstance("SHA-256").digest(bytes); }
        catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    private static byte[] palm(int size, int seed) {
        byte[] data = new byte[size];
        data[0] = (byte) seed;
        System.arraycopy(new byte[]{-17, -66, -19, -2}, 0, data, 8, 4);
        System.arraycopy("PalmCard".getBytes(StandardCharsets.US_ASCII), 0, data, 16, 8);
        return data;
    }

    // Sparse zeroes with the installer signature and a distinguishing byte. No guest instructions.
    private static String image(File root, String engine, int seed) throws IOException {
        File temp = put(root, engine + "/firmware/.import-temp");
        try (RandomAccessFile file = new RandomAccessFile(temp, "rw")) {
            file.setLength(engine.equals("psion") ? 16L << 20 : 8L << 20);
            file.seek(engine.equals("psion") ? 3 : 0);
            file.write(0xea);
            file.seek(100);
            file.write(seed);
        }
        String hash = SourceIdentity.sha256(temp);
        Files.move(temp.toPath(), temp.toPath().resolveSibling(hash + ".rom"));
        return hash;
    }

    private File roundTrip(File root, int count) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        assertEquals(count, archive.export(root, Collections.emptyList(), temporary.getRoot(), () -> bytes));
        return archive.unpack(new ByteArrayInputStream(bytes.toByteArray()), temporary.getRoot());
    }

    private static HandheldBackup find(File root, HandheldBackup original) throws IOException {
        return HandheldBackup.list(root).stream().filter(c -> c.card().equals(original.card())).findFirst().get();
    }

    private static void checkFile(File root, String name, int value) throws IOException {
        assertArrayEquals(name, new byte[]{(byte) value}, Files.readAllBytes(new File(root, name).toPath()));
    }

    @Test public void psionCarriesOnlyEpocSelectionsAndKeepsTheModelSpecificJournal() throws Exception {
        File source = temporary.newFolder(), dest = temporary.newFolder();
        HandheldBackup game = card(source, "psion", "EPOC32", 1);
        HandheldBackup other = card(source, "psion", "EPOC32", 2);
        HandheldBackup sibo = card(source, "psion", "SIBO OPL", 3);
        String mx = image(source, "psion", 1), seven = image(source, "psion", 2);
        String save = game.data() + "/5mx-gray16-" + mx + ".rom/session-v1";
        put(source, save, (byte) 7);
        put(source, "psion/firmware/.import-123.rom", (byte) 8);
        put(source, "psion/firmware/private/note", (byte) 9);
        put(source, "psion/system/other", (byte) 10);
        Map<String, String> old = values(source, "psion-epoc");
        old.put("rom-5mx", mx);
        old.put("rom-7", seven);
        old.put("game-" + game.id, "5mx-gray16");
        old.put("game-" + other.id, "7");
        old.put("game-" + sibo.id, "5mx");
        old.put("private", "unrelated");
        File stage = roundTrip(source, 3);
        JsonObject manifest = LibraryArchive.readManifest(stage);
        assertEquals(3, manifest.get("version").getAsInt());
        assertEquals(4, manifest.getAsJsonObject("firmware").getAsJsonObject("psion").size());
        assertFalse(manifest.toString().contains("unrelated"));
        assertFalse(new File(stage, "psion/system").exists());
        assertEquals(2, Objects.requireNonNull(new File(stage, "psion/firmware").list()).length);
        find(stage, sibo).restore(dest, cancel);
        assertFalse(new File(dest, "psion/firmware").exists());
        assertTrue(values(dest, "psion-epoc").isEmpty());
        find(stage, game).restore(dest, cancel);
        Map<String, String> now = values(dest, "psion-epoc");
        assertEquals(mx, now.get("rom-5mx"));
        assertEquals(seven, now.get("rom-7"));
        assertEquals("5mx-gray16", now.get("game-" + game.id));
        assertEquals(3, now.size());
        assertEquals(mx, SourceIdentity.sha256(new File(dest, "psion/firmware/" + mx + ".rom")));
        checkFile(dest, save, 7);
        put(dest, save, (byte) 12);
        now.put("game-" + game.id, "5mx");
        find(stage, game).restore(dest, cancel);
        assertEquals("5mx", now.get("game-" + game.id));
        checkFile(dest, save, 12);
        assertFalse(new File(dest, other.card()).exists());
        now.put("rom-7", mx);
        find(stage, other).restore(dest, cancel);
        assertEquals(mx, now.get("rom-7"));
        assertFalse(now.containsKey("game-" + other.id));
        assertFalse(now.containsKey("game-" + sibo.id));
    }

    @Test public void newtonRestoresTheSelectedImageWithFlashAndNeverExtendsAPartialSet() throws Exception {
        File source = temporary.newFolder(), dest = temporary.newFolder(), partial = temporary.newFolder();
        HandheldBackup game = card(source, "newton", "", 1);
        String first = image(source, "newton", 1), selected = image(source, "newton", 2);
        values(source, "newton").put("rom", selected);
        values(source, "newton").put("secret", "private");
        String data = game.data() + "/" + selected + ".rom/";
        put(source, data + "internal.flash", (byte) 6);
        put(source, data + "session.state", (byte) 8);
        File stage = roundTrip(source, 1);
        assertTrue(values(dest, "newton").isEmpty());
        assertFalse(LibraryArchive.readManifest(stage).toString().contains("private"));
        HandheldBackup incoming = find(stage, game);
        assertEquals(first, image(partial, "newton", 1));
        assertThrows(IOException.class, () -> incoming.restore(partial, cancel));
        assertFalse(new File(partial, game.card()).exists());
        assertFalse(new File(partial, game.data()).exists());
        assertFalse(new File(partial, "newton/firmware/" + selected + ".rom").exists());
        assertTrue(values(partial, "newton").isEmpty());
        Files.createDirectories(dest.toPath().resolve("newton/firmware"));
        incoming.restore(dest, cancel);
        assertEquals(Collections.singletonMap("rom", selected), values(dest, "newton"));
        checkFile(dest, data + "internal.flash", 6);
        checkFile(dest, data + "session.state", 8);
        assertEquals(selected, SourceIdentity.sha256(new File(dest, "newton/firmware/" + selected + ".rom")));
        values(dest, "newton").put("rom", first);
        put(dest, data + "session.state", (byte) 9);
        incoming.restore(dest, cancel);
        assertEquals(first, values(dest, "newton").get("rom"));
        checkFile(dest, data + "session.state", 9);
    }

    private static final String ZODIAC = "zodiac/firmware/zodiac.rom";

    @Test public void zodiacMatchesRawInstallerAndPreservesBothSaveLocations() throws Exception {
        File source = temporary.newFolder(), dest = temporary.newFolder(), different = temporary.newFolder();
        HandheldBackup game = card(source, "zodiac", "", 8);
        byte[] data = palm(65536, 7);
        ByteArrayOutputStream installed = new ByteArrayOutputStream();
        assertTrue(ZodiacMedia.firmware(new ByteArrayInputStream(data), installed));
        put(source, ZODIAC, installed.toByteArray());
        put(source, "zodiac/firmware/.zodiac-temp.tmp", (byte) 3);
        put(source, game.data() + "/ram/state", (byte) 42);
        put(source, game.data() + "/portable/card/save", (byte) 11);
        File stage = roundTrip(source, 1);
        assertFalse(new File(stage, "zodiac/firmware/.zodiac-temp.tmp").exists());
        HandheldBackup incoming = find(stage, game);
        incoming.restore(dest, cancel);
        assertArrayEquals(data, Files.readAllBytes(new File(dest, ZODIAC).toPath()));
        checkFile(dest, game.data() + "/ram/state", 42);
        checkFile(dest, game.data() + "/portable/card/save", 11);
        put(different, ZODIAC, palm(65536, 8));
        put(different, game.data() + "/ram/state", (byte) 72);
        IOException conflict = assertThrows(IOException.class, () -> incoming.restore(different, cancel));
        assertTrue(conflict.getMessage().contains("firmware"));
        assertArrayEquals(palm(65536, 8), Files.readAllBytes(new File(different, ZODIAC).toPath()));
        checkFile(different, game.data() + "/ram/state", 72);
        assertFalse(new File(different, game.data() + "/portable").exists());
        assertFalse(new File(different, game.card()).exists());
    }

    @Test public void selectiveRestoreReexportsOnlyTheChosenPlatformAndRetainsItsIdentity() throws Exception {
        File source = temporary.newFolder(), first = temporary.newFolder(), next = temporary.newFolder();
        HandheldBackup game = card(source, "newton", "", 5);
        String image = image(source, "newton", 31);
        values(source, "newton").put("rom", image);
        HandheldBackup bundle = card(source, "zodiac", "", 6);
        File dir = new File(source, bundle.card());
        Files.move(dir.toPath().resolve("game.prc"), dir.toPath().resolve("game.zip"));
        put(dir, "card.properties", "bundle=true\n".getBytes(StandardCharsets.US_ASCII));
        put(source, ZODIAC, palm(65536, 3));
        File incoming = roundTrip(source, 2);
        find(incoming, game).restore(first, cancel);
        assertFalse(new File(first, "zodiac").exists());
        File second = roundTrip(first, 1);
        JsonObject chosen = LibraryArchive.readManifest(second).getAsJsonObject("firmware");
        assertEquals(Collections.singleton("newton"), chosen.keySet());
        assertEquals(image, chosen.getAsJsonObject("newton").get("rom").getAsString());
        find(second, game).restore(next, cancel);
        assertEquals(image, values(next, "newton").get("rom"));
        assertEquals(image, SourceIdentity.sha256(new File(next, "newton/firmware/" + image + ".rom")));
        find(incoming, bundle).restore(first, cancel);
        assertTrue(new File(first, bundle.card() + "/game.zip").isFile());
        assertArrayEquals(palm(65536, 3), Files.readAllBytes(new File(first, ZODIAC).toPath()));
        assertFalse(new File(next, "zodiac").exists());
    }

    @Test public void absentFirmwareNeverBlocksLegacyCardsOrChangesLocalSelections() throws Exception {
        File source = temporary.newFolder(), dest = temporary.newFolder();
        HandheldBackup sibo = card(source, "psion", "SIBO OPL", 4);
        HandheldBackup newton = card(source, "newton", "", 5);
        HandheldBackup zodiac = card(source, "zodiac", "", 6);
        HandheldBackup gp32 = card(source, "gp32", "", 7);
        put(source, "gp32/system/gp32166m.bin", (byte) 15);
        put(source, "psion/firmware/" + sibo.id + ".rom", (byte) 1);
        put(source, "newton/firmware/.import-42.tmp", (byte) 2);
        put(source, "gp32/firmware/zodiac.rom", palm(65536, 0));
        put(source, newton.data() + "/orphan/session.state", (byte) 3);
        put(source, zodiac.data() + "/portable/ram/state", (byte) 4);
        put(dest, ZODIAC, palm(65536, 9));
        values(dest, "newton").put("rom", newton.id);
        File stage = roundTrip(source, 4);
        JsonObject manifest = LibraryArchive.readManifest(stage);
        assertEquals(2, manifest.get("version").getAsInt());
        assertFalse(manifest.toString().contains("firmware"));
        for (HandheldBackup original : Arrays.asList(sibo, newton, zodiac, gp32))
            find(stage, original).restore(dest, cancel);
        assertArrayEquals(palm(65536, 9), Files.readAllBytes(new File(dest, ZODIAC).toPath()));
        assertEquals(newton.id, values(dest, "newton").get("rom"));
        checkFile(dest, "gp32/system/gp32166m.bin", 15);
        checkFile(dest, newton.data() + "/orphan/session.state", 3);
        checkFile(dest, zodiac.data() + "/portable/ram/state", 4);
        assertFalse(new File(dest, "psion/firmware").exists());
    }

    @Test public void unselectedFirmwareIsNeverGuessedAndOldArchivesRemainReadable() throws Exception {
        File source = temporary.newFolder(), dest = temporary.newFolder();
        HandheldBackup game = card(source, "psion", "EPOC32", 12);
        values(source, "psion-epoc").put("rom-7", game.id);
        values(source, "psion-epoc").put("game-" + game.id, "7");
        File old = roundTrip(source, 1);
        assertEquals(2, LibraryArchive.readManifest(old).get("version").getAsInt());
        String actual = image(source, "psion", 1);
        File stage = roundTrip(source, 1);
        assertEquals(0, LibraryArchive.readManifest(stage).getAsJsonObject("firmware").getAsJsonObject("psion").size());
        find(stage, game).restore(dest, cancel);
        assertTrue(values(dest, "psion-epoc").isEmpty());
        assertTrue(new File(dest, "psion/firmware/" + actual + ".rom").isFile());
        values(dest, "psion-epoc").put("rom-7", actual);
        find(old, game).restore(dest, cancel);
        assertEquals(actual, values(dest, "psion-epoc").get("rom-7"));
    }

    private void refuseExport(File source) {
        AtomicBoolean opened = new AtomicBoolean();
        assertThrows(IOException.class, () -> archive.export(source, Collections.emptyList(), temporary.getRoot(), () -> {
            opened.set(true);
            return new ByteArrayOutputStream();
        }));
        assertFalse(opened.get());
    }

    @Test public void invalidImageContentAndPackageBindingFailBeforeOpeningTheProvider() throws Exception {
        File source = temporary.newFolder();
        HandheldBackup game = card(source, "newton", "", 3);
        String hash = image(source, "newton", 4);
        Path file = source.toPath().resolve("newton/firmware/" + hash + ".rom");
        Path fake = file.resolveSibling(game.id + ".rom");
        Files.move(file, fake);
        refuseExport(source);
        Files.move(fake, file);
        put(source, game.card() + "/game.pkg", (byte) 4);
        refuseExport(source);
        put(source, game.card() + "/game.pkg", (byte) 3, (byte) 0, (byte) 1);
        try (RandomAccessFile wrong = new RandomAccessFile(file.toFile(), "rw")) { wrong.write(0); }
        refuseExport(source);
        Files.delete(file);
        Files.createDirectory(file);
        refuseExport(source);
    }

    @Test public void linkAttacksCannotReadOrRedirectFirmware() throws Exception {
        File source = temporary.newFolder(), outside = temporary.newFolder();
        HandheldBackup game = card(source, "zodiac", "", 9);
        Path file = put(source, ZODIAC, palm(65536, 3)).toPath();
        File stage = roundTrip(source, 1);
        HandheldBackup incoming = find(stage, game);
        Path privateFile = put(outside, "secret", palm(65536, 6)).toPath();
        Files.delete(file);
        Files.createLink(file, privateFile);
        refuseExport(source);
        Files.delete(file);
        Files.createSymbolicLink(file, privateFile);
        refuseExport(source);
        Files.delete(file);
        Files.createSymbolicLink(file, outside.toPath().resolve("missing"));
        refuseExport(source);
        Files.delete(file);
        Files.delete(file.getParent());
        Files.createSymbolicLink(file.getParent(), outside.toPath());
        refuseExport(source);
        for (String link : new String[]{"zodiac", "zodiac/firmware", ZODIAC, "zodiac/packages", "zodiac/data"}) {
            File dest = temporary.newFolder();
            Path target = dest.toPath().resolve(link);
            Files.createDirectories(target.getParent());
            Files.createSymbolicLink(target, link.equals(ZODIAC) ? privateFile : outside.toPath());
            assertThrows(link, IOException.class, () -> incoming.restore(dest, cancel));
            assertTrue(Files.isSymbolicLink(target));
            assertFalse(new File(dest, game.card()).exists());
        }
        File redirected = temporary.newFolder();
        Path root = Files.createSymbolicLink(redirected.toPath().resolve("library"), outside.toPath());
        assertThrows(IOException.class, () -> incoming.restore(root.toFile(), cancel));
        assertArrayEquals(palm(65536, 6), Files.readAllBytes(privateFile));
        assertArrayEquals(new String[]{"secret"}, outside.list());
    }

    @Test public void previewBindsZodiacContentsAndCancellationPublishesNothing() throws Exception {
        File source = temporary.newFolder(), dest = temporary.newFolder();
        HandheldBackup game = card(source, "zodiac", "", 1);
        put(source, ZODIAC, palm(65536, 6));
        File stage = roundTrip(source, 1);
        HandheldBackup incoming = find(stage, game);
        assertThrows(CancellationException.class, () -> incoming.restore(dest, new AtomicBoolean(true)));
        for (String leaf : new String[]{"card.properties", "game.prc"}) {
            Path path = new File(stage, game.card() + "/" + leaf).toPath();
            byte[] clean = Files.readAllBytes(path);
            Files.write(path, new byte[]{42});
            assertThrows(IOException.class, () -> incoming.restore(dest, cancel));
            Files.write(path, clean);
        }
        put(stage, ZODIAC, palm(65536, 9));
        assertThrows(IOException.class, () -> incoming.restore(dest, cancel));
        Files.delete(new File(stage, ZODIAC).toPath());
        assertThrows(IOException.class, () -> incoming.restore(dest, cancel));
        Files.createSymbolicLink(new File(stage, ZODIAC).toPath(), new File(source, ZODIAC).toPath());
        assertThrows(IOException.class, () -> incoming.restore(dest, cancel));
        assertFalse(new File(dest, ZODIAC).exists());
        assertFalse(new File(dest, game.card()).exists());
        String[] children = new File(dest, "zodiac").list();
        assertTrue(children == null || children.length == 0);
    }

    private static void entry(ZipOutputStream zip, String path, byte[] data) throws IOException {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(data);
        zip.closeEntry();
    }

    // Recompute every hash by default. The parser must reject invalid content even with matching hashes.
    private static final class Backup {
        final Map<String, byte[]> contents = new LinkedHashMap<>();
        final JsonObject manifest = new JsonObject(), firmware = new JsonObject(), selectors = new JsonObject();
        final String dir;

        Backup() {
            byte[] payload = {4, 2};
            dir = "zodiac/packages/" + SourceIdentity.hex(sha(payload)) + "/";
            contents.put(dir + "card.properties", new byte[0]);
            contents.put(dir + "game.prc", payload);
            contents.put(ZODIAC, palm(65536, 5));
            manifest.addProperty("id", UUID.randomUUID().toString());
            manifest.addProperty("version", 3);
            manifest.add("games", new JsonObject());
            firmware.add("zodiac", selectors);
            manifest.add("firmware", firmware);
        }

        byte[] bytes(boolean correct) throws IOException {
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            JsonObject hashes = new JsonObject();
            try (ZipOutputStream zip = new ZipOutputStream(data)) {
                for (Map.Entry<String, byte[]> file : contents.entrySet()) {
                    String path = file.getKey();
                    entry(zip, path, file.getValue());
                    hashes.addProperty(path, path.endsWith("/") ? "directory" : SourceIdentity.hex(sha(file.getValue())));
                }
                if (!correct) hashes.addProperty(ZODIAC, SourceIdentity.hex(sha(new byte[0])));
                manifest.add("files", hashes);
                entry(zip, LibraryArchive.MANIFEST, manifest.toString().getBytes(StandardCharsets.UTF_8));
            }
            return data.toByteArray();
        }
    }

    private void reject(byte[] bytes) throws IOException {
        File cache = temporary.newFolder();
        assertThrows(IOException.class, () -> archive.unpack(new ByteArrayInputStream(bytes), cache));
        assertArrayEquals(new String[0], cache.list());
    }

    @Test public void nonCanonicalArchivePathsAndDirectoryPayloadsAreRejected() throws IOException {
        String id = SourceIdentity.hex(sha(new byte[0]));
        for (String path : new String[]{"zodiac/firmware/extra.rom", "zodiac/firmware/sub/zodiac.rom",
                "Zodiac/firmware/zodiac.rom", "zodiac/Firmware/zodiac.rom", "zodiac/firmware/ZODIAC.ROM",
                "zodiac/firmware/./zodiac.rom", "zodiac/firmware/../zodiac.rom", "/zodiac/firmware/zodiac.rom",
                "zodiac/firmware//zodiac.rom", "zodiac/firmware\\zodiac.rom", "zodiac/firmware/zodiac.rom/",
                "zodiac/firmware/zodiac.rom:note", "psion/firmware/" + id.toUpperCase(Locale.ROOT) + ".rom",
                "newton/firmware/" + id + ".ROM", "gp32/firmware/" + id + ".rom",
                "newton/firmware/.import-1.tmp", "gp32/system/directory/", "zodiac/system/zodiac.rom"}) {
            Backup backup = new Backup();
            backup.contents.put(path, new byte[]{4});
            reject(backup.bytes(true));
        }
        assertTrue(HandheldBackup.handheldPath(("psion/firmware/" + id + ".rom").split("/")));
        assertTrue(HandheldBackup.handheldPath(("newton/firmware/" + id + ".rom").split("/")));
        assertTrue(HandheldBackup.handheldPath(ZODIAC.split("/")));
    }

    @Test public void forgedFirmwareAndOrphanSetsAreRejectedBeforePreview() throws IOException {
        reject(new Backup().bytes(false));
        for (int offset : new int[]{8, 11, 16, 23}) {
            Backup backup = new Backup();
            backup.contents.get(ZODIAC)[offset] ^= 1;
            reject(backup.bytes(true));
        }
        for (int size : new int[]{65535, (8 << 20) - 0x1000 + 1}) {
            Backup backup = new Backup();
            backup.contents.put(ZODIAC, palm(size, 3));
            reject(backup.bytes(true));
        }
        for (String missing : new String[]{"card.properties", "game.prc", "firmware"}) {
            Backup backup = new Backup();
            backup.contents.remove(missing.equals("firmware") ? ZODIAC : backup.dir + missing);
            reject(backup.bytes(true));
        }
        Backup wrong = new Backup();
        wrong.contents.put(wrong.dir + "game.prc", new byte[]{1, 2});
        reject(wrong.bytes(true));
        Backup extra = new Backup();
        extra.firmware.add("newton", new JsonObject());
        reject(extra.bytes(true));
        Backup injection = new Backup();
        injection.selectors.addProperty("skipFirmware", "true");
        reject(injection.bytes(true));
        for (int version : new int[]{1, 2, 4}) {
            Backup legacy = new Backup();
            legacy.manifest.remove("firmware");
            legacy.manifest.addProperty("version", version);
            reject(legacy.bytes(true));
        }
        Backup fractional = new Backup();
        fractional.manifest.addProperty("version", 3.5);
        reject(fractional.bytes(true));
    }

    @Test public void selectorsCannotSetArbitraryPreferencesOrReferToAnotherGameOrImage() throws IOException {
        Backup forged = new Backup();
        forged.contents.clear();
        String dir = forged.dir.replace("zodiac", "psion");
        forged.contents.put(dir + "card.properties", "runtime=EPOC32\n".getBytes(StandardCharsets.US_ASCII));
        forged.contents.put(dir + "source", new byte[]{4, 2});
        byte[] image = new byte[16 << 20];
        image[3] = (byte) 0xea;
        String hash = SourceIdentity.hex(sha(image));
        forged.contents.put("psion/firmware/" + hash + ".rom", image);
        forged.firmware.remove("zodiac");
        forged.firmware.add("psion", forged.selectors);
        String game = "game-" + dir.split("/")[2];
        forged.selectors.addProperty("rom-7", hash);
        forged.selectors.addProperty(game, "5mx-gray16"); // No matching 5mx binding.
        reject(forged.bytes(true));
        forged.selectors.remove(game);
        forged.selectors.addProperty("game-" + hash, "7");
        reject(forged.bytes(true));
        forged.selectors.remove("game-" + hash);
        forged.selectors.addProperty("rom-7", dir.split("/")[2]);
        reject(forged.bytes(true));
        forged.selectors.addProperty("rom-7", hash);
        forged.selectors.addProperty(game, 7);
        reject(forged.bytes(true));
    }

    @Test public void olderFormatsKeepTheirOwnRulesAndNeverInstallFirmware() throws IOException {
        Backup handheld = new Backup();
        handheld.contents.put("zodiac/system/zodiac.rom", handheld.contents.remove(ZODIAC));
        handheld.manifest.remove("firmware");
        handheld.manifest.addProperty("version", 2);
        File extracted = archive.unpack(new ByteArrayInputStream(handheld.bytes(true)), temporary.getRoot());
        File dest = temporary.newFolder();
        HandheldBackup.list(extracted).get(0).restore(dest, cancel);
        assertFalse(new File(dest, ZODIAC).exists());
        assertTrue(new File(dest, "zodiac/system/zodiac.rom").isFile());
        Backup old = new Backup();
        old.contents.clear();
        old.manifest.remove("firmware");
        old.manifest.addProperty("version", 1);
        old.contents.put("converted/old/res.jar", new byte[]{1});
        File stage = archive.unpack(new ByteArrayInputStream(old.bytes(true)), temporary.getRoot());
        checkFile(stage, "converted/old/res.jar", 1);
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(data)) {
            entry(zip, LibraryArchive.LOADER_MANIFEST,
                    "{\"format\":\"j2me-loader-backup\",\"version\":1}".getBytes(StandardCharsets.UTF_8));
            entry(zip, ZODIAC, palm(65536, 5));
            entry(zip, "data/old/progress", new byte[]{42});
        }
        File loader = archive.unpack(new ByteArrayInputStream(data.toByteArray()), temporary.getRoot());
        assertFalse(new File(loader, ZODIAC).exists());
        checkFile(loader, "data/old/progress", 42);
    }
}
