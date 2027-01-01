// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static ru.playsoftware.j2meloader.applist.ArchiveUpdates.Check.*;
import static ru.playsoftware.j2meloader.applist.ArchiveUpdates.checkFor;

public class ArchiveUpdateCheckTest {
    private static final String FEED = "https://example.org/tester";

    @Test public void ordinaryArchiveAlwaysRefreshesThePublicCatalogue() {
        for (boolean build : new boolean[] {false, true})
            for (boolean selected : new boolean[] {false, true})
                for (String endpoint : new String[] {"", FEED})
                    assertEquals(PUBLIC, checkFor(false, build, selected, endpoint));
    }

    @Test public void otherEditionNeverSilentlyFallsBackOrPromptsForItsFeed() {
        for (String endpoint : new String[] {"", FEED}) {
            assertEquals(OTHER_EDITION, checkFor(true, false, true, endpoint));
            assertEquals(OTHER_EDITION, checkFor(true, true, false, endpoint));
        }
    }

    @Test public void publicNeverNeedsOrUsesTheTesterAddress() {
        assertEquals(PUBLIC, checkFor(true, false, false, ""));
        assertEquals(PUBLIC, checkFor(true, false, false, FEED));
    }

    @Test public void testerRequiresAnAddressAndThenOnlyChecksItsOwnFeed() {
        assertEquals(NEEDS_ADDRESS, checkFor(true, true, true, ""));
        assertEquals(NEEDS_ADDRESS, checkFor(true, true, true, "  "));
        assertEquals(TESTER, checkFor(true, true, true, FEED));
    }

    @Test public void onlyTheSelectedEditionObservesItsSuccessfulCheck() {
        for (ArchiveUpdates.Check route : ArchiveUpdates.Check.values()) {
            assertEquals(route == PUBLIC, route.observes("lastCatalogueCheck"));
            assertEquals(route == TESTER, route.observes("lastTesterCheck"));
        }
    }

    @Test public void notificationsAndSettingsDoNotSignalNewOffers() {
        for (ArchiveUpdates.Check route : ArchiveUpdates.Check.values())
            for (String key : new String[] {"lastNotifiedBuild", "testerUpdates", "testerFeedUrl", "dailyCatalogue", null})
                assertFalse(route.observes(key));
    }
}
