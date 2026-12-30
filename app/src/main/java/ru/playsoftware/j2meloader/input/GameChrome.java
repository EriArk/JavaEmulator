package ru.playsoftware.j2meloader.input;

import android.annotation.SuppressLint;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.ProfileModel;

/** Hosts the transient shortcut handle and optional compact phone toolbar. */
public final class GameChrome {
    static final long HIDE_DELAY_MS = 5000;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final FrameLayout root;
    private final ProfileModel profile;
    private final ImageButton handle;
    private int safeLeft, safeRight, safeBottom;
    private final android.graphics.Rect overlayBounds = new android.graphics.Rect();
    private final View display, screenshot, menu, fastForward;
    private boolean available, expanded, displayEnabled, screenshotEnabled;
    private String labelLanguage;
    private LinearLayout bar;
    private ImageButton keypadButton, cameraButton, optionsButton;
    private TouchDeck deck;

    /** Keep the renderer and every input layer in the same, physically smaller game view. */
    static final class SessionColumn extends LinearLayout {
        TouchDeck keypad;
        SessionColumn(FrameLayout game) {
            super(game.getContext());
            setOrientation(VERTICAL);
            addView(game, new LinearLayout.LayoutParams(-1, 0, 1));
        }
    }

    public static View wrapSession(FrameLayout game) {
        return ru.playsoftware.j2meloader.ui.GameArea.wrap(new SessionColumn(game));
    }

    public void bindKeypad(TouchDeck touchDeck, Runnable resize) {
        deck = touchDeck;
        deck.attachCompactBar();
        if (root.getParent() instanceof SessionColumn)
            ((SessionColumn) root.getParent()).keypad = deck;
        bar = new LinearLayout(root.getContext());
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_LOCALE);
        bar.setVisibility(View.GONE);
        keypadButton = addButton(R.drawable.ic_action_keyboard, R.string.nokia_open_keypad, () -> {
            deck.setCompactKeypad(!deck.compactKeypadOpen());
            resize.run();
            render();
        });
        cameraButton = addButton(R.drawable.ic_action_screenshot, R.string.capture_screenshot, screenshot::performClick);
        optionsButton = addButton(R.drawable.ic_baseline_tune_24, R.string.game_menu_title, menu::performClick);
        root.addView(bar, new FrameLayout.LayoutParams(-2, dp(48), Gravity.TOP | Gravity.RIGHT));
        styleBar();
        render();
    }

    private ImageButton addButton(int icon, int label, Runnable action) {
        ImageButton button = new ImageButton(root.getContext());
        button.setImageResource(icon);
        button.setPadding(dp(12), dp(12), dp(12), dp(12));
        describe(button, label);
        button.setOnClickListener(v -> action.run());
        bar.addView(button, new LinearLayout.LayoutParams(dp(48), dp(48)));
        return button;
    }

    private void styleBar() {
        if (bar == null) return;
        android.content.Context palette = TouchAppearance.palette(root.getContext(), profile);
        int color = ru.playsoftware.j2meloader.ui.AppPalette.color(palette, R.color.text_primary);
        bar.setBackgroundColor(profile.minimalTouchStyle || profile.dockGameBar
                ? ru.playsoftware.j2meloader.ui.AppPalette.color(palette, R.color.touch_surface)
                : android.graphics.Color.TRANSPARENT);
        optionsButton.setImageResource(profile.compactGameBar && profile.dockGameBar
                ? R.drawable.ic_library_ellipsis_vertical : R.drawable.ic_baseline_tune_24);
        for (ImageButton button : new ImageButton[]{keypadButton, cameraButton, optionsButton}) {
            button.setBackground(profile.minimalTouchStyle
                    ? TouchAppearance.minimalToolbarFeedback(color)
                    : palette.getDrawable(R.drawable.bg_touch_shortcut));
            button.setImageTintList(android.content.res.ColorStateList.valueOf(color));
        }
        bar.setAlpha(TouchAppearance.opacity(root.getContext(), profile.gameShortcutOpacity) / 100f);
    }

    private final Runnable timeout = this::collapse;

    @SuppressLint("ClickableViewAccessibility")
    public GameChrome(FrameLayout root, ProfileModel profile) {
        this.root = root; this.profile = profile;
        display = root.findViewById(R.id.game_display_button);
        screenshot = root.findViewById(R.id.game_screenshot_button);
        menu = root.findViewById(R.id.game_menu_button);
        fastForward = root.findViewById(R.id.game_fast_forward_button);
        handle = new ImageButton(root.getContext());
        handle.setId(R.id.game_controls_handle);
        handle.setImageResource(R.drawable.ic_arrow_down);
        handle.setPadding(dp(16), dp(16), dp(16), dp(16));
        handle.setContentDescription(root.getContext().getString(R.string.controls_show_game));
        handle.setTooltipText(handle.getContentDescription());
        handle.setOnClickListener(view -> reveal());
        root.addView(handle, new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP | Gravity.END));
        root.getViewTreeObserver().addOnGlobalLayoutListener(this::render);
        root.addOnLayoutChangeListener((view, l, t, r, b, ol, ot, or, ob) -> positionHandle());
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(handle, (view, insets) -> {
            handle.post(this::positionHandle);
            return insets;
        });
        for (View button : new View[]{display, screenshot, menu, fastForward}) {
            if (button == null) continue;
            button.setOnTouchListener((view, event) -> {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) handler.removeCallbacks(timeout);
                else if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) schedule();
                return false;
            });
        }
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            public void onViewAttachedToWindow(View view) { }
            public void onViewDetachedFromWindow(View view) { collapse(); }
        });
        render();
    }

    private int dp(int n) { return Math.round(n * root.getResources().getDisplayMetrics().density); }

    public void update(boolean available, boolean displayEnabled, boolean screenshotEnabled) {
        this.available = available;
        this.displayEnabled = displayEnabled;
        this.screenshotEnabled = screenshotEnabled;
        if (!available) { expanded = false; handler.removeCallbacks(timeout); }
        TouchAppearance.shortcuts(root, profile);
        styleBar();
        render();
    }

    private void reveal() {
        if (!available) return;
        expanded = true; render(); schedule();
    }

    public void collapse() {
        handler.removeCallbacks(timeout); expanded = false; render();
    }

    private void schedule() {
        handler.removeCallbacks(timeout);
        if (available && expanded) handler.postDelayed(timeout, HIDE_DELAY_MS);
    }

    public void render() {
        String language = root.getResources().getConfiguration().getLocales().toLanguageTags();
        if (!language.equals(labelLanguage)) {
            labelLanguage = language;
            describe(optionsButton, R.string.game_menu_title);
            describe(cameraButton, R.string.capture_screenshot);
            describe(handle, R.string.controls_show_game);
            describe(display, R.string.game_display);
            describe(screenshot, R.string.capture_screenshot);
            describe(menu, R.string.game_menu_title);
        }
        positionHandle();
        boolean compact = deck != null && deck.compactMode();
        if (bar != null) {
            boolean docked = compact && profile.dockGameBar && root.getParent() instanceof SessionColumn;
            placeBar(docked);
            boolean show = compact && available && (docked || !previewVisible());
            bar.setVisibility(show ? View.VISIBLE : docked ? View.INVISIBLE : View.GONE);
            visible(keypadButton, !profile.usesSharedKeypad() && profile.getTouchVisibility() != DeviceControls.OFF);
            visible(cameraButton, screenshotEnabled);
            cameraButton.setEnabled(screenshot.isEnabled());
            int label = deck.compactKeypadOpen() ? R.string.nokia_close_keypad : R.string.nokia_open_keypad;
            if (!root.getContext().getString(label).contentEquals(keypadButton.getContentDescription())) describe(keypadButton, label);
            keypadButton.setSelected(deck.compactKeypadOpen());
        }
        visible(handle, !compact && available && !expanded && profile.gameHandleVisible && !previewCoversHandle());
        visible(display, !compact && available && expanded && displayEnabled);
        visible(screenshot, !compact && available && expanded && screenshotEnabled);
        visible(menu, !compact && available && expanded);
        visible(fastForward, available && profile.fastForwardOnScreen
                && (expanded || fastForward != null && fastForward.isSelected()));
    }

    private void describe(View view, int resource) {
        if (view == null) return;
        view.setContentDescription(root.getContext().getString(resource));
        view.setTooltipText(view.getContentDescription());
    }

    private boolean previewVisible() {
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (child instanceof SettingsPreviewBar && child.isShown()) return true;
        }
        return false;
    }

    private boolean previewCoversHandle() {
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) handle.getLayoutParams();
        android.graphics.Rect bounds = new android.graphics.Rect(params.leftMargin, params.topMargin,
                params.leftMargin + params.width, params.topMargin + params.height);
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (child instanceof SettingsPreviewBar && child.getVisibility() == View.VISIBLE) {
                android.graphics.Rect preview = new android.graphics.Rect(); child.getHitRect(preview);
                if (android.graphics.Rect.intersects(bounds, preview)) return true;
            }
        }
        return false;
    }

    static int dockHeight(View host, int inset) {
        return inset + Math.round(48 * host.getResources().getDisplayMetrics().density);
    }

    private void placeBar(boolean docked) {
        if (docked) {
            SessionColumn column = (SessionColumn) root.getParent();
            if (bar.getParent() == root) {
                root.removeView(bar);
                bar.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                bar.setClickable(true);
                column.addView(bar, 0, new LinearLayout.LayoutParams(-1, dp(48)));
            }
            android.graphics.RectF safe = safeBounds(column);
            int top = Math.round(safe.top);
            bar.setPadding(Math.round(safe.left), top, Math.max(0, column.getWidth() - Math.round(safe.right)), 0);
            android.view.ViewGroup.LayoutParams params = bar.getLayoutParams();
            int height = dockHeight(column, top);
            if (params.height != height) {
                params.height = height;
                bar.setLayoutParams(params);
            }
        } else if (bar.getParent() != root) {
            ((SessionColumn) bar.getParent()).removeView(bar);
            bar.setPadding(0, 0, 0, 0);
            bar.setClickable(false);
            root.addView(bar, new FrameLayout.LayoutParams(-2, dp(48), Gravity.TOP | Gravity.RIGHT));
            positionHandle();
        }
    }

    static android.graphics.RectF safeBounds(View root) {
        android.graphics.RectF safe = new android.graphics.RectF(root.getPaddingLeft(), root.getPaddingTop(),
                root.getWidth() - root.getPaddingRight(), root.getHeight() - root.getPaddingBottom());
        androidx.core.view.WindowInsetsCompat insets = androidx.core.view.ViewCompat.getRootWindowInsets(root);
        if (insets != null) {
            androidx.core.graphics.Insets edges = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()
                    | androidx.core.view.WindowInsetsCompat.Type.displayCutout()
                    | androidx.core.view.WindowInsetsCompat.Type.mandatorySystemGestures());
            int[] origin = new int[2]; root.getLocationInWindow(origin);
            safe.left = Math.max(safe.left, edges.left - origin[0]);
            safe.top = Math.max(safe.top, edges.top - origin[1]);
            safe.right = Math.min(safe.right, root.getRootView().getWidth() - edges.right - origin[0]);
            safe.bottom = Math.min(safe.bottom, root.getRootView().getHeight() - edges.bottom - origin[1]);
        }
        safe.right = Math.max(safe.left, safe.right); safe.bottom = Math.max(safe.top, safe.bottom);
        return safe;
    }

    private CharSequence counterLabel;
    private int rowWidth, columnWidth;
    private boolean stacked;

    /** Prefer a single line beside or below the picture. Only split a plain FPS label. */
    public void positionCounter(View counter, View screen, android.graphics.RectF picture, TouchDeck controls) {
        if (counter.getVisibility() != View.VISIBLE || counter.getWidth() == 0) return;
        // Measure once per reading, independent of the previous frame's line break.
        TextView readout = counter instanceof TextView ? (TextView) counter : null;
        CharSequence label = readout == null ? "" : readout.getText();
        if (counterLabel != label) {
            counterLabel = label;
            columnWidth = 0;
            String text = label.toString();
            if (readout != null && text.endsWith(" FPS") && text.indexOf(' ') == text.length() - 4) {
                android.text.TextPaint paint = readout.getPaint();
                int padding = counter.getPaddingLeft() + counter.getPaddingRight();
                rowWidth = padding + (int) Math.ceil(paint.measureText(text));
                columnWidth = padding + (int) Math.ceil(Math.max(paint.measureText("FPS"),
                        paint.measureText(text, 0, text.length() - 4)));
            }
        }
        int width = stacked && columnWidth > 0 ? rowWidth : counter.getWidth();
        int height = counter.getHeight();
        if (stacked && readout != null && readout.getLineCount() == 2) height -= readout.getLineHeight();
        int center = counter.getLeft() + (counter.getWidth() - width) / 2;
        int top = counter.getTop(), left = center;
        int x = screen.getLeft(), y = screen.getTop();
        boolean split = false;
        if (!picture.isEmpty() && picture.intersects(center - x, top - y, center + width - x, top + height - y)) {
            int below = y + (int) Math.ceil(picture.bottom) + counter.getPaddingLeft();
            int side = counterSide(counter, screen, picture, controls, width, height);
            if (side >= 0) {
                left = side;
            } else if (below + height + counter.getPaddingLeft() <= Math.min(safeBottom, screen.getBottom())
                    && freeMargin(center, below, width, height, counter, screen, controls)) {
                top = below;
            } else if (readout != null && columnWidth > 0 && columnWidth < width) {
                int twoLines = height + readout.getLineHeight();
                if (top + twoLines <= Math.min(safeBottom, screen.getBottom())) {
                    side = counterSide(counter, screen, picture, controls, columnWidth, twoLines);
                    if (side >= 0) {
                        left = side;
                        split = true;
                    }
                }
            }
        }
        if (readout != null && (stacked != split || (split && readout.getMaxWidth() != columnWidth))) {
            stacked = split;
            readout.setGravity(Gravity.TOP | (split ? Gravity.CENTER_HORIZONTAL : Gravity.START));
            readout.setMaxWidth(split ? columnWidth : Integer.MAX_VALUE);
        }
        int dx = left - counter.getLeft(), dy = top - counter.getTop();
        if (counter.getTranslationX() != dx) counter.setTranslationX(dx);
        if (counter.getTranslationY() != dy) counter.setTranslationY(dy);
    }

    private int counterSide(View counter, View screen, android.graphics.RectF picture, TouchDeck controls,
                            int width, int height) {
        int pad = counter.getPaddingLeft();
        int left = safeLeft + pad;
        int right = safeRight - pad - width;
        if (left + width + pad <= screen.getLeft() + picture.left
                && freeMargin(left, counter.getTop(), width, height, counter, screen, controls)) return left;
        if (right - pad >= screen.getLeft() + picture.right
                && freeMargin(right, counter.getTop(), width, height, counter, screen, controls)) return right;
        return -1;
    }

    private boolean freeMargin(int left, int top, int width, int height, View counter, View screen, TouchDeck controls) {
        int right = left + width, bottom = top + height;
        // FpsCounter already avoids visible bars and cutouts vertically. A hidden bar
        // can still reserve the top gesture strip for buttons, but the label takes no input.
        if (left < safeLeft || right > safeRight) return false;
        // Children behind the screen include the native or WebView surface.
        for (int i = root.indexOfChild(screen) + 1; i < root.getChildCount(); ++i) {
            View child = root.getChildAt(i);
            if (child == counter || child.getVisibility() != View.VISIBLE) continue;
            child.getHitRect(overlayBounds);
            if (overlayBounds.intersects(left, top, right, bottom)) return false;
        }
        return !controls.overlapsKeys(left - screen.getLeft(), top - screen.getTop(),
                right - screen.getLeft(), bottom - screen.getTop());
    }

    private void positionHandle() {
        if (root.getWidth() == 0 || root.getHeight() == 0) return;
        android.graphics.RectF safe = safeBounds(root);
        safeLeft = (int) Math.ceil(safe.left);
        safeRight = (int) Math.floor(safe.right);
        safeBottom = (int) Math.floor(safe.bottom);
        if (bar != null && bar.getParent() == root && profile.compactGameBar) {
            FrameLayout.LayoutParams barParams = (FrameLayout.LayoutParams) bar.getLayoutParams();
            int right = Math.max(0, Math.round(root.getWidth() - root.getPaddingRight() - safe.right));
            int top = Math.max(0, Math.round(safe.top - root.getPaddingTop()));
            if (barParams.rightMargin != right || barParams.topMargin != top) {
                barParams.rightMargin = right;
                barParams.topMargin = top;
                bar.setLayoutParams(barParams);
            }
        }
        android.graphics.RectF rect = GameHandlePlacement.bounds(profile, root.getWidth() > root.getHeight(), safe, dp(48));
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) handle.getLayoutParams();
        int left = Math.round(rect.left), top = Math.round(rect.top);
        int width = Math.round(rect.width()), height = Math.round(rect.height());
        if (params.gravity != (Gravity.TOP | Gravity.LEFT) || params.leftMargin != left
                || params.topMargin != top || params.width != width || params.height != height) {
            params.gravity = Gravity.TOP | Gravity.LEFT;
            params.leftMargin = left; params.topMargin = top; params.width = width; params.height = height;
            handle.setLayoutParams(params);
        }
    }

    private static void visible(View view, boolean visible) {
        if (view != null) view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }
}
