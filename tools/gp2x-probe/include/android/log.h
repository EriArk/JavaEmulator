// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include <stdarg.h>
#include <stdio.h>
enum { ANDROID_LOG_INFO, ANDROID_LOG_WARN, ANDROID_LOG_ERROR };
static int __android_log_print(int level, const char *tag, const char *text, ...) {
    va_list args;
    va_start(args, text);
    int result = vfprintf(stderr, text, args);
    fputc(10, stderr);
    va_end(args);
    return result;
}
