// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.palm;

import static javax.microedition.lcdui.Canvas.*;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.MotionEvent;
import android.widget.Toast;
import io.github.eriark.abyssme.storage.StoragePaths;
import io.github.eriark.abyssme.zodiac.bridge.BuildConfig;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import ru.playsoftware.j2meloader.catalog.ZodiacMedia;
import ru.playsoftware.j2meloader.config.*;
import ru.playsoftware.j2meloader.handheld.*;
import ru.playsoftware.j2meloader.input.*;
import ru.playsoftware.j2meloader.storage.StorageActivity;

public final class ZodiacActivity extends HandheldActivity {
    private String id, title;
    private NativeHandheldProcess machine;
    private File game;
    private volatile boolean closed;
    private boolean launchRequested, initialized, exiting, awaitingFirmware;
    private String pendingEntry;
    private int width = 480, height = 320;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this))
            return;
        try {
            id = getIntent().getStringExtra("installed");
            game = new ZodiacLibrary().game(this, id);
            title = getIntent().getStringExtra("title");
            prepareSession(new File(Config.getConfigsDir(), "zodiac-" + id));
            if (!BuildConfig.PORTABLE && state != null && state.getBoolean("awaitingFirmware")) {
                awaitingFirmware = true;
                pendingEntry = state.getString("pendingEntry");
                return;
            }
            if (game.getName().endsWith(".zip")) {
                List<String> names = new ArrayList<>();
                try (ZipFile z = ZodiacLibrary.zip(game)) {
                    for (ZipEntry e : ZodiacMedia.games(z)) names.add(e.getName());
                }
                if (names.isEmpty())
                    throw new IOException("No Tapwave Native Application in archive");
                if (names.size() > 1) {
                    new AlertDialog.Builder(this)
                        .setTitle("Choose a Zodiac game")
                        .setItems(names.toArray(new String[0]), (d, i) -> open(names.get(i)))
                        .setOnCancelListener(d -> finish())
                        .show();
                    return;
                }
                open(names.get(0));
            } else
                open(null);
        } catch (Exception e) {
            fail(e.toString());
        }
    }

    private boolean leaving() {
        return closed || isFinishing() || isDestroyed();
    }
    private void open(String entry) {
        if (leaving() || launchRequested) return;
        if (BuildConfig.PORTABLE || ZodiacLibrary.firmware(this).isFile()
            || getPreferences(0).getBoolean("skipFirmware", false)) {
            launch(entry);
            return;
        }
        pendingEntry = entry;
        new AlertDialog.Builder(this)
            .setTitle("Zodiac firmware")
            .setMessage("Select a Zodiac ROM or the 1.1 ROM Update ZIP for system fonts and services.")
            .setPositiveButton("Choose firmware",
                (d, w) -> {
                    if (leaving()) return;
                    awaitingFirmware = true;
                    pickFirmware();
                })
            .setNeutralButton("Continue without ROM",
                (d, w) -> {
                    if (leaving()) return;
                    getPreferences(0).edit().putBoolean("skipFirmware", true).apply();
                    launch(entry);
                })
            .setNegativeButton("Cancel", (d, w) -> finish())
            .setOnCancelListener(d -> finish())
            .show();
    }
    private void pickFirmware() {
        if (leaving()) return;
        startActivityForResult(
            new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 71);
    }
    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("awaitingFirmware", awaitingFirmware);
        state.putString("pendingEntry", pendingEntry);
    }
    private void launch(String entry) {
        if (leaving() || launchRequested) return;
        launchRequested = true;
        new Thread(() -> {
            try {
                File data = new File(StoragePaths.library(this), "zodiac/data/" + id);
                ZodiacLaunch launch = new ZodiacLaunch(new File(getApplicationInfo().nativeLibraryDir),
                    new File(getCacheDir(), "zodiac/" + id), data, ZodiacLibrary.firmware(this),
                    game, entry, BuildConfig.PORTABLE);
                runOnUiThread(() -> {
                    if (!leaving())
                        start(launch.command, launch.directory);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (!leaving())
                        fail(e.toString());
                });
            }
        }, "Load Zodiac game").start();
    }
    private void start(List<String> cmd, File data) {
        machine = new NativeHandheldProcess(new NativeHandheldProcess.Listener() {
            public void ready(int w, int h) {
                if (leaving()) return;
                width = w;
                height = h;
                if (!initialized) {
                    initialized = true;
                    sessionStarted(title);
                }
            }
            public void legacy() {
                failed("This package needs a Palm OS device");
            }
            public void failed(String reason) {
                if (leaving()) return;
                stopCore();
                fail(reason);
            }
            public void finished() {
                if (!leaving()) finish();
            }
            public void saved(String error) {
                if (leaving() || !exiting) return;
                exiting = false;
                if (error != null && BuildConfig.PORTABLE) {
                    Toast.makeText(ZodiacActivity.this, error, Toast.LENGTH_LONG).show();
                } else if (error != null)
                    failed(error);
                else
                    finish();
            }
        }, BuildConfig.PORTABLE);
        machine.start(cmd, getCacheDir(), null, Collections.emptyList(), data);
    }
    @Override
    protected void more(GameMenuDialog menu) {
        if (BuildConfig.PORTABLE) return;
        menu.action("Import Zodiac firmware", android.R.drawable.ic_menu_upload, () -> {
            menu.dismiss();
            pickFirmware();
        });
    }
    @Override
    protected void onActivityResult(int request, int result, Intent value) {
        super.onActivityResult(request, result, value);
        if (request != 71 || leaving())
            return;
        if (result != RESULT_OK || value == null || value.getData() == null) {
            if (awaitingFirmware) {
                awaitingFirmware = false;
                open(pendingEntry);
            }
            return;
        }
        boolean initial = awaitingFirmware;
        android.net.Uri uri = value.getData();
        new Thread(() -> {
            String message;
            try {
                new ZodiacLibrary().installSystemFile(this, uri, "");
                if (initial) {
                    runOnUiThread(() -> {
                        if (leaving()) return;
                        awaitingFirmware = false;
                        launch(pendingEntry);
                    });
                    return;
                }
                message = "Zodiac firmware installed. Reopen the game to use it.";
            } catch (IOException e) {
                message = e.getMessage();
            }
            final String status = message;
            runOnUiThread(() -> {
                if (leaving())
                    return;
                awaitingFirmware = false;
                Toast.makeText(this, status, Toast.LENGTH_LONG).show();
                if (initial)
                    open(pendingEntry);
            });
        }, "Import Zodiac firmware").start();
    }
    @Override
    protected void configureProfile(ProfileModel p) {
        LibretroKeys.defaultMappings(p, '*', '#');
    }
    @Override
    protected int width() {
        return width;
    }
    @Override
    protected int height() {
        return height;
    }
    @Override
    protected int framebufferGeometry() {
        // The native runner can announce another LCD mode on the same connection.
        return (width << 16) | height;
    }
    @Override
    protected boolean frame(int[] pixels) {
        return machine != null && machine.frame(pixels);
    }
    @Override
    protected boolean supportsFastForward() {
        return false;
    }
    @Override
    protected void setSpeed(int percent) {}
    @Override
    protected boolean usesStylus() {
        return true;
    }
    @Override
    protected boolean directTouchFirst() {
        return true;
    }
    @Override
    protected void stylus(float x, float y, boolean down) {
        command('T', down ? Math.round(x) : -1, Math.round(y));
    }
    @Override
    protected void controllerMotion(ControllerInput input, MotionEvent event, ProfileModel settings) {
        super.controllerMotion(input, event, settings);
        ControllerMotion.Sticks sticks = ControllerMotion.sticks(event);
        int horizontal = sticks.leftX < 0 ? ControllerInput.STICK_LEFT : ControllerInput.STICK_RIGHT;
        int vertical = sticks.leftY < 0 ? ControllerInput.STICK_UP : ControllerInput.STICK_DOWN;
        physicalAxes(
            input.mapsTo(horizontal, sticks.leftX < 0 ? KEY_LEFT : KEY_RIGHT)
                ? sticks.leftX
                : 0,
            input.mapsTo(vertical, sticks.leftY < 0 ? KEY_UP : KEY_DOWN) ? sticks.leftY
                                                                         : 0, 0, 0);
    }
    @Override protected void guestAxes(float lx, float ly, float rx, float ry) {
        command('J', Math.round(lx * 32767), Math.round(ly * 32767));
    }
    private void command(char c, int a, int b) {
        if (machine != null)
            machine.command(c, a, b);
    }
    @Override
    protected ControllerInput.Sink keys() {
        return new ControllerInput.Sink() {
            public void press(int code) {
                key(code, true);
            }
            public void repeat(int code) {}
            public void release(int code) {
                key(code, false);
            }
        };
    }
    private void key(int code, boolean down) {
        int bit;
        switch (code) {
            case KEY_UP:
                bit = 0x10000;
                break;
            case KEY_DOWN:
                bit = 0x20000;
                break;
            case KEY_LEFT:
                bit = 0x40000;
                break;
            case KEY_RIGHT:
                bit = 0x80000;
                break;
            case KEY_FIRE:
                bit = 0x10000000;
                break;
            case KEY_SOFT_RIGHT:
                bit = 0x20000000;
                break;
            case KEY_SOFT_LEFT:
                bit = 0x40000000;
                break;
            case '5':
                bit = 0x80000000;
                break;
            case '*':
                bit = 0x4000000;
                break;
            case '#':
                bit = 0x8000000;
                break;
            case '7':
                bit = 0x8000;
                break;
            case '9':
                bit = 0x100000;
                break;
            case '0':
                bit = 0x800000;
                break;
            default:
                return;
        }
        command('K', bit, down ? 1 : 0);
    }
    @Override
    protected void pauseCore(boolean pause) {
        command('P', pause ? 1 : 0, 0);
    }
    @Override
    protected boolean canSaveOnExit() {
        return initialized && !exiting && !leaving();
    }
    @Override
    protected void saveAndExit() {
        if (!canSaveOnExit()) return;
        exiting = true;
        command('S', 0, 0);
    }
    @Override
    protected void stopCore() {
        closed = true;
        initialized = exiting = awaitingFirmware = false;
        if (machine != null) {
            machine.close();
            machine = null;
        }
    }
    @Override
    public void finish() {
        super.finish();
        if (!initialized && isFinishing()) stopCore();
    }
    @Override
    public void onDestroy() {
        // Pending launches and firmware pickers have no running host session yet.
        if (!initialized) stopCore();
        super.onDestroy();
    }
    @Override
    protected boolean exited() {
        return false;
    }
}
