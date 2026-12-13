/*
 * Copyright 2026
 *
 * Licensed under the Apache License, Version 2.0
 */

package ru.playsoftware.j2meloader.config;

import android.content.Context;
import android.graphics.BitmapFactory;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.concurrent.CancellationException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import javax.microedition.util.ContextHolder;

import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.R;
import ru.woesss.j2me.jar.Descriptor;

final class CompatibilityProfileTester {
	interface Callback {
		void onProgress(int progress, String message);
	}

	static final class Result {
		final String profileName;
		final int score;
		final String confidence;
		final String reasons;

		private Result(String profileName, int score, String confidence, String reasons) {
			this.profileName = profileName;
			this.score = score;
			this.confidence = confidence;
			this.reasons = reasons;
		}
	}

	private static final String PROFILE_GENERIC = "Generic MIDP";
	private static final String PROFILE_NOKIA = "Nokia S40";
	private static final String PROFILE_ASHA_501 = "Nokia Asha 501";
	private static final String PROFILE_FULL_TOUCH = "Nokia Asha 311 (S40 full touch)";
	private static final String PROFILE_SONY_ERICSSON = "Sony Ericsson JP-8";
	private static final String PROFILE_MOTOROLA = "Motorola";
	private static final String PROFILE_SIEMENS = "Siemens";
	private static final String PROFILE_SAMSUNG = "Samsung";
	private static final Pattern WEB_ADDRESS = Pattern.compile(
			"(?:https?://|www\\.)\\S+|\\b[a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.[a-z]{2,24}(?:/\\S*)?");
	private static final Pattern RESOLUTION_PATTERN = Pattern.compile(
			"(?<!\\d)(128|160|176|208|220|240|320|352|360|416|480|640|800|854)\\s*[x*,_ -]\\s*(128|160|176|208|220|240|320|352|360|416|480|640|800|854)(?!\\d)");
	private static final Pattern DECLARED_RESOLUTION_PATTERN = Pattern.compile(
			"(?<![\\d.+-])(\\d{2,4})\\s*[x*,_ -]\\s*(\\d{2,4})(?![\\d.])");

	private CompatibilityProfileTester() {
	}

	static Result run(Context context, File appDir, ProfileModel params, Callback callback) throws IOException {
		checkCancelled();
		callback.onProgress(5, context.getString(R.string.compatibility_test_manifest));
		Probe probe = readProbe(appDir);
		readSourceHints(appDir, probe);

		callback.onProgress(18, context.getString(R.string.compatibility_test_resources));
		readResourceHints(appDir, probe);
		probe.apiText = readDexHints(appDir);
		probe.selectScreen();

		ArrayList<Candidate> candidates = createCandidates(probe);
		Candidate best = null;
		Candidate second = null;
		for (int i = 0, size = candidates.size(); i < size; i++) {
			checkCancelled();
			Candidate candidate = candidates.get(i);
			int progress = 25 + (i * 55 / Math.max(1, size));
			callback.onProgress(progress,
					context.getString(R.string.compatibility_test_profile, candidate.name));
			candidate.score += scoreCandidate(candidate, probe);
			if (best == null || candidate.score > best.score) {
				second = best;
				best = candidate;
			} else if (second == null || candidate.score > second.score) {
				second = candidate;
			}
		}

		if (best == null) {
			best = candidates.get(0);
		}
		// Shared portability libraries often mention several vendors. A tie is not a device hint.
		if (second != null && best.score == second.score) best = candidates.get(0);
		int margin = second == null ? best.score : best.score - second.score;
		// Portability APIs and publisher names alone do not identify the target phone.
		if (best.score < 80 || margin < 30) best = candidates.get(0);
		callback.onProgress(86, context.getString(R.string.compatibility_test_save, best.name));
		boolean fresh = params.isNew && !params.compatibilityTested;
		String defaults = ContextHolder.getAssetAsString("defaults/system.props");
		boolean applyProperties = fresh && (params.systemProperties == null
				|| params.systemProperties.trim().equals(defaults.trim()));
		if (applyProperties) {
			params.systemProperties = mergeProperties(params.systemProperties, best.properties);
			params.compatibilityProfile = best.name;
		}
		params.compatibilityScore = best.score;
		String confidence = PROFILE_GENERIC.equals(best.name) ? "low"
				: best.score >= 200 && margin >= 80 ? "high"
				: best.score >= 80 && margin >= 30 ? "medium" : "low";
		String reasons = buildReasons(probe);
		if (!applyProperties) reasons += "; existing system properties kept";
		params.suggestedCompatibilityProfile = best.name;
		params.compatibilityConfidence = confidence;
		if (BuildConfig.ASHA_PROBE && fresh) {
			String orientation = probe.attrs.get("Nokia-MIDlet-App-Orientation");
			if (params.orientation == 1 && orientation != null) {
				if ("portrait".equalsIgnoreCase(orientation.trim())) params.orientation = 2;
				if ("landscape".equalsIgnoreCase(orientation.trim())) params.orientation = 3;
			}
			if ((PROFILE_FULL_TOUCH.equals(best.name) || PROFILE_ASHA_501.equals(best.name))
					&& probe.screenWidth == 0) {
				reasons += "; default canvas for " + best.name;
				int longEdge = PROFILE_ASHA_501.equals(best.name) ? 320 : 400;
				probe.screenWidth = params.orientation == 3 ? longEdge : 240;
				probe.screenHeight = params.orientation == 3 ? 240 : longEdge;
			}
		}
		params.compatibilityReasons = reasons;
		applyDisplayDefaults(params, probe, fresh);
		if (fresh && params.screenWidth == 240 && params.screenHeight == 320
				&& params.detectedScreenWidth == 0) {
			int[] size = JavaScreen.fallback(params, appDir);
			params.screenWidth = size[0];
			params.screenHeight = size[1];
		}
		params.compatibilityTested = true;
		if (BuildConfig.HANDHELD_MODE) {
			params.showKeyboard = false;
			params.touchInput = false;
		}
		checkCancelled();
		if (!ProfilesManager.saveConfig(params)) throw new IOException("Cannot save game settings");
		return new Result(best.name, best.score, confidence, reasons);
	}

	private static Probe readProbe(File appDir) {
		Probe probe = new Probe();
		try {
			File manifest = new File(appDir, Config.MIDLET_MANIFEST_FILE);
			if (manifest.length() > 1024 * 1024) return probe;
			Descriptor descriptor = new Descriptor(manifest, false);
			probe.attrs = descriptor.getAttrs();
			for (Map.Entry<String, String> entry : probe.attrs.entrySet()) {
				String key = entry.getKey().toLowerCase(Locale.US);
				String value = entry.getValue().toLowerCase(Locale.US);
				if (key.equals("target-device") || key.equals("target-platform") || key.equals("midlet-target-device")
						|| key.equals("microedition.platform") || key.equals("device"))
					probe.targetText += " " + withoutWebAddresses(value);
				if (key.equals("midlet-vendor")) probe.publisher = value.trim();
				if (key.equals("nokia-midlet-original-display-size") || key.equals("midlet-original-display-size"))
					readResolutionHints(probe, withoutWebAddresses(value), 1100);
				else if (key.contains("screen") || key.contains("resolution") || key.contains("display")
						|| key.contains("canvas")) readResolutionHints(probe, withoutWebAddresses(value), 1000);
				else if (key.equals("midlet-name")) readResolutionHints(probe, withoutWebAddresses(value), 600);
				else if (key.equals("midlet-jar-url")) {
					String filename = android.net.Uri.parse(value).getLastPathSegment();
					if (filename != null) readResolutionHints(probe, filename, 600);
				}
			}
			readPairedScreen(probe, "LGE-MIDlet-TargetLCD-Width", "LGE-MIDlet-TargetLCD-Height");
			readPairedScreen(probe, "MIDlet-Screen-Width", "MIDlet-Screen-Height");
			readPairedScreen(probe, "Screen-Width", "Screen-Height");
		} catch (Exception ignored) {
			probe.attrs = new LinkedHashMap<>();
			probe.targetText = "";
			probe.publisher = "";
		}
		return probe;
	}

	private static void readPairedScreen(Probe probe, String widthKey, String heightKey) {
		String width = null, height = null;
		for (Map.Entry<String, String> entry : probe.attrs.entrySet()) {
			if (entry.getKey().equalsIgnoreCase(widthKey)) width = entry.getValue().trim();
			if (entry.getKey().equalsIgnoreCase(heightKey)) height = entry.getValue().trim();
		}
		if (width == null || height == null || !width.matches("[0-9]{2,4}") || !height.matches("[0-9]{2,4}")) return;
		int w = Integer.parseInt(width), h = Integer.parseInt(height);
		// Explicit paired dimensions may describe uncommon phones; image guesses stay allowlisted.
		rememberScreenCandidate(probe, w, h, 1000);
	}

	private static void readSourceHints(File appDir, Probe probe) {
		String name = ru.playsoftware.j2meloader.catalog.SourceHints.read(appDir);
		if (name == null) return;
		String stem = withoutWebAddresses(name.substring(0, name.lastIndexOf('.'))
				.toLowerCase(Locale.US).replace('_', ' '));
		// Only explicit WxH filename labels, not pairs of numbers in release identifiers.
		Matcher sizes = Pattern.compile("(?<![\\d.+])(\\d{3})\\s*x\\s*(\\d{3})(?![\\d.])").matcher(stem);
		while (sizes.find()) {
			int w = Integer.parseInt(sizes.group(1)), h = Integer.parseInt(sizes.group(2));
			if (validScreenSize(w, h)) {
				rememberScreenCandidate(probe, w, h, 550);
				probe.filenameHasSize = true;
			}
		}
		probe.filenameTarget = stem;
	}

	private static void readResourceHints(File appDir, Probe probe) {
		File resJar = new File(appDir, Config.MIDLET_RES_FILE);
		if (!resJar.exists()) {
			return;
		}
		try (ZipFile zip = new ZipFile(resJar)) {
			readTreasureTowersDisplay(zip, probe);
			ArrayList<ZipEntry> images = new ArrayList<>();
			Enumeration<? extends ZipEntry> entries = zip.entries();
			int count = 0;
			while (entries.hasMoreElements()) {
				checkCancelled();
				ZipEntry entry = entries.nextElement();
				if (++count > 20000) { images.clear(); break; }
				if (!entry.isDirectory() && isImageFile(entry.getName().toLowerCase(Locale.US))) images.add(entry);
			}
			Collections.sort(images, Comparator.comparing(ZipEntry::getName));
			for (ZipEntry entry : images.subList(0, Math.min(700, images.size()))) {
				checkCancelled();
				String lower = entry.getName().toLowerCase(Locale.US);
				if (!isExcludedImage(lower) && entry.getSize() >= 0 && entry.getSize() <= 8 * 1024 * 1024) {
					readResolutionHints(probe, lower, isScreenImage(lower) ? 500 : 100);
					BitmapFactory.Options options = new BitmapFactory.Options();
					options.inJustDecodeBounds = true;
					try (InputStream stream = zip.getInputStream(entry)) {
						BitmapFactory.decodeStream(stream, null, options);
						int score = scoreScreenCandidate(lower, options.outWidth, options.outHeight);
						if (score > 0) rememberScreenCandidate(probe, options.outWidth, options.outHeight, score);
					} catch (Exception ignored) {
					}
				}
			}
		} catch (Exception ignored) {
		}
		checkCancelled();
	}

	// This MIDlet picks its canvas size from the second image slot in images.bin.
	private static void readTreasureTowersDisplay(ZipFile zip, Probe probe) {
		if (!"TREASURE_TOWERS".equals(probe.attrs.get("MIDlet-GameTheme"))
				|| !"sony ericsson".equals(probe.publisher)) return;
		ZipEntry entry = zip.getEntry("images.bin");
		if (entry == null) return;
		try (DataInputStream input = new DataInputStream(zip.getInputStream(entry))) {
			int firstSlot = input.readUnsignedShort();
			if (input.skipBytes(firstSlot) != firstSlot) return;
			int secondSlot = input.readUnsignedShort();
			int pngLength = input.readUnsignedShort();
			if (pngLength < 33 || pngLength + 2 > secondSlot
					|| input.readLong() != 0x89504E470D0A1A0AL
					|| input.readInt() != 13 || input.readInt() != 0x49484452) return;
			int width = input.readInt();
			int height = input.readInt();
			if (width != height) return;
			if (height == 220) rememberScreenCandidate(probe, 176, 220, 900);
			if (height == 320) rememberScreenCandidate(probe, 240, 320, 900);
		} catch (IOException ignored) {
			// Other resource hints still apply to missing or incomplete image packs.
		}
	}

	private static String readDexHints(File appDir) {
		File dex = new File(appDir, Config.MIDLET_DEX_FILE);
		if (!dex.exists() || dex.length() <= 0 || dex.length() > 12 * 1024 * 1024) {
			return "";
		}
		byte[] data = new byte[(int) dex.length()];
		try (FileInputStream in = new FileInputStream(dex)) {
			int offset = 0;
			while (offset < data.length) {
				checkCancelled();
				int read = in.read(data, offset, data.length - offset);
				if (read < 0) {
					break;
				}
				offset += read;
			}
		} catch (Exception ignored) {
			return "";
		}
		return new String(data, StandardCharsets.ISO_8859_1).toLowerCase(Locale.US);
	}

	private static ArrayList<Candidate> createCandidates(Probe probe) {
		String profile = firstNonEmpty(probe.attrs.get("MicroEdition-Profile"), "MIDP-2.0");
		String configuration = firstNonEmpty(probe.attrs.get("MicroEdition-Configuration"), "CLDC-1.1");
		ArrayList<Candidate> candidates = new ArrayList<>();
		candidates.add(new Candidate(PROFILE_GENERIC, 1, baseProperties(
				"J2ME-Loader/Auto", profile, configuration)));
		candidates.add(new Candidate(PROFILE_NOKIA, 0, nokiaProperties(profile, configuration)));
		if (BuildConfig.ASHA_PROBE) {
			LinkedHashMap<String, String> fullTouch = nokiaProperties(profile, configuration);
			fullTouch.put("microedition.platform", "Nokia311");
			fullTouch.put("com.nokia.keyboard.type", "None");
			candidates.add(new Candidate(PROFILE_FULL_TOUCH, 0, fullTouch));
			LinkedHashMap<String, String> asha = nokiaProperties(profile, configuration);
			asha.put("microedition.platform", "Nokia501 (Nokia_Asha_1_0)");
			asha.put("com.nokia.keyboard.type", "OnekeyBack");
			candidates.add(new Candidate(PROFILE_ASHA_501, 0, asha));
		}
		candidates.add(new Candidate(PROFILE_SONY_ERICSSON, 0,
				sonyEricssonProperties(profile, configuration)));
		candidates.add(new Candidate(PROFILE_MOTOROLA, 0,
				baseProperties("Motorola V3x", profile, configuration)));
		candidates.add(new Candidate(PROFILE_SIEMENS, 0,
				siemensProperties(profile, configuration)));
		candidates.add(new Candidate(PROFILE_SAMSUNG, 0,
				baseProperties("SAMSUNG-SGH-D900", profile, configuration)));
		return candidates;
	}

	private static int scoreCandidate(Candidate candidate, Probe probe) {
		if (PROFILE_FULL_TOUCH.equals(candidate.name) || PROFILE_ASHA_501.equals(candidate.name)) {
			String number = PROFILE_ASHA_501.equals(candidate.name) ? "501" : "311";
			Pattern model = Pattern.compile("(?<![a-z0-9])(?:nokia|asha)[ -]?" + number + "(?![a-z0-9])");
			if (model.matcher(probe.targetText).find()) {
				candidate.reason = "Asha " + number + " target metadata";
				return 360;
			}
			if (model.matcher(probe.filenameTarget).find()) {
				candidate.reason = "Asha " + number + " source filename";
				return 140;
			}
			return 0;
		}
		String[] hints;
		String[] apis;
		String prefix;
		String publisher;
		if (PROFILE_NOKIA.equals(candidate.name)) {
			prefix = "nokia-";
			publisher = "nokia";
			hints = new String[]{"nokia", "s40", "series40", "series 40", "6233", "n73"};
			apis = new String[]{"com/nokia/", "com.nokia."};
		} else if (PROFILE_SONY_ERICSSON.equals(candidate.name)) {
			prefix = "sonyericsson-";
			publisher = "sony ericsson";
			hints = new String[]{"sonyericsson", "sony ericsson", "k800", "jp-8", "jp8"};
			apis = new String[]{"com/sonyericsson/", "com.sonyericsson.", "com/semc/", "com.semc."};
		} else if (PROFILE_MOTOROLA.equals(candidate.name)) {
			prefix = "motorola-";
			publisher = "motorola";
			hints = new String[]{"motorola", "v3x", "razr"};
			apis = new String[]{"com/motorola/", "com.motorola."};
		} else if (PROFILE_SIEMENS.equals(candidate.name)) {
			prefix = "siemens-";
			publisher = "siemens";
			hints = new String[]{"siemens", "s65", "cx65"};
			apis = new String[]{"com/siemens/", "com.siemens."};
		} else if (PROFILE_SAMSUNG.equals(candidate.name)) {
			prefix = "samsung-";
			publisher = "samsung";
			hints = new String[]{"samsung", "sgh", "gt_s8000", "gt-s8000", "d900", "e250"};
			apis = new String[]{"com/samsung/", "com.samsung."};
		} else {
			return 0;
		}
		// Aliases count once. Metadata wins over weak references in multi-vendor code.
		if (containsAny(probe.targetText, hints)) {
			candidate.reason = "target metadata";
			return 240;
		}
		String filenamePattern = PROFILE_NOKIA.equals(candidate.name) ? "nokia|s40(?:v[1-9])?|series ?40|6233|n73"
				: PROFILE_SONY_ERICSSON.equals(candidate.name) ? "sony[ -]?ericsson|k800i?|jp-?8" + (probe.filenameHasSize ? "|se" : "")
				: PROFILE_MOTOROLA.equals(candidate.name) ? "motorola|v3x|razr"
				: PROFILE_SIEMENS.equals(candidate.name) ? "siemens|s65|cx65"
				: "samsung|sgh|gt[ -]s8000|d900|e250";
		if (Pattern.compile("(?<![a-z0-9])(?:" + filenamePattern + ")(?![a-z0-9])")
				.matcher(probe.filenameTarget).find()) {
			candidate.reason = "source filename (unverified target)";
			return 90;
		}
		int score = 0;
		for (String key : probe.attrs.keySet()) {
			if (key.toLowerCase(Locale.US).startsWith(prefix)) {
				candidate.reason = "vendor-specific manifest attribute";
				score = 60;
				break;
			}
		}
		if (score == 0 && probe.publisher.replace(" ", "").equals(publisher.replace(" ", ""))) {
			candidate.reason = "publisher name (not a device model)";
			score = 40;
		}
		if (containsAny(probe.apiText, apis)) {
			candidate.reason = (score > 0 ? candidate.reason + " + " : "") + "API reference (not a device model)";
			score += 30;
		}
		return score;
	}

	private static boolean isImageFile(String lowerName) {
		return lowerName.endsWith(".png")
				|| lowerName.endsWith(".jpg")
				|| lowerName.endsWith(".jpeg");
	}

	private static void readResolutionHints(Probe probe, String text, int bonus) {
		// Declared display metadata is stronger evidence than an artwork-size guess.
		Matcher matcher = (bonus >= 1000 ? DECLARED_RESOLUTION_PATTERN : RESOLUTION_PATTERN).matcher(text);
		while (matcher.find()) {
			try {
				int width = Integer.parseInt(matcher.group(1));
				int height = Integer.parseInt(matcher.group(2));
				rememberScreenCandidate(probe, width, height, bonus);
			} catch (NumberFormatException ignored) {
			}
		}
	}

	private static void rememberScreenCandidate(Probe probe, int width, int height, int score) {
		if (!validScreenSize(width, height)) {
			return;
		}
		String key = width + "x" + height;
		Integer previous = probe.screens.get(key);
		probe.screens.put(key, previous == null ? score : Math.max(previous, score));
	}

	private static boolean validScreenSize(int width, int height) {
		return width >= 96 && height >= 96 && width <= 854 && height <= 854;
	}

	private static int scoreScreenCandidate(String name, int width, int height) {
		if (isExcludedImage(name)) return 0;
		boolean screen = isScreenImage(name);
		// Power-of-two squares are commonly textures, not a phone's display size.
		if (!screen && width == height && (width & (width - 1)) == 0) return 0;
		if (isKnownJ2meResolution(width, height)) return screen ? 300 : 100;
		return 0;
	}

	private static boolean isScreenImage(String name) {
		return containsAny(name, "splash", "title", "menu", "background", "loading");
	}

	static String[] presetNames() {
		return createCandidates(new Probe()).stream().map(c -> c.name).toArray(String[]::new);
	}

	static void applyPreset(ProfileModel model, String name) {
		Probe probe = new Probe();
		// Keep the MIDP/CLDC versions and unrelated user properties of this game.
		String current = model.systemProperties == null ? ContextHolder.getAssetAsString("defaults/system.props") : model.systemProperties;
		LinkedHashMap<String, String> kept = new LinkedHashMap<>();
		for (String line : current.split("[\\n\\r]+")) {
			int separator = line.indexOf(':');
			if (separator < 0) continue;
			String key = line.substring(0, separator).trim();
			kept.put(key, line.substring(separator + 1).trim());
			if (key.equals("microedition.profiles")) probe.attrs.put("MicroEdition-Profile", line.substring(separator + 1).trim());
			if (key.equals("microedition.configuration")) probe.attrs.put("MicroEdition-Configuration", line.substring(separator + 1).trim());
		}
		Candidate selected = null;
		java.util.Set<String> managed = new java.util.HashSet<>();
		for (Candidate candidate : createCandidates(probe)) {
			managed.addAll(candidate.properties.keySet());
			if (candidate.name.equals(name)) selected = candidate;
		}
		if (selected == null) throw new IllegalArgumentException("Unknown phone preset: " + name);
		managed.removeAll(createCandidates(probe).get(0).properties.keySet());
		for (String key : managed) kept.remove(key);
		for (Map.Entry<String, String> entry : selected.properties.entrySet()) {
			if (entry.getKey().equals("microedition.platform") || managed.contains(entry.getKey()))
				kept.put(entry.getKey(), entry.getValue());
			else kept.putIfAbsent(entry.getKey(), entry.getValue());
		}
		StringBuilder out = new StringBuilder();
		for (Map.Entry<String, String> entry : kept.entrySet()) out.append(entry.getKey()).append(": ").append(entry.getValue()).append('\n');
		model.systemProperties = out.toString();
		model.compatibilityProfile = name;
	}

	private static boolean isExcludedImage(String name) {
		return containsAny(name, "font", "sprite", "icon", "button", "tile", "digit", "logo", "atlas");
	}

	private static boolean isKnownJ2meResolution(int width, int height) {
		return matchesResolution(width, height, 128, 128)
				|| matchesResolution(width, height, 128, 160)
				|| matchesResolution(width, height, 176, 208)
				|| matchesResolution(width, height, 176, 220)
				|| matchesResolution(width, height, 208, 208)
				|| matchesResolution(width, height, 240, 320)
				|| matchesResolution(width, height, 320, 240)
				|| matchesResolution(width, height, 352, 416)
				|| matchesResolution(width, height, 360, 640)
				|| matchesResolution(width, height, 480, 800)
				|| matchesResolution(width, height, 480, 854);
	}

	private static boolean matchesResolution(int width, int height, int expectedWidth, int expectedHeight) {
		return (width == expectedWidth && height == expectedHeight)
				|| (width == expectedHeight && height == expectedWidth);
	}

	private static void applyDisplayDefaults(ProfileModel params, Probe probe, boolean fresh) {
		boolean defaults = fresh && params.screenWidth == 240 && params.screenHeight == 320;
		if (probe.screenWidth > 0 && probe.screenHeight > 0) {
			params.detectedScreenWidth = probe.screenWidth;
			params.detectedScreenHeight = probe.screenHeight;
			if (defaults) {
				params.screenWidth = probe.screenWidth;
				params.screenHeight = probe.screenHeight;
			}
		} else {
			params.detectedScreenWidth = 0;
			params.detectedScreenHeight = 0;
		}
		if (fresh) params.forceFullscreen = true;
		if (BuildConfig.HANDHELD_MODE) params.orientation = 3;
	}

	private static boolean containsAny(String text, String... hints) {
		for (String hint : hints) {
			if (text.contains(hint)) return true;
		}
		return false;
	}

	private static String withoutWebAddresses(String value) {
		return WEB_ADDRESS.matcher(value).replaceAll(" ");
	}

	private static void checkCancelled() {
		if (Thread.currentThread().isInterrupted()) throw new CancellationException();
	}

	private static LinkedHashMap<String, String> baseProperties(String platform, String profile,
															   String configuration) {
		LinkedHashMap<String, String> props = new LinkedHashMap<>();
		props.put("microedition.configuration", configuration);
		props.put("microedition.profiles", profile);
		props.put("microedition.encoding", "ISO-8859-1");
		props.put("microedition.platform", platform);
		props.put("microedition.io.file.FileConnection.version", "1.0");
		props.put("microedition.sensor.version", "1");
		props.put("microedition.m3g.version", "1.1");
		props.put("microedition.media.version", "1.0");
		props.put("microedition.pim.version", "1.0");
		props.put("microedition.location.version", "1.0");
		props.put("supports.mixing", "true");
		props.put("supports.audio.capture", "true");
		props.put("supports.video.capture", "true");
		props.put("supports.recording", "true");
		props.put("device.imei", "000000000000000");
		props.put("wireless.messaging.sms.smsc", "+8613800010000");
		return props;
	}

	private static LinkedHashMap<String, String> nokiaProperties(String profile, String configuration) {
		LinkedHashMap<String, String> props = baseProperties("Nokia6233/05.10", profile, configuration);
		props.put("com.nokia.mid.impl.isa.visual_radio_operator_id", "0");
		props.put("com.nokia.mid.impl.isa.visual_radio_channel_freq", "0");
		props.put("com.nokia.mid.ui.DirectGraphics.PIXEL_FORMAT", "565");
		props.put("com.nokia.mid.ui.softnotification", "true");
		return props;
	}

	private static LinkedHashMap<String, String> sonyEricssonProperties(String profile, String configuration) {
		LinkedHashMap<String, String> props = baseProperties("SonyEricssonK800i/R8BF003", profile, configuration);
		props.put("com.sonyericsson.java.platform", "JP-8");
		props.put("com.sonyericsson.imei", "IMEI 00460101-501594-5-00");
		return props;
	}

	private static LinkedHashMap<String, String> siemensProperties(String profile, String configuration) {
		LinkedHashMap<String, String> props = baseProperties("SIEMENS-S65/58", profile, configuration);
		props.put("com.siemens.mp.systemfolder.ringingtone", "fs/MyStuff/Ringtones");
		props.put("com.siemens.mp.systemfolder.pictures", "fs/MyStuff/Pictures");
		props.put("com.siemens.OSVersion", "11");
		props.put("com.siemens.IMEI", "000000000000000");
		return props;
	}

	private static String mergeProperties(String current, LinkedHashMap<String, String> overrides) {
		if (current == null || current.trim().isEmpty()) {
			current = ContextHolder.getAssetAsString("defaults/system.props");
		}
		LinkedHashMap<String, String> merged = new LinkedHashMap<>();
		String[] lines = current.split("[\\n\\r]+");
		for (String line : lines) {
			int separator = line.indexOf(':');
			if (separator <= 0) {
				continue;
			}
			merged.put(line.substring(0, separator).trim(), line.substring(separator + 1).trim());
		}
		merged.putAll(overrides);
		StringBuilder out = new StringBuilder();
		for (Map.Entry<String, String> entry : merged.entrySet()) {
			out.append(entry.getKey()).append(": ").append(entry.getValue()).append('\n');
		}
		return out.toString();
	}

	private static String firstNonEmpty(String value, String fallback) {
		return value == null || value.trim().isEmpty() ? fallback : value.trim();
	}

	private static String buildReasons(Probe probe) {
		ArrayList<String> reasons = new ArrayList<>();
		if (probe.screenWidth > 0 && probe.screenHeight > 0) {
			reasons.add((probe.screenScore >= 1000 ? "declared screen "
					: probe.screenScore == 900 ? "packed game artwork selects "
					: probe.screenScore >= 600 ? "game metadata suggests "
					: probe.screenScore == 550 ? "source filename suggests " : "resources suggest ")
					+ probe.screenWidth + "x" + probe.screenHeight);
		} else {
			reasons.add(probe.screens.isEmpty() ? "no screen-size evidence"
					: probe.screenScore < 300 ? "weak screen-size evidence; size kept" : "conflicting screen sizes; size kept");
		}
		for (Candidate candidate : createCandidates(probe)) {
			if (scoreCandidate(candidate, probe) > 0) reasons.add(candidate.name + ": " + candidate.reason);
		}
		reasons.add("static analysis, not a gameplay test");
		return android.text.TextUtils.join(", ", reasons);
	}

	private static final class Candidate {
		final String name;
		final LinkedHashMap<String, String> properties;
		int score;
		String reason;

		private Candidate(String name, int score, LinkedHashMap<String, String> properties) {
			this.name = name;
			this.score = score;
			this.properties = properties;
		}
	}

	private static final class Probe {
		Map<String, String> attrs = new LinkedHashMap<>();
		String publisher = "";
		String targetText = "";
		String apiText = "";
		String filenameTarget = "";
		boolean filenameHasSize;
		final Map<String, Integer> screens = new LinkedHashMap<>();
		int screenWidth;
		int screenHeight;
		int screenScore;

		void selectScreen() {
			String best = null;
			boolean tied = false;
			for (Map.Entry<String, Integer> entry : screens.entrySet()) {
				if (entry.getValue() > screenScore) {
					screenScore = entry.getValue();
					best = entry.getKey();
					tied = false;
				} else if (entry.getValue() == screenScore) tied = true;
			}
			if (best != null && !tied && screenScore >= 300) {
				String[] size = best.split("x");
				screenWidth = Integer.parseInt(size[0]);
				screenHeight = Integer.parseInt(size[1]);
			}
		}
	}
}
