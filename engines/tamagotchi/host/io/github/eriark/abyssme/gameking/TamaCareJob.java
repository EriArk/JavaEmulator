/* SPDX-License-Identifier: GPL-3.0-only */
package io.github.eriark.abyssme.gameking;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.PersistableBundle;
import java.io.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class TamaCareJob extends JobService {
    static final String CHANNEL="tamagotchi_care";
    private final ExecutorService queue=Executors.newSingleThreadExecutor();
    private final java.util.Set<JobParameters> stopped=java.util.concurrent.ConcurrentHashMap.newKeySet();
    static void configure(Context c,String id,String title,boolean enable) throws IOException {
        File flag=new File(TamaPet.dir(c,id),"care.enabled");
        JobScheduler jobs=c.getSystemService(JobScheduler.class);
        int number=jobId(id);
        if (!enable) {
            java.nio.file.Files.deleteIfExists(flag.toPath());
            for (int offset : new int[]{0, 0x01000000, 0x02000000}) jobs.cancel(number+offset);
            c.getSystemService(NotificationManager.class).cancel(id,1); return;
        }
        NotificationManager notifications=c.getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel(CHANNEL,"Tamagotchi care",NotificationManager.IMPORTANCE_DEFAULT));
        flag.createNewFile();
        PersistableBundle extras=new PersistableBundle(); extras.putString("id",id); extras.putString("title",title);
        JobInfo job=new JobInfo.Builder(number,new ComponentName(c,TamaCareJob.class))
                .setExtras(extras).setPeriodic(15*60_000L).setPersisted(true).build();
        if (jobs.schedule(job)!=JobScheduler.RESULT_SUCCESS) {
            java.nio.file.Files.deleteIfExists(flag.toPath());
            throw new IOException("Android could not schedule pet alerts.");
        }
    }
    // Keep a periodic fallback for reboot/process loss. Between checks, predict the next
    // attention signal using a disposable copy of the chip's last committed state.
    static void nextCheck(Context c,String id,String title,int previousJob,long delay) {
        int first=jobId(id)+0x01000000, next=previousJob==first ? first+0x01000000 : first;
        PersistableBundle extras=new PersistableBundle(); extras.putString("id",id); extras.putString("title",title);
        JobInfo job=new JobInfo.Builder(next,new ComponentName(c,TamaCareJob.class)).setExtras(extras)
                .setMinimumLatency(delay).setOverrideDeadline(delay+30_000).build();
        c.getSystemService(JobScheduler.class).schedule(job);
    }
    private long forecast(JobParameters params) {
        for (int seconds=1;seconds<=900 && !stopped.contains(params);seconds++) {
            int icons=TamaCore.run(32768,0,null);
            if (icons<0) break;
            if ((icons & 128)!=0) return seconds*1000L;
        }
        return 900_000;
    }
    private static int jobId(String id) { return 0x54000000 | (id.hashCode() & 0xffffff); }
    @Override public boolean onStartJob(JobParameters params) {
        queue.execute(() -> {
            boolean retry=false;
            String id=params.getExtras().getString("id");
            try {
                File dir=TamaPet.dir(this,id);
                File flag=new File(dir,"care.enabled");
                File rom=new File(dir.getParentFile().getParentFile(),"packages/"+id+"/program.bin");
                if (!flag.isFile() || !rom.isFile()) {
                    configure(this,id,"",false);
                } else try (TamaPet pet=TamaPet.acquire(this,id)) {
                    if (pet!=null) {
                        long until=pet.behind();
                        long budget=android.os.SystemClock.elapsedRealtime()+1500;
                        while (until>0 && !stopped.contains(params) && android.os.SystemClock.elapsedRealtime()<budget) {
                            long step=Math.min(until,30000);
                            pet.advance(step,100,0,null); until-=step;
                        }
                        if (!stopped.contains(params) && until==0 && flag.isFile() && (pet.icons & 128)!=0 && !pet.notified)
                            pet.notified=notifyPet(id,params.getExtras().getString("title"));
                        pet.persist();
                        if (flag.isFile() && !stopped.contains(params)) {
                            long delay=until>0 ? 1000 : (pet.icons & 128)!=0 ? 900_000 : forecast(params);
                            if (!stopped.contains(params) && flag.isFile())
                                nextCheck(this,id,params.getExtras().getString("title"),params.getJobId(),delay);
                        }
                    }
                }
            } catch (IOException | RuntimeException e) {
                android.util.Log.w("TamaCare","Care check failed",e); retry=true;
            } finally {
                boolean reschedule=retry;
                getMainExecutor().execute(() -> { if (!stopped.remove(params)) jobFinished(params,reschedule); });
            }
        });
        return true;
    }
    private boolean notifyPet(String id,String title) {
        NotificationManager manager=getSystemService(NotificationManager.class);
        NotificationChannel channel=manager.getNotificationChannel(CHANNEL);
        if (!manager.areNotificationsEnabled() || channel==null || channel.getImportance()==NotificationManager.IMPORTANCE_NONE) return false;
        Intent intent=new Intent(this,TamaActivity.class).setData(android.net.Uri.fromParts("abyssme-pet",id,null))
                .putExtra("installed",id).putExtra("artworkEngine","tamagotchi").putExtra("title",title);
        PendingIntent open=PendingIntent.getActivity(this,jobId(id),intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        manager.notify(id,1,new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title).setContentText("Your pet is calling for care.").setContentIntent(open)
                .setOnlyAlertOnce(true).setAutoCancel(true).build());
        return true;
    }
    @Override public boolean onStopJob(JobParameters p) { stopped.add(p); return true; }
    @Override public void onDestroy() { queue.shutdown(); super.onDestroy(); }
}
