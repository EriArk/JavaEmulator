// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.psion;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.nio.file.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import io.github.eriark.abyssme.storage.StoragePaths;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.input.GameMenuDialog;
import ru.playsoftware.j2meloader.storage.StorageActivity;
import static javax.microedition.lcdui.Canvas.*;

public final class EpocActivity extends HandheldActivity implements EpocGuest.Listener {
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
    private static final int ROM=17;
    private String id, model, picking;
    private File sis, data, firmware;
    private EpocGuest guest;
    private boolean sessionFailed;
    private LinearLayout progress;
    private TextView message;
    private int penX, penY;
    private SharedPreferences prefs() { return getSharedPreferences("psion-epoc",MODE_PRIVATE); }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (StorageActivity.guard(this)) return;
        try {
            id=getIntent().getStringExtra("installed");
            PsionLibrary library=new PsionLibrary();
            sis=library.installer(this,id);
            data=library.disk(this,id).getParentFile();
            firmware=new File(StoragePaths.library(this),"psion/firmware");
            prepareSession(new File(Config.getConfigsDir(),"psion-"+id));
            model=prefs().getString("game-"+id,"7");
            if (state!=null) picking=state.getString("picking");
            if (picking==null) {
                if (selected(model).isFile()) startGuest();
                else chooseModel();
            }
        } catch (IOException | RuntimeException e) { fail(e.toString()); }
    }
    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b); b.putString("picking",picking);
    }
    private static String firmwareKey(String choice) { return choice.equals("5mx-gray16") ? "5mx" : choice; }
    private File selected(String choice) {
        return new File(firmware,prefs().getString("rom-"+firmwareKey(choice),"missing")+".rom");
    }
    private void chooseModel() {
        new AlertDialog.Builder(this).setTitle("Psion firmware").setItems(
            new String[]{"Series 7 · colour · 640 × 480", "Series 5mx · 16 greys · 640 × 240", "Series 5mx · firmware defaults · 640 × 240"},(d,i)->{
                String choice=i==0 ? "7" : i==1 ? "5mx-gray16" : "5mx";
                if (selected(choice).isFile()) {
                    new AlertDialog.Builder(this).setTitle("Series "+firmwareKey(choice))
                        .setItems(new String[]{"Use installed ROM","Choose another ROM"},(dialog,which)->{
                            if(which==0) use(choice); else pick(choice);
                        }).setOnCancelListener(dialog->cancelSetup()).show();
                } else pick(choice);
            }).setOnCancelListener(d->cancelSetup()).show();
    }
    private void cancelSetup() { if (guest==null || sessionFailed) finish(); }
    private void use(String choice) {
        model=choice;
        prefs().edit().putString("game-"+id,choice).apply();
        if (guest!=null) recreate(); else startGuest();
    }
    private void pick(String choice) {
        picking=choice;
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent,ROM);
    }
    @Override protected void onActivityResult(int request,int result,Intent intent) {
        super.onActivityResult(request,result,intent);
        if (request!=ROM) return;
        String choice=picking; picking=null;
        if(result!=RESULT_OK || intent==null || intent.getData()==null || choice==null) { cancelSetup(); return; }
        new Thread(()->{
            try {
                Files.createDirectories(firmware.toPath());
                File tmp=File.createTempFile(".import-", ".rom",firmware);
                try {
                    try(InputStream in=getContentResolver().openInputStream(intent.getData());
                        OutputStream out=new BufferedOutputStream(new FileOutputStream(tmp))) {
                        if(in==null) throw new IOException("Cannot read ROM");
                        byte[] block=new byte[65536]; int n; long size=0;
                        while((n=in.read(block))!=-1) {
                            size+=n;
                            if(size>16*1024*1024) throw new IOException("Expected a 16 MiB raw ROM for Series "+choice);
                            out.write(block,0,n);
                        }
                        if(size!=16*1024*1024) throw new IOException("Expected a 16 MiB raw ROM for Series "+choice);
                    }
                    try (RandomAccessFile rom=new RandomAccessFile(tmp,"r")) {
                        rom.seek(3);
                        if (rom.read()!=0xea) throw new IOException("Expected a raw Psion ARM boot ROM");
                    }
                    String hash=SourceIdentity.sha256(tmp);
                    Files.move(tmp.toPath(),new File(firmware,hash+".rom").toPath(),StandardCopyOption.ATOMIC_MOVE);
                    prefs().edit().putString("rom-"+firmwareKey(choice),hash).apply();
                } finally { tmp.delete(); }
                runOnUiThread(()->{ if (!isDestroyed() && !isFinishing()) use(choice); });
            } catch(IOException | RuntimeException e) { failed(e.toString()); }
        },"Psion firmware import").start();
    }
    private boolean color() { return "7".equals(model); }
    private void startGuest() {
        File rom=selected(model);
        guest=new EpocGuest(rom,sis,new File(data,model+"-"+rom.getName()),color(),"5mx-gray16".equals(model),this);
        sessionStarted(getIntent().getStringExtra("title"));
        progress=new LinearLayout(this);
        progress.setPadding(16,8,16,8); progress.setGravity(Gravity.CENTER);
        progress.setBackgroundColor(0xe6292929);
        progress.addView(new ProgressBar(this),40,40);
        message=new TextView(this); message.setPadding(12,0,0,0); message.setTextColor(-1);
        message.setText("Opening SIS on Series "+firmwareKey(model)+"…"); progress.addView(message);
        addContentView(progress,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        WORKER.execute(guest::run);
    }
    public void status(String text) {
        runOnUiThread(()->{
            if (isDestroyed() || isFinishing()) return;
            message.setText(text); progress.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
        });
    }
    public void failed(String reason) {
        runOnUiThread(()->{
            if (isDestroyed() || isFinishing()) return;
            sessionFailed=true;
            new AlertDialog.Builder(this).setTitle("Psion session failed").setMessage(reason)
                .setPositiveButton("Choose firmware",(dialog,which)->chooseModel())
                .setNegativeButton("Close",(dialog,which)->finish())
                .setOnCancelListener(dialog->finish()).show();
        });
    }
    @Override protected boolean frame(int[] out) { return guest!=null && guest.copy(out); }
    @Override protected int width() { return 640; }
    @Override protected int height() { return color()?480:240; }
    @Override protected boolean usesStylus() { return true; }
    @Override protected boolean directTouchFirst() { return true; }
    @Override protected void stylus(float x,float y,boolean down) {
        if (down) { penX=Math.round(x); penY=Math.round(y); }
        if (guest!=null) guest.event(2,penX,penY,down);
    }
    private void key(int code,boolean down) {
        int k;
        switch(code) {
            case KEY_LEFT: k=14; break;
            case KEY_RIGHT: k=15; break;
            case KEY_UP: k=16; break;
            case KEY_DOWN: k=17; break;
            case KEY_FIRE: k=3; break;
            case KEY_SOFT_RIGHT: k=4; break;
            case KEY_SOFT_LEFT: k=148; break;
            case KEY_CLEAR: k=1; break;
            case 32: k=5; break;
            default: k=Character.toUpperCase(code); if(k<48 || k>90) return;
        }
        guest.event(0,k,0,down);
    }
    @Override protected ControllerInput.Sink keys() { return new ControllerInput.Sink(){
        public void press(int code) { key(code,true); }
        public void release(int code) { key(code,false); }
        public void repeat(int code) {}
    }; }
    @Override protected void more(GameMenuDialog menu) {
        menu.action("Psion Extras",android.R.drawable.ic_menu_agenda,()->{
            menu.dismiss(); int x=color()?677:646, y=color()?458:262;
            guest.event(1,x,y,true); guest.event(1,x,y,false);
        });
        menu.action("Psion keyboard",android.R.drawable.ic_menu_edit,()->{
            EditText field=new EditText(this); field.setSingleLine();
            new AlertDialog.Builder(this).setTitle("Psion keys").setView(field)
                .setPositiveButton("Type",(d,w)->{
                    menu.dismiss(); field.getText().toString().chars().forEach(c->{ key(c,true); key(c,false); });
                }).setNeutralButton("Ctrl + letter",(d,w)->{
                    String text=field.getText().toString();
                    if(text.length()==1) {
                        menu.dismiss(); guest.event(0,22,0,true); key(text.charAt(0),true);
                        key(text.charAt(0),false); guest.event(0,22,0,false);
                    }
                }).setNegativeButton(android.R.string.cancel,null).show();
        });
        menu.action("Psion firmware",android.R.drawable.ic_menu_manage,()->{ menu.dismiss(); chooseModel(); });
    }
    @Override protected void pauseCore(boolean pause) { if(guest!=null) guest.paused=pause; }
    @Override protected void setSpeed(int percent) { if(guest!=null) guest.speed=percent; }
    @Override protected void stopCore() { if(guest!=null) guest.stopped=true; }
    @Override protected boolean exited() { return false; }
    @Override protected boolean autoSavesOnExit() { return true; }
}
