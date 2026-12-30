// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.config;

import android.util.JsonReader;
import android.util.JsonToken;
import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import ru.playsoftware.j2meloader.input.*;

/** Strict, bounded interchange format. No profile identity, device settings or game metadata. */
public final class TouchLayoutFile {
    private static final String FORMAT = "abyssme.touch-layout";
    private static final int LIMIT = 128 * 1024;
    private static final int MAX_AUTOMATIC = 19;
    static final class Unsupported extends IOException {}
    private static void require(boolean condition) throws IOException {
        if (!condition) throw new IOException("Invalid layout");
    }

    // A saved gap distinguishes a soft key deliberately placed between its
    // neighbours from a free overlap. Only the portrait Gamepad can record one.
    private static boolean hasGapHint(JsonObject layout) throws IOException {
        JsonElement buttons = layout.get("buttonGeometry");
        if (buttons == null || !buttons.isJsonObject()) return false;
        boolean found = false;
        for (Map.Entry<String, JsonElement> item : buttons.getAsJsonObject().entrySet()) {
            JsonElement hint = item.getValue().getAsJsonObject().get("gapAspect");
            if (hint == null) continue;
            String prefix = "tall:" + TouchDeck.GAMEPAD + ":";
            require(item.getKey().equals(prefix + "soft_left") || item.getKey().equals(prefix + "soft_right"));
            require(hint.isJsonPrimitive() && hint.getAsJsonPrimitive().isNumber());
            found = true;
        }
        return found;
    }

    public static byte[] encode(TouchTemplate template) throws IOException {
        JsonObject layout = TouchTemplate.values(template.source);
        Set<String> automatic = template.source.touchInheritedUnbound;
        boolean masked = automatic != null && !automatic.isEmpty();
        boolean v3 = hasGapHint(layout) || masked;
        JsonObject file = new JsonObject();
        file.addProperty("format", FORMAT);
        file.addProperty("version", v3 ? 3 : 2);
        file.addProperty("name", template.name);
        file.addProperty("controls", template.controlSet);
        JsonObject bindings = new JsonObject();
        for (String key : new String[]{"touchGamepadMappings","platformTouchMappings","touchChords"})
            bindings.add(key, layout.remove(key));
        exportImplicitBindings(template.source, bindings);
        JsonObject extras = new JsonObject();
        if (layout.get("extraTouchButtons").isJsonArray()) {
            for (JsonElement item : layout.getAsJsonArray("extraTouchButtons")) {
                JsonObject button = item.getAsJsonObject();
                extras.add(button.get("id").getAsString(),button.remove("code"));
            }
        }
        bindings.add("extras",extras);
        if (masked) {
            require(automatic.size() <= MAX_AUTOMATIC);
            List<String> sorted = new ArrayList<>(automatic);
            require(!sorted.contains(null));
            Collections.sort(sorted);
            JsonArray slots = new JsonArray();
            for (String slot : sorted) slots.add(slot);
            bindings.add("automaticUnbound", slots);
        }
        file.add("layout",layout);
        file.add("bindings",bindings);
        byte[] bytes = file.toString().getBytes(StandardCharsets.UTF_8);
        decode(new ByteArrayInputStream(bytes));
        return bytes;
    }

    // A game can override the mapping table but inherit a later chord. TouchDeck
    // uses the button's default action in that case. The file needs an explicit
    // first key for every chord, even when that key is the default.
    private static void exportImplicitBindings(ProfileModel p, JsonObject bindings) {
        if (p.touchChords == null || p.touchChords.isEmpty()) return;
        boolean nativeKeys = TouchTemplate.nativeKeys(p);
        String field = nativeKeys ? "platformTouchMappings" : "touchGamepadMappings";
        JsonObject mappings = bindings.get(field).isJsonNull() ? new JsonObject() : bindings.getAsJsonObject(field);
        JsonObject chords = bindings.getAsJsonObject("touchChords");
        for (Map.Entry<String, int[]> entry : p.touchChords.entrySet()) {
            String slot = entry.getKey();
            if (slot.startsWith("extra:") || mappings.has(slot)) continue;
            int first = entry.getValue()[0];
            boolean matches;
            if (nativeKeys) matches = slot.equals(p.platformControls.slotPrefix() + first);
            else if (literal(slot)) matches = slot.equals("literal:" + first) || slot.startsWith("literal:" + first + ":");
            else if (TouchMappings.index(slot) >= 0) {
                // Use the deck's resolver for diagonal axes, unbound keys and platform actions.
                int[] keys = TouchMappings.resolve(p.touchGamepadMappings, slot,
                        code -> TouchMappings.validCode(code) || p.platformControls != null && p.platformControls.hasKey(code));
                matches = keys.length != 0 && keys[0] == first;
            } else continue;
            if (matches) mappings.addProperty(slot, first);
            else chords.remove(slot);
        }
        if (mappings.size() > 0) bindings.add(field, mappings);
    }

    public static TouchTemplate decode(InputStream stream) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        for (int n; (n=stream.read(buf))!=-1;) {
            require(n>0 && out.size()+n<=LIMIT);
            out.write(buf,0,n);
        }
        String json = StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(out.toByteArray())).toString();
        try (JsonReader reader = new JsonReader(new StringReader(json))) {
            JsonObject file = parse(reader,0).getAsJsonObject();
            require(reader.peek()==JsonToken.END_DOCUMENT && FORMAT.equals(file.get("format").getAsString()));
            require(file.get("version").getAsJsonPrimitive().isNumber());
            String version = file.get("version").toString();
            boolean v1 = version.equals("1"), v3 = version.equals("3");
            if (!v1 && !v3 && !version.equals("2")) throw new Unsupported();
            require(file.size()==6 && file.get("name").getAsJsonPrimitive().isString());
            String name=file.get("name").getAsString().trim(), engine=file.get("controls").getAsString();
            require(!name.isEmpty() && name.length()<=64 && !name.matches("(?s).*\\p{Cntrl}.*"));
            PlatformControls platform=PlatformControls.forEngine(engine);
            require(TouchTemplate.engine(platform).equals(engine));
            JsonObject layout=file.getAsJsonObject("layout"), bindings=file.getAsJsonObject("bindings");
            JsonElement automatic = v3 ? bindings.remove("automaticUnbound") : null;
            require(v3 == (hasGapHint(layout) || automatic != null));
            require(bindings.size()==(v1 ? 3 : 4) && layout.size()==TouchTemplate.FIELDS.length-3);
            if (v1) {
                require(!bindings.has("touchChords"));
                bindings.add("touchChords",JsonNull.INSTANCE);
                if (layout.get("buttonGeometry").isJsonObject())
                    for (Map.Entry<String, JsonElement> item:layout.getAsJsonObject("buttonGeometry").entrySet()) {
                        JsonElement g=item.getValue();
                        require(!g.getAsJsonObject().has("caption"));
                        g.getAsJsonObject().add("caption",JsonNull.INSTANCE);
                    }
            }
            for (String key : new String[]{"touchGamepadMappings","platformTouchMappings","touchChords"}) {
                require(bindings.has(key) && !layout.has(key));
                layout.add(key,bindings.get(key));
            }
            JsonObject extras=bindings.getAsJsonObject("extras");
            if (layout.get("extraTouchButtons").isJsonArray()) {
                JsonArray list=layout.getAsJsonArray("extraTouchButtons");
                require(list.size()<=ExtraTouchButton.LIMIT);
                for (JsonElement item : list) {
                    JsonObject button=item.getAsJsonObject();
                    if (v1) {
                        require(!button.has("toggle") && !button.has("shape"));
                        button.add("shape",JsonNull.INSTANCE);
                        button.addProperty("toggle",false);
                    }
                    String id=button.get("id").getAsString();
                    require(!button.has("code") && extras.has(id));
                    button.add("code",extras.remove(id));
                }
            }
            require(extras.size()==0);
            for (String key : TouchTemplate.FIELDS) require(layout.has(key));
            ProfileModel p = new ProfileModel();
            SharedProfiles.CONTROLS.applyValues(p,layout);
            p.platformControls=platform;
            require(JsonParser.parseString(TouchTemplate.values(p).toString()).equals(layout));
            validate(p);
            // Older files own every unbound slot, even in a full gamepad table.
            if (automatic != null) p.touchInheritedUnbound = readAutomatic(p, automatic);
            TouchTemplate result = new TouchTemplate(name,p);
            require(JsonParser.parseString(TouchTemplate.values(result.source).toString()).equals(layout));
            if (automatic != null) require(p.touchInheritedUnbound.equals(result.source.touchInheritedUnbound));
            return result;
        } catch (RuntimeException e) { throw new IOException("Invalid layout",e); }
    }

    private static Set<String> readAutomatic(ProfileModel p, JsonElement value) throws IOException {
        require(p.touchLayout == TouchDeck.GAMEPAD && p.touchGamepadMappings != null);
        require(value != null && value.isJsonArray());
        JsonArray slots = value.getAsJsonArray();
        require(slots.size() > 0 && slots.size() <= MAX_AUTOMATIC);
        TreeSet<String> automatic = new TreeSet<>();
        for (JsonElement item : slots) {
            require(item.isJsonPrimitive() && item.getAsJsonPrimitive().isString());
            String slot = item.getAsString();
            require(automatic.isEmpty() || automatic.last().compareTo(slot) < 0);
            require(TouchTemplate.automaticSlot(slot));
            require(Objects.equals(p.touchGamepadMappings.get(slot), ControllerInput.UNBOUND));
            require(p.touchChords == null || !p.touchChords.containsKey(slot));
            automatic.add(slot);
        }
        return automatic;
    }

    // Reject duplicate object names before any JSON library can collapse them.
    private static JsonElement parse(JsonReader reader,int depth) throws IOException {
        require(depth<=8);
        switch (reader.peek()) {
            case BEGIN_OBJECT:
                reader.beginObject();
                JsonObject object=new JsonObject();
                while (reader.hasNext()) {
                    String key=reader.nextName();
                    require(key.length()<=160 && !object.has(key) && object.size()<512);
                    object.add(key,parse(reader,depth+1));
                }
                reader.endObject();
                return object;
            case BEGIN_ARRAY:
                reader.beginArray();
                JsonArray array=new JsonArray();
                while (reader.hasNext()) { require(array.size()<64); array.add(parse(reader,depth+1)); }
                reader.endArray();
                return array;
            case BOOLEAN: return new JsonPrimitive(reader.nextBoolean());
            case NUMBER:
                String number=reader.nextString();
                require(number.length()<=24 && Double.isFinite(Double.parseDouble(number)));
                return new JsonPrimitive(new java.math.BigDecimal(number));
            case STRING:
                String text=reader.nextString();
                require(text.length()<=128);
                return new JsonPrimitive(text);
            case NULL: reader.nextNull(); return JsonNull.INSTANCE;
            default: throw new IOException("Invalid layout");
        }
    }

    private static void placement(TouchPlacement value) throws IOException {
        require(value!=null && value.scale()==value.scale && value.x()==value.x && value.y()==value.y);
    }

    private static void code(ProfileModel p, int value) throws IOException {
        require(value==ControllerInput.UNBOUND || (p.platformControls==null ? TouchMappings.validCode(value)
                : p.platformControls.hasKey(value) || !TouchTemplate.nativeKeys(p) && TouchMappings.validCode(value)));
    }

    private static boolean literal(String key) {
        return key.matches("literal:(-1:-[34]|-2:-[34]|-[1-7]|4[89]|5[0-7]|35|42)");
    }

    private static void validate(ProfileModel p) throws IOException {
        require(p.touchLayout!=null && (p.touchLayout==0 || p.touchLayout==1 || p.touchLayout==3 || p.touchLayout==4));
        require(p.touchVisibility!=null && p.getTouchVisibility()==p.touchVisibility && p.touchTheme>=0 && p.touchTheme<=2);
        require(p.touchOpacity>=0 && p.touchOpacity<=100 && p.touchSize>=0 && p.touchSize<=2);
        require(p.touchLeftDeadZone>=10 && p.touchLeftDeadZone<=50 && p.touchRightDeadZone>=10 && p.touchRightDeadZone<=50);
        require(p.touchPortraitReach>=0 && p.touchPortraitReach<=1 && p.touchLandscapeReach>=0 && p.touchLandscapeReach<=1);
        if (p.touchLayout==TouchDeck.SHARED_LEGACY) {
            require(p.legacyKeypad!=null && p.legacyKeypad.valid());
            for (float scale:p.legacyKeypad.scales) require(scale<=64);
            for (float x:p.legacyKeypad.dx) require(Math.abs(x)<=65536);
            for (float y:p.legacyKeypad.dy) require(Math.abs(y)<=65536);
        } else require(p.legacyKeypad==null);
        if (p.extraTouchButtons!=null) for (ExtraTouchButton b:p.extraTouchButtons) {
            require(b.valid() && b.opacity>=0 && b.opacity<=100 && (b.label==null ||
                    b.label.length()<=8 && !b.label.matches("(?s).*\\p{Cntrl}.*")));
            placement(b.portrait); placement(b.landscape);
            code(p,b.code);
        }
        if (p.touchPlacements!=null) {
            require(p.touchPlacements.size()<=32);
            for (String key:p.touchPlacements.keySet()) {
                require(TouchTemplate.activeGroup(p,key));
                placement(p.touchPlacements.get(key));
            }
        }
        if (p.buttonGeometry!=null) for (String key:p.buttonGeometry.keySet()) {
            ButtonGeometry g=p.buttonGeometry.get(key);
            require(g.caption==null || g.caption.length()<=8 && !g.caption.matches("(?s).*\\p{Cntrl}.*"));
            require(g.valid() && g.opacity>=0 && g.opacity<=100 && TouchTemplate.activeGeometry(p,key));
            String slot=key.substring(5+TouchTemplate.geometryPrefix(p).length());
            if (slot.startsWith("platform:")) require(nativeSlot(p,slot));
            else require(literal(slot) || slot.equals("literal:10000") || TouchMappings.index(slot)>=0
                    || slot.matches("stick:(left|right)") || slot.equals("dial") && p.platformControls==PlatformControls.forEngine("playdate"));
        }
        if (p.touchChords!=null) for (String slot:p.touchChords.keySet()) {
            int[] keys=p.touchChords.get(slot);
            require(TouchChord.valid(keys) && TouchChord.active(p,slot));
            Integer first=null;
            if (slot.startsWith("extra:")) {
                if (p.extraTouchButtons!=null) for (ExtraTouchButton b:p.extraTouchButtons)
                    if (slot.equals("extra:"+b.id)) first=b.code;
            } else if (nativeSlot(p,slot)) {
                if (p.platformTouchMappings!=null) first=p.platformTouchMappings.get(slot);
            } else if (literal(slot) || TouchMappings.index(slot)>=0) {
                if (p.touchGamepadMappings!=null) first=p.touchGamepadMappings.get(slot);
            }
            require(first!=null && first==keys[0]);
            for (int key:keys) require(p.platformControls==null ? TouchMappings.validCode(key) : p.platformControls.hasKey(key));
        }
        if (p.platformTouchMappings!=null) for (String key:p.platformTouchMappings.keySet()) {
            require(nativeSlot(p,key));
            code(p,p.platformTouchMappings.get(key));
        }
        if (p.touchGamepadMappings!=null) for (String key:p.touchGamepadMappings.keySet()) {
            int value=p.touchGamepadMappings.get(key);
            if (key.endsWith("/analog")) {
                require(p.platformControls!=null && value==1 && p.platformControls.analogSticks()>=
                        (key.equals("stick:left/analog") ? 1 : key.equals("stick:right/analog") ? 2 : 3));
            } else {
                require(literal(key) || TouchMappings.index(key)>=0);
                code(p,value);
            }
        }
    }

    private static boolean nativeSlot(ProfileModel p,String key) {
        if (!TouchTemplate.nativeKeys(p) || !key.startsWith(p.platformControls.slotPrefix())) return false;
        int code=Integer.parseInt(key.substring(p.platformControls.slotPrefix().length()));
        return key.equals(p.platformControls.slotPrefix()+code) && p.platformControls.hasKey(code);
    }
}
