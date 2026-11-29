package ru.playsoftware.j2meloader.input;

import androidx.test.platform.app.InstrumentationRegistry;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import ru.playsoftware.j2meloader.config.ProfileModel;
import static org.junit.Assert.*;

public class CompactToolbarTest {
    @Test public void keypadSendsAllTwelveKeysAndRestoresTheSavedLayout() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            ProfileModel profile = new ProfileModel();
            profile.touchLayout = TouchDeck.PHONE;
            List<Integer> events = new ArrayList<>();
            TouchDeck deck = new TouchDeck(profile, 1, new TouchDeck.Sink() {
                public void press(int code) { events.add(code); }
                public void release(int code) { events.add(-code); }
                public void repeat(int code) {}
                public void feedback() {}
                public void invalidate() {}
            });
            deck.attachCompactBar();
            assertFalse(deck.compactMode());
            for (int[] size : new int[][]{{320, 480}, {480, 320}}) {
                int w = size[0], h = size[1];
                profile.compactGameBar = true;
                deck.layout(w, h);
                assertFalse(deck.compactKeypadOpen());
                float closed = deck.gameArea(w, h).height();
                deck.setCompactKeypad(true);
                if (w < h) assertTrue(deck.gameArea(w, h).height() < closed);
                for (char digit : "0123456789*#".toCharArray()) {
                    TouchDeck.Key key = deck.getKeys().stream()
                            .filter(k -> k.label.equals(String.valueOf(digit))).findFirst().get();
                    float x = key.bounds.centerX(), y = key.bounds.centerY();
                    assertTrue(x >= 0 && x < w && y >= 0 && y < h);
                    events.clear();
                    deck.down(0, x, y);
                    deck.up(0);
                    assertEquals(Arrays.asList((int) digit, -(int) digit), events);
                }
                profile.compactGameBar = false;
                deck.layout(w, h);
                assertEquals(Integer.valueOf(TouchDeck.PHONE), profile.touchLayout);
                assertFalse(deck.compactKeypadOpen());
            }
        });
    }
}
