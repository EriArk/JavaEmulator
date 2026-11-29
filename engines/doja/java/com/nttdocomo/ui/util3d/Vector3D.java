// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui.util3d;

public class Vector3D {
    public final float x, y, z;

    public Vector3D(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    Vector3D normalized() {
        float length = (float)Math.sqrt(x*x + y*y + z*z);
        if (length == 0) throw new IllegalArgumentException("Zero direction");
        return new Vector3D(x/length, y/length, z/length);
    }

    Vector3D cross(Vector3D v) {
        return new Vector3D(y*v.z-z*v.y, z*v.x-x*v.z, x*v.y-y*v.x);
    }
}
