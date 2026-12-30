/*
 * Copyright 2019 Yury Kharchenko
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package javax.microedition.lcdui.overlay;

import android.graphics.Color;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.function.LongSupplier;

/** Samples a producer's monotonic presentation count; generated frames are excluded. */
public final class FpsCounter extends TextView implements Runnable {
    private final LongSupplier frames;
    private boolean enabled;
    private String value = "…";
    private String suffix = " FPS";
    private String movieRate;
    private long previousFrames, previousTime;

    public FpsCounter(FrameLayout root, LongSupplier frames) {
        super(root.getContext());
        this.frames = frames;
        float density = getResources().getDisplayMetrics().density;
        int pad = Math.round(5 * density);
        setPadding(pad, 0, pad, 0);
        setTextSize(13);
        setTextColor(Color.WHITE);
        setBackgroundColor(0xb0000000);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        setVisibility(GONE);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        params.topMargin = pad;
        root.addView(this, params);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(this, (view, insets) -> {
            int top = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars()
                    | androidx.core.view.WindowInsetsCompat.Type.displayCutout()).top;
            int[] origin = new int[2];
            root.getLocationInWindow(origin);
            int margin = pad + Math.max(0, top - origin[1] - root.getPaddingTop());
            if (params.topMargin != margin) {
                params.topMargin = margin;
                setLayoutParams(params);
            }
            return insets;
        });
    }

    public void active(boolean enabled) {
        active(enabled, false);
    }

    public void active(boolean enabled, boolean interpolation) {
        this.enabled = enabled;
        String next = interpolation ? " " + getResources().getString(ru.playsoftware.j2meloader.R.string.game_source_fps) : " FPS";
        boolean changed = !suffix.equals(next);
        suffix = next;
        updateVisibility(hasWindowFocus());
        if (changed && getVisibility() == VISIBLE) setText(value + unit());
    }

    private void updateVisibility(boolean focused) {
        boolean show = enabled && focused && isAttachedToWindow();
        if (show == (getVisibility() == VISIBLE)) return;
        setVisibility(show ? VISIBLE : GONE);
        removeCallbacks(this);
        if (show) begin();
    }

    public void setMovieRate(String rate) {
        movieRate = rate;
        if (getVisibility() == VISIBLE) setText(value + unit());
    }

    private String unit() {
        return movieRate == null ? suffix : " display FPS · SWF " + movieRate;
    }

    private void begin() {
        previousFrames = frames.getAsLong();
        previousTime = SystemClock.elapsedRealtime();
        value = "…";
        setText(value + unit());
        postDelayed(this, 1000);
    }

    @Override public void run() {
        if (!isAttachedToWindow() || getVisibility() != VISIBLE) return;
        // A producer may hold a lock. Timestamp the returned count just as in begin().
        long count = frames.getAsLong();
        long now = SystemClock.elapsedRealtime();
        long delta = count - previousFrames;
        value = delta >= 0 && now > previousTime
                ? Long.toString(Math.round(delta * 1000.0 / (now - previousTime))) : "…";
        setText(value + unit());
        previousTime = now;
        previousFrames = count;
        postDelayed(this, 1000);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateVisibility(hasWindowFocus());
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        updateVisibility(focused);
    }

    @Override protected void onDetachedFromWindow() {
        updateVisibility(false);
        super.onDetachedFromWindow();
    }
}
