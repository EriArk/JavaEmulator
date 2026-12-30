// SPDX-License-Identifier: GPL-3.0-only
// Exercise the adapter's real JNI checkpoint and frame methods without a VM or runner.
#include <errno.h>
#include <sys/stat.h>
#include ADAPTER

#define CHECK(test) do { \
    if (!(test)) { \
        fprintf(stderr, "%s line %d failed %s\n", ADAPTER, __LINE__, #test); \
        exit(1); \
    } \
} while (0)

#ifdef STATE_MAGIC
#define SLOT STATE_FILENAME
#else
#define SLOT FRONTEND_STATE_FILE
#define STATE_HEADER_SIZE 0
#endif

static const char *get_chars(JNIEnv *env, jstring str, jboolean *copy) {
    return (const char *)str;
}
static void release_chars(JNIEnv *env, jstring str, const char *text) {
    CHECK(text == (const char *)str);
}
static jsize length;
static jsize array_length(JNIEnv *env, jarray array) { return length; }
static void copy_pixels(JNIEnv *env, jintArray array, jsize index, jsize size, const jint *data) {
    CHECK(index == 0 && size == length);
    memcpy(array, data, size * sizeof(*data));
}
static const struct JNINativeInterface_ methods = {
    .GetStringUTFChars = get_chars, .ReleaseStringUTFChars = release_chars,
    .GetArrayLength = array_length, .SetIntArrayRegion = copy_pixels
};
static JNIEnv jni = &methods;
static bool checkpoint(bool save) {
    return JNI_METHOD(checkpoint)(&jni, NULL, (jstring)save_dir, save);
}

static const uint32_t red = 0xffff0000u, green = 0xff00ff00u, blue = 0xff0000ffu;
static jint target[FRONTEND_PIXEL_CAPACITY];
static bool read_frame(jsize size) {
    length = size;
    return JNI_METHOD(frame)(&jni, NULL, (jintArray)target);
}
static bool empty_frame(void) {
    target[0] = 0;
    return !read_frame(W * H) && target[0] == 0;
}
static void expect_frame(uint32_t color) {
    CHECK(!read_frame(W * H - 1));
    CHECK(read_frame(W * H) && (uint32_t)target[0] == color);
    CHECK(empty_frame());
}

#ifndef FRONTEND_VIDEO
#define FRONTEND_VIDEO video
#endif
static void submit(uint32_t color) {
#ifdef FRONTEND_XRGB8888
    static uint32_t image[FRONTEND_PIXEL_CAPACITY];
    image[0] = color;
#else
    static uint16_t image[FRONTEND_PIXEL_CAPACITY];
    image[0] = color == red ? 0xf800 : color == green ? 0x07e0 : 0x001f;
#endif
    FRONTEND_VIDEO(image, W, H, W * sizeof(*image));
}

// The same three literal bytes in a tiny block for all adapters. The stub
// checks the entire capacity, including zero padding after the LZ4 payload.
static uint8_t state[64];
size_t retro_serialize_size(void) { return sizeof(state); }
bool retro_serialize(void *out, size_t size) {
    CHECK(size == sizeof(state));
    memcpy(out, state, size);
    return true;
}

#ifdef TEST_MRE
Machine vm;
// This probe never delivers a down event. A checkpoint must not create input.
void mre_key(unsigned event, int key) { CHECK(false); }
void mre_pen(unsigned event, int x, int y) { CHECK(false); }
#else
static bool redraw, duplicate;
#endif
static unsigned loads;
static bool reject, poll_during_load;
bool retro_unserialize(const void *data, size_t size) {
    CHECK(size == sizeof(state) && !memcmp(data, state, size));
    ++loads;
    CHECK(pthread_mutex_trylock(&core_lock) == EBUSY);
    // Fail immediately if a synchronous callback would deadlock.
    CHECK(pthread_mutex_trylock(&frame_lock) == 0);
    pthread_mutex_unlock(&frame_lock);
    if (poll_during_load) CHECK(empty_frame());
#ifdef TEST_MRE
    vm.frame[0] = 0x07e0; // The adapter itself calls video() on success.
#else
    if (redraw) submit(green);
    if (duplicate) FRONTEND_VIDEO(NULL, W, H, 0);
    if (poll_during_load) CHECK(empty_frame());
#endif
    return !reject;
}

int main(void) {
    char dir[] = "frames-XXXXXX";
    save_dir = mkdtemp(dir);
    CHECK(save_dir);
    running = true;
    atomic_store(&paused, true);
    char path[128];
    snprintf(path, sizeof(path), "%s/" SLOT, save_dir);
    const uint8_t block[] = {0x30, 1, 2, 3};
    memcpy(state + STATE_HEADER_SIZE, block, sizeof(block));
#ifdef STATE_MAGIC
    uint32_t payload = sizeof(block);
    memcpy(state + STATE_PREFIX_SIZE, STATE_MAGIC, sizeof(STATE_MAGIC) - 1);
    memcpy(state + STATE_PREFIX_SIZE + STATE_PAYLOAD_OFFSET, &payload, sizeof(payload));
    const off_t stored = STATE_HEADER_SIZE + sizeof(block);
#else
    const off_t stored = sizeof(state);
#endif
    struct stat info;
    CHECK(empty_frame());
    submit(red);
    CHECK(checkpoint(true) && !stat(path, &info) && info.st_size == stored);
    expect_frame(red);

    submit(blue);
    CHECK(!truncate(path, stored - 1));
    CHECK(!checkpoint(false) && loads == 0);
    expect_frame(blue);
    CHECK(checkpoint(true));

    submit(red);
#ifdef TEST_MRE
    JNI_METHOD(key)(&jni, NULL, 42, true);
#endif
    reject = true;
    CHECK(!checkpoint(false) && loads == 1);
    expect_frame(red);
    CHECK(!checkpoint(false) && loads == 2);
    CHECK(empty_frame());

    submit(blue);
    reject = false;
#ifdef TEST_MRE
    CHECK(count == 1);
    CHECK(checkpoint(false) && loads == 3 && count == 0);
    expect_frame(green);
#else
    CHECK(checkpoint(false) && loads == 3);
    CHECK(empty_frame());
    submit(red);
    expect_frame(red);
    submit(blue);
    duplicate = true;
    CHECK(checkpoint(false));
    CHECK(empty_frame());
    submit(red);
    reject = true;
    poll_during_load = true;
    CHECK(!checkpoint(false));
    expect_frame(red);
    redraw = true;
#endif

    poll_during_load = true;
    submit(blue);
    reject = false;
    CHECK(checkpoint(false));
    expect_frame(green);

#ifndef TEST_MRE
    // A failed core can still submit video. Keep the replacement only once.
    submit(red);
    reject = true;
    CHECK(!checkpoint(false));
    expect_frame(green);
#endif
    CHECK(!unlink(path) && !rmdir(dir));
    puts("PASS " ADAPTER);
    return 0;
}
