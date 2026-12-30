/*
 *  Copyright 2020 Yury Kharchenko
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */

package ru.playsoftware.j2meloader.config;

import android.util.SparseIntArray;

import com.google.gson.annotations.JsonAdapter;
import com.google.gson.annotations.SerializedName;

import java.io.File;
import java.util.ArrayList;
import java.util.Objects;
import java.util.Set;

import javax.microedition.lcdui.keyboard.KeyMapper;
import javax.microedition.lcdui.keyboard.VirtualKeyboard;
import javax.microedition.util.ContextHolder;

import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.util.SparseIntArrayAdapter;

public class ProfileModel {
	static final int DEFAULT_SCREEN_BACKGROUND = 0x101218;
	static final int DEFAULT_KEY_OUTLINE = 0x3E4652;
	static final int DEFAULT_KEY_TEXT = 0xE6EDF3;
	static final int DEFAULT_KEY_BACKGROUND = 0x20242C;
	static final int DEFAULT_PRESSED_TEXT = 0x101218;
	static final int DEFAULT_PRESSED_BACKGROUND = 0xFFB62E;
    @SerializedName("sharedSettings")
    public boolean sharedSettings;
    @SerializedName("sharedProfileId")
    public String sharedProfileId;
    @SerializedName("sharedOverrides")
    @JsonAdapter(SharedValuesAdapter.class)
    public com.google.gson.JsonObject sharedOverrides;
    @SerializedName("sharedPortable")
    @JsonAdapter(SharedValuesAdapter.class)
    public com.google.gson.JsonObject sharedPortable;
    @SerializedName("sharedPortableName")
    public String sharedPortableName;
    @SerializedName("sharedResolved")
    @JsonAdapter(SharedValuesAdapter.class)
    public com.google.gson.JsonObject sharedSnapshot;
    @SerializedName("graphicsSettings")
    public boolean graphicsSettings;
    @SerializedName("graphicsProfileId")
    public String graphicsProfileId;
    @SerializedName("graphicsOverrides")
    @JsonAdapter(SharedValuesAdapter.class)
    public com.google.gson.JsonObject graphicsOverrides;
    @SerializedName("graphicsPortable")
    @JsonAdapter(SharedValuesAdapter.class)
    public com.google.gson.JsonObject graphicsPortable;
    @SerializedName("graphicsPortableName")
    public String graphicsPortableName;
    @SerializedName("graphicsResolved")
    @JsonAdapter(SharedValuesAdapter.class)
    public com.google.gson.JsonObject graphicsSnapshot;
    @SerializedName("physicalSettings")
    public boolean physicalSettings;
    @SerializedName("physicalProfileId")
    public String physicalProfileId;
    @SerializedName("physicalOverrides")
    @JsonAdapter(SharedValuesAdapter.class)
    public com.google.gson.JsonObject physicalOverrides;
    @SerializedName("physicalPortable")
    @JsonAdapter(SharedValuesAdapter.class)
    public com.google.gson.JsonObject physicalPortable;
    @SerializedName("physicalPortableName")
    public String physicalPortableName;
    @SerializedName("physicalResolved")
    @JsonAdapter(SharedValuesAdapter.class)
    public com.google.gson.JsonObject physicalSnapshot;
    public transient File sharedRoot;

    @SerializedName("touchChords")
    public java.util.HashMap<String, int[]> touchChords;
    @SerializedName("extraTouchButtons")
    public java.util.ArrayList<ru.playsoftware.j2meloader.input.ExtraTouchButton> extraTouchButtons;
	public static final int VERSION = 4;
	/** True if this is a new profile (not yet saved to file) */
	public final transient boolean isNew;

	public transient File dir;
	transient ProfileModel previewBaseline;

	@SerializedName("Version")
	public int version;

	@SerializedName("ScreenWidth")
	public int screenWidth;

	@SerializedName("ScreenHeight")
	public int screenHeight;

	@SerializedName("ScreenBackgroundColor")
	public int screenBackgroundColor;

	@SerializedName("ScreenScaleRatio")
	public int screenScaleRatio;

	@SerializedName("Orientation")
	public int orientation;

	@SerializedName("ScreenRotation")
	public int screenRotation;

	@SerializedName("ScreenScaleToFit")
	public boolean screenScaleToFit;

	@SerializedName("ScreenKeepAspectRatio")
	public boolean screenKeepAspectRatio;

	@SerializedName("ScreenScaleType")
	public int screenScaleType;

	@SerializedName("ScreenGravity")
	public int screenGravity;

	@SerializedName("ScreenFilter")
	public boolean screenFilter;
	@SerializedName("RetroShader")
	public int retroShader;
	public int getRetroShader() { return retroShader >= 1 && retroShader <= 2 ? retroShader : 0; }
	@SerializedName("FsrUpscaling")
	public boolean fsrUpscaling;
	@SerializedName("FsrSharpness")
	public int fsrSharpness = 50;
	@SerializedName("FrameInterpolation")
	public boolean frameInterpolation;
	@SerializedName("MophunCpuBudget")
	public int mophunCpuBudget = 100;
	@SerializedName("MophunCaptureEnhanced")
	public boolean mophunCaptureEnhanced = true;

	@SerializedName("ScreenEffect")
	public int screenEffect;
	@SerializedName("ScreenEffectIntensity")
	public int screenEffectIntensity = 70;
	@SerializedName("ScreenshotWithEffect")
	public boolean screenshotWithEffect;

	@SerializedName("ImmediateMode")
	public boolean immediateMode;

	@SerializedName("HwAcceleration")
	public boolean hwAcceleration;

	@SerializedName("GraphicsMode")
	public int graphicsMode;

	@SerializedName("Shader")
	public ShaderInfo shader;

	@SerializedName("ParallelRedrawScreen")
	public boolean parallelRedrawScreen;

	@SerializedName("ShowFps")
	public boolean showFps;

	@SerializedName("FpsLimit")
	public int fpsLimit;
	// Null preserves the native engines' historical default; zero explicitly means unlimited.
	@SerializedName("NativeFpsLimit")
	public Integer nativeFpsLimit;
	@SerializedName("SymbianScreenPreset")
	public int symbianScreenPreset;
	public int getSymbianScreenPreset() {
		return symbianScreenPreset >= 0 && symbianScreenPreset <= 2 ? symbianScreenPreset : 0;
	}
	@SerializedName("EmulationSpeed")
	public int emulationSpeed = 100;
	@SerializedName("FastForwardSpeed")
	public int fastForwardSpeed = 200;
	@SerializedName("FastForwardButton")
	public int fastForwardButton;
	@SerializedName("FastForwardToggle")
	public boolean fastForwardToggle;
	@SerializedName("FastForwardOnScreen")
	public boolean fastForwardOnScreen = true;

	public int getEmulationSpeed() {
		return ru.playsoftware.j2meloader.runtime.EmulationClock.normalize(emulationSpeed);
	}

	public int getNativeFpsLimit() {
		return nativeFpsLimit == null ? 60 : Math.max(0, Math.min(240, nativeFpsLimit));
	}

	@SerializedName("ForceFullscreen")
	public boolean forceFullscreen;

	@SerializedName("FontSizeSmall")
	public int fontSizeSmall;

	@SerializedName("FontSizeMedium")
	public int fontSizeMedium;

	@SerializedName("FontSizeLarge")
	public int fontSizeLarge;

	@SerializedName("FontApplyDimensions")
	public boolean fontApplyDimensions;

	@SerializedName("FontAntiAlias")
	public boolean fontAA;

	@SerializedName("NokiaGestureKeys")
	public boolean nokiaGestureKeys;

	@SerializedName("TouchInput")
	public boolean touchInput;

	@SerializedName("ShowKeyboard")
	public boolean showKeyboard;

	@SerializedName("VirtualKeyboardType")
	public int vkType;

	@SerializedName("touchLayout")
	public Integer touchLayout;
    @SerializedName("legacyKeypad")
    public javax.microedition.lcdui.keyboard.LegacyLayout legacyKeypad;

    public boolean usesSharedKeypad() {
        return touchLayout != null && touchLayout == ru.playsoftware.j2meloader.input.TouchDeck.SHARED_LEGACY && legacyKeypad != null;
    }
    @SerializedName("PewStandalone")
    public boolean pewStandalone;
    @SerializedName("PlaydateCrankStick")
    public int playdateCrankStick; // 0 right, 1 left, 2 buttons only
    public transient ru.playsoftware.j2meloader.input.PlatformControls platformControls;
    /** Last bound target for resolving a portable game config without a running host. */
    @SerializedName("touchControlSet")
    public String touchControlSet;
    transient boolean usesTouchDefault;
    private transient Set<String> automaticUnbound;
    private transient String automaticProfileId;

    void setAutomaticUnbound(Set<String> slots) {
        automaticUnbound = slots;
        automaticProfileId = sharedProfileId;
    }

    void copyAutomaticUnbound(ProfileModel source) {
        // Derived once during resolution. Edits only mutate the per-game copy below.
        automaticUnbound = source.automaticUnbound;
        automaticProfileId = source.automaticProfileId;
        usesTouchDefault = source.usesTouchDefault;
    }

    // Only a partial edit of an adapted pad needs this information. Old mapping
    // tables and imported layouts own every slot, including deliberate unbinds.
    @SerializedName("touchInheritedUnbound")
    public Set<String> touchInheritedUnbound;

    private Set<String> inheritedUnbound() {
        if (touchInheritedUnbound != null) return touchInheritedUnbound;
        if (!Objects.equals(automaticProfileId, sharedProfileId)
                || sharedOverrides != null && sharedOverrides.has("touchGamepadMappings")) return null;
        return automaticUnbound;
    }

    public boolean isAutomaticallyUnbound(String slot) {
        Set<String> inherited = inheritedUnbound();
        if (inherited == null || !inherited.contains(slot)) return false;
        Integer code = touchGamepadMappings == null ? null : touchGamepadMappings.get(slot);
        return code != null && code == ControllerInput.UNBOUND;
    }

    public void setGamepadBinding(String slot, Integer code) {
        Integer old = touchGamepadMappings == null ? null : touchGamepadMappings.get(slot);
        if (Objects.equals(old, code) && !isAutomaticallyUnbound(slot)) return;
        Set<String> inherited = inheritedUnbound();
        if (inherited != null && !inherited.isEmpty()) {
            if (touchInheritedUnbound == null) touchInheritedUnbound = new java.util.TreeSet<>(inherited);
            // Choosing Unbound explicitly restores this slot even when the code is unchanged.
            touchInheritedUnbound.remove(slot);
        }
        if (touchGamepadMappings == null) touchGamepadMappings = new java.util.HashMap<>();
        if (code == null) touchGamepadMappings.remove(slot);
        else touchGamepadMappings.put(slot, code);
    }

    @SerializedName("forcePhoneKeypad")
    public boolean forcePhoneKeypad;
	@SerializedName("touchKeypadOverlay")
	public boolean touchKeypadOverlay;
    @SerializedName("controllerTouchZones")
    public java.util.Map<Integer, float[]> controllerTouchZones;

    @SerializedName("splitDpadLeft")
    public boolean splitDpadLeft;
    @SerializedName("touchLeftStick") public boolean touchLeftStick;
    @SerializedName("touchRightStick") public boolean touchRightStick;
    @SerializedName("touchGamepadOverlay") public boolean touchGamepadOverlay;
    @SerializedName("touchLeftDeadZone") public int touchLeftDeadZone = 24;
    @SerializedName("touchRightDeadZone") public int touchRightDeadZone = 24;
	@SerializedName("touchSize")
	public int touchSize;
    @SerializedName("minimalTouchStyle")
    public boolean minimalTouchStyle;

	@SerializedName("touchTheme")
	public int touchTheme;
	@SerializedName("touchOpacity")
	public int touchOpacity = 100;
	@SerializedName("compactGameBar")
	public boolean compactGameBar;
    @SerializedName("dockGameBar")
    public boolean dockGameBar;
	@SerializedName("gameHandleVisible")
	public boolean gameHandleVisible = true;
	@SerializedName("gameShortcutOpacity")
	public int gameShortcutOpacity = 100;
	@SerializedName("gameHandlePortrait")
	public ru.playsoftware.j2meloader.input.TouchPlacement gameHandlePortrait;
	@SerializedName("gameHandleLandscape")
	public ru.playsoftware.j2meloader.input.TouchPlacement gameHandleLandscape;
	@SerializedName("touchPortraitReach")
	public float touchPortraitReach;
	@SerializedName("touchLandscapeReach")
	public float touchLandscapeReach;
	@SerializedName("buttonGeometry")
    public java.util.HashMap<String, ru.playsoftware.j2meloader.input.ButtonGeometry> buttonGeometry;

	@SerializedName("touchPlacements")
	public java.util.HashMap<String, ru.playsoftware.j2meloader.input.TouchPlacement> touchPlacements;
	@SerializedName("touchGamepadMappings")
	public java.util.HashMap<String, Integer> touchGamepadMappings;
    @SerializedName("platformTouchMappings")
    public java.util.HashMap<String, Integer> platformTouchMappings;

	@SerializedName("ButtonShape")
	public int vkButtonShape;

	@SerializedName("VirtualKeyboardAlpha")
	public int vkAlpha;

	@SerializedName("VirtualKeyboardForceOpacity")
	public boolean vkForceOpacity;

	@SerializedName("VirtualKeyboardFeedback")
	public boolean vkFeedback;

	@SerializedName("VirtualKeyboardDelay")
	public int vkHideDelay;

	@SerializedName("VirtualKeyboardColorBackground")
	public int vkBgColor;

	@SerializedName("VirtualKeyboardColorBackgroundSelected")
	public int vkBgColorSelected;

	@SerializedName("VirtualKeyboardColorForeground")
	public int vkFgColor;

	@SerializedName("VirtualKeyboardColorForegroundSelected")
	public int vkFgColorSelected;

	@SerializedName("VirtualKeyboardColorOutline")
	public int vkOutlineColor;

	@SerializedName("Layout")
	public int keyCodesLayout;

	@JsonAdapter(SparseIntArrayAdapter.class)
	@SerializedName("KeyCodeMap")
	public SparseIntArray keyCodeMap;

	@JsonAdapter(SparseIntArrayAdapter.class)
	@SerializedName("KeyMappings")
	public SparseIntArray keyMappings;

	@SerializedName("ActiveKeyMappingProfile")
	public int activeKeyMappingProfile;

	@SerializedName("KeyMappingProfiles")
	public ArrayList<KeyMappingProfile> keyMappingProfiles;

	@SerializedName("SystemProperties")
	public String systemProperties;

	@SerializedName("CompatibilityTested")
	public boolean compatibilityTested;

	@SerializedName("CompatibilityProfile")
	public String compatibilityProfile;

	@SerializedName("CompatibilityScore")
	public int compatibilityScore;
	@SerializedName("compatibilityConfidence")
	public String compatibilityConfidence;
	@SerializedName("compatibilityReasons")
	public String compatibilityReasons;
	@SerializedName("suggestedCompatibilityProfile")
	public String suggestedCompatibilityProfile;
	@SerializedName("detectedScreenWidth")
	public int detectedScreenWidth;
	@SerializedName("detectedScreenHeight")
	public int detectedScreenHeight;

	public static class KeyMappingProfile {
		@SerializedName("Name")
		public String name;

		@JsonAdapter(SparseIntArrayAdapter.class)
		@SerializedName("Mappings")
		public SparseIntArray mappings;

		@SuppressWarnings("unused")
		public KeyMappingProfile() {
		}

		public KeyMappingProfile(String name, SparseIntArray mappings) {
			this.name = name;
			this.mappings = mappings;
		}
	}

	@SuppressWarnings("unused") // Gson uses default constructor if present
	public ProfileModel() {
		isNew = false;
	}

	@SerializedName("ControlMode")
	public int controlMode;
	@SerializedName("TouchVisibility")
	public Integer touchVisibility;

	public int getTouchVisibility() {
		// Old Phone profiles may deliberately hide their keypad. Old Handheld profiles
		// disabled both switches; those use automatic detection in the unified app.
		if (touchVisibility == null) return !showKeyboard && touchInput ? 2 : 0;
		return Math.max(0, Math.min(2, touchVisibility));
	}

	public ProfileModel(File dir) {
		this.dir = dir;
		isNew = true;
		version = VERSION;
		screenWidth = 240;
		screenHeight = 320;
		screenBackgroundColor = DEFAULT_SCREEN_BACKGROUND;
		screenScaleType = 1;
		screenGravity = 2;
		screenScaleRatio = 100;
		orientation = 1;
		screenScaleToFit = true;
		screenKeepAspectRatio = true;
		graphicsMode = 1;

		// Zero selects the existing resolution-based font sizes after preparation.
		fontSizeSmall = 0;
		fontSizeMedium = 0;
		fontSizeLarge = 0;
		fontAA = true;

		showKeyboard = true;
		touchVisibility = 0;
		touchLayout = 0;
		touchInput = true;

		vkButtonShape = VirtualKeyboard.ROUND_RECT_SHAPE;
		vkAlpha = 64;

		vkBgColor = DEFAULT_KEY_BACKGROUND;
		vkFgColor = DEFAULT_KEY_TEXT;
		vkBgColorSelected = DEFAULT_PRESSED_BACKGROUND;
		vkFgColorSelected = DEFAULT_PRESSED_TEXT;
		vkOutlineColor = DEFAULT_KEY_OUTLINE;
		systemProperties = ContextHolder.getAssetAsString("defaults/system.props");
		keyMappingProfiles = KeyMapper.createBuiltInProfiles();
		activeKeyMappingProfile = 0;
        if (dir != null) SharedProfiles.resolve(this, false);
	}

	public void ensureKeyMappingProfiles() {
		if (keyMappingProfiles != null && keyMappingProfiles.size() > 0) {
			if (activeKeyMappingProfile < 0 || activeKeyMappingProfile >= keyMappingProfiles.size()) {
				activeKeyMappingProfile = 0;
			}
			return;
		}
		keyMappingProfiles = KeyMapper.createBuiltInProfiles();
		if (keyMappings != null) {
			keyMappingProfiles.add(new KeyMappingProfile("Custom", keyMappings.clone()));
			activeKeyMappingProfile = keyMappingProfiles.size() - 1;
		} else {
			activeKeyMappingProfile = 0;
		}
	}

	public SparseIntArray getActiveKeyMappings() {
		ensureKeyMappingProfiles();
		KeyMappingProfile profile = keyMappingProfiles.get(activeKeyMappingProfile);
		return profile.mappings;
	}

	public int ensureCustomKeyMappingProfile() {
		ensureKeyMappingProfiles();
		for (int i = 0, size = keyMappingProfiles.size(); i < size; i++) {
			KeyMappingProfile profile = keyMappingProfiles.get(i);
			if ("Custom".equals(profile.name)) {
				activeKeyMappingProfile = i;
				return i;
			}
		}
		SparseIntArray current = getActiveKeyMappings();
		SparseIntArray mappings = current == null ? KeyMapper.getDefaultKeyMap() : current.clone();
		keyMappingProfiles.add(new KeyMappingProfile("Custom", mappings));
		activeKeyMappingProfile = keyMappingProfiles.size() - 1;
		return activeKeyMappingProfile;
	}

	public void setActiveKeyMappingProfile(int index) {
		ensureKeyMappingProfiles();
		if (index >= 0 && index < keyMappingProfiles.size()) {
			activeKeyMappingProfile = index;
			keyMappings = getActiveKeyMappings();
		}
	}

	public void setActiveKeyMappings(SparseIntArray mappings) {
		ensureKeyMappingProfiles();
		keyMappingProfiles.get(activeKeyMappingProfile).mappings = mappings;
		keyMappings = mappings;
	}
}
