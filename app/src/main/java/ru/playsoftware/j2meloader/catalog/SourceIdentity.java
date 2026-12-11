/*
 * Copyright 2026
 * Licensed under the Apache License, Version 2.0
 */

package ru.playsoftware.j2meloader.catalog;

import android.net.Uri;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.nio.charset.StandardCharsets;

public final class SourceIdentity {
	private SourceIdentity() {
	}

	public static String key(Uri uri) {
		if (uri == null) {
			return null;
		}
		if ("file".equalsIgnoreCase(uri.getScheme())) {
			try {
				return Uri.fromFile(new File(uri.getPath()).getCanonicalFile()).toString();
			} catch (IOException ignored) {
				return uri.normalizeScheme().toString();
			}
		}
		return uri.normalizeScheme().buildUpon().fragment(null).build().toString();
	}

	/** Comparison key for an installed card and a folder index row. Keep the original URI for access. */
	public static String libraryKey(String key) {
		if (key == null || !key.startsWith("content://")) return key;
		Uri uri = Uri.parse(key);
		if (uri.getEncodedQuery() != null) return key;
		java.util.List<String> segments = uri.getPathSegments();
		boolean treeDocument = segments.size() == 4 && "tree".equals(segments.get(0))
				&& "document".equals(segments.get(2));
		boolean document = segments.size() == 2 && "document".equals(segments.get(0));
		if (!treeDocument && !document) return key;
		return android.provider.DocumentsContract.buildDocumentUri(uri.getAuthority(),
				segments.get(segments.size() - 1)).toString();
	}

	public static String sha256(File file) throws IOException {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			byte[] buffer = new byte[64 * 1024];
			try (FileInputStream input = new FileInputStream(file)) {
				int read;
				while ((read = input.read(buffer)) != -1) {
					digest.update(buffer, 0, read);
				}
			}
			return hex(digest.digest());
		} catch (NoSuchAlgorithmException impossible) {
			throw new AssertionError(impossible);
		}
	}

    /** Fingerprint bytes on the way into staging, before a provider normalizes its package. */
    public static String copyAndHash(java.io.InputStream input, File destination) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            java.nio.file.Files.copy(new java.security.DigestInputStream(input, digest), destination.toPath());
            return hex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) result.append(Character.forDigit((b & 255) >>> 4,16)).append(Character.forDigit(b & 15,16));
        return result.toString();
    }

	public static String shortId(String value) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
			StringBuilder result = new StringBuilder(16);
			for (int i = 0; i < 8; i++) {
				result.append(String.format("%02x", hash[i] & 0xff));
			}
			return result.toString();
		} catch (NoSuchAlgorithmException impossible) {
			throw new AssertionError(impossible);
		}
	}
}
