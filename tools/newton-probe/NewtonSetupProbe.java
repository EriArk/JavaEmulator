// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.newton;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentActivity;
import androidx.lifecycle.MutableLiveData;
import java.io.IOException;
import java.nio.file.*;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary.Item;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.input.GameMenuDialog;

public final class NewtonSetupProbe {
    private static final FragmentActivity host = new FragmentActivity();
    private static final SharedPreferences prefs = host.getSharedPreferences("newton", 0);
    private static ExternalLibrary.PackageProvider provider;
    private static final Path root = Path.of("library").toAbsolutePath();
    private static final Path firmware = root.resolve("newton/firmware");
    private static Item card;
    private static Path a, b;
    private static NewtonActivity player;
    private static int missing, ready;

    private static Uri uri(String input) {
        return Uri.fromFile(Path.of(input).toAbsolutePath().toFile());
    }

    private static String hash(Path image) {
        return image.getFileName().toString().substring(0, 64);
    }

    private static Path data(Path image) {
        return root.resolve("newton/data").resolve(card.getSourceHash()).resolve(image.getFileName());
    }

    private static Item reload() throws IOException {
        var items = ExternalLibrary.read(host);
        assert items.size() == 2;
        for (var row : items) {
            Item item = (Item) row;
            if (item.getId() != card.getId()) continue;
            assert item.getPath().equals(card.getPath()) && item.getSourceHash().equals(card.getSourceHash());
            assert item.getTitle().equals("Renamed") && item.isFavorite();
            return item;
        }
        throw new AssertionError("Card disappeared");
    }

    private static DialogFragment dialog() { return host.getSupportFragmentManager().current; }
    private static GameMenuDialog menu() { return (GameMenuDialog) dialog().requireDialog(); }

    private static Runnable event() throws InterruptedException {
        // The shared thermal wrapper can suspend both the worker and the test for minutes.
        Runnable task = MutableLiveData.events.poll(5, TimeUnit.MINUTES);
        if (task == null) throw new AssertionError("No callback");
        return task;
    }

    private static void pick(String file, boolean removeBeforeResume) throws Exception {
        dialog().picked = uri(file);
        menu().install.run();
        Runnable progress = event(), finished = event();
        if (removeBeforeResume) {
            assert card.missingSystemFile(host) == null;
            Files.delete(a);
        }
        progress.run();
        finished.run();
    }

    private static void blocked() throws IOException {
        String hint = card.missingSystemFile(host);
        assert hint != null && hint.contains("Newton OS") && hint.contains("8 MiB") && hint.contains("ZIP");
        assert hint.equals(reload().missingSystemFile(host)) && NewtonLibrary.selected(host) == null;
        if (dialog() != null) assert menu().messages.contains(hint) && menu().install != null;
        int starts = host.starts;
        try {
            card.launchTrial(host);
            throw new AssertionError("Unprepared trial");
        } catch (IllegalStateException expected) {
            assert host.starts == starts;
        }
        missing++;
    }

    // A null expectation means the player must ask which installed image to use.
    private static void available(Path expected) throws IOException {
        assert card.missingSystemFile(host) == null && reload().missingSystemFile(host) == null;
        var selected = NewtonLibrary.selected(host);
        assert expected == null ? selected == null : expected.toFile().equals(selected);
        ready++;
    }

    private static void reject(String input) throws IOException {
        String current = prefs.getString("rom", "");
        try {
            provider.installSystemFile(host, uri(input), null);
            throw new AssertionError("Accepted " + input);
        } catch (IOException expected) {
            assert current.equals(prefs.getString("rom", ""));
        }
    }

    private static void setup() throws Exception {
        host.root = Files.createDirectory(root).toFile();
        provider = ExternalLibrary.packageProvider(48);
        card = provider.install(host, uri("games.zip"));
        assert card.platformId() == 48 && card.getTitle().equals("First");
        card.rename("Renamed");
        card.favorite();
        a = firmware.resolve(SourceIdentity.sha256(Path.of("a.bin").toFile()) + ".rom");
        b = firmware.resolve(SourceIdentity.sha256(Path.of("b.bin").toFile()) + ".rom");
        Files.createDirectories(data(a));
        Files.writeString(data(a).resolve("session.state"), "existing session");
        Files.writeString(data(a).resolve("internal.flash"), "existing flash");
        card.launch(host, true);
        assert host.starts == 1 && dialog() == null && reload().getPlayCount() == 0;
        card.launch(host, false);
        blocked();
        assert menu().messages.contains("Renamed");
        menu().install.run(); // Empty document result.
        blocked();
        menu().back.run();
        assert dialog() == null && host.starts == 1 && reload().getPlayCount() == 0;
        assert Files.notExists(firmware);
        card.launch(host, false);
        pick("short.bin", false);
        blocked();
        assert !prefs.contains("rom") && host.starts == 1;
        pick("a.bin", true);
        assert android.util.Log.cancelled == 1 && dialog() == null;
        assert host.starts == 1 && reload().getPlayCount() == 0;
        card.launch(host, false);
        blocked();
        pick("collection.ZIP", false);
        assert host.starts == 2 && reload().getPlayCount() == 1 && dialog() == null;
        assert host.intent.target.equals(NewtonActivity.class.getName());
        assert host.intent.getStringExtra("installed").equals(card.getSourceHash());
        assert host.intent.extras.get("settings_trial").equals(false);
        assert prefs.getString("rom", "").equals(hash(a));
        assert Files.notExists(b) && firmware.toFile().list().length == 1;
        available(a);
        for (String bad : new String[]{"long.bin", "header.bin", "games.zip", "damaged.zip"})
            reject(bad);
        assert firmware.toFile().list().length == 1 && host.getCacheDir().list().length == 0;
        card.launchTrial(host);
        assert host.starts == 3 && reload().getPlayCount() == 2 && host.intent.extras.get("settings_trial").equals(true);
        card.launch(host, false);
        assert host.starts == 4 && dialog() == null && reload().getPlayCount() == 3;
    }

    private static void start(Bundle state) {
        AlertDialog.shown = null;
        player = new NewtonActivity();
        player.root = host.root;
        player.intent = host.intent;
        player.onCreate(state);
        assert player.config.getName().equals("newton-" + card.getSourceHash());
    }

    private static void opened(Path image) throws Exception {
        event().run();
        assert player.started && NewtonGuest.image.equals(image.toString());
        assert Path.of(NewtonGuest.data).equals(data(image)) && Files.isDirectory(data(image));
        assert Path.of(NewtonGuest.game).equals(root.resolve("newton/packages").resolve(card.getSourceHash())
                .resolve("game.pkg"));
    }

    private static void more() {
        GameMenuDialog actions = new GameMenuDialog();
        player.more(actions);
        actions.firmware.run();
    }

    private static void choose(Path image, String label) throws Exception {
        var picker = AlertDialog.shown;
        int index = Arrays.asList(picker.labels).indexOf(label + " · " + hash(image).substring(0, 12));
        assert index >= 0;
        picker.items.click(null, index);
        event().run();
    }

    private static void reselect() throws Exception {
        start(null);
        opened(a);
        more();
        AlertDialog.shown.negative.click(null, 0);
        assert !player.finished && player.recreations == 0;
        more();
        AlertDialog.shown.positive.click(null, 0);
        assert player.request == 31;
        player.onActivityResult(31, 0, null);
        assert !player.finished && player.recreations == 0;
        more();
        AlertDialog.shown.positive.click(null, 0);
        Intent result = new Intent();
        result.data = uri("b.bin");
        player.onActivityResult(31, NewtonActivity.RESULT_OK, result);
        event().run();
        assert player.recreations == 1;
        player.stopCore();
        available(b);
        start(null);
        opened(b);
        Files.writeString(data(b).resolve("internal.flash"), "second flash");
        more();
        choose(a, "Session");
        assert player.recreations == 1;
        player.stopCore();
        available(a);
        prefs.remove("rom");
        available(null);
        start(null);
        assert AlertDialog.shown.labels.length == 2 && !player.started;
        AlertDialog.shown.cancel.accept(null);
        assert player.finished && !prefs.contains("rom");
        start(null);
        choose(b, "ROM");
        opened(b);
        player.stopCore();
        available(b);
        assert prefs.getString("rom", "").equals(hash(b));
        assert provider.install(host, uri("First.pkg")).getId() == card.getId();
        assert reload().getPlayCount() == 3;
    }

    private static void malformed() throws Exception {
        Files.writeString(b, "truncated");
        available(null); // A damaged explicit choice must not silently switch to another session.
        start(null);
        assert AlertDialog.shown.labels.length == 1;
        choose(a, "Session");
        opened(a);
        player.stopCore();
        Files.delete(b);
        prefs.putString("rom", hash(b));
        available(a);
        assert prefs.getString("rom", "").equals(hash(b));
        prefs.putInt("rom", 42);
        available(a);
        prefs.remove("rom");
        available(a);
        Files.move(a, root.resolve("outside.rom"));
        prefs.putString("rom", "../../outside");
        blocked();
        Files.createSymbolicLink(a, root.resolve("outside.rom"));
        blocked();
        Files.delete(a);
        Files.createDirectory(a);
        blocked();
        Files.delete(a);
        Files.copy(Path.of("header.bin"), a);
        blocked();
        Files.copy(Path.of("long.bin"), a, StandardCopyOption.REPLACE_EXISTING);
        blocked();
        Files.delete(a);
        Files.copy(Path.of("short.bin"), a);
        blocked();
        start(null);
        AlertDialog.shown.positive.click(null, 0);
        Bundle state = new Bundle();
        player.onSaveInstanceState(state);
        start(state);
        assert AlertDialog.shown == null && !player.started;
        player.onActivityResult(31, 0, null);
        assert player.finished;
        provider.installSystemFile(host, uri("a.bin"), null);
        available(a);
        // This passes the cheap Play check but must not open A's session with B's bytes.
        Files.copy(Path.of("b.bin"), a, StandardCopyOption.REPLACE_EXISTING);
        available(a);
        int before = NewtonGuest.opens;
        start(null);
        event().run();
        assert !player.started && NewtonGuest.opens == before && AlertDialog.shown.labels == null;
        AlertDialog.shown.positive.click(null, 0);
        Intent repair = new Intent();
        repair.data = uri("a.bin");
        player.onActivityResult(31, NewtonActivity.RESULT_OK, repair);
        event().run();
        opened(a);
        player.stopCore();
        Path held = Files.move(firmware, root.resolve("held"));
        Files.createSymbolicLink(firmware, held);
        blocked();
        reject("b.bin");
        Files.delete(firmware);
        Files.move(held, firmware);
        host.root = Files.createDirectory(Path.of("other")).toFile();
        assert card.missingSystemFile(host) != null && NewtonLibrary.selected(host) == null;
        try {
            NewtonLibrary.select(host, a.toFile());
            throw new AssertionError("Selection crossed libraries");
        } catch (IOException expected) {
            assert Files.notExists(host.root.toPath().resolve("newton"));
        }
        host.root = root.toFile();
        available(a);
        assert Files.readString(data(a).resolve("session.state")).equals("existing session");
        assert Files.readString(data(a).resolve("internal.flash")).equals("existing flash");
        assert Files.readString(data(b).resolve("internal.flash")).equals("second flash");
    }

    public static void main(String[] args) throws Exception {
        try {
            setup();
            reselect();
            malformed();
            assert NewtonGuest.opens == NewtonGuest.closes && MutableLiveData.events.isEmpty();
            System.out.println("Newton passed, " + missing + " blocked, " + ready
                    + " installed, " + NewtonGuest.opens + " player opens");
        } finally {
            if (dialog() != null) dialog().dismiss();
            if (player != null) player.stopCore();
            var field = NewtonActivity.class.getDeclaredField("LOADER");
            field.setAccessible(true);
            ((ExecutorService) field.get(null)).shutdown();
        }
    }
}
