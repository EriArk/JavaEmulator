// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp32;

import android.content.Context;
import android.net.Uri;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Properties;
import java.util.function.BooleanSupplier;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary.Item;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary.NewPackage;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;

/** Host-only regression for loose GXB imports. Uses the GP32 setup test's file URI fixtures. */
public final class Gp32FolderTest {
    private static final byte[] RAW = ByteBuffer.allocate(64).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(0xeafffffe).putInt(0x0c000000).putInt(0x0c000040)
            .putInt(0x0c000040).putInt(0x0c000040).array();
    private final Context context = new Context();
    private final Gp32Library provider;
    private final Path source, packages, dir;
    private final Uri gxb, fxe;
    private final String id;

    private Gp32FolderTest(Path scratch) throws IOException {
        Path base = Files.createTempDirectory(scratch, "import-");
        context.root = Files.createDirectory(base.resolve("library")).toFile();
        source = Files.write(base.resolve("Program.GxB"), RAW);
        gxb = Uri.fromFile(source.toFile());
        fxe = Uri.fromFile(Files.write(base.resolve("Other.fxe"), RAW).toFile());
        id = SourceIdentity.sha256(source.toFile());
        packages = context.root.toPath().resolve("gp32/packages");
        dir = packages.resolve(id);
        provider = (Gp32Library) ExternalLibrary.packageProvider(9);
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private void refused(int shelf, String name) throws IOException {
        // Opening the document would throw. Even ZIP artwork and BIOS staging must be skipped.
        Uri absent = Uri.fromFile(source.resolveSibling("absent").toFile());
        NewPackage request = new NewPackage(shelf, name, packages.toFile(), id, () -> true);
        check(provider.installNew(context, absent, request) == null, "accepted " + name);
        check(context.root.list().length == 0, "touched storage for " + name);
    }

    private Item installNew(BooleanSupplier current) throws IOException {
        return provider.installNew(context, gxb, new NewPackage(9, "Program.GxB", packages.toFile(), id, current));
    }

    private void fresh() throws IOException {
        Item card = installNew(() -> true);
        check(card != null && card.platformId() == 9 && ("gp32/" + id).equals(card.getPath())
                && id.equals(card.getSourceHash()) && SourceIdentity.key(gxb).equals(card.getSourceKey())
                && "gxb".equals(card.getVersion()), "wrong GXB identity");
        check(card.missingSystemFile(context) == null && card.getPlayCount() == 0
                && card.getLastPlayedAt() == 0, "unexpected setup or history");
        check(Arrays.equals(RAW, Files.readAllBytes(dir.resolve("game.gxb")))
                && Files.notExists(dir.resolve("game.fxe")), "wrong GXB file");
        byte[] original = Files.readAllBytes(dir.resolve("card.properties"));
        check(installNew(() -> true) == null, "accepted duplicate");
        check(Arrays.equals(original, Files.readAllBytes(dir.resolve("card.properties")))
                && packages.toFile().list().length == 1, "changed duplicate or leaked staging files");
        check(Files.notExists(packages.resolveSibling("data")) && Files.notExists(packages.resolveSibling("system")),
                "created saves or firmware");
    }

    private void competingFxe() throws IOException {
        int[] checks = {0};
        Item result = installNew(() -> {
            if (++checks[0] == 2) {
                try {
                    provider.install(context, fxe);
                } catch (IOException error) { throw new UncheckedIOException(error); }
            }
            return true;
        });
        check(checks[0] == 2 && result == null, "published over competing FXE");
        Path metadata = dir.resolve("card.properties");
        byte[] original = Files.readAllBytes(metadata);
        Path backup = Files.write(dir.resolve("card.properties.bak"), new byte[]{1});
        Path pending = Files.write(dir.resolve("card.properties.new"), new byte[]{2});
        // Inspect in the exact window where a fresh request can encounter another raw variant.
        Properties info = new Properties();
        check(id.equals(provider.inspectNew(context, source.toFile(), "Program.GxB", info))
                && "gxb".equals(provider.variant(info)) && "game.gxb".equals(provider.filename(info)),
                "inherited an interactive FXE filename");
        check(installNew(() -> true) == null && Arrays.equals(original, Files.readAllBytes(metadata))
                && Arrays.equals(new byte[]{1}, Files.readAllBytes(backup))
                && Arrays.equals(new byte[]{2}, Files.readAllBytes(pending)), "recovered another card");
        Files.delete(backup);
        Files.delete(pending);
        check("fxe".equals(provider.install(context, gxb).getVersion()), "interactive reimport changed variant");
        check(Arrays.equals(RAW, Files.readAllBytes(dir.resolve("game.fxe")))
                && Files.notExists(dir.resolve("game.gxb")), "changed existing filename");
    }

    public static void main(String[] args) throws IOException {
        Path scratch = Paths.get(args[0]).toAbsolutePath();
        Gp32FolderTest test = new Gp32FolderTest(scratch);
        for (String name : new String[]{"bios.bin", "game.zip", "game.7z", "game.smc", "game.fxe",
                "game.fpk", ".gxb", "game.gxb.zip", "games.zip/game.gxb", "dir\\game.gxb"}) {
            test.refused(9, name);
        }
        test.refused(10, "Program.GxB");
        if (BuildConfig.GP32_PROBE && BuildConfig.GP32_PORTABLE) {
            test.fresh();
            new Gp32FolderTest(scratch).competingFxe();
        } else {
            test.refused(9, "Program.GxB");
            if (BuildConfig.GP32_PROBE) {
                test.provider.install(test.context, test.fxe);
                check("fxe".equals(test.provider.install(test.context, test.fxe).getVersion()),
                        "legacy interactive reimport failed");
            }
        }
        System.out.println("GP32 folder checks passed, probe=" + BuildConfig.GP32_PROBE
                + ", portable=" + BuildConfig.GP32_PORTABLE);
    }
}
