package ru.playsoftware.j2meloader.input;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.SparseIntArray;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.R;

/** Touch-only MIDP controls. Physical controller mappings remain independent. */
public final class TouchDeck {
    public interface Dial {
        float angle();
        void turn(float degrees);
    }
    private Dial dial;
    private Key dialKey;
    private final VirtualStick[] sticks = {new VirtualStick(), new VirtualStick()};
    private VirtualAxes axes;
    public void setAxes(VirtualAxes axes) { cancel(); this.axes = axes; }
    private final boolean[] analog = new boolean[2];
    private final Key[] stickKeys = new Key[2];
    private final int[][][] stickBindings = new int[2][8][];
    private int dialPointer = -1;
    private final RotaryGesture gesture = new RotaryGesture();
    public void setDial(Dial dial) { this.dial = dial; }
    private boolean hasDial() { return settings.platformControls == PlatformControls.forEngine("playdate"); }

    public interface Sink extends ControllerInput.Sink {
        void press(int key);
        void release(int key);
        void repeat(int key);
        void feedback();
        void invalidate();
    }
    public static final int PHONE = 0, GAMEPAD = 1, LEGACY = 2, SPLIT = 3, SHARED_LEGACY = 4;
    public static final int THEME_APP = 0, THEME_DARK = 1, THEME_LIGHT = 2;
    private static final Typeface KEY_FONT = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final String[] LETTERS = {"+", "", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ"};
    private static final String[] DIGITS = {"1","2","3","4","5","6","7","8","9","*","0","#"};
    private static final int NUMBERS = 10000;
    public static final class Key {
        public final RectF bounds;
        public final String label;
        public final int[] codes;
        public final String id;
        private final int[] defaults;
        private int alpha = 100;
        private float baseX, baseY;
        public boolean isExtra() { return id.startsWith("extra:"); }
        Key(RectF bounds, String label, String id, int[] defaults, int[] codes) {
            this.bounds = bounds; this.label = label; this.id = id;
            this.defaults = defaults; this.codes = codes;
        }
        public boolean isLayoutSwitch() { return defaults.length > 0 && defaults[0] == NUMBERS; }
        public boolean isMappable() { return id.startsWith("platform:") || TouchMappings.index(id) >= 0; }
        private String mappedFace, shape;
        private boolean toggle;
        public String displayLabel() {
            if (mappedFace != null) return mappedFace;
            if (id.startsWith("platform:") || java.util.Arrays.equals(defaults, codes)) return label;
            if (codes.length == 0) return "–";
            return codes.length == 1 ? TouchMappings.glyph(codes[0])
                    : TouchMappings.glyph(codes[0]) + "+" + TouchMappings.glyph(codes[1]);
        }
    }
    private final java.util.Set<Key> latched = new java.util.HashSet<>();
    private final ProfileModel settings;
    private final boolean editing;
    private final float density;
    private final Sink sink;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ArrayList<Key> keys = new ArrayList<>();
    private final Map<Integer, Key> pointers = new HashMap<>();
    private final SparseIntArray held = new SparseIntArray();
    private final RectF viewport = new RectF();
    private final RectF[] groups = {new RectF(), new RectF()};
    private final RectF[] lanes = {new RectF(), new RectF()};
    private final RectF[] originalGroups = {new RectF(), new RectF()};
    private float width, height;
    private boolean numbers;
    private boolean compactSupported, compactNumbers;

    void attachCompactBar() { compactSupported = true; }
    public boolean compactMode() { return compactSupported && settings.compactGameBar; }
    public boolean compactKeypadOpen() { return !settings.usesSharedKeypad() && compactMode() && compactNumbers; }
    void setCompactKeypad(boolean open) {
        compactNumbers = open;
        layout(width, height);
    }
    void previewLayer(boolean numeric) {
        if (compactMode()) compactNumbers = numeric;
        else numbers = numeric;
    }
    boolean digitsOpen() { return compactMode() ? compactNumbers : numbers; }
    private boolean enabled = true;

    public synchronized void setEnabled(boolean enabled) {
        enabled |= compactKeypadOpen() && settings.getTouchVisibility() != DeviceControls.OFF;
        if (this.enabled == enabled) return;
        cancel(); this.enabled = enabled;
        layout(width, height);
    }
    public synchronized boolean isEnabled() { return enabled; }
    private android.content.Context themeContext;
    private int themeMode = -1;
    private String paletteStyle;
    private int surface = 0xff10181c, button = 0xff29363e, accent = 0xffffc15a,
            secondaryAccent = 0xff71d3d5, line = 0xff6c818c, text = 0xffedf1ee,
            muted = 0xffb0c0c5, onAccent = 0xff151b1e;
    private int keyHighlight = 0xff50606a, keyShadow = 0xff080c0f;

    public synchronized void setTheme(android.content.Context context) {
        themeContext = context;
        themeMode = -1;
        updateTheme();
    }

    private void updateTheme() {
        if (themeContext == null) return;
        int mode = TouchAppearance.mode(themeContext, settings);
        String style = ru.playsoftware.j2meloader.ui.AppPalette.selected(themeContext);
        if (mode == themeMode && java.util.Objects.equals(style, paletteStyle)) return;
        themeMode = mode;
        paletteStyle = style;
        android.content.Context palette = TouchAppearance.palette(themeContext, settings);
        surface = ru.playsoftware.j2meloader.ui.AppPalette.color(palette, R.color.touch_surface);
        button = ru.playsoftware.j2meloader.ui.AppPalette.color(palette, R.color.touch_button);
        accent = ru.playsoftware.j2meloader.ui.AppPalette.color(palette, R.color.accent);
        secondaryAccent = ru.playsoftware.j2meloader.ui.AppPalette.color(palette, R.color.phone_cyan);
        line = ru.playsoftware.j2meloader.ui.AppPalette.color(palette, R.color.touch_line);
        text = ru.playsoftware.j2meloader.ui.AppPalette.color(palette, R.color.text_primary);
        muted = ru.playsoftware.j2meloader.ui.AppPalette.color(palette, R.color.text_secondary);
        onAccent = ru.playsoftware.j2meloader.ui.AppPalette.color(palette, R.color.on_accent);
        keyHighlight = ru.playsoftware.j2meloader.ui.AppPalette.color(palette, R.color.touch_key_highlight);
        keyShadow = ru.playsoftware.j2meloader.ui.AppPalette.color(palette, R.color.touch_key_shadow);
    }
    private final Runnable repeat = new Runnable() {
        @Override public void run() {
            synchronized (TouchDeck.this) {
                for (int i = 0; i < held.size(); i++) sink.repeat(held.keyAt(i));
                if (held.size() > 0) handler.postDelayed(this, 90);
            }
        }
    };

    public TouchDeck(ProfileModel settings, float density, Sink sink) {
        this(settings, density, sink, false);
    }

    public static TouchDeck forEditor(ProfileModel settings, float density, Sink sink) {
        return new TouchDeck(settings, density, sink, true);
    }

    private TouchDeck(ProfileModel settings, float density, Sink sink, boolean editing) {
        this.settings = settings; this.density = density; this.sink = sink;
        this.editing = editing;
    }
    private android.view.View legacyView;
    private Runnable legacyMenu;
    private javax.microedition.lcdui.keyboard.VirtualKeyboard legacy;
    private javax.microedition.lcdui.graphics.CanvasWrapper legacyCanvas;

    public void attachKeypadHost(android.view.View view, Runnable menu) {
        legacyView = view;
        legacyMenu = menu;
    }

    private void updateLegacy(float w, float h) {
        boolean use = enabled && legacyView != null && settings.usesSharedKeypad()
                && (settings.platformControls == null || settings.platformControls.phoneKeypad());
        if (!use) {
            if (legacy != null) legacy.detach();
            legacy = null;
        } else if (w > 0 && h > 0) {
            if (legacy == null) {
                legacy = new javax.microedition.lcdui.keyboard.VirtualKeyboard(settings, true, sink, legacyMenu);
                legacy.setView(legacyView);
                legacyCanvas = new javax.microedition.lcdui.graphics.CanvasWrapper(false);
            }
            RectF area = gameArea(w, h);
            legacy.resize(new RectF(0, 0, w, h), area.left, area.top, area.right, area.bottom);
        }
    }

    public synchronized ArrayList<Key> getKeys() { return new ArrayList<>(keys); }
    public RectF gameArea(float w, float h) {
        if (legacy != null && enabled) return new RectF(0, 0, w, legacy.isPhone() ? Math.max(1, h - legacy.getPhoneKeyboardHeight(w, h) - 1) : h);
        if (overlay()) return new RectF(0, 0, w, h);
        return separateGameArea(w, h);
    }
    boolean platformLayout() {
        return settings.platformControls != null && style() == PHONE && !settings.forcePhoneKeypad;
    }
    private boolean platformPhone() { return platformLayout() && settings.platformControls.phoneKeypad(); }
    private int platformRows(boolean landscape) {
        if (hasDial()) return 4;
        if (platformPhone()) return landscape ? 5 : 7;
        return Math.max(3, settings.platformControls.rows.length);
    }
    private boolean overlay() {
        if (style() == GAMEPAD && settings.touchGamepadOverlay) return true;
        return (style() == PHONE || style() == SPLIT || compactMode()) && settings.touchKeypadOverlay; }
    private int opacity() { return TouchAppearance.opacity(themeContext, settings.touchOpacity); }
    private RectF separateGameArea(float w, float h) {
        if (!enabled) return new RectF(0, 0, w, h);
        float unit = unit(w, h);
        if (style() == SPLIT && !sideBlocks(w, h)) {
            float reach = Math.max(0, Math.min(1, settings.touchPortraitReach));
            return new RectF(0, 0, w, Math.max(0, h - 4 * unit - dp(32) * reach));
        }
        if (w > h) return new RectF(3 * unit + dp(12), dp(8), w - 3 * unit - dp(12), h - dp(8));
        float rows = platformLayout() ? platformRows(w > h) : style() == PHONE ? 6 : compactMode() && !compactNumbers ? 4 : 5;
        return new RectF(dp(8), dp(8), w - dp(8), Math.max(dp(96),
                h - rows * unit - dp(12) - dp(32) * Math.max(0,Math.min(1,settings.touchPortraitReach))));
    }
    private int style() {
        int selected = settings.touchLayout == null ? PHONE : settings.touchLayout;
        if (selected == SHARED_LEGACY) return PHONE;
        if (compactMode() && !(selected == SPLIT && compactNumbers)) return GAMEPAD;
        return selected;
    }
    private boolean sideBlocks(float w, float h) {
        return style() == SPLIT ? w > h * 1.4f : w > h;
    }
    private float unit(float w, float h) {
        float requested = dp(48 + Math.max(0, Math.min(2, settings.touchSize)) * 6);
        if (style() == SPLIT) {
            if (sideBlocks(w, h)) return Math.max(1, Math.min(requested, Math.min((h - dp(52)) / 4, (w - dp(24)) / 10)));
            float cellHeight = w / 6 * (1 + .12f * Math.max(0, Math.min(2, settings.touchSize)));
            return Math.max(1, Math.min(cellHeight, h * .107f));
        }
        return Math.min(requested, Math.min((w - dp(24)) / (w > h ? 7 : 6),
                (h - dp(56)) / (platformLayout() ? platformRows(w > h) + (w > h ? 0 : 2) : w > h ? 5 : 8)));
    }
    private float dp(float value) { return value * density; }
    public void layout(float w, float h) { layout(w, h, null); }
    private synchronized void layout(float w, float h, ButtonGeometry moved) {
        cancel();
        if (!compactMode()) compactNumbers = false;
        boolean filter = !editing && style() == GAMEPAD;
        boolean hideNumbers = filter && allDigitsAutomaticallyUnbound();
        if (hideNumbers) numbers = compactNumbers = false;
        width = w; height = h; keys.clear(); dialKey = null; viewport.set(separateGameArea(w, h));
        java.util.Arrays.fill(stickKeys, null);
        updateLegacy(w, h);
        if (legacy != null || !enabled) { sink.invalidate(); return; }
        float u = unit(w, h);
        boolean landscape = w > h;
        if (style() == SPLIT) {
            boolean sides = sideBlocks(w, h);
            float col = sides ? u : w / 6;
            float left = sides ? dp(4) : 0;
            float right = sides ? w - 3 * col - dp(4) : 3 * col;
            float reach = Math.max(0, Math.min(1, settings.touchLandscapeReach));
            float y = sides ? dp(48) + Math.max(0, h - dp(52) - 4 * u) * (1 - reach) : viewport.bottom;
            float pad = settings.splitDpadLeft ? left : right;
            digits(settings.splitDpadLeft ? right : left, y, col, u);
            key(pad, y, col, u, "L", -6);
            key(pad + 2 * col, y, col, u, "R", -7);
            dpad(pad, y + u, col, u);
        } else if (platformLayout() && !platformPhone()) {
            layoutPlatform(w, h, u, landscape);
        } else if (!landscape && style() == PHONE) {
            float x = dp(8), y = viewport.bottom + dp(8), col = (w - dp(16)) / 3;
            float fourth = (w - dp(16)) / 4;
            key(x, y, fourth, u, "L", -6);
            key(x + fourth, y, fourth, u, "\u2191", -1);
            key(x + fourth * 2, y, fourth, u, "\u2193", -2);
            key(x + fourth * 3, y, fourth, u, "R", -7);
            key(x, y + u, col, u, "\u2190", -3);
            key(x + col, y + u, col, u, "OK", -5);
            key(x + col * 2, y + u, col, u, "\u2192", -4);
            digits(x, y + 2 * u, col, u);
            if (platformPhone()) phoneSpecials(x, y + 6 * u, w - dp(16), u);
        } else {
            float reach = landscape ? settings.touchLandscapeReach : settings.touchPortraitReach;
            float y = viewport.bottom + dp(8);
            if (landscape) y = dp(48) + Math.max(0, h - dp(52) - 5 * u) * (1 - Math.max(0, Math.min(1, reach)));
            float left = dp(4), right = w - 3 * u - dp(4);
            boolean gamepad = style() == GAMEPAD;
            if (gamepad && settings.touchLeftStick) {
                key(left, y, u, u, "L", -6);
                key(left + u, y, u, u, "OK", -5);
                key(left + 2 * u, y, u, u, "R", -7);
                addStick(0, left, y + u, 3 * u);
            } else {
                key(left, y, 1.5f * u, u, "L", -6);
                key(left + 1.5f * u, y, 1.5f * u, u, "R", -7);
                dpad(left, y + u, u);
            }
            if (platformPhone()) phoneSpecials(left, y + 4 * u, 3 * u, u);
            float row = u;
            if (gamepad && settings.touchRightStick) {
                float rows = compactMode() && !digitsOpen() ? 4 : 5;
                addStick(1, right + .6f * u, y, 1.8f * u);
                y += 1.8f * u;
                row = (rows - 1.8f) * u / rows;
            }
            if (style() == PHONE || digitsOpen()) {
                digits(right, y + row, u, row);
            } else {
                key(right + u, y + row, u, row, "1", 49);
                key(right, y + 2 * row, u, row, "*", 42);
                key(right + 2 * u, y + 2 * row, u, row, "5", 53);
                key(right + u, y + 3 * row, u, row, "0", 48);
            }
            if (gamepad && !compactMode()) key(right, y, 3 * u, row, numbers ? "Actions" : "123", NUMBERS);
        }
        applyPlacements();
        applyButtonGeometry();
        addExtraButtons();
        fitSoftKey(moved);
        // Keep placement, gap fitting and editable bounds identical to the full deck.
        if (filter) keys.removeIf(key -> key.isLayoutSwitch() ? hideNumbers
                : key.codes.length == 0 && settings.isAutomaticallyUnbound(key.id));
        sink.invalidate();
    }

    private final ArrayList<Key> editableKeys = new ArrayList<>();
    private boolean adjustedDirections;

    public ArrayList<Key> editableKeys() { return new ArrayList<>(editableKeys); }
    private String geometryId(String key) {
        return (width > height ? "wide:" : "tall:") + style() + ":"
                + (platformLayout() ? settings.platformControls.prefix : "") + key;
    }
    ButtonGeometry readGeometry(String key) {
        ButtonGeometry g = settings.buttonGeometry == null ? null : settings.buttonGeometry.get(geometryId(key));
        return g == null ? new ButtonGeometry() : g;
    }
    public ButtonGeometry geometry(String key) {
        if (settings.buttonGeometry == null) settings.buttonGeometry = new HashMap<>();
        return settings.buttonGeometry.computeIfAbsent(geometryId(key), unused -> new ButtonGeometry());
    }
    public void resetGeometry(String key) {
        if (settings.buttonGeometry != null) settings.buttonGeometry.remove(geometryId(key));
        layout(width, height);
    }
    public void moveButton(String id, float dx, float dy) {
        if (width <= 0 || height <= 0 || dx == 0 && dy == 0) return;
        ButtonGeometry g = geometry(id);
        g.gapAspect = null;
        // Start from the visible center even when an earlier move hit a screen edge.
        if (g.hidden) {
            g.x = TouchPlacement.bounded(g.x + dx / width, -1, 1, 0);
            g.y = TouchPlacement.bounded(g.y + dy / height, -1, 1, 0);
            return;
        }
        for (Key key : keys) if (key.id.equals(id)) {
            RectF b = key.bounds;
            float x = TouchPlacement.bounded(b.centerX() + dx, b.width()/2, width - b.width()/2, b.centerX());
            float y = TouchPlacement.bounded(b.centerY() + dy, b.height()/2, height - b.height()/2, b.centerY());
            g.x = (x - key.baseX) / width;
            g.y = (y - key.baseY) / height;
            break;
        }
        layout(width, height, g);
    }

    // On a narrower portrait deck the key widths can grow relative to the saved
    // offsets. Only the gap between the other soft key and 123 is unambiguous.
    private void fitSoftKey(ButtonGeometry moved) {
        if (settings.buttonGeometry == null || style() != GAMEPAD || width > height || height <= 0
                || compactMode() || settings.touchLeftStick || settings.touchRightStick) return;
        if (settings.touchPlacements != null && (settings.touchPlacements.containsKey(placementId(0))
                || settings.touchPlacements.containsKey(placementId(1)))) return;

        RectF button = null, other = null, digits = null;
        ButtonGeometry position = null;
        for (Key key : keys) {
            if (!key.isLayoutSwitch() && !key.id.equals("soft_left") && !key.id.equals("soft_right")) continue;
            ButtonGeometry g = settings.buttonGeometry.get(geometryId(key.id));
            if (g != null && (!g.valid() || g.width != 1 || g.height != 1)) return;
            if (g != null && (g.x != 0 || g.y != 0)) {
                if (button != null || key.isLayoutSwitch()) return;
                button = key.bounds;
                position = g;
            } else if (key.isLayoutSwitch()) digits = key.bounds;
            else other = key.bounds;
        }
        if (button == null || other == null || digits == null
                || Math.abs(button.centerY() - other.centerY()) > other.height() / 4) return;
        float left = other.right, right = digits.left;
        if (button.centerX() <= left || button.centerX() >= right) return;
        for (Key key : keys) {
            RectF b = key.bounds;
            if (b != button && b.left < right && b.right > left
                    && b.top < button.bottom && b.bottom > button.top) return;
        }
        boolean clear = button.left >= left && button.right <= right;
        if (position == moved) {
            // Record the user's placement after each drag step. Never snap the drag itself.
            if (clear) position.gapAspect = width / height;
            return;
        }
        if (clear || position.gapAspect == null || width / height >= position.gapAspect) return;
        // Keep the original hit width when possible. Allow at most an eighth off
        // a default key and keep the hit box at least 48 dp wide when shrinking.
        float span = Math.min(button.width(), right - left);
        if (span < button.width() && (span < button.width() * .875f || span < dp(48))) return;
        float x = Math.max(left, Math.min(button.left, right - span));
        button.set(x, button.top, x + span, button.bottom);
    }
    private void applyButtonGeometry() {
        editableKeys.clear();
        editableKeys.addAll(keys);
        adjustedDirections = false;
        for (Key key : editableKeys) {
            key.baseX = key.bounds.centerX();
            key.baseY = key.bounds.centerY();
            if (settings.buttonGeometry == null) continue;
            ButtonGeometry g = settings.buttonGeometry.get(geometryId(key.id));
            if (g == null || !g.valid()) continue;
            if (g.caption != null && !g.caption.trim().isEmpty()) key.mappedFace = g.caption;
            key.alpha = TouchAppearance.opacity(themeContext, g.opacity > 0 ? g.opacity : 100);
            if (key.defaults.length > 0 && isDpad(key)
                    && (g.hidden || key.alpha != 100 || g.x != 0 || g.y != 0 || g.width != 1 || g.height != 1)) adjustedDirections = true;
            if (g.hidden) { keys.remove(key); continue; }
            RectF b = key.bounds;
            float w = Math.min(width, b.width() * g.width), h = Math.min(height, b.height() * g.height);
            float x = Math.max(0, Math.min(width - w, b.centerX() + width * g.x - w / 2));
            float y = Math.max(0, Math.min(height - h, b.centerY() + height * g.y - h / 2));
            b.set(x, y, x + w, y + h);
        }
    }

    private void phoneSpecials(float x, float y, float w, float h) {
        PlatformControls.Button[][] rows = settings.platformControls.rows;
        PlatformControls.Button[] special = rows[rows.length - 1];
        float col = w / special.length;
        for (int i = 0; i < special.length; i++)
            key(x + i * col, y, col, h, special[i].face, special[i].code);
    }

    private void layoutPlatform(float w, float h, float u, boolean landscape) {
        PlatformControls controls = settings.platformControls;
        float reach = Math.max(0, Math.min(1, landscape ? settings.touchLandscapeReach : settings.touchPortraitReach));
        float y = landscape ? dp(48) + Math.max(0, h - dp(52) - platformRows(landscape) * u) * (1 - reach)
                : viewport.bottom + dp(8);
        float padY = y + (platformRows(landscape) - 3) * u / 2;
        if (!controls.supportsDirection(-1) && controls.supportsDirection(-3)) {
            key(dp(4), padY + u, 1.5f * u, u, "←", -3);
            key(dp(4) + 1.5f * u, padY + u, 1.5f * u, u, "→", -4);
        } else if (controls.supportsDirection(-3)) dpad(dp(4), padY, u);
        else if (controls.supportsDirection(-1)) {
            key(dp(4) + u, padY, u, u, "↑", -1);
            key(dp(4) + u, padY + u, u, u, "↓", -2);
        }
        float right = !controls.supportsDirection(-1) && !controls.supportsDirection(-3)
                ? (w - 3 * u) / 2 : w - 3 * u - dp(4);
        float actionY = hasDial() ? y : y + (platformRows(landscape) - controls.rows.length) * u / 2;
        for (PlatformControls.Button[] row : controls.rows) {
            if (hasDial() && row[0].code == '*') {
                float x = right + u / 2;
                dialKey = new Key(new RectF(x, actionY, x+2*u, actionY+2*u), "Crank", "dial", new int[0], new int[0]);
                keys.add(dialKey);
                actionY += 2*u;
                continue;
            }
            float col = 3 * u / row.length;
            for (int i = 0; i < row.length; i++) {
                PlatformControls.Button button = row[i];
                if (button != null) key(right + col * i, actionY, col, u, button.face, button.code);
            }
            actionY += u;
        }
    }

    public ExtraTouchButton extra(String id) {
        if (settings.extraTouchButtons != null) for (ExtraTouchButton b : settings.extraTouchButtons)
            if (b != null && ("extra:" + b.id).equals(id)) return b;
        return null;
    }
    private RectF extraLane() { return new RectF(dp(4), dp(56), width-dp(4), height-dp(4)); }
    private void addExtraButtons() {
        if (settings.extraTouchButtons == null) return;
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        int count = 0;
        for (ExtraTouchButton b : settings.extraTouchButtons) {
            if (b == null || !b.valid() || !seen.add(b.id)) continue;
            if (b.shape == null && !platformLayout() && style() != GAMEPAD) continue;
            if (++count > ExtraTouchButton.LIMIT) break;
            TouchPlacement p = b.position(width > height);
            RectF lane = extraLane();
            float size = Math.max(1, Math.min(dp(48)*p.scale(), Math.min(lane.width(), lane.height())));
            float span = b.wide() ? Math.min(lane.width(), size * 1.8f) : size;
            float x = lane.left + Math.max(0,lane.width()-span)*p.x();
            float y = lane.top + Math.max(0,lane.height()-size)*p.y();
            PlatformControls.Button target = platformLayout() ? settings.platformControls.binding(b.code) : null;
            String label = target != null && (b.label == null || b.label.trim().isEmpty()) ? target.face : b.title();
            String slot = "extra:" + b.id;
            int[] outputs = TouchChord.resolve(settings,slot,b.code == ControllerInput.UNBOUND ? new int[0] : new int[]{b.code});
            if (b.label == null || b.label.trim().isEmpty()) {
                if (outputs.length > 1 || b.shape != null && outputs.length > 0)
                    label = TouchChord.label(settings.platformControls,outputs);
            }
            Key k = new Key(new RectF(x,y,x+span,y+size),label,slot,new int[]{b.code},outputs);
            k.shape = b.shape;
            k.toggle = b.toggle;
            k.alpha = TouchAppearance.opacity(themeContext,b.opacity);
            keys.add(k);
        }
    }
    public void moveExtra(String id, float dx, float dy) {
        ExtraTouchButton b = extra(id); if (b == null) return;
        TouchPlacement p = b.position(width > height); RectF lane = extraLane();
        float size = dp(48)*p.scale();
        p.x = TouchPlacement.bounded(p.x()+dx/Math.max(1,lane.width()-size*(b.wide()?1.8f:1)),0,1,.5f);
        p.y = TouchPlacement.bounded(p.y()+dy/Math.max(1,lane.height()-size),0,1,.5f);
        layout(width,height);
    }

    public int groupCount() {
        if (style() == SPLIT) return sideBlocks(width, height) ? 2 : 1;
        return width <= height && style() == PHONE && (!platformLayout() || platformPhone()) ? 1 : 2;
    }
    public RectF groupBounds(int group) { return new RectF(groups[group]); }
    public String placementId(int group) { return (sideBlocks(width, height) ? "landscape" : "portrait") + ":" + (platformLayout() ? "platform" : style()) + ":" + group
            + (overlay() ? ":overlay" : ""); }
    public TouchPlacement placement(int group) {
        if (settings.touchPlacements == null) settings.touchPlacements = new HashMap<>();
        String id = placementId(group);
        TouchPlacement value = settings.touchPlacements.get(id);
        if (value == null) {
            value = new TouchPlacement();
            RectF lane = lanes[group], bounds = originalGroups[group];
            value.x = lane.width() > bounds.width() ? (bounds.left - lane.left) / (lane.width() - bounds.width()) : .5f;
            value.y = lane.height() > bounds.height() ? (bounds.top - lane.top) / (lane.height() - bounds.height()) : .5f;
            settings.touchPlacements.put(id, value);
        }
        return value;
    }
    public void moveGroup(int group, float dx, float dy) {
        TouchPlacement placement = placement(group);
        RectF lane = lanes[group], bounds = groups[group];
        if (lane.width() - bounds.width() > 1) placement.x = TouchPlacement.bounded(
                placement.x() + dx / (lane.width() - bounds.width()), 0, 1, .5f);
        if (lane.height() - bounds.height() > 1) placement.y = TouchPlacement.bounded(
                placement.y() + dy / (lane.height() - bounds.height()), 0, 1, .5f);
        layout(width, height);
    }
    private int group(Key key) { return groupCount() == 1 || key.bounds.centerX() < width / 2 ? 0 : 1; }
    private void applyPlacements() {
        Map<Key, Integer> membership = new HashMap<>();
        for (Key key : keys) membership.put(key, group(key));
        for (int i = 0; i < 2; i++) { groups[i].setEmpty(); originalGroups[i].setEmpty(); }
        for (Key key : keys) originalGroups[group(key)].union(key.bounds);
        for (int i = 0; i < groupCount(); i++) {
            RectF base = originalGroups[i], lane = lanes[i];
            if (sideBlocks(width, height)) lane.set(i == 0 ? dp(4) : viewport.right + dp(4), dp(48),
                    i == 0 ? viewport.left - dp(4) : width - dp(4), height - dp(4));
            else lane.set(i == 0 ? dp(4) : width / 2 + dp(4), viewport.bottom + dp(8),
                    groupCount() == 1 || i == 1 ? width - dp(4) : width / 2 - dp(4), height - dp(4));
            if (style() == SPLIT && !sideBlocks(width, height))
                lane.set(0, viewport.bottom, width, height);
            if (overlay()) lane.set(i == 0 ? dp(4) : width / 2 + dp(4), dp(48),
                    groupCount() == 1 || i == 1 ? width - dp(4) : width / 2 - dp(4), height - dp(4));
            TouchPlacement placement = settings.touchPlacements == null ? null : settings.touchPlacements.get(placementId(i));
            if (placement == null || base.isEmpty()) { groups[i].set(base); continue; }
            float scale = Math.min(placement.scale(), Math.min(lane.width() / base.width(), lane.height() / base.height()));
            scale = Math.max(.1f, scale);
            float left = lane.left + Math.max(0, lane.width() - base.width() * scale) * placement.x();
            float top = lane.top + Math.max(0, lane.height() - base.height() * scale) * placement.y();
            // Group membership must be determined from the original coordinates.
            for (Key key : keys) if (membership.get(key) == i) {
                RectF b = key.bounds;
                b.set(left + (b.left - base.left) * scale, top + (b.top - base.top) * scale,
                        left + (b.right - base.left) * scale, top + (b.bottom - base.top) * scale);
            }
            groups[i].set(left, top, left + base.width() * scale, top + base.height() * scale);
        }
    }
    private void addStick(int side, float x, float y, float size) {
        Key key = new Key(new RectF(x, y, x + size, y + size), side == 0 ? "Left stick" : "Right stick",
                side == 0 ? "stick:left" : "stick:right", new int[0], new int[0]);
        keys.add(key);
        stickKeys[side] = key;
        analog[side] = axes != null && settings.platformControls != null && side < settings.platformControls.analogSticks()
                && settings.touchGamepadMappings != null && Integer.valueOf(1).equals(settings.touchGamepadMappings.get(key.id + "/analog"));
        for (int i = 0; i < VirtualStick.DIRECTIONS.length; i++) {
            String id = (side == 0 ? "" : "stick2/") + VirtualStick.DIRECTIONS[i];
            stickBindings[side][i] = binding(id);
        }
    }

    private int[] binding(String id) {
        return TouchChord.resolve(settings,id,TouchMappings.resolve(settings.touchGamepadMappings, id,
                code -> TouchMappings.validCode(code) || settings.platformControls != null && settings.platformControls.hasKey(code)));
    }
    private int stickSide(Key key) {
        if (key == null) return -1;
        return key == stickKeys[0] ? 0 : key == stickKeys[1] ? 1 : -1;
    }
    private void sampleStick(int side, float x, float y) {
        RectF b = stickKeys[side].bounds;
        float radius = Math.max(1, Math.min(b.width(), b.height()) / 2);
        int dead = side == 0 ? settings.touchLeftDeadZone : settings.touchRightDeadZone;
        VirtualStick stick = sticks[side];
        if (stick.sample((x - b.centerX()) / radius, (y - b.centerY()) / radius,
                Math.max(10, Math.min(50, dead)) / 100f)) {
            syncHeld();
            if (stick.sector >= 0 && settings.vkFeedback) sink.feedback();
        }
        if (analog[side]) axes.touch(side, true, stick.sector < 0 ? 0 : stick.x, stick.sector < 0 ? 0 : stick.y);
        sink.invalidate();
    }

    private void releaseStick(int side) {
        if (sticks[side].pointer >= 0 && analog[side]) axes.touch(side, false, 0, 0);
        sticks[side].reset();
    }

    private void drawStick(Canvas canvas, int side) {
        RectF b = stickKeys[side].bounds;
        float r = Math.max(1, Math.min(b.width(), b.height()) / 2 - dp(2));
        float cx = b.centerX(), cy = b.centerY();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(line); canvas.drawCircle(cx, cy, r, paint);
        paint.setColor(button); canvas.drawCircle(cx, cy, r * .96f, paint);
        VirtualStick s = sticks[side];
        paint.setColor(s.sector >= 0 ? accent : muted);
        canvas.drawCircle(cx + s.x * r * .6f, cy + s.y * r * .6f, r * .33f, paint);
    }
    private void dpad(float x, float y, float u) {
        dpad(x, y, u, u);
    }
    private void dpad(float x, float y, float col, float row) {
        String[] labels = {"\u2196", "\u2191", "\u2197", "\u2190", "OK", "\u2192", "\u2199", "\u2193", "\u2198"};
        int[][] codes = {{-1,-3},{-1},{-1,-4},{-3},{-5},{-4},{-2,-3},{-2},{-2,-4}};
        for (int i = 0; i < 9; i++) if (!platformLayout() || platformPhone() || i != 4) key(x + i % 3 * col, y + i / 3 * row, col, row, i == 4 && style() == SPLIT ? "F" : labels[i], codes[i]);
    }
    private boolean allDigitsAutomaticallyUnbound() {
        for (String label : DIGITS)
            if (!settings.isAutomaticallyUnbound("literal:" + (int)label.charAt(0))) return false;
        return true;
    }

    private void digits(float x, float y, float w, float h) {
        for (int i = 0; i < DIGITS.length; i++)
            key(x + i % 3 * w, y + i / 3 * h, w, h, DIGITS[i], DIGITS[i].charAt(0));
    }
    private void key(float x, float y, float w, float h, String label, int... codes) {
        String id = "literal:" + codes[0] + (codes.length == 2 ? ":" + codes[1] : "");
        if (style() == GAMEPAD) {
            if (codes.length == 2) id = (codes[0] == -1 ? "up" : "down") + (codes[1] == -3 ? "_left" : "_right");
            else if (codes[0] < 0) {
                String[] names = {"up", "down", "left", "right", "fire", "soft_left", "soft_right"};
                id = names[-codes[0] - 1];
            } else if (!digitsOpen() && codes[0] != NUMBERS) {
                id = codes[0] == 49 ? "action_top" : codes[0] == 42 ? "action_left"
                        : codes[0] == 53 ? "action_right" : "action_bottom";
            }
        }
        int[] resolved = TouchMappings.index(id) < 0 ? codes.clone() : binding(id);
        if (platformLayout()) {
            PlatformControls platform = settings.platformControls;
            int count = 0;
            for (int code : codes) {
                if (settings.platformTouchMappings != null && Integer.valueOf(ControllerInput.UNBOUND)
                        .equals(settings.platformTouchMappings.get(platform.prefix + code))) continue;
                resolved[count++] = platform.touchTarget(settings, code);
            }
            if (count != codes.length) resolved = java.util.Arrays.copyOf(resolved, count);
            if (codes.length == 1) {
                id = platform.prefix + codes[0];
                label = count == 0 ? "–" : platform.find(resolved[0]).face;
            }
        }
        // Literal keys have no gamepad fallback. A template can give them an explicit
        // action without changing the physical keypad or the 123 switch.
        if (!platformLayout() && id.startsWith("literal:") && codes[0] != NUMBERS && settings.touchGamepadMappings != null) {
            Integer mapped = settings.touchGamepadMappings.get(id);
            if (mapped != null && mapped == ControllerInput.UNBOUND) resolved = new int[0];
            else if (mapped != null && (settings.platformControls == null ? TouchMappings.validCode(mapped)
                    : settings.platformControls.hasKey(mapped))) resolved = new int[]{mapped};
        }
        resolved = TouchChord.resolve(settings,id,resolved);
        Key key = new Key(new RectF(x, y, x+w, y+h), label, id, codes, resolved);
        if (resolved.length > 1 && settings.touchChords != null && settings.touchChords.containsKey(id))
            key.mappedFace = TouchChord.label(settings.platformControls,resolved);
        if (!platformLayout() && settings.platformControls != null && resolved.length == 1
                && settings.touchGamepadMappings != null && settings.touchGamepadMappings.containsKey(id)) {
            PlatformControls.Button b = settings.platformControls.find(resolved[0]);
            if (b != null) key.mappedFace = b.face;
        }
        keys.add(key);
    }
    synchronized boolean overlapsKeys(float left, float top, float right, float bottom) {
        if (!enabled) return false;
        // The legacy keypad has its own geometry. Keep the original HUD position there.
        if (legacy != null) return true;
        for (int i = 0; i < keys.size(); ++i) {
            if (keys.get(i).bounds.intersects(left, top, right, bottom)) return true;
        }
        return false;
    }
    public synchronized boolean containsKey(float x, float y) { return legacy != null ? legacy.containsKey(x, y) : at(x,y) != null; }
    Key at(float x, float y) {
        for (int i=keys.size()-1;i>=0;i--) {
            Key key = keys.get(i);
            if (!key.bounds.contains(x,y)) continue;
            if ((key == dialKey || stickSide(key) >= 0) && Math.hypot(x-key.bounds.centerX(), y-key.bounds.centerY()) >
                    Math.min(key.bounds.width(),key.bounds.height()) / 2) continue;
            return key;
        }
        return null;
    }
    public synchronized boolean down(int pointer, float x, float y) {
        if (legacy != null) {
            boolean hit = legacy.containsKey(x, y);
            legacy.show();
            if (!hit || !legacy.pointerPressed(pointer, x, y)) return false;
            pointers.put(pointer, null);
            return true;
        }
        Key key = at(x,y);
        if (key == null) return false;
        int side = stickSide(key);
        if (side >= 0) {
            pointers.put(pointer, key);
            if (sticks[side].pointer < 0) {
                sticks[side].pointer = pointer;
                sampleStick(side, x, y);
            }
            return true;
        }
        boolean fresh = !pointers.containsValue(key);
        if (key == dialKey) {
            if (dialPointer < 0) {
                dialPointer = pointer;
                pointers.put(pointer, key);
                sampleDial(x, y);
            }
        } else if (key.isLayoutSwitch()) {
            numbers = !numbers; layout(width,height);
            pointers.put(pointer, null);
        } else {
            if (fresh && key.toggle && !latched.add(key)) latched.remove(key);
            pointers.put(pointer,key); syncHeld();
        }
        if (fresh && settings.vkFeedback) sink.feedback();
        sink.invalidate(); return true;
    }
    public synchronized boolean move(int pointer, float x, float y) {
        if (legacy != null) return pointers.containsKey(pointer) && legacy.pointerDragged(pointer, x, y);
        if (pointer == dialPointer) { sampleDial(x,y); return true; }
        if (!pointers.containsKey(pointer)) return false;
        Key old = pointers.get(pointer), next = at(x,y);
        if (old != null && old.toggle) return true;
        if (next != null && next.toggle) next = null;
        int side = stickSide(old);
        if (side >= 0) {
            if (sticks[side].pointer == pointer) sampleStick(side, x, y);
            return true;
        }
        if (next != null && (next == dialKey || next.isLayoutSwitch() || stickSide(next) >= 0)) next = null;
        if (old != next) {
            boolean fresh = next != null && !pointers.containsValue(next);
            pointers.put(pointer,next); syncHeld(); sink.invalidate();
            if (fresh && settings.vkFeedback) sink.feedback();
        }
        return true;
    }
    public synchronized boolean up(int pointer) {
        if (legacy != null) {
            boolean owned = pointers.containsKey(pointer);
            pointers.remove(pointer);
            if (owned) legacy.pointerReleased(pointer, 0, 0);
            legacy.hide();
            return owned;
        }
        if (!pointers.containsKey(pointer)) return false;
        if (pointer == dialPointer) { dialPointer = -1; gesture.reset(); }
        for (int side = 0; side < sticks.length; side++) if (sticks[side].pointer == pointer) releaseStick(side);
        pointers.remove(pointer); syncHeld(); sink.invalidate(); return true;
    }
    public boolean isDialPointer(int id) { return dialPointer >= 0 && dialPointer == id; }
    private void sampleDial(float x, float y) {
        RectF r = dialKey.bounds;
        float radius = Math.min(r.width(),r.height()) / 2;
        float degrees = gesture.sample((x-r.centerX())/radius,(y-r.centerY())/radius);
        if (degrees != 0 && dial != null) { dial.turn(degrees); sink.invalidate(); }
    }

    private void drawDial(Canvas canvas, RectF bounds) {
        float x = bounds.centerX(), y = bounds.centerY();
        float radius = Math.min(bounds.width(),bounds.height()) / 2 - dp(3);
        if (radius <= 0) return;
        paint.setColor(line); canvas.drawCircle(x,y,radius,paint);
        paint.setColor(button); canvas.drawCircle(x,y,radius*.96f,paint);
        canvas.save();
        canvas.rotate(dial == null ? 0 : dial.angle(),x,y);
        paint.setColor(accent); paint.setStrokeWidth(radius*.10f);
        canvas.drawLine(x,y,x,y-radius*.67f,paint);
        canvas.drawCircle(x,y,radius*.13f,paint);
        canvas.drawCircle(x,y-radius*.67f,radius*.23f,paint);
        paint.setColor(dialPointer >= 0 ? onAccent : button);
        canvas.drawCircle(x,y-radius*.67f,radius*.10f,paint);
        canvas.restore();
    }
    private void syncHeld() {
        SparseIntArray desired = new SparseIntArray();
        for (Key key : latched)
            for (int code : key.codes) desired.put(code,desired.get(code)+1);
        for (Key key : pointers.values()) if (key != null && !key.toggle) {
            for (int code : key.codes) desired.put(code,desired.get(code)+1);
        }
        for (int side = 0; side < sticks.length; side++) {
            int sector = sticks[side].sector;
            if (!analog[side] && sector >= 0) for (int code : stickBindings[side][sector])
                desired.put(code, desired.get(code) + 1);
        }
        boolean wasEmpty = held.size() == 0;
        for (int i=held.size()-1;i>=0;i--) {
            int code = held.keyAt(i);
            if (desired.indexOfKey(code) < 0) { held.delete(code); sink.release(code); }
        }
        for (int i=0;i<desired.size();i++) {
            int code=desired.keyAt(i);
            if (held.indexOfKey(code) < 0) sink.press(code);
            held.put(code,desired.valueAt(i));
        }
        if (held.size() == 0) handler.removeCallbacks(repeat);
        else if (wasEmpty) handler.postDelayed(repeat,400);
    }

    /** Keep toggles across completed taps. A leftover pointer means the stream was interrupted. */
    public synchronized void finishGesture() {
        if (latched.isEmpty() || !pointers.isEmpty()) cancel();
    }

    public synchronized void cancel() {
        if (legacy != null) legacy.detach();
        handler.removeCallbacks(repeat);
        for (int i=0;i<held.size();i++) sink.release(held.keyAt(i));
        dialPointer = -1; gesture.reset();
        for (int side = 0; side < sticks.length; side++) releaseStick(side);
        held.clear(); latched.clear(); pointers.clear(); sink.invalidate();
    }
    public synchronized void draw(Canvas canvas) {
        if (!enabled) return;
        if (legacy != null) { legacyCanvas.bind(canvas); legacy.paint(legacyCanvas); return; }
        updateTheme();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(surface);
        if (!overlay() && sideBlocks(width, height)) {
            canvas.drawRect(0,0,viewport.left,height,paint);
            canvas.drawRect(viewport.right,0,width,height,paint);
        } else if (!overlay()) canvas.drawRect(0,viewport.bottom,width,height,paint);
        // Composite the complete keys once, including action faces, borders and labels.
        int alpha = opacity() * 255 / 100;
        int layer = alpha == 255 ? canvas.save() : canvas.saveLayerAlpha(0, 0, width, height, alpha);
        if (settings.minimalTouchStyle) {
            drawMinimal(canvas);
            canvas.restoreToCount(layer);
            return;
        }
        if (style() == SPLIT) {
            drawSplitGrid(canvas);
            canvas.restoreToCount(layer);
            return;
        }
        boolean cross = stickKeys[0] == null && !adjustedDirections && (platformLayout() && !platformPhone() || style() == GAMEPAD || width > height);
        if (cross && (!platformLayout() || settings.platformControls.supportsDirection(-3))) drawDpadBase(canvas);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(KEY_FONT);
        for (Key key : keys) {
            if (stickSide(key) >= 0 || key == dialKey) {
                int saved = keyLayer(canvas, key);
                if (key == dialKey) drawDial(canvas, key.bounds);
                else drawStick(canvas, stickSide(key));
                if (saved >= 0) canvas.restoreToCount(saved);
                continue;
            }
            int keyLayerId = keyLayer(canvas, key);
            RectF rect = new RectF(key.bounds); rect.inset(dp(3),dp(3));
            float labelScale = Math.min(1, key.bounds.height() / dp(48));
            boolean pressed = key.toggle ? latched.contains(key) : pointers.containsValue(key);
            boolean dpad = cross && isDpad(key) && (!platformLayout() || settings.platformControls.supportsDirection(-3));
            if (dpad && key.codes.length == 1) pressed |= held.get(key.codes[0]) > 0;
            boolean action = platformLayout() && !platformPhone() && !dpad && key.label.length() <= 2 || key.isExtra() || style() == GAMEPAD && !digitsOpen() && key.defaults[0] > 0 && !key.isLayoutSwitch();
            int opacity = 100;
            paint.setColor(pressed ? accent : button);
            paint.setAlpha(opacity * 255 / 100);
            boolean oval = action && (key.shape == null || "round".equals(key.shape));
            if (oval) {
                paint.setColor(keyShadow); canvas.drawOval(rect, paint);
                RectF face = new RectF(rect); face.bottom -= dp(2);
                if (pressed) face.offset(0, dp(1.5f));
                paint.setColor(pressed ? accent : button); canvas.drawOval(face, paint);
                if (!pressed && !"contrast".equals(paletteStyle)) {
                    paint.setColor(keyHighlight); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(1));
                    canvas.drawArc(face.left + dp(2), face.top + dp(2), face.right - dp(2), face.bottom - dp(2),
                            210, 120, false, paint); paint.setStyle(Paint.Style.FILL);
                }
            }
            else if (!dpad) drawPhoneKey(canvas, rect, pressed, opacity);
            else if (pressed) {
                paint.setAlpha(210);
                canvas.drawRoundRect(rect,dp(6),dp(6),paint);
            }
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(dp(1));
            paint.setColor(pressed ? accent : action ? (key.defaults[0] == 53 ? accent : secondaryAccent) : line);
            if (oval) canvas.drawOval(rect,paint);
            else if (!dpad) canvas.drawRoundRect(rect,dp(6),dp(6),paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(pressed ? onAccent : text);
            String label = key.displayLabel();
            paint.setTextSize(dp(dpad && key.defaults.length > 1 ? 13 : label.length() > 2 ? 14 : 20) * labelScale);
            if (dpad && key.defaults.length > 1 && !pressed) paint.setColor(muted);
            boolean digit = key.mappedFace == null && (!platformLayout() || platformPhone() && java.util.Arrays.equals(key.defaults,key.codes)) && !key.isExtra() && (style() == PHONE || digitsOpen()) && key.defaults.length == 1 && key.codes.length == 1 && key.codes[0] >= 48 && key.codes[0] <= 57;
            if (digit) paint.setTextSize(dp(23) * labelScale);
            float labelWidth = paint.measureText(label);
            if (labelWidth > rect.width() - dp(3) && labelWidth > 0)
                paint.setTextSize(paint.getTextSize() * Math.max(1, rect.width() - dp(3)) / labelWidth);
            canvas.drawText(label,rect.centerX(),rect.centerY()-(paint.ascent()+paint.descent())/2-(digit ? dp(5) * labelScale : 0),paint);
            if (digit) {
                paint.setTextSize(dp(9) * labelScale);
                paint.setColor(pressed ? onAccent : muted);
                canvas.drawText(LETTERS[key.codes[0]-48],rect.centerX(),rect.centerY()+dp(13) * labelScale,paint);
                if (key.codes[0] == 53) {
                    canvas.drawCircle(rect.left + dp(8), rect.bottom - dp(5), dp(1), paint);
                    canvas.drawCircle(rect.right - dp(8), rect.bottom - dp(5), dp(1), paint);
                }
            }
            if (keyLayerId >= 0) canvas.restoreToCount(keyLayerId);
        }
        canvas.restoreToCount(layer);
    }

    private int keyLayer(Canvas canvas, Key key) {
        return key.alpha < 100 ? canvas.saveLayerAlpha(key.bounds, key.alpha * 255 / 100) : -1;
    }

    private void drawMinimal(Canvas canvas) {
        paint.setTypeface(KEY_FONT);
        paint.setTextAlign(Paint.Align.CENTER);
        boolean overGame = overlay();
        for (Key key : keys) {
            if (stickSide(key) >= 0) {
                int saved = keyLayer(canvas, key);
                drawStick(canvas, stickSide(key));
                if (saved >= 0) canvas.restoreToCount(saved);
                continue;
            }
            RectF rect = key.bounds;
            float x = rect.centerX(), y = rect.centerY();
            int alpha = key.alpha * 255 / 100;
            boolean pressed = key.toggle ? latched.contains(key) : pointers.containsValue(key) || key.codes.length == 1 && held.get(key.codes[0]) > 0;
            if (key.shape != null) {
                paint.setColor(pressed ? accent : text);
                paint.setAlpha(pressed ? alpha / 2 : alpha / 6);
                if ("round".equals(key.shape)) canvas.drawOval(rect,paint);
                else canvas.drawRoundRect(rect,dp(7),dp(7),paint);
            } else if (pressed) {
                paint.setColor(text);
                paint.setAlpha(alpha / 5);
                canvas.drawRoundRect(rect.left + dp(1), rect.top + dp(1), rect.right - dp(1), rect.bottom - dp(1),
                        dp(4), dp(4), paint);
            }
            paint.setColor(text);
            paint.setAlpha(alpha);
            if (key == dialKey) {
                float arm = Math.min(rect.width(), rect.height()) * .32f;
                canvas.save();
                canvas.rotate(dial == null ? 0 : dial.angle(), x, y);
                paint.setStrokeWidth(Math.max(dp(2), arm * .12f));
                canvas.drawLine(x, y, x, y - arm, paint);
                canvas.drawCircle(x, y, arm * .12f, paint);
                canvas.drawCircle(x, y - arm, arm * .25f, paint);
                canvas.restore();
                continue;
            }
            String label = key.displayLabel();
            paint.setTextSize(Math.min(dp(23), rect.height() * .48f));
            float maxWidth = Math.max(1, rect.width() - dp(4));
            float measured = paint.measureText(label);
            if (measured > maxWidth) paint.setTextSize(paint.getTextSize() * maxWidth / measured);
            float baseline = y - (paint.ascent() + paint.descent()) / 2;
            if (overGame) {
                // A contrasting edge follows only the lettering over a changing game image.
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(2));
                paint.setColor(surface);
                paint.setAlpha(alpha);
                canvas.drawText(label, x, baseline, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(text);
                paint.setAlpha(alpha);
            }
            canvas.drawText(label, x, baseline, paint);
        }
        paint.setAlpha(255);
    }

    private void drawSplitGrid(Canvas canvas) {
        paint.setTypeface(KEY_FONT);
        paint.setTextAlign(Paint.Align.CENTER);
        boolean contrast = "contrast".equals(paletteStyle);
        boolean dark = themeMode == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        int face = contrast ? button : dark ? 0xff373c47 : 0xffdcdde3;
        int legend = contrast ? text : dark ? 0xffeef0fa : 0xff434963;
        RectF tile = new RectF();
        for (Key key : keys) {
            boolean pressed = key.toggle ? latched.contains(key) : pointers.containsValue(key);
            int saved = keyLayer(canvas, key);
            tile.set(key.bounds);
            tile.inset(dp(.6f), dp(.6f));
            float radius = Math.min(tile.width(), tile.height()) * .17f;
            paint.setColor(pressed ? accent : face);
            if (overlay() && !pressed && !contrast) paint.setAlpha(215);
            if ("round".equals(key.shape)) canvas.drawOval(tile,paint);
            else canvas.drawRoundRect(tile, radius, radius, paint);
            paint.setColor(pressed ? onAccent : legend);
            paint.setTextSize(Math.min(dp(23), Math.min(tile.width(), tile.height()) * .42f));
            String faceText = key.displayLabel();
            float measured = paint.measureText(faceText);
            if (measured > tile.width()-dp(4)) paint.setTextSize(paint.getTextSize()*Math.max(1,tile.width()-dp(4))/measured);
            canvas.drawText(faceText, tile.centerX(), tile.centerY() - (paint.ascent() + paint.descent()) / 2, paint);
            if (saved >= 0) canvas.restoreToCount(saved);
        }
    }

    private void drawPhoneKey(Canvas canvas, RectF face, boolean pressed, int opacity) {
        if ("contrast".equals(paletteStyle)) {
            paint.setColor(pressed ? accent : button); paint.setAlpha(opacity * 255 / 100);
            canvas.drawRoundRect(face, dp(2), dp(2), paint);
            return;
        }
        paint.setColor(keyShadow);
        paint.setAlpha(opacity * 255 / 100);
        canvas.drawRoundRect(face, dp(6), dp(6), paint);
        face.bottom -= dp(2);
        if (pressed) face.offset(0, dp(1.5f));
        paint.setColor(pressed ? accent : button);
        paint.setAlpha(opacity * 255 / 100);
        canvas.drawRoundRect(face, dp(6), dp(6), paint);
        if (!pressed) {
            RectF sheen = new RectF(face.left + dp(1), face.top + dp(1), face.right - dp(1),
                    face.top + face.height() * .42f);
            paint.setColor(keyHighlight); paint.setAlpha(opacity * 60 / 100);
            canvas.drawRoundRect(sheen, dp(5), dp(5), paint);
            paint.setColor(keyHighlight);
            paint.setAlpha(opacity * 255 / 100);
            paint.setStrokeWidth(dp(1));
            canvas.drawLine(face.left + dp(6), face.top + dp(1.5f),
                    face.right - dp(6), face.top + dp(1.5f), paint);
        }
    }

    private boolean isDpad(Key key) {
        return !key.isExtra() && key.defaults.length > 0 && key.defaults[0] >= (platformLayout() && !platformPhone() ? -4 : -5) && key.defaults[0] <= -1;
    }

    private void drawDpadBase(Canvas canvas) {
        RectF c = null;
        for (Key key : keys) if (!key.isExtra() && key.defaults.length == 1 && key.defaults[0] == -1) {
            c = new RectF(key.bounds);
            c.offset(0, c.height());
            break;
        }
        if (c == null) return;
        float u = c.width(), inset = dp(3);
        Path vertical = new Path(), horizontal = new Path();
        vertical.addRoundRect(new RectF(c.left + inset, c.top - u + inset,
                c.right - inset, c.bottom + u - inset), dp(7), dp(7), Path.Direction.CW);
        horizontal.addRoundRect(new RectF(c.left - u + inset, c.top + inset,
                c.right + u - inset, c.bottom - inset), dp(7), dp(7), Path.Direction.CW);
        vertical.op(horizontal, Path.Op.UNION);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(button);
        paint.setAlpha(255);
        canvas.drawPath(vertical, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.5f));
        paint.setColor(line);
        canvas.drawPath(vertical, paint);
        paint.setStyle(Paint.Style.FILL);
    }
}
