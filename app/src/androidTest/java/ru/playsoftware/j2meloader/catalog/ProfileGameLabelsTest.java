// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import android.database.sqlite.SQLiteDatabase;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class ProfileGameLabelsTest {
    @Rule public final TemporaryFolder library = new TemporaryFolder(
            InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir());
    private static final String HASH = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private static final String KEY = "import-5ecc06d9-4aec-4cb1-b16a-97d6370d7f40";

    private File file(String name) { return new File(library.getRoot(), name); }
    private File config(String key) { return file("configs/" + key); }
    private Map<File, String> labels(File... dirs) {
        return ProfileGameLabels.load(library.getRoot(), file("phones"), Arrays.asList(dirs));
    }
    private void write(String name, String value) throws Exception {
        File target = file(name);
        Files.createDirectories(target.getParentFile().toPath());
        Files.write(target.toPath(), value.getBytes(StandardCharsets.UTF_8));
    }
    private static void add(SQLiteDatabase db, String id, String title, String author) {
        db.execSQL("INSERT INTO apps VALUES (?,?,?,?)", new Object[]{id, title, author, "1.0"});
    }
    private SQLiteDatabase database(String name) {
        SQLiteDatabase db = SQLiteDatabase.openOrCreateDatabase(file(name), null);
        db.execSQL("CREATE TABLE apps (path TEXT PRIMARY KEY, title TEXT, author TEXT, version TEXT)");
        return db;
    }

    @Test public void usesCatalogueRenameAndNewDbTakesPrecedenceWithoutMigrating() {
        File game = config(KEY);
        try (SQLiteDatabase db = database("J2ME-apps.db")) {
            add(db, KEY, "My Last Move", "AbyssME");
            assertEquals("My Last Move", labels(game).get(game));
            assertFalse(file("abyssme.db").exists());
        }
        try (SQLiteDatabase db = database("abyssme.db")) {
            db.enableWriteAheadLogging();
            add(db, KEY, "Last Move", "AbyssME");
            add(db, "other", "Do not add a row", "");
            Map<File, String> result = labels(game);
            assertEquals(1, result.size());
            assertEquals("Last Move", result.get(game));
            assertEquals(0, db.getVersion());
        }
    }

    @Test public void keepsManagedCardsAndDuplicateTitlesDistinct() throws Exception {
        File handheld = config("gp32-" + HASH);
        write("gp32/packages/" + HASH + "/card.properties", "title=Twin\n");
        try (SQLiteDatabase db = database("abyssme.db")) {
            add(db, KEY, "Twin", "Vendor");
            add(db, "second", "Twin", "Vendor");
            add(db, "third", "Twin · Vendor 1.0 (2)", "");
        }
        Map<File, String> result = labels(handheld, config(KEY), config("second"), config("third"));
        assertEquals("Twin · GP32", result.get(handheld));
        assertEquals("Twin · Vendor 1.0", result.get(config(KEY)));
        assertEquals("Twin · Vendor 1.0 (2)", result.get(config("third")));
        assertEquals(4, new HashSet<>(result.values()).size());
    }

    @Test public void missingOrDamagedMetadataDoesNotHideOtherProfilesOrCreateFiles() throws Exception {
        File bad = config("gp32-" + HASH);
        File good = config("picosystem-" + HASH);
        write("gp32/packages/" + HASH + "/card.properties", "title=\\uXXXX");
        write("picosystem/packages/" + HASH + "/card.properties", "title=Fast lap");
        Map<File, String> result = labels(bad, good, config("orphan"));
        assertEquals("Fast lap", result.get(good));
        assertEquals(bad.getName(), result.get(bad));
        assertEquals("orphan", result.get(config("orphan")));
        assertFalse(file("abyssme.db").exists());
        assertFalse(file("J2ME-apps.db").exists());
        assertFalse(file("configs").exists());
    }

    @Test public void distinguishesSameAppOnTwoVirtualPhones() throws Exception {
        String a = "phones/symbian-systems/abcdef01234/";
        String b = "phones/symbian-systems/123456789ab/";
        for (String system : new String[]{a, b}) {
            write(system + "set.json", "{\"model\":\"N95\"}");
            write(system + "library-titles.json", "{\"titles\":{\"83\":\"Twin\"}}");
        }
        File current = file(a + "profiles/83");
        File legacy = file("phones/symbian-profiles/123456789ab/83");
        Map<File, String> result = labels(current, legacy);
        assertEquals("Twin · N95 (abcdef01)", result.get(current));
        assertEquals("Twin · N95 (12345678)", result.get(legacy));
    }
}
