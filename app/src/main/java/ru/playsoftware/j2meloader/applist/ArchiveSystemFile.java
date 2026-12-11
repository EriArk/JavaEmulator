// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import android.content.res.AssetManager;
import org.json.JSONException;
import org.json.JSONObject;
import ru.playsoftware.j2meloader.catalog.Rp2040SystemImage;
import java.io.*;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import ru.playsoftware.j2meloader.R;

final class ArchiveSystemFile {
    enum Override { ABSENT, PRESENT, VALID_FORMAT, INVALID_FORMAT, UNREADABLE }
    final boolean bundled;
    final String filename;
    final Override override;

    private ArchiveSystemFile(boolean bundled, File file, Override override) {
        this.bundled = bundled;
        this.filename = file.getName();
        this.override = override;
    }

    static ArchiveSystemFile inspect(AssetManager assets, File library, JSONObject descriptor) throws IOException, JSONException {
        File file = new File(library, descriptor.getString("override"));
        if (!file.getCanonicalFile().toPath().startsWith(library.getCanonicalFile().toPath()))
            throw new IOException("Invalid system file path");
        boolean bundled;
        try (InputStream in = assets.open(descriptor.getString("asset"))) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[32768];
            long count = 0;
            for (int n; (n = in.read(buf)) != -1;) {
                digest.update(buf, 0, n);
                count += n;
            }
            StringBuilder hex = new StringBuilder(64);
            for (byte b : digest.digest()) hex.append(String.format(java.util.Locale.ROOT, "%02x", b & 0xff));
            bundled = count == descriptor.getLong("size") && descriptor.getString("sha256").contentEquals(hex);
        } catch (FileNotFoundException e) { bundled = false; }
        catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
        return new ArchiveSystemFile(bundled, file, checkOverride(file, descriptor.optString("id")));
    }

    static final class Selection {
        final int summary;
        final ArchiveSystemFile problem;
        Selection(int summary, ArchiveSystemFile problem) {
            this.summary = summary;
            this.problem = problem;
        }
    }

    static Selection selection(List<ArchiveSystemFile> resources) {
        int overrides = 0;
        for (ArchiveSystemFile resource : resources) {
            if (resource.override == Override.INVALID_FORMAT || resource.override == Override.UNREADABLE
                    || (resource.override == Override.ABSENT && !resource.bundled))
                return new Selection(0, resource);
            if (resource.override != Override.ABSENT) overrides++;
        }
        if (resources.isEmpty()) return new Selection(0, null);
        if (overrides == 0) return new Selection(R.string.resource_using_bundled, null);
        if (overrides == resources.size()) return new Selection(R.string.resource_using_custom, null);
        return new Selection(R.string.resource_using_mixed, null);
    }

    private static Override checkOverride(File file, String id) {
        if (Files.notExists(file.toPath())) return Override.ABSENT;
        if (!file.isFile() || !file.canRead()) return Override.UNREADABLE;
        String expected;
        switch (id) {
            case "thumby.rp2040-boot":
            case "picosystem.rp2040-boot": expected = Rp2040SystemImage.BOOT; break;
            case "thumby.micropython": expected = Rp2040SystemImage.FLASH; break;
            default: return Override.PRESENT;
        }
        try { return expected.equals(Rp2040SystemImage.identify(file.toPath())) ? Override.VALID_FORMAT : Override.INVALID_FORMAT; }
        catch (java.nio.file.AccessDeniedException e) { return Override.UNREADABLE; }
        catch (IOException e) { return Override.INVALID_FORMAT; }
    }
}
