/* SPDX-License-Identifier: GPL-3.0-only */
package com.j_phone.amuse;

import com.jblend.media.smaf.SmafData;

public final class Phrase {
    final SmafData score;

    public Phrase(byte[] data) {
        score = new SmafData(data);
    }
}
