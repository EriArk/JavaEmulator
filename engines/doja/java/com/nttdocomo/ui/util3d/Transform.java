// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui.util3d;

public class Transform {
    private Vector3D origin = new Vector3D(0, 0, 0);
    private Vector3D right = new Vector3D(1, 0, 0);
    private Vector3D vertical = new Vector3D(0, 1, 0);
    private Vector3D forward = new Vector3D(0, 0, 1);

    public void lookAt(Vector3D eye, Vector3D target, Vector3D up) {
        Vector3D direction = new Vector3D(target.x-eye.x, target.y-eye.y, target.z-eye.z).normalized();
        Vector3D side = direction.cross(up).normalized();
        origin = eye;
        forward = direction;
        right = side;
        vertical = direction.cross(side);
    }

    public void mapPoint(float[] point) {
        float x = point[0]-origin.x, y = point[1]-origin.y, z = point[2]-origin.z;
        point[0] = right.x*x + right.y*y + right.z*z;
        point[1] = vertical.x*x + vertical.y*y + vertical.z*z;
        point[2] = forward.x*x + forward.y*y + forward.z*z;
    }
}
