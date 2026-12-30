// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.zaurus;

import java.io.*;

/** Join the production restore and first Play paths without supplying a real device image. */
public final class StartSaved {
    private StartSaved() {}

    public static File open(File root, File game) throws IOException {
        File system = new File(root, "zaurus/system"), machine = new File(game.getParentFile(), "machine");
        String needed = ZaurusDisk.missing(system, machine);
        if (needed == null || !needed.contains("NAND") || needed.contains("HDD1"))
            throw new AssertionError("Unexpected system prompt " + needed);
        if (!system.mkdirs() && !system.isDirectory()) throw new IOException("Cannot prepare test system");
        try (RandomAccessFile nand = new RandomAccessFile(ZaurusDisk.nand(system), "rw")) {
            nand.setLength(17301504L);
        }
        if (ZaurusDisk.missing(system, machine) != null) throw new AssertionError("Still requesting a seed");
        File missingRunner = new File(root, "no-runner");
        File drive = ZaurusDisk.open(system, game, missingRunner, root);
        if (!drive.equals(ZaurusDisk.open(system, game, missingRunner, root)))
            throw new AssertionError("Repeated Play changed disks");
        return drive;
    }
}
