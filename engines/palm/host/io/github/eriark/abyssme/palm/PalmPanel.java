// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.palm;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/** Printed digitizer and hardware keys below the guest LCD. Coordinates use Palm screen pixels. */
final class PalmPanel extends FrameLayout {
    private final PalmGameActivity host;
    private final Bitmap artwork;
    private final Rect source, target = new Rect();
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final int lcdWidth, lcdHeight, silk, keyRow, writingRow;
    private final android.util.SparseBooleanArray held = new android.util.SparseBooleanArray();
    private int pen = -1;
    private final LinearLayout gameKeys;
    private boolean gameMode;

    PalmPanel(PalmGameActivity host, Bitmap artwork, int width, int height, int silk, int keyRow,
              boolean fiveWay, boolean cropNativeSilk) {
        super(host);
        this.host = host;
        this.artwork = artwork;
        this.lcdWidth = width;
        this.lcdHeight = height;
        this.silk = silk;
        this.keyRow = keyRow;
        writingRow = silk > 0 ? silk : keyRow;
        source = new Rect(0, cropNativeSilk ? artwork.getHeight() * 2 / 3 : 0,
                artwork.getWidth(), artwork.getHeight());
        setWillNotDraw(false);
        setBackgroundColor(0xff344045);

        // With a dynamic writing area, the ROM draws Graffiti on the LCD.
        addKeyboard(false);
        addKeyboard(true);
        hardKey("Application 1", 8, 0, 0, keyRow, keyRow);
        hardKey("Application 2", 0, keyRow, 0, 2 * keyRow, keyRow);
        hardKey("Application 3", 9, width - 2 * keyRow, 0, width - keyRow, keyRow);
        hardKey("Application 4", 1, width - keyRow, 0, width, keyRow);
        int left = 2 * keyRow, right = width - left;
        if (fiveWay) {
            int third = (right - left) / 3;
            hardKey("Up", 4, left + third, 0, right - third, keyRow / 3);
            hardKey("Down", 5, left + third, 2 * keyRow / 3, right - third, keyRow);
            hardKey("Select", 3, left + third, keyRow / 3, right - third, 2 * keyRow / 3);
            hardKey("Left", 6, left, 0, left + third, keyRow);
            hardKey("Right", 7, right - third, 0, right, keyRow);
        } else {
            hardKey("Up", 4, left, 0, right, keyRow / 2);
            hardKey("Down", 5, left, keyRow / 2, right, keyRow);
        }
        gameKeys = new LinearLayout(host);
        gameKeys.setOrientation(LinearLayout.VERTICAL);
        gameKeys.setPadding(dp(2), dp(2), dp(2), dp(2));
        LinearLayout nav = row();
        if (fiveWay) gameKey(nav, "←", "Left", 6);
        gameKey(nav, "↑", "Up", 4);
        if (fiveWay) gameKey(nav, "OK", "Select", 3);
        gameKey(nav, "↓", "Down", 5);
        if (fiveWay) gameKey(nav, "→", "Right", 7);
        LinearLayout actions = row();
        int[] keys = {8, 0, 9, 1};
        for (int i = 0; i < keys.length; i++) {
            gameKey(actions, Integer.toString(i + 1), "Palm application button " + (i + 1), keys[i]);
        }
        gameButton(actions, "⌨", "Palm keyboard").setOnClickListener(v -> host.openKeyboard(false));
        addView(gameKeys, new LayoutParams(-1, -1));
        gameKeys.setVisibility(GONE);
    }

    private int dp(int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(host);
        gameKeys.addView(row, new LinearLayout.LayoutParams(-1, 0, 1));
        return row;
    }

    private GradientDrawable cap(int top, int bottom) {
        GradientDrawable fill = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{top, bottom});
        fill.setCornerRadius(dp(9));
        fill.setStroke(dp(1), 0xff48575a);
        return fill;
    }

    private Button gameButton(LinearLayout row, String text, String description) {
        Button button = new Button(host);
        button.setText(text);
        button.setTextSize(20);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(0xff182729);
        button.setContentDescription(description);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(0, 0, 0, 0);
        button.setStateListAnimator(null);
        StateListDrawable caps = new StateListDrawable();
        caps.addState(new int[]{android.R.attr.state_pressed}, cap(0xff74b4b1, 0xffb4d3c9));
        caps.addState(new int[]{android.R.attr.state_focused}, cap(0xffd2ece3, 0xff8bbcb7));
        caps.addState(new int[0], cap(0xffd1d8d4, 0xff99a7a4));
        button.setBackground(caps);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -1, 1);
        params.setMargins(dp(1), dp(1), dp(1), dp(1));
        row.addView(button, params);
        return button;
    }

    private void gameKey(LinearLayout row, String text, String description, int key) {
        bindKey(gameButton(row, text, description), key);
    }

    void setGameMode(boolean enabled) {
        release();
        gameMode = enabled;
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            child.setVisibility((child == gameKeys) == enabled ? VISIBLE : GONE);
        }
        requestLayout();
        invalidate();
    }

    boolean isGameMode() { return gameMode; }

    View layoutWith(FrameLayout game) {
        LinearLayout column = new LinearLayout(host) {
            @Override protected void onMeasure(int w, int h) {
                int available = MeasureSpec.getSize(h), width = MeasureSpec.getSize(w);
                int panelHeight, panelWidth, screenHeight;
                if (gameMode) {
                    panelHeight = Math.min(dp(106), available / 3);
                    panelWidth = Math.min(dp(520), width);
                    screenHeight = available - panelHeight;
                } else {
                    float scale = Math.min(width / (float) lcdWidth,
                            available / (float) (lcdHeight + writingRow + keyRow));
                    panelHeight = Math.round((writingRow + keyRow) * scale);
                    panelWidth = Math.round(lcdWidth * scale);
                    screenHeight = Math.round(lcdHeight * scale);
                }
                game.getLayoutParams().height = PalmPanel.this.getVisibility() == VISIBLE ? screenHeight : available;
                PalmPanel.this.getLayoutParams().width = panelWidth;
                PalmPanel.this.getLayoutParams().height = panelHeight;
                super.onMeasure(w, h);
            }
        };
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER);
        column.setBackgroundColor(0xff101417);
        column.addView(game, -1, -1);
        column.addView(this, -2, -2);
        return column;
    }

    private Button region(String label, int left, int top, int right, int bottom) {
        Button button = new Button(host);
        button.setStateListAnimator(null);
        button.setPadding(0, 0, 0, 0);
        button.setContentDescription(label);
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_pressed}, new ColorDrawable(0x55ffffff));
        bg.addState(new int[]{android.R.attr.state_focused}, new ColorDrawable(0x477ad8ff));
        bg.addState(new int[0], new ColorDrawable(0));
        button.setBackground(bg);
        button.setTag(new Rect(left, top, right, bottom));
        addView(button);
        return button;
    }

    private void addKeyboard(boolean numbers) {
        int left = silk == 0 ? (numbers ? lcdWidth / 2 : 0) : lcdWidth * (numbers ? 69 : 17) / 100;
        int right = silk == 0 ? left + lcdWidth / 2 : lcdWidth * (numbers ? 83 : 30) / 100;
        Button button = region(numbers ? "Numeric keyboard" : "Palm keyboard",
                left, silk == 0 ? 0 : silk * 3 / 4, right, writingRow);
        if (silk == 0) {
            button.setAllCaps(false);
            button.setText(numbers ? "123" : "abc");
            button.setTextColor(0xffd6ddda);
        }
        button.setOnClickListener(v -> host.openKeyboard(numbers));
    }

    private void hardKey(String label, int key, int left, int top, int right, int bottom) {
        Button button = region(label, left, writingRow + top, right, writingRow + bottom);
        bindKey(button, key);
    }

    private void bindKey(Button button, int key) {
        button.setOnClickListener(v -> { host.panelKey(key, true); host.panelKey(key, false); });
        button.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.setPressed(true);
                    held.put(key, true);
                    host.panelKey(key, true);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false);
                    if (held.get(key)) host.panelKey(key, false);
                    held.delete(key);
                    break;
            }
            return true;
        });
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec), h = MeasureSpec.getSize(heightSpec);
        for (int i = 0; i < getChildCount(); i++) {
            View button = getChildAt(i);
            if (button == gameKeys) continue;
            Rect bounds = (Rect) button.getTag();
            LayoutParams p = (LayoutParams) button.getLayoutParams();
            p.leftMargin = bounds.left * w / lcdWidth;
            p.topMargin = bounds.top * h / (writingRow + keyRow);
            p.width = bounds.right * w / lcdWidth - p.leftMargin;
            p.height = bounds.bottom * h / (writingRow + keyRow) - p.topMargin;
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (gameMode) return;
        int top = silk == 0 ? writingRow * getHeight() / (writingRow + keyRow) : 0;
        target.set(0, top, getWidth(), getHeight());
        canvas.drawBitmap(artwork, source, target, paint);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (gameMode) return false;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_CANCEL) { release(); return true; }
        int index = event.getActionIndex();
        if (action == MotionEvent.ACTION_DOWN) pen = event.getPointerId(index);
        index = event.findPointerIndex(pen);
        if (index < 0 || silk == 0) return false;
        if (action == MotionEvent.ACTION_UP || (action == MotionEvent.ACTION_POINTER_UP
                && index == event.getActionIndex())) {
            host.panelPen(0, 0, false);
            pen = -1;
        } else if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            int x = (int) (event.getX(index) * lcdWidth / getWidth());
            int y = (int) (event.getY(index) * (writingRow + keyRow) / getHeight());
            host.panelPen(Math.max(0, Math.min(lcdWidth - 1, x)),
                    lcdHeight + Math.max(0, Math.min(silk - 1, y)), true);
        }
        return true;
    }

    void release() {
        if (pen >= 0) host.panelPen(0, 0, false);
        pen = -1;
        for (int i = 0; i < held.size(); i++) host.panelKey(held.keyAt(i), false);
        held.clear();
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).setPressed(false);
    }
}
