// SPDX-License-Identifier: GPL-3.0-only
// Original freestanding OSP guest. Only the termination callback saves progress.
typedef unsigned uint;
typedef void* File;
extern int execute(void* (*factory)(void), void*, uint)
    __asm__("_ZN3Osp3App11Application7ExecuteEPFPS1_vEPKNS_4Base10Collection5IListENS0_16AppAttributeTypeE");
extern int start(void*) __asm__("_ZN3Osp4Base7Runtime6Thread5StartEv");
extern int listen(void*, void*) __asm__("_ZN3Osp2Ui7Control21AddTouchEventListenerERKNS0_19ITouchEventListenerE");
extern File fopen(const char*, const char*);
extern uint fread(void*, uint, uint, File);
extern uint fwrite(const void*, uint, uint, File);
extern int fclose(File);
extern int rename(const char*, const char*);
extern void glClearColor_1(float, float, float, float);
extern void glClear_1(uint);
extern int sglSwapBuffers(uint, uint);
extern void exit(int);

static uint app, worker;
static void* registry;
static volatile uint level, quit;
static unsigned char saves;
static const char slot[] = "/Home/progress.bin";

static void* create(void) { return &app; }
int OspMain(int argc, char** argv) { return execute(create, 0, 0); }

int init(void*, void*) __asm__("_ZN5Probe17OnAppInitializingERN3Osp3App11AppRegistryE");
int init(void* self, void* data) {
    registry = data;
    File file = fopen(slot, "rb");
    if (file) {
        unsigned char record[2];
        if (fread(record, sizeof(record), 1, file) != 1 || fclose(file)) return 0;
        level = record[0];
        saves = record[1];
    }
    return self == &app && !listen(self, self) && !start(&worker);
}

void touch(void*, void*, int*, void*)
    __asm__("_ZN5Probe14OnTouchPressedERKN3Osp2Ui7ControlERKNS0_8Graphics5PointERKNS1_14TouchEventInfoE");
void touch(void* self, void* source, int* point, void* event) {
    if (point[1] < 400) ++level;
    else quit = 1;
}

void* run(void*) __asm__("_ZN6Worker3RunEv");
void* run(void* self) {
    while (level < 3) {
        if (quit) exit(0);
        glClearColor_1(level == 0, level == 1, level == 2, 1.0f);
        glClear_1(0x4000);
        sglSwapBuffers(1, 1);
    }
    return 0;
}

int terminate(void*, void*, int) __asm__("_ZN5Probe16OnAppTerminatingERN3Osp3App11AppRegistryEb");
int terminate(void* self, void* data, int forced) {
    if (self != &app || !data || data != registry || forced) return 0;
    unsigned char record[] = {level, ++saves};
    File file = fopen("progress.tmp", "wb");
    if (!file) return 0;
    int written = fwrite(record, sizeof(record), 1, file) == 1;
    return !fclose(file) && written && !rename("progress.tmp", slot);
}
