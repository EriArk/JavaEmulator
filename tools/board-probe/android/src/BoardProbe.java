// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.handheld;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Base64;
import android.util.Log;
import io.github.eriark.abyssme.espboy.EspboyActivity;
import io.github.eriark.abyssme.thumby.ThumbyColorActivity;
import io.github.eriark.abyssme.thumby.ThumbyGameActivity;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.json.JSONObject;
import ru.playsoftware.j2meloader.catalog.BoardFirmware;
import ru.playsoftware.j2meloader.util.IOUtils;
import static javax.microedition.lcdui.Canvas.KEY_FIRE;

/** Runs on the instrumentation thread. Only the Android UI thread touches WebView. */
public final class BoardProbe extends Instrumentation {
    private String suite;
    private PackagedWebActivity player;
    private final byte[] sector = new byte[4096];
    private String encoded;
    private int failures;

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        suite = arguments == null ? "all" : arguments.getString("suite", "all");
        sector[0] = 0x12;
        sector[1] = 0x34;
        encoded = Base64.encodeToString(sector, Base64.NO_WRAP);
        start();
    }

    @Override public void onStart() {
        if (!suite.matches("all|rc11|color|esp|thumby")) {
            finish(Activity.RESULT_CANCELED, stream("FAIL unknown suite"));
            return;
        }
        run("rc11", this::missingModules);
        run("color", this::color);
        run("esp", this::esp);
        run("thumby", this::thumby);
        Bundle result = stream(failures == 0 ? "PASS " + suite : "FAIL " + suite + " failures=" + failures);
        result.putInt("failures", failures);
        finish(failures == 0 ? Activity.RESULT_OK : Activity.RESULT_CANCELED, result);
    }

    private interface Check { void test() throws Exception; }

    private void run(String name, Check check) {
        if (!suite.equals("all") && !suite.equals(name)) return;
        try {
            try { check.test(); } finally { close(); }
            report("PASS " + name);
        } catch (Exception | AssertionError error) {
            failures++;
            report("FAIL " + name + " " + error);
            Log.e("BoardProbe", name, error);
        }
    }

    private Bundle stream(String message) {
        Bundle data = new Bundle();
        data.putString(REPORT_KEY_STREAMRESULT, message + "\n");
        return data;
    }

    private void report(String message) { sendStatus(1, stream(message)); }

    private static void require(boolean value, String detail) {
        if (!value) throw new AssertionError(detail);
    }

    private String id() {
        return (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "");
    }

    private File file(String path) throws IOException {
        File target = new File(getTargetContext().getFilesDir(), path);
        Files.createDirectories(target.getParentFile().toPath());
        return target;
    }

    private File fixture(String name, String path) throws IOException {
        File target = file(path);
        try (InputStream in = getTargetContext().getAssets().open("probe/" + name)) {
            Files.copy(in, target.toPath());
        }
        return target;
    }

    private File legacy(String engine, String id, int index) throws Exception {
        File storage = file(engine + "/data/" + id + "/storage.json");
        String json = new JSONObject().put("sector." + index, encoded).toString();
        Files.write(storage.toPath(), json.getBytes(StandardCharsets.UTF_8));
        return storage;
    }

    private void launch(Class<? extends PackagedWebActivity> type, String id, boolean invalid) {
        Intent intent = new Intent(getTargetContext(), type).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("installed", id).putExtra("title", "Probe").putExtra("invalid", invalid);
        player = (PackagedWebActivity) startActivitySync(intent);
        if (type != EspboyActivity.class) {
            require(player.surface != null, "Launch failed " + player.launchError);
            runOnMainSync(() -> player.setSpeed(25));
        }
    }

    private void close() throws InterruptedException {
        if (player == null) return;
        PackagedWebActivity previous = player;
        player = null;
        runOnMainSync(previous::finish);
        require(previous.destroyed.await(5, TimeUnit.SECONDS) && previous.surface == null,
                "Activity did not finish WebView teardown");
    }

    private String js(String script) throws Exception {
        ArrayBlockingQueue<String> reply = new ArrayBlockingQueue<>(1);
        runOnMainSync(() -> player.surface.evaluateJavascript(script, value -> reply.offer(String.valueOf(value))));
        String value = reply.poll(5, TimeUnit.SECONDS);
        require(value != null, "No WebView reply");
        return value;
    }

    private void expect(String label, String expression) throws Exception {
        String result = js(expression);
        require("true".equals(result), label + " returned " + result);
    }

    private void await(String label, String expression, String expectedError) throws Exception {
        long end = SystemClock.elapsedRealtime() + 15000;
        do {
            String value = js(expression);
            String error = player.error();
            if (error != null && !error.equals(expectedError)) throw new IOException(error);
            if ("true".equals(value) && (expectedError == null ? player.artworkReady() : error != null)) return;
            SystemClock.sleep(80);
        } while (SystemClock.elapsedRealtime() < end);
        throw new AssertionError(label + " timeout " + js("[document.readyState,document.hidden,typeof boardKey]")
                + " frame=" + player.artworkReady() + " error=" + player.error());
    }

    private void disposeWorker() throws Exception {
        js("window.revoked=false; const revoke=URL.revokeObjectURL.bind(URL);"
                + "URL.revokeObjectURL=u=>{revoke(u);window.revoked=true};"
                + "abyssWebActive(false);dispatchEvent(new Event('pagehide'))");
        await("worker disposal", "window.revoked===true", null);
    }

    // RC 11 (4efdc2fcdca1) tested file existence before opening just core.wasm.
    private static void oldGuard(BoardRuntime.AssetSource assets, File rom) throws IOException {
        if (rom != null && !rom.isFile()) throw new IOException("Missing ROM");
        try (InputStream ignored = assets.open(BoardRuntime.directory(rom != null) + "/core.wasm")) {
            throw new AssertionError("Expected missing core.wasm");
        } catch (FileNotFoundException missing) {
            throw new IOException("Native board runtime is unavailable in this build", missing);
        }
    }

    private void missingModules() throws Exception {
        BoardRuntime.AssetSource all = getTargetContext().getAssets()::open;
        File inert = fixture("reset.elf", "probe/" + id() + "/reset.elf");
        File game = fixture("display.bin", "probe/" + id() + "/display.bin");
        for (boolean esp : new boolean[]{false, true}) {
            String board = esp ? "ESPboy" : "Thumby Color";
            String dir = BoardRuntime.directory(esp) + "/";
            BoardRuntime.requireModule(all, esp);
            // Only these paths resolve into a deliberately empty asset namespace.
            BoardRuntime.AssetSource absent = path -> all.open(path.startsWith(dir) ? "rc11/" + path : path);
            try {
                oldGuard(absent, esp ? inert : null);
            } catch (IOException expected) {
                require(expected.getCause() instanceof FileNotFoundException
                        && "Native board runtime is unavailable in this build".equals(expected.getMessage()), expected.toString());
                report(board + " RC11 guard " + expected);
            }
            File missing = new File(inert.getParentFile(), "absent");
            if (esp) require(BoardRuntime.missingEspSystem(absent, game, missing) == null, "Wrong ROM prompt");
            for (String omit : new String[]{"both", "core.wasm", "core.js"}) {
                BoardRuntime.AssetSource source = omit.equals("both") ? absent
                        : path -> path.equals(dir + omit) ? absent.open(path) : all.open(path);
                try {
                    BoardRuntime.requireRuntime(source, esp ? missing : null);
                    throw new AssertionError(board + " accepted missing " + omit);
                } catch (IOException expected) {
                    require(expected.getMessage().contains("missing a working " + board + " firmware runtime")
                            && expected.getCause() instanceof FileNotFoundException, expected.toString());
                    if (omit.equals("both")) report(expected.getMessage());
                }
            }
        }
    }

    private static String pixel(int x, String rgba) {
        return "document.querySelector('canvas')?.getContext('2d').getImageData(" + x
                + ",0,1,1).data.join(',')==='" + rgba + "'";
    }

    private void color() throws Exception {
        String id = id();
        String card = "thumby_color/packages/" + id + "/";
        File image = fixture("input.uf2", card + "firmware.uf2");
        try (InputStream in = Files.newInputStream(image.toPath())) { BoardFirmware.checkColor(in); }
        Files.write(file(card + "card.properties").toPath(), "board=rp2350\n".getBytes(StandardCharsets.US_ASCII));
        File storage = legacy("thumby_color", id, 4095);
        File saved = new File(storage.getParentFile(), "flash/4095");
        for (boolean restart : new boolean[]{false, true}) {
            launch(ThumbyColorActivity.class, id, false);
            await("Color 0x1234", pixel(0, "16,69,165,255"), null);
            expect("legacy save removed", "localStorage.getItem('sector.4095')===null");
            require(new JSONObject(new String(Files.readAllBytes(storage.toPath()), StandardCharsets.UTF_8))
                    .length() == 0, "Old sector remains in storage.json");
            expect("reject short write", "prompt('board-sector','4095:AA==')===''");
            require(Arrays.equals(sector, Files.readAllBytes(saved.toPath())), "Sector 4095 changed");
            runOnMainSync(() -> {
                player.keys().press(KEY_FIRE);
                if (restart) player.keys().release(KEY_FIRE);
            });
            await("Color A down", pixel(1, "0,255,0,255"), null);
            if (!restart) runOnMainSync(() -> player.keys().release(KEY_FIRE));
            await("Color A up", pixel(2, "255,0,0,255"), null);
            disposeWorker();
            close();
            report(restart ? "Color reopened sector 4095, short A tap, worker disposed"
                    : "Color migrated 4096 bytes, held A down/up, worker disposed");
        }
    }

    private void esp() throws Exception {
        String id = id();
        File game = fixture("display.bin", "espboy/packages/" + id + "/program.bin");
        BoardFirmware.checkEsp(Files.readAllBytes(game.toPath()));
        File rom = file("espboy/system/esp8266.rom");
        require(!rom.exists(), "Unexpected system file in test package");
        BoardRuntime.AssetSource assets = getTargetContext().getAssets()::open;
        require("64 KiB ESP8266 silicon ROM".equals(BoardRuntime.missingEspSystem(assets, game, rom)),
                "Missing ESPboy setup prompt");
        launch(EspboyActivity.class, id, false);
        require(player.surface == null && ("Install the 64 KiB ESP8266 silicon ROM under ESPboy "
                + "\u2192 Install system files.").equals(player.launchError), "ESPboy launch " + player.launchError);
        report(player.launchError);
        close();
        File inert = fixture("reset.elf", "probe/" + id + "/reset.elf");
        require(BoardRuntime.missingEspSystem(assets, game, inert) != null, "Test ELF accepted as silicon ROM");

        File storage = legacy("esp_probe", id, 7);
        launch(EspDiagnosticActivity.class, id, true);
        await("ESP invalid image", "localStorage.getItem('sector.7')==='" + encoded + "'",
                "Error: Unsupported board image or reset vector");
        require(((EspDiagnosticActivity) player).writes == 0 && !player.artworkReady()
                && new JSONObject(new String(Files.readAllBytes(storage.toPath()), StandardCharsets.UTF_8))
                .getString("sector.7").equals(encoded), "Failed open modified legacy data");
        close();
        report("ESPboy rejected invalid image, retained sector 7");

        launch(EspDiagnosticActivity.class, id(), false);
        await("ESP four bands", "(()=>{const c=document.querySelector('canvas');"
                + "if(!c||c.width!==128||c.height!==128)return false;"
                + "const p=c.getContext('2d').getImageData(0,0,128,128).data;"
                + "return p.every((v,i)=>v===((i%4===3||i>=49152||i%4===(i>>14))?255:0))})()", null);
        disposeWorker();
        require(((EspDiagnosticActivity) player).writes == 0, "Unexpected diagnostic flash write");
        report("ESPboy diagnostic matched 16384 RGBA pixels, worker disposed");
    }

    private void thumby() throws Exception {
        String id = id();
        File zip = file("thumby/packages/" + id + "/game.zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip.toPath()))) {
            out.putNextEntry(new ZipEntry("Probe.py"));
            out.write("pass\n".getBytes(StandardCharsets.US_ASCII));
            out.closeEntry();
        }
        for (boolean restart : new boolean[]{false, true}) {
            launch(ThumbyGameActivity.class, id, false);
            String missing = "Error: Cannot open /bootrom.bin";
            await("Thumby missing boot image", "typeof thumbyKey==='function'", missing);
            if (!restart) {
                expect("Thumby write", "prompt('thumby-write','351:" + encoded + "')==='ok'");
                expect("Thumby bounds", "prompt('thumby-write','352:" + encoded + "')===''");
                expect("Thumby short write", "prompt('thumby-write','351:AA==')===''");
            } else {
                js("(async()=>{const m=await (await fetch('/game.json')).json();"
                        + "const b=new Uint8Array(await (await fetch('/disk/351')).arrayBuffer());"
                        + "window.restored=m.sectors.join(',')==='351'&&btoa(String.fromCharCode(...b))==='"
                        + encoded + "'})()");
                await("Thumby flash reopen", "window.restored===true", missing);
            }
            close();
        }
        report("Thumby missing boot image, prompt replies, sector 351 reopened");
    }
}
