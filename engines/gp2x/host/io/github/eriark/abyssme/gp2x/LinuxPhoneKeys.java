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
    private final java.util.Properties magx;
    LinuxPhoneKeys(Sender sender, java.util.Properties magx) { this.sender = sender; this.magx = magx; }
    @Override public void press(int key) { sender.send(symbol(key),true); }
    @Override public void release(int key) { sender.send(symbol(key),false); }
    @Override public void repeat(int key) {}
    private int symbol(int key) {
        if (magx != null) {
            String control;
            switch (key) {
                case KEY_UP: control="Up"; break;
                case KEY_DOWN: control="Down"; break;
                case KEY_LEFT: control="Left"; break;
                case KEY_RIGHT: control="Right"; break;
                case KEY_FIRE: control="Center"; break;
                case KEY_SOFT_LEFT: control="LeftSoftkey"; break;
                case KEY_SOFT_RIGHT: control="RightSoftkey"; break;
                case APP1: control="Call"; break;
                case 27: control="Red"; break;
                case 32: control="SideKey"; break;
                case '+': control="VolumeUp"; break;
                case '-': control="VolumeDown"; break;
                case 8: control="C"; break;
                case '*': control="Asterisk"; break;
                case '#': control="Numeral"; break;
                default: control=Character.toString((char)key);
            }
            String binding = magx.getProperty("key."+control,"").toUpperCase(java.util.Locale.ROOT);
            if (binding.length()==1) return Character.toLowerCase(binding.charAt(0));
            if (binding.matches("F([1-9]|1[0-2])")) return 281+Integer.parseInt(binding.substring(1));
            switch (binding) {
                case "KP_ENTER": return 271;
                case "RETURN": return 13;
                case "ESCAPE": return 27;
                case "SPACE": return 32;
                case "TAB": return 9;
                case "PLUS": return '+';
                case "MINUS": return '-';
                case "BACKSPACE": return 8;
                case "UP": return 273;
                case "DOWN": return 274;
                case "RIGHT": return 275;
                case "LEFT": return 276;
            }
            if (key == KEY_SOFT_LEFT) return 282;
            if (key == KEY_SOFT_RIGHT) return 283;
            if (key == '*' || key == '#') return key;
        }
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
