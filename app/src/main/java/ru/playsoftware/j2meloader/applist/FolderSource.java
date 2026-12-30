// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;

import androidx.annotation.WorkerThread;

import java.util.ArrayList;
import java.util.List;

import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.appsdb.FolderCatalog;

/** Keep the tree URI for access and a separate human-readable label for a missing drive. */
final class FolderSource {
    final Uri uri;
    final String name;
    final String path;
    final boolean online;

    private FolderSource(Uri uri, String name, String path, boolean online) {
        this.uri = uri;
        this.name = name;
        this.path = path;
        this.online = online;
    }

    private static String label(String value) {
        return value == null ? "" : value.replace('\n', ' ').replace('\r', ' ').trim();
    }

    @WorkerThread
    static FolderSource read(Context context, FolderCatalog catalog, Uri uri) {
        String name = label(catalog.name(uri.toString()));
        String path = label(uri.getAuthority());
        boolean online = false;
        try {
            String id = DocumentsContract.getTreeDocumentId(uri);
            String location = label(id);
            if (location.startsWith("primary:"))
                path = context.getString(R.string.storage_internal) + " / " + location.substring(8);
            else if (!location.isEmpty()) path = location.replaceFirst(":", " / ");
            Uri root = DocumentsContract.buildDocumentUriUsingTree(uri, id);
            String[] columns = { Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE };
            try (Cursor cursor = context.getContentResolver().query(root, columns, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    String display = label(cursor.getString(0));
                    if (!display.isEmpty()) name = display;
                    online = Document.MIME_TYPE_DIR.equals(cursor.getString(1));
                }
            }
        } catch (RuntimeException unavailable) {
            // Never discard an inaccessible tree. It can still be forgotten or granted again.
        }
        if (name.isEmpty()) name = path;
        if (path.equals(name)) path = "";
        return new FolderSource(uri, name, path, online);
    }

    @WorkerThread
    static List<FolderSource> readAll(Context app, FolderCatalog catalog) {
        List<FolderSource> result = new ArrayList<>();
        for (String folder : catalog.folders()) {
            if (Thread.currentThread().isInterrupted()) break;
            result.add(read(app, catalog, Uri.parse(folder)));
        }
        result.sort((left, right) -> {
            int order = left.name.compareToIgnoreCase(right.name);
            return order == 0 ? left.path.compareToIgnoreCase(right.path) : order;
        });
        return result;
    }
}
