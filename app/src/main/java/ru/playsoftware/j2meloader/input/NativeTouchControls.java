package ru.playsoftware.j2meloader.input;

import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.MotionEvent;
import ru.playsoftware.j2meloader.config.ProfileModel;
import ru.playsoftware.j2meloader.input.ControllerInput;
import ru.playsoftware.j2meloader.input.TouchDeck;

/** Phone/gamepad touch routing, independent of the physical controller mapper. */
public final class NativeTouchControls {
    public final TouchDeck deck;
    private final Runnable gameTap;
    private final float slop;
    private int width, height;
    private int tapPointer = -1;
    private float downX, downY;

    public NativeTouchControls(ProfileModel profile, float density, float slop,
                        ControllerInput.Sink input, Runnable invalidate, Runnable gameTap, Runnable feedback) {
        this.gameTap = gameTap;
        this.slop = slop;
        deck = new TouchDeck(profile, density, new TouchDeck.Sink() {
            public void press(int key) { input.press(key); }
            public void release(int key) { input.release(key); }
            public void repeat(int key) { input.repeat(key); }
            public void feedback() { feedback.run(); }
            public void invalidate() { invalidate.run(); }
        });
    }

    public void layout(int width, int height) {
        cancel();
        deck.layout(width, height);
        this.width = width;
        this.height = height;
    }

    public RectF gameArea() { return deck.gameArea(width, height); }
    public void draw(Canvas canvas) { deck.draw(canvas); }
    public void cancel() { tapPointer = -1; deck.cancel(); }

    private void finishGesture() {
        tapPointer = -1;
        deck.finishGesture();
    }

    public boolean touch(MotionEvent event) {
        int index = event.getActionIndex(), id = event.getPointerId(index);
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                finishGesture();
                downX = event.getX(); downY = event.getY();
                if (!deck.down(id, downX, downY) && gameArea().contains(downX, downY)) tapPointer = id;
                break;
            case MotionEvent.ACTION_POINTER_DOWN:
                tapPointer = -1;
                deck.down(id, event.getX(index), event.getY(index));
                break;
            case MotionEvent.ACTION_MOVE:
                for (int p = 0; p < event.getPointerCount(); p++) {
                    if (deck.isDialPointer(event.getPointerId(p)))
                        for (int h = 0; h < event.getHistorySize(); h++)
                            deck.move(event.getPointerId(p),event.getHistoricalX(p,h),event.getHistoricalY(p,h));
                    deck.move(event.getPointerId(p), event.getX(p), event.getY(p));
                    if (event.getPointerId(p) == tapPointer &&
                            Math.hypot(event.getX(p) - downX, event.getY(p) - downY) > slop) tapPointer = -1;
                }
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if (deck.isDialPointer(id)) deck.move(id,event.getX(index),event.getY(index));
                deck.up(id);
                tapPointer = -1;
                break;
            case MotionEvent.ACTION_UP:
                if (deck.isDialPointer(id)) deck.move(id,event.getX(index),event.getY(index));
                deck.up(id);
                boolean click = tapPointer == id && gameArea().contains(event.getX(), event.getY()) &&
                        Math.hypot(event.getX() - downX, event.getY() - downY) <= slop;
                finishGesture();
                if (click) gameTap.run();
                break;
            case MotionEvent.ACTION_CANCEL:
                cancel();
                break;
        }
        return true;
    }
}
