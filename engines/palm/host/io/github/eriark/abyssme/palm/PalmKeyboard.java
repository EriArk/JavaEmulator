// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.palm;

import android.app.Activity;
import android.text.Editable;
import android.text.InputType;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;

import java.nio.charset.Charset;
import java.util.function.IntConsumer;

/** Receives committed IME text without placing an Android editor over the Palm field. */
final class PalmKeyboard extends View {
    private static final Charset PALM_LATIN = Charset.forName("windows-1252");
    private final IntConsumer key;
    private boolean pendingShow;

    PalmKeyboard(Activity activity, IntConsumer key) {
        super(activity);
        this.key = key;
        setFocusableInTouchMode(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        ViewGroup content = activity.findViewById(android.R.id.content);
        content.addView(this, 1, 1);
    }

    private boolean numeric;

    void open(boolean numbers) {
        numeric = numbers;
        pendingShow = true;
        requestFocus();
        getContext().getSystemService(InputMethodManager.class).restartInput(this);
        post(this::showWhenFocused);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && pendingShow) post(this::showWhenFocused);
    }

    private void showWhenFocused() {
        if (!pendingShow || !hasWindowFocus() || !hasFocus()) return;
        pendingShow = false;
        if (android.os.Build.VERSION.SDK_INT >= 30 && getWindowInsetsController() != null)
            getWindowInsetsController().show(android.view.WindowInsets.Type.ime());
        else getContext().getSystemService(InputMethodManager.class).showSoftInput(this, 0);
    }

    private void type(CharSequence text) {
        byte[] bytes = text.toString().replace("\r\n", "\n").replace('\r', '\n').getBytes(PALM_LATIN);
        for (byte value : bytes) key.accept(value & 255);
    }

    boolean hardware(KeyEvent event) {
        InputDevice device = event.getDevice();
        if (device == null || device.getKeyboardType() != InputDevice.KEYBOARD_TYPE_ALPHABETIC
                || event.isFromSource(InputDevice.SOURCE_GAMEPAD)
                || event.isCtrlPressed() || event.isMetaPressed()) return false;
        if (event.getAction() == KeyEvent.ACTION_MULTIPLE && event.getCharacters() != null) {
            type(event.getCharacters());
            return true;
        }
        int character;
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_DEL: character = 8; break;
            case KeyEvent.KEYCODE_FORWARD_DEL: character = 127; break;
            case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER: character = 10; break;
            case KeyEvent.KEYCODE_TAB: character = 9; break;
            default:
                character = event.getUnicodeChar();
                if (character < 32 || !Character.isValidCodePoint(character)) return false;
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN) type(new String(Character.toChars(character)));
        return true;
    }

    @Override public boolean onCheckIsTextEditor() { return true; }

    @Override public InputConnection onCreateInputConnection(EditorInfo info) {
        info.inputType = numeric ? InputType.TYPE_CLASS_NUMBER
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE;
        info.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_ACTION_NONE;
        return new BaseInputConnection(this, true) {
            @Override public boolean commitText(CharSequence text, int position) {
                getEditable().clear();
                type(text);
                return true;
            }
            @Override public boolean finishComposingText() {
                Editable buffer = getEditable();
                type(buffer);
                buffer.clear();
                return super.finishComposingText();
            }
            @Override public boolean deleteSurroundingText(int before, int after) {
                if (getEditable().length() != 0) return super.deleteSurroundingText(before, after);
                for (int i = 0; i < before; i++) key.accept(8);
                for (int i = 0; i < after; i++) key.accept(127);
                return true;
            }
            @Override public boolean sendKeyEvent(KeyEvent event) {
                return hardware(event) || super.sendKeyEvent(event);
            }
        };
    }
}
