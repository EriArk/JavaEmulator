// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import android.net.Uri;

import java.util.Locale;

/** Scan-time routing hints only. Reopen and validate the original source at install time. */
public final class FolderPreview {
    public enum Kind { JAR, JAD, ZIP, SEVEN_Z, KJX, MPN, JAM, NATIVE }
    public enum Reason { NONE, AMBIGUOUS, MISSING_JAR, CONFLICT, CORRUPT, UNREADABLE, LIMIT, UNSUPPORTED }

    /** Provider display name and original document URI, even for opaque document IDs. */
    public final String displayName;
    public final Uri uri;
    /** Loose documents only. A paired JAR remains the primary source. */
    public final Uri jarUri, jadUri;
    /** The single candidate in a supported archive, or null. Never a filesystem path to open. */
    public final String archiveEntry;
    public final Kind kind;
    public final Reason reason;
    public final int platform;

    FolderPreview(String displayName, Uri uri, Uri jarUri, Uri jadUri, String archiveEntry,
                  Kind kind, Reason reason, int platform) {
        this.displayName = displayName;
        this.uri = uri;
        this.jarUri = jarUri;
        this.jadUri = jadUri;
        this.archiveEntry = archiveEntry;
        this.kind = kind;
        this.reason = reason;
        this.platform = platform;
    }

    public boolean needsReview() {
        return reason != Reason.NONE;
    }

    static Kind kind(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0) return Kind.NATIVE;
        switch (name.substring(dot + 1).toLowerCase(Locale.ROOT)) {
            case "jar": return Kind.JAR;
            case "jad": return Kind.JAD;
            case "zip": return Kind.ZIP;
            case "7z": return Kind.SEVEN_Z;
            case "kjx": return Kind.KJX;
            case "mpn": return Kind.MPN;
            case "jam": return Kind.JAM;
            default: return Kind.NATIVE;
        }
    }
}
