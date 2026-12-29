/* SPDX-License-Identifier: GPL-3.0-only */
#pragma once
#include "../../../gp2x-probe/include/android/log.h"
static inline int __android_log_vprint(int level, const char *tag, const char *format, va_list args) {
    (void)level;
    (void)tag;
    return vfprintf(stderr,format,args);
}
