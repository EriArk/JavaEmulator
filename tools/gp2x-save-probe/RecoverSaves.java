// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Properties;

/** Linux only. Run explicitly against a separate copy of one installed game's library. */
final class RecoverSaves {
    private static void check(Path copy, String... options) throws IOException {
        ProcessBuilder command = new ProcessBuilder("e2fsck");
        for (String option : options) command.command().add(option);
        command.command().add(copy.toString());
        try {
            if (command.inheritIO().start().waitFor() != 0)
                throw new IOException("Journal replay or read-only filesystem verification failed.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while checking the private copy.", e);
        }
    }

    private static void recover(Path copy, byte[] disk) throws IOException {
        Files.write(copy, disk, StandardOpenOption.CREATE_NEW);
        check(copy, "-p", "-E", "journal_only");
        check(copy, "-f", "-n");
        try (DataInputStream in = new DataInputStream(Files.newInputStream(copy, LinkOption.NOFOLLOW_LINKS))) {
            in.readFully(disk);
            if (in.read() != -1) throw new IOException("Unexpected virtual SD size after journal replay.");
        }
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 2) throw new IOException("Expected a copied <machine>/data/<sha256> and a new private work directory.");
        Path saves = Paths.get(args[0]).toAbsolutePath().normalize();
        if (saves.getNameCount() < 3) throw new IOException("Invalid GamePark save directory.");
        String id = saves.getFileName().toString();
        if (!id.matches("[a-f0-9]{64}") || !saves.toRealPath().equals(saves) ||
                !saves.getParent().endsWith("data")) throw new IOException("Invalid GamePark save directory.");
        Path shelf = saves.getParent().getParent();
        String machine = shelf.getFileName().toString();
        Path pkg = shelf.resolve("packages").resolve(id);
        Path card = pkg.resolve("card.pkg"), info = pkg.resolve("card.properties");
        if (!machine.matches("gp2x|wiz|caanoo") || !pkg.toRealPath().equals(pkg) ||
                !Files.isRegularFile(card, LinkOption.NOFOLLOW_LINKS) ||
                !Files.isRegularFile(info, LinkOption.NOFOLLOW_LINKS) || Files.size(info) > 65536)
            throw new IOException("Expected the matching installed GamePark package and metadata.");
        Properties meta = new Properties();
        try (InputStream stream = Files.newInputStream(info, LinkOption.NOFOLLOW_LINKS)) { meta.load(stream); }
        meta.setProperty("machine", machine);
        Path work = Files.createDirectory(Paths.get(args[1]).toAbsolutePath(),
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
        File image = Gp2xProgram.create(card.toFile(), meta, work.toFile());
        if (!Gp2xLegacySaves.prepare(saves, card.toFile(), meta, image,
                disk -> recover(work.resolve("journal-copy.ext4"), disk)))
            throw new IOException("No virtual SD card in the copied library.");
        System.out.println("The copied save directory has an import record. Keep the original card and QEMU state.");
    }
}
