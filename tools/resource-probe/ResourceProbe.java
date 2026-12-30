// SPDX-License-Identifier: GPL-3.0-only
import android.app.Activity;
import android.net.Uri;
import io.github.eriark.abyssme.exen.bridge.BuildConfig;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.applist.AppItem;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary.Item;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary.PackageProvider;

/** Generated headers exercise the real importers. Sparse files model installed metadata only. */
public final class ResourceProbe {
    private static final int SIMULATOR = 405504;
    private static final int ROM = 24 << 20;
    private static final String MAP = "maps/00112233445566778899aabbccddeeff.json";
    private static final String OTHER = "maps/00112233445566778899aabbccddeefe.json";

    private static void size(Path path, long length) throws IOException {
        try (RandomAccessFile file = new RandomAccessFile(path.toFile(), "rw")) {
            file.setLength(length);
        }
    }

    private static void zip(Path file, String name, byte[] bytes) throws IOException {
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(file))) {
            out.putNextEntry(new ZipEntry(name));
            out.write(bytes);
            if (name.equals("application.dat")) out.putNextEntry(new ZipEntry("Probe.class"));
        }
    }

    private static Path hiptop(Path dir, boolean handset) throws IOException {
        ByteBuffer data = ByteBuffer.allocate(handset ? 257 : 264).order(ByteOrder.LITTLE_ENDIAN);
        data.put((handset ? "BNDLV1.d" : "BNDLV2.4").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        data.putInt(8, data.capacity()).putInt(180, handset ? 1 : 0).put(48, (byte) 'X');
        if (handset) {
            for (int i = 0; i < 16; i++) data.put(32 + i, (byte) (17 * i));
            return Files.write(dir.resolve("probe.bndl"), data.array());
        }
        Path jar = dir.resolve("probe.jar");
        zip(jar, "application.dat", data.array());
        return jar;
    }

    // Only the ZIP layout and short manifest are real. No worker, SDK or LINK data.
    private static void pack(Path path, boolean listMap, boolean storeMap) throws IOException {
        List<String> files = new ArrayList<>(Arrays.asList("library.jar", "websim.jar", "simulator.jar",
                "rt-pack.dat", "rt.json", "rt.jar", "jre-lib/tzdb.dat", "jre-lib/currency.data",
                "jre-lib/calendars.properties", "state/FLASH.Settings.out", "state/DangerM2SimulatorProperties", OTHER));
        if (listMap) files.add(MAP);
        String manifest = "{\"version\":1,\"files\":[\"" + String.join("\",\"", files) + "\"]}";
        if (!storeMap) files.remove(MAP);
        else if (!listMap) files.add(MAP);
        files.add("worker.js");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(path))) {
            zip.putNextEntry(new ZipEntry("hiptop.json"));
            zip.write(manifest.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            for (String file : files) {
                zip.putNextEntry(new ZipEntry(file));
                zip.write(42);
            }
        }
    }

    private static void blocked(Activity host, Item card, String label, String reason) throws IOException {
        int starts = host.starts;
        Item before = reload(host, card);
        card.launch(host, false);
        Item after = reload(host, card);
        assert host.starts == starts && after.getPlayCount() == before.getPlayCount()
                && after.getLastPlayedAt() == before.getLastPlayedAt()
                : reason + " started " + (host.starts - starts) + " activity, plays " + after.getPlayCount();
        assert label.equals(after.missingSystemFile(host)) : reason;
        try {
            card.launchTrial(host);
            throw new AssertionError("Trial started with " + reason);
        } catch (IllegalStateException expected) {
            assert "System file missing".equals(expected.getMessage());
        }
        after = reload(host, card);
        assert host.starts == starts && after.getPlayCount() == before.getPlayCount()
                && after.getLastPlayedAt() == before.getLastPlayedAt() : reason + " changed trial history";
    }

    private static Item reload(Activity host, Item previous) throws IOException {
        List<AppItem> list = ExternalLibrary.read(host);
        assert list.size() == 1;
        Item item = (Item) list.get(0);
        assert item.getPath().equals(previous.getPath()) && item.getId() == previous.getId();
        assert item.getSourceHash().equals(previous.getSourceHash());
        return item;
    }

    private static void check(Path game, int shelf, String variant, String target, String label, int length)
            throws IOException {
        Activity host = new Activity();
        Path root = game.resolveSibling(game.getFileName() + ".library");
        host.root = root.toFile();
        PackageProvider provider = ExternalLibrary.packageProvider(shelf);
        Item card = provider.install(host, Uri.fromFile(game.toFile()));
        assert card.platformId() == shelf && variant.equals(card.getVersion()) : variant;
        Path required = root.resolve(target);
        Path system = required.getParent();
        assert label.equals(card.missingSystemFile(host));
        card.launch(host, false);
        try {
            card.launchTrial(host);
            throw new AssertionError("Trial started without " + target);
        } catch (IllegalStateException expected) {
            assert "System file missing".equals(expected.getMessage());
        }
        assert host.starts == 0 && Files.notExists(system);
        card.launch(host, true);
        assert host.starts == 1 && reload(host, card).getPlayCount() == 0;

        Files.createDirectories(system);
        if (shelf == 59) {
            Path module = Files.write(system.resolve("swv21brew.mod"), new byte[]{1});
            assert label.equals(card.missingSystemFile(host));
            Files.delete(module);
        } else if (shelf == 73) {
            Path seed = root.resolve("seed.zip");
            zip(seed, "system/EEPROM.DAT", new byte[2048]);
            provider.installSystemFile(host, Uri.fromFile(seed.toFile()), null);
            assert Files.size(system.resolve("eeprom.dat")) == 2048;
            assert label.equals(reload(host, card).missingSystemFile(host));
            Files.delete(system.resolve("eeprom.dat"));
        }
        Files.createDirectory(required);
        assert label.equals(card.missingSystemFile(host));
        Files.delete(required);
        size(required, 0);
        assert label.equals(card.missingSystemFile(host));
        if (shelf == 73 || shelf == 77) {
            int lower = shelf == 73 && !BuildConfig.PORTABLE ? 348880 : length;
            size(required, lower - 1);
            assert label.equals(card.missingSystemFile(host));
            size(required, lower);
            assert card.missingSystemFile(host) == null;
            size(required, length + 1);
            assert (card.missingSystemFile(host) == null) == (shelf == 73 && !BuildConfig.PORTABLE);
        }
        if (shelf == 68) {
            boolean handset = variant.equals("Handset");
            pack(required, false, false);
            if (handset) {
                blocked(host, card, label, "Different handset map");
                pack(required, false, true);
                blocked(host, card, label, "Map absent from manifest");
                pack(required, true, false);
                blocked(host, card, label, "Map absent from ZIP");
            } else assert card.missingSystemFile(host) == null;
            Files.write(required, new byte[]{42});
            blocked(host, card, label, "Truncated ZIP");
            pack(required, handset, handset);
        } else {
            Files.write(required, new byte[]{42});
            size(required, length);
        }
        byte[] originalPack = shelf == 68 ? Files.readAllBytes(required) : null;
        assert card.missingSystemFile(host) == null && reload(host, card).missingSystemFile(host) == null;
        Activity other = new Activity();
        other.root = root.resolve("other").toFile();
        assert label.equals(card.missingSystemFile(other)) && !other.root.exists();

        // A failed replacement must leave the installed file intact, even for a size-matched EXE.
        Path bad = root.resolve(required.getFileName());
        if (shelf == 68) zip(bad, "unrelated", new byte[]{0});
        else size(bad, shelf == 73 ? SIMULATOR : 1);
        try {
            provider.installSystemFile(host, Uri.fromFile(bad.toFile()), null);
            throw new AssertionError("Accepted invalid replacement for " + target);
        } catch (IOException expected) {
            if (shelf == 68) assert Arrays.equals(originalPack, Files.readAllBytes(required));
            else {
                assert Files.size(required) == length;
                try (InputStream in = Files.newInputStream(required)) { assert in.read() == 42; }
            }
        }
        card.launch(host, false);
        card.launchTrial(host);
        assert host.starts == 3 && reload(host, card).getPlayCount() == 2;

        // Older cards can lack format metadata. A missing optional field must not affect the check.
        Path metadata = card.getArtworkDirectory().toPath().resolve("card.properties");
        Properties info = new Properties();
        try (InputStream in = Files.newInputStream(metadata)) { info.load(in); }
        info.remove("format");
        info.remove("variant");
        try (OutputStream out = Files.newOutputStream(metadata)) { info.store(out, null); }
        Item old = reload(host, card);
        assert old.missingSystemFile(host) == null;
        if (shelf == 68 && variant.equals("Handset")) {
            pack(required, false, false);
            blocked(host, old, label, "Older handset card with different map");
            Files.write(required, originalPack);
            assert old.missingSystemFile(host) == null;
        }
        Files.delete(required);
        assert label.equals(card.missingSystemFile(host)) && label.equals(old.missingSystemFile(host));
        card.launch(host, false);
        assert host.starts == 3 && reload(host, card).getPlayCount() == 2;
        System.out.println("PASS " + shelf + " " + variant + " " + game.getFileName());
    }

    public static void main(String[] args) throws IOException {
        Path dir = Files.createDirectory(Path.of(args[0]));
        if (args.length == 2 && args[1].equals("--hiptop")) {
            checkHiptop(dir);
            return;
        }
        if (args.length == 2 && args[1].equals("--nspire")) {
            checkNspire(dir);
            return;
        }
        if (args.length == 2 && args[1].equals("--bbk")) {
            checkBbk(dir);
            return;
        }
        System.out.println("ExEn PORTABLE=" + BuildConfig.PORTABLE);
        for (int version : new int[]{1, 2, 4, 36}) {
            byte[] sgs = new byte[52];
            sgs[0] = (byte) version;
            check(Files.write(dir.resolve(version + ".sgs"), sgs), 59, version < 4 ? "GVM" : "GNEX",
                    "gnex/system/Kingston-2.12.rom", "Kingston K-PEX 100 v2.12 ROM", 1);
        }
        checkHiptop(dir);
        ByteBuffer exn = ByteBuffer.allocate(68).putInt(0x4e455845).put(20, (byte) 'X');
        exn.order(ByteOrder.LITTLE_ENDIAN).putInt(56, 60);
        check(Files.write(dir.resolve("probe.exn"), exn.array()), 73, "ExEn V2",
                "exen/system/gensimu.exe", "gensimu.exe", SIMULATOR);
        Path flash = dir.resolve("probe.fls");
        size(flash, 1 << 20);
        check(flash, 77, "FLS", "wqx/system/obj_lu.bin", "obj_lu.bin (24 MiB)", ROM);
        if (!BuildConfig.PORTABLE) {
            checkNspire(dir);
            checkBbk(dir);
        }
    }

    private static String bbkModel(Activity host) throws IOException {
        try {
            var method = ExternalLibrary.packageProvider(76).getClass()
                    .getDeclaredMethod("selectedModel", android.content.Context.class);
            method.setAccessible(true);
            return (String) method.invoke(null, host);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof IOException) throw (IOException) e.getCause();
            throw new AssertionError(e.getCause());
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static void rejectBbk(Activity host, Path input, String model) {
        try {
            ExternalLibrary.packageProvider(76).installSystemFile(host, Uri.fromFile(input.toFile()), model);
            throw new AssertionError("Accepted " + input.getFileName() + " for " + model);
        } catch (IOException expected) { }
    }

    private static void noBbkPair(Activity host) {
        try {
            throw new AssertionError("Unexpected BBK model " + bbkModel(host));
        } catch (IOException expected) { }
    }

    private static void checkBbkImage(Path file, int marker) throws IOException {
        assert Files.size(file) == (2 << 20);
        try (InputStream in = Files.newInputStream(file)) {
            assert in.read() == marker : file;
        }
    }

    private static Path bbkZip(Path file, String font, String os) throws IOException {
        byte[] image = new byte[2 << 20];
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(file))) {
            out.setLevel(Deflater.BEST_SPEED);
            for (String name : new String[]{font, os}) {
                out.putNextEntry(new ZipEntry(name));
                image[0]++;
                out.write(image);
            }
        }
        return file;
    }

    private static void checkBbk(Path dir) throws IOException {
        Activity host = new Activity();
        String hint = "8.BIN + E.BIN";
        Path root = dir.resolve("bbk.library");
        host.root = root.toFile();
        PackageProvider provider = ExternalLibrary.packageProvider(76);
        byte[] gam = ByteBuffer.allocate(0x46).putInt(0x47414d00).array();
        Uri game = Uri.fromFile(Files.write(dir.resolve("probe.gam"), gam).toFile());
        Item card = provider.install(host, game);
        String id = card.getArtworkDirectory().getName();
        Path installed = card.getArtworkDirectory().toPath().resolve("game.gam");
        Path config = Files.createDirectories(root.resolve("configs/bbk-" + id)).resolve("config.json");
        Path data = root.resolve("bbk/data").resolve(id);
        Path slot = Files.createDirectories(data.resolve("a4980")).resolve("slot.bbkstate");
        Path otherSlot = Files.createDirectories(data.resolve("a4988")).resolve("slot.bbkstate");
        Path writable = Files.writeString(otherSlot.resolveSibling("probe.dat"), "user data");
        Files.writeString(config, "profile");
        Files.writeString(slot, "first save");
        Files.writeString(otherSlot, "second save");
        card.rename("Kept title");
        card.favorite();
        card.launch(host, true);
        assert host.starts == 1 && reload(host, card).getPlayCount() == 0;

        int length = 2 << 20;
        Path system = root.resolve("bbk/system/bbkemu");
        Path selected = system.resolve("selected");
        Path first = system.resolve("a4980"), second = system.resolve("a4988");
        Path pair = bbkZip(dir.resolve("pair.zip"), "dir/8.bin", "dir/E.BIN");
        rejectBbk(host, pair, null);
        noBbkPair(host);
        blocked(host, card, hint, "No BBK firmware");
        assert Files.notExists(system);
        provider.installSystemFile(host, Uri.fromFile(pair.toFile()), "a4980");
        assert bbkModel(host).equals("a4980") && card.missingSystemFile(host) == null;
        card.launch(host, false);
        Item played = reload(host, card);
        assert host.starts == 2 && played.getPlayCount() == 1 && played.getLastPlayedAt() > 0;

        // A restore left a short OS. Importing just the font must keep the working selection.
        Files.createDirectories(second);
        size(second.resolve("E.BIN"), length - 1);
        Path font = Files.write(dir.resolve("4988.font"), new byte[]{3});
        Path os = Files.write(dir.resolve("0E00.DAT"), new byte[]{4});
        size(font, length);
        size(os, length);
        provider.installSystemFile(host, Uri.fromFile(font.toFile()), "a4988");
        assert Files.readString(selected).equals("a4980") : "Selected a short OS";
        assert bbkModel(host).equals("a4980");
        provider.installSystemFile(host, Uri.fromFile(os.toFile()), "a4988");
        assert Files.readString(selected).equals("a4988") && bbkModel(host).equals("a4988");
        rejectBbk(host, font, "a4980");
        rejectBbk(host, os, "a4980");
        Path mixed = bbkZip(dir.resolve("mixed.zip"), "A4988/8.BIN", "backup\\a4980\\E.BIN");
        rejectBbk(host, mixed, "a4988");
        rejectBbk(host, mixed, "a4980");
        size(os, length + 1);
        rejectBbk(host, os, "a4988");
        size(os, length - 1);
        rejectBbk(host, os, "a4988");
        // A missing or linked file must not open the other model's save directory.
        Path installedOs = second.resolve("E.BIN");
        Path backup = Files.move(installedOs, dir.resolve("saved-os"));
        noBbkPair(host);
        blocked(host, card, "A4988\nE.BIN", "Selected OS missing with A4980 available");
        Path installedFont = second.resolve("8.BIN");
        Path savedFont = Files.move(installedFont, dir.resolve("saved-font"));
        blocked(host, card, "A4988\n8.BIN + E.BIN", "Both selected images missing");
        Files.copy(backup, installedOs);
        blocked(host, card, "A4988\n8.BIN", "Selected font missing");
        Files.delete(installedOs);
        Files.move(savedFont, installedFont);
        Files.createSymbolicLink(installedOs, first.resolve("E.BIN"));
        noBbkPair(host);
        blocked(host, card, "A4988\nE.BIN", "Selected OS points at A4980");
        rejectBbk(host, pair, "a4988");
        assert Files.isSymbolicLink(installedOs);
        Files.delete(installedOs);
        Files.move(backup, installedOs);
        assert Files.readString(selected).equals("a4988") && bbkModel(host).equals("a4988");
        checkBbkImage(first.resolve("8.BIN"), 1);
        checkBbkImage(first.resolve("E.BIN"), 2);
        checkBbkImage(second.resolve("8.BIN"), 3);
        checkBbkImage(installedOs, 4);

        for (boolean missing : new boolean[]{true, false}) {
            if (missing) Files.delete(installed);
            else size(installed, 4);
            Item repaired = provider.install(host, game);
            assert Arrays.equals(Files.readAllBytes(installed), gam);
            assert repaired.getId() == card.getId() && repaired.getPath().equals(card.getPath());
            Item saved = reload(host, card);
            assert saved.getTitle().equals("Kept title") && saved.isFavorite();
            assert saved.getPlayCount() == 1 && saved.getLastPlayedAt() == played.getLastPlayedAt();
            assert Files.readString(config).equals("profile") && Files.readString(slot).equals("first save");
            assert Files.readString(otherSlot).equals("second save") && bbkModel(host).equals("a4988");
            assert Files.readString(writable).equals("user data");
        }
        Files.writeString(selected, "a498");
        blocked(host, card, hint, "Damaged BBK selection with both models installed");
        provider.installSystemFile(host, Uri.fromFile(font.toFile()), "a4988");
        assert bbkModel(host).equals("a4988") && card.missingSystemFile(host) == null;
        // Reuse a complete model directory from an older library without writing a selection.
        Files.delete(selected);
        Files.delete(first.resolve("8.BIN"));
        assert bbkModel(host).equals("a4988") && Files.notExists(selected);
        reload(host, card).launchTrial(host);
        assert host.starts == 3 && reload(host, card).getPlayCount() == 2;
        Files.delete(installedOs);
        noBbkPair(host);
        blocked(host, card, hint, "Incomplete legacy BBK pairs");
        assert Files.notExists(selected);
        System.out.println("PASS 76 BBK Play and trial setup, GAM repair, model selection, settings and both checkpoints");
    }

    // The preparation worker is package-private. Other probe modes can omit the entire provider.
    private static void prepareNspire(Activity host, Item card, Path session) throws IOException {
        try {
            Class<?> library = ExternalLibrary.packageProvider(89).getClass();
            Path game = card.getArtworkDirectory().toPath().resolve("game.tns");
            var directory = library.getDeclaredMethod("session", Path.class);
            directory.setAccessible(true);
            assert session.equals(directory.invoke(null, game));
            var prepare = library.getDeclaredMethod("prepare", android.content.Context.class, Path.class, Path.class);
            prepare.setAccessible(true);
            prepare.invoke(null, host, session, game);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof IOException) throw (IOException) e.getCause();
            throw new AssertionError(e.getCause());
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static void checkNspire(Path dir) throws IOException {
        Activity host = new Activity() {
            @Override public String getString(int id) {
                if (id == R.string.platform_files_nspire) return "platform_files_nspire";
                if (id == R.string.transfer_restore_backup) return "transfer_restore_backup";
                throw new AssertionError(id);
            }
        };
        Path root = dir.resolve("nspire.library");
        host.root = root.toFile();
        PackageProvider provider = ExternalLibrary.packageProvider(89);
        Uri game = Uri.fromFile(Files.write(dir.resolve("probe.tns"), new byte[]{7}).toFile());
        Item card = provider.install(host, game);
        assert card.platformId() == 89 && card.getVersion().equals("TNS");
        String hint = host.getString(R.string.platform_files_nspire);
        String restore = host.getString(R.string.transfer_restore_backup);
        Path system = root.resolve("nspire/system");
        Path session = root.resolve("nspire/data").resolve(card.getArtworkDirectory().getName());
        Path boot = system.resolve("boot.rom"), flash = system.resolve("flash.img"), os = system.resolve("system.tcc2");
        blocked(host, card, hint, "New calculator without boot ROM and NAND");
        assert Files.notExists(session.getParent()) && Files.notExists(system);
        card.launch(host, true);
        assert host.starts == 1 && reload(host, card).getPlayCount() == 0;

        // An update the size of a boot ROM is still only an update.
        Path update = Files.write(dir.resolve("probe.TCC2"), new byte[]{9});
        size(update, 128 << 10);
        provider.installSystemFile(host, Uri.fromFile(update.toFile()), null);
        assert Files.size(os) == (128 << 10) && Files.notExists(boot);
        Files.delete(os);
        size(flash, 138412032);
        blocked(host, card, hint, "NAND only");
        size(boot, (128 << 10) - 1);
        blocked(host, card, hint, "Short boot ROM");
        Path input = Files.write(dir.resolve("probe.rom"), new byte[]{42});
        size(input, 512 << 10);
        provider.installSystemFile(host, Uri.fromFile(input.toFile()), null);
        assert reload(host, card).missingSystemFile(host) == null;
        size(input, (128 << 10) - 1);
        try {
            provider.installSystemFile(host, Uri.fromFile(input.toFile()), null);
            throw new AssertionError("Replaced a valid boot ROM with a truncated file");
        } catch (IOException expected) {
            assert Files.size(boot) == (512 << 10) && Files.readAllBytes(boot)[0] == 42;
        }
        Files.delete(flash);
        blocked(host, card, hint, "Boot ROM only");
        Files.createDirectory(flash);
        blocked(host, card, hint, "NAND directory");
        Files.delete(flash);
        size(flash, 34603007);
        blocked(host, card, hint, "Short NAND");
        Path nandInput = dir.resolve("probe.img");
        size(nandInput, 34603008);
        provider.installSystemFile(host, Uri.fromFile(nandInput.toFile()), null);
        assert card.missingSystemFile(host) == null && Files.notExists(session);
        Path document = card.getArtworkDirectory().toPath().resolve("game.tns");
        size(document, 0);
        blocked(host, card, restore, "Empty document without a session copy");
        Files.write(document, new byte[]{7});
        card.launch(host, false);
        assert host.starts == 2 && reload(host, card).getPlayCount() == 1;

        // Resume an interrupted first copy. The session already owns its boot ROM.
        Files.createDirectories(session);
        Path localBoot = Files.move(boot, session.resolve("boot.rom"));
        Path localFlash = session.resolve("flash.img");
        assert reload(host, card).missingSystemFile(host) == null;
        prepareNspire(host, card, session);
        assert Files.size(localFlash) == 34603008 && Files.notExists(session.resolve("system.tcc2"));
        assert Arrays.equals(Files.readAllBytes(session.resolve("game.tns")), new byte[]{7});
        Files.delete(flash);
        Files.delete(system);
        try (RandomAccessFile nand = new RandomAccessFile(localFlash.toFile(), "rw")) {
            nand.seek(nand.length() - 1);
            nand.write(73);
        }
        Path save = Files.write(session.resolve("session.gz"), new byte[]{4, 5});
        card = provider.install(host, game);
        assert card.missingSystemFile(host) == null;
        prepareNspire(host, card, session);
        card.launchTrial(host);
        assert host.starts == 3 && reload(host, card).getPlayCount() == 2 && Files.notExists(system);

        Files.delete(localBoot);
        blocked(host, card, hint, "Session without boot ROM");
        size(input, 128 << 10);
        provider.installSystemFile(host, Uri.fromFile(input.toFile()), null);
        provider.installSystemFile(host, Uri.fromFile(update.toFile()), null);
        assert card.missingSystemFile(host) == null;
        prepareNspire(host, card, session);
        assert Files.size(localBoot) == (128 << 10) && Files.size(session.resolve("system.tcc2")) == (128 << 10);
        size(boot, 512 << 10);
        size(flash, 138412032);
        size(os, 1);
        prepareNspire(host, card, session);
        assert Files.size(localBoot) == (128 << 10) && Files.size(session.resolve("system.tcc2")) == (128 << 10);

        Path savedFlash = Files.move(localFlash, dir.resolve("saved.img"));
        blocked(host, card, restore, "Checkpoint without its NAND");
        try {
            prepareNspire(host, card, session);
            throw new AssertionError("Replaced lost NAND with a clean seed");
        } catch (IOException expected) {
            assert restore.equals(expected.getMessage()) && Files.notExists(localFlash);
        }
        assert Arrays.equals(Files.readAllBytes(save), new byte[]{4, 5});
        Files.delete(save);
        for (String marker : new String[]{"installed", "session.tmp", "runtime.lock"}) {
            Path prior = Files.createFile(session.resolve(marker));
            blocked(host, card, restore, marker + " without its NAND");
            Files.delete(prior);
        }
        Files.createSymbolicLink(localFlash, Path.of("absent"));
        blocked(host, card, restore, "Dangling NAND link");
        Files.delete(localFlash);
        size(localFlash, 0);
        blocked(host, card, restore, "Truncated session NAND despite a valid seed");
        Files.delete(localFlash);
        Files.move(savedFlash, localFlash);
        prepareNspire(host, card, session);
        try (RandomAccessFile nand = new RandomAccessFile(localFlash.toFile(), "r")) {
            assert nand.length() == 34603008;
            nand.seek(nand.length() - 1);
            assert nand.read() == 73;
        }
        card.launch(host, false);
        assert host.starts == 4 && reload(host, card).getPlayCount() == 3;
        Files.delete(boot);
        Files.delete(flash);
        Item other = provider.install(host, Uri.fromFile(Files.write(dir.resolve("other.tns"), new byte[]{8}).toFile()));
        assert card.missingSystemFile(host) == null && hint.equals(other.missingSystemFile(host));
        other.launch(host, false);
        assert host.starts == 4;
        List<AppItem> cards = ExternalLibrary.read(host);
        assert cards.size() == 2;
        for (AppItem item : cards) {
            if (item.getId() == other.getId()) assert item.getPlayCount() == 0 && item.getLastPlayedAt() == 0;
            else assert item.getId() == card.getId() && item.getPlayCount() == 3;
        }
        System.out.println("PASS 89 TNS fresh, partial, resume, optional OS, lost NAND and separate games");
    }

    private static void checkHiptop(Path dir) throws IOException {
        for (boolean handset : new boolean[]{true, false}) {
            check(hiptop(dir, handset), 68, handset ? "Handset" : "Simulator",
                    "hiptop/system/runtime.zip", "Hiptop system pack (.zip)", 0);
        }
    }
}
