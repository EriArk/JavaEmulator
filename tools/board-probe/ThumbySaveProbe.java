// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.thumby;

import android.net.Uri;
import android.webkit.JsPromptResult;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

/** Run each phase from the checkout with -ea, the board JVM stand-ins and one scratch path. */
public final class ThumbySaveProbe {
    // Archive edition 2.5, archive/packages/baseline.json.
    private static final String DONUT = "d3e57fac64e4f7af450d1d2a3940089c1a50643e4162b4557511d605a8027fc4";
    private static final Path SCRIPT = Path.of("archive/games/donut-clicker/DonutClicker.py").toAbsolutePath();
    private static final String TITLE = "My counter";

    private static byte[] read(ThumbyGameActivity host, String path) throws IOException {
        try (InputStream in = host.openResource(path)) { return in.readAllBytes(); }
    }

    // Generated structural headers, no executable code.
    private static byte[] boot() {
        return ByteBuffer.allocate(16384).put(16, (byte) 'M').put(17, (byte) 'u').put(18, (byte) 1).array();
    }

    private static byte[] firmware() {
        return ByteBuffer.allocate(512).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(0x0a324655).putInt(0x9e5d5157).putInt(0x2000).putInt(0x10000000)
                .putInt(256).putInt(0).putInt(1).putInt(0xe48bff56).putInt(508, 0x0ab16f30).array();
    }

    private static byte[] sector() {
        byte[] data = new byte[4096];
        for (int i = 0; i < data.length; i++) data[i] = (byte) (13 + i * 17);
        return data;
    }

    private static void seed(ThumbyGameActivity host, Path work) throws Exception {
        Files.createDirectory(work);
        Files.createDirectory(host.root.toPath());
        Path zip = work.resolve("wrapped.zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
            out.putNextEntry(new ZipEntry("arcade/DonutClicker/DonutClicker.py"));
            Files.copy(SCRIPT, out);
        }
        ThumbyLibrary library = new ThumbyLibrary();
        var card = library.install(host, Uri.fromFile(zip.toFile()));
        card.rename(TITLE);
        card.favorite();
        String id = card.getArtworkDirectory().getName();
        Files.writeString(work.resolve("id"), id);
        for (byte[] data : new byte[][]{boot(), firmware()}) {
            Path input = Files.write(work.resolve("override.dat"), data);
            library.installSystemFile(host, Uri.fromFile(input.toFile()), null);
        }
        host.openGame(id);
        try {
            assert Arrays.equals(read(host, "/file/0"), Files.readAllBytes(SCRIPT));
            JsPromptResult result = new JsPromptResult();
            boolean handled = host.gamePrompt("thumby-write", "351:" + Base64.getEncoder().encodeToString(sector()), result);
            assert handled && "ok".equals(result.reply);
        } finally { host.closeGame(); }
    }

    private static void verify(ThumbyGameActivity host, String id, Path source) throws Exception {
        var cards = new ThumbyLibrary().read(host);
        assert cards.size() == 1;
        var card = cards.get(0);
        assert card.getPath().equals("thumby/" + id);
        assert TITLE.equals(card.getTitle()) && card.isFavorite();
        assert SourceIdentity.key(Uri.fromFile(source.toFile())).equals(card.getSourceKey());
        assert SourceIdentity.sha256(source.toFile()).equals(card.getSourceHash()) : "Stale source digest";
        host.openGame(id);
        try {
            assert Arrays.equals(read(host, "/file/0"), Files.readAllBytes(SCRIPT));
            assert Arrays.equals(read(host, "/bootrom.bin"), boot());
            assert Arrays.equals(read(host, "/emulator-firmware.uf2"), firmware());
            // The JSON stand-in exposes only the sector list from /game.json.
            assert new String(read(host, "/game.json"), java.nio.charset.StandardCharsets.UTF_8).equals("[351]");
            assert Arrays.equals(read(host, "/disk/351"), sector());
        } finally { host.closeGame(); }
    }

    private static void different(ThumbyGameActivity host, Path work, String id) throws Exception {
        Path other = Files.writeString(work.resolve("DonutClicker.py"), "import thumby\n");
        var card = new ThumbyLibrary().install(host, Uri.fromFile(other.toFile()));
        String otherId = card.getArtworkDirectory().getName();
        assert !id.equals(otherId) && new ThumbyLibrary().read(host).size() == 2;
        host.openGame(otherId);
        try {
            assert Arrays.equals(read(host, "/file/0"), Files.readAllBytes(other));
            assert new String(read(host, "/game.json"), java.nio.charset.StandardCharsets.UTF_8).equals("[]");
        } finally { host.closeGame(); }
    }

    public static void main(String[] args) throws Exception {
        if (!ThumbySaveProbe.class.desiredAssertionStatus()) throw new IllegalStateException("Use -ea");
        ThumbyGameActivity host = new ThumbyGameActivity();
        String action = args[0];
        Path work = Path.of(args[1]).toAbsolutePath();
        host.root = work.resolve("library").toFile();
        assert DONUT.equals(SourceIdentity.sha256(SCRIPT.toFile()));
        if (action.equals("seed")) {
            seed(host, work);
        } else {
            String id = Files.readString(work.resolve("id"));
            assert id.matches("[0-9a-f]{64}");
            Path program = host.root.toPath().resolve("thumby/packages/" + id + "/game.zip");
            Path source = SCRIPT;
            switch (action) {
                case "loose": break;
                case "short":
                    Files.write(program, new byte[17]);
                    source = work.resolve("wrapped.zip");
                    break;
                case "missing":
                    Files.delete(program);
                    assert new ThumbyLibrary().read(host).isEmpty();
                    break;
                case "restart":
                    verify(host, id, source);
                    System.out.println("restart passed");
                    return;
                case "different":
                    different(host, work, id);
                    System.out.println("different passed");
                    return;
                default: throw new IllegalArgumentException(action);
            }
            var card = new ThumbyLibrary().install(host, Uri.fromFile(source.toFile()));
            assert SourceIdentity.sha256(source.toFile()).equals(card.getSourceHash()) : "Stale source digest";
            verify(host, id, source);
        }
        System.out.println(action + " passed");
    }
}
