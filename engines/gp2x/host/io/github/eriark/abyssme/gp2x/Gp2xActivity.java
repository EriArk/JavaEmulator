// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.R;

import android.os.Bundle;
import android.view.MotionEvent;
import android.util.SparseIntArray;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.input.ControllerMotion;
import ru.playsoftware.j2meloader.input.ControllerZones;
import android.widget.ProgressBar;
import android.widget.Toast;
import android.view.Gravity;
import android.widget.FrameLayout;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.handheld.LibretroKeys;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import ru.playsoftware.j2meloader.storage.StorageActivity;
import java.io.*;
import java.util.Properties;

public final class Gp2xActivity extends HandheldActivity {
    private Gp2xPlayer session;
    private GameMenuDialog cardDialog;
    private int mask;
    private boolean caanoo, touchscreen, phone, terminal;
    private boolean pdk, ezx, magx;
    private Properties magxKeys;
    private boolean paused;
    private ProgressBar bootProgress;
    private int panelWidth = 320;
    private String machineName;
    private android.util.AtomicFile directionSetting;
    private boolean alternateDirections;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        String requested = getIntent().getStringExtra("artworkEngine");
        magx = "motomagx".equals(requested);
        ezx = "motoezx".equals(requested);
        caanoo = "caanoo".equals(requested);
        terminal = "sailfish".equals(requested);
        pdk = "webos".equals(requested);
        phone = LinuxPhoneLibrary.handset(requested);
        if (phone) panelWidth = LinuxPhoneLibrary.panelWidth(requested);
        touchscreen = phone || caanoo || "wiz".equals(requested);
        String engine = touchscreen ? requested : "gp2x";
        final boolean portable = BuildConfig.GP2X_PORTABLE;
        if (portable && phone && !Gp2xPhones.supports(engine, BuildConfig.LINUX_PHONE_PROBE,
                BuildConfig.MOTOEZX_PROBE, BuildConfig.MOTOMAGX_PROBE)) {
            fail("This phone is unavailable in this build");
            return;
        }
        machineName = magx ? "Motorola MotoMAGX" : ezx ? "Motorola MotoEZX" : pdk ? "Palm webOS" : terminal ? "Sailfish OS" : phone ? ("maemo".equals(engine) ? "Maemo 5" : "MeeGo Harmattan") : caanoo ? "Caanoo" : touchscreen ? "GP2X Wiz" : "GP2X";
        FrameLayout loading=new FrameLayout(this);
        ProgressBar spinner=new ProgressBar(this);
        spinner.setContentDescription("Starting " + machineName);
        loading.addView(spinner,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        setContentView(loading);
        String id=getIntent().getStringExtra("installed");
        try {
            Gp2xLibrary library=magx ? new MotoMagxLibrary() : ezx ? new MotoEzxLibrary() : pdk ? new Gp2xLibrary("webos") : terminal ? new SailfishLibrary() : phone ? ("maemo".equals(engine) ? new LinuxPhoneLibrary() : new LinuxPhoneLibrary.Harmattan()) : caanoo ? new CaanooLibrary() : touchscreen ? new WizLibrary() : new Gp2xLibrary();
            File dir=library.installed(this,id);
            Properties meta=library.metadata(dir);
            meta.setProperty("machine", engine);
            if (terminal && "qt".equals(meta.getProperty("runtime"))) terminal = false;
            if (magx) magxKeys = meta;
            prepareSession(new File(Config.getConfigsDir(),engine+"-"+id));
            if (pdk) usePlatformControls("webos-pdk");
            File saves=new File(StoragePaths.library(this),engine+"/data/"+id);
            if (terminal || pdk) {
                directionSetting = new android.util.AtomicFile(new File(saves,"direction-keys"));
                String launcher = meta.getProperty("entry","").split("\n")[0];
                alternateDirections = pdk ? launcher.startsWith("org.webosinternals.appcat.supertux/")
                        || launcher.startsWith("org.webosinternals.supertux/") : new File(launcher).getName().equals("nethack");
                try (InputStream in = directionSetting.openRead()) { alternateDirections = in.read() == 1; }
                catch (FileNotFoundException ignored) {}
            }
            startPlayer(dir, meta, saves, spinner, null);
        } catch (IOException e) { fail(e.getMessage()); }
    }

    private void startPlayer(File dir, Properties meta, File saves, ProgressBar spinner, byte[] confirmedEmpty) {
        spinner.setVisibility(android.view.View.VISIBLE);
        new Thread(()->{
            try {
                File card=new File(dir,(ezx || magx) ? "payload.zip" : pdk ? "game.ipk" : "card.pkg");
                Gp2xPlayer started;
                if (!BuildConfig.GP2X_PORTABLE) started = new Gp2xSession(this,card,meta,saves);
                else if (phone) started = Gp2xPhones.open(getCacheDir(),card,meta,saves);
                else started = new Gp2xPortable(getCacheDir(),card,meta,saves,confirmedEmpty);
                runOnUiThread(()->{
                    if (isDestroyed() || isFinishing()) { started.close(); return; }
                    session=started;
                    sessionStarted(meta.getProperty("title"));
                    if (phone) {
                        bootProgress = new ProgressBar(this);
                        bootProgress.setContentDescription("Starting " + machineName);
                        FrameLayout content = findViewById(android.R.id.content);
                        content.addView(bootProgress,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
                    }
                });
                // The guest receives a parent-death signal when its launching thread exits.
                started.awaitExit();
            } catch (IOException e) {
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing()) return;
                    if (!phone && confirmedEmpty == null && e instanceof Gp2xLegacySaves.EmptyCard) {
                        byte[] digest = ((Gp2xLegacySaves.EmptyCard)e).digest;
                        showCardDialog(spinner, () -> startPlayer(dir, meta, saves, spinner, digest));
                    } else if (e instanceof Gp2xLegacyJournal.Unverified) {
                        android.util.Log.w("AbyssGP2X", e.getMessage());
                        showCardDialog(spinner, null);
                    } else fail(e.getMessage());
                });
            }
        }, "Starting GP2X").start();
    }

    private void showCardDialog(ProgressBar spinner, Runnable startFresh) {
        spinner.setVisibility(android.view.View.INVISIBLE);
        GameMenuDialog dialog = new GameMenuDialog(this, machineName);
        cardDialog = dialog;
        dialog.setOnDismissListener(ignored -> {
            if (cardDialog != dialog) return;
            cardDialog = null;
            if (!isDestroyed() && !isFinishing()) finish();
        });
        dialog.show();
        dialog.page(getString(startFresh == null ? R.string.gamepark_card_title : R.string.gamepark_empty_title));
        dialog.message(getString(startFresh == null ? R.string.gamepark_journal_failed : R.string.gamepark_empty_detail));
        dialog.action(getString(R.string.system_back_library), android.R.drawable.ic_menu_revert, dialog::dismiss);
        if (startFresh == null) return;
        dialog.action(getString(R.string.gamepark_start_new), android.R.drawable.ic_media_play, () -> {
            if (cardDialog != dialog || !dialog.isShowing() || isDestroyed() || isFinishing()) return;
            cardDialog = null;
            dialog.dismiss();
            startFresh.run();
        });
    }

    @Override public void onDestroy() {
        if (cardDialog != null) {
            cardDialog.setOnDismissListener(null);
            cardDialog.dismiss();
            cardDialog = null;
        }
        super.onDestroy();
    }

    @Override protected boolean usesStylus() { return touchscreen && !terminal && !magx; }
    @Override protected void stylus(float x, float y, boolean down) {
        if (session != null && touchscreen) session.touch((int)x, (int)y, down);
    }
    @Override protected void controllerMotion(ControllerInput input, MotionEvent event, ProfileModel settings) {
        if (!caanoo) { super.controllerMotion(input, event, settings); return; }
        if (event.getActionMasked() != MotionEvent.ACTION_MOVE) return;
        SparseIntArray overrides = settings.getActiveKeyMappings();
        boolean analog = settings.controllerTouchZones == null ||
                !settings.controllerTouchZones.containsKey(ControllerZones.LEFT_STICK);
        for (int i = 0; analog && overrides != null && i < 8; i++)
            analog = overrides.indexOfKey(ControllerInput.STICK_UP - i) < 0;
        ControllerMotion.Sticks sticks = ControllerMotion.sticks(event);
        ControllerMotion.updateButtons(input, event, sticks, analog, false);
        physicalAxes(analog ? sticks.leftX : 0, analog ? sticks.leftY : 0, 0, 0);
    }
    @Override protected void guestAxes(float lx, float ly, float rx, float ry) { if (caanoo && session != null) session.axes(lx, ly); }
    @Override protected int width() { return panelWidth; }
    @Override protected int height() { return magx ? 240 : ezx ? 320 : phone ? 480 : 240; }
    @Override protected int artworkWarmupFrames() { return phone ? 2 : 300; }
    @Override protected boolean supportsFastForward() { return false; }
    @Override protected void setSpeed(int speed) {}
    @Override protected boolean frame(int[] pixels) { boolean fresh = session!=null && session.frame(pixels);
        if (fresh && bootProgress != null) {
            ProgressBar ready = bootProgress;
            bootProgress = null;
            ready.post(() -> {
                if (ready.getParent() instanceof android.view.ViewGroup)
                    ((android.view.ViewGroup)ready.getParent()).removeView(ready);
            });
        }
        return fresh; }
    @Override protected boolean exited() { return session!=null && session.exited(); }
    @Override protected String error() { return session==null ? null : session.failure; }
    @Override protected void pauseCore(boolean paused) { this.paused = paused; if (session!=null) session.pause(paused); }
    @Override protected void stopCore() { if (session!=null) { session.close(); session=null; } }
    @Override protected ControllerInput.Sink keys() {
        if (phone) return new LinuxPhoneKeys(this::sendPhoneKey, magxKeys);
        return new LibretroKeys() {
            final int[] bits=Gp2xPlayer.PAD;
            @Override protected void button(int id,boolean down) {
                if (bits[id]<0) return;
                int bit=1<<bits[id];
                mask=down ? mask|bit : mask&~bit;
                int guest=mask;
                if ((mask&5)==5) guest|=1<<1;
                if ((mask&20)==20) guest|=1<<3;
                if ((mask&80)==80) guest|=1<<5;
                if ((mask&65)==65) guest|=1<<7;
                if (session!=null) session.buttons(guest);
            }
        };
    }
    private void sendPhoneKey(int symbol, boolean down) {
        if (alternateDirections) {
            switch (symbol) {
                case 273: symbol = pdk ? 'g' : 'k'; break;
                case 274: symbol = pdk ? 'f' : 'j'; break;
                case 275: symbol = pdk ? 'v' : 'l'; break;
                case 276: symbol = pdk ? 't' : 'h'; break;
            }
        }
        if (session != null) session.buttons(0x20000000 | (down ? 1 << 24 : 0) | symbol);
    }
    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        if (phone && session != null && !paused && LinuxPhoneKeys.physical(event,this::sendPhoneKey)) return true;
        return super.dispatchKeyEvent(event);
    }
    @Override protected void more(GameMenuDialog menu) {
        menu.page(machineName);
        if (phone) menu.action("Type on handset",android.R.drawable.ic_menu_edit,()->{
            menu.dismiss();
            android.widget.EditText text = new android.widget.EditText(this);
            text.setSingleLine();
            new android.app.AlertDialog.Builder(this).setTitle("Handset keyboard").setView(text)
                    .setNegativeButton(android.R.string.cancel,null).setPositiveButton("Type",(d,w)->{
                        for (char ch : text.getText().toString().toCharArray()) {
                            sendPhoneKey(ch,true); sendPhoneKey(ch,false);
                        }
                    }).show();
        });
        if (terminal || pdk) menu.choice("Direction keys", pdk
                ? new String[]{"Arrow keys", "Palm landscape (G F T V)"}
                : new String[]{"Terminal arrows","Roguelike (H J K L)"},
                alternateDirections ? 1 : 0, selected -> {
                    FileOutputStream out = null;
                    try {
                        out = directionSetting.startWrite();
                        out.write(selected);
                        directionSetting.finishWrite(out);
                        alternateDirections = selected == 1;
                    } catch (IOException e) {
                        directionSetting.failWrite(out);
                        Toast.makeText(this,"Could not save direction keys",Toast.LENGTH_LONG).show();
                    }
                });
        menu.action("Save state",android.R.drawable.ic_menu_save,()->checkpoint(menu,true));
        menu.action("Load state",android.R.drawable.ic_menu_revert,()->checkpoint(menu,false));
    }
    private void checkpoint(GameMenuDialog menu,boolean save) {
        if (session==null) return;
        session.checkpoint(save,message->runOnUiThread(()->{
            if (isFinishing() || isDestroyed()) return;
            if (message==null) menu.dismiss();
            Toast.makeText(this,message==null ? (save?"State saved":"State loaded") : message,Toast.LENGTH_LONG).show();
        }));
    }
}
