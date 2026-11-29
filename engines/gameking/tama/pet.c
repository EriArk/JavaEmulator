/* SPDX-License-Identifier: GPL-3.0-or-later */
#include <jni.h>
#include <stdint.h>
#include <string.h>
#include "vendor/cpu.c"
#include "vendor/hw.h"

static u12_t program[8192];
static uint8_t display[512], icons, held, tone_on;
static unsigned frequency, phase, overshoot;
static void pixel(u8_t x0, u8_t y0, bool_t lit) { display[y0 * 32 + x0] = lit != 0; }
static void icon(u8_t id, bool_t lit) {
    if (lit) icons |= 1 << id;
    else icons &= ~(1 << id);
}
static void freq(u32_t dhz) { frequency = dhz; }
static void buzzer(bool_t on) { tone_on = on; }
static bool_t quiet(log_level_t level) { return 0; }
static void discard(log_level_t level, char *msg, ...) {}
static timestamp_t clock_ticks(void) { return tick_counter; }
static hal_t hal = {.get_timestamp=clock_ticks, .is_log_enabled=quiet, .log=discard,
    .set_lcd_matrix=pixel, .set_lcd_icon=icon, .set_frequency=freq, .play_frequency=buzzer};
hal_t *g_hal = &hal;

// Keep the emulated chip, timer phases and pending instruction cycles together.
// Host pointers, the ROM and the Android wall clock never enter this structure.
#define CHIP_FIELDS(F) F(pc) F(x) F(y) F(a) F(b) F(np) F(sp) F(flags) F(memory) F(inputs) F(interrupts) \
    F(call_depth) F(clk_timer_2hz_timestamp) F(clk_timer_4hz_timestamp) F(clk_timer_8hz_timestamp) \
    F(clk_timer_16hz_timestamp) F(clk_timer_32hz_timestamp) F(clk_timer_64hz_timestamp) \
    F(clk_timer_128hz_timestamp) F(clk_timer_256hz_timestamp) F(prog_timer_timestamp) \
    F(prog_timer_enabled) F(prog_timer_data) F(prog_timer_rld) F(tick_counter) F(cpu_halted) \
    F(cpu_frequency) F(scaled_cycle_accumulator) F(previous_cycles) F(display) F(icons) \
    F(held) F(tone_on) F(frequency) F(phase) F(overshoot)
#define MEMBER(v) __typeof__(v) v;
struct chip { CHIP_FIELDS(MEMBER) };
static void capture(struct chip *s) {
#define STORE(v) memcpy(&s->v, &v, sizeof(v));
    CHIP_FIELDS(STORE)
}
static void restore(const struct chip *s) {
#define LOAD(v) memcpy(&v, &s->v, sizeof(v));
    CHIP_FIELDS(LOAD)
}
static void keys(unsigned mask) {
    for (int i=0; i<3; i++)
        if ((held ^ mask) & (1 << i)) hw_set_button(i, (mask >> i) & 1);
    held = mask;
}
static int run_ticks(unsigned ticks) {
    if (overshoot >= ticks) { overshoot -= ticks; return 1; }
    ticks -= overshoot;
    unsigned start = tick_counter;
    while (tick_counter-start < ticks) {
        // While halted only the next peripheral edge can change chip state.
        if (cpu_halted && !previous_cycles) {
            unsigned skip = 128 - (tick_counter - clk_timer_256hz_timestamp) % 128;
            if (prog_timer_enabled) {
                unsigned prog = 128 - (tick_counter - prog_timer_timestamp) % 128;
                if (prog < skip) skip = prog;
            }
            unsigned remaining = ticks - (tick_counter-start);
            if (skip > remaining) skip = remaining;
            if (skip > 5) tick_counter += skip - 5;
        }
        if (cpu_step()) return 0;
    }
    overshoot = tick_counter - start - ticks;
    return 1;
}
#define JNI(n) Java_io_github_eriark_abyssme_gameking_TamaCore_##n
JNIEXPORT jboolean JNICALL JNI(open)(JNIEnv *env,jclass cls,jbyteArray rom,jbyteArray snapshot) {
    static struct chip initial;
    static int initialized;
    if ((*env)->GetArrayLength(env,rom) != 12288) return 0;
    if (!initialized) { capture(&initial); initialized=1; }
    restore(&initial);
    jbyte *r = (*env)->GetByteArrayElements(env,rom,NULL);
    if (!r) return 0;
    memset(program,0,sizeof(program));
    for (unsigned i=0; i<6144; i++) program[i]=((uint8_t)r[i*2] << 8) | (uint8_t)r[i*2+1];
    (*env)->ReleaseByteArrayElements(env,rom,r,JNI_ABORT);
    cpu_init(program,NULL,32768); hw_init(); cpu_set_speed(0);
    if (snapshot) {
        if ((*env)->GetArrayLength(env,snapshot)!=sizeof(struct chip)) return 0;
        struct chip s;
        (*env)->GetByteArrayRegion(env,snapshot,0,sizeof(s),(jbyte*)&s);
        if (s.pc>=8192 || s.cpu_frequency!=OSC1_FREQUENCY || s.overshoot>64) return 0;
        restore(&s); keys(0);
    }
    return 1;
}
JNIEXPORT jbyteArray JNICALL JNI(save)(JNIEnv *env,jclass cls) {
    struct chip s = {0}; capture(&s);
    jbyteArray out=(*env)->NewByteArray(env,sizeof(s));
    if (out) (*env)->SetByteArrayRegion(env,out,0,sizeof(s),(jbyte*)&s);
    return out;
}
JNIEXPORT jint JNICALL JNI(run)(JNIEnv *env,jclass cls,jint ticks,jint mask,jshortArray audio) {
    keys(mask);
    if (audio) {
        jsize n=(*env)->GetArrayLength(env,audio);
        jshort *pcm=(*env)->GetShortArrayElements(env,audio,NULL);
        if (!pcm) return -1;
        int done=0, ok=1;
        for (int i=0; i<n; i++) {
            int target=(int)((int64_t)(i+1)*ticks/n);
            if (!run_ticks(target-done)) { ok=0; memset(pcm+i,0,(n-i)*sizeof(*pcm)); break; }
            done=target;
            phase=(phase+frequency)%160000;
            pcm[i]=tone_on ? (phase<80000 ? 3600 : -3600) : 0;
        }
        (*env)->ReleaseShortArrayElements(env,audio,pcm,0);
        if (!ok) return -1;
    } else if (!run_ticks(ticks)) return -1;
    return icons;
}
JNIEXPORT void JNICALL JNI(lcd)(JNIEnv *env,jclass cls,jbyteArray out) {
    (*env)->SetByteArrayRegion(env,out,0,512,(jbyte*)display);
}
