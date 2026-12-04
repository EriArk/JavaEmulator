/* SPDX-License-Identifier: GPL-3.0-only */
#include "platform.h"
#include "font.h"
#include "keys.h"
#include <aaudio/AAudio.h>
#include <jni.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

#define JNI(name) Java_io_github_eriark_abyssme_casio_CasioCore_##name
static Emu machine;
static pthread_t worker;
static bool started, held[256], dirty;
/* Let gint scan even a tap shorter than one emulated keyboard scan. */
static unsigned tap_slices[256];
static atomic_bool running, paused;
static atomic_int speed;
static pthread_mutex_t lock = PTHREAD_MUTEX_INITIALIZER;
static uint32_t pixels[PANEL_WIDTH * PANEL_HEIGHT];
static int frame_size;
static int queue[64], head, count;
static int64_t pressed_at[64];
static char *storage;

void platform_present(const uint16_t *frame, int w, int h)
{
    if (w <= 0 || h <= 0 || w > PANEL_WIDTH || h > PANEL_HEIGHT) return;
    pthread_mutex_lock(&lock);
    for (int i = 0; i < w*h; i++) {
        int c = frame[i];
        pixels[i] = 0xff000000u | ((c >> 11) * 255 / 31 << 16) |
            (((c >> 5) & 63) * 255 / 63 << 8) | ((c & 31) * 255 / 31);
    }
    frame_size = w * h;
    dirty = true;
    pthread_mutex_unlock(&lock);
}

static int64_t micros(void)
{
    struct timespec now;
    clock_gettime(CLOCK_MONOTONIC, &now);
    return (int64_t)now.tv_sec * 1000000 + now.tv_nsec / 1000;
}

int platform_wait_key_timeout(uint32_t ms)
{
    int64_t end = micros() + (int64_t)ms * 1000;
    while (running) {
        if (!paused) {
            pthread_mutex_lock(&lock);
            while (count && micros() - pressed_at[head] > 250000) { head = (head + 1) % 64; count--; }
            if (count) {
                int key = queue[head];
                head = (head + 1) % 64;
                count--;
                pthread_mutex_unlock(&lock);
                return key;
            }
            pthread_mutex_unlock(&lock);
            if (micros() >= end) return -2;
        }
        usleep(2000);
    }
    return -1;
}
int platform_wait_key(void) { return platform_wait_key_timeout(UINT32_MAX); }
void platform_clock(uint64_t ms) {}
void platform_flash(const char *msg) {}
void platform_set_key_mode(bool shift, int alpha) {}
void platform_set_os_status(const char *msg) {}
void platform_set_status_area_shown(bool shown) {}
void platform_set_language(int lang) { machine.language = lang; }
bool platform_save_image(const char *path,const uint16_t *fb,int w,int h,int scale) { return false; }
bool platform_save_bmp(const char *path, const uint16_t *fb, int w, int h)
{
    /* Android ABIs are little-endian. BMP stores padded BGR rows bottom-up. */
    int stride = (w * 3 + 3) & ~3;
    uint8_t header[54] = {'B','M'};
    uint32_t fields[] = {54 + stride * h, 54, 40, w, h};
    int offsets[] = {2, 10, 14, 18, 22};
    for (int i = 0; i < 5; i++) memcpy(header + offsets[i], &fields[i], 4);
    header[26] = 1;
    header[28] = 24;
    FILE *out = fopen(path, "wb");
    if (!out) return false;
    uint8_t *row = calloc(1, stride);
    bool ok = row && fwrite(header, 1, sizeof header, out) == sizeof header;
    for (int y = h - 1; ok && y >= 0; y--) {
        for (int x = 0; x < w; x++) {
            int c = fb[y*w+x];
            row[3*x] = (c & 31) * 255 / 31;
            row[3*x+1] = ((c >> 5) & 63) * 255 / 63;
            row[3*x+2] = (c >> 11) * 255 / 31;
        }
        ok = fwrite(row, 1, stride, out) == (size_t)stride;
    }
    free(row);
    return fclose(out) == 0 && ok;
}
const uint8_t *platform_glyph(char c)
{
    static const uint8_t blank[8];
    const FontGlyph *glyph = font_glyph(&FONT_TINY, (unsigned char)c);
    return glyph ? FONT_TINY.bits + glyph->offset : blank;
}

static AAudioStream *open_audio(void)
{
    AAudioStreamBuilder *builder;
    AAudioStream *stream = NULL;
    if (AAudio_createStreamBuilder(&builder) != AAUDIO_OK) return NULL;
    AAudioStreamBuilder_setFormat(builder, AAUDIO_FORMAT_PCM_FLOAT);
    AAudioStreamBuilder_setChannelCount(builder, 1);
    AAudioStreamBuilder_setSampleRate(builder, AUDIO_RATE);
    if (AAudioStreamBuilder_openStream(builder, &stream) == AAUDIO_OK &&
            AAudioStream_requestStart(stream) != AAUDIO_OK) {
        AAudioStream_close(stream);
        stream = NULL;
    }
    AAudioStreamBuilder_delete(builder);
    return stream;
}

static void *emulate(void *unused)
{
    AAudioStream *audio = open_audio();
    audio_enable(&machine.hw.audio, audio != NULL);
    int64_t next = micros();
    while (running && machine.cpu.state == CPU_RUNNING) {
        if (paused) { usleep(4000); next = micros(); continue; }
        bool down[256];
        pthread_mutex_lock(&lock);
        memcpy(down, held, sizeof down);
        for (int i = 0; i < KEY_COUNT; i++) {
            if (tap_slices[i]) {
                down[i] = true;
                tap_slices[i]--;
            }
        }
        pthread_mutex_unlock(&lock);
        emu_update_keys(&machine, down);
        emu_run(&machine, sh7305_iphi_hz(&machine.hw) / 250);
        emu_present(&machine);
        if (audio) {
            float pcm[512];
            audio_flush(&machine.hw.audio, machine.cpu.instructions);
            int n;
            while ((n = audio_take(&machine.hw.audio, pcm, 512)) > 0)
                AAudioStream_write(audio, pcm, n, 0);
        }
        next += 400000 / atomic_load(&speed);
        int64_t delay = next - micros();
        if (delay > 0) usleep((useconds_t)delay);
        else if (delay < -20000) next = micros();
    }
    if (audio) AAudioStream_close(audio);
    running = false;
    return NULL;
}

JNIEXPORT void JNICALL JNI(stop)(JNIEnv *env, jclass cls)
{
    if (!started) return;
    running = false;
    pthread_join(worker, NULL);
    emu_free(&machine);
    free(storage);
    started = false;
}

JNIEXPORT jboolean JNICALL JNI(start)(JNIEnv *env,jclass cls,jstring path,jstring saves,jboolean color)
{
    JNI(stop)(env, cls);
    const char *file = (*env)->GetStringUTFChars(env, path, NULL);
    if (!file) return false;
    G3aFile addin = {0};
    bool ok = g3a_read(file, &addin);
    (*env)->ReleaseStringUTFChars(env, path, file);
    if (!ok) return false;
    const char *dir = (*env)->GetStringUTFChars(env, saves, NULL);
    storage = dir ? strdup(dir) : NULL;
    if (dir) (*env)->ReleaseStringUTFChars(env, saves, dir);
    memset(&machine, 0, sizeof machine);
    ok = storage && addin.info.g1a == !color && emu_init(&machine, addin.info.model) && g3a_map(&machine, &addin);
    g3a_close(&addin);
    if (ok) {
        machine.data_dir = storage;
        emu_set_realistic(&machine, true);
        emu_start(&machine);
        memset(held, 0, sizeof held);
        memset(tap_slices, 0, sizeof tap_slices);
        head = count = 0;
        dirty = false;
        paused = true;
        speed = 100;
        running = true;
        started = pthread_create(&worker, NULL, emulate, NULL) == 0;
        if (started) return true;
        running = false;
    }
    emu_free(&machine);
    free(storage);
    return false;
}

JNIEXPORT void JNICALL JNI(button)(JNIEnv *env,jclass cls,jstring name,jboolean down)
{
    const char *s = (*env)->GetStringUTFChars(env, name, NULL);
    if (!s) return;
    int key = key_find(s);
    (*env)->ReleaseStringUTFChars(env, name, s);
    if (key < 0) return;
    pthread_mutex_lock(&lock);
    if (down && !held[key]) {
        tap_slices[key] = 8;
        if (count == 64) { head = (head + 1) % 64; count--; }
        int tail = (head + count) % 64;
        queue[tail] = key;
        pressed_at[tail] = micros();
        count++;
    }
    held[key] = down;
    pthread_mutex_unlock(&lock);
}
JNIEXPORT void JNICALL JNI(speed)(JNIEnv *env,jclass cls,jint percent) { speed = percent < 1 ? 100 : percent; }
JNIEXPORT void JNICALL JNI(pause)(JNIEnv *env,jclass cls,jboolean value)
{
    paused = value;
    if (value) {
        pthread_mutex_lock(&lock);
        memset(held, 0, sizeof held);
        memset(tap_slices, 0, sizeof tap_slices);
        head = count = 0;
        pthread_mutex_unlock(&lock);
    }
}
JNIEXPORT jboolean JNICALL JNI(exited)(JNIEnv *env,jclass cls) { return !running; }
JNIEXPORT jboolean JNICALL JNI(frame)(JNIEnv *env,jclass cls,jintArray dst)
{
    pthread_mutex_lock(&lock);
    bool ready = dirty && frame_size == (*env)->GetArrayLength(env, dst);
    if (ready) {
        (*env)->SetIntArrayRegion(env, dst, 0, frame_size, (const jint *)pixels);
        dirty = false;
    }
    pthread_mutex_unlock(&lock);
    return ready;
}
