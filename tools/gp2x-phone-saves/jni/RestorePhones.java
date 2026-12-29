// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

final class RestorePhones {
    public static void main(String[] args) throws IOException {
        List<HandheldBackup> games = HandheldBackup.list(new File(args[0]));
        if (games.size() != 4) throw new AssertionError("Expected four test phone cards");
        for (HandheldBackup game : games)
            game.restore(new File(args[1]), new AtomicBoolean());
        System.out.println("Four extracted packages restored to a separate library");
    }
}
