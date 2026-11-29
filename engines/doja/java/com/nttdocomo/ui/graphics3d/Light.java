// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui.graphics3d;

import com.nttdocomo.ui.util3d.Vector3D;

public class Light extends Object3D {
    int mode = 128;
    float intensity = 1;
    int color = 0xffffff;
    Vector3D direction;

    public void setMode(int mode) { this.mode = mode; }
    public void setColor(int color) { this.color = color; }
    public void setIntensity(float intensity) { this.intensity = intensity; }
    public void setVector(Vector3D vector) { direction = vector; }
}
