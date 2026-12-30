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

package ru.playsoftware.j2meloader.config;

import android.os.Build;
import android.util.Log;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;

import javax.microedition.lcdui.keyboard.VirtualKeyboard;
import javax.microedition.util.ContextHolder;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import ru.playsoftware.j2meloader.util.FileUtils;
import ru.playsoftware.j2meloader.util.XmlUtils;

public class ProfilesManager {

	private static final String TAG = ProfilesManager.class.getName();
	private static final Gson gson = new GsonBuilder().setPrettyPrinting().create();

	static ArrayList<Profile> getProfiles() {
		File root = new File(Config.getProfilesDir());
		return getList(root);
	}

	@NonNull
	private static ArrayList<Profile> getList(File root) {
		File[] dirs = root.listFiles();
		if (dirs == null) {
			return new ArrayList<>();
		}
		int size = dirs.length;
		Profile[] profiles = new Profile[size];
		for (int i = 0; i < size; i++) {
			profiles[i] = new Profile(dirs[i].getName());
		}
		return new ArrayList<>(Arrays.asList(profiles));
	}

	static void load(Profile from, String toPath, boolean config, boolean keyboard)
			throws IOException {
		if (!config && !keyboard) {
			return;
		}
		File dstConfig = new File(toPath, Config.MIDLET_CONFIG_FILE);
		File dstKeyLayout = new File(toPath, Config.MIDLET_KEY_LAYOUT_FILE);
		if (config) {
			File source = from.getConfig();
			if (source.exists()) {
				// Reject a damaged preset before opening either destination for writing.
				readProfile(source);
				if (!source.equals(dstConfig)) FileUtils.copyFileUsingChannel(source, dstConfig);
			} else {
				ProfileModel params = readConfig(from.getDir(), null);
				if (params == null) throw new FileNotFoundException(source.getPath());
				params.dir = dstConfig.getParentFile();
				if (!saveConfig(params)) throw new IOException("Could not apply profile");
			}
		}
		if (keyboard && !from.getKeyLayout().equals(dstKeyLayout)) {
			FileUtils.copyFileUsingChannel(from.getKeyLayout(), dstKeyLayout);
		}
	}

	static void save(Profile profile, String fromPath, boolean config, boolean keyboard)
			throws IOException {
		if (!config && !keyboard) {
			return;
		}
		profile.create();
		File srcConfig = new File(fromPath, Config.MIDLET_CONFIG_FILE);
		File srcKeyLayout = new File(fromPath, Config.MIDLET_KEY_LAYOUT_FILE);
		try {
			if (config) FileUtils.copyFileUsingChannel(srcConfig, profile.getConfig());
			if (keyboard) FileUtils.copyFileUsingChannel(srcKeyLayout, profile.getKeyLayout());
		} catch (FileNotFoundException e) {
			e.printStackTrace();
		}
	}

	@Nullable
	public static ProfileModel loadConfig(File dir) {
		try {
			return readConfig(dir, null);
		} catch (IOException e) {
			Log.e(TAG, "loadConfig: ", e);
			return null;
		}
	}

	// Only a confirmed absence permits an older format or a default profile.
	private static File configFile(File dir) {
		File file = new File(dir, Config.MIDLET_CONFIG_FILE);
		if (!java.nio.file.Files.notExists(file.toPath())
				|| !java.nio.file.Files.notExists(new File(file.getPath() + ".bak").toPath())) {
			return file;
		}
		File legacy = new File(dir, "config.xml");
		return java.nio.file.Files.notExists(legacy.toPath()) ? null : legacy;
	}

	private static ProfileModel readProfile(File file) throws IOException {
		ProfileModel params;
		try {
			if ("config.xml".equals(file.getName())) {
				try (FileInputStream in = new FileInputStream(file)) {
					params = gson.fromJson(gson.toJsonTree(XmlUtils.readMapXml(in)), ProfileModel.class);
				}
			} else {
				try (java.io.InputStreamReader reader = new java.io.InputStreamReader(
						new android.util.AtomicFile(file).openRead(), java.nio.charset.StandardCharsets.UTF_8)) {
					params = gson.fromJson(reader, ProfileModel.class);
				}
			}
		} catch (Exception e) {
			throw new IOException("Could not read existing game settings", e);
		}
		if (params == null) throw new IOException("Empty game settings");
		return params;
	}

	private static ProfileModel readConfig(File dir, File defaults) throws IOException {
		File file = configFile(dir);
		boolean useDefaults = file == null && defaults != null;
		if (useDefaults) file = configFile(defaults);
		ProfileModel params = file == null ? null : readProfile(file);
		if (useDefaults) {
			// Validate before copying. A game can already have its own keypad without a config.
			File layout = new File(defaults, Config.MIDLET_KEY_LAYOUT_FILE);
			File target = new File(dir, Config.MIDLET_KEY_LAYOUT_FILE);
			if (layout.isFile() && java.nio.file.Files.notExists(target.toPath())) {
				java.nio.file.Files.copy(layout.toPath(), target.toPath());
			}
			if (file != null) {
				File destination = new File(dir, file.getName());
				java.nio.file.Files.copy(file.toPath(), destination.toPath());
				file = destination;
			}
		}
		if (params == null) return null;
		params.dir = dir;
		if ("config.xml".equals(file.getName())) {
			// Fix keyboard shape for old configs.
			if (params.vkType == 1 || params.vkType == 2) {
				params.vkButtonShape = VirtualKeyboard.ROUND_RECT_SHAPE;
			}
			if (saveConfig(params) && file.delete()) {
				Log.d(TAG, "loadConfig: old config file deleted");
			}
		}
		int loadedVersion = params.version;
		switch (params.version) {
			case 0:
				if (params.hwAcceleration) {
					params.graphicsMode = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ? 2 : 3;
				}
				updateSystemProperties(params);
			case 1:
				params.fontAA = true;

			case 2:
				if (params.screenScaleToFit) {
					if (params.screenKeepAspectRatio) {
						params.screenScaleType = 1;
					} else {
						params.screenScaleType = 2;
					}
				} else {
					params.screenScaleType = 0;
				}
				params.screenGravity = 1;

				params.version = ProfileModel.VERSION;
				ProfilesManager.saveConfig(params);
				break;
		}
		params.ensureKeyMappingProfiles();
		if (loadedVersion < ProfileModel.VERSION) {
			params.version = ProfileModel.VERSION;
			ProfilesManager.saveConfig(params);
		}
		SharedProfiles.resolve(params, true);
		return params;
	}

	/** A new game stays in memory until its host has applied platform settings. */
	public static ProfileModel loadGameConfig(File dir) throws IOException {
		return loadGameConfig(dir, null);
	}

	static ProfileModel loadGameConfig(File dir, File defaults) throws IOException {
		java.nio.file.Files.createDirectories(dir.toPath());
		ProfileModel profile = readConfig(dir, defaults);
		return profile == null ? new ProfileModel(dir) : profile;
	}

	public static ProfileModel openGameConfig(File dir) throws IOException {
		ProfileModel profile = loadGameConfig(dir);
		if (profile.isNew && !saveConfig(profile)) {
			throw new IOException("Could not initialize game settings");
		}
		return profile;
	}

	public static boolean saveConfig(ProfileModel p) {
		// Runtime helpers may request autosave while a reversible preview is active.
		if (isPreview(p)) return true;
		if (p.dir == null || !p.dir.isDirectory()) return false;
		SharedProfiles.prepareSave(p);
		android.util.AtomicFile file = new android.util.AtomicFile(new File(p.dir, Config.MIDLET_CONFIG_FILE));
		java.io.FileOutputStream stream = null;
		try {
			stream = file.startWrite();
			stream.write(gson.toJson(p).getBytes(java.nio.charset.StandardCharsets.UTF_8));
			file.finishWrite(stream);
			return true;
		} catch (Exception e) {
			file.failWrite(stream);
			Log.e(TAG, "saveConfig: ", e);
		}
		return false;
	}

	public static ProfileModel copy(ProfileModel source) {
		ProfileModel result = gson.fromJson(gson.toJson(source), ProfileModel.class);
		result.dir = source.dir;
        result.platformControls = source.platformControls;
        result.usesTouchDefault = source.usesTouchDefault;
        result.copyAutomaticUnbound(source);
        result.sharedRoot = source.sharedRoot;
        result.sharedSnapshot = source.sharedSnapshot == null ? null : source.sharedSnapshot.deepCopy();
		return result;
	}

	/** Preserve the model identity held by the touch deck and runtime. */
	public static void copyInto(ProfileModel source, ProfileModel destination) {
		ProfileModel detached = copy(source);
        destination.sharedSnapshot = detached.sharedSnapshot;
        destination.sharedRoot = detached.sharedRoot;
		try {
			for (java.lang.reflect.Field field : ProfileModel.class.getFields()) {
				int modifiers = field.getModifiers();
				if (!java.lang.reflect.Modifier.isStatic(modifiers)
						&& !java.lang.reflect.Modifier.isTransient(modifiers)) field.set(destination, field.get(detached));
			}
		} catch (IllegalAccessException e) { throw new IllegalStateException(e); }
	}

	public static boolean isPreview(ProfileModel p) { return p.previewBaseline != null; }

	public static boolean previewNeedsRestart(ProfileModel p) {
		ProfileModel old = p.previewBaseline;
		return old != null && (old.graphicsMode != p.graphicsMode || old.immediateMode != p.immediateMode
				|| old.parallelRedrawScreen != p.parallelRedrawScreen
				|| !java.util.Objects.equals(old.systemProperties, p.systemProperties));
	}

	public static void beginPreview(ProfileModel p) {
		if (!isPreview(p)) p.previewBaseline = copy(p);
	}

	public static void undoPreview(ProfileModel p) {
		if (!isPreview(p)) return;
		copyInto(p.previewBaseline, p);
		p.previewBaseline = null;
	}

	public static boolean keepPreview(ProfileModel p) {
		ProfileModel baseline = p.previewBaseline;
		p.previewBaseline = null;
		if (saveConfig(p)) return true;
		p.previewBaseline = baseline;
		return false;
	}

	public static void updateSystemProperties(ProfileModel params) {
		String defaultProperties = ContextHolder.getAssetAsString("defaults/system.props");
		String properties = params.systemProperties;
		StringBuilder sb = new StringBuilder();
		if (properties == null) {
			params.systemProperties = defaultProperties;
			return;
		}
		sb.append(properties);
		String[] defaults = defaultProperties.split("[\\n\\r]+");
		for (String line : defaults) {
			if (properties.contains(line.substring(0, line.indexOf(':')))) continue;
			sb.append(line).append('\n');
		}
		params.systemProperties = sb.toString();
	}
}
