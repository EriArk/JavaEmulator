// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import android.content.Context;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.apache.commons.compress.archivers.cpio.*;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import static java.nio.charset.StandardCharsets.UTF_8;

final class Gp2xActivity {}

/** Synthetic uncompressed RPMs. Each JVM reopens the private run's cards. */
public final class RoutingProbe {
    private static final Path root = Path.of(System.getProperty("cards"));
    private static final SailfishLibrary library = new SailfishLibrary();
    private static final SailfishWebActivity web = new SailfishWebActivity();
    private static final String page = "usr/share/sample/index.html";

    private static void entry(CpioArchiveOutputStream out, String path, byte[] data) throws IOException {
        CpioArchiveEntry entry = new CpioArchiveEntry(path, data.length);
        entry.setTime(0);
        out.putArchiveEntry(entry);
        out.write(data);
        out.closeArchiveEntry();
    }

    private static File rpm(String exec, String type) throws IOException {
        File file = Files.createTempDirectory(root, "stage-").resolve("sample.rpm").toFile();
        try (DataOutputStream data = new DataOutputStream(new FileOutputStream(file))) {
            data.writeInt(0xedabeedb);
            data.write(new byte[92]);
            data.writeInt(0x8eade801);
            data.write(new byte[12]);
            for (int field : new int[]{0x8eade801, 0, 1, 8, 1022, 6, 0, 1}) data.writeInt(field);
            data.writeBytes("armv7hl\0");
            try (CpioArchiveOutputStream out = new CpioArchiveOutputStream(data)) {
                entry(out, "usr/share/applications/sample.desktop",
                        ("[Desktop Entry]\nName=Sample\nExec=" + exec + "\n").getBytes(UTF_8));
                if (!type.equals("terminal")) {
                    byte[] header = Arrays.copyOf(new byte[]{127, 'E', 'L', 'F', 1, 1}, 52);
                    header[16] = 3;
                    header[18] = 40;
                    entry(out, "usr/bin/sample", header);
                    entry(out, "usr/share/sample/qml/sample.qml",
                            "import QtQuick 2.0\nWindow { initialPage: Start {} }".getBytes(UTF_8));
                }
                if (type.equals("web")) {
                    entry(out, "usr/share/sample/qml/pages/Start.qml",
                            ("SilicaWebView {\nurl: \"file:///" + page + "\"\n}").getBytes(UTF_8));
                    entry(out, page, "<p>Sample</p>".getBytes(UTF_8));
                }
            }
        }
        return file;
    }

    private interface Attempt { void run() throws IOException; }

    private static void reject(Attempt attempt, String message) throws IOException {
        try { attempt.run(); }
        catch (IOException e) {
            if (e.getMessage() != null && e.getMessage().contains(message)) return;
            throw e;
        }
        throw new AssertionError("Expected failure mentioning " + message);
    }

    private static void check(String exec, String type, boolean guest) throws IOException {
        Context context = new Context();
        context.allowAssets = guest;
        File file = rpm(exec, type);
        String id = SourceIdentity.sha256(file);
        File dir = library.installed(context, id);
        boolean local = type.equals("web");
        boolean qt = type.equals("qt");
        Attempt inspect = () -> library.inspect(context, file, file.getName(), new Properties());
        if (qt) reject(inspect, "native Sailfish Qt Quick runtime");
        context.qt = true;
        if (guest || local) {
            Properties info = new Properties();
            assert id.equals(library.inspect(context, file, file.getName(), info));
            assert type.equals(info.getProperty("runtime"));
            if (guest) {
                Files.createDirectory(dir.toPath());
                try (FileOutputStream out = new FileOutputStream(new File(dir, "card.properties"))) {
                    info.store(out, null);
                }
                Files.move(file.toPath(), new File(dir, "card.pkg").toPath());
                if (local) Files.move(new File(file.getParentFile(), "web.zip").toPath(),
                        new File(dir, "web.zip").toPath());
            } else {
                assert new File(file.getParentFile(), "web.zip").isFile();
            }
        } else {
            reject(inspect, qt ? "native Sailfish Qt Quick runtime" : "native Sailfish guest");
        }
        Properties restored = new Properties();
        try (FileInputStream in = new FileInputStream(new File(dir, "card.properties"))) {
            restored.load(in);
        }
        Class<?> target = guest && !local ? Gp2xActivity.class : SailfishWebActivity.class;
        assert target.getName().equals(library.activityName(restored)) : type;
        if (local) {
            String path = web.openGame(id);
            assert path.equals("/" + page);
            try (InputStream stream = web.openResource(path)) {
                assert new String(stream.readAllBytes(), UTF_8).equals("<p>Sample</p>");
            } finally { web.closeGame(); }
        } else {
            reject(() -> web.openGame(id), "native Sailfish guest");
        }
        // Gp2xActivity reads this before starting a session, even for an old explicit intent.
        if (!guest) reject(() -> library.metadata(dir), "native Sailfish guest");
        else if (!local) assert type.equals(library.metadata(dir).getProperty("runtime"));
        assert id.equals(SourceIdentity.sha256(new File(dir, "card.pkg")));
    }

    public static void main(String[] args) throws IOException {
        boolean guest = args[0].equals("private");
        check("sample", "web", guest);
        check("fingerterm -e sample --offline", "terminal", guest);
        check("sample\nTerminal=true", "terminal", guest);
        check("sample", "qt", guest);
        System.out.println(args[0] + " passed web, Fingerterm, Terminal=true and Qt Quick");
    }
}
