// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import ru.playsoftware.j2meloader.catalog.ExternalLibrary;

import static org.junit.Assert.*;

public class GameShortcutsTest {
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private static ExternalLibrary.Item card(String path, int shelf, String format) {
        return new ExternalLibrary.Item(path, "Same title", "System", format) {
            @Override public int platformId() { return shelf; }
            @Override public void launch(Activity activity, boolean settings) { fail("Lookup must not start a game"); }
            @Override public void favorite() {}
            @Override public void rename(String title) { setTitle(title); }
        };
    }

    @Test public void identityIncludesVariantShelfAndEditionAndSurvivesRename() throws Exception {
        ExternalLibrary.Item target = card("phone-a/42", 1, "game");
        AppItem otherPhone = card("phone-b/42", 1, "game");
        AppItem otherShelf = card("phone-a/42", 2, "game");
        String id = GameShortcuts.id(context, target, 1);
        target.rename("New name");
        assertSame(target, GameShortcuts.find(context, id, Arrays.asList(otherPhone, otherShelf, target)));
        assertNull(GameShortcuts.find(context, id, Arrays.asList(otherShelf, otherPhone)));
        assertEquals(id, GameShortcuts.id(context, card("phone-a/42", 1, "game"), 1));
        Context variant = new ContextWrapper(context) {
            @Override public String getPackageName() { return "other.variant"; }
        };
        assertNotEquals(id, GameShortcuts.id(variant, target, 1));
        Intent play = GameShortcuts.info(context, target).getIntent();
        assertTrue(GameShortcuts.requested(context, play));
        assertFalse(GameShortcuts.requested(variant, play));
        assertEquals(id, play.getStringExtra(GameShortcuts.EXTRA));
        assertNull(play.getData());
    }

    @Test public void databaseReplacementsAndNonGamesCannotAliasAPlayableCard() {
        AppItem item = new AppItem("library-dir", "Same title", "Author", "1");
        item.setSourceHash("first");
        String first = GameShortcuts.id(context, item, 1);
        item.setSourceHash("second");
        assertNotEquals(first, GameShortcuts.id(context, item, 1));
        item.setPreparationState("indexed");
        assertFalse(GameShortcuts.launchable(context, item, 1));
        assertFalse(GameShortcuts.launchable(context, card("bios", 14, "BIOS"), 14));
        for (String bad : new String[]{null, "", "../game", "file:///sdcard/game.jar", first + "/../other"})
            assertNull(GameShortcuts.find(context, bad, Collections.singletonList(item)));
    }
}
