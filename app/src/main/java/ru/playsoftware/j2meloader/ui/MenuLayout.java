/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.ui;

import android.app.*;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.*;
import androidx.preference.PreferenceManager;
import java.util.WeakHashMap;
import androidx.core.view.WindowCompat;
import ru.playsoftware.j2meloader.BuildConfig;
import ru.playsoftware.j2meloader.handheld.HandheldActivity;

/** Menu presentation only. Game activities keep their own orientation and viewport. */
public final class MenuLayout {
    public static final String ORIENTATION="pref_menu_orientation", MARGIN="pref_portrait_menu_margin";
    private static final WeakHashMap<Activity,Integer> defaults=new WeakHashMap<>();
    private static final WeakHashMap<View,int[]> padding=new WeakHashMap<>();
    private static final WeakHashMap<View,Boolean> fullBleed = new WeakHashMap<>();
    private MenuLayout() { }
    public static int margin(Context c) {return Math.max(0,Math.min(480,PreferenceManager.getDefaultSharedPreferences(c).getInt(MARGIN,0)));}
    public static int inset(Context c) {
        if(c.getResources().getConfiguration().orientation!=Configuration.ORIENTATION_PORTRAIT)return 0;
        android.util.DisplayMetrics m=c.getResources().getDisplayMetrics();
        return Math.max(0,Math.min(Math.round(margin(c)*m.density),m.heightPixels-Math.round(200*m.density)));
    }
    public static int orientation(String value,int fallback) {
        return "portrait".equals(value)?ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT:
            "landscape".equals(value)?ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE:fallback;
    }
    public static Intent systemFilesIntent(Context context) {
        String mode = PreferenceManager.getDefaultSharedPreferences(context).getString(ORIENTATION, "auto");
        return new Intent().setClassName(context, "io.github.eriark.abyssme.symbian.SymbianActivity")
                .putExtra(ORIENTATION, mode);
    }

    public static void applySystemFiles(Activity activity, View content) {
        // The caller owns the menu preferences. The native host runs in a separate process.
        int fallback = BuildConfig.HANDHELD_MODE ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_BEHIND;
        int requested = orientation(activity.getIntent().getStringExtra(ORIENTATION), fallback);
        if (activity.getRequestedOrientation() != requested) activity.setRequestedOrientation(requested);
        if (content != null) attach(content);
    }

    public static void apply(Activity a) {
        apply(a, a.findViewById(android.R.id.content));
    }
    public static void apply(Activity a, View content) {
        int fallback=defaults.computeIfAbsent(a,x->BuildConfig.HANDHELD_MODE?ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE:a.getRequestedOrientation());
        int selected=orientation(PreferenceManager.getDefaultSharedPreferences(a).getString(ORIENTATION,"auto"),fallback);
        if(a.getRequestedOrientation()!=selected)a.setRequestedOrientation(selected);
        if(content!=null)attach(content);
    }
    /** The backdrop fills the window. Only its children need to avoid the cutout and keyboard. */
    public static void edgeToEdge(Activity activity, ViewGroup backdrop, View... bars) {
        Window window = activity.getWindow();
        if (window.isFloating()) return;
        WindowCompat.setDecorFitsSystemWindows(window, false);
        View content = activity.findViewById(android.R.id.content);
        fullBleed.put(content, true);
        int left = backdrop.getPaddingLeft(), top = backdrop.getPaddingTop();
        int right = backdrop.getPaddingRight(), bottom = backdrop.getPaddingBottom();
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(backdrop, (v, insets) -> {
            androidx.core.graphics.Insets safe = insets.getInsets(
                    androidx.core.view.WindowInsetsCompat.Type.displayCutout()
                    | androidx.core.view.WindowInsetsCompat.Type.ime());
            v.setPadding(Math.max(left, safe.left), Math.max(top, safe.top),
                    Math.max(right, safe.right), Math.max(bottom, safe.bottom));
            return insets;
        });
        // A side notch normally intersects the list, not the toolbar or dock.
        for (View bar : bars) {
            if (bar == null || bar.getParent() != backdrop) continue;
            ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) bar.getLayoutParams();
            int start = params.leftMargin, end = params.rightMargin;
            bar.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
                int extraLeft = backdrop.getPaddingLeft() - left;
                int extraRight = backdrop.getPaddingRight() - right;
                WindowInsets insets = v.getRootWindowInsets();
                DisplayCutout cutout = insets == null ? null : insets.getDisplayCutout();
                int ml = start, mr = end;
                if (cutout != null && (extraLeft > 0 || extraRight > 0)) {
                    int[] pos = new int[2];
                    v.getLocationInWindow(pos);
                    if (clearOfBar(cutout.getBoundingRectLeft(), pos[1], v.getHeight())) ml -= extraLeft;
                    if (clearOfBar(cutout.getBoundingRectRight(), pos[1], v.getHeight())) mr -= extraRight;
                    backdrop.setClipToPadding(false);
                }
                if (params.leftMargin != ml || params.rightMargin != mr) {
                    params.leftMargin = ml;
                    params.rightMargin = mr;
                    v.setLayoutParams(params);
                }
            });
        }
        pad(content);
    }

    private static boolean clearOfBar(android.graphics.Rect cutout, int y, int height) {
        return !cutout.isEmpty() && (cutout.bottom <= y || cutout.top >= y + height);
    }

    public static void attach(View content) {
        if(!padding.containsKey(content)) {
            padding.put(content,new int[]{content.getPaddingLeft(),content.getPaddingTop(),content.getPaddingRight(),content.getPaddingBottom()});
            content.getViewTreeObserver().addOnGlobalLayoutListener(()->pad(content));
        }
        pad(content);
    }
    private static void pad(View content) {
        int[] original=padding.get(content);if(original==null)return;
        int bottom=inset(content.getContext());
        androidx.core.view.WindowInsetsCompat insets=androidx.core.view.ViewCompat.getRootWindowInsets(content);
        if(insets!=null&&insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime()))
            bottom=Math.max(0,bottom-insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime()).bottom);
        bottom+=original[3];
        int left=original[0], top=original[1], right=original[2];
        // Let the window fill the display, keeping menu controls clear of the camera.
        if (insets != null && !fullBleed.containsKey(content)
                && content.getId() == android.R.id.content && insets.getDisplayCutout() != null) {
            androidx.core.graphics.Insets safe=insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.displayCutout());
            int[] position=new int[2];
            content.getLocationInWindow(position);
            View root=content.getRootView();
            left+=Math.max(0,safe.left-position[0]);
            top+=Math.max(0,safe.top-position[1]);
            right+=Math.max(0,safe.right-(root.getWidth()-position[0]-content.getWidth()));
            bottom+=Math.max(0,safe.bottom-(root.getHeight()-position[1]-content.getHeight()));
        }
        if(content.getPaddingBottom()!=bottom || content.getPaddingLeft()!=left
                || content.getPaddingRight()!=right || content.getPaddingTop()!=top)
            content.setPadding(left,top,right,bottom);
    }
    public static void fitMapper(Window w) {
        int inset=inset(w.getContext());WindowManager.LayoutParams p=w.getAttributes();
        int height=inset==0?WindowManager.LayoutParams.MATCH_PARENT:w.getContext().getResources().getDisplayMetrics().heightPixels-inset;
        if(p.height!=height||p.gravity!=(Gravity.TOP|Gravity.CENTER_HORIZONTAL)) {
            p.gravity=Gravity.TOP|Gravity.CENTER_HORIZONTAL;p.y=0;p.width=WindowManager.LayoutParams.MATCH_PARENT;p.height=height;w.setAttributes(p);
        }
    }
    public static void watchDialog(Dialog dialog) {
        Window window=dialog.getWindow();if(window==null)return;
        Immersive.install(window);
        View decor=window.getDecorView();
        final int[] original={Integer.MIN_VALUE,0,0,0};
        decor.getViewTreeObserver().addOnGlobalLayoutListener(()->{
            WindowManager.LayoutParams p=window.getAttributes();
            if(original[0]==Integer.MIN_VALUE){original[0]=p.height;original[1]=p.gravity;original[2]=p.y;}
            original[3]=Math.max(original[3],decor.getHeight());
            int inset=inset(dialog.getContext());
            int height=original[0],gravity=original[1],y=original[2];
            if(inset>0){
                int max=Math.max(1,dialog.getContext().getResources().getDisplayMetrics().heightPixels-inset-Math.round(24*dialog.getContext().getResources().getDisplayMetrics().density));
                if(height>max||height==WindowManager.LayoutParams.MATCH_PARENT||original[3]>max)height=max;
                gravity=Gravity.CENTER;y=-inset/2;
            }
            if(p.height!=height||p.gravity!=gravity||p.y!=y){p.height=height;p.gravity=gravity;p.y=y;window.setAttributes(p);}
        });
    }
    private static boolean gameArea(Activity a) {
        return a instanceof GameAreaActivity || a instanceof HandheldActivity
                || a instanceof javax.microedition.shell.MicroActivity
                || a.getClass().getName().endsWith("MophunGameActivity");
    }

    private static boolean menu(Activity a) {
        String n = a.getClass().getName();
        // Symbian hosts both system files and gameplay and handles its own insets.
        return !gameArea(a) && !n.endsWith("SymbianActivity")
                && !n.endsWith("GameRestartActivity") && !n.endsWith("CompatibilityTestActivity");
    }
    public static void install(Application app) {
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            public void onActivityCreated(Activity a,Bundle b){if(menu(a))apply(a);}
            @Override public void onActivityPostCreated(Activity a, Bundle state) {
                // Allow the game surface, touch layers and calibration preview to share
                // the whole window. Cutout mode alone still lets DecorView inset them.
                if (gameArea(a)) WindowCompat.setDecorFitsSystemWindows(a.getWindow(), false);
                Immersive.install(a.getWindow());
            }
            public void onActivityResumed(Activity a){
                if(menu(a))apply(a);
                Immersive.hide(a.getWindow());
            }
            public void onActivityStarted(Activity a){}
            public void onActivityPaused(Activity a){}
            public void onActivityStopped(Activity a){}
            public void onActivitySaveInstanceState(Activity a,Bundle b){}
            public void onActivityDestroyed(Activity a){defaults.remove(a);}
        });
    }
}
