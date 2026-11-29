// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui;

import com.nttdocomo.io.ConnectionException;
public interface MediaResource {
    void use() throws ConnectionException;
    void unuse();
    void dispose();
}
