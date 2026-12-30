// SPDX-License-Identifier: GPL-3.0-only
import android.app.Activity;
import android.net.Uri;
import io.github.eriark.abyssme.exen.bridge.BuildConfig;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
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
    }

    private static void checkHiptop(Path dir) throws IOException {
        for (boolean handset : new boolean[]{true, false}) {
            check(hiptop(dir, handset), 68, handset ? "Handset" : "Simulator",
                    "hiptop/system/runtime.zip", "Hiptop system pack (.zip)", 0);
        }
    }
}
