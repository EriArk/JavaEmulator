// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Check restoration from an extracted backup into an empty and an existing library. */
public final class RestoreProbe {
    public static void main(String[] args) throws IOException {
        File from = new File(args[0]);
        File to = new File(args[1]);
        List<HandheldBackup> cards = HandheldBackup.list(from);
        if (cards.size() != 1 || !"wp7".equals(cards.get(0).engine)) throw new AssertionError("Missing WP7");
        HandheldBackup card = cards.get(0);
        String base = card.card() + "/";
        File existing = new File(to, base + "portable-settings.bin");
        String expected = SourceIdentity.sha256(existing.exists() ? existing :
                new File(from, base + "portable-settings.bin"));
        card.restore(to, new AtomicBoolean());
        for (String file : new String[]{"card.properties", "game.xap", "icon.png", "saved/legacy"}) {
            if (!SourceIdentity.sha256(new File(from, base + file)).equals(
                    SourceIdentity.sha256(new File(to, base + file)))) throw new AssertionError(file);
        }
        if (!expected.equals(SourceIdentity.sha256(existing))) throw new AssertionError("Progress changed");
        System.out.println("Restored WP7 package and checked local settings " + expected);
    }
}
