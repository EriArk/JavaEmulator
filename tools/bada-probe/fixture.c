// SPDX-License-Identifier: GPL-3.0-only
// Original freestanding OSP ABI exercise. Requires no phone SDK or guest libraries.
typedef unsigned uint;
typedef void* File;
extern int width(void*) __asm__("_ZNK3Osp2Ui7Control8GetWidthEv");
extern int height(void*) __asm__("_ZNK3Osp2Ui7Control9GetHeightEv");
extern int listen(void*, void*) __asm__("_ZN3Osp2Ui7Control21AddTouchEventListenerERKNS0_19ITouchEventListenerE");
extern float sinf(float);
extern void glClearColor_1(float, float, float, float);
extern void glClear_1(uint);
extern int sglSwapBuffers(uint, uint);
extern File fopen(const char*, const char*);
extern int fclose(File);
extern int fflush(File);
extern uint fwrite(const void*, uint, uint, File);
extern uint fread(void*, uint, uint, File);
extern char* strncpy(char*, const char*, uint);
extern int strncmp(const char*, const char*, uint);
extern int strncasecmp(const char*, const char*, uint);
extern int snprintf(char*, uint, const char*, ...);

static uint control, value;
static volatile uint initialized;
__attribute__((constructor)) static void prepare(void) { initialized = 1; control = 42; }

#ifdef PROBE_INPUT
// Record callbacks inside the guest, in the order the player delivered them.
static void record(char kind, uint x, uint y) {
    char line[32];
    int n = snprintf(line, sizeof(line), "%c %u %u\n", kind, x, y);
    File file = fopen("events.txt", "ab");
    if (!file || n <= 0 || (uint)n >= sizeof(line) ||
        fwrite(line, 1, n, file) != (uint)n || fclose(file)) control = 0;
}
#endif

#if defined(PROBE_KEYBOARD) || defined(PROBE_INPUT)
// Export the optional keyboard interface and record exactly what the host queues.
int DG_GetKey(int* down, unsigned char* key) { return 0; }
int PopKeyEvent(int* down, unsigned char* key) { return 0; }
void PushKeyEvent(uint down, uint key) {
#ifdef PROBE_INPUT
    record(down ? '+' : '-', key, 0);
#else
    File file = fopen("keys.bin", "ab");
    unsigned char event[] = {down, key};
    if (!file || fwrite(event, 1, 2, file) != 2 || fclose(file)) control = 0;
#endif
}
#endif

void touch(void* self, void* source, int* point, void* event) __asm__("_ZN5Probe14OnTouchPressedERKN3Osp2Ui7ControlERKNS0_8Graphics5PointERKNS1_14TouchEventInfoE");
#ifdef PROBE_INPUT
void move(void* self, void* source, int* point, void* event) __asm__("_ZN5Probe12OnTouchMovedERKN3Osp2Ui7ControlERKNS0_8Graphics5PointERKNS1_14TouchEventInfoE");
void lift(void* self, void* source, int* point, void* event) __asm__("_ZN5Probe15OnTouchReleasedERKN3Osp2Ui7ControlERKNS0_8Graphics5PointERKNS1_14TouchEventInfoE");
void touch(void* self, void* source, int* point, void* event) { record('D', point[1], point[2]); }
void move(void* self, void* source, int* point, void* event) { record('M', point[1], point[2]); }
void lift(void* self, void* source, int* point, void* event) { record('U', point[1], point[2]); }
#else
void touch(void* self, void* source, int* point, void* event) {
    if (self != &control || source != self || !point[0] || point[1] != 321 || point[2] != 219 || !event) return;
    ++value;
    File file = fopen("/Home/test.bin", "wb");
    if (!file || fwrite(&value, sizeof(value), 1, file) != 1 || fflush(0)) {
        control = 0;
        return;
    }
    // The checkpoint must be visible before the writer closes.
    File reader = fopen("test.bin", "rb");
    uint saved;
    if (!reader || fread(&saved, sizeof(saved), 1, reader) != 1 || saved != value) control = 0;
    if (reader) fclose(reader);
    if (fclose(file)) control = 0;
}
#endif

int OspMain(int argc, char** argv) {
    char path[13];
    const char* slot = "/Home/test.bin";
    File entry = fopen("/Res/entry.bin", "rb");
    if (!entry) entry = fopen("/Res/slots/entry.bin", "rb");
    if (entry) {
        // An eight-byte archive name ending exactly at the guest RAM boundary.
        char* name = (char*)(0x6100000u - 8);
        char copy[8];
        if (fread(name, 8, 1, entry) != 1 || fclose(entry)) return 6;
        strncpy(copy, name, 8);
        if (strncmp(name, copy, 8) || strncasecmp(name, "slotname", 8) ||
            snprintf(path, sizeof(path), "%.8s.bin", name) != 12) return 7;
        slot = path;
    }
    File file = fopen(slot, "rb");
    if (file) {
        if (fread(&value, sizeof(value), 1, file) != 1) return 1;
        fclose(file);
    }
    if (fopen("/Res/forbidden", "wb") || fopen("/Home/../outside", "wb") ||
        fopen("/Res/slots/entry.bin", "r+b") || fopen("/Res/slots/entry.bin", "wb")) return 2;
    if (initialized != 1 || control != 42 || width(&control) != 800 || height(&control) != 480) return 3;
    volatile float one = 1.5707963f;
    if (sinf(one) < 0.99f || sinf(one) > 1.01f) return 4;
    if (listen(&control, &control)) return 5;
    while (control) {
        uint drawn = value;
        glClearColor_1(drawn == 0, drawn == 1, drawn == 2, 1.0f);
        glClear_1(0x4000);
        sglSwapBuffers(1, 1);
        if (drawn == 2) break;
    }
    return 0;
}
