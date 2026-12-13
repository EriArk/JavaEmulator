/* SPDX-License-Identifier: GPL-3.0-only */
package ru.playsoftware.j2meloader.input;

import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.FrameLayout;
import android.widget.SeekBar;
import android.widget.Spinner;

import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import java.util.HashMap;
import java.util.concurrent.atomic.AtomicInteger;
import ru.playsoftware.j2meloader.MainActivity;
import ru.playsoftware.j2meloader.R;
import ru.playsoftware.j2meloader.config.ProfileModel;
import static org.junit.Assert.*;

public class MenuPolishTest {
    private static <T extends View> T find(View view, Class<T> type, String description) {
        if (type.isInstance(view) && (description == null || description.contentEquals(
                String.valueOf(view.getContentDescription())))) return type.cast(view);
        if (view instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) view;
            for (int i = 0; i < parent.getChildCount(); i++) {
                T match = find(parent.getChildAt(i), type, description);
                if (match != null) return match;
            }
        }
        return null;
    }

    private static void touch(View board, int phase, float x, float y) {
        long time = SystemClock.uptimeMillis();
        MotionEvent event = MotionEvent.obtain(time, time, phase, x, y, 0);
        try { assertTrue(board.dispatchTouchEvent(event)); }
        finally { event.recycle(); }
    }

    private static void layout(View root, int width, int height) {
        float d = root.getResources().getDisplayMetrics().density;
        root.measure(View.MeasureSpec.makeMeasureSpec(Math.round(width*d), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(Math.round(height*d), View.MeasureSpec.EXACTLY));
        root.layout(0, 0, root.getMeasuredWidth(), root.getMeasuredHeight());
    }

    @Test public void dragDpadZoneSaveReopenAndCancelUnbind() {
        Instrumentation i = InstrumentationRegistry.getInstrumentation();
        MainActivity host = (MainActivity)i.startActivitySync(new Intent(i.getTargetContext(),
                MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Bitmap frame = Bitmap.createBitmap(480, 320, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(frame);
        canvas.drawColor(0xff112332);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(0xff285064);
        for (int x = 0; x < 480; x += 32) canvas.drawLine(x,0,x,320,paint);
        for (int y = 0; y < 320; y += 32) canvas.drawLine(0,y,480,y,paint);
        canvas.drawCircle(120, 200, 64, paint);
        canvas.drawCircle(390, 200, 30, paint);
        ProfileModel draft = new ProfileModel();
        draft.controllerTouchZones = new HashMap<>();
        draft.controllerTouchZones.put(19, new float[]{.3f,.6f,.2f});
        draft.controllerTouchZones.put(96, new float[]{.8125f,.625f,.2f});
        draft.controllerTouchZones.put(97, new float[]{.88f,.625f,.2f});
        draft.controllerTouchZones.put(99, new float[]{.8125f,.5f,.2f});
        AtomicInteger saves = new AtomicInteger();
        String screen = host.getString(R.string.zone_game_screen);
        try {
            for (int pass = 0; pass < 2; pass++) {
                i.runOnMainSync(() -> TouchZoneEditor.show(host, draft, frame, saves::incrementAndGet));
                i.waitForIdleSync();
                int iteration = pass;
                FrameLayout[] content = new FrameLayout[1];
                i.runOnMainSync(() -> {
                    View window = WindowInspector.getGlobalWindowViews().stream()
                            .filter(v -> find(v, View.class, screen) != null).findFirst().get();
                    FrameLayout root = content[0] = window.findViewById(android.R.id.content);
                    Spinner source = find(root, Spinner.class, null);
                    String stick = host.getString(R.string.zone_dpad_stick);
                    if (iteration == 0) {
                        for (int n=0; n<source.getCount(); n++) {
                            if (stick.equals(source.getItemAtPosition(n))) source.setSelection(n, false);
                        }
                    }
                });
                LocalizedMenuTest.waitForFrame(i, content[0]);
                i.runOnMainSync(() -> {
                    FrameLayout root = content[0];
                    Spinner source = find(root, Spinner.class, null);
                    String label = host.getString(R.string.zone_dpad_stick);
                    if (iteration == 1 && ru.playsoftware.j2meloader.ui.ModernPopup.forContext(host) != null)
                        label += "  ·  25%  63%";
                    assertEquals(label, source.getSelectedItem());
                    java.util.ArrayList<View> hints = new java.util.ArrayList<>();
                    root.findViewsWithText(hints, host.getString(R.string.zone_dpad_hint), View.FIND_VIEWS_WITH_TEXT);
                    assertFalse(hints.isEmpty());
                    View board = find(root, View.class, screen);
                    if (iteration == 0) {
                        for (int[] size : new int[][]{{320,540},{440,440},{600,300}}) {
                            View panel = root.getChildAt(0);
                            layout(panel,size[0],size[1]);
                            assertTrue(board.getWidth() > 0 && board.getHeight() > 0);
                            LocalizedMenuTest.capture(panel, "neighbours-" + size[0]);
                            float scale = Math.min(board.getWidth()/480f, board.getHeight()/320f);
                            float x = board.getWidth()/2f - 120*scale;
                            float y = board.getHeight()/2f + 40*scale;
                            touch(board, MotionEvent.ACTION_DOWN, x, y);
                            touch(board, MotionEvent.ACTION_MOVE, x + 64*scale, y);
                            touch(board, MotionEvent.ACTION_UP, x + 64*scale, y);
                            LocalizedMenuTest.capture(panel, "zones-" + size[0]);
                        }
                        assertFalse(draft.controllerTouchZones.containsKey(ControllerZones.DPAD_STICK));
                        root.findViewById(android.R.id.button1).performClick();
                    } else {
                        java.util.ArrayList<View> matches = new java.util.ArrayList<>();
                        root.findViewsWithText(matches, host.getString(R.string.zone_remove), View.FIND_VIEWS_WITH_TEXT);
                        assertTrue(matches.get(0).performClick());
                        root.findViewById(android.R.id.button2).performClick();
                    }
                });
                i.waitForIdleSync();
                assertEquals(1, saves.get());
                assertTrue(draft.controllerTouchZones.containsKey(19));
                assertArrayEquals(new float[]{.25f,.625f,.2f},
                        draft.controllerTouchZones.get(ControllerZones.DPAD_STICK), .002f);
            }
        } finally { i.runOnMainSync(host::finish); }
    }

    @Test public void controllerAOnSliderDoesNotActivateFirstAction() {
        Instrumentation i = InstrumentationRegistry.getInstrumentation();
        MainActivity host = (MainActivity)i.startActivitySync(new Intent(i.getTargetContext(),
                MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        AtomicInteger clicks = new AtomicInteger();
        GameMenuDialog[] dialog = new GameMenuDialog[1];
        try {
            i.runOnMainSync(() -> {
                GameMenuDialog menu = dialog[0] = new GameMenuDialog(host, "Test");
                menu.useEdgePanel();
                menu.show();
                menu.page("Display");
                menu.action("Reset", 0, clicks::incrementAndGet);
                menu.percentage("Size",75,10, ignored -> {});
                menu.choice("Position",new String[]{"Center","Top"},0,ignored -> {});
            });
            i.waitForIdleSync();
            i.runOnMainSync(() -> {
                GameMenuDialog menu = dialog[0];
                View panel = menu.findViewById(android.R.id.content);
                SeekBar seek = find(panel,SeekBar.class,null);
                assertTrue(seek.requestFocusFromTouch());
                menu.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_A));
                menu.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_A));
                assertEquals(0, clicks.get());
                menu.page("More");
                menu.page("Display");
                menu.action("Reset",0,clicks::incrementAndGet);
                menu.percentage("Size",75,10,ignored -> {});
            });
            LocalizedMenuTest.waitForFrame(i, dialog[0].getWindow().getDecorView());
            i.runOnMainSync(() -> assertTrue(dialog[0].getCurrentFocus() instanceof SeekBar));
        } finally {
            i.runOnMainSync(() -> { if (dialog[0] != null) dialog[0].dismiss(); host.finish(); });
        }
    }
}
