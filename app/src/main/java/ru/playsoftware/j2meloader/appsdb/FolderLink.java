// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.appsdb;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;

/** A grant-specific way to read one document. Installed games never depend on this row. */
@Entity(tableName = "folder_links", primaryKeys = {"folder", "document"}, indices = @Index("document"))
public final class FolderLink {
    @NonNull public final String folder;
    @NonNull public final String document;
    @NonNull public final String uri;
    public final String indexedTitle;

    public FolderLink(@NonNull String folder, @NonNull String document, @NonNull String uri, String indexedTitle) {
        this.folder = folder;
        this.document = document;
        this.uri = uri;
        this.indexedTitle = indexedTitle;
    }
}
