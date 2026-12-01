// SPDX-License-Identifier: Apache-2.0
package ru.playsoftware.j2meloader.input;

import androidx.annotation.Keep;

/** Relative offset and independent dimensions from the layout's normal key bounds. */
@Keep
public final class ButtonGeometry {
    public float x, y, width = 1, height = 1;
    public boolean hidden;
    public boolean valid() {
        return Math.abs(x) <= 1 && Math.abs(y) <= 1 && width >= .25f && width <= 3
                && height >= .25f && height <= 3;
    }
}
