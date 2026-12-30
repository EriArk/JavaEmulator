package ru.playsoftware.j2meloader.input;

import java.util.HashMap;
import java.util.Map;

/** Stable gamepad identities, independent of layout coordinates and controller profiles. */
public final class TouchMappings {
    private TouchMappings() { }
    public static final String[] IDS = {"up", "down", "left", "right", "fire",
            "up_left", "up_right", "down_left", "down_right", "soft_left", "soft_right",
            "action_top", "action_left", "action_right", "action_bottom",
            "stick2/up", "stick2/down", "stick2/left", "stick2/right",
            "stick2/up_left", "stick2/up_right", "stick2/down_left", "stick2/down_right"};
    private static final int[][] DEFAULTS = {{-1}, {-2}, {-3}, {-4}, {-5},
            {-1,-3}, {-1,-4}, {-2,-3}, {-2,-4}, {-6}, {-7}, {49}, {42}, {53}, {48}};
    private static final String[][] DIAGONALS = {{"up","left"}, {"up","right"},
            {"down","left"}, {"down","right"}};

    public static boolean validCode(int code) {
        return code >= -7 && code <= -1 || code >= 48 && code <= 57 || code == 42 || code == 35;
    }
    public static int index(String id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return i;
        return -1;
    }
    public static int[] resolve(Map<String, Integer> mappings, String id) {
        return resolve(mappings, id, TouchMappings::validCode);
    }
    public static int[] resolve(Map<String, Integer> mappings, String id, java.util.function.IntPredicate allowed) {
        int index = index(id);
        if (index < 0) throw new IllegalArgumentException("Unknown touch button: " + id);
        Integer value = mappings == null ? null : mappings.get(id);
        if (value != null && value == ControllerInput.UNBOUND) return new int[0];
        if (value != null && allowed.test(value)) return new int[]{value};
        boolean second = id.startsWith("stick2/");
        int direction = second ? index(id.substring("stick2/".length())) : index;
        if (direction >= 5 && direction <= 8) {
            String prefix = second ? "stick2/" : "";
            String[] pair = DIAGONALS[direction - 5];
            int[] first = resolve(mappings, prefix + pair[0], allowed);
            int[] last = resolve(mappings, prefix + pair[1], allowed);
            if (first.length == 0) return last;
            if (last.length == 0 || last[0] == first[0]) return first;
            return new int[]{first[0], last[0]};
        }
        if (second) return new int[0];
        return DEFAULTS[index].clone();
    }
    public static HashMap<String, Integer> template(boolean numpad) {
        HashMap<String, Integer> result = new HashMap<>();
        if (numpad) {
            result.put("up", 50); result.put("down", 56); result.put("left", 52);
            result.put("right", 54); result.put("fire", 53);
        }
        return result;
    }
    public static String glyph(int code) {
        switch (code) {
            case -1: return "\u2191";
            case -2: return "\u2193";
            case -3: return "\u2190";
            case -4: return "\u2192";
            case -5: return "OK";
            case -6: return "L";
            case -7: return "R";
            default: return validCode(code) ? Character.toString((char) code) : "?";
        }
    }
}
