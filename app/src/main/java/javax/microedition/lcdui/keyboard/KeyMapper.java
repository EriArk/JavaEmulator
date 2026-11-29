/*
 *  Copyright 2018 Nikita Shakarun
 *  Copyright 2021 Yury Kharchenko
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

package javax.microedition.lcdui.keyboard;

import android.util.SparseIntArray;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;

import androidx.collection.SparseArrayCompat;

import java.util.ArrayList;

import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.input.ControllerInput;

import static javax.microedition.lcdui.Canvas.*;

public class KeyMapper {
	public static final int KEY_OPTIONS_MENU = 0;
	public static final int SE_KEY_SPECIAL_GAMING_A = -13;
	public static final int SE_KEY_SPECIAL_GAMING_B = -14;
	public static final int INPUT_STICK_UP = -1001;
	public static final int INPUT_STICK_DOWN = -1002;
	public static final int INPUT_STICK_LEFT = -1003;
	public static final int INPUT_STICK_RIGHT = -1004;

	private static final int DEFAULT_LAYOUT = 0;
	private static final int SIEMENS_LAYOUT = 1;
	private static final int MOTOROLA_LAYOUT = 2;
	private static final int CUSTOM_LAYOUT = 3;

	private static final int SIEMENS_KEY_UP = -59;
	private static final int SIEMENS_KEY_DOWN = -60;
	private static final int SIEMENS_KEY_LEFT = -61;
	private static final int SIEMENS_KEY_RIGHT = -62;
	private static final int SIEMENS_KEY_SOFT_LEFT = -1;
	private static final int SIEMENS_KEY_SOFT_RIGHT = -4;
	private static final int MOTOROLA_KEY_UP = -1;
	private static final int MOTOROLA_KEY_DOWN = -6;
	private static final int MOTOROLA_KEY_LEFT = -2;
	private static final int MOTOROLA_KEY_RIGHT = -5;
	private static final int MOTOROLA_KEY_FIRE = -20;
	private static final int MOTOROLA_KEY_SOFT_LEFT = -21;
	private static final int MOTOROLA_KEY_SOFT_RIGHT = -22;

	private static final SparseArrayCompat<String> keyCodeToKeyName = new SparseArrayCompat<>();
	private static final SparseIntArray keyCodeToCustom = new SparseIntArray();
	private static final SparseIntArray keyCodeToGameAction = new SparseIntArray();
	private static final SparseIntArray gameActionToKeyCode = new SparseIntArray();
	private static SparseIntArray androidToMIDP;
	private static int layoutType;
    private static int[] carrierKeyCodes;
    private static final int[] EZPLUS_KEYS = {UP, DOWN, LEFT, RIGHT, FIRE, KEY_SOFT_LEFT, KEY_SOFT_RIGHT};
    private static final int[] JPHONE_NATIVE = {KEY_UP, KEY_DOWN, KEY_LEFT, KEY_RIGHT, KEY_FIRE, KEY_SOFT_LEFT, KEY_SOFT_RIGHT};
    private static final int[] JPHONE_GUEST = {UP, DOWN, LEFT, RIGHT, FIRE, -21, -22};

    private static int translateCarrierKey(int code, int[] from, int[] to) {
        for (int i = 0; i < from.length; i++) if (code == from[i]) return to[i];
        return code;
    }

	static {
		keyCodeToGameAction.put(KEY_NUM0, 0);
		keyCodeToGameAction.put(KEY_NUM1, 0);
		keyCodeToGameAction.put(KEY_NUM2, UP);
		keyCodeToGameAction.put(KEY_NUM3, 0);
		keyCodeToGameAction.put(KEY_NUM4, LEFT);
		keyCodeToGameAction.put(KEY_NUM5, FIRE);
		keyCodeToGameAction.put(KEY_NUM6, RIGHT);
		keyCodeToGameAction.put(KEY_NUM7, GAME_A);
		keyCodeToGameAction.put(KEY_NUM8, DOWN);
		keyCodeToGameAction.put(KEY_NUM9, GAME_B);
		keyCodeToGameAction.put(KEY_STAR, GAME_C);
		keyCodeToGameAction.put(KEY_POUND, GAME_D);
		mapKeyCode(KEY_UP, UP, "UP");
		mapKeyCode(KEY_DOWN, DOWN, "DOWN");
		mapKeyCode(KEY_LEFT, LEFT, "LEFT");
		mapKeyCode(KEY_RIGHT, RIGHT, "RIGHT");
		mapKeyCode(KEY_FIRE, FIRE, "SELECT");
		mapKeyCode(KEY_SOFT_LEFT, 0, "SOFT1");
		mapKeyCode(KEY_SOFT_RIGHT, 0, "SOFT2");
		mapKeyCode(KEY_CLEAR, 0, "CLEAR");
		mapKeyCode(KEY_SEND, 0, "SEND");
		mapKeyCode(KEY_END, 0, "END");

		mapGameAction(UP, KEY_UP);
		mapGameAction(LEFT, KEY_LEFT);
		mapGameAction(RIGHT, KEY_RIGHT);
		mapGameAction(DOWN, KEY_DOWN);
		mapGameAction(FIRE, KEY_FIRE);
		mapGameAction(GAME_A, KEY_NUM7);
		mapGameAction(GAME_B, KEY_NUM9);
		mapGameAction(GAME_C, KEY_STAR);
		mapGameAction(GAME_D, KEY_POUND);
	}

	private static void remapKeys() {
		if (layoutType == SIEMENS_LAYOUT) {
			keyCodeToCustom.put(KEY_LEFT, SIEMENS_KEY_LEFT);
			keyCodeToCustom.put(KEY_RIGHT, SIEMENS_KEY_RIGHT);
			keyCodeToCustom.put(KEY_UP, SIEMENS_KEY_UP);
			keyCodeToCustom.put(KEY_DOWN, SIEMENS_KEY_DOWN);
			keyCodeToCustom.put(KEY_SOFT_LEFT, SIEMENS_KEY_SOFT_LEFT);
			keyCodeToCustom.put(KEY_SOFT_RIGHT, SIEMENS_KEY_SOFT_RIGHT);

			mapGameAction(LEFT, SIEMENS_KEY_LEFT);
			mapGameAction(RIGHT, SIEMENS_KEY_RIGHT);
			mapGameAction(UP, SIEMENS_KEY_UP);
			mapGameAction(DOWN, SIEMENS_KEY_DOWN);

			mapKeyCode(SIEMENS_KEY_UP, UP, "UP");
			mapKeyCode(SIEMENS_KEY_DOWN, DOWN, "DOWN");
			mapKeyCode(SIEMENS_KEY_LEFT, LEFT, "LEFT");
			mapKeyCode(SIEMENS_KEY_RIGHT, RIGHT, "RIGHT");
			mapKeyCode(SIEMENS_KEY_SOFT_LEFT, 0, "SOFT1");
			mapKeyCode(SIEMENS_KEY_SOFT_RIGHT, 0, "SOFT2");
		} else if (layoutType == MOTOROLA_LAYOUT) {
			keyCodeToCustom.put(KEY_UP, MOTOROLA_KEY_UP);
			keyCodeToCustom.put(KEY_DOWN, MOTOROLA_KEY_DOWN);
			keyCodeToCustom.put(KEY_LEFT, MOTOROLA_KEY_LEFT);
			keyCodeToCustom.put(KEY_RIGHT, MOTOROLA_KEY_RIGHT);
			keyCodeToCustom.put(KEY_FIRE, MOTOROLA_KEY_FIRE);
			keyCodeToCustom.put(KEY_SOFT_LEFT, MOTOROLA_KEY_SOFT_LEFT);
			keyCodeToCustom.put(KEY_SOFT_RIGHT, MOTOROLA_KEY_SOFT_RIGHT);

			mapGameAction(LEFT, MOTOROLA_KEY_LEFT);
			mapGameAction(RIGHT, MOTOROLA_KEY_RIGHT);
			mapGameAction(UP, MOTOROLA_KEY_UP);
			mapGameAction(DOWN, MOTOROLA_KEY_DOWN);
			mapGameAction(FIRE, MOTOROLA_KEY_FIRE);

			mapKeyCode(MOTOROLA_KEY_UP, UP, "UP");
			mapKeyCode(MOTOROLA_KEY_DOWN, DOWN, "DOWN");
			mapKeyCode(MOTOROLA_KEY_LEFT, LEFT, "LEFT");
			mapKeyCode(MOTOROLA_KEY_RIGHT, RIGHT, "RIGHT");
			mapKeyCode(MOTOROLA_KEY_FIRE, FIRE, "SELECT");
			mapKeyCode(MOTOROLA_KEY_SOFT_LEFT, 0, "SOFT1");
			mapKeyCode(MOTOROLA_KEY_SOFT_RIGHT, 0, "SOFT2");
		}
	}

	private static void mapKeyCode(int midpKeyCode, int gameAction, String keyName) {
		keyCodeToGameAction.put(midpKeyCode, gameAction);
		keyCodeToKeyName.put(midpKeyCode, keyName);
	}

	private static void mapGameAction(int gameAction, int keyCode) {
		gameActionToKeyCode.put(gameAction, keyCode);
	}

	public static int convertAndroidKeyCode(int keyCode, KeyEvent event) {
		if (!event.isShiftPressed()) {
			int map = androidToMIDP.get(keyCode, 0);
			if (map == ControllerInput.UNBOUND) return 0;
			if (map != 0) {
				return map;
			}
		}
		// TODO: 27.06.2021 ignored ascent char combination
		return event.getUnicodeChar() & KeyCharacterMap.COMBINING_ACCENT_MASK;
	}

	public static int convertInputCode(int inputCode) {
		int key = getInputMapping(inputCode);
		return key == ControllerInput.UNBOUND ? 0 : key;
	}

	public static int getInputMapping(int inputCode) {
		return androidToMIDP == null ? 0 : androidToMIDP.get(inputCode, 0);
	}

	public static SparseIntArray resolveMappings(SparseIntArray overrides) {
		SparseIntArray map = getDefaultKeyMap();
		if (overrides != null) {
			for (int i = 0; i < overrides.size(); i++) map.put(overrides.keyAt(i), overrides.valueAt(i));
		}
		return map;
	}

	public static int convertKeyCode(int keyCode) {
		if (carrierKeyCodes != null) return translateCarrierKey(keyCode, JPHONE_NATIVE, carrierKeyCodes);
		if (layoutType == DEFAULT_LAYOUT) {
			return keyCode;
		}
		return keyCodeToCustom.get(keyCode, keyCode);
	}

	public static void setKeyMapping(ProfileModel params) {
		setKeyMapping(params, false);
    }

    public static void setKeyMapping(ProfileModel params, boolean jPhone) {
        setKeyMapping(params, jPhone, false);
    }

    public static void setKeyMapping(ProfileModel params, boolean jPhone, boolean ezplus) {
        layoutType = params.keyCodesLayout;
        carrierKeyCodes = null;
        if (layoutType == DEFAULT_LAYOUT) {
            if (ezplus) carrierKeyCodes = EZPLUS_KEYS;
            else if (jPhone) carrierKeyCodes = JPHONE_GUEST;
        }
		SparseIntArray map = getDefaultKeyMap();
		params.ensureKeyMappingProfiles();
		SparseIntArray customKeyMap = params.getActiveKeyMappings();
		if (customKeyMap != null) {
			for (int i = 0, size = customKeyMap.size(); i < size; i++) {
				map.put(customKeyMap.keyAt(i), customKeyMap.valueAt(i));
			}
		}
		androidToMIDP = map;
		remapKeys();
	}

	public static int getKeyCode(int gameAction) {
		int key = gameActionToKeyCode.get(gameAction, Integer.MAX_VALUE);
        return carrierKeyCodes != null ? translateCarrierKey(key, JPHONE_NATIVE, carrierKeyCodes) : key;
	}

	public static int getGameAction(int keyCode) {
		if (carrierKeyCodes != null) keyCode = translateCarrierKey(keyCode, carrierKeyCodes, JPHONE_NATIVE);
        return keyCodeToGameAction.get(keyCode, 0);
	}

	public static String getKeyName(int keyCode) {
		if (carrierKeyCodes != null) keyCode = translateCarrierKey(keyCode, carrierKeyCodes, JPHONE_NATIVE);
        String name = keyCodeToKeyName.get(keyCode);
		if (name == null) {
			if (Character.isValidCodePoint(keyCode)) {
				name = new String(Character.toChars(keyCode));
			}
		}
		return name;
	}

	public static SparseIntArray getDefaultKeyMap() {
		SparseIntArray map = new SparseIntArray();
		map.append(KeyEvent.KEYCODE_SOFT_LEFT, KEY_SOFT_LEFT);
		map.append(KeyEvent.KEYCODE_SOFT_RIGHT, KEY_SOFT_RIGHT);
		map.append(KeyEvent.KEYCODE_BACK, KEY_OPTIONS_MENU);
		map.append(KeyEvent.KEYCODE_CALL, KEY_SEND);
		map.append(KeyEvent.KEYCODE_ENDCALL, KEY_END);
		map.append(KeyEvent.KEYCODE_0, KEY_NUM0);
		map.append(KeyEvent.KEYCODE_1, KEY_NUM1);
		map.append(KeyEvent.KEYCODE_2, KEY_NUM2);
		map.append(KeyEvent.KEYCODE_3, KEY_NUM3);
		map.append(KeyEvent.KEYCODE_4, KEY_NUM4);
		map.append(KeyEvent.KEYCODE_5, KEY_NUM5);
		map.append(KeyEvent.KEYCODE_6, KEY_NUM6);
		map.append(KeyEvent.KEYCODE_7, KEY_NUM7);
		map.append(KeyEvent.KEYCODE_8, KEY_NUM8);
		map.append(KeyEvent.KEYCODE_9, KEY_NUM9);
		map.append(KeyEvent.KEYCODE_STAR, KEY_STAR);
		map.append(KeyEvent.KEYCODE_POUND, KEY_POUND);
		map.append(KeyEvent.KEYCODE_DPAD_UP, KEY_UP);
		map.append(KeyEvent.KEYCODE_DPAD_DOWN, KEY_DOWN);
		map.append(KeyEvent.KEYCODE_DPAD_LEFT, KEY_LEFT);
		map.append(KeyEvent.KEYCODE_DPAD_RIGHT, KEY_RIGHT);
		map.append(KeyEvent.KEYCODE_DPAD_CENTER, KEY_FIRE);
		map.append(INPUT_STICK_UP, KEY_UP);
		map.append(INPUT_STICK_DOWN, KEY_DOWN);
		map.append(INPUT_STICK_LEFT, KEY_LEFT);
		map.append(INPUT_STICK_RIGHT, KEY_RIGHT);
		map.append(KeyEvent.KEYCODE_ENTER, KEY_FIRE);
		map.append(KeyEvent.KEYCODE_NUMPAD_ENTER, KEY_FIRE);
		map.append(KeyEvent.KEYCODE_BUTTON_A, KEY_FIRE);
		map.append(KeyEvent.KEYCODE_BUTTON_B, KEY_SOFT_RIGHT);
		map.append(KeyEvent.KEYCODE_BUTTON_X, KEY_SOFT_LEFT);
		map.append(KeyEvent.KEYCODE_BUTTON_Y, KEY_NUM5);
		map.append(KeyEvent.KEYCODE_BUTTON_L1, KEY_STAR);
		map.append(KeyEvent.KEYCODE_BUTTON_R1, KEY_POUND);
		map.append(KeyEvent.KEYCODE_BUTTON_L2, KEY_NUM7);
		map.append(KeyEvent.KEYCODE_BUTTON_R2, KEY_NUM9);
		map.append(KeyEvent.KEYCODE_BUTTON_SELECT, KEY_SOFT_LEFT);
		map.append(KeyEvent.KEYCODE_BUTTON_START, KEY_SOFT_RIGHT);
		map.append(KeyEvent.KEYCODE_BUTTON_THUMBL, KEY_NUM0);
		map.append(KeyEvent.KEYCODE_BUTTON_THUMBR, KEY_FIRE);
		map.append(KeyEvent.KEYCODE_DEL, KEY_CLEAR);
		return map;
	}

	public static ArrayList<ProfileModel.KeyMappingProfile> createBuiltInProfiles() {
		ArrayList<ProfileModel.KeyMappingProfile> profiles = new ArrayList<>();
		profiles.add(new ProfileModel.KeyMappingProfile("Native arrows", null));
		profiles.add(new ProfileModel.KeyMappingProfile("Numpad 2/4/6/8", getNumpadMovementKeyMap()));
		profiles.add(new ProfileModel.KeyMappingProfile("Numpad diagonals", getNumpadDiagonalKeyMap()));
		profiles.add(new ProfileModel.KeyMappingProfile("Action digits", getActionDigitsKeyMap()));
		return profiles;
	}

	public static SparseIntArray getNumpadMovementKeyMap() {
		SparseIntArray map = getDefaultKeyMap();
		map.put(KeyEvent.KEYCODE_DPAD_UP, KEY_NUM2);
		map.put(KeyEvent.KEYCODE_DPAD_LEFT, KEY_NUM4);
		map.put(KeyEvent.KEYCODE_DPAD_RIGHT, KEY_NUM6);
		map.put(KeyEvent.KEYCODE_DPAD_DOWN, KEY_NUM8);
		map.put(INPUT_STICK_UP, KEY_NUM2);
		map.put(INPUT_STICK_LEFT, KEY_NUM4);
		map.put(INPUT_STICK_RIGHT, KEY_NUM6);
		map.put(INPUT_STICK_DOWN, KEY_NUM8);
		map.put(KeyEvent.KEYCODE_BUTTON_A, KEY_NUM5);
		return map;
	}

	public static SparseIntArray getNumpadDiagonalKeyMap() {
		SparseIntArray map = getNumpadMovementKeyMap();
		map.put(KeyEvent.KEYCODE_BUTTON_L1, KEY_NUM1);
		map.put(KeyEvent.KEYCODE_BUTTON_R1, KEY_NUM3);
		map.put(KeyEvent.KEYCODE_BUTTON_L2, KEY_NUM7);
		map.put(KeyEvent.KEYCODE_BUTTON_R2, KEY_NUM9);
		return map;
	}

	public static SparseIntArray getEightWayKeyMap() {
		SparseIntArray map = getNumpadMovementKeyMap();
		int[] inputs = {ControllerInput.DPAD_UL, ControllerInput.DPAD_UR,
				ControllerInput.DPAD_DL, ControllerInput.DPAD_DR, ControllerInput.STICK_UL,
				ControllerInput.STICK_UR, ControllerInput.STICK_DL, ControllerInput.STICK_DR};
		int[] keys = {KEY_NUM1, KEY_NUM3, KEY_NUM7, KEY_NUM9};
		for (int i = 0; i < inputs.length; i++) map.put(inputs[i], keys[i % 4]);
		return map;
	}

	public static SparseIntArray getActionDigitsKeyMap() {
		SparseIntArray map = getDefaultKeyMap();
		map.put(KeyEvent.KEYCODE_BUTTON_A, KEY_NUM5);
		map.put(KeyEvent.KEYCODE_BUTTON_B, KEY_NUM0);
		map.put(KeyEvent.KEYCODE_BUTTON_X, KEY_STAR);
		map.put(KeyEvent.KEYCODE_BUTTON_Y, KEY_POUND);
		map.put(KeyEvent.KEYCODE_BUTTON_L1, KEY_SOFT_LEFT);
		map.put(KeyEvent.KEYCODE_BUTTON_R1, KEY_SOFT_RIGHT);
		return map;
	}
}
