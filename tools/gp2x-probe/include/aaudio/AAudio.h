// SPDX-License-Identifier: GPL-3.0-only
// Linux diagnostics only. No audio device or Android implementation here.
#pragma once
#include <stdint.h>
#include <stdlib.h>

typedef int aaudio_result_t;
typedef struct { int rate, channels, format, usage; } AAudioStreamBuilder;
typedef struct { int active; } AAudioStream;
enum { AAUDIO_OK, AAUDIO_FORMAT_PCM_I16, AAUDIO_USAGE_GAME, AAUDIO_ERROR_TIMEOUT = -1 };
static AAudioStreamBuilder options;
static AAudioStream discard;

static int AAudio_createStreamBuilder(AAudioStreamBuilder **out) {
    options = (AAudioStreamBuilder){0};
    *out = &options;
    return AAUDIO_OK;
}
static void AAudioStreamBuilder_setSampleRate(AAudioStreamBuilder *b, int v) { b->rate = v; }
static void AAudioStreamBuilder_setChannelCount(AAudioStreamBuilder *b, int v) { b->channels = v; }
static void AAudioStreamBuilder_setFormat(AAudioStreamBuilder *b, int v) { b->format = v; }
static void AAudioStreamBuilder_setUsage(AAudioStreamBuilder *b, int v) { b->usage = v; }
static int AAudioStreamBuilder_openStream(AAudioStreamBuilder *b, AAudioStream **out) {
    if (b->rate != 48000 || b->channels != 2 || b->format != AAUDIO_FORMAT_PCM_I16 ||
            b->usage != AAUDIO_USAGE_GAME) abort();
    *out = &discard;
    return AAUDIO_OK;
}
static int AAudioStreamBuilder_delete(AAudioStreamBuilder *b) { return AAUDIO_OK; }
static int AAudioStream_requestStart(AAudioStream *s) { s->active = 1; return AAUDIO_OK; }
static int AAudioStream_requestPause(AAudioStream *s) { s->active = 0; return AAUDIO_OK; }
static int AAudioStream_requestFlush(AAudioStream *s) { return AAUDIO_OK; }
static int AAudioStream_close(AAudioStream *s) { s->active = 0; return AAUDIO_OK; }
static const char *AAudio_convertResultToText(int code) { return "test sink error"; }
static int AAudioStream_write(AAudioStream *s, const void *p, int n, int64_t timeout) {
    if (!s->active || !p || n <= 0) abort();
    return n;
}
