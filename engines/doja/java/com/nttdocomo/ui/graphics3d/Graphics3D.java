// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui.graphics3d;

import com.nttdocomo.ui.util3d.Transform;

public interface Graphics3D {
    void setParallelView(int width, int height);
    void setPerspectiveView(float near, float far, float angle);
    void setTransform(Transform transform);
    void addLight(Light light, Transform transform);
    void renderObject3D(DrawableObject3D object, Transform transform);
    void flushBuffer();
}
