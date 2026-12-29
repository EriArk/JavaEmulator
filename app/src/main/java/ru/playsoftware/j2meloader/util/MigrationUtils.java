/*
 * Copyright 2018 Nikita Shakarun
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package ru.playsoftware.j2meloader.util;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import android.util.SparseIntArray;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.util.HashSet;

import androidx.preference.PreferenceManager;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.config.ProfilesManager;

import static ru.playsoftware.j2meloader.util.Constants.PREF_DEFAULT_PROFILE;

public class MigrationUtils {

	private static final int VERSION = 4;
	private static final String LEGACY_MAPPINGS = "pref_key_mapping";

	// Version zero stored game settings in Android XML and keypads beside game data.
	// Keep the originals and never replace a game file during a retry.
	private static void copyLegacyFile(File source, File target) throws IOException {
		if (!source.isFile() || !Files.notExists(target.toPath())) return;
		Files.createDirectories(target.getParentFile().toPath());
		Files.copy(source.toPath(), target.toPath());
	}

	private static File[] legacyFiles(File dir) throws IOException {
		if (Files.notExists(dir.toPath())) return new File[0];
		File[] files = dir.listFiles();
		if (files == null) throw new IOException("Cannot read legacy settings directory");
		return files;
	}

	private static void moveConfigs(Context context) throws IOException {
		File prefs = new File(context.getApplicationInfo().dataDir, "shared_prefs");
		for (File source : legacyFiles(prefs)) {
			String name = source.getName();
			if (!name.endsWith(".xml") || name.endsWith("_preferences.xml")) continue;
			String game = name.substring(0, name.length() - 4);
			if (game.isEmpty() || game.equals(".") || game.equals("..")) continue;
			// Unrelated app preferences must stay private.
			if (!new File(Config.getAppDir(), game).isDirectory()
					&& !new File(Config.getDataDir(), game).isDirectory()) continue;
			File dir = new File(Config.getConfigsDir(), game);
			if (Files.notExists(new File(dir, Config.MIDLET_CONFIG_FILE).toPath())
					&& Files.notExists(new File(dir, Config.MIDLET_CONFIG_FILE + ".bak").toPath())) {
				copyLegacyFile(source, new File(dir, "config.xml"));
			}
		}
		for (File dir : legacyFiles(new File(Config.getDataDir()))) {
			copyLegacyFile(new File(dir, Config.MIDLET_KEY_LAYOUT_FILE),
					new File(new File(Config.getConfigsDir(), dir.getName()), Config.MIDLET_KEY_LAYOUT_FILE));
		}
	}

	private static boolean moveDefaultToProfiles() throws IOException {
		File dir = new File(Config.getEmulatorDir(), "default");
		File newDir = new File(Config.getProfilesDir(), "default");
		if (!Files.notExists(newDir.toPath()) || legacyFiles(dir).length == 0) return false;
		// Leave a damaged legacy default at its original path for repair.
		ProfilesManager.loadGameConfig(dir);
		Files.createDirectories(newDir.getParentFile().toPath());
		Files.move(dir.toPath(), newDir.toPath());
		return true;
	}

	// Older preferences also used an array of key/value pairs, sometimes encoded as a string.
	// Reject the whole preference if even one binding is invalid.
	private static SparseIntArray readMappings(String json) throws IOException {
		try (JsonReader input = new JsonReader(new StringReader(json))) {
			if (input.peek() != JsonToken.STRING) return readMappings(input);
			String nested = input.nextString();
			if (input.peek() != JsonToken.END_DOCUMENT) throw new IOException("Trailing mapping data");
			try (JsonReader reader = new JsonReader(new StringReader(nested))) {
				return readMappings(reader);
			}
		}
	}

	private static SparseIntArray readMappings(JsonReader reader) throws IOException {
		SparseIntArray result = new SparseIntArray();
		boolean pairs = reader.peek() == JsonToken.BEGIN_ARRAY;
		if (pairs) reader.beginArray();
		else reader.beginObject();
		while (reader.hasNext()) {
			Integer key = null, value = null;
			if (pairs) {
				reader.beginObject();
				while (reader.hasNext()) {
					String field = reader.nextName();
					if ("key".equals(field) && key == null) key = reader.nextInt();
					else if ("value".equals(field) && value == null) value = reader.nextInt();
					else throw new IOException("Invalid mapping field");
				}
				reader.endObject();
			} else {
				key = Integer.parseInt(reader.nextName());
				value = reader.nextInt();
			}
			if (key == null || value == null || result.indexOfKey(key) >= 0) {
				throw new IOException("Incomplete or duplicate mapping");
			}
			result.put(key, value);
		}
		if (pairs) reader.endArray();
		else reader.endObject();
		if (result.size() == 0 || reader.peek() != JsonToken.END_DOCUMENT) {
			throw new IOException("Invalid key mappings");
		}
		return result;
	}

	private static int findMappings(ProfileModel profile, SparseIntArray bindings) {
		for (int i = 0; i < profile.keyMappingProfiles.size(); i++) {
			SparseIntArray saved = profile.keyMappingProfiles.get(i).mappings;
			if (saved == null || saved.size() != bindings.size()) continue;
			int k = 0;
			while (k < bindings.size() && saved.keyAt(k) == bindings.keyAt(k)
					&& saved.valueAt(k) == bindings.valueAt(k)) k++;
			if (k == bindings.size()) return i;
		}
		return -1;
	}

	private static void moveKeyMappings(SparseIntArray bindings) throws IOException {
		File dir = new File(Config.getProfilesDir(), "default");
		ProfileModel profile = ProfilesManager.loadGameConfig(dir);
		if (profile.version > ProfileModel.VERSION) throw new IOException("Newer profile format");
		profile.ensureKeyMappingProfiles();
		int index = findMappings(profile, bindings);
		boolean select = profile.keyMappings == null && profile.getActiveKeyMappings() == null;
		if (index < 0) {
			// Preserve any existing custom preset, including a preset selected by the user.
			HashSet<String> names = new HashSet<>();
			for (ProfileModel.KeyMappingProfile preset : profile.keyMappingProfiles) names.add(preset.name);
			String name = "Custom";
			for (int n = 2; names.contains(name); n++) name = "Custom " + n;
			index = profile.keyMappingProfiles.size();
			profile.keyMappingProfiles.add(new ProfileModel.KeyMappingProfile(name, bindings));
		} else if (!profile.isNew && !select) {
			return;
		}
		if (select) profile.setActiveKeyMappingProfile(index);
		if (!ProfilesManager.saveConfig(profile)) throw new IOException("Could not save key mappings");
		ProfileModel saved = ProfilesManager.loadGameConfig(dir);
		if (saved.isNew || findMappings(saved, bindings) < 0) throw new IOException("Key mappings missing after save");
	}

	private static void moveDatabase(Context context) {
		File srcDb = new File(context.getApplicationInfo().dataDir, "databases/apps-database.db");
		File dstDb = new File(Config.getEmulatorDir(), "J2ME-apps.db");
		if (srcDb.exists()) {
			try {
				File dstDbShm = new File(dstDb + "-shm");
				File dstDbWal = new File(dstDb + "-wal");
				FileUtils.copyFileUsingChannel(srcDb, dstDb);
				FileUtils.copyFileUsingChannel(new File(srcDb + "-shm"), dstDbShm);
				FileUtils.copyFileUsingChannel(new File(srcDb + "-wal"), dstDbWal);
			} catch (IOException e) {
				e.printStackTrace();
			}
		}
	}

	private static int readVersion(File file) throws IOException {
		int version;
		try (FileInputStream in = new FileInputStream(file)) {
			version = in.read();
		}
		return version;
	}

	private static void writeVersion(File file) throws IOException {
		try (FileOutputStream stream = new FileOutputStream(file)) {
			stream.write(VERSION);
		}
	}

	public static void check(Context context) {
		File file = new File(Config.getEmulatorDir(), "DATA_VERSION");
		try {
			int version = Files.notExists(file.toPath()) ? 0 : readVersion(file);
			if (version < 0 || version >= VERSION) return;
			if (version == 0) moveConfigs(context);
			SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
			String json = prefs.getString(LEGACY_MAPPINGS, null);
			SparseIntArray bindings = json == null ? null : readMappings(json);
			boolean movedDefault = moveDefaultToProfiles();
			if (bindings != null) moveKeyMappings(bindings);
			if (movedDefault || bindings != null) {
				SharedPreferences.Editor edit = prefs.edit();
				if (!prefs.contains(PREF_DEFAULT_PROFILE)) edit.putString(PREF_DEFAULT_PROFILE, "default");
				if (bindings != null) edit.remove(LEGACY_MAPPINGS);
				if (!edit.commit()) throw new IOException("Could not commit profile migration");
			}
			moveDatabase(context);
			writeVersion(file);
		} catch (IOException | RuntimeException e) {
			// Keep the old version so a repaired profile can be retried on the next check.
			Log.w("MigrationUtils", "Could not migrate legacy settings", e);
		}
	}
}
