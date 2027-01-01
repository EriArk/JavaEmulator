// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import ru.playsoftware.j2meloader.applist.FolderBatch.Item;
import ru.playsoftware.j2meloader.applist.FolderBatch.State;

import static org.junit.Assert.*;

public class FolderBatchRetryTest {
    private final List<Item> retry = new ArrayList<>();

    private static Item game(String name) {
        Item item = new Item(null, new AppItem("pending_" + name, name, "", ""));
        item.state = State.NEW;
        return item;
    }

    @Test public void retryingOneFailureKeepsOtherFailuresAndUnstartedGames() {
        Item a = game("A"), b = game("B"), c = game("C"), d = game("D");
        List<String> progress = new ArrayList<>();
        FolderBatch.runQueue(Arrays.asList(a, b, c, d), retry, () -> progress.size() == 3, (item, i, n) -> {
            progress.add(item.card.getTitle() + i + "/" + n);
            item.state = item == b ? State.INSTALLED : State.FAILED;
        });
        assertEquals(Arrays.asList(a, c, d), retry);
        assertEquals(State.NEW, d.state);

        FolderBatch.Attempt success = (item, i, n) -> {
            progress.add(item.card.getTitle() + i + "/" + n);
            item.state = State.INSTALLED;
        };
        FolderBatch.runQueue(Collections.singletonList(a), retry, () -> false, success);
        assertEquals(Arrays.asList(c, d), retry);
        FolderBatch.runQueue(retry, retry, () -> false, success);
        assertEquals(Arrays.asList("A1/4", "B2/4", "C3/4", "A1/1", "C1/2", "D2/2"), progress);
        assertTrue(retry.isEmpty());
    }

    @Test public void newSelectionRunsAloneAndAppendsOnlyOutstandingWork() {
        Item a = game("A"), b = game("B"), c = game("C"), d = game("D");
        FolderBatch.runQueue(Arrays.asList(b, a), retry, () -> true, (item, i, n) -> fail());
        assertEquals(Arrays.asList(b, a), retry);

        List<Item> started = new ArrayList<>();
        FolderBatch.runQueue(Arrays.asList(c, d), retry, () -> false, (item, i, n) -> {
            started.add(item);
            item.state = item == c ? State.INSTALLED : State.FAILED;
        });
        assertEquals(Arrays.asList(c, d), started);
        assertEquals(Arrays.asList(b, a, d), retry);
    }

    @Test public void repeatedFailureKeepsOrderWithoutRepeatingResolvedItems() {
        Item a = game("A"), b = game("B"), c = game("C");
        b.card.setTitle(a.card.getTitle());
        FolderBatch.Attempt failure = (item, i, n) -> item.state = State.FAILED;
        FolderBatch.runQueue(Arrays.asList(b, a, c), retry, () -> false, failure);
        FolderBatch.runQueue(Collections.singletonList(a), retry, () -> false, failure);
        assertEquals(Arrays.asList(b, a, c), retry);

        List<Item> started = new ArrayList<>();
        FolderBatch.runQueue(retry, retry, () -> started.size() == 2, (item, i, n) -> {
            started.add(item);
            item.state = item == b ? State.PRESENT : State.REVIEW;
        });
        assertEquals(Arrays.asList(b, a), started);
        assertEquals(Collections.singletonList(c), retry);
    }
}
