// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import ru.playsoftware.j2meloader.BuildConfig;

import static org.junit.Assert.*;

public class LibraryShelfTest {
    @Test public void externalRefreshIncludesSingleEngineBuilds() {
        boolean expected = false;
        for (int id = 3; id < LibraryQuery.PLATFORMS.length; id++) {
            if (id == 33 || id == 34 || id == 50 || id == 51) continue; // Java carrier shelves
            expected |= LibraryNavigation.available(id);
        }
        assertEquals(expected, LibraryNavigation.hasExternalLibrary());
    }

    @Test public void folderIndexFollowsTheCurrentBuildWithoutChangingStoredRows() {
        AppItem ready = new AppItem("installed", "Installed", "", "");
        AppItem legacy = indexed("pending_abc");
        List<AppItem> stored = new ArrayList<>(Arrays.asList(ready, legacy));
        List<AppItem> expected = new ArrayList<>(stored);
        for (int id : new int[]{15, 28, 29, 37, 38, 41, 42, 43, 52, 53, 67}) {
            AppItem item = indexed("pending_" + id + "_abc");
            stored.add(item);
            boolean enabled = id == 67 ? BuildConfig.BADA_PROBE
                    : id <= 43 || id == 52 ? BuildConfig.GAMEKING_PROBE : BuildConfig.MAME_HANDHELDS_PROBE;
            if (enabled) expected.add(item);
        }
        List<AppItem> original = new ArrayList<>(stored);
        List<AppItem> visible = LibraryQuery.availableDatabaseItems(stored);
        assertEquals(expected, visible);
        assertEquals(original, stored);
        assertEquals(visible, LibraryQuery.select(visible, 0, 0, ""));
    }

    private static AppItem indexed(String path) {
        AppItem item = new AppItem(path, "Folder game", "", "");
        item.setPreparationState("indexed");
        return item;
    }
}
