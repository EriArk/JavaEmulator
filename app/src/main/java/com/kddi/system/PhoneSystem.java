/*
 * Copyright 2021 ohayoyogi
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

package com.kddi.system;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;
import javax.microedition.util.ContextHolder;

public class PhoneSystem {
    public static final int MAX_TIMEOUT = 60000;

    public static String getID() {
        return "CA21";
    }

    public static int getKeyState(boolean eightDirections) {
        Display display = Display.getDisplay(null);
        Displayable screen = display == null ? null : display.getCurrent();
        int keys = screen instanceof Canvas ? ((Canvas)screen).getEzplusKeyState() : 0;
        if (!eightDirections) return keys;
        // The handset reports a diagonal instead of its two component directions.
        int directions = (keys >>> 12) & 15;
        int diagonal;
        switch (directions) {
            case 5: diagonal = 20; break; // up and right
            case 3: diagonal = 21; break; // up and left
            case 12: diagonal = 22; break; // down and right
            case 10: diagonal = 23; break; // down and left
            default: return keys;
        }
        return (keys & ~(15 << 12)) | (1 << diagonal);
    }

    public static boolean isSupportedEightDirections() {
        return true;
    }

    public static void onVibration(int milliseconds) {
        ContextHolder.vibrate(Math.min(MAX_TIMEOUT, Math.max(0, milliseconds)));
    }

    public static void offVibration() {
        ContextHolder.vibrate(0);
    }
}
