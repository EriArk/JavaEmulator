// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7;

import io.github.eriark.abyssme.wp7.runtime.SignalProbe;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

/** Host-only file importer. The test library root points to a fresh temporary directory. */
public final class CardProbe {
    public static void main(String[] args) throws IOException {
        Path work = Paths.get(args[0]);
        Path source = Paths.get(args[1]);
        String stage = args[2];
        Wp7Library library = new Wp7Library();
        String id = SourceIdentity.sha256(source.toFile());
        Path card = work.resolve("wp7/packages").resolve(id);
        if (stage.equals("first")) {
            Path directory = Files.createDirectory(work.resolve("incoming"));
            Path file = Files.copy(source, directory.resolve("game.xap"));
            Properties metadata = new Properties();
            if (!library.inspect(null, file.toFile(), "SignalDock.XAP", metadata).equals(id) ||
                    !"Signal Dock".equals(metadata.getProperty("title")) ||
                    library.platformId(metadata) != 66 || !"XNA".equals(library.variant(metadata)) ||
                    !Files.isRegularFile(directory.resolve("icon.png")))
                throw new AssertionError("Incorrect imported card");
            try (OutputStream out = Files.newOutputStream(directory.resolve("card.properties"))) {
                metadata.store(out, null);
            }
            // Simulate a previous private session. Neither player may take over the other's files.
            Files.write(Files.createDirectory(directory.resolve("saved")).resolve("legacy"), new byte[]{3, 6, 9});
            Files.createDirectories(card.getParent());
            Files.move(directory, card);
        }
        File installed = library.game(null, id);
        if (!installed.toPath().equals(card.resolve("game.xap")) || !SourceIdentity.sha256(installed).equals(id))
            throw new AssertionError("Incorrect installed path");
        SignalProbe.main(new String[]{work.toString(), stage, card.toString()});
        if (Files.size(card.resolve("portable-settings.bin")) == 0 ||
                !java.util.Arrays.equals(new byte[]{3, 6, 9}, Files.readAllBytes(card.resolve("saved/legacy"))))
            throw new AssertionError("Isolated game progress was lost");
    }
}
