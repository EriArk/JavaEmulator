// SPDX-License-Identifier: GPL-3.0-only
package com.nttdocomo.ui;

public interface MediaPresenter {
    MediaResource getMediaResource();
    void play();
    void stop();
    void setAttribute(int key,int value);
    void setMediaListener(MediaListener listener);
}
