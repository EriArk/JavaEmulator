/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.storage;

import android.content.Context;
import ru.playsoftware.j2meloader.R;
import io.github.eriark.abyssme.storage.*;
import org.json.*;
import java.io.*;
import java.util.UUID;

/** Durable two-phase move: unchanged source until every destination file is verified. */
public final class LibraryMove {
    public interface Status { void update(String text); }
    private final Context context;
    public LibraryMove(Context context) { this.context=context; }
    private void add(JSONArray rows,File from,File to) throws Exception {
        File[] children=from.listFiles(); if(children==null)throw new IOException(context.getString(R.string.storage_offline) + " · " + from);
        for(File f:children) {
            if(f.getName().equals(".abyss-storage"))continue;
            rows.put(new JSONObject().put("from",f.getPath()).put("to",new File(to,f.getName()).getPath()));
        }
    }
    public JSONObject plan(File volume) throws Exception {
        return plan(volume, false, "");
    }
    public JSONObject plan(File volume, boolean shared, String tree) throws Exception {
        StoragePaths.requireAvailable(context);
        if (!LibraryDestination.probe(volume)) throw new IOException(context.getString(R.string.storage_readonly));
        if(StoragePaths.library(context).equals(context.getFilesDir()))throw new IOException(context.getString(R.string.storage_primary));
        if (shared) volume = volume.getCanonicalFile();
        File target=new File(volume,(shared ? "AbyssME-" : ".abyss-storage/")+UUID.randomUUID());
        if (shared) {
            File canonical = volume.getCanonicalFile();
            for (File managed : new File[]{StoragePaths.library(context), StoragePaths.phones(context),context.getFilesDir()}) {
                if (canonical.toPath().startsWith(managed.getCanonicalFile().toPath()))
                    throw new IOException(context.getString(R.string.storage_outside));
            }
        }
        JSONArray rows=new JSONArray();
        add(rows,StoragePaths.library(context),new File(target,"library"));
        File phones=StoragePaths.phones(context);
        File[] children=phones.listFiles(); if(children==null)throw new IOException(context.getString(R.string.storage_offline));
        for(File f:children)if(f.getName().equals("symbian")||f.getName().startsWith("symbian-"))
            rows.put(new JSONObject().put("from",f.getPath()).put("to",new File(target,"phones/"+f.getName()).getPath()));
        long total=0;for(int i=0;i<rows.length();i++)total=Math.addExact(total,VerifiedTree.size(new File(rows.getJSONObject(i).getString("from"))));
        long required=requiredSpace(rows,volume);
        return new JSONObject().put("root",target.getPath()).put("volume",volume.getPath()).put("shared",shared).put("tree",tree).put("rows",rows).put("bytes",total).put("requiredBytes",required);
    }
    private long requiredSpace(JSONArray rows,File volume) throws Exception {
        long block=new android.os.StatFs(volume.getPath()).getBlockSizeLong(),total=32L*1024*1024;
        for(int i=0;i<rows.length();i++)total=Math.addExact(total,VerifiedTree.allocatedSize(new File(rows.getJSONObject(i).getString("from")),block));
        return total;
    }
    public interface Job { void run() throws Exception; }

    /** Pin the selected library until a short, confirmed write has finished. */
    public void withCurrentLibrary(File expected, Job job) throws Exception {
        exclusive(() -> {
            if (StoragePaths.moving(context) || !StoragePaths.available(context)
                    || !expected.equals(StoragePaths.library(context)))
                throw new IOException(context.getString(R.string.storage_offline));
            job.run();
        });
    }

    // Closing a second descriptor in this process can release the first file lock.
    private static final java.util.concurrent.atomic.AtomicBoolean active = new java.util.concurrent.atomic.AtomicBoolean();

    private void exclusive(Job job) throws Exception {
        if (!active.compareAndSet(false, true)) throw new IOException(context.getString(R.string.storage_busy));
        try (RandomAccessFile file=new RandomAccessFile(new File(context.getFilesDir(),"library-move.lock"),"rw")) {
            java.nio.channels.FileLock lock;
            try {lock=file.getChannel().tryLock();}catch(java.nio.channels.OverlappingFileLockException e){throw new IOException(context.getString(R.string.storage_busy));}
            if(lock==null)throw new IOException(context.getString(R.string.storage_busy));
            try{job.run();}finally{if(lock.isValid())lock.release();}
        } finally {
            active.set(false);
        }
    }
    public interface StopWriters { void stop() throws Exception; }
    void rememberMountedCard() throws Exception {
        exclusive(() -> {
            JSONObject record = StoragePaths.read(StoragePaths.pointer(context));
            if (record.has("cardId") || !record.has("root") || StoragePaths.moving(context)) return;
            String id = CardLibraries.id(context,new File(record.getString("root")));
            if (id != null && StoragePaths.available(context,record))
                StoragePaths.write(StoragePaths.pointer(context),record.put("cardId",id));
        });
    }
    interface Selection { JSONObject get(JSONObject current) throws Exception; }
    void switchLibrary(StopWriters stop, Selection selection) throws Exception {
        exclusive(() -> {
            if (StoragePaths.moving(context)) throw new IOException(context.getString(R.string.storage_busy));
            JSONObject current = StoragePaths.read(StoragePaths.pointer(context));
            JSONObject target = selection.get(current);
            if (!StoragePaths.available(context,target)) throw new IOException(context.getString(R.string.storage_offline));
            stop.stop();
            if (!StoragePaths.available(context,target)) throw new IOException(context.getString(R.string.storage_offline));
            if (!current.optString("root").equals(target.optString("root"))) {
                String oldId = current.optString("cardId",null);
                if (oldId == null && current.has("root")) oldId = CardLibraries.id(context,new File(current.getString("root")));
                StoragePaths.write(StoragePaths.pointer(context),CardLibraries.select(current,target,oldId));
            }
        });
    }
    public void beginQuiescent(JSONObject plan,StopWriters stop,Status status) throws Exception {
        exclusive(()->{
            if(StoragePaths.moving(context))throw new IOException(context.getString(R.string.storage_recover));
            StoragePaths.write(StoragePaths.journal(context),plan);
            stop.stop();
            JSONObject fresh=plan(new File(plan.getString("volume")),plan.optBoolean("shared"),plan.optString("tree"));
            StoragePaths.write(StoragePaths.journal(context),fresh);
            runLocked(fresh,status);
        });
    }
    public void begin(JSONObject plan,Status status) throws Exception {
        exclusive(()->{
            if(StoragePaths.moving(context))throw new IOException(context.getString(R.string.storage_recover));
            StoragePaths.write(StoragePaths.journal(context),plan);
            runLocked(plan,status);
        });
    }
    public void run(JSONObject plan,Status status) throws Exception {exclusive(()->runLocked(plan,status));}
    private void runLocked(JSONObject plan,Status status) throws Exception {
        String root=plan.getString("root");File target=new File(root),volume=new File(plan.getString("volume"));
        boolean committed=root.equals(StoragePaths.read(StoragePaths.pointer(context)).optString("root"));
        JSONArray rows=plan.getJSONArray("rows");
        if(!committed) {
            if(!volume.isDirectory()||!volume.canWrite())throw new IOException(context.getString(R.string.storage_reinsert));
            if (!StoragePaths.hasTreeAccess(context,plan)) throw new IOException(context.getString(R.string.storage_restore));
            if(target.exists()) {
                if (plan.optBoolean("shared")) {
                    cleanSharedAttempt(plan);
                    if (target.exists()) throw new IOException(context.getString(R.string.storage_modified) + " " + target);
                } else VerifiedTree.discard(target);
            }
            long total=0;for(int i=0;i<rows.length();i++)total=Math.addExact(total,VerifiedTree.size(new File(rows.getJSONObject(i).getString("from"))));
            long required=requiredSpace(rows,volume);
            if(volume.getUsableSpace()<required)throw new IOException(context.getString(R.string.storage_space, android.text.format.Formatter.formatFileSize(context, required)));
            if(!new File(target,"library").mkdirs()||!new File(target,"phones").mkdirs())throw new IOException(context.getString(R.string.storage_readonly));
            final long bytes=total;final long[] done={0},last={0};
            for(int i=0;i<rows.length();i++) {
                JSONObject row=rows.getJSONObject(i);
                VerifiedTree.copy(new File(row.getString("from")),new File(row.getString("to")),n->{
                    done[0]+=n;long now=System.nanoTime();if(now-last[0]>250000000L){status.update(context.getString(R.string.storage_copy) + " "+done[0]/1048576+" / "+bytes/1048576+" MiB");last[0]=now;}
                });
            }
            status.update(context.getString(R.string.storage_verify) + "…");
            done[0]=0;last[0]=0;
            for(int i=0;i<rows.length();i++){
                JSONObject row=rows.getJSONObject(i);
                VerifiedTree.verify(new File(row.getString("from")),new File(row.getString("to")),n->{
                    done[0]+=n;long now=System.nanoTime();if(now-last[0]>250000000L){status.update(context.getString(R.string.storage_verify) + " "+done[0]/1048576+" / "+bytes/1048576+" MiB");last[0]=now;}
                });
            }
            try(FileOutputStream marker=new FileOutputStream(new File(target,".verified"))){marker.write(1);marker.getFD().sync();}
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Move cancelled");
            JSONObject previous=StoragePaths.read(StoragePaths.pointer(context));
            JSONArray aliases=previous.optJSONArray("previousLibraries");if(aliases==null)aliases=new JSONArray();
            aliases.put(StoragePaths.library(context).getPath());
            JSONObject destination = new JSONObject().put("root",root).put("volume",volume.getPath()).put("tree",plan.optString("tree")).put("previousLibraries",aliases);
            StoragePaths.write(StoragePaths.pointer(context),CardLibraries.afterMove(previous,destination,CardLibraries.id(context,volume)));
        }
        StoragePaths.requireAvailable(context);
        status.update(context.getString(R.string.storage_cleanup) + "…");
        final long[] removed={0},lastCleanup={0};
        for(int i=0;i<rows.length();i++) {
            if(!StoragePaths.available(context))throw new IOException(context.getString(R.string.storage_verified));
            JSONObject row=rows.getJSONObject(i);VerifiedTree.deleteVerified(new File(row.getString("from")),new File(row.getString("to")),n->{
                removed[0]+=n;long now=System.nanoTime();if(now-lastCleanup[0]>250000000L){status.update(context.getString(R.string.storage_cleanup) + " "+removed[0]/1048576+" MiB");lastCleanup[0]=now;}
            });
        }
        new android.util.AtomicFile(StoragePaths.journal(context)).delete();
    }
    // Shared folders can be edited in a file manager during recovery. Only remove
    // identical copies of journalled source files and empty directories.
    private void cleanSharedAttempt(JSONObject plan) throws Exception {
        File root = new File(plan.getString("root"));
        if (!root.getAbsoluteFile().equals(root.getCanonicalFile())) throw new IOException(context.getString(R.string.storage_changed));
        JSONArray rows = plan.getJSONArray("rows");
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            removeIdentical(new File(row.getString("from")), new File(row.getString("to")));
        }
        for (File dir : new File[]{new File(root,"library"), new File(root,"phones"),root})
            if (dir.isDirectory() && !java.nio.file.Files.isSymbolicLink(dir.toPath())) dir.delete();
    }
    private static void removeIdentical(File original, File copy) throws IOException {
        if (!copy.exists() || !copy.getAbsoluteFile().equals(copy.getCanonicalFile())) return;
        if (original.isDirectory() && copy.isDirectory()) {
            File[] entries = original.listFiles();
            if (entries == null) return;
            for (File entry : entries) removeIdentical(entry,new File(copy,entry.getName()));
        } else if (original.isFile() && copy.isFile()) {
            try { VerifiedTree.verify(original,copy); }
            catch (InterruptedIOException cancelled) { throw cancelled; }
            catch (IOException different) { return; }
        } else return;
        copy.delete();
    }
    public void cancelUncommitted() throws Exception {exclusive(this::cancelLocked);}
    private void cancelLocked() throws Exception {
        JSONObject j=StoragePaths.read(StoragePaths.journal(context));if(j.length()==0)return;
        if(j.getString("root").equals(StoragePaths.read(StoragePaths.pointer(context)).optString("root")))
            throw new IOException(context.getString(R.string.storage_verified));
        File target=new File(j.getString("root"));
        if(target.exists()) {
            if (j.optBoolean("shared")) cleanSharedAttempt(j);
            else VerifiedTree.discard(target);
        }
        new android.util.AtomicFile(StoragePaths.journal(context)).delete();
    }
}
