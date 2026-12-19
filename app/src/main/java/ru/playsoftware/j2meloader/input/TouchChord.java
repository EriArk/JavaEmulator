// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.input;

import ru.playsoftware.j2meloader.config.ProfileModel;

/** A chord augments the slot's ordinary binding. Its first code is also the single-key fallback. */
public final class TouchChord {
    private TouchChord() {}

    public static boolean valid(int[] keys) {
        if (keys == null || keys.length < 2 || keys.length > 64) return false;
        for (int i=0;i<keys.length;i++) {
            if (keys[i] == ControllerInput.UNBOUND) return false;
            for (int j=0;j<i;j++) if (keys[j]==keys[i]) return false;
        }
        return true;
    }

    public static boolean active(ProfileModel p, String slot) {
        if (slot.startsWith("extra:")) {
            if (p.extraTouchButtons != null) for (ExtraTouchButton b:p.extraTouchButtons)
                if (slot.equals("extra:"+b.id)) return true;
            return false;
        }
        if (p.platformControls != null && !p.forcePhoneKeypad && Integer.valueOf(TouchDeck.PHONE).equals(p.touchLayout))
            return slot.startsWith(p.platformControls.slotPrefix());
        return slot.startsWith("literal:") || Integer.valueOf(TouchDeck.GAMEPAD).equals(p.touchLayout)
                && TouchMappings.index(slot) >= 0;
    }

    static int[] resolve(ProfileModel p, String slot, int[] fallback) {
        int[] chord = p.touchChords == null ? null : p.touchChords.get(slot);
        if (chord == null || fallback.length == 0 || !valid(chord) || chord[0] != fallback[0]) return fallback;
        for (int key:chord)
            if (p.platformControls == null ? !TouchMappings.validCode(key) : !p.platformControls.hasKey(key))
                return fallback;
        return chord;
    }

    static void set(ProfileModel p, String slot, int[] keys) {
        if (keys.length > 1) {
            if (p.touchChords == null) p.touchChords = new java.util.HashMap<>();
            p.touchChords.put(slot,keys.clone());
        } else if (p.touchChords != null) p.touchChords.remove(slot);
    }

    static String label(PlatformControls platform,int[] keys) {
        StringBuilder result=new StringBuilder();
        for (int code:keys) {
            if (result.length()>0) result.append('+');
            PlatformControls.Button b=platform==null ? null : platform.find(code);
            result.append(b==null ? TouchMappings.glyph(code) : b.face);
        }
        return result.toString();
    }
}
