/* SPDX-License-Identifier: GPL-3.0-only */
import io.github.eriark.abyssme.gp32.Gp32SaveCard;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;

/** Host only. Always start with a new scratch directory. */
public final class Gp32SaveCardTest {
    private static final String NAME = "homebrew.portable.smc";
    private static final byte[] ORIGINAL = {4, 8, 15, 16, 23, 42};

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }

    private static Path fresh(Path root, int id) throws IOException {
        return Files.createDirectory(root.resolve(String.format("%064x", id)));
    }

    private static boolean attempted(Path dir) {
        try {
            check(Gp32SaveCard.create(dir).equals(dir.resolve(NAME)), "unexpected destination");
            return true;
        } catch (IOException refused) {
            return false;
        }
    }

    private static void blocked(Path dir) throws IOException {
        check(!Gp32SaveCard.canCreate(dir) && !attempted(dir), "unsafe setup in " + dir);
    }

    private static void conflicts(Path root) throws IOException {
        int id = 0;
        for (String name : new String[]{NAME, NAME + ".tmp", "card.smc", "card.portable.smc",
                "slot.gp32st", "slot.gp32portable", ".other"}) {
            Path dir = fresh(root, id++);
            Path original = Files.write(dir.resolve(name), ORIGINAL);
            blocked(dir);
            check(Arrays.equals(Files.readAllBytes(original), ORIGINAL), "changed " + name);
            check(dir.toFile().list().length == 1, "unexpected sibling for " + name);
        }
        Path occupied = fresh(root, id++);
        Files.createDirectory(occupied.resolve(NAME));
        blocked(occupied);
        check(Files.isDirectory(occupied.resolve(NAME)), "replaced directory");

        Path other = fresh(root, id++);
        Path target = other.resolve("card.smc");
        for (int i = 0; i < 2; i++) {
            if (i == 1) Files.write(target, ORIGINAL);
            Path dir = fresh(root, id++);
            Path link = Files.createSymbolicLink(dir.resolve(NAME), target);
            blocked(dir);
            check(Files.readSymbolicLink(link).equals(target), "replaced link");
            check(i == 0 ? Files.notExists(target) : Arrays.equals(Files.readAllBytes(target), ORIGINAL),
                    "followed link");
        }
        Path empty = fresh(root, id++);
        blocked(Files.createSymbolicLink(root.resolve(String.format("%064x", id)), empty));
        Path alias = Files.createSymbolicLink(root.getParent().resolveSibling("alias"), root.getParent().getParent());
        blocked(alias.resolve("gp32/data").resolve(empty.getFileName()));
        Path missing = root.resolve(String.format("%064x", id + 1));
        blocked(missing);
        check(Files.notExists(missing), "created saves directory");
        blocked(Files.createDirectory(root.resolve("shared")));
        check(empty.toFile().list().length == 0, "followed directory link");
    }

    private static void compete(Path dir) throws Exception {
        check(Gp32SaveCard.canCreate(dir) && dir.toFile().list().length == 0, "preflight wrote files");
        CountDownLatch start = new CountDownLatch(1);
        FutureTask<Boolean> other = new FutureTask<>(() -> {
            start.await();
            return attempted(dir);
        });
        new Thread(other).start();
        start.countDown();
        boolean first = attempted(dir);
        check(first != other.get(), "expected one successful creator");
        Path card = dir.resolve(NAME);
        byte[] bytes = Files.readAllBytes(card);
        check(bytes.length == 8192 * 528 && dir.toFile().list().length == 1, "incomplete card");
        blocked(dir);
        check(Arrays.equals(bytes, Files.readAllBytes(card)), "second call changed the card");
        System.out.println("Preservation and concurrent creation passed. Image " + card);
    }

    public static void main(String[] args) throws Exception {
        Path scratch = Files.createDirectory(Paths.get(args[0]).toAbsolutePath());
        Path root = Files.createDirectories(scratch.resolve("gp32/data"));
        if (args.length == 1) {
            conflicts(root);
            compete(fresh(root, 32));
        } else {
            // Run separately with a small Linux RLIMIT_FSIZE. Exercise a real short write.
            Path dir = fresh(root, 32);
            check(!attempted(dir), "short write reported success");
            Path card = dir.resolve(NAME);
            check(Files.size(card) == Long.parseLong(args[1]), "unexpected partial size");
            byte[] partial = Files.readAllBytes(card);
            blocked(dir);
            check(Arrays.equals(partial, Files.readAllBytes(card)), "replaced partial image");
            System.out.println("Short write preserved " + partial.length + " bytes");
        }
    }
}
