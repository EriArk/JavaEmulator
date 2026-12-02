/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.storage;

import android.content.Context;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Iterator;

import io.github.eriark.abyssme.storage.StoragePaths;

/** The atomic selection contains the other registered cards and the original library. */
final class CardLibraries {
    private CardLibraries() {}

    static String id(Context context, File path) {
        StorageVolume volume = context.getSystemService(StorageManager.class).getStorageVolume(path);
        return volume != null && volume.isRemovable() ? volume.getUuid() : null;
    }

    private static JSONObject snapshot(JSONObject record) throws JSONException {
        JSONObject copy = new JSONObject(record.toString());
        copy.remove("cards");
        copy.remove("home");
        return copy;
    }

    private static JSONObject cards(JSONObject record) throws JSONException {
        JSONObject cards = record.optJSONObject("cards");
        return cards == null ? new JSONObject() : new JSONObject(cards.toString());
    }

    // A move consumes its source. It must not remain available as a separate card.
    static JSONObject afterMove(JSONObject previous, JSONObject destination, String id) throws JSONException {
        JSONObject cards = cards(previous);
        cards.remove(previous.optString("cardId"));
        if (id != null) {
            cards.remove(id);
            destination.put("cardId",id);
        }
        destination.put("home",previous.optJSONObject("home"));
        return destination.put("cards",cards);
    }

    static JSONObject select(JSONObject previous, JSONObject destination, String oldId) throws JSONException {
        JSONObject registrations = cards(previous);
        if (oldId != null) registrations.put(oldId,snapshot(previous).put("cardId",oldId));
        JSONObject selected = snapshot(destination);
        if (selected.has("cardId")) {
            registrations.remove(selected.getString("cardId"));
            selected.put("home",oldId == null ? snapshot(previous) : previous.optJSONObject("home"));
        }
        return selected.put("cards",registrations);
    }

    static JSONObject registered(JSONObject selection, String id) {
        JSONObject cards = selection.optJSONObject("cards");
        return cards == null ? null : cards.optJSONObject(id);
    }

    // Only one accessible registered replacement is unambiguous. A blank card
    // never becomes the active library just because Android mounted it.
    static JSONObject replacement(Context c, JSONObject current) {
        if (!current.has("cardId") || StoragePaths.available(c,current)) return null;
        JSONObject cards = current.optJSONObject("cards"), candidate = null;
        if (cards != null) for (Iterator<String> it = cards.keys(); it.hasNext();) {
            JSONObject item = cards.optJSONObject(it.next());
            if (item == null || !StoragePaths.available(c,item)) continue;
            if (candidate != null) return null;
            candidate = item;
        }
        return candidate;
    }

    static JSONObject openOrCreate(Context c, File media, String expectedId) throws Exception {
        if (!expectedId.equals(id(c,media)) || !LibraryDestination.usable(media))
            throw new IOException("The selected card is unavailable.");
        File root = new File(media,"AbyssME-Card");
        JSONObject record = new JSONObject().put("root",root.getPath()).put("volume",media.getPath()).put("cardId",expectedId);
        if (StoragePaths.available(c,record)) return record;
        if (!root.mkdir()) throw new IOException("The card library folder already exists and could not be opened. Its contents were preserved.");
        File library = new File(root,"library"), phones = new File(root,"phones"), marker = new File(root,".verified");
        try {
            if (!library.mkdir() || !phones.mkdir() || !marker.createNewFile()) throw new IOException("Cannot prepare the card library.");
            try (FileOutputStream out = new FileOutputStream(marker)) { out.write(1); out.getFD().sync(); }
        } catch (IOException failure) {
            marker.delete(); phones.delete(); library.delete(); root.delete();
            throw failure;
        }
        return record;
    }
}
