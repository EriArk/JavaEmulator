package ru.playsoftware.j2meloader.storage;
import android.content.*;
import androidx.test.platform.app.InstrumentationRegistry;
import io.github.eriark.abyssme.storage.*;
import org.json.*;
import org.junit.*;
import java.io.*;
import java.nio.file.*;
import static org.junit.Assert.*;
public class LibraryMoveTest {
 private File base,internal,primary,sd;private Context context;
 @Before public void setup()throws Exception{
  Context actual=InstrumentationRegistry.getInstrumentation().getTargetContext();base=new File(actual.getCacheDir(),"move-"+System.nanoTime());internal=new File(base,"private");primary=new File(base,"primary");sd=new File(base,"sd");internal.mkdirs();primary.mkdirs();sd.mkdirs();
  context=new ContextWrapper(actual){@Override public File getFilesDir(){return internal;}@Override public File getExternalFilesDir(String type){return primary;}};
  put(primary,"converted/java/res.jar","game");put(primary,"data/java/save","progress");put(primary,"configs/java/config.json","settings");put(primary,"physical-profiles/default.json","bindings");
  put(internal,"symbian-systems/phone1/runtime/data/drives/c/save","phone1");put(internal,"symbian-systems/phone2/source/phone.rom","firmware");put(internal,"symbian-profiles/phone1/config.json","profile");
 }
 private void put(File dir,String name,String text)throws Exception{File f=new File(dir,name);f.getParentFile().mkdirs();Files.write(f.toPath(),text.getBytes());}
 @After public void cleanup()throws Exception{VerifiedTree.discard(base);}
 @Test public void migratesBothRootsAndMovesBack()throws Exception{
  LibraryMove move=new LibraryMove(context);move.begin(move.plan(sd),s->{});
  assertTrue(StoragePaths.available(context));assertFalse(StoragePaths.moving(context));assertTrue(new File(StoragePaths.phones(context),"symbian-systems/phone2/source/phone.rom").isFile());
  assertFalse(new File(internal,"symbian-systems").exists());assertFalse(new File(primary,"data").exists());
  assertEquals("progress",new String(Files.readAllBytes(new File(StoragePaths.library(context),"data/java/save").toPath())));
  move.begin(move.plan(primary),s->{});assertTrue(StoragePaths.library(context).getPath().startsWith(primary.getPath()));assertTrue(new File(StoragePaths.phones(context),"symbian-profiles/phone1/config.json").exists());
 }
 @Test public void interruptionRecoversOldOrRetries()throws Exception{
  LibraryMove move=new LibraryMove(context);JSONObject plan=move.plan(sd);StoragePaths.write(StoragePaths.journal(context),plan);
  put(new File(plan.getString("root")),"library/partial","partial");
  move.cancelUncommitted();assertEquals(primary,StoragePaths.library(context));assertTrue(new File(primary,"data/java/save").exists());
  plan=move.plan(sd);StoragePaths.write(StoragePaths.journal(context),plan);move.run(plan,s->{});assertTrue(StoragePaths.available(context));
 }
 @Test public void missingCardDoesNotFallbackOrReset()throws Exception{
  LibraryMove move=new LibraryMove(context);move.begin(move.plan(sd),s->{});File selected=StoragePaths.library(context);File gone=new File(base,"removed");assertTrue(sd.renameTo(gone));
  assertFalse(StoragePaths.available(context));assertEquals(selected,StoragePaths.library(context));assertFalse(new File(primary,"data").exists());assertTrue(gone.renameTo(sd));assertTrue(StoragePaths.available(context));
 }
 @Test public void committedRecoveryDoesNotReCopyOrOverwriteNewData()throws Exception{
  LibraryMove move=new LibraryMove(context);JSONObject plan=move.plan(sd);move.begin(plan,s->{});StoragePaths.write(StoragePaths.journal(context),plan);
  put(StoragePaths.library(context),"data/new-save","new");move.run(plan,s->{});assertTrue(new File(StoragePaths.library(context),"data/new-save").exists());assertFalse(StoragePaths.moving(context));
 }
 @Test public void realRemovableVolumeRoundTrip()throws Exception{
  Context actual=InstrumentationRegistry.getInstrumentation().getTargetContext();File card=null;
  for(File f:actual.getExternalFilesDirs(null))if(f!=null&&android.os.Environment.isExternalStorageRemovable(f)&&android.os.Environment.MEDIA_MOUNTED.equals(android.os.Environment.getExternalStorageState(f)))card=f;
  org.junit.Assume.assumeNotNull(card);
  File fixture=new File(card,"storage-test-"+System.nanoTime());assertTrue(fixture.mkdirs());
  try{LibraryMove move=new LibraryMove(context);move.begin(move.plan(fixture),s->{});assertTrue(StoragePaths.library(context).getPath().startsWith(fixture.getPath()));assertTrue(new File(StoragePaths.phones(context),"symbian-systems/phone1/runtime/data/drives/c/save").isFile());move.begin(move.plan(primary),s->{});assertTrue(new File(StoragePaths.library(context),"data/java/save").isFile());}
  finally{VerifiedTree.discard(fixture);}
 }
 @Test public void verificationFailureKeepsOriginalSelectionAndSaves()throws Exception{
  LibraryMove move=new LibraryMove(context);JSONObject plan=move.plan(sd);
  try{move.begin(plan,status->{if(status.startsWith(context.getString(ru.playsoftware.j2meloader.R.string.storage_verify))){
   try{Files.write(new File(plan.getString("root"),"library/data/java/save").toPath(),"corrupt copy".getBytes());}catch(Exception e){throw new RuntimeException(e);}
  }});fail();}catch(IOException expected){}
  assertEquals(primary,StoragePaths.library(context));assertEquals("progress",new String(Files.readAllBytes(new File(primary,"data/java/save").toPath())));assertTrue(StoragePaths.moving(context));move.cancelUncommitted();assertFalse(StoragePaths.moving(context));
 }
 @Test public void oldLaunchPathsFollowRepeatedMoves()throws Exception{
  String old=new File(primary,"converted/java").getPath();LibraryMove move=new LibraryMove(context);move.begin(move.plan(sd),s->{});String middle=new File(StoragePaths.library(context),"converted/java").getPath();assertEquals(middle,StoragePaths.resolve(context,old));assertEquals(middle,StoragePaths.resolve(context,middle));
  move.begin(move.plan(primary),s->{});String now=new File(StoragePaths.library(context),"converted/java").getPath();assertEquals(now,StoragePaths.resolve(context,old));assertEquals(now,StoragePaths.resolve(context,middle));assertEquals(now,StoragePaths.resolve(context,now));assertEquals("/unrelated/game.jar",StoragePaths.resolve(context,"/unrelated/game.jar"));
 }
 @Test public void competingMoveCannotReplaceJournal()throws Exception{
  try(java.io.RandomAccessFile f=new java.io.RandomAccessFile(new File(internal,"library-move.lock"),"rw");java.nio.channels.FileLock lock=f.getChannel().lock()){
   LibraryMove move=new LibraryMove(context);try{move.begin(move.plan(sd),s->{});fail();}catch(IOException expected){}assertFalse(StoragePaths.moving(context));assertTrue(new File(primary,"data/java/save").isFile());
  }
 }
 @Test public void invalidPointerIsNotAnEmptyLibrary()throws Exception{
  Files.write(StoragePaths.pointer(context).toPath(),"broken".getBytes());assertFalse(StoragePaths.available(context));
  try{StoragePaths.library(context);fail();}catch(IllegalStateException expected){}
 }

 @Test public void sharedMediaDirectoriesReopenSavesAndPhones() throws Exception {
  Context device = InstrumentationRegistry.getInstrumentation().getTargetContext();
  int count = 0;
  for (File media : device.getExternalMediaDirs()) {
   if (!LibraryDestination.usable(media)) continue;
   File folder = new File(media,"storage-test-" + System.nanoTime());
   assertTrue(folder.mkdir());
   try {
    put(folder,"personal.txt","keep");
    LibraryMove move = new LibraryMove(context);
    move.beginQuiescent(move.plan(folder,true,""),()->{},s->{});
    assertTrue(StoragePaths.available(context));
    assertEquals("progress",new String(Files.readAllBytes(new File(StoragePaths.library(context),"data/java/save").toPath())));
    assertEquals("phone1",new String(Files.readAllBytes(new File(StoragePaths.phones(context),"symbian-systems/phone1/runtime/data/drives/c/save").toPath())));
    put(StoragePaths.library(context),"data/java/save","second save");
    move.begin(move.plan(primary),s->{});
    assertEquals("second save",new String(Files.readAllBytes(new File(StoragePaths.library(context),"data/java/save").toPath())));
    put(StoragePaths.library(context),"data/java/save","progress");
    assertEquals("keep",new String(Files.readAllBytes(new File(folder,"personal.txt").toPath())));
    android.os.Bundle result = new android.os.Bundle();
    result.putString("stream","\nShared round trip: " + media + "\n");
    InstrumentationRegistry.getInstrumentation().sendStatus(0,result);
    count++;
   } finally { VerifiedTree.discard(folder); }
  }
  assertTrue(count > 0);
 }
 @Test public void sharedRecoveryPreservesUserFiles() throws Exception {
  LibraryMove move = new LibraryMove(context);
  JSONObject plan = move.plan(sd,true,"");
  StoragePaths.write(StoragePaths.journal(context),plan);
  File attempt = new File(plan.getString("root"));
  put(attempt,"library/data/java/save","user edit");
  put(attempt,"library/unrelated.txt","keep");
  move.cancelUncommitted();
  assertTrue(new File(attempt,"library/unrelated.txt").isFile());
  assertEquals("user edit",new String(Files.readAllBytes(new File(attempt,"library/data/java/save").toPath())));
  assertFalse(StoragePaths.moving(context));
  assertTrue(StoragePaths.available(context));
 }
 @Test public void unwritableOrMissingDestinationIsNotOffered() throws Exception {
  assertFalse(LibraryDestination.usable(null));
  assertFalse(LibraryDestination.probe(new File(sd,"unmounted")));
  put(sd,"not a directory","keep");
  assertFalse(LibraryDestination.probe(new File(sd,"not a directory")));
  try { new LibraryMove(context).plan(primary,true,""); fail(); } catch(IOException expected) {}
 }

 private JSONObject preparedCard(String id, String save) throws Exception {
  File volume = new File(base,id);
  File root = new File(volume,"AbyssME-Card");
  put(root,"library/data/game/save",save);
  put(root,"phones/symbian/save",id);
  put(root,".verified","1");
  return new JSONObject().put("root",root.getPath()).put("volume",volume.getPath()).put("cardId",id);
 }

 @Test public void swapKeepsIndependentSavesAndOriginalLibrary() throws Exception {
  LibraryMove move = new LibraryMove(context);
  JSONObject a = preparedCard("card-A","first"), b = preparedCard("card-B","second");
  move.switchLibrary(()->{},current->a);
  assertNull(CardLibraries.replacement(context,StoragePaths.read(StoragePaths.pointer(context))));
  File slotA = new File(a.getString("volume")), slotB = new File(b.getString("volume"));
  File absentA = new File(base,"ejected-A"), absentB = new File(base,"ejected-B");
  assertTrue(slotA.renameTo(absentA));
  assertFalse(StoragePaths.available(context));
  assertNull(CardLibraries.replacement(context,StoragePaths.read(StoragePaths.pointer(context))));
  move.switchLibrary(()->{},current->b); // Register B once while A is absent.
  assertEquals("second",new String(Files.readAllBytes(new File(StoragePaths.library(context),"data/game/save").toPath())));
  assertTrue(slotB.renameTo(absentB)); assertTrue(absentA.renameTo(slotA));
  move.switchLibrary(()->{},current->CardLibraries.replacement(context,current));
  assertEquals("first",new String(Files.readAllBytes(new File(StoragePaths.library(context),"data/game/save").toPath())));
  assertEquals("card-A",new String(Files.readAllBytes(new File(StoragePaths.phones(context),"symbian/save").toPath())));
  move.switchLibrary(()->{},current->current.getJSONObject("home"));
  assertEquals(primary,StoragePaths.library(context));
  assertTrue(new File(primary,"data/java/save").isFile());
  assertTrue(StoragePaths.read(StoragePaths.pointer(context)).getJSONObject("cards").has("card-B"));
 }
 @Test public void disappearingCardAndMigrationJournalKeepPreviousSelection() throws Exception {
  LibraryMove move = new LibraryMove(context);
  JSONObject card = preparedCard("card-A","progress");
  File dir = new File(card.getString("volume"));
  try {
   move.switchLibrary(()->{ if (!dir.renameTo(new File(base,"ejected"))) throw new IOException(); }, current->card);
   fail();
  } catch (IOException expected) {}
  assertEquals(primary,StoragePaths.library(context));
  StoragePaths.write(StoragePaths.journal(context),move.plan(sd));
  try { move.switchLibrary(()->fail("Stopped writers during migration"), current->card); fail(); }
  catch (IOException expected) {}
  assertTrue(StoragePaths.moving(context));
  assertEquals(primary,StoragePaths.library(context));
 }
}
