// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.espboy;

import android.content.Context;
import android.net.Uri;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import io.github.eriark.abyssme.thumby.ThumbyColorLibrary;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary.PackageProvider;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

/** Run with -ea, the setup probe's JVM stand-ins and a new output directory. */
public final class BoardReimportProbe {
    static byte[] image() {
        // One generated segment and padding. No application or silicon ROM.
        return ByteBuffer.allocate(32).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(0x1e9).putInt(0x40100000).putInt(0x40100000).putInt(4).array();
    }

    private static byte[] uf2() {
        // Generated UF2 envelope and two vector words. No executable program.
        return ByteBuffer.allocate(512).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(0x0a324655).putInt(0x9e5d5157).putInt(0x2000).putInt(0x10000000)
                .putInt(256).putInt(0).putInt(1).putInt(0xe48bff59)
                .putInt(0x20001000).putInt(0x10000009).putInt(508, 0x0ab16f30).array();
    }

    private static void reimport(Path work, String engine, String source, String file, byte[] data,
                                 Supplier<PackageProvider> provider) throws Exception {
        Files.createDirectory(work);
        Context host = new Context();
        host.root = work.resolve("library").toFile();
        PackageProvider library = provider.get();
        Path raw = Files.write(work.resolve(source), data);
        Path zip = work.resolve("wrapped.zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("folder/" + source));
            Files.copy(raw, out);
        }
        var card = library.install(host, Uri.fromFile(zip.toFile()));
        card.rename("My demo");
        card.favorite();
        String id = SourceIdentity.sha256(raw.toFile());
        Path root = host.root.toPath().resolve(engine);
        Path program = root.resolve("packages/" + id + "/" + file);
        Path sector = root.resolve("data/" + id + "/flash/9");
        Files.createDirectories(sector.getParent());
        byte[] marker = new byte[4096];
        marker[17] = 42;
        Files.write(sector, marker);

        // Two fresh provider reads after repairing from a ZIP and a raw file.
        for (int step = 0; step < 3; step++) {
            Path input = step == 1 ? zip : raw;
            if (step > 0) {
                Files.delete(program);
                assert library.read(host).isEmpty();
            }
            Uri uri = Uri.fromFile(input.toFile());
            var installed = library.install(host, uri);
            var cards = provider.get().read(host);
            assert cards.size() == 1;
            var saved = cards.get(0);
            assert saved.getId() == card.getId() && saved.getPath().equals(card.getPath());
            assert saved.isFavorite() && saved.getTitle().equals("My demo");
            assert SourceIdentity.key(uri).equals(saved.getSourceKey());
            assert SourceIdentity.sha256(input.toFile()).equals(saved.getSourceHash());
            assert saved.getSourceHash().equals(installed.getSourceHash());
            assert Arrays.equals(data, Files.readAllBytes(program));
            assert Arrays.equals(marker, Files.readAllBytes(sector));
        }

        System.out.println(engine + " reimport passed with the original card, preferences and flash");
    }

    public static void main(String[] args) throws Exception {
        Path work = Files.createDirectory(Path.of(args[0]).toAbsolutePath());
        reimport(work.resolve("esp"), "espboy", "demo.bin", "program.bin", image(), EspboyLibrary::new);
        reimport(work.resolve("color"), "thumby_color", "demo.uf2", "firmware.uf2", uf2(), ThumbyColorLibrary::new);

        Context host = new Context();
        host.root = work.resolve("library").toFile();
        EspboyLibrary library = new EspboyLibrary();
        // LGE identity uses the decoded program. A raw copy must keep the richer header.
        byte[] packed = {'l', 'g', 'e', 0, 7, 'A', 'B', 1, 2};
        Path lge = Files.write(work.resolve("game.lge"), packed);
        var game = library.install(host, Uri.fromFile(lge.toFile()));
        Path raw = Files.write(work.resolve("raw.bin"), new byte[]{1, 2});
        var duplicate = library.install(host, Uri.fromFile(raw.toFile()));
        assert duplicate.getId() == game.getId();
        assert Arrays.equals(packed, Files.readAllBytes(game.getArtworkDirectory().toPath().resolve("program.bin")));
        System.out.println("ESPboy retained the richer LGE header");
    }
}
