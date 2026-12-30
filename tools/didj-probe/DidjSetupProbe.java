// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.didj;

import android.net.Uri;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.MutableLiveData;
import java.io.IOException;
import java.nio.file.*;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary.Item;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary.PackageProvider;
import ru.playsoftware.j2meloader.input.GameMenuDialog;

public final class DidjSetupProbe {
    private static final String ROOT = "LF1000", BRIO = "Brio", BASE = "Base_lib";
    private static final String LIBC = "rootfs/lib/libc.so.0";
    private static final String DISPLAY = "os/Base/Brio/lib/libDisplayMPI.so";
    private static final String LIB = "os/Base/lib/libfixture.so.1";
    private static final FragmentActivity host = new FragmentActivity();
    private static Item card;
    private static PackageProvider provider;
    private static Path system, save;
    private static int blocked, ready;

    private static Uri uri(String input) {
        return Uri.fromFile(Path.of(input).toAbsolutePath().toFile());
    }

    private static void library(String name) throws IOException {
        host.root = Files.createDirectory(Path.of(name).toAbsolutePath()).toFile();
        system = host.root.toPath().resolve("didj/system");
        provider = ExternalLibrary.packageProvider(79);
        card = provider.install(host, uri("card.lfp"));
        assert card.platformId() == 79;
        save = host.root.toPath().resolve("didj/packages").resolve(card.getSourceHash())
                .resolve("userdata/Didj/Data/save.bin");
        Files.createDirectories(save.getParent());
        Files.writeString(save, "saved-" + name);
    }

    private static Item reload() throws IOException {
        var items = ExternalLibrary.read(host);
        assert items.size() == 1;
        Item item = (Item) items.get(0);
        assert item.getPath().equals(card.getPath()) && item.getId() == card.getId();
        assert item.getSourceHash().equals(card.getSourceHash());
        assert Files.readString(save).equals("saved-" + host.root.getName());
        return item;
    }

    private static Path ref(String key) { return system.resolve(key + ".ref"); }

    private static Path version(String key) throws IOException {
        return system.resolve("components").resolve(Files.readString(ref(key)).trim());
    }

    private static void install(String input) throws IOException {
        provider.installSystemFile(host, uri(input), null);
    }

    private static void reject(String input) throws IOException {
        try {
            install(input);
            throw new AssertionError("Accepted " + input);
        } catch (IOException expected) {
            assert expected.getMessage() != null;
        }
    }

    private static void missing(String... names) throws IOException {
        String hint = card.missingSystemFile(host);
        assert hint != null && hint.equals(reload().missingSystemFile(host)) : Arrays.toString(names);
        for (String name : new String[]{ROOT, BRIO, BASE})
            assert hint.contains(name) == Arrays.asList(names).contains(name) : hint;
        try {
            DidjLibrary.runtime(host);
            throw new AssertionError("Runtime accepted " + hint);
        } catch (IOException expected) {
            assert hint.equals(expected.getMessage()) : expected;
        }
        int before = host.starts;
        try {
            card.launchTrial(host);
            throw new AssertionError("Trial bypassed " + hint);
        } catch (IllegalStateException expected) {
            assert host.starts == before;
        }
        DialogFragment dialog = host.getSupportFragmentManager().current;
        if (dialog != null) {
            GameMenuDialog menu = (GameMenuDialog) dialog.requireDialog();
            assert menu.messages.contains(hint) && menu.install != null : menu.messages;
        }
        blocked++;
    }

    private static void ready(String root, String brio, String base) throws IOException {
        assert card.missingSystemFile(host) == null && reload().missingSystemFile(host) == null;
        Path out = DidjLibrary.runtime(host);
        try {
            Path tree = out.resolve("firmware");
            assert Files.readString(tree.resolve(LIBC)).equals(root);
            assert Files.readString(tree.resolve(DISPLAY)).equals(brio);
            assert Files.readString(tree.resolve(LIB)).equals(base);
            if (Files.exists(ref("base-Fonts"))) {
                assert Files.readString(tree.resolve("os/Base/Fonts/test.txt")).equals("font");
                assert Files.readString(tree.resolve("os/Data/Avatars/Avatar1/test.txt")).equals("avatar");
            }
        } finally { DidjFiles.remove(out); }
        ready++;
    }

    private static void pick(String input) throws Exception {
        DialogFragment dialog = host.getSupportFragmentManager().current;
        GameMenuDialog menu = (GameMenuDialog) dialog.requireDialog();
        dialog.picked = uri(input);
        menu.install.run();
        while (host.getSupportFragmentManager().current == dialog && menu.install == null) {
            Runnable next = MutableLiveData.events.poll(5, TimeUnit.SECONDS);
            if (next == null) throw new AssertionError("No result for " + input);
            next.run();
        }
    }

    private static void setup() throws Exception {
        library("separate");
        card.launch(host, false);
        missing(ROOT, BRIO, BASE);
        assert Files.notExists(system) && host.starts == 0;
        card.launch(host, true);
        assert host.starts == 1 && reload().getPlayCount() == 0;
        pick("root.lfp");
        missing(BRIO, BASE);
        pick("bad-brio.lfp");
        missing(BRIO, BASE);
        assert Files.notExists(ref("base-Brio"));
        pick("base.lfp");
        missing(BRIO);
        assert host.starts == 1 && reload().getPlayCount() == 0;
        pick("brio.lfp");
        assert host.starts == 2 && reload().getPlayCount() == 1;
        assert host.getSupportFragmentManager().current == null;
        assert Files.notExists(host.getCacheDir().toPath());
        Files.createDirectory(host.getCacheDir().toPath());
        ready("libfixture.so", "lfp-brio", "lfp-base");
        card.launchTrial(host);
        assert host.starts == 3 && reload().getPlayCount() == 2;
        install("fonts.lfp");
        install("avatar.lfp");
        ready("libfixture.so", "lfp-brio", "lfp-base");

        Path brio = version("base-Brio");
        Path display = brio.resolve("firmware").resolve(DISPLAY);
        Files.writeString(display, "");
        card.launch(host, false);
        missing(BRIO);
        pick("brio.lfp");
        assert version("base-Brio").equals(brio) && Files.readString(display).equals("lfp-brio");
        assert host.starts == 4 && reload().getPlayCount() == 3;
        install("other.lfp");
        assert Files.readString(display).equals("lfp-brio");
        reject("bad-brio.lfp");
        reject("bad-root.lfp");
        reject("bad-base.lfp");
        reject("damaged-brio.lfp");
        reject("damaged-root.lfp");
        reject("card.lfp");
        ready("libfixture.so", "another-brio", "lfp-base");
        Files.delete(display);
        install("brio.lfp");
        Path extra = Files.writeString(brio.resolve("keep.txt"), "already installed");
        install("brio.lfp");
        assert Files.readString(extra).equals("already installed");
        Files.writeString(display, "bad-brio");
        install("brio.lfp");
        ready("libfixture.so", "lfp-brio", "lfp-base");
        assert provider.install(host, uri("card.lfp")).getId() == card.getId();
        assert reload().getPlayCount() == 3;
    }

    // Release the UI callback only after the real Job has finished validation on its worker.
    private static void interruptedResume() throws Exception {
        Files.delete(ref("base-lib"));
        card.launch(host, false);
        missing(BASE);
        DialogFragment dialog = host.getSupportFragmentManager().current;
        dialog.picked = uri("base.lfp");
        MutableLiveData.events.clear();
        ((GameMenuDialog) dialog.requireDialog()).install.run();
        Runnable progress = MutableLiveData.events.poll(5, TimeUnit.SECONDS);
        Runnable finished = MutableLiveData.events.poll(5, TimeUnit.SECONDS);
        assert progress != null && finished != null && card.missingSystemFile(host) == null;
        Files.delete(ref("rootfs"));
        progress.run();
        finished.run();
        assert host.getSupportFragmentManager().current == null;
        assert android.util.Log.cancelled == 1 && host.starts == 4 && reload().getPlayCount() == 3;
        missing(ROOT);
        install("root.lfp");
        ready("libfixture.so", "lfp-brio", "lfp-base");
    }

    private static void damage() throws Exception {
        Path root = ref("rootfs");
        String digest = Files.readString(root).trim();
        Files.delete(root);
        missing(ROOT);
        for (String invalid : new String[]{"", "../" + digest, "0".repeat(64), "x".repeat(64),
                digest + "\0", digest + "\n\n", digest + " ".repeat(4096)}) {
            Files.writeString(root, invalid);
            missing(ROOT);
        }
        Files.writeString(root, digest + "\r\n");
        ready("libfixture.so", "lfp-brio", "lfp-base");
        Files.writeString(root, digest);
        ready("libfixture.so", "lfp-brio", "lfp-base");
        Files.delete(root);
        Files.createDirectory(root);
        missing(ROOT);
        Files.delete(root);
        Files.writeString(root, digest);
        Path moved = Files.move(root, Path.of("saved-ref"));
        Files.createSymbolicLink(root, moved.toAbsolutePath());
        missing(ROOT);
        install("root.lfp");
        assert Files.readString(moved).equals(digest) && !Files.isSymbolicLink(root);
        Path libc = version("rootfs").resolve("firmware").resolve(LIBC);
        Files.delete(libc);
        Files.createSymbolicLink(libc, save);
        missing(ROOT);
        install("root.lfp");
        Path lib = version("base-lib").resolve("firmware").resolve(LIB);
        Files.delete(lib);
        missing(BASE);
        Files.createDirectory(lib);
        missing(BASE);
        Files.delete(lib);
        Files.createSymbolicLink(lib, save);
        missing(BASE);
        install("base.lfp");
        Files.writeString(lib, "");
        missing(BASE);
        install("base.lfp");

        for (Path path : new Path[]{version("base-Brio").resolve("firmware/os/Base/Brio/lib"),
                version("base-Brio").resolve("firmware"), version("base-Brio")}) {
            Path old = Files.move(path, Files.createTempDirectory(Path.of("."), "old-").resolve("copy"));
            Files.createSymbolicLink(path, old.toAbsolutePath());
            missing(BRIO);
            install("brio.lfp");
            assert Files.isDirectory(old);
        }
        Path components = system.resolve("components");
        Path original = Files.move(components, Path.of("saved-components"));
        Files.createSymbolicLink(components, original.toAbsolutePath());
        missing(ROOT, BRIO, BASE);
        reject("root.lfp");
        Files.delete(components);
        Files.move(original, components);
        ready("libfixture.so", "lfp-brio", "lfp-base");

        // An unusable ref destination must leave the previous component on disk.
        Path display = version("base-Brio").resolve("firmware").resolve(DISPLAY);
        Path brio = ref("base-Brio");
        Path saved = Files.move(brio, Path.of("saved-brio"));
        Files.createDirectory(brio);
        Files.writeString(display, "old");
        reject("brio.lfp");
        assert Files.readString(display).equals("old");
        Files.delete(brio);
        Files.move(saved, brio);
        install("brio.lfp");
        ready("libfixture.so", "lfp-brio", "lfp-base");
        try (var files = Files.list(components)) {
            assert files.noneMatch(p -> p.getFileName().toString().startsWith("."));
        }
    }

    private static void combined() throws Exception {
        Path earlierSave = save;
        host.root = Path.of("new-volume").toFile();
        assert card.missingSystemFile(host).contains(ROOT) && !host.root.exists();
        library("combined");
        reject("partial.zip");
        missing(ROOT, BRIO, BASE);
        install("full.zip");
        reject("partial.zip");
        ready("zip-root", "zip-brio", "zip-base");
        install("os.img");
        ready("zip-root", "partition-brio", "partition-base");
        install("brio.lfp");
        install("fonts.lfp");
        install("avatar.lfp");
        ready("zip-root", "lfp-brio", "partition-base");
        Files.writeString(ref("base-Brio"), "invalid");
        missing(BRIO);
        install("brio.lfp");
        Files.delete(version("os").resolve("firmware").resolve(LIB));
        missing(BASE);
        install("base.lfp");
        ready("zip-root", "lfp-brio", "lfp-base");
        install("root.lfp");
        Files.writeString(ref("firmware"), "invalid");
        Files.writeString(ref("os"), "invalid");
        Files.writeString(ref("avatar-Unused"), "invalid");
        Files.copy(ref("firmware"), ref("unrelated"));
        ready("libfixture.so", "lfp-brio", "lfp-base");
        assert Files.readString(earlierSave).equals("saved-separate");
    }

    private static void partition() throws IOException {
        library("partition");
        install("os.img");
        missing(ROOT);
        install("root.lfp");
        ready("libfixture.so", "partition-brio", "partition-base");
        Files.copy(ref("rootfs"), ref("os"), StandardCopyOption.REPLACE_EXISTING);
        missing(BRIO, BASE);
        install("os.img");
        Files.delete(version("os").resolve("firmware").resolve(DISPLAY));
        missing(BRIO);
        install("os.img");
        ready("libfixture.so", "partition-brio", "partition-base");
    }

    public static void main(String[] args) throws Exception {
        try {
            setup();
            interruptedResume();
            damage();
            combined();
            partition();
            System.out.println("Didj setup passed, " + blocked + " blocked selections and " + ready + " ready selections");
        } finally {
            DialogFragment dialog = host.getSupportFragmentManager().current;
            if (dialog != null) dialog.dismiss();
        }
    }
}
