// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import android.util.SparseIntArray;
import static android.view.KeyEvent.*;
import com.google.gson.JsonObject;
import java.io.File;
import java.util.*;
import ru.playsoftware.j2meloader.input.*;
import static ru.playsoftware.j2meloader.input.TouchDeck.*;
import static ru.playsoftware.j2meloader.config.SharedProfiles.CONTROLS;

/** A resolved snapshot, never an assignment to a shared profile. */
public final class TouchTemplate {
    static final String[] FIELDS = {"touchLayout","touchKeypadOverlay","touchSize","touchTheme",
            "touchOpacity","touchPortraitReach","touchLandscapeReach","touchPlacements",
            "touchGamepadMappings","extraTouchButtons","TouchVisibility","platformTouchMappings",
            "compactGameBar","splitDpadLeft","touchLeftStick","touchRightStick","touchGamepadOverlay",
            "touchLeftDeadZone","touchRightDeadZone","legacyKeypad","buttonGeometry",
            "forcePhoneKeypad","minimalTouchStyle","dockGameBar","touchChords"};
    public final String name, controlSet;
    final ProfileModel source;

    static String engine(PlatformControls controls) {
        if (controls == null) return "phone";
        for (String engine : SharedProfileDialog.ENGINES)
            if (PlatformControls.forEngine(engine) == controls) return engine;
        throw new IllegalArgumentException();
    }

    // null is unknown. A known phone layout has a null PlatformControls object,
    // so only turn IDs into runtime controls after resolving the source.
    static String knownSource(String id) {
        if ("phone".equals(id)) return id;
        PlatformControls controls = PlatformControls.forEngine(id);
        return controls == null ? null : engine(controls);
    }

    static List<String> sources(String stored, ProfileModel profile) {
        String known = knownSource(stored);
        if (known != null) return Collections.singletonList(known);

        Set<String> prefixes = new HashSet<>();
        boolean phone = profile.usesSharedKeypad() || Objects.equals(profile.touchLayout, LEGACY)
                || profile.forcePhoneKeypad;
        if (profile.buttonGeometry != null) {
            for (String key : profile.buttonGeometry.keySet()) {
                if (!key.startsWith("wide:") && !key.startsWith("tall:")) continue;
                String slot = key.substring(5);
                if (slot.startsWith(PHONE + ":platform:")) collectPrefix(prefixes,slot.substring(2));
                else if (slot.startsWith(PHONE + ":literal:")) phone = true;
            }
        }
        if (profile.platformTouchMappings != null)
            for (String slot : profile.platformTouchMappings.keySet()) collectPrefix(prefixes,slot);
        if (profile.touchChords != null)
            for (String slot : profile.touchChords.keySet()) collectPrefix(prefixes,slot);

        // Generic sticks, extra keys and guest numbers do not identify a platform.
        // Aliases (e.g. MRE and KaiOS) share one registered control set.
        Set<String> all = new LinkedHashSet<>(), matches = new LinkedHashSet<>();
        all.add("phone");
        if (phone) matches.add("phone");
        for (String id : SharedProfileDialog.ENGINES) {
            PlatformControls controls = PlatformControls.forEngine(id);
            if (controls == null) continue;
            String canonical = engine(controls);
            all.add(canonical);
            if (prefixes.remove(controls.slotPrefix())) matches.add(canonical);
        }
        return new ArrayList<>(matches.isEmpty() || !prefixes.isEmpty() ? all : matches);
    }

    private static void collectPrefix(Set<String> prefixes, String slot) {
        if (!slot.startsWith("platform:")) return;
        int end = slot.indexOf(':', "platform:".length());
        if (end > 0) prefixes.add(slot.substring(0,end+1));
    }

    // Only slots the non-keypad adapter itself can suppress are transferable.
    private static final Set<String> AUTOMATIC_SLOTS = new HashSet<>(Arrays.asList(
            "action_bottom", "action_right", "action_left", "action_top", "fire", "soft_left", "soft_right"));
    static {
        for (char digit : "0123456789*#".toCharArray()) AUTOMATIC_SLOTS.add("literal:" + (int) digit);
    }

    static boolean automaticSlot(String slot) {
        return AUTOMATIC_SLOTS.contains(slot);
    }

    static Set<String> automaticSlots(ProfileModel p) {
        if (!Objects.equals(p.touchLayout, GAMEPAD) || p.touchGamepadMappings == null) return null;
        Set<String> slots = new TreeSet<>();
        for (String slot : AUTOMATIC_SLOTS)
            if (p.isAutomaticallyUnbound(slot)) slots.add(slot);
        return slots.isEmpty() ? null : slots;
    }

    static JsonObject values(ProfileModel model) {
        JsonObject all = CONTROLS.values(model), filtered = new JsonObject();
        for (String key : FIELDS) filtered.add(key, all.get(key));
        return filtered;
    }

    static boolean nativeKeys(ProfileModel p) {
        return p.platformControls != null && !p.forcePhoneKeypad && Objects.equals(p.touchLayout, PHONE);
    }

    static String geometryPrefix(ProfileModel p) {
        return p.touchLayout + ":" + (nativeKeys(p) ? p.platformControls.slotPrefix() : "");
    }

    static boolean activeGeometry(ProfileModel p, String key) {
        if (!(key.startsWith("tall:") || key.startsWith("wide:"))) return false;
        String suffix = key.substring(5), prefix = geometryPrefix(p);
        return suffix.startsWith(prefix) && (nativeKeys(p) || !suffix.substring(prefix.length()).startsWith("platform:"));
    }

    static boolean activeGroup(ProfileModel p, String key) {
        String group = nativeKeys(p) ? "platform" : String.valueOf(p.touchLayout);
        return key.matches("(portrait|landscape):" + group + ":[01](:overlay)?");
    }

    public TouchTemplate(String name, ProfileModel resolved) {
        this.name = name.trim();
        controlSet = engine(resolved.platformControls);
        source = new ProfileModel();
        CONTROLS.applyValues(source, values(resolved));
        source.platformControls = resolved.platformControls;
        source.touchInheritedUnbound = automaticSlots(resolved);
        source.touchVisibility = resolved.getTouchVisibility();
        if (Objects.equals(source.touchLayout, LEGACY) || source.touchLayout == null &&
                resolved.dir != null && new File(resolved.dir,Config.MIDLET_KEY_LAYOUT_FILE).isFile()) {
            source.legacyKeypad = LegacyKeypadEditor.capture(ProfilesManager.copy(resolved));
            source.touchLayout = SHARED_LEGACY;
        }
        if (source.touchLayout == null) source.touchLayout = PHONE;
        if (!source.usesSharedKeypad()) source.legacyKeypad = null;
        if (!nativeKeys(source)) source.platformTouchMappings = null;
        else if (source.platformTouchMappings != null)
            source.platformTouchMappings.keySet().removeIf(k -> !k.startsWith(source.platformControls.slotPrefix()));
        if (source.buttonGeometry != null) source.buttonGeometry.keySet().removeIf(k -> !activeGeometry(source,k));
        if (source.touchPlacements != null) source.touchPlacements.keySet().removeIf(k -> !activeGroup(source,k));
        if (source.touchLayout != GAMEPAD && !nativeKeys(source) && source.extraTouchButtons != null) {
            source.extraTouchButtons.removeIf(b -> b.shape == null || source.usesSharedKeypad());
            if (source.extraTouchButtons.isEmpty()) source.extraTouchButtons = null;
        }
        if (source.touchChords != null)
            source.touchChords.entrySet().removeIf(e -> !activeChord(source, e.getKey(), e.getValue()));
        if (source.touchLayout != GAMEPAD && source.touchGamepadMappings != null)
            source.touchGamepadMappings.keySet().removeIf(k -> !k.startsWith("literal:") || nativeKeys(source));
    }

    // Bindings and chords inherit separately. Like TouchChord.resolve, ignore a chord
    // when the button has been reassigned to a different first key.
    private static boolean activeChord(ProfileModel p, String slot, int[] keys) {
        if (!TouchChord.valid(keys)) return false;
        if (slot.startsWith("extra:")) {
            if (p.extraTouchButtons != null) for (ExtraTouchButton button : p.extraTouchButtons)
                if (slot.equals("extra:" + button.id)) return button.code == keys[0];
            return false;
        }
        if (!TouchChord.active(p, slot)) return false;
        Map<String, Integer> bindings = nativeKeys(p) ? p.platformTouchMappings : p.touchGamepadMappings;
        Integer first = bindings == null ? null : bindings.get(slot);
        return first == null || first == keys[0];
    }

    boolean compatible(ProfileModel target) { return source.platformControls == target.platformControls; }
    static boolean keypad(ProfileModel p) { return p.platformControls == null || p.platformControls.phoneKeypad(); }

    boolean supports(ProfileModel target) {
        if (compatible(target) || source.touchLayout==GAMEPAD) return true;
        if (nativeKeys(source)) return keypad(source)==keypad(target);
        return keypad(target);
    }

    /** Automatic inheritance must leave working actions without a manual mapping step. */
    JsonObject defaultsFor(ProfileModel target) {
        return defaultsFor(target, null);
    }

    JsonObject defaultsFor(ProfileModel target, Set<String> automaticUnbound) {
        if (compatible(target)) {
            if (automaticUnbound != null && source.touchInheritedUnbound != null)
                automaticUnbound.addAll(source.touchInheritedUnbound);
            return values(draft(target));
        }
        PlatformControls controls = target.platformControls;
        // Only the native Playdate layout has the rotary control.
        if (!supports(target) || source.touchLayout == GAMEPAD && !keypad(target)
                && (controls == PlatformControls.forEngine("playdate")
                || !controls.hasKey(-5) || !controls.hasKey(-1) || !controls.hasKey(-3))) {
            JsonObject style = values(source);
            style.keySet().retainAll(Arrays.asList("touchSize","touchTheme","touchOpacity",
                    "minimalTouchStyle","touchPortraitReach","touchLandscapeReach"));
            return style;
        }
        ProfileModel result = draft(target, true);
        if (source.touchLayout == GAMEPAD) {
            result.touchGamepadMappings.clear();
            // A second stick has no digital defaults once the source bindings are removed.
            result.touchRightStick = false;
            if (!keypad(target)) {
                SparseIntArray map = PlatformControls.resolveMappings(controls,null);
                bind(result,map,"action_bottom",KEYCODE_BUTTON_A);
                bind(result,map,"action_right",KEYCODE_BUTTON_B);
                // Two-button handhelds often have shoulders instead of X and Y.
                bind(result,map,"action_left",KEYCODE_BUTTON_X,KEYCODE_BUTTON_L1);
                bind(result,map,"action_top",KEYCODE_BUTTON_Y,KEYCODE_BUTTON_R1);
                bind(result,map,"fire",KEYCODE_BUTTON_A);
                bindSystem(result,map,"soft_left",KEYCODE_BUTTON_SELECT,'7');
                bindSystem(result,map,"soft_right",KEYCODE_BUTTON_START,'9');
                for (char digit : "0123456789*#".toCharArray())
                    result.touchGamepadMappings.put("literal:" + (int)digit, ControllerInput.UNBOUND);
                // A deliberately unbound source slot is still a user choice on the target.
                if (automaticUnbound != null) result.touchGamepadMappings.forEach((slot, code) -> {
                    if (code == ControllerInput.UNBOUND && (source.touchGamepadMappings == null
                            || !code.equals(source.touchGamepadMappings.get(slot))
                            || source.isAutomaticallyUnbound(slot))) automaticUnbound.add(slot);
                });
            }
        }
        // Keep only extras with a verified equivalent action. Never match on guest numbers alone.
        if (result.extraTouchButtons != null) result.extraTouchButtons.removeIf(button -> {
            if (source.extraTouchButtons == null) return false;
            for (ExtraTouchButton original : source.extraTouchButtons) if (original.id.equals(button.id)) {
                if (source.touchChords != null && source.touchChords.containsKey("extra:" + button.id)) return true;
                if (keypad(source) && keypad(target) && TouchMappings.validCode(original.code))
                    button.code = original.code;
                else if (source.platformControls != null && controls != null)
                    button.code = source.platformControls.equivalentCode(original.code,controls);
                return button.code == ControllerInput.UNBOUND;
            }
            return false;
        });
        return values(result);
    }

    private static void bindSystem(ProfileModel p, SparseIntArray map, String slot, int key, int role) {
        // GP32 uses the shared Select and Start buttons. Match their identities before
        // falling back to the controller map, whose phone defaults are the soft keys.
        int code = PlatformControls.forEngine("gp32").equivalentCode(role,p.platformControls);
        if (code == ControllerInput.UNBOUND) bind(p,map,slot,key);
        else p.touchGamepadMappings.put(slot,code);
    }

    private static void bind(ProfileModel p, SparseIntArray map, String slot, int... keys) {
        for (int key : keys) {
            int code = map.get(key,ControllerInput.UNBOUND);
            if (p.platformControls.hasKey(code)) {
                p.touchGamepadMappings.put(slot,code);
                return;
            }
        }
        p.touchGamepadMappings.put(slot,ControllerInput.UNBOUND);
    }

    /** Copy only the active geometry variant. Never translate guest key numbers between engines. */
    public ProfileModel draft(ProfileModel target) {
        return draft(target, false);
    }

    private ProfileModel draft(ProfileModel target, boolean automatic) {
        ProfileModel result = ProfilesManager.copy(target);
        boolean same = compatible(target);
        if (!supports(target)) throw new IllegalArgumentException("Incompatible keypad");
        CONTROLS.applyValues(result, values(source));
        // The draft owns a new mapping table. Do not borrow suppression from its destination.
        result.setAutomaticUnbound(null);
        result.touchInheritedUnbound = automaticSlots(source);
        if (!same) {
            result.forcePhoneKeypad = automatic && !nativeKeys(source) && source.touchLayout == PHONE
                    && target.platformControls != null;
            result.touchChords = null;
            result.touchGamepadMappings = new HashMap<>();
            result.platformTouchMappings = null;
            if (result.touchLayout == GAMEPAD) {
                // Clear the old action's label and visibility before merging target-only positions.
                if (automatic && result.buttonGeometry != null) for (ButtonGeometry g : result.buttonGeometry.values()) {
                    g.caption = null;
                    g.hidden = false;
                }
                for (String slot : TouchMappings.IDS) {
                    if (slot.startsWith("action_") || slot.startsWith("soft_") || slot.equals("fire"))
                        result.touchGamepadMappings.put(slot, ControllerInput.UNBOUND);
                }
                for (char digit : "0123456789*#".toCharArray())
                    result.touchGamepadMappings.put("literal:" + (int)digit, ControllerInput.UNBOUND);
                for (int code=-1;code>=-4;code--)
                    if (result.platformControls != null && !result.platformControls.hasKey(code))
                        result.touchGamepadMappings.put(TouchMappings.IDS[-code-1], ControllerInput.UNBOUND);
            }
            if (result.extraTouchButtons != null) for (ExtraTouchButton b : result.extraTouchButtons)
                b.code = ControllerInput.UNBOUND;
            // A shared group offset is meaningful on another native set. Individual buttons
            // are portable only for common roles, never by the numeric label on a key.
            if (automatic && nativeKeys(source) && keypad(source)) {
                projectPhonePositions(result, target);
            } else if (nativeKeys(source) && nativeKeys(result)) {
                // Keep target-only keys (e.g. a crank) in their existing positions.
                result.buttonGeometry = target.buttonGeometry == null ? new HashMap<>() :
                        new HashMap<>(target.buttonGeometry);
                if (source.buttonGeometry != null) for (String id : source.buttonGeometry.keySet()) {
                    String slot = id.substring(5 + geometryPrefix(source).length());
                    String mapped = source.platformControls.equivalentSlot(slot, result.platformControls);
                    if (mapped != null) result.buttonGeometry.put(id.substring(0,5) + geometryPrefix(result) + mapped,
                            source.buttonGeometry.get(id));
                }
            }
        }
        preserveOtherVariants(result, target);
        return ProfilesManager.copy(result);
    }

    // Native phones construct separate button objects for the same standard keypad.
    // Translate these slots before merging missing orientations and overlay modes.
    private void projectPhonePositions(ProfileModel result, ProfileModel target) {
        boolean nativeTarget = nativeKeys(result);
        if (nativeTarget && target.platformTouchMappings != null)
            result.platformTouchMappings = new HashMap<>(target.platformTouchMappings);
        if (!nativeTarget && result.touchPlacements != null) {
            HashMap<String, TouchPlacement> groups = new HashMap<>();
            result.touchPlacements.forEach((id, p) -> groups.put(id.replace(":platform:", ":" + PHONE + ":"), p));
            result.touchPlacements = groups;
        }
        Map<String, ButtonGeometry> imported = result.buttonGeometry;
        if (imported == null && !nativeTarget) return;
        result.buttonGeometry = nativeTarget && target.buttonGeometry != null
                ? new HashMap<>(target.buttonGeometry) : new HashMap<>();
        if (imported == null) return;
        String prefix = source.platformControls.slotPrefix();
        for (Map.Entry<String, ButtonGeometry> item : imported.entrySet()) {
            String id = item.getKey();
            String slot = id.substring(5 + geometryPrefix(source).length());
            if (slot.startsWith(prefix)) {
                int code;
                try { code = Integer.parseInt(slot.substring(prefix.length())); }
                catch (NumberFormatException unknown) { continue; }
                if (!TouchMappings.validCode(code)) continue; // Leave Call, Clear and End to the target.
                String mapped = nativeTarget ? result.platformControls.slotPrefix() + code : "literal:" + code;
                // Keep the position without labelling or hiding a different action.
                if (customPhoneAction(source, slot, code) || nativeTarget && customPhoneAction(target, mapped, code)) {
                    item.getValue().caption = null;
                    item.getValue().hidden = false;
                }
                slot = mapped;
            } else if (!slot.matches("literal:-[12]:-[34]")) continue; // Diagonals already use literal IDs.
            result.buttonGeometry.put(id.substring(0, 5) + geometryPrefix(result) + slot, item.getValue());
        }
    }

    private static boolean customPhoneAction(ProfileModel p, String slot, int code) {
        Integer bound = p.platformTouchMappings == null ? null : p.platformTouchMappings.get(slot);
        return bound != null && bound != code || p.touchChords != null && p.touchChords.containsKey(slot);
    }

    private void preserveOtherVariants(ProfileModel draft, ProfileModel target) {
        if (!draft.usesSharedKeypad()) draft.legacyKeypad = target.legacyKeypad;
        if (draft.touchLayout != GAMEPAD) {
            if (!nativeKeys(draft) && target.extraTouchButtons != null) {
                for (ExtraTouchButton button : target.extraTouchButtons) {
                    if (button.shape != null && !draft.usesSharedKeypad()) continue;
                    if (draft.extraTouchButtons == null) draft.extraTouchButtons = new ArrayList<>();
                    if (draft.extraTouchButtons.size()<ExtraTouchButton.LIMIT &&
                            draft.extraTouchButtons.stream().noneMatch(b -> b.id.equals(button.id)))
                        draft.extraTouchButtons.add(button);
                }
            }
            if (target.touchGamepadMappings != null) {
                if (draft.touchGamepadMappings == null) draft.touchGamepadMappings = new HashMap<>();
                target.touchGamepadMappings.forEach((k,v) -> {
                    if (nativeKeys(draft) || !k.startsWith("literal:")) draft.touchGamepadMappings.put(k,v);
                });
            }
        }
        if (target.touchChords != null) {
            if (draft.touchChords == null) draft.touchChords = new HashMap<>();
            target.touchChords.forEach((key,value) -> {
                if (key.startsWith("extra:")) {
                    // Only a retained button keeps its chord. An imported button may reuse the ID.
                    if (TouchChord.active(draft,key) && !TouchChord.active(source,key))
                        draft.touchChords.put(key,value);
                } else if (!TouchChord.active(draft,key) ||
                        nativeKeys(draft) && draft.platformControls != null && key.startsWith(draft.platformControls.slotPrefix())
                                && target.platformControls != null && target.platformControls != source.platformControls)
                    draft.touchChords.put(key,value);
            });
        }
        // Split uses a different aspect threshold for groups and individual buttons.
        // A group-only template cannot identify which individual orientation to replace.
        boolean positioned = source.buttonGeometry != null && !source.buttonGeometry.isEmpty()
                || source.touchPlacements != null && !source.touchPlacements.isEmpty();
        if (target.buttonGeometry != null) {
            if (draft.buttonGeometry == null) draft.buttonGeometry = new HashMap<>();
            Set<String> present = new HashSet<>();
            for (String key : draft.buttonGeometry.keySet())
                if (activeGeometry(draft,key)) present.add(key.substring(0,5));
            target.buttonGeometry.forEach((k,v) -> {
                if (!activeGeometry(draft,k) || positioned && !present.contains(k.substring(0,5)))
                    draft.buttonGeometry.put(k,v);
            });
        }
        if (target.touchPlacements != null) {
            if (draft.touchPlacements == null) draft.touchPlacements = new HashMap<>();
            Set<String> present = new HashSet<>();
            for (String key : draft.touchPlacements.keySet())
                if (activeGroup(draft,key)) present.add(placementVariant(key));
            target.touchPlacements.forEach((k,v) -> {
                if (!activeGroup(draft,k) || positioned && !present.contains(placementVariant(k)))
                    draft.touchPlacements.put(k,v);
            });
        }
        if (target.platformTouchMappings != null) {
            if (draft.platformTouchMappings == null) draft.platformTouchMappings = new HashMap<>();
            target.platformTouchMappings.forEach((k,v) -> {
                if (!nativeKeys(draft) || !k.startsWith(draft.platformControls.slotPrefix())) draft.platformTouchMappings.put(k,v);
            });
        }
    }

    private static String placementVariant(String key) {
        return key.substring(0,key.indexOf(':')) + (key.endsWith(":overlay") ? ":overlay" : "");
    }

    public static void apply(ProfileModel draft, ProfileModel target) {
        // Pin even equal values so a later edit of the linked base cannot alter the copy.
        CONTROLS.capture(target);
        JsonObject copy = values(draft);
        CONTROLS.applyValues(target,copy);
        for (String field : FIELDS) {
            if (field.equals("legacyKeypad") && !draft.usesSharedKeypad()
                    || field.equals("platformTouchMappings") && !nativeKeys(draft)
                    || field.equals("extraTouchButtons") && draft.usesSharedKeypad()
                    || field.equals("touchGamepadMappings") && nativeKeys(draft)) continue;
            if (field.equals("touchGamepadMappings")) target.touchInheritedUnbound = automaticSlots(draft);
            target.sharedOverrides.add(field,copy.get(field).deepCopy());
        }
        CONTROLS.capture(target);
    }
}
