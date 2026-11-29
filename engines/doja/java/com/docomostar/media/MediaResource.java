// SPDX-License-Identifier: GPL-3.0-only
package com.docomostar.media;

public interface MediaResource {
    void use() throws java.io.IOException;
    void unuse();
    void dispose();
}
