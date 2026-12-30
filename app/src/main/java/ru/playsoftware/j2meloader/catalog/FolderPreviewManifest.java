// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import android.net.Uri;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.util.Locale;

import ru.playsoftware.j2meloader.catalog.FolderPreview.Reason;

/** Only the short fields needed before installation. No descriptor bytes survive the read. */
final class FolderPreviewManifest {
    String title = "", author = "", version = "";
    private String firstTitle = "";
    String icon, firstIcon, jarName;
    boolean localTarget;
    int jarSize;
    Reason reason = Reason.NONE;

    static FolderPreviewManifest parse(String text, boolean jad) throws IOException {
        FolderPreviewManifest result = new FolderPreviewManifest();
        if (text.startsWith("\ufeff")) text = text.substring(1);
        BufferedReader lines = new BufferedReader(new StringReader(text));
        StringBuilder attribute = new StringBuilder();
        String line;
        while ((line = lines.readLine()) != null) {
            GameFolderIndexer.checkCancelled();
            if (line.startsWith(" ") && attribute.length() != 0) {
                attribute.append(line, 1, line.length());
                continue;
            }
            if (attribute.length() != 0) {
                result.add(attribute.toString());
                attribute.setLength(0);
                // Individual file sections cannot override the JAR's main attributes.
                if (!jad && line.isEmpty()) break;
            }
            attribute.append(line);
        }
        if (attribute.length() != 0) result.add(attribute.toString());
        if (result.title.isEmpty() || result.author.isEmpty() || result.version.isEmpty()
                || (jad && (result.jarName == null || result.jarSize <= 0))) {
            result.reason = Reason.CORRUPT;
        }
        if (result.title.isEmpty()) result.title = result.firstTitle;
        return result;
    }

    private void add(String attribute) {
        int colon = attribute.indexOf(':');
        if (colon < 1) return;
        String value = attribute.substring(colon + 1).trim();
        switch (attribute.substring(0, colon).trim().toLowerCase(Locale.ROOT)) {
            case "midlet-name": title = label(value); break;
            case "midlet-vendor": author = label(value); break;
            case "midlet-version": version = label(value); break;
            case "midlet-icon": icon = iconName(value); break;
            case "midlet-1":
                int first = value.indexOf(',');
                int second = value.indexOf(',', first + 1);
                if (first >= 0 && second > first) {
                    firstTitle = label(value.substring(0, first).trim());
                    firstIcon = iconName(value.substring(first + 1, second).trim());
                }
                break;
            case "midlet-jar-url":
                // Never dereference a URL or traverse a descriptor-supplied path.
                if (value.length() <= 1024) {
                    Uri uri = Uri.parse(value);
                    String leaf = uri.getLastPathSegment();
                    if (leaf != null && leaf.toLowerCase(Locale.ROOT).endsWith(".jar")
                            && leaf.indexOf('/') < 0 && leaf.indexOf('\\') < 0) {
                        jarName = leaf;
                        localTarget = uri.getScheme() == null && uri.getAuthority() == null
                                && (leaf.equals(uri.getPath()) || ("./" + leaf).equals(uri.getPath()));
                    }
                }
                break;
            case "midlet-jar-size":
                try { jarSize = Integer.parseInt(value); }
                catch (NumberFormatException ignored) { jarSize = -1; }
                break;
        }
    }

    private static String label(String value) {
        if (value.length() > 256) return "";
        for (int i = 0; i < value.length(); i++) {
            if (Character.isISOControl(value.charAt(i))) return "";
        }
        return value;
    }

    private static String iconName(String path) {
        if (path.length() > 512) return null;
        path = path.replace('\\', '/');
        int start = 0;
        while (start < path.length() && path.charAt(start) == '/') start++;
        path = path.substring(start);
        if (path.isEmpty() || path.contains(":") || ("/" + path + "/").contains("/../")) return null;
        return path;
    }

    boolean conflicts(FolderPreviewManifest other, long length) {
        return (!title.isEmpty() && !other.title.isEmpty() && !title.equals(other.title))
                || (!author.isEmpty() && !other.author.isEmpty() && !author.equals(other.author))
                || (!version.isEmpty() && !other.version.isEmpty() && !version.equals(other.version))
                || (jarSize > 0 && length != jarSize);
    }
}
