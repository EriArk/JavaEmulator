// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.input;

import android.content.Context;
import android.graphics.RectF;
import android.view.View;
import android.widget.FrameLayout;
import javax.microedition.lcdui.overlay.FpsCounter;
import ru.playsoftware.j2meloader.config.ProfileModel;

/** Shared by the instrumentation suite and the private Android board probe. */
public final class CounterMargins {
    private CounterMargins() {}

    public static void check(Context context) {
        ProfileModel profile = new ProfileModel();
        TouchDeck deck = new TouchDeck(profile, 1, new TouchDeck.Sink() {
            public void press(int key) {}
            public void release(int key) {}
            public void repeat(int key) {}
            public void feedback() {}
            public void invalidate() {}
        });
        deck.layout(720, 720);
        FrameLayout root = new FrameLayout(context);
        root.setPadding(24, 0, 20, 0);
        View screen = new View(context);
        root.addView(screen);
        FpsCounter counter = new FpsCounter(root, () -> 0L);
        counter.setPadding(10, 0, 10, 0);
        counter.setVisibility(View.VISIBLE);
        GameChrome chrome = new GameChrome(root, profile);
        View shortcut = new View(context);
        shortcut.setVisibility(View.GONE);
        root.addView(shortcut);
        root.layout(0, 0, 720, 720);
        screen.layout(24, 0, 700, 720);
        counter.layout(310, 10, 410, 46);
        shortcut.layout(32, 12, 70, 64);
        chrome.render();

        RectF image = new RectF(140, 16, 532, 408);
        // Content starts 24 px into the root. Both sides have room.
        chrome.positionCounter(counter, screen, image, deck);
        expect(counter, 34);
        shortcut.setVisibility(View.VISIBLE);
        chrome.positionCounter(counter, screen, image, deck);
        expect(counter, 590);
        // A user button occupies the right margin in screen coordinates.
        // Occupy the lower gap as well, so neither fallback can fit.
        TouchDeck.Key key = deck.getKeys().get(0);
        TouchDeck.Key middle = deck.getKeys().get(1);
        middle.bounds.set(290, 415, 360, 455);
        key.bounds.set(550, 5, 570, 40);
        chrome.positionCounter(counter, screen, image, deck);
        expect(counter, 310);
        shortcut.setVisibility(View.GONE);
        chrome.positionCounter(counter, screen, image, deck);
        expect(counter, 34);

        // Rotation can leave the middle clear above the picture.
        image.offset(0, 48);
        chrome.positionCounter(counter, screen, image, deck);
        expect(counter, 310);
        // A longer counter must fit in full. A stretched frame has no spare width.
        counter.layout(215, 10, 505, 46);
        image.offset(0, -48);
        chrome.positionCounter(counter, screen, image, deck);
        expect(counter, 215);
        counter.layout(310, 10, 410, 46);
        image.set(0, 0, 676, 720);
        chrome.positionCounter(counter, screen, image, deck);
        expect(counter, 310);

        // Wide Thumby LCD. The gap starts just after the last fractional picture pixel.
        for (TouchDeck.Key button : deck.getKeys()) button.bounds.setEmpty();
        image.set(0, 16, 676, 402.5f);
        chrome.positionCounter(counter, screen, image, deck);
        expect(counter, 310, 413);
        middle.bounds.set(290, 440, 360, 470);
        chrome.positionCounter(counter, screen, image, deck);
        expect(counter, 310);
        middle.bounds.setEmpty();
        shortcut.layout(390, 435, 440, 460);
        shortcut.setVisibility(View.VISIBLE);
        chrome.positionCounter(counter, screen, image, deck);
        expect(counter, 310);
        shortcut.setVisibility(View.GONE);
        screen.layout(24, 0, 700, 448);
        chrome.positionCounter(counter, screen, image, deck);
        expect(counter, 310);
        screen.layout(24, 0, 700, 720);
        chrome.positionCounter(counter, screen, image, deck);
        expect(counter, 310, 413);
        image.offset(0, 80);
        chrome.positionCounter(counter, screen, image, deck);
        expect(counter, 310);

        // A 3:4 display filling a square handheld has narrow margins. Keep
        // the text intact and let the view break at the space before FPS.
        counter.setText("23 FPS");
        int unbounded = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        counter.measure(unbounded, unbounded);
        int row = counter.getMeasuredWidth();
        int column = 20 + (int) Math.ceil(counter.getPaint().measureText("FPS"));
        int side = column + 20;
        image.set(side, 0, 676 - side, 720);
        position(chrome, counter, screen, deck, image, unbounded);
        position(chrome, counter, screen, deck, image, unbounded);
        expect(counter, 34);
        if (counter.getLineCount() != 2 || counter.getWidth() > column || !"23 FPS".contentEquals(counter.getText()))
            throw new AssertionError("FPS must fit on two lines in the side margin");
        // The second row must clear controls, including on a subsequent draw.
        shortcut.layout(36, counter.getBottom() - 5, 52, counter.getBottom() + 12);
        shortcut.setVisibility(View.VISIBLE);
        position(chrome, counter, screen, deck, image, unbounded);
        expect(counter, 700 - 10 - column);
        shortcut.setVisibility(View.GONE);
        image.set(row + 22, 0, 676 - side, 720);
        position(chrome, counter, screen, deck, image, unbounded);
        position(chrome, counter, screen, deck, image, unbounded);
        expect(counter, 34);
        if (counter.getLineCount() != 1 || counter.getWidth() != row)
            throw new AssertionError("FPS did not return to one line after resizing");

        // Movie and source labels have their own units. Never force them into a column.
        counter.setText("23 display FPS · SWF 15");
        image.set(side, 0, 676 - side, 720);
        position(chrome, counter, screen, deck, image, unbounded);
        expect(counter, counter.getLeft());
        if (counter.getLineCount() != 1) throw new AssertionError("Unexpected movie rate wrap");
    }

    private static void position(GameChrome chrome, FpsCounter counter, View screen,
                                 TouchDeck deck, RectF image, int spec) {
        counter.measure(spec, spec);
        int left = (720 - counter.getMeasuredWidth()) / 2;
        counter.layout(left, 10, left + counter.getMeasuredWidth(), 10 + counter.getMeasuredHeight());
        chrome.positionCounter(counter, screen, image, deck);
    }

    private static void expect(View counter, int left) {
        expect(counter, left, 10);
    }

    private static void expect(View counter, int left, int top) {
        if (counter.getX() != left || counter.getY() != top)
            throw new AssertionError("Expected " + left + "," + top + " but got " + counter.getX() + "," + counter.getY());
    }
}
