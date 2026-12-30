// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.content.ContextWrapper;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONObject;
import org.junit.Test;
import java.io.*;
import java.nio.file.Files;
import java.security.*;
import java.util.Base64;
import ru.playsoftware.j2meloader.catalog.SourceIdentity;
import static org.junit.Assert.*;

public class ArchiveCatalogueTest {
    private final Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();

    private static void rejected(Attempt call) throws Exception {
        try { call.run(); fail("Expected rejection"); }
        catch (IOException expected) { assertNotNull(expected.getMessage()); }
    }
    private interface Attempt { void run() throws Exception; }

    @Test public void everyHallHasDeviceArtworkEvenWithoutOptionalEngines() throws Exception {
        ArchiveCatalogue catalogue = new ArchiveCatalogue(app);
        java.util.Set<String> halls = new java.util.HashSet<>();
        java.util.Set<String> covered = new java.util.HashSet<>();
        for (JSONObject exhibit : catalogue.exhibits) {
            String hall = exhibit.getString("hall");
            halls.add(hall);
            int image = ArchiveCatalogue.sharedDeviceArt(exhibit.getString("id"));
            if (image != 0) {
                assertNotNull(app.getDrawable(image));
                covered.add(hall);
            }
        }
        assertEquals(9, halls.size());
        assertEquals(halls, covered);
        for (String hall : halls) assertNotEquals(hall, 0, catalogue.hallArt(app, hall));
    }

    @Test public void carrierGamesUseTheInstalledAppRepository() {
        for (int id : new int[]{1, 2, 33, 34, 50, 51})
            assertFalse("repository shelf " + id, LibraryNavigation.usesExternalLibrary(id));
        for (int id : new int[]{3, 18, 19, 31, 35, 45, 81})
            assertEquals("engine shelf " + id, LibraryNavigation.available(id), LibraryNavigation.usesExternalLibrary(id));
    }

    // Manual maintainer check. A signed release candidate can be tested before server promotion.
    @Test public void verifyStagedCatalogueOnTester() throws Exception {
        String url = InstrumentationRegistry.getArguments().getString("stagedCatalogue");
        org.junit.Assume.assumeTrue(url != null && app.getPackageName().endsWith(".dingoocheck.debug"));
        ArchiveFeed feed = new ArchiveFeed(app);
        long before = feed.current().getLong("version");
        feed.refresh(new java.net.URL(url));
        ArchiveCatalogue after = new ArchiveCatalogue(app);
        assertTrue(after.revision >= before);
        assertTrue(after.revision > feed.baseline.getLong("version"));
        assertTrue(after.games.size() > feed.baseline.getJSONArray("games").length());
        int added = 0;
        for (JSONObject game : after.games) {
            if (!game.has("frames")) continue;
            assertFalse(after.bundled(game));
            assertNotNull(EditionMedia.thumbnail(game));
            org.json.JSONArray frames = game.getJSONArray("frames");
            for (int i = 0; i < frames.length(); i++) {
                JSONObject frame = frames.getJSONObject(i);
                assertEquals(frame.getInt("size"), EditionMedia.fetch(app, frame).length);
            }
            added++;
        }
        assertTrue(added > 0);
    }

    @Test public void verifiesPinnedEnvelopeAndDetectsCorruption() throws Exception {
        try (InputStream k = app.getAssets().open("archive/catalogue-key.der");
             InputStream e = app.getAssets().open("archive/catalogue.signed.json")) {
            byte[] key = SignedCatalogue.read(k, 8192);
            byte[] original = SignedCatalogue.read(e, SignedCatalogue.LIMIT);
            JSONObject doc = SignedCatalogue.verify(original, key);
            assertEquals(1, doc.getInt("schemaVersion"));
            JSONObject envelope = new JSONObject(new String(original, "UTF-8"));
            envelope.put("payload", Base64.getEncoder().encodeToString("{}".getBytes("UTF-8")));
            rejected(() -> SignedCatalogue.verify(envelope.toString().getBytes("UTF-8"), key));
            byte[] badKey = key.clone();
            badKey[badKey.length-1] ^= 1;
            rejected(() -> SignedCatalogue.verify(original, badKey));
            rejected(() -> SignedCatalogue.read(new ByteArrayInputStream(original), original.length - 1));
        }
    }

    @Test public void portableShelvesHaveTwoLocalizedEditionsEach() throws Exception {
        org.json.JSONArray games = new ArchiveCatalogue(app).feed.baseline.getJSONArray("games");
        for (int shelf : new int[]{25, 26, 27, 44, 46}) {
            java.util.Set<String> editions = new java.util.HashSet<>();
            for (int i = 0; i < games.length(); i++) {
                JSONObject game = games.getJSONObject(i);
                if (game.getInt("platform") != shelf) continue;
                editions.add(game.getString("sha256"));
                JSONObject text = game.getJSONObject("description");
                for (String lang : new String[]{"en", "ru", "de", "es", "fr", "pt-BR", "ja", "zh-CN"})
                    assertFalse(game.getString("id") + " " + lang, text.getString(lang).trim().isEmpty());
            }
            assertTrue("shelf " + shelf, editions.size() >= 2);
        }
    }

    @Test public void signedMuseumEditionsMatchDeliveryAndGalleries() throws Exception {
        ArchiveCatalogue catalogue = new ArchiveCatalogue(app);
        org.json.JSONArray games = catalogue.feed.baseline.getJSONArray("games");
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (int i = 0; i < games.length(); i++) {
            JSONObject game = games.getJSONObject(i);
            String id = game.getString("id"), hash = game.getString("sha256");
            assertTrue(id, ids.add(id));
            String folder = "archive/" + id + "/";
            assertFalse(id, ArchiveCatalogue.text(app, folder + "LICENSE").trim().isEmpty());
            if (game.has("frames")) {
                assertTrue(id, game.getJSONArray("frames").length() >= 2);
                assertNotNull(id, EditionMedia.thumbnail(game));
            } else {
                String[] frames = app.getAssets().list("archive/edition-frames/" + hash);
                assertTrue(id, frames != null && frames.length >= 2);
            }
            assertFalse(id, catalogue.bundled(game));
            assertTrue(id, game.getString("url").startsWith("https://"));
            try (InputStream ignored = app.getAssets().open(folder + game.getString("file"))) { fail(id); }
            catch (FileNotFoundException expected) { /* installed on demand */ }
        }
        assertTrue(ids.containsAll(java.util.Arrays.asList("agneay.retro-snake", "agneay.lost-keep",
                "tinycircuits.annelid", "abyssme.beacon-run")));
    }

    @Test public void cachedDownloadAndFallbackUseIsolatedStorage() throws Exception {
        File dir = Files.createTempDirectory(app.getCacheDir().toPath(), "catalogue-test").toFile();
        Context isolated = new ContextWrapper(app) {
            @Override public File getFilesDir() { return dir; }
        };
        try {
            ArchiveCatalogue catalogue = new ArchiveCatalogue(isolated);
            JSONObject game = catalogue.games.get(0);
            byte[] sample = "offline package".getBytes("UTF-8");
            String hash = String.format("%064x", new java.math.BigInteger(1,
                    MessageDigest.getInstance("SHA-256").digest(sample)));
            game = new JSONObject(game.toString()).put("sha256",hash).put("size",sample.length);
            File file = new File(dir,"archive/packages/" + hash + "/" + game.getString("file"));
            Files.createDirectories(file.getParentFile().toPath());
            Files.write(file.toPath(), sample);
            assertEquals(file, catalogue.prepare(isolated, game));
            assertEquals(game.getString("sha256"), SourceIdentity.sha256(file));
            long oldTime = file.lastModified();
            assertEquals(file, catalogue.prepare(isolated, game));
            assertEquals(oldTime, file.lastModified());
            Files.write(file.toPath(), new byte[]{42});
            try {
                catalogue.prepare(isolated, game, (done, total) -> false);
                fail("corrupted cached package was accepted");
            } catch (java.util.concurrent.CancellationException expected) { /* download requested */ }
            File cache = new File(dir, "archive-catalogue-v1.json");
            Files.write(cache.toPath(), new byte[]{0,1,2});
            assertEquals(catalogue.revision, new ArchiveCatalogue(isolated).revision);
            rejected(() -> catalogue.feed.accept(new byte[]{0,1,2}));
            JSONObject unsafe = new JSONObject(game.toString()).put("file", "../escape.jar");
            rejected(() -> catalogue.prepare(isolated, unsafe));
        } finally { erase(dir); }
    }
    @Test public void museumNoteChecksExhibitAndLocalizedText() throws Exception {
        File file = File.createTempFile("museum", ".json", app.getCacheDir());
        try {
            Files.write(file.toPath(), "{\"id\":\"playdate\",\"notes\":{\"en\":\"Crank\",\"ru\":\"Ручка\"}}".getBytes("UTF-8"));
            assertEquals("Ручка", MuseumNote.localized(MuseumNote.read(file, "playdate"), "ru"));
            rejected(() -> MuseumNote.read(file, "palm-os"));
            Files.write(file.toPath(), "{\"id\":\"playdate\",\"notes\":{\"en\":\"\"}}".getBytes("UTF-8"));
            rejected(() -> MuseumNote.read(file, "playdate"));
        } finally { Files.deleteIfExists(file.toPath()); }
    }

    @Test public void bundledNoteSupersedesLegacyDownloadAndKeepsItsOwnReferences() throws Exception {
        File dir = Files.createTempDirectory(app.getCacheDir().toPath(), "playdate-note").toFile();
        Context local = museumContext(dir);
        try {
            JSONObject card = new JSONObject(ArchiveCatalogue.text(app, "platform-history/playdate.json"));
            JSONObject base = MuseumNote.current(local, card);
            assertTrue(MuseumNote.localized(base, "ru").contains("Root Bear"));
            assertTrue(base.getJSONArray("sources").length() > 0);
            JSONObject earlier = new JSONObject().put("id", "playdate")
                    .put("notes", new JSONObject().put("en", "Earlier note"));
            installMaterial(local, stageMaterial(local, earlier));
            assertEquals(MuseumNote.localized(base, "ru"), MuseumNote.localized(MuseumNote.current(local, card), "ru"));
            JSONObject later = new JSONObject(base.toString()).put("revision", base.getInt("revision") + 1);
            later.getJSONObject("notes").put("ru", "Новая заметка");
            installMaterial(local, stageMaterial(local, later));
            assertEquals("Новая заметка", MuseumNote.localized(MuseumNote.current(local, card), "ru"));
            later.getJSONArray("sources").put(0, "file:///local");
            rejected(() -> installMaterial(local, stageMaterial(local, later)));
            assertEquals("Новая заметка", MuseumNote.localized(MuseumNote.current(local, card), "ru"));
        } finally { erase(dir); }
    }

    // Each test gets a private selection store and content directory. No change to the owner's Museum.
    private Context museumContext(File dir) {
        return new ContextWrapper(app) {
            @Override public File getFilesDir() { return dir; }
            @Override public android.content.SharedPreferences getSharedPreferences(String key, int mode) {
                return app.getSharedPreferences("test-" + dir.getName() + "-" + key, mode);
            }
        };
    }

    private static JSONObject stageMaterial(Context context, JSONObject doc) throws Exception {
        byte[] bytes = doc.toString().getBytes("UTF-8");
        String hash = String.format(java.util.Locale.ROOT, "%064x",
                new java.math.BigInteger(1, MessageDigest.getInstance("SHA-256").digest(bytes)));
        File file = MuseumContent.file(context, hash);
        Files.createDirectories(file.getParentFile().toPath());
        Files.write(new File(file.getPath() + ".part").toPath(), bytes);
        return new JSONObject().put("id", doc.getString("id")).put("title", "Museum")
                .put("sha256", hash).put("size", bytes.length).put("url", "https://example.invalid/material");
    }

    private static void installMaterial(Context context, JSONObject record) throws Exception {
        File target = MuseumContent.file(context, record.getString("sha256"));
        File file = ArchiveTransfer.fetch(target.getParentFile(), MuseumNote.FILE, record, (done, total) -> true);
        MuseumContent.validate(context, file, record.getString("id"));
        MuseumContent.activate(context, record);
    }

    @Test public void museumRecognisesOnlyExactBundledReadingsAfterAnUpgrade() throws Exception {
        File dir = Files.createTempDirectory(app.getCacheDir().toPath(), "museum-bundle").toFile();
        Context local = museumContext(dir);
        try {
            JSONObject index = new JSONObject(ArchiveCatalogue.text(local, "platform-history/materials.json"));
            for (java.util.Iterator<String> ids = index.keys(); ids.hasNext();) {
                String id = ids.next();
                JSONObject record = index.getJSONObject(id).put("id", id);
                assertTrue(id, MuseumContent.verified(local, record));
                assertFalse(MuseumContent.file(local, record.getString("sha256")).exists());
                assertFalse(MuseumContent.installed(local, new JSONObject(record.toString())
                        .put("size", record.getLong("size") + 1)));
            }
            String id = "playdate";
            JSONObject old = stageMaterial(local, new JSONObject().put("id", id)
                    .put("notes", new JSONObject().put("en", "An earlier edition.")));
            installMaterial(local, old);
            long generation = MuseumContent.revision(local);
            JSONObject fresh = index.getJSONObject(id);
            JSONObject pending = new JSONObject(fresh.toString()).put("sha256", "0000");
            assertFalse(MuseumContent.bundled(local, pending));
            MuseumContent.preferBundled(local, new org.json.JSONArray().put(pending));
            assertNotNull(MuseumContent.read(local, id));
            assertEquals(generation, MuseumContent.revision(local));
            MuseumContent.preferBundled(local, new org.json.JSONArray().put(fresh));
            assertTrue(MuseumContent.verified(local, fresh));
            assertNull(MuseumContent.read(local, id));
            assertTrue(MuseumContent.file(local, old.getString("sha256")).isFile());
            assertEquals(generation + 1, MuseumContent.revision(local));
            MuseumContent.preferBundled(local, new org.json.JSONArray().put(fresh));
            assertEquals(generation + 1, MuseumContent.revision(local));
        } finally {
            app.deleteSharedPreferences("test-" + dir.getName() + "-museum-notes");
            erase(dir);
        }
    }

    /** Opt-in end-to-end check from a previous signed baseline in a disposable emulator profile. */
    @Test public void signedReadingsFromPreviousCatalogue() throws Exception {
        String previous = InstrumentationRegistry.getArguments().getString("previousMuseum");
        org.junit.Assume.assumeTrue("true".equals(previous) && app.getPackageName().endsWith(".dingoocheck.debug")
                && android.os.Build.HARDWARE.startsWith("ranchu"));
        File dir = Files.createTempDirectory(app.getCacheDir().toPath(), "museum-rollout").toFile();
        Context local = museumContext(dir);
        try (InputStream key = app.getAssets().open("archive/catalogue-key.der");
             InputStream next = app.getAssets().open("archive/catalogue.signed.json");
             InputStream before = new FileInputStream(new File(app.getCacheDir(), "museum-previous.json"))) {
            File cache = new File(dir, "catalogue");
            ArchiveFeed feed = new ArchiveFeed(cache, SignedCatalogue.read(key, 8192),
                    SignedCatalogue.read(before, SignedCatalogue.LIMIT));
            assertTrue(feed.accept(SignedCatalogue.read(next, SignedCatalogue.LIMIT)));
            JSONObject updated = feed.current();
            assertTrue(updated.getLong("version") > feed.baseline.getLong("version"));
            org.json.JSONArray records = updated.getJSONArray("museum");
            JSONObject index = new JSONObject(ArchiveCatalogue.text(local, "platform-history/materials.json"));
            assertEquals(index.length(), records.length());
            for (int i = 0; i < records.length(); ++i) {
                JSONObject record = records.getJSONObject(i);
                String id = record.getString("id");
                assertTrue(id, MuseumContent.bundled(local, record));
                File folder = MuseumContent.file(local, record.getString("sha256")).getParentFile();
                File data = ArchiveTransfer.fetch(folder, MuseumNote.FILE, record, (done, total) -> true);
                assertEquals(id, MuseumContent.validate(local, data, id).getString("id"));
            }
        } finally {
            app.deleteSharedPreferences("test-" + dir.getName() + "-museum-notes");
            erase(dir);
        }
    }

    @Test public void museumReadingMustHaveEveryParagraphAndResolvableReference() throws Exception {
        File dir = Files.createTempDirectory(app.getCacheDir().toPath(), "museum-reading").toFile();
        Context local = museumContext(dir);
        try {
            String bundled = ArchiveCatalogue.text(app, "platform-history/doja.json");
            JSONObject story = new JSONObject(bundled).put("id", "card-doja");
            JSONObject part = story.getJSONArray("sections").getJSONObject(0);
            part.getJSONObject("copy").getJSONObject("ja").put("heading", "改訂版");
            installMaterial(local, stageMaterial(local, story));
            JSONObject applied = new JSONObject(bundled);
            MuseumContent.applyCard(local, applied);
            assertEquals("改訂版", applied.getJSONArray("sections").getJSONObject(0)
                    .getJSONObject("copy").getJSONObject("ja").getString("heading"));
            JSONObject broken = new JSONObject(story.toString());
            broken.getJSONArray("sections").getJSONObject(0).getJSONObject("copy")
                    .getJSONObject("ru").getJSONArray("paragraphs").remove(0);
            rejected(() -> installMaterial(local, stageMaterial(local, broken)));
            story.getJSONObject("citations").getJSONArray("card").put(story.getJSONArray("sources").length() + 1);
            rejected(() -> installMaterial(local, stageMaterial(local, story)));
            assertEquals("改訂版", MuseumContent.read(local, "card-doja")
                    .getJSONArray("sections").getJSONObject(0).getJSONObject("copy")
                    .getJSONObject("ja").getString("heading"));
        } finally {
            app.deleteSharedPreferences("test-" + dir.getName() + "-museum-notes");
            erase(dir);
        }
    }

    @Test public void museumDeltaAndRollbackWithoutNetwork() throws Exception {
        File dir = Files.createTempDirectory(app.getCacheDir().toPath(), "museum-cache").toFile();
        Context local = museumContext(dir);
        try {
            JSONObject tour = new GuidedTours(local).tours.get("tour-01");
            String original = tour.getJSONObject("title").getString("ru");
            tour.getJSONObject("title").put("en", "Revision one");
            JSONObject first = stageMaterial(local, tour);
            KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(2048);
            KeyPair key = gen.generateKeyPair();
            JSONObject doc = new JSONObject().put("schemaVersion", 1).put("version", 1)
                    .put("games", new org.json.JSONArray());
            ArchiveFeed feed = new ArchiveFeed(new File(dir, "feed"), key.getPublic().getEncoded(), sign(key, doc));
            assertTrue(feed.accept(sign(key, doc.put("version", 2).put("museum", new org.json.JSONArray().put(first)))));
            installMaterial(local, feed.current().getJSONArray("museum").getJSONObject(0));
            assertTrue(MuseumContent.verified(local, first));
            assertEquals("Revision one", new GuidedTours(museumContext(dir)).tours.get("tour-01").getJSONObject("title").getString("en"));
            tour.getJSONObject("title").put("en", "Revision two");
            JSONObject next = stageMaterial(local, tour);
            assertFalse(MuseumContent.installed(local, next));
            assertTrue(MuseumContent.installed(local, first));
            File target = MuseumContent.file(local, next.getString("sha256"));
            try (RandomAccessFile part = new RandomAccessFile(target.getPath() + ".part", "rw")) { part.write(0); }
            rejected(() -> installMaterial(local, next));
            assertTrue(MuseumContent.verified(local, first));
            installMaterial(local, stageMaterial(local, tour));
            assertEquals("Revision two", new GuidedTours(local).tours.get("tour-01").getJSONObject("title").getString("en"));
            try (RandomAccessFile corrupt = new RandomAccessFile(target, "rw")) { corrupt.write(0); }
            assertFalse(MuseumContent.verified(local, next));
            assertTrue(MuseumContent.installed(local, first));
            assertEquals(original, new GuidedTours(local).tours.get("tour-01").getJSONObject("title").getString("ru"));
            tour.getJSONArray("stops").getJSONObject(1).put("id", "01-01");
            rejected(() -> installMaterial(local, stageMaterial(local, tour)));
            assertTrue(MuseumContent.installed(local, first));

            JSONObject extra = new GuidedTours(local).tours.get("tour-01").put("id", "tour-99");
            org.json.JSONArray stops = extra.getJSONArray("stops");
            for (int i = 0; i < stops.length(); i++) stops.getJSONObject(i).put("id", "99-0" + (i+1));
            try (InputStream in = app.getResources().openRawResource(new GuidedTours(local).cover(app, "tour-01"))) {
                extra.put("cover", Base64.getEncoder().encodeToString(SignedCatalogue.read(in, MuseumContent.LIMIT)));
            }
            installMaterial(local, stageMaterial(local, extra));
            assertTrue(new GuidedTours(museumContext(dir)).tours.containsKey("tour-99"));

            JSONObject card = new JSONObject(ArchiveCatalogue.text(app, "platform-history/java-me.json"));
            String russian = card.getJSONObject("copy").getJSONObject("ru").getString("article");
            JSONObject update = new JSONObject().put("id", "card-java-me").put("copy", new JSONObject()
                    .put("en", new JSONObject().put("headline", "Test").put("article", "Revised article")));
            installMaterial(local, stageMaterial(local, update));
            MuseumContent.applyCard(local, card);
            assertEquals("Revised article", card.getJSONObject("copy").getJSONObject("en").getString("article"));
            assertEquals(russian, card.getJSONObject("copy").getJSONObject("ru").getString("article"));

            JSONObject photo = card.getJSONObject("photo");
            try (InputStream in = app.getAssets().open("museum-photos/java-me.jpg")) {
                photo.put("id", "photo-java-me").put("jpeg", Base64.getEncoder().encodeToString(SignedCatalogue.read(in, MuseumContent.LIMIT)));
                installMaterial(local, stageMaterial(local, photo));
                assertEquals(photo.getString("author"), MuseumContent.read(local, "photo-java-me").getString("author"));
                rejected(() -> installMaterial(local, stageMaterial(local, photo.put("jpeg", "AAAA"))));
            }
        } finally {
            app.deleteSharedPreferences("test-" + dir.getName() + "-museum-notes");
            erase(dir);
        }
    }

    /** Opt-in tester check with an existing queue and an installed game at its head. */
    @Test public void installedDownloadHasInlinePlay() throws Exception {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("downloadProof") != null
                && app.getPackageName().endsWith(".dingoocheck.debug"));
        android.app.Instrumentation runner = InstrumentationRegistry.getInstrumentation();
        android.app.Activity host = runner.startActivitySync(ArchiveActivity.intent(app, "downloads")
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            ArchiveDownloads queue = ArchiveDownloads.get(app, ArchiveSyncJob.preferences(app));
            java.util.List<ArchiveDownloads.Item> recent = queue.list(null);
            assertTrue(recent.size() > 1);
            ArchiveDownloads.Item old = recent.get(recent.size() - 1);
            assertSame(old, queue.list(old.key).get(0));
            assertEquals(recent, queue.list(null));
            assertEquals(recent, queue.list("missing"));
            java.util.concurrent.atomic.AtomicBoolean visible = new java.util.concurrent.atomic.AtomicBoolean();
            for (int attempt = 0; attempt < 100 && !visible.get(); attempt++) {
                android.os.SystemClock.sleep(100);
                runner.runOnMainSync(() -> {
                    android.widget.ListView list = host.findViewById(ru.playsoftware.j2meloader.R.id.archive_items);
                    if (ru.playsoftware.j2meloader.input.DeviceControls.connected(host)
                            && (!list.hasFocus() || list.getSelectedItemPosition() != 0)) return;
                    android.view.View row = list.getChildAt(0);
                    if (row == null) return;
                    java.util.ArrayList<android.view.View> buttons = new java.util.ArrayList<>();
                    row.findViewsWithText(buttons, host.getString(ru.playsoftware.j2meloader.R.string.play),
                            android.view.View.FIND_VIEWS_WITH_TEXT);
                    for (android.view.View button : buttons)
                        if (button instanceof android.widget.Button && button.isShown() && button.isClickable()
                                && !button.isFocusable() && list.getFirstVisiblePosition() == 0) visible.set(true);
                });
            }
            assertTrue("Installed game did not receive its Play button and initial selection", visible.get());
            runner.waitForIdleSync();
            android.os.SystemClock.sleep(350);
            android.graphics.Bitmap bitmap = runner.getUiAutomation().takeScreenshot();
            try (FileOutputStream out = app.openFileOutput("archive-downloads.png", Context.MODE_PRIVATE)) {
                assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out));
            } finally { bitmap.recycle(); }
        } finally { runner.runOnMainSync(host::finish); runner.waitForIdleSync(); }
    }

    @Test public void captureMaterialSettings() throws Exception {
        org.junit.Assume.assumeTrue(InstrumentationRegistry.getArguments().getString("museumProof") != null
                && app.getPackageName().endsWith(".dingoocheck.debug"));
        android.app.Instrumentation runner = InstrumentationRegistry.getInstrumentation();
        android.app.Activity host = runner.startActivitySync(ArchiveActivity.intent(app, "museum-downloads")
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            runner.waitForIdleSync();
            android.os.SystemClock.sleep(1200);
            android.graphics.Bitmap bitmap = runner.getUiAutomation().takeScreenshot();
            try (FileOutputStream out = app.openFileOutput("museum-materials.png", Context.MODE_PRIVATE)) {
                assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out));
            } finally { bitmap.recycle(); }
        } finally { runner.runOnMainSync(host::finish); runner.waitForIdleSync(); }
    }

    @Test public void optedInDailyChecksFollowTheDownloadNetworkPreference() {
        android.content.SharedPreferences test = app.getSharedPreferences("archive-schedule-test", Context.MODE_PRIVATE);
        android.app.job.JobScheduler scheduler = app.getSystemService(android.app.job.JobScheduler.class);
        try {
            test.edit().putBoolean("dailyCatalogue", true).putBoolean("unmetered", true).commit();
            ArchiveSyncJob.configure(app, test);
            android.app.job.JobInfo job = scheduler.getPendingJob(ArchiveSyncJob.ID);
            assertNotNull(job);
            assertTrue(job.isPeriodic());
            assertTrue(job.isPersisted());
            assertEquals(java.util.concurrent.TimeUnit.DAYS.toMillis(1), job.getIntervalMillis());
            assertTrue(job.getRequiredNetwork().hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED));
            test.edit().putBoolean("unmetered", false).commit();
            ArchiveSyncJob.configure(app, test);
            assertFalse(scheduler.getPendingJob(ArchiveSyncJob.ID).getRequiredNetwork()
                    .hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED));
            test.edit().putBoolean("dailyCatalogue", false).commit();
            ArchiveSyncJob.configure(app, test);
            assertNull(scheduler.getPendingJob(ArchiveSyncJob.ID));
            test.edit().putBoolean("dailyMuseum", true).commit();
            ArchiveSyncJob.configure(app, test);
            assertTrue(scheduler.getPendingJob(ArchiveSyncJob.ID).isPeriodic());
        } finally {
            app.deleteSharedPreferences("archive-schedule-test");
            ArchiveSyncJob.configure(app, ArchiveSyncJob.preferences(app));
        }
    }

    @Test public void privateRevisionsRemainIndependentAndRejectPublicOffers() throws Exception {
        File directory = Files.createTempDirectory(app.getCacheDir().toPath(), "tester-catalogue").toFile();
        try {
            KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA"); gen.initialize(2048);
            KeyPair key = gen.generateKeyPair();
            File path = new File(directory, "offers");
            ArchiveFeed feed = new ArchiveFeed(path,key.getPublic().getEncoded());
            JSONObject doc = new JSONObject().put("version",1).put("schemaVersion",1)
                    .put("games",new org.json.JSONArray()).put("updates",new org.json.JSONArray());
            assertTrue(feed.accept(sign(key,doc)));
            // The embedded catalogue can legitimately have no pending APKs.
            String hash = String.join("", java.util.Collections.nCopies(64, "0"));
            JSONObject offer = new JSONObject().put("channel", "public").put("package", "org.example.test")
                    .put("versionCode", 2).put("version", "2").put("minSdk", 29).put("abi", "arm64-v8a")
                    .put("size", 42).put("certificate", hash).put("sha256", hash)
                    .put("url", "https://example.invalid/app.apk").put("notes", "https://example.invalid/notes");
            doc.put("version",2).getJSONArray("updates").put(offer);
            rejected(() -> feed.accept(sign(key,doc)));
            assertEquals(1,feed.current().getLong("version"));
            doc.getJSONArray("updates").getJSONObject(0).put("channel","tester");
            assertTrue(feed.accept(sign(key,doc)));
            assertFalse(new ArchiveFeed(path,key.getPublic().getEncoded()).accept(sign(key,doc)));
        } finally { for (File child : directory.listFiles()) child.delete(); directory.delete(); }
    }

    private static byte[] sign(KeyPair pair, JSONObject doc) throws Exception {
        byte[] key = pair.getPublic().getEncoded();
        byte[] payload = doc.toString().getBytes("UTF-8");
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(pair.getPrivate());
        signer.update(payload);
        StringBuilder fingerprint = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(key))
            fingerprint.append(String.format(java.util.Locale.ROOT, "%02x", b));
        return new JSONObject().put("key", fingerprint.toString())
                .put("payload", Base64.getEncoder().encodeToString(payload))
                .put("signature", Base64.getEncoder().encodeToString(signer.sign())).toString().getBytes("UTF-8");
    }

    @Test public void olderConflictingAndMalformedSignedRevisionsDoNotDisplaceCachedData() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
        gen.initialize(2048);
        KeyPair key = gen.generateKeyPair();
        JSONObject doc = new JSONObject().put("schemaVersion", 1).put("version", 1).put("games", new org.json.JSONArray());
        byte[] baseline = sign(key, doc);
        File dir = Files.createTempDirectory(app.getCacheDir().toPath(), "release-feed").toFile();
        try {
            File cache = new File(dir, "feed");
            ArchiveFeed feed = new ArchiveFeed(cache, key.getPublic().getEncoded(), baseline);
            byte[] update = sign(key, doc.put("version", 2));
            assertTrue(feed.accept(update));
            assertFalse(feed.accept(update));
            rejected(() -> feed.accept(baseline));
            rejected(() -> feed.accept(sign(key, doc.put("extra", "conflict"))));
            rejected(() -> feed.accept(sign(key, doc.put("version", 3).put("updates", new org.json.JSONArray().put(new JSONObject())))));
            assertEquals(2, new ArchiveFeed(cache, key.getPublic().getEncoded(), baseline).current().getInt("version"));
        } finally { erase(dir); }
    }

    @Test public void interruptedTransferResumesOnlyAtExactRange() throws Exception {
        File dir = Files.createTempDirectory(app.getCacheDir().toPath(), "partial").toFile();
        File part = new File(dir, "download.part");
        byte[] bytes = new byte[180000];
        new java.util.Random(31).nextBytes(bytes);
        boolean[] invalid = {false};
        java.net.URL url = new java.net.URL(null, "https://fixture.invalid/file", new java.net.URLStreamHandler() {
            protected java.net.URLConnection openConnection(java.net.URL u) {
                return new javax.net.ssl.HttpsURLConnection(u) {
                    private int offset() {
                        String range = getRequestProperty("Range");
                        return range == null ? 0 : Integer.parseInt(range.substring(6, range.length() - 1));
                    }
                    public int getResponseCode() { return offset() > 0 ? 206 : 200; }
                    public long getContentLengthLong() { return bytes.length - offset(); }
                    public String getHeaderField(String field) {
                        return "bytes " + (invalid[0] ? 0 : offset()) + "-" + (bytes.length - 1) + "/" + bytes.length;
                    }
                    public InputStream getInputStream() { return new ByteArrayInputStream(bytes, offset(), bytes.length - offset()); }
                    public String getCipherSuite() { return "test"; }
                    public java.security.cert.Certificate[] getLocalCertificates() { return null; }
                    public java.security.cert.Certificate[] getServerCertificates() { return null; }
                    public void connect() {}
                    public void disconnect() {}
                    public boolean usingProxy() { return false; }
                };
            }
        });
        try {
            try { ArchiveTransfer.transfer(url, part, bytes.length, (done,total) -> done == 0); fail(); }
            catch (java.util.concurrent.CancellationException expected) { assertTrue(part.length() > 0 && part.length() < bytes.length); }
            long partialSize = part.length();
            invalid[0] = true;
            rejected(() -> ArchiveTransfer.transfer(url, part, bytes.length, (done,total) -> true));
            assertEquals(partialSize, part.length());
            invalid[0] = false;
            ArchiveTransfer.transfer(url, part, bytes.length, (done,total) -> true);
            assertArrayEquals(bytes, Files.readAllBytes(part.toPath()));
        } finally { erase(dir); }
    }

    @Test public void firmwareInspectionKeepsCustomFilesAndSeparatesTheirFormatFromTheBundledHash() throws Exception {
        File library = Files.createTempDirectory(app.getCacheDir().toPath(), "firmware-inspection").toFile();
        try {
            ArchiveCatalogue catalogue = new ArchiveCatalogue(app);
            int checked = 0;
            for (JSONObject resource : catalogue.systems) {
                if (!LibraryNavigation.available(resource.getInt("platform"))) continue;
                ArchiveSystemFile bundled = ArchiveSystemFile.inspect(app.getAssets(), library, resource);
                assertTrue(resource.toString(), bundled.bundled);
                assertEquals(ArchiveSystemFile.Override.ABSENT, bundled.override);
                File custom = new File(library, resource.getString("override"));
                Files.createDirectories(custom.getParentFile().toPath());
                try (InputStream in = app.getAssets().open(resource.getString("asset"))) {
                    Files.copy(in, custom.toPath());
                }
                assertEquals(ArchiveSystemFile.Override.VALID_FORMAT, ArchiveSystemFile.inspect(app.getAssets(), library, resource).override);
                byte[] damaged = {0,1,2,3};
                Files.write(custom.toPath(), damaged);
                ArchiveSystemFile result = ArchiveSystemFile.inspect(app.getAssets(), library, resource);
                assertTrue(result.bundled);
                assertEquals(ArchiveSystemFile.Override.INVALID_FORMAT, result.override);
                assertArrayEquals(damaged, Files.readAllBytes(custom.toPath()));
                JSONObject missing = new JSONObject(resource.toString()).put("asset", "absent/test.bin");
                assertFalse(ArchiveSystemFile.inspect(app.getAssets(), library, missing).bundled);
                JSONObject escape = new JSONObject(resource.toString()).put("override", "../outside");
                rejected(() -> ArchiveSystemFile.inspect(app.getAssets(), library, escape));
                checked++;
            }
            if (ru.playsoftware.j2meloader.BuildConfig.THUMBY_PROBE) assertTrue(checked >= 2);
        } finally { erase(library); }
    }

    private static void erase(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) erase(child);
        assertTrue(file.delete());
    }
}
