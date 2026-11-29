// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui.graphics3d;

import android.graphics.*;
import com.nttdocomo.ui.util3d.Transform;

/** Draws DoJa's screen-space and perspective textured faces onto the same bitmap as the 2D API. */
public abstract class PolygonRenderer implements Graphics3D {
    private final float[] point = new float[3];
    private final float[] uv = new float[8];
    private final float[] screen = new float[8];
    private final Matrix mapping = new Matrix();
    private final Path boundary = new Path();
    private final Paint paint = new Paint();
    private static final PorterDuffXfermode ADD = new PorterDuffXfermode(PorterDuff.Mode.ADD);
    private Transform camera;
    private Light ambient;
    private int parallelWidth = 1, parallelHeight = 1;
    private float near, far, focalRatio;
    protected abstract Canvas renderTarget();

    public void setTransform(Transform transform) { camera = transform; }
    public void addLight(Light light, Transform transform) {
        // These primitives have no vertex or face normals, so only ambient light applies.
        if (light != null && light.mode == 128) ambient = light;
    }

    public void setParallelView(int width, int height) {
        parallelWidth = Math.max(1, width);
        parallelHeight = Math.max(1, height);
        focalRatio = 0;
    }

    public void setPerspectiveView(float near, float far, float angle) {
        if (near <= 0 || far <= near || angle <= 0 || angle >= 180)
            throw new IllegalArgumentException("Invalid perspective frustum");
        this.near = near;
        this.far = far;
        focalRatio = (float)(0.5 / Math.tan(Math.toRadians(angle) / 2));
    }

    public void renderObject3D(DrawableObject3D object, Transform model) {
        if (!(object instanceof Primitive)) throw new IllegalArgumentException("Unsupported DoJa drawable");
        Primitive p = (Primitive)object;
        Canvas target = renderTarget();
        paint.setXfermode(p.blendMode == 64 ? ADD : null);
        paint.setColor(ambient == null ? Color.WHITE : (0xff000000 | ambient.color));
        paint.setAlpha(Math.round(255 * p.opacity * (ambient == null ? 1 : Math.max(0, Math.min(1, ambient.intensity)))));
        int[] vertices = p.getVertexArray();
        int count = p.verticesPerFace;
        for (int start = 0; start < vertices.length / 3; start += count) {
            if (!projectFace(target, vertices, start, count, model)) continue;
            boundary.rewind();
            boundary.moveTo(screen[0], screen[1]);
            for (int i = 1; i < count; i++) boundary.lineTo(screen[i*2], screen[i*2 + 1]);
            boundary.close();
            if (p.texture == null || p.getTextureCoordArray() == null) {
                target.drawPath(boundary, paint);
                continue;
            }
            for (int i = 0; i < count*2; i++) uv[i] = p.getTextureCoordArray()[start*2+i];
            if (!mapping.setPolyToPoly(uv, 0, screen, 0, count)) continue;
            int saved = target.save();
            try {
                target.clipPath(boundary);
                target.drawBitmap(p.texture.bitmap, mapping, paint);
            } finally { target.restoreToCount(saved); }
        }
    }

    private boolean projectFace(Canvas target, int[] vertices, int start, int count, Transform model) {
        int width = target.getWidth(), height = target.getHeight();
        for (int i = 0; i < count; i++) {
            int index = (start + i) * 3;
            for (int axis = 0; axis < 3; axis++) point[axis] = vertices[index+axis];
            if (model != null) model.mapPoint(point);
            if (camera != null) camera.mapPoint(point);
            float xScale = width / (float)parallelWidth;
            float yScale = height / (float)parallelHeight;
            if (focalRatio != 0) {
                if (point[2] < near || point[2] > far) return false;
                xScale = yScale = width * focalRatio / point[2];
            }
            screen[i*2] = width * 0.5f + point[0] * xScale;
            screen[i*2+1] = height * 0.5f + point[1] * yScale;
        }
        return true;
    }

    public void flushBuffer() { /* Faces are rasterized synchronously into the locked canvas. */ }
}
