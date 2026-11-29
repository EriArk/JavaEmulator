// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.gp2x;

import android.view.InputDevice;
import android.view.KeyEvent;
import ru.playsoftware.j2meloader.input.ControllerInput;
import static javax.microedition.lcdui.Canvas.*;
import static ru.playsoftware.j2meloader.input.PlatformControls.APP1;

final class LinuxPhoneKeys implements ControllerInput.Sink {
    interface Sender { void send(int key, boolean down); }
    private final Sender sender;
    LinuxPhoneKeys(Sender sender) { this.sender = sender; }
    @Override public void press(int key) { sender.send(symbol(key),true); }
    @Override public void release(int key) { sender.send(symbol(key),false); }
    @Override public void repeat(int key) {}
    private static int symbol(int key) {
        switch (key) {
            case KEY_UP: return 273;
            case KEY_DOWN: return 274;
            case KEY_RIGHT: return 275;
            case KEY_LEFT: return 276;
            case KEY_FIRE: return 13;
            case APP1: return 271;
            case KEY_SOFT_RIGHT: return 27;
            case KEY_SOFT_LEFT: return 306;
            case '*': return 304;
            case '#': return 308;
            default: return key;
        }
    }
    static boolean physical(KeyEvent e, Sender sender) {
        InputDevice device=e.getDevice();
        if (device==null || device.getKeyboardType()!=InputDevice.KEYBOARD_TYPE_ALPHABETIC ||
                e.isFromSource(InputDevice.SOURCE_GAMEPAD)) return false;
        int key=e.getKeyCode();
        int sym=e.getUnicodeChar(0);
        if (key==KeyEvent.KEYCODE_DEL) sym=8;
        else if (key==KeyEvent.KEYCODE_ENTER) sym=13;
        else if (key==KeyEvent.KEYCODE_NUMPAD_ENTER) sym=271;
        else if (key==KeyEvent.KEYCODE_ESCAPE) sym=27;
        else if (key==KeyEvent.KEYCODE_SHIFT_LEFT) sym=304;
        else if (key==KeyEvent.KEYCODE_CTRL_LEFT) sym=306;
        else if (key==KeyEvent.KEYCODE_ALT_LEFT) sym=308;
        else if (key>=KeyEvent.KEYCODE_F1 && key<=KeyEvent.KEYCODE_F12) sym=282+key-KeyEvent.KEYCODE_F1;
        if (sym<=0 || sym>=323 || e.getAction()==KeyEvent.ACTION_MULTIPLE) return false;
        sender.send(sym,e.getAction()==KeyEvent.ACTION_DOWN);
        return true;
    }
}
