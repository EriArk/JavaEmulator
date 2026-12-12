// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;
import androidx.core.graphics.ColorUtils;
import androidx.preference.PreferenceManager;
import java.util.Random;
import ru.playsoftware.j2meloader.R;

/** Drawn behind the native controls and transparent Museum pages in menu windows only. */
public final class MenuBackdrop extends Drawable {
    public static final String KEY = "pref_menu_background";
    public static final String INTENSITY = "pref_menu_background_intensity";
    private static final int DEFAULT_INTENSITY = 50;
    private int intensity;
    private final String pattern;
    private final int base, tint, secondary;
    private final float density;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Random random = new Random();
    private final Runnable tick = this::invalidateSelf;
    private Shader glow, haze;

    public static void apply(View view) {
        Context context = view.getContext();
        android.content.SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        view.setBackground(new MenuBackdrop(context, prefs.getString(KEY, "space"),
                prefs.getInt(INTENSITY, DEFAULT_INTENSITY)));
    }

    MenuBackdrop(Context context, String choice, int strength) {
        intensity = clamp(strength);
        pattern = choice;
        density = context.getResources().getDisplayMetrics().density;
        base = AppPalette.color(context, R.color.background);
        int accent = AppPalette.color(context, R.color.accent);
        boolean dark = ColorUtils.calculateLuminance(base) < .4;
        tint = ColorUtils.blendARGB(accent, dark ? Color.WHITE : Color.BLACK, .28f);
        android.util.TypedValue hue = new android.util.TypedValue();
        secondary = context.getTheme().resolveAttribute(R.attr.abyss_haze, hue, true)
                ? hue.data : dark ? 0xff56d9db : 0xff176997;
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(100, value));
    }

    public void setIntensity(int value) {
        if (intensity == clamp(value)) return;
        intensity = clamp(value);
        if (intensity == 0) unscheduleSelf(tick);
        updateGradients(getBounds());
        invalidateSelf();
    }

    // Midpoint reproduces the original artwork. The palette itself stays opaque.
    private int opacity(int alpha) {
        return Math.min(255, Math.round(alpha * intensity / (float) DEFAULT_INTENSITY));
    }

    @Override protected void onBoundsChange(Rect bounds) {
        updateGradients(bounds);
    }

    private void updateGradients(Rect bounds) {
        if (intensity == 0 || !("mist".equals(pattern) || "space".equals(pattern))) return;
        float w = bounds.width() / density, h = bounds.height() / density;
        if (w <= 0 || h <= 0) return;
        boolean mist = "mist".equals(pattern);
        float radius = Math.max(w,h);
        int edge = ColorUtils.setAlphaComponent(tint, opacity(mist ? 60 : 35));
        glow = new RadialGradient(w*.08f, h*.12f, radius*(mist ? .74f : .46f),
                edge, edge & 0xffffff, Shader.TileMode.CLAMP);
        int blue = ColorUtils.setAlphaComponent(secondary, opacity(mist ? 49 : 29));
        haze = new RadialGradient(w*.95f, h*.9f, radius*.55f,
                blue, blue & 0xffffff, Shader.TileMode.CLAMP);
    }

    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        canvas.save();
        canvas.translate(bounds.left, bounds.top);
        canvas.scale(density, density);
        float w = bounds.width()/density, h = bounds.height()/density;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(base);
        canvas.drawRect(0,0,w,h,paint);
        if (intensity == 0 || "solid".equals(pattern)) {
            canvas.restore();
            return;
        }
        random.setSeed(7281);
        switch (pattern) {
            case "space":
            case "mist":
                paint.setShader(glow);
                canvas.drawRect(0,0,w,h,paint);
                paint.setShader(haze);
                canvas.drawRect(0,0,w,h,paint);
                paint.setShader(null);
                if ("space".equals(pattern)) particles(canvas,w,h,false);
                break;
            case "rain": particles(canvas,w,h,true); break;
            case "phones": phones(canvas,w,h); break;
            case "aurora":
            case "waves": waves(canvas,w,h,"aurora".equals(pattern)); break;
        }
        canvas.restore();
    }

    private void particles(Canvas canvas, float w, float h, boolean rain) {
        boolean animate = rain && ValueAnimator.areAnimatorsEnabled();
        float time = animate ? (SystemClock.uptimeMillis() % 120000) / 120000f : 0;
        for (int i=0; i<w*h/1550; i++) {
            float x = w * random.nextFloat();
            float y = (random.nextFloat() + time * (3 + i%6)) % 1 * h;
            float r = .4f + random.nextFloat() * (rain ? 1.12f : .74f);
            paint.setColor(i%4 == 0 ? secondary : tint);
            paint.setAlpha(opacity(40 + random.nextInt(92)));
            canvas.drawCircle(x,y,r,paint);
            if (i%13 == 0) {
                paint.setAlpha(opacity(22));
                canvas.drawCircle(x,y,r*3,paint);
            }
        }
        if (animate && isVisible()) scheduleSelf(tick, SystemClock.uptimeMillis()+40);
    }

    private void phones(Canvas canvas,float w,float h) {
        paint.setColor(tint);
        paint.setAlpha(opacity(32));
        paint.setStrokeWidth(1.2f);
        paint.setStyle(Paint.Style.STROKE);
        for (int row=0; row*76<h+20; row++) {
            for (int col=0; col*85<w+20; col++) {
                canvas.save();
                canvas.translate(18 + col*85 + (row%2)*42, 26 + row*76);
                canvas.rotate((row+col)%2 == 0 ? -22 : 18);
                canvas.drawRoundRect(-8,-15,8,15,4,4,paint);
                if ((row+col)%3 == 0) {
                    canvas.drawRoundRect(-6,-12,6,9,1,1,paint);
                    canvas.drawPoint(0,12,paint);
                } else {
                    canvas.drawLine(-5,-19,-5,-15,paint);
                    canvas.drawRoundRect(-5,-11,5,-1,1,1,paint);
                    for(int y=3;y<=11;y+=4) for(int x=-4;x<=4;x+=4) canvas.drawLine(x-0.6f,y,x+0.6f,y,paint);
                }
                canvas.restore();
            }
        }
    }

    private void waves(Canvas canvas,float w,float h,boolean aurora) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(aurora ? 8 : 1);
        int count = aurora ? 54 : 18;
        for(int i=0;i<count;i++) {
            float f = i/(float)count;
            int color = ColorUtils.blendARGB(secondary,tint,f);
            paint.setColor(color);
            paint.setAlpha(opacity(aurora ? (int)(14*Math.sin(f*Math.PI)) : 36));
            path.rewind();
            path.moveTo(-5,h*(.50f+f*.42f));
            path.cubicTo(w*.25f,h*(.1f+f*.8f),w*.58f,h*(1.03f-f*.24f),w+5,h*(.08f+f*.31f));
            canvas.drawPath(path,paint);
        }
    }

    @Override public void setAlpha(int alpha) { }
    @Override public void setColorFilter(ColorFilter filter) { }
    @Override public int getOpacity() { return PixelFormat.OPAQUE; }
}
