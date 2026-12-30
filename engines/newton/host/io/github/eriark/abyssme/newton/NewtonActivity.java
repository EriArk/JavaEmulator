// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.newton;

import android.app.AlertDialog;
import android.content.Intent;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.widget.Toast;
import java.io.*;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import ru.playsoftware.j2meloader.storage.StorageActivity;
import static javax.microedition.lcdui.Canvas.*;

public final class NewtonActivity extends HandheldActivity {
    private static final ExecutorService LOADER = Executors.newSingleThreadExecutor();
    private final NewtonLibrary library = new NewtonLibrary();
    private final Object audioLock = new Object();
    private File pkg;
    private String id;
    private long handle;
    private volatile boolean playing;
    private Thread speaker;
    private boolean picking;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this))
            return;
        try {
            id = getIntent().getStringExtra("installed");
            pkg = library.game(this, id);
            prepareSession(new File(Config.getConfigsDir(), "newton-" + id));
            picking = state != null && state.getBoolean("picking");
            if (!picking)
                open();
        } catch (IOException | RuntimeException ex) {
            fail(ex.toString());
        }
    }
    private File data(File rom) {
        return new File(StoragePaths.library(this), "newton/data/" + id + "/" + rom.getName());
    }
    private void choose(File unavailable) {
        AlertDialog.Builder dialog = new AlertDialog.Builder(this).setTitle("Newton firmware");
        List<File> images = NewtonLibrary.installed(this, Integer.MAX_VALUE);
        if (unavailable != null && !images.isEmpty())
            images.remove(unavailable);
        if (images.isEmpty()) {
            dialog.setMessage("Choose a MessagePad 2000 or 2100 ROM, or a ZIP containing the ROM.");
        } else {
            String[] labels = new String[images.size()];
            for (int i = 0; i < images.size(); i++) {
                File rom = images.get(i);
                boolean saved = new File(data(rom), "session.state").isFile();
                labels[i] = (saved ? "Session · " : "ROM · ") + rom.getName().substring(0, 12);
            }
            dialog.setItems(labels, (d, i) -> changeRom(() -> NewtonLibrary.select(this, images.get(i))));
        }
        dialog.setPositiveButton("Choose ROM",
                (d, w) -> {
                    picking = true;
                    startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                                               .setType("*/*")
                                               .addCategory(Intent.CATEGORY_OPENABLE),
                        31);
                })
            .setNegativeButton("Cancel",
                (d, w) -> {
                    if (handle == 0)
                        finish();
                })
            .setOnCancelListener(d -> {
                if (handle == 0)
                    finish();
            })
            .show();
    }
    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("picking", picking);
    }
    @Override
    protected void onActivityResult(int req, int res, Intent intent) {
        super.onActivityResult(req, res, intent);
        if (req != 31)
            return;
        picking = false;
        Uri file = intent == null ? null : intent.getData();
        if (res != RESULT_OK || file == null) {
            if (handle == 0)
                finish();
            return;
        }
        changeRom(() -> library.installSystemFile(this, file, null));
    }
    private interface RomChange {
        void apply() throws IOException;
    }
    private void retryRom(Exception error, File unavailable) {
        runOnUiThread(() -> {
            if (!isDestroyed() && !isFinishing()) {
                Toast.makeText(this, error.getMessage(), Toast.LENGTH_LONG).show();
                choose(unavailable);
            }
        });
    }
    private void changeRom(RomChange change) {
        LOADER.execute(() -> {
            try {
                change.apply();
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing())
                        return;
                    if (handle != 0)
                        recreate();
                    else
                        open();
                });
            } catch (IOException | RuntimeException ex) {
                retryRom(ex, null);
            }
        });
    }
    private void open() {
        File rom = NewtonLibrary.selected(this);
        if (rom == null) {
            choose(null);
            return;
        }
        setContentView(new android.widget.ProgressBar(this));
        File dir = data(rom);
        LOADER.execute(() -> {
            try {
                NewtonLibrary.verify(this, rom);
            } catch (IOException | RuntimeException ex) {
                retryRom(ex, rom);
                return;
            }
            try {
                Files.createDirectories(dir.toPath());
                long machine = NewtonGuest.open(rom.getPath(), dir.getPath(), pkg.getPath());
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        NewtonGuest.close(machine);
                        return;
                    }
                    synchronized (audioLock) {
                        handle = machine;
                    }
                    sessionStarted(getIntent().getStringExtra("title"));
                    speaker = new Thread(this::playAudio, "Newton speaker");
                    speaker.start();
                });
            } catch (IOException | RuntimeException | LinkageError ex) {
                runOnUiThread(() -> fail(ex.toString()));
            }
        });
    }
    private void playAudio() {
        AudioTrack track = null;
        try {
            int size = AudioTrack.getMinBufferSize(
                22050, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
            track = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                                .setUsage(AudioAttributes.USAGE_GAME)
                                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                                .build())
                        .setAudioFormat(new AudioFormat.Builder()
                                            .setSampleRate(22050)
                                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                            .build())
                        .setBufferSizeInBytes(Math.max(size, 4096))
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build();
            short[] pcm = new short[512];
            while (!Thread.currentThread().isInterrupted()) {
                if (!playing) {
                    if (track.getPlayState() == AudioTrack.PLAYSTATE_PLAYING) {
                        track.pause();
                        track.flush();
                    }
                    Thread.sleep(10);
                    continue;
                }
                if (track.getPlayState() != AudioTrack.PLAYSTATE_PLAYING)
                    track.play();
                int count;
                synchronized (audioLock) {
                    if (handle == 0)
                        return;
                    count = NewtonGuest.audio(handle, pcm);
                }
                java.util.Arrays.fill(pcm, count, pcm.length, (short) 0);
                int offset = 0;
                while (offset < pcm.length) {
                    int n = track.write(pcm, offset, pcm.length - offset, AudioTrack.WRITE_BLOCKING);
                    if (n <= 0)
                        throw new IllegalStateException("Newton audio output failed (" + n + ")");
                    offset += n;
                }
            }
        } catch (InterruptedException end) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException ex) {
            runOnUiThread(() -> fail(ex.toString()));
        } finally {
            if (track != null)
                track.release();
        }
    }
    @Override
    protected int width() {
        return 320;
    }
    @Override
    protected int height() {
        return 480;
    }
    @Override
    protected boolean frame(int[] pixels) {
        return handle != 0 && NewtonGuest.frame(handle, pixels);
    }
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
        if (handle != 0)
            NewtonGuest.pen(handle, Math.min(319, Math.max(0, Math.round(x))),
                Math.min(479, Math.max(0, Math.round(y))), down);
    }
    private void key(int code, boolean down) {
        if (handle == 0)
            return;
        if (code == KEY_SOFT_LEFT) {
            stylus(20, 464, down);
            return;
        }
        int scan;
        switch (code) {
            case KEY_LEFT:
                scan = 123;
                break;
            case KEY_RIGHT:
                scan = 124;
                break;
            case KEY_UP:
                scan = 126;
                break;
            case KEY_DOWN:
                scan = 125;
                break;
            case KEY_FIRE:
                scan = 36;
                break;
            case KEY_SOFT_RIGHT:
                scan = 53;
                break;
            case 32:
                scan = 49;
                break;
            default:
                return;
        }
        NewtonGuest.key(handle, scan, down);
    }
    @Override
    protected ControllerInput.Sink keys() {
        return new ControllerInput.Sink() {
            public void press(int c) {
                key(c, true);
            }
            public void release(int c) {
                key(c, false);
            }
            public void repeat(int c) {}
        };
    }
    @Override
    protected void more(GameMenuDialog menu) {
        menu.action("Newton Extras", android.R.drawable.ic_menu_agenda, () -> {
            menu.dismiss();
            key(KEY_SOFT_LEFT, true);
            main.postDelayed(() -> key(KEY_SOFT_LEFT, false), 100);
        });
        menu.action("Install game package", android.R.drawable.ic_input_add, () -> {
            menu.dismiss();
            NewtonGuest.install(handle);
        });
        menu.action("Newton firmware", android.R.drawable.ic_menu_manage, () -> {
            menu.dismiss();
            choose(null);
        });
    }
    @Override
    protected void pauseCore(boolean pause) {
        if (handle != 0) {
            playing = !pause;
            NewtonGuest.run(handle, !pause);
        }
    }
    @Override
    public void onPause() {
        super.onPause();
        save();
    }
    private void save() {
        if (handle != 0)
            try {
                NewtonGuest.save(handle);
            } catch (IOException e) {
                fail(e.getMessage());
            }
    }
    @Override
    protected void stopCore() {
        if (handle == 0)
            return;
        playing = false;
        save();
        if (speaker != null)
            speaker.interrupt();
        synchronized (audioLock) {
            NewtonGuest.close(handle);
            handle = 0;
        }
        main.removeCallbacksAndMessages(null);
    }
    @Override
    protected boolean supportsFastForward() {
        return false;
    }
    @Override
    protected void setSpeed(int percent) {}
    @Override
    protected boolean exited() {
        return false;
    }
    @Override
    protected boolean autoSavesOnExit() {
        return true;
    }
}
