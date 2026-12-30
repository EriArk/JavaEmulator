/* SPDX-License-Identifier: GPL-3.0-only */
// Linux, one process per visit. The only JNI stand-ins expose a directory string.
#include FRONTEND

#define CHECK(expr) do { if (!(expr)) { \
    fprintf(stderr, "line %d failed %s (%s)\n", __LINE__, #expr, mre_error()); exit(2); \
} } while (0)

static const char *chars(JNIEnv *env, jstring dir, jboolean *copy) { return (const char *)dir; }
static void release_chars(JNIEnv *env, jstring dir, const char *s) { CHECK(s == (const char *)dir); }
static const struct JNINativeInterface_ functions = {
    .GetStringUTFChars = chars, .ReleaseStringUTFChars = release_chars
};
static JNIEnv env = &functions;

static bool checkpoint(bool save) {
    return JNI_METHOD(checkpoint)(&env, NULL, (jstring)save_dir, save);
}

static void *worker(void *result) {
    *(bool *)result = checkpoint(true);
    return NULL;
}

static bool worker_save(void) {
    pthread_t thread;
    bool ok;
    CHECK(!pthread_create(&thread, NULL, worker, &ok));
    CHECK(!pthread_join(thread, NULL));
    return ok;
}

static void pause_game(bool value) { JNI_METHOD(pause)(&env, NULL, value); }
static void key(bool down) { JNI_METHOD(key)(&env, NULL, -3, down); }
static void pen(int event, int x, int y) { JNI_METHOD(pen)(&env, NULL, event, x, y); }

// Only the ARM callbacks in guest.py write these words.
enum { KEY, PEN, GREEN, BLUE, HISTORY, PEN_X, PEN_Y };
static unsigned guest(unsigned field) { return read32(VM_BASE + 0x400 + 4 * field); }

static void report(const char *label) {
    printf("%s tick=%llu pending=%u key=%u pen=%u cells=%u,%u events=%x\n",
            label, (unsigned long long)(vm.elapsed / 1000), count, guest(KEY),
            guest(PEN), guest(GREEN), guest(BLUE), guest(HISTORY));
}

static void picture(void) {
    CHECK(fresh);
    for (unsigned x = 0; x < 32; ++x) {
        CHECK(pixels[x] == (x / 2 == guest(GREEN) ? 0xff00ff00u : 0xff000000u));
        CHECK(pixels[W + x] == (x / 2 == guest(BLUE) ? 0xff0000ffu : 0xff000000u));
    }
}

static void step(unsigned frames) {
    CHECK(!atomic_load(&paused));
    while (frames--) {
        uint64_t before = vm.elapsed;
        fresh = false;
        pthread_mutex_lock(&core_lock);
        run_machine_frame();
        pthread_mutex_unlock(&core_lock);
        CHECK(!atomic_load(&exited) && vm.elapsed == before + 1000 && !*mre_error());
        picture();
    }
}

static void save_and_continue(void) {
    pause_game(false);
    key(true);
    step(1);
    pen(1, 3, 5);
    step(1);
    CHECK(guest(HISTORY) == 0x25 && guest(KEY) && guest(PEN));
    CHECK(guest(GREEN) == 2 && guest(BLUE) == 1);
    pen(3, 6, 7);
    pen(3, 11, 13);
    pen(2, 11, 13);
    key(false);
    pause_game(true);
    CHECK(vm.elapsed == 2000 && guest(HISTORY) == 0x25 && count == 3 && !presses);
    report("paused");
    CHECK(checkpoint(true));
    CHECK(atomic_load(&paused) && vm.elapsed == 2000);
    report("saved");
    pause_game(false);
    step(3);
    CHECK(guest(HISTORY) == 0x25761 && !guest(KEY) && !guest(PEN) && !count);
    CHECK(guest(PEN_X) == 11 && guest(PEN_Y) == 13);
    unsigned green = guest(GREEN), blue = guest(BLUE);
    step(3);
    CHECK(guest(GREEN) == green && guest(BLUE) == blue && guest(HISTORY) == 0x25761);
    report("continued");
}

static int cold_load(void) {
    CHECK(!vm.elapsed && !guest(HISTORY));
    CHECK(checkpoint(false));
    CHECK(atomic_load(&paused) && vm.elapsed == 2000 && !count && !presses);
    picture();
    report("restored");
    pause_game(false);
    step(6);
    report("no input");
    if (!guest(KEY) && !guest(PEN)) {
        CHECK(guest(HISTORY) == 0x25761 && guest(PEN_X) == 11 && guest(PEN_Y) == 13);
        CHECK(guest(GREEN) == 2 && guest(BLUE) == 1);
        return 0;
    }
    CHECK(guest(HISTORY) == 0x25 && guest(KEY) && guest(PEN));
    CHECK(guest(GREEN) == 8 && guest(BLUE) == 7);
    pen(2, 11, 13);
    key(false);
    step(3);
    CHECK(!guest(KEY) && !guest(PEN) && guest(HISTORY) == 0x2561);
    CHECK(guest(GREEN) == 9 && guest(BLUE) == 7);
    report("manual releases");
    return 1;
}

static void pairs(void) {
    pause_game(false);
    key(true);
    step(1);
    key(false);
    pen(1, 4, 5);
    pen(2, 4, 5);
    pause_game(true);
    CHECK(count == 3 && guest(HISTORY) == 2 && guest(KEY));
    CHECK(worker_save());
    CHECK(vm.elapsed == 1000 && count == 2 && guest(HISTORY) == 0x21 && !guest(KEY));
    report("saved before tap");
    pause_game(false);
    step(1);
    CHECK(guest(PEN) && guest(BLUE) == 1 && guest(HISTORY) == 0x215);
    step(1);
    CHECK(!guest(PEN) && guest(BLUE) == 1 && guest(HISTORY) == 0x2156);
    report("tap completed");

    // Saving a press with no matching release yet must leave the prior slot intact.
    key(true);
    step(1);
    pause_game(true);
    CHECK(!worker_save());
    CHECK(!count && guest(KEY) && vm.elapsed == 4000);
    key(false);
    CHECK(count == 1 && checkpoint(false));
    CHECK(!count && !guest(KEY) && vm.elapsed == 1000);
    report("held save refused");
    pause_game(false);
    pen(1, 4, 5);
    pen(2, 4, 5);
    step(2);
    CHECK(guest(HISTORY) == 0x2156 && vm.elapsed == 3000);

    // A second pen tap lies between the two awaited releases. Refuse
    // before even consuming the first up. The earlier slot must survive.
    key(true);
    pen(1, 4, 5);
    step(2);
    pen(2, 4, 5);
    pen(1, 7, 8);
    pen(2, 7, 8);
    key(false);
    pause_game(true);
    CHECK(!worker_save());
    CHECK(count == 4 && guest(HISTORY) == 0x215625 && vm.elapsed == 5000);
    report("interleaved save refused");
    pause_game(false);
    step(4);
    CHECK(!count && !guest(KEY) && !guest(PEN) && guest(HISTORY) == 0x56256561);
    report("resumed in order");
    pause_game(true);
    CHECK(checkpoint(false));
    CHECK(guest(HISTORY) == 0x21 && vm.elapsed == 1000 && !guest(KEY) && !guest(PEN));
    report("previous slot");
}

int main(int argc, char **argv) {
    CHECK(argc == 4);
    save_dir = argv[2];
    pause_game(true);
    CHECK(start_game(argv[1], save_dir));
    running = true;
    int status = 0;
    if (!strcmp(argv[3], "save")) save_and_continue();
    else if (!strcmp(argv[3], "load")) status = cold_load();
    else if (!strcmp(argv[3], "pairs")) pairs();
    else CHECK(false);
    running = false;
    close_game();
    CHECK(!*mre_error());
    return status;
}
