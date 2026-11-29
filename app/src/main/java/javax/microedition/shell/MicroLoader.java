/*
 * Copyright 2018-2021 Nikita Shakarun
 * Copyright 2019-2023 Yury Kharchenko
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

package javax.microedition.shell;

import static android.os.Build.VERSION.SDK_INT;
import static android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE;

import android.content.Context;
import android.os.Environment;
import android.os.StrictMode;
import android.util.Log;
import android.util.SparseIntArray;
import android.view.KeyEvent;

import androidx.core.content.ContextCompat;

import org.acra.ACRA;
import org.acra.ErrorReporter;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.math.BigInteger;
import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.event.EventQueue;
import javax.microedition.lcdui.keyboard.KeyMapper;
import javax.microedition.lcdui.keyboard.VirtualKeyboard;
import javax.microedition.m3g.Graphics3D;
import javax.microedition.midlet.MIDlet;
import javax.microedition.util.ContextHolder;

import io.reactivex.SingleObserver;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.schedulers.Schedulers;
import kotlin.io.ConstantsKt;
import kotlin.io.FilesKt;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.config.Config;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.config.ProfilesManager;
import ru.playsoftware.j2meloader.config.ShaderInfo;
import ru.playsoftware.j2meloader.util.Constants;
import ru.playsoftware.j2meloader.util.FileUtils;
import ru.playsoftware.j2meloader.util.IOUtils;
import ru.woesss.j2me.jar.Descriptor;

public class MicroLoader {
	private static final String TAG = MicroLoader.class.getName();

	private final File appDir;
    private final boolean ezplusKeys;
	private final Context context;
	private final String workDir;
	private final String appDirName;
	private ProfileModel params;
	private int detectedScreenWidth;
	private int detectedScreenHeight;
	private static final int[] QUICK_SCALE_RATIOS = {70, 85, 100};
	static final int DISPLAY_PRESET_PIXEL = 0;
	static final int DISPLAY_PRESET_SMOOTH = 1;
	static final int DISPLAY_PRESET_SHARP = 2;
	static final int DISPLAY_PRESET_FULL = 3;

	MicroLoader(Context context, String appPath) {
		this.context = context;
		this.appDir = new File(appPath);
        ezplusKeys = ru.playsoftware.j2meloader.BuildConfig.EZPLUS_PROBE &&
                (new File(appDir, ".ezplus").isFile() || ru.playsoftware.j2meloader.catalog.EzplusPackages.isKjx(
                        ru.playsoftware.j2meloader.catalog.SourceHints.read(appDir)));
		File converted = appDir.getParentFile();
		if (converted == null)
			throw new NullPointerException("Can't access to parent of " + appPath);
		workDir = converted.getParent();
		appDirName = appDir.getName();
	}

	/** Prepare cached executable code without constructing a MIDlet or changing its saves. */
	public static void prepareNetworkCode(File app, File cache) throws IOException {
		GuestDex.prepare(app, cache, new File(app, Config.MIDLET_DEX_FILE));
	}

	public boolean init() {
		File config = new File(workDir + Config.MIDLET_CONFIGS_DIR + appDirName);
		this.params = ProfilesManager.loadConfig(config);
		if (params == null) {
			return false;
		}
		try { ru.playsoftware.j2meloader.config.SettingsTrial.claim(params); }
		catch (IOException e) { Log.w(TAG, "Discarding invalid settings trial", e); }
		detectedScreenWidth = params.detectedScreenWidth > 0 ? params.detectedScreenWidth : params.screenWidth;
		detectedScreenHeight = params.detectedScreenHeight > 0 ? params.detectedScreenHeight : params.screenHeight;
		Display.initDisplay();
		Graphics3D.initGraphics3D();
		File cacheDir = ContextHolder.getCacheDir();
		// Some phones return null here
		if (cacheDir != null && cacheDir.exists()) {
			FileUtils.clearDirectory(cacheDir);
		}
		File internalDriveDir = new File(Config.getFsInternalDir());
		if (!internalDriveDir.exists()) {
			internalDriveDir.mkdirs();
		}
		File externalDriveDir = new File(Config.getFsExternalDir());
		if (!externalDriveDir.exists()) {
			externalDriveDir.mkdirs();
		}
		StrictMode.ThreadPolicy policy = new StrictMode.ThreadPolicy.Builder()
				.permitNetwork()
				.penaltyLog()
				.build();
		StrictMode.setThreadPolicy(policy);
		return true;
	}

	LinkedHashMap<String, String> loadMIDletList() throws IOException {
		LinkedHashMap<String, String> midlets = new LinkedHashMap<>();
		String jarHash = null;
		Descriptor descriptor;
		if (BuildConfig.FULL_EMULATOR) {
			descriptor = new Descriptor(new File(appDir, Config.MIDLET_MANIFEST_FILE), false);
			try {
				byte[] bytes = FileUtils.getBytes(new File(appDir, Config.MIDLET_RES_FILE));
				byte[] sum = MessageDigest.getInstance("md5").digest(bytes);
				jarHash = String.format("%032x", new BigInteger(1, sum));
			} catch (Throwable ignored) {
			}
		} else {
			try (InputStream stream = getClass().getResourceAsStream("/MIDLET-META-INF/MANIFEST.MF")) {
				if (stream == null) {
					throw new RuntimeException("App manifest not found! It MUST be on project path:" +
							" 'app/midlet/resources/MIDLET-META-INF/MANIFEST.MF'");
				}
				String text = new String(IOUtils.toByteArray(stream));
				descriptor = new Descriptor(text, false);
			}
		}
		Map<String, String> attr = descriptor.getAttrs();
		ErrorReporter errorReporter = ACRA.getErrorReporter();
		String report = errorReporter.getCustomData(Constants.KEY_APPCENTER_ATTACHMENT);
		StringBuilder sb = new StringBuilder();
		if (report != null) {
			sb.append(report).append("\n");
		}
		sb.append(Descriptor.MIDLET_NAME).append(": ").append(descriptor.getName()).append("\n");
		sb.append(Descriptor.MIDLET_VENDOR).append(": ").append(descriptor.getVendor()).append("\n");
		sb.append(Descriptor.MIDLET_VERSION).append(": ").append(descriptor.getVersion()).append("\n");
		if (jarHash != null) {
			sb.append("JAR_HASH_MD5").append(": ").append(jarHash);
		}
		errorReporter.putCustomData(Constants.KEY_APPCENTER_ATTACHMENT, sb.toString());
		MIDlet.initProps(attr);
		for (int i = 1; ; i++) {
			String v = attr.get("MIDlet-" + i);
			if (v == null) {
				break;
			}
			String clazz = v.substring(v.lastIndexOf(',') + 1).trim();
			String title = v.substring(0, v.indexOf(',')).trim();
			midlets.put(clazz, title);
		}
		return midlets;
	}

	MIDlet loadMIDlet(String mainClass) throws ClassNotFoundException, InstantiationException,
			IllegalAccessException, NoSuchMethodException, InvocationTargetException, IOException {
		if (BuildConfig.FULL_EMULATOR) {
			File dexSource = new File(appDir, Config.MIDLET_DEX_FILE);
			File codeCacheDir = ContextCompat.getCodeCacheDir(context);
			dexSource = GuestDex.prepare(appDir, codeCacheDir, dexSource);
			GuestTime.speed(params.getEmulationSpeed());
			File dexOptDir = new File(codeCacheDir, Config.DEX_OPT_CACHE_DIR);
			if (dexOptDir.exists()) {
				FileUtils.clearDirectory(dexOptDir);
			} else if (!dexOptDir.mkdir()) {
				throw new IOException("Can't create directory: [" + dexOptDir + ']');
			}
			if (SDK_INT >= UPSIDE_DOWN_CAKE) {
				File dexCache = new File(dexOptDir, appDirName);
				FilesKt.copyTo(dexSource, dexCache, true, ConstantsKt.DEFAULT_BUFFER_SIZE);
				if (!dexCache.setReadOnly()) {
					throw new IOException("Can't set readOnly flag for dex cache file");
				}
				dexSource = dexCache;
			}
			ClassLoader loader = new AppClassLoader(dexSource.getAbsolutePath(),
					dexOptDir.getAbsolutePath(), context.getClassLoader(), appDir);
			Log.i(TAG, "loadMIDletList main: " + mainClass + " from dex:" + dexSource.getPath());
			//noinspection unchecked
			Class<MIDlet> clazz = (Class<MIDlet>) loader.loadClass(mainClass);
			Constructor<MIDlet> init = clazz.getDeclaredConstructor();
			init.setAccessible(true);
			return init.newInstance();
		} else {
			AppClassLoader.setDataDir(appDir);
			//noinspection unchecked
			Class<MIDlet> clazz = (Class<MIDlet>) Class.forName(mainClass);
			Constructor<MIDlet> init = clazz.getDeclaredConstructor();
			init.setAccessible(true);
			return init.newInstance();
		}
	}

	private void setProperties() {
		final Locale defaultLocale = ru.playsoftware.j2meloader.util.AppLanguage.systemLocale(ContextHolder.getAppContext());
		final String country = defaultLocale.getCountry();
		System.setProperty("microedition.locale", defaultLocale.getLanguage()
				+ (country.length() == 2 ? "-" + country : ""));
		setFileProperties();
	}

	void setFileProperties() {
		// Keep the original guest C: directory. FileConnection maps C: to the
		// selected library's fs/c, which moves together with the saved files.
		String dataUri = "file:///c:/Android/data/" + context.getPackageName()
				+ "/files" + Config.MIDLET_DATA_DIR + appDirName;
		System.setProperty("fileconn.dir.cache", dataUri + "/cache");
		System.setProperty("fileconn.dir.private", dataUri + "/private");
		System.setProperty("fileconn.dir.music", "file:///c:/" + Environment.DIRECTORY_MUSIC);
		System.setProperty("user.home", Config.getFsInternalDir());
	}

	public int getOrientation() {
		return params.orientation;
	}

	void setOrientation(int orientation) {
		params.orientation = orientation;
		saveDisplayConfiguration();
	}

	int getScreenScaleRatio() {
		return params.screenScaleRatio;
	}

	int getScreenScaleType() {
		return params.screenScaleType;
	}

	int cycleScreenScaleRatio() {
		params.screenScaleRatio = nextValue(QUICK_SCALE_RATIOS, params.screenScaleRatio);
		saveDisplayConfiguration();
		return params.screenScaleRatio;
	}

	int cycleScreenScaleType() {
		params.screenScaleType = (params.screenScaleType + 1) % 4;
		saveDisplayConfiguration();
		return params.screenScaleType;
	}

	int getDisplayPreset() {
		if (params.screenScaleType == 2) {
			return DISPLAY_PRESET_FULL;
		}
		if (params.screenFilter) {
			return DISPLAY_PRESET_SMOOTH;
		}
		if (params.screenScaleType == 0) {
			return DISPLAY_PRESET_PIXEL;
		}
		return DISPLAY_PRESET_SHARP;
	}

	int cycleDisplayPreset() {
		int preset = (getDisplayPreset() + 1) % 4;
		applyDisplayPreset(preset);
		return preset;
	}

	void applyDisplayPreset(int preset) {
		switch (preset) {
			case DISPLAY_PRESET_PIXEL:
				params.screenScaleType = 0;
				params.screenFilter = false;
				break;
			case DISPLAY_PRESET_SMOOTH:
				params.screenScaleType = 1;
				params.screenFilter = true;
				break;
			case DISPLAY_PRESET_FULL:
				params.screenScaleType = 2;
				params.screenFilter = true;
				break;
			case DISPLAY_PRESET_SHARP:
			default:
				params.screenScaleType = 1;
				params.screenFilter = false;
				break;
		}
		saveDisplayConfiguration();
	}

	int getScreenWidth() {
		return params.screenWidth;
	}

	int getScreenHeight() {
		return params.screenHeight;
	}

	void setScreenSize(int width, int height) {
		params.screenWidth = width;
		params.screenHeight = height;
		Displayable.setVirtualSize(width, height);
		saveDisplayConfiguration();
	}

	void rotateScreen() {
		setScreenSize(params.screenHeight, params.screenWidth);
	}

	int getScreenRotation() {
		return javax.microedition.lcdui.graphics.ScreenRotation.normalize(params.screenRotation);
	}

	boolean setScreenRotation(int degrees) {
		int previous = params.screenRotation;
		params.screenRotation = javax.microedition.lcdui.graphics.ScreenRotation.normalize(degrees);
		if (!ProfilesManager.saveConfig(params)) {
			params.screenRotation = previous;
			return false;
		}
		Canvas.setScreenRotation(params.screenRotation);
		return true;
	}

	void restoreDetectedScreenSize() {
		setScreenSize(detectedScreenWidth, detectedScreenHeight);
	}

	int cycleOrientation() {
		params.orientation = (params.orientation + 1) % 4;
		saveDisplayConfiguration();
		return params.orientation;
	}

	void applyConfiguration() {
		try {
			// Apply configuration to the launching MIDlet
			VirtualKeyboard keyboard = new VirtualKeyboard(params);
			keyboard.setControlsEnabled(ru.playsoftware.j2meloader.input.DeviceControls.showTouch(params,
					ru.playsoftware.j2meloader.input.DeviceControls.connected(ContextHolder.getAppContext())));
			ContextHolder.setVk(keyboard);
			setProperties();

			if (BuildConfig.ASHA_PROBE) {
				System.clearProperty("com.nokia.keyboard.type");
				MidletSystem.setProperty("com.nokia.keyboard.type", "");
			}
			final String[] propLines = params.systemProperties.split("\n");
			for (String line : propLines) {
				String[] prop = line.split(":[ ]*", 2);
				if (prop.length == 2) {
					System.setProperty(prop[0], prop[1]);
					MidletSystem.setProperty(prop[0], prop[1]);
				}
			}
			// Older profiles for the default Nokia 6233 do not store a keyboard type.
			if (BuildConfig.ASHA_PROBE && System.getProperty("com.nokia.keyboard.type") == null
					&& "Nokia6233/05.10".equals(System.getProperty("microedition.platform"))) {
				System.setProperty("com.nokia.keyboard.type", "PhoneKeypad");
				MidletSystem.setProperty("com.nokia.keyboard.type", "PhoneKeypad");
			}
			try {
				Charset.forName(System.getProperty("microedition.encoding"));
			} catch (Exception e) {
				System.setProperty("microedition.encoding", "ISO-8859-1");
				MidletSystem.setProperty("microedition.encoding", "ISO-8859-1");
			}

			int screenWidth = params.screenWidth;
			int screenHeight = params.screenHeight;
			Displayable.setVirtualSize(screenWidth, screenHeight);
			Canvas.nokiaGestureKeys = BuildConfig.ASHA_PROBE && params.nokiaGestureKeys;
			Canvas.setBackgroundColor(params.screenBackgroundColor);
			Canvas.setScale(params.screenGravity, params.screenScaleType, params.screenScaleRatio);
			Canvas.setFilterBitmap(params.screenFilter);
			Canvas.setScreenEffect(params.screenEffect, params.screenEffectIntensity);
			Canvas.setEnhancements(params.fsrUpscaling, params.frameInterpolation, params.fsrSharpness, params.getRetroShader());
			EventQueue.setImmediate(params.immediateMode);
			Canvas.setGraphicsMode(params.graphicsMode, params.parallelRedrawScreen);
			ShaderInfo shader = params.shader;
			if (shader != null) {
				shader.dir = workDir + Config.SHADERS_DIR;
			}
			Canvas.setShaderFilter(shader);
			Canvas.setForceFullscreen(params.forceFullscreen);
			Canvas.setScreenRotation(params.screenRotation);
			Canvas.setShowFps(params.showFps);
			Canvas.setLimitFps(params.fpsLimit);
			GuestTime.speed(params.getEmulationSpeed());

			Font.applySettings(params);

			KeyMapper.setKeyMapping(params, ru.playsoftware.j2meloader.catalog.JskyPackages.installed(appDir), ezplusKeys);
			Canvas.setHasTouchInput(!BuildConfig.HANDHELD_MODE && params.touchInput);
		} catch (Exception e) {
			e.printStackTrace();
		}
	}

	void takeScreenshot(Canvas canvas, SingleObserver<String> observer) {
		canvas.getScreenShot(new ru.playsoftware.j2meloader.util.ScreenshotEffect(params))
				.subscribeOn(Schedulers.computation())
				.observeOn(Schedulers.io())
				.map(bitmap -> {
					try { return ru.playsoftware.j2meloader.util.Screenshots.save(
							ContextHolder.getAppContext(), bitmap).toString(); }
					finally { bitmap.recycle(); }
				})
				.observeOn(AndroidSchedulers.mainThread())
				.subscribe(observer);
	}

	public int getMenuKeyCode() {
		SparseIntArray mappings = params.getActiveKeyMappings();
		if (mappings == null) {
			mappings = KeyMapper.getDefaultKeyMap();
		}
		int i = mappings.indexOfValue(KeyMapper.KEY_OPTIONS_MENU);
		if (i < 0) {
			return KeyEvent.KEYCODE_BACK;
		}
		return mappings.keyAt(i);
	}

	ArrayList<ProfileModel.KeyMappingProfile> getKeyMappingProfiles() {
		params.ensureKeyMappingProfiles();
		return params.keyMappingProfiles;
	}

	ProfileModel getTouchSettings() { return params; }

	void previewSettings(ProfileModel draft) {
		ProfilesManager.beginPreview(params);
		ProfilesManager.copyInto(draft, params);
		applyPreviewSettings();
	}

	void applyPreviewSettings() {
		Canvas.setShowFps(params.showFps);
		Canvas.nokiaGestureKeys = BuildConfig.ASHA_PROBE && params.nokiaGestureKeys;
		Canvas.setBackgroundColor(params.screenBackgroundColor);
		Canvas.setEnhancements(params.fsrUpscaling, params.frameInterpolation, params.fsrSharpness, params.getRetroShader());
		Canvas.setScreenEffect(params.screenEffect, params.screenEffectIntensity);
		GuestTime.speed(params.getEmulationSpeed());
		Canvas.setLimitFps(params.fpsLimit);
		Displayable.setVirtualSize(params.screenWidth, params.screenHeight);
		Canvas.setScale(params.screenGravity, params.screenScaleType, params.screenScaleRatio);
		Canvas.setFilterBitmap(params.screenFilter);
		Canvas.setScreenRotation(params.screenRotation);
		KeyMapper.setKeyMapping(params, ru.playsoftware.j2meloader.catalog.JskyPackages.installed(appDir), ezplusKeys);
	}

	boolean saveTouchSettings() { return ProfilesManager.saveConfig(params); }

	int getActiveKeyMappingProfile() {
		params.ensureKeyMappingProfiles();
		return params.activeKeyMappingProfile;
	}

	void setActiveKeyMappingProfile(int index) {
		params.setActiveKeyMappingProfile(index);
		saveKeyMappingConfiguration();
	}

	void saveQuickKeyMapping(int inputCode, int midpKeyCode) {
		params.ensureCustomKeyMappingProfile();
		SparseIntArray map = params.getActiveKeyMappings();
		if (map == null) {
			map = KeyMapper.getDefaultKeyMap();
		} else {
			map = map.clone();
		}
		map.put(inputCode, midpKeyCode);
		params.setActiveKeyMappings(map);
		saveKeyMappingConfiguration();
	}

	boolean saveControllerProfiles(ArrayList<ProfileModel.KeyMappingProfile> profiles, int active) {
		ArrayList<ProfileModel.KeyMappingProfile> previous = params.keyMappingProfiles;
		int previousIndex = params.activeKeyMappingProfile;
		SparseIntArray previousMappings = params.keyMappings;
		params.keyMappingProfiles = profiles;
		params.setActiveKeyMappingProfile(active);
		if (!ProfilesManager.saveConfig(params)) {
			params.keyMappingProfiles = previous;
			params.activeKeyMappingProfile = previousIndex;
			params.keyMappings = previousMappings;
			return false;
		}
		KeyMapper.setKeyMapping(params, ru.playsoftware.j2meloader.catalog.JskyPackages.installed(appDir), ezplusKeys);
		return true;
	}

	private void saveKeyMappingConfiguration() {
		ProfilesManager.saveConfig(params);
		KeyMapper.setKeyMapping(params, ru.playsoftware.j2meloader.catalog.JskyPackages.installed(appDir), ezplusKeys);
	}

	private void saveDisplayConfiguration() {
		if (BuildConfig.HANDHELD_MODE) {
			params.touchInput = false;
		}
		ProfilesManager.saveConfig(params);
		Canvas.setScale(params.screenGravity, params.screenScaleType, params.screenScaleRatio);
		Canvas.setFilterBitmap(params.screenFilter);
	}

	private int nextValue(int[] values, int current) {
		for (int value : values) {
			if (current < value) {
				return value;
			}
		}
		return values[0];
	}
}
