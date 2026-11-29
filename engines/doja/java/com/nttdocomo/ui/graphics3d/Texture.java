// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui.graphics3d;

import android.graphics.Bitmap;

public class Texture extends Object3D {
    final Bitmap bitmap;
    Texture(Bitmap bitmap) { this.bitmap = bitmap; }
}
