// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import android.app.ActivityManager;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import androidx.test.platform.app.InstrumentationRegistry;
import com.android.dx.command.dexer.Main;
import java.io.*;
import java.nio.file.Files;
import java.util.UUID;
import java.util.zip.ZipFile;
import javax.microedition.shell.MicroActivity;
import org.junit.Test;
import ru.playsoftware.j2meloader.catalog.SourceHints;
import ru.playsoftware.j2meloader.util.Constants;
import ru.playsoftware.j2meloader.util.FileUtils;
import static org.junit.Assert.*;
import static org.junit.Assume.*;

/** Permitted local game only; disposable conversion, profile and saves, one VM per invocation. */
public class ProvidedJavaSweepTest {
    @Test public void observeProvidedGame() throws Exception {
        Bundle args = InstrumentationRegistry.getArguments(); assumeTrue(args.containsKey("javaGame"));
        Instrumentation i = InstrumentationRegistry.getInstrumentation(); Context context = i.getTargetContext();
        assertEquals("Do not interrupt another Java game", 0, pid(context));
        String name = args.getString("javaGame"); assertEquals(new File(name).getName(), name);
        File source = new File(context.getExternalFilesDir(null), "sweep/java/" + name); assertTrue(source.isFile());
        String id = "sweep-" + UUID.randomUUID();
        File game = new File(Config.getAppDir(), id), profileDir = new File(Config.getConfigsDir(), id);
        File saves = new File(Config.getDataDir(), id);
        File output = new File(context.getExternalFilesDir(null), "sweep/java/" + name + "-captures");
        // A failed rerun must not leave earlier final/step captures looking like fresh evidence.
        if (output.exists()) FileUtils.deleteDirectory(output);
        assertTrue(output.mkdirs());
        assertTrue(game.mkdirs()); assertTrue(profileDir.mkdirs());
        File backupWork = new File(context.getCacheDir(), "java-backup-" + UUID.randomUUID());
        File catalogFile = new File(Config.getEmulatorDir(), SharedProfiles.FILE);
        boolean sharedCheck = "true".equals(args.getString("javaSharedProfile"));
        byte[] priorCatalog = sharedCheck && catalogFile.isFile() ? Files.readAllBytes(catalogFile.toPath()) : null;
        boolean graphicsCheck=args.containsKey("javaGraphicsProfile");
        File graphicsFile=new File(Config.getEmulatorDir(),SharedProfiles.GRAPHICS_FILE);
        byte[] priorGraphics=graphicsCheck && graphicsFile.isFile()?Files.readAllBytes(graphicsFile.toPath()):null;
        try {
            try (ZipFile zip = new ZipFile(source); InputStream manifest = zip.getInputStream(zip.getEntry("META-INF/MANIFEST.MF"))) {
                Files.copy(manifest, new File(game, Config.MIDLET_MANIFEST_FILE).toPath());
            }
            Files.copy(source.toPath(), new File(game, Config.MIDLET_RES_FILE).toPath());
            SourceHints.write(game, name);
            Main.main(new String[]{"--no-optimize", "--core-library", "--output=" + new File(game, Config.MIDLET_DEX_FILE), source.getPath()});
            assertTrue(new File(game, Config.MIDLET_DEX_FILE).isFile());
            ProfileModel profile = new ProfileModel(profileDir);
            CompatibilityProfileTester.run(context, game, profile, (p, message) -> {});
            String expectedScreen = args.getString("javaExpectedScreen");
            if (expectedScreen != null) {
                assertEquals("Fresh canvas", expectedScreen, profile.screenWidth + "x" + profile.screenHeight);
            }
            if (args.containsKey("javaWidth")) {
                profile.screenWidth = Integer.parseInt(args.getString("javaWidth"));
                profile.screenHeight = Integer.parseInt(args.getString("javaHeight"));
            }
            profile.showKeyboard = false; profile.touchInput = true;
            if (args.containsKey("javaTouchVisibility")) {
                profile.touchVisibility = Integer.parseInt(args.getString("javaTouchVisibility"));
                profile.touchLayout = 0;
                profile.touchKeypadOverlay = false;
                profile.graphicsMode = Integer.parseInt(args.getString("javaRenderer", "1"));
                profile.orientation = 1;
                profile.screenScaleType = 1;
                profile.screenScaleRatio = 100;
                profile.screenGravity = 2;
            }
            if (sharedCheck) {
                SharedProfiles.Catalog catalog = SharedProfiles.read(catalogFile.getParentFile());
                ProfileModel base = new ProfileModel(); base.touchLayout = 1; base.touchVisibility = 1;
                base.extraTouchButtons = new java.util.ArrayList<>();
                for (int k = 0; k < 2; k++) {
                    ru.playsoftware.j2meloader.input.ExtraTouchButton b = new ru.playsoftware.j2meloader.input.ExtraTouchButton();
                    b.code = k == 0 ? -5 : -4; b.label = k == 0 ? "GO" : "RIGHT";
                    b.portrait.x = b.landscape.x = .35f + k * .3f;
                    b.portrait.y = b.landscape.y = .18f;
                    base.extraTouchButtons.add(b);
                }
                if ("true".equals(args.getString("javaLegacyKeypad"))) {
                    ru.playsoftware.j2meloader.input.LegacyKeypadEditor.select(base);
                    base.legacyKeypad.alpha = 200;
                }
                if (args.containsKey("javaButtonStyle")) {
                    base.minimalTouchStyle = "minimal".equals(args.getString("javaButtonStyle"));
                    base.touchTheme = Integer.parseInt(args.getString("javaTouchPalette", "1"));
                    base.touchLayout = Integer.parseInt(args.getString("javaTouchLayout", "3"));
                    base.compactGameBar = base.touchLayout == ru.playsoftware.j2meloader.input.TouchDeck.SPLIT;
                    base.dockGameBar = Boolean.parseBoolean(args.getString("javaDockBar", "false"));
                    if (args.containsKey("javaRenderer")) profile.graphicsMode = Integer.parseInt(args.getString("javaRenderer"));
                    profile.orientation = Integer.parseInt(args.getString("javaOrientation", "2"));
                }
                SharedProfiles.Entry entry = SharedProfiles.create(catalog, id, SharedProfiles.values(base));
                SharedProfiles.write(catalogFile.getParentFile(), catalog);
                SharedProfiles.assign(profile, entry.id, catalog); SharedProfiles.clear(profile, null, catalog);
                profile.touchSize = 110; // Explicit game exception must survive a linked base edit.
            }
            if(graphicsCheck) {
                SharedProfiles.Catalog images=SharedProfiles.GRAPHICS.read(graphicsFile.getParentFile());
                ProfileModel image=new ProfileModel();ImagePresets.apply(image,Integer.parseInt(args.getString("javaGraphicsProfile")),true);
                image.screenScaleType=3;image.screenScaleRatio=100;image.screenGravity=2;image.orientation=2;
                SharedProfiles.Entry entry=SharedProfiles.GRAPHICS.create(images,id,SharedProfiles.GRAPHICS.values(image));
                SharedProfiles.GRAPHICS.write(graphicsFile.getParentFile(),images);
                SharedProfiles.GRAPHICS.assign(profile,entry.id,images);SharedProfiles.GRAPHICS.clear(profile,null,images);
                profile.graphicsMode=1;profile.shader=null;
            }
            assertTrue(ProfilesManager.saveConfig(profile));
            if (expectedScreen != null) {
                ProfileModel saved = ProfilesManager.loadConfig(profileDir);
                assertNotNull(saved);
                CompatibilityProfileTester.run(context, game, saved, (p, message) -> {});
                ProfileModel checked = ProfilesManager.loadConfig(profileDir);
                assertNotNull(checked);
                assertEquals("Detected canvas after recheck", expectedScreen,
                        checked.detectedScreenWidth + "x" + checked.detectedScreenHeight);
                assertEquals("Saved width after recheck", profile.screenWidth, checked.screenWidth);
                assertEquals("Saved height after recheck", profile.screenHeight, checked.screenHeight);
                profile = checked;
            }
            Bundle status = new Bundle(); status.putString("stream", name + " size=" + profile.screenWidth + "x" + profile.screenHeight
                    + " profile=" + profile.compatibilityProfile + " reasons=" + profile.compatibilityReasons + "\n"); i.sendStatus(0, status);
            context.startActivity(new Intent(context, MicroActivity.class).setData(Uri.parse(game.getPath()))
                    .putExtra(Constants.KEY_MIDLET_NAME, name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            SystemClock.sleep(10000);
            capture(i, output, "startup");
            actions(i, output, args.getString("javaActions", ""), "step-");
            SystemClock.sleep(2000); capture(i, output, "final");
            if ("true".equals(args.getString("javaBackupRoundTrip"))) {
                int vm = pid(context); assertTrue("Game must still be running before backup", vm > 0);
                android.os.Process.killProcess(vm);
                long deadline = SystemClock.uptimeMillis() + 5000;
                while (pid(context) != 0 && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(50);
                assertEquals("Stop the fixture VM before exporting", 0, pid(context));
                if (sharedCheck) {
                    SharedProfiles.Catalog catalog = SharedProfiles.read(catalogFile.getParentFile());
                    SharedProfiles.Entry linked = SharedProfiles.find(catalog, profile.sharedProfileId);
                    assertNotNull(linked); linked.values.addProperty("touchOpacity", 65);
                    SharedProfiles.write(catalogFile.getParentFile(), catalog);
                    ProfileModel reloaded = ProfilesManager.loadConfig(profileDir);
                    if ("true".equals(args.getString("javaLegacyKeypad"))) {
                        assertTrue(reloaded.usesSharedKeypad()); assertEquals(200, reloaded.legacyKeypad.alpha);
                    }
                    assertEquals(65, reloaded.touchOpacity);
                    assertEquals(110, reloaded.touchSize);
                    assertEquals(2, reloaded.extraTouchButtons.size());
                }
                ru.playsoftware.j2meloader.applist.AppItem item =
                        new ru.playsoftware.j2meloader.applist.AppItem(id, name, "Fixture", "1");
                item.setFavorite(true); // Synthetic catalog metadata, not game progress.
                ru.playsoftware.j2meloader.catalog.ProvidedBackupRoundTrip.Restored restored =
                        ru.playsoftware.j2meloader.catalog.ProvidedBackupRoundTrip.restore(context,
                                new File(Config.getEmulatorDir()), item, backupWork,
                                new File(output, "backup.json"), !"true".equals(args.getString("javaLegacyKeypad"))
                                        && !args.containsKey("javaButtonStyle"));
                if ("true".equals(args.getString("javaLegacyKeypad"))) {
                    ProfileModel recovered = ProfilesManager.loadConfig(new File(restored.root, "configs/" + restored.id));
                    assertTrue(recovered.usesSharedKeypad()); assertEquals(200, recovered.legacyKeypad.alpha);
                }
                if (args.containsKey("javaButtonStyle")) {
                    ProfileModel recovered = ProfilesManager.loadConfig(new File(restored.root, "configs/" + restored.id));
                    assertEquals(profile.dockGameBar, recovered.dockGameBar);
                    assertEquals(profile.minimalTouchStyle, recovered.minimalTouchStyle);
                    assertEquals(profile.touchTheme, recovered.touchTheme);
                    assertEquals(profile.touchLayout, recovered.touchLayout);
                }
                // The game process resolves saves from Config's normal root. Replace only this
                // invocation's UUID fixture with the restored payload, never another library row.
                for (String dir : new String[]{"converted", "configs", "data"}) {
                    File target = new File(Config.getEmulatorDir(), dir + "/" + id);
                    FileUtils.deleteDirectory(target);
                    ru.playsoftware.j2meloader.catalog.ProvidedBackupRoundTrip.copy(
                            new File(restored.root, dir + "/" + restored.id), target);
                }
                context.startActivity(new Intent(context, MicroActivity.class).setData(Uri.parse(game.getPath()))
                        .putExtra(Constants.KEY_MIDLET_NAME, name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                SystemClock.sleep(10000);
                assertTrue("Restored Java VM must remain alive", pid(context) > 0);
                capture(i, output, "restored-startup");
                actions(i, output, args.getString("javaRelaunchActions", ""), "restored-step-");
                assertTrue("Restored Java VM must survive input", pid(context) > 0);
            }
        } finally {
            if(graphicsCheck) {
                if(priorGraphics==null)Files.deleteIfExists(graphicsFile.toPath());else Files.write(graphicsFile.toPath(),priorGraphics);
            }
            int vm = pid(context); if (vm > 0) { android.os.Process.killProcess(vm); SystemClock.sleep(500); }
            assertEquals("VM must stop before removing its private fixture", 0, pid(context));
            FileUtils.deleteDirectory(game); FileUtils.deleteDirectory(profileDir); FileUtils.deleteDirectory(saves);
            FileUtils.deleteDirectory(backupWork);
            if (sharedCheck) {
                if (priorCatalog == null) Files.deleteIfExists(catalogFile.toPath());
                else Files.write(catalogFile.toPath(), priorCatalog);
            }
        }
    }
    private static void actions(Instrumentation i, File output, String sequence, String prefix) throws IOException {
        int step = 0;
        for (String action : sequence.split(";")) {
            if (action.isEmpty()) continue;
            String[] parts = action.split(":"); long now = SystemClock.uptimeMillis();
            if (parts[0].equals("key")) {
                int key = Integer.parseInt(parts[1]);
                assertTrue("Key down must be injected", i.getUiAutomation().injectInputEvent(
                        new KeyEvent(now, now, KeyEvent.ACTION_DOWN, key, 0), true));
                SystemClock.sleep(150);
                assertTrue("Key up must be injected", i.getUiAutomation().injectInputEvent(
                        new KeyEvent(now, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, key, 0), true));
            } else if (parts[0].equals("tap")) {
                float x = Float.parseFloat(parts[1]), y = Float.parseFloat(parts[2]);
                MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0);
                MotionEvent up = MotionEvent.obtain(now, now+100, MotionEvent.ACTION_UP, x, y, 0);
                down.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
                up.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
                try {
                    assertTrue("Touch down must be injected", i.getUiAutomation().injectInputEvent(down, true));
                    SystemClock.sleep(100);
                    assertTrue("Touch up must be injected", i.getUiAutomation().injectInputEvent(up, true));
                }
                finally { down.recycle(); up.recycle(); }
            } else if (parts[0].equals("gate")) {
                // Opt-in manual gameplay window, bounded and scoped to this capture directory.
                assertTrue("Gate name must be a simple fixture name", parts[1].matches("[a-z0-9-]+"));
                int seconds = Integer.parseInt(parts[2]); assertTrue(seconds >= 1 && seconds <= 900);
                File gate = new File(output, parts[1] + ".continue");
                capture(i, output, prefix + "waiting-" + parts[1]);
                Bundle status = new Bundle(); status.putString("stream", "Waiting for fixture gate " + parts[1] + "\n");
                i.sendStatus(0, status);
                long until = SystemClock.uptimeMillis() + seconds * 1000L;
                while (!gate.isFile() && SystemClock.uptimeMillis() < until) SystemClock.sleep(100);
                assertTrue("Manual gameplay gate timed out: " + parts[1], gate.isFile());
                assertTrue(gate.delete());
            } else if (parts[0].equals("wait")) SystemClock.sleep(Math.min(15000, Integer.parseInt(parts[1])));
            else throw new IllegalArgumentException(action);
            SystemClock.sleep(1800); capture(i, output, prefix + (++step));
        }
    }
    private static int pid(Context context) {
        java.util.List<ActivityManager.RunningAppProcessInfo> processes = ((ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE)).getRunningAppProcesses();
        if (processes != null) for (ActivityManager.RunningAppProcessInfo p : processes)
            if (p.uid == android.os.Process.myUid() && p.processName.equals(context.getPackageName() + ":midlet")) return p.pid;
        return 0;
    }
    private static void capture(Instrumentation i, File output, String name) throws IOException {
        Bitmap bitmap = i.getUiAutomation().takeScreenshot(); assertNotNull(bitmap);
        try (FileOutputStream out = new FileOutputStream(new File(output, name + ".png"))) { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)); }
        finally { bitmap.recycle(); }
    }
}
