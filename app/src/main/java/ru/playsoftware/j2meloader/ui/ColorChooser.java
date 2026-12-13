// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.ui;

import android.content.Context;
import android.graphics.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;
import java.util.function.IntConsumer;
import ru.playsoftware.j2meloader.R;

/** Opaque RGB only. Editing, including reset, is local until OK. */
public final class ColorChooser extends ViewGroup {
    private final float[] hsv = new float[3];
    private final EditText hex;
    private final Button preview;
    private final SeekBar saturation, brightness;
    private final Wheel wheel;
    private final LinearLayout samples, colors;
    private final LinearLayout satControl, valueControl;
    private final ModernPopup popup;
    private boolean updating;

    public static void show(Context c, String title, int color, int reset, IntConsumer accept) {
        ColorChooser picker = new ColorChooser(c, color, reset);
        MenuPrompt.show(c, title, picker, c.getString(android.R.string.ok), () -> {
            if (!picker.valid()) {
                picker.hex.setError(c.getString(R.string.editor_hex));
                picker.hex.requestFocus();
                return false;
            }
            accept.accept(picker.rgb());
            return true;
        });
    }

    ColorChooser(Context c, int color, int reset) {
        super(c);
        popup = ModernPopup.forContext(c);
        samples = new LinearLayout(c);
        samples.setBaselineAligned(false);
        Button original = chip(samples, color, 1);
        original.setTooltipText(code(color));
        preview = chip(samples, color, 1);
        preview.setFocusable(false);
        preview.setClickable(false);
        hex = new EditText(c);
        hex.setSingleLine();
        hex.setTextSize(15);
        hex.setGravity(Gravity.CENTER);
        hex.setSelectAllOnFocus(true);
        hex.setHint("#RRGGBB");
        hex.setTextColor(AppPalette.color(c, R.color.text_primary));
        hex.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        if (popup != null) popup.field(hex);
        hex.setPadding(dp(3),0,dp(3),0);
        samples.addView(hex, new LinearLayout.LayoutParams(0,dp(48),2.25f));
        ImageButton restore = new ImageButton(c);
        restore.setImageResource(R.drawable.ic_restore);
        restore.setContentDescription(c.getString(R.string.appearance_reset));
        restore.setTooltipText(restore.getContentDescription());
        if (popup != null) popup.navigation(restore);
        restore.setOnClickListener(v -> select(reset));
        samples.addView(restore,dp(44),dp(48));
        addView(samples);
        wheel = new Wheel(c);
        addView(wheel);
        satControl = new LinearLayout(c);
        valueControl = new LinearLayout(c);
        saturation = slider(satControl, R.string.phone_sat, 1);
        brightness = slider(valueControl, R.string.phone_value, 2);
        colors = new LinearLayout(c);
        for (int rgb : new int[]{0,0xffffff,0xa478da,0x329b92,0x558bd0,0xd49a55,0xd07387})
            chip(colors, rgb, 1);
        addView(colors);
        hex.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {}
            public void afterTextChanged(Editable text) {
                if (updating || !valid()) return;
                Color.colorToHSV(rgb() | Color.BLACK, hsv);
                refresh(false);
            }
        });
        select(color);
    }

    // On short, wide windows place both sample rows next to the wheel.
    // Keep the same views, focus and partially typed RGB value across resizes.
    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        boolean wide = width >= dp(390);
        int wheelWidth = wide ? Math.min(dp(164), width / 3) : Math.round(width * .48f);
        int rowWidth = wide ? width - wheelWidth : width;
        int levelWidth = wide ? rowWidth / 2 : width - wheelWidth;
        exact(samples, rowWidth, dp(48));
        exact(colors, rowWidth, dp(48));
        exact(wheel, wheelWidth, dp(154));
        exact(satControl, levelWidth, dp(68));
        exact(valueControl, levelWidth, dp(68));
        setMeasuredDimension(width, resolveSize(dp(wide ? 164 : 250), heightSpec));
    }

    private static void exact(View view, int width, int height) {
        view.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        boolean wide = samples.getMeasuredWidth() < getWidth();
        int x = wheel.getMeasuredWidth();
        place(samples, wide ? x : 0, 0);
        place(wheel, 0, dp(wide ? 5 : 48));
        place(satControl, x, dp(wide ? 48 : 57));
        place(valueControl, wide ? x + satControl.getMeasuredWidth() : x, dp(wide ? 48 : 125));
        place(colors, wide ? x : 0, dp(wide ? 116 : 202));
    }

    private void place(View child, int x, int y) {
        int width = child.getMeasuredWidth();
        if (getLayoutDirection() == LAYOUT_DIRECTION_RTL) x = getWidth() - x - width;
        child.layout(x, y, x + width, y + child.getMeasuredHeight());
    }

    private boolean valid() { return hex.getText().toString().trim().matches("#?[0-9a-fA-F]{6}"); }
    private int rgb() { return Integer.parseInt(hex.getText().toString().trim().replace("#", ""), 16); }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private String code(int color) { return String.format(Locale.ROOT, "#%06X", color & 0xffffff); }

    private void tint(Button button, int rgb) {
        button.setContentDescription(code(rgb));
        if (popup != null) popup.swatch(button, rgb | Color.BLACK);
        else button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(rgb | Color.BLACK));
    }

    private Button chip(LinearLayout row, int rgb, int weight) {
        Button button = new Button(getContext());
        tint(button, rgb);
        button.setOnClickListener(v -> select(rgb));
        row.addView(button, new LinearLayout.LayoutParams(0, dp(48), weight));
        return button;
    }

    private SeekBar slider(LinearLayout row, int name, int channel) {
        row.setOrientation(LinearLayout.VERTICAL);
        addView(row);
        TextView label = new TextView(getContext());
        label.setText(name);
        label.setTextSize(13);
        label.setTextColor(AppPalette.color(getContext(), R.color.text_primary));
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(1);
        label.setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        row.addView(label, -1, dp(24));
        SeekBar bar = new SeekBar(getContext());
        bar.setContentDescription(label.getText());
        bar.setMax(100);
        bar.setKeyProgressIncrement(2);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int value, boolean user) {
                if (user) { hsv[channel] = value / 100f; refresh(true); }
            }
            public void onStartTrackingTouch(SeekBar b) {}
            public void onStopTrackingTouch(SeekBar b) {}
        });
        if (popup != null) popup.slider(bar);
        row.addView(bar, -1, dp(44));
        return bar;
    }

    private void select(int rgb) {
        Color.colorToHSV(rgb | Color.BLACK, hsv);
        refresh(true);
    }

    private void refresh(boolean updateHex) {
        updating = true;
        int color = Color.HSVToColor(hsv);
        if (updateHex) hex.setText(code(color));
        tint(preview, color);
        saturation.setProgress(Math.round(hsv[1] * 100));
        brightness.setProgress(Math.round(hsv[2] * 100));
        wheel.setContentDescription(getContext().getString(R.string.phone_hue) + " " + Math.round(hsv[0]) + "°");
        wheel.invalidate();
        updating = false;
    }

    private final class Wheel extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float x, y, radius;
        private Shader hue, fade;

        Wheel(Context c) { super(c); setFocusable(true); }

        @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            x = w / 2f; y = h / 2f;
            radius = Math.max(1, Math.min(x,y) - dp(9));
            hue = new SweepGradient(x,y,new int[]{Color.RED, Color.YELLOW, Color.GREEN,
                    Color.CYAN, Color.BLUE, Color.MAGENTA, Color.RED},null);
            fade = new RadialGradient(x,y,radius,Color.WHITE,0x00ffffff,Shader.TileMode.CLAMP);
        }

        @Override protected void onDraw(Canvas canvas) {
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(hue);
            canvas.drawCircle(x,y,radius,paint);
            paint.setShader(fade);
            canvas.drawCircle(x,y,radius,paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(2));
            if (hasFocus()) {
                paint.setColor(AppPalette.modernAccent(getContext()));
                canvas.drawCircle(x,y,radius + dp(6),paint);
            }
            double angle = Math.toRadians(hsv[0]);
            float cx = x + (float)Math.cos(angle)*radius*hsv[1];
            float cy = y + (float)Math.sin(angle)*radius*hsv[1];
            paint.setColor(Color.BLACK);
            canvas.drawCircle(cx,cy,dp(7),paint);
            paint.setColor(Color.WHITE);
            canvas.drawCircle(cx,cy,dp(5),paint);
        }

        @Override public boolean onKeyDown(int key, KeyEvent event) {
            if (key != KeyEvent.KEYCODE_DPAD_LEFT && key != KeyEvent.KEYCODE_DPAD_RIGHT)
                return super.onKeyDown(key, event);
            hsv[0] = (hsv[0] + (key == KeyEvent.KEYCODE_DPAD_LEFT ? 357 : 3)) % 360;
            if (hsv[1] == 0) hsv[1] = 1;
            if (hsv[2] == 0) hsv[2] = 1;
            refresh(true);
            return true;
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            float dx = event.getX() - x, dy = event.getY() - y;
            float distance = (float)Math.hypot(dx,dy);
            if (action == MotionEvent.ACTION_DOWN && distance > radius + dp(9)) return false;
            getParent().requestDisallowInterceptTouchEvent(action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL);
            if (action != MotionEvent.ACTION_CANCEL) {
                hsv[0] = ((float)Math.toDegrees(Math.atan2(dy,dx)) + 360) % 360;
                hsv[1] = Math.min(1,distance/radius);
                if (hsv[2] == 0) hsv[2] = 1;
                refresh(true);
            }
            return true;
        }
    }
}
