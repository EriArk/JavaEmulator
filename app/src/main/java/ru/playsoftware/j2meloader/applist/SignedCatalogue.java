// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.applist;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class SignedCatalogue {
    static final int LIMIT = 4 * 1024 * 1024;
    private SignedCatalogue() {}

    static byte[] read(InputStream stream, int limit) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        for (int n; (n = stream.read(buf)) != -1;) {
            if (n > limit - bytes.size()) throw new IOException("Catalogue exceeds size limit");
            bytes.write(buf, 0, n);
        }
        return bytes.toByteArray();
    }

    static JSONObject verify(byte[] envelope, byte[] key) throws IOException {
        try {
            JSONObject outer = new JSONObject(new String(envelope, StandardCharsets.UTF_8));
            byte[] payload = Base64.getDecoder().decode(outer.getString("payload"));
            byte[] signature = Base64.getDecoder().decode(outer.getString("signature"));
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(key);
            StringBuilder keyId = new StringBuilder(64);
            for (byte b : digest) keyId.append(String.format(java.util.Locale.ROOT, "%02x", b));
            if (!keyId.toString().equals(outer.getString("key"))) throw new IOException("Unknown catalogue key");
            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(key)));
            verifier.update(payload);
            if (!verifier.verify(signature)) throw new IOException("Invalid catalogue signature");
            JSONObject document = new JSONObject(new String(payload, StandardCharsets.UTF_8));
            if (document.getInt("schemaVersion") != 1 || document.getLong("version") < 1) throw new IOException("Unsupported catalogue version");
            HashSet<String> ids = new HashSet<>();
            JSONArray games = document.getJSONArray("games");
            for (int i = 0; i < games.length(); i++) {
                JSONObject game = games.getJSONObject(i);
                EditionMedia.validate(game);
                if (game.has("sources")) MuseumContent.checkSources(game);
                String id = game.getString("id");
                if (!ids.add(id) || !id.matches("[a-z0-9]+(?:[.-][a-z0-9]+)*")
                        || !game.getString("file").matches("[a-zA-Z0-9_-][a-zA-Z0-9_.-]*")
                        || !game.getString("sha256").matches("[0-9a-f]{64}")
                        || game.getLong("size") < 1 || game.getInt("platform") < 1)
                    throw new IOException("Invalid game package " + id);
                for (String field : new String[]{"title", "version", "license", "notice", "author"})
                    if (game.getString(field).trim().isEmpty()) throw new IOException("Missing " + field);
                for (String field : new String[]{"url", "source"}) {
                    URI uri = URI.create(game.getString(field));
                    if (!"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null)
                        throw new IOException("Invalid HTTPS address");
                }
            }
            JSONArray museum = document.optJSONArray("museum");
            if (document.has("museum") && museum == null) throw new IOException("Invalid exhibit list");
            Set<String> exhibitIds = new HashSet<>();
            for (int i = 0; museum != null && i < museum.length(); i++) {
                JSONObject exhibit = museum.getJSONObject(i);
                String id = exhibit.getString("id");
                URI address = URI.create(exhibit.getString("url"));
                if (!exhibitIds.add(id) || !id.matches("[a-z0-9]+(?:-[a-z0-9]+)*")
                        || exhibit.getString("title").trim().isEmpty()
                        || exhibit.getLong("size") < 1 || exhibit.getLong("size") > MuseumContent.LIMIT
                        || !exhibit.getString("sha256").matches("[0-9a-f]{64}")
                        || !"https".equals(address.getScheme()) || address.getHost() == null || address.getUserInfo() != null)
                    throw new IOException("Invalid exhibit update");
            }
            JSONArray resources = document.optJSONArray("systemResources");
            if (document.has("systemResources") && resources == null) throw new IOException("Invalid system resources");
            Set<String> resourceIds = new HashSet<>();
            for (int i = 0; resources != null && i < resources.length(); i++) {
                JSONObject resource = resources.getJSONObject(i);
                String id = resource.getString("id");
                if (!resourceIds.add(id) || !id.matches("[a-z0-9]+(?:[.-][a-z0-9]+)*")
                        || resource.getLong("size") <= 0 || resource.getInt("platform") < 1
                        || !resource.getString("sha256").matches("[0-9a-f]{64}")
                        || resource.getString("license").trim().isEmpty())
                    throw new IOException("Invalid system resource");
                for (String field : new String[]{"asset", "override"}) {
                    if (!resource.getString(field).matches("[a-zA-Z0-9_-][a-zA-Z0-9_.-]*(?:/[a-zA-Z0-9_-][a-zA-Z0-9_.-]*)+"))
                        throw new IOException("Invalid system resource path");
                }
                URI source = URI.create(resource.getString("source"));
                if (!"https".equals(source.getScheme()) || source.getHost() == null || source.getUserInfo() != null)
                    throw new IOException("Invalid system resource source");
            }
            JSONArray updates = document.optJSONArray("updates");
            if (document.has("updates") && updates == null) throw new IOException("Invalid update list");
            Set<String> releases = new HashSet<>();
            for (int i = 0; updates != null && i < updates.length(); i++) {
                JSONObject update = updates.getJSONObject(i);
                String channel = update.getString("channel"), abi = update.getString("abi");
                String pkg = update.getString("package");
                if (!(channel.equals("public") || channel.equals("tester"))
                        || !(abi.equals("arm64-v8a") || abi.equals("armeabi-v7a"))
                        || !pkg.matches("[a-z][a-z0-9_]*(?:\\.[a-z][a-z0-9_]*)+")
                        || !update.getString("certificate").matches("[0-9a-f]{64}")
                        || !update.getString("sha256").matches("[0-9a-f]{64}")
                        || update.getLong("size") < 1 || update.getLong("versionCode") < 1
                        || update.getInt("minSdk") < 1 || update.getString("version").trim().isEmpty()
                        || !releases.add(channel + "/" + pkg + "/" + abi + "/" + update.getLong("versionCode")))
                    throw new IOException("Invalid app update");
                for (String field : new String[]{"url", "notes"}) {
                    URI uri = URI.create(update.getString(field));
                    if (!"https".equals(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null)
                        throw new IOException("Invalid app update URL");
                }
            }
            return document;
        } catch (GeneralSecurityException | IllegalArgumentException | JSONException e) {
            throw new IOException("Invalid catalogue", e);
        }
    }
}
