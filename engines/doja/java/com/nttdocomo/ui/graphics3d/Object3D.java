// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui.graphics3d;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.IOException;
import java.io.InputStream;

public abstract class Object3D {
    public static Object3D createInstance(InputStream input) throws IOException {
        Bitmap bitmap = BitmapFactory.decodeStream(input);
        if (bitmap == null) throw new IOException("Unsupported DoJa 3D object");
        return new Texture(bitmap);
    }
}
