// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui.graphics3d;

public abstract class DrawableObject3D extends Object3D {
    int blendMode;
    float opacity = 1;

    public void setBlendMode(int mode) { blendMode = mode; }
    public void setTransparency(float value) { opacity = Math.max(0, Math.min(1, value > 1 ? value / 100 : value)); }
}
