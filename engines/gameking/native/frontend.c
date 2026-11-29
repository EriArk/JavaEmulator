/* SPDX-License-Identifier: GPL-3.0-only */
#include <stdbool.h>
#include <string.h>

static int screen_width, screen_height;
static bool color, microvision, brick, ball, tiger, rzone, gamecom, vsmile, leapster;
static void poll_panel(int buttons);
static short frontend_input(unsigned port, unsigned device, unsigned index, unsigned id);
#define FRONTEND_POLL poll_panel
#define FRONTEND_INPUT (microvision || brick || ball || tiger || rzone || gamecom || vsmile || leapster)
extern bool gameking_environment(unsigned, void *, const char *);
static bool load_game(const char *, const char *);
#define W screen_width
#define H screen_height
#define FRONTEND_PIXEL_CAPACITY (557 * 360)
#define FRONTEND_XRGB8888
#define FRONTEND_FRAME_PERIOD_NS (color ? 25439996LL : 16666667LL)
#define FRONTEND_OPEN_CARTRIDGE load_game
#define FRONTEND_ENVIRONMENT(cmd, data) gameking_environment(cmd, data, save_dir)
#define JNI_METHOD(name) Java_io_github_eriark_abyssme_gameking_GameKingCore_##name
#define CORE_TAG "AbyssGameKing"
enum { RATE = 48000 };
#include "../../handheld/native/frontend.h"

static bool load_game(const char *path, const char *saves) {
    (void)saves;
    const char *base = strrchr(path, '/');
    base = base ? base + 1 : path;
    bool hartung = !strcmp(base, "gmaster.cmd");
    bool epoch = !strcmp(base, "gamepock.cmd");
    leapster = !strcmp(base, "leapster.cmd");
    vsmile = !strcmp(base, "vsmile.cmd");
    gamecom = !strcmp(base, "gamecom.cmd");
    ball = !strcmp(base, "gnw_ball.cmd");
    tiger = !strcmp(base, "tbatmana.cmd");
    int rzone_width = !strcmp(base, "rztoshden.cmd") ? 464 : !strcmp(base, "rzbatfor.cmd") ? 456 :
            !strcmp(base, "rzindy500.cmd") ? 475 : 0;
    rzone = rzone_width != 0;
    brick = !strcmp(base, "brke23p2.cmd");
    microvision = !strcmp(base, "microvsn.cmd");
    color = !strcmp(base, "gamekin3.cmd");
    screen_width = leapster ? 160 : vsmile ? 320 : gamecom ? 200 : rzone ? rzone_width : tiger ? 493 : ball ? 557 : brick ? 252 : microvision ? 16 : epoch ? 75 : hartung ? 61 : color ? 160 : 48;
    screen_height = leapster ? 160 : vsmile ? 240 : gamecom ? 160 : (brick || ball || tiger || rzone) ? 360 : microvision ? 16 : epoch || hartung ? 64 : color ? 160 : 32;
    return retro_load_game(&(struct retro_game_info){.path = path});
}

#define FRONTEND_STATE_FILE "slot.gamekingstate"
#include "../../handheld/native/checkpoint.h"

// MAME binds the twelve membrane switches to these keyboard keys explicitly.
// Keep the paddle where the player releases it, as on the physical knob.
extern void gameking_keyboard(bool down, unsigned key);
static atomic_int paddle_position = 128;
static int previous_keys;
// The console scans the resistive grid across several guest frames. Keep short
// Android taps visible to that scan and queue a release between successive taps.
static pthread_mutex_t pen_lock = PTHREAD_MUTEX_INITIALIZER;
static int pen_events[64], pen_head, pen_count, pen_hold;
static int current_cell = -1;
static int previous_cell = -1;
extern void abyss_leapster_pen(int position);
static void poll_pen(void) {
    pthread_mutex_lock(&pen_lock);
    if (pen_hold > 0) pen_hold--;
    if (pen_count && !pen_hold) {
        int next = pen_events[pen_head];
        pen_head = (pen_head + 1) % 64;
        pen_count--;
        pen_hold = next < 0 ? (leapster ? 8 : 2) : current_cell < 0 ? (leapster ? 6 : 5) : 1;
        current_cell = next;
    }
    int cell = current_cell;
    pthread_mutex_unlock(&pen_lock);
    if (leapster) { abyss_leapster_pen(cell); return; }
    if (cell == previous_cell) return;
    unsigned old = previous_cell < 0 ? 0 : previous_cell;
    unsigned next = cell < 0 ? 0 : cell;
    for (int bit = 0; bit < 8; bit++)
        if ((old ^ next) & (1 << bit)) gameking_keyboard((next & (1 << bit)) != 0, '0' + bit);
    if ((cell < 0) != (previous_cell < 0)) gameking_keyboard(cell >= 0, 'z');
    previous_cell = cell;
}
JNIEXPORT void JNICALL JNI_METHOD(pen)(JNIEnv *env, jclass cls, jint cell) {
    pthread_mutex_lock(&pen_lock);
    int last = (pen_head + pen_count + 63) % 64;
    if (pen_count && ((cell < 0) == (pen_events[last] < 0)))
        pen_events[last] = cell;
    else if (pen_count < 64) {
        pen_events[(pen_head + pen_count) % 64] = cell;
        pen_count++;
    } else pen_events[last] = cell;
    pthread_mutex_unlock(&pen_lock);
}
extern int abyss_gamecom_display_slot(void);
JNIEXPORT jint JNICALL JNI_METHOD(displaySlot)(JNIEnv *env, jclass cls) {
    return abyss_gamecom_display_slot();
}
static void poll_panel(int buttons) {
    if (!FRONTEND_INPUT) return;
    static const unsigned membrane[16] = {'q','2','3','w',0,0,0,0,'e','1','a','s','d','z','x','c'};
    // SDL/libretro arrow keys are Up 273, Down 274, Right 275, Left 276.
    static const unsigned brick_keys[16] = {'p',0,'m','s',0,274,276,275,'a'};
    static const unsigned ball_keys[16] = {[0]='2', [2]='t', [6]=276, [7]=275, [8]='1', [9]='c'};
    static const unsigned tiger_keys[16] = {[4]=273, [5]=274, [8]='a', [2]='m', [3]='s', [0]='v', [9]='p', [1]='c'};
    static const unsigned rzone_keys[16] = {'b','d','m','s',273,274,276,275,'a','c','v','p','o','q'};
    static const unsigned gamecom_keys[16] = {'b','d','m','v',273,274,276,275,'a','c','s',0,'n'};
    if (gamecom || leapster) poll_pen();
    static const unsigned leapster_keys[16] = {[0]='b', [2]='m', [3]='p', [4]=273, [5]=274, [6]=276, [7]=275, [8]='a', [9]='h'};
    static const unsigned vsmile_keys[16] = {'r','y','q','x',273,274,276,275,'o','b','g','h'};
    const unsigned *keys = leapster ? leapster_keys : vsmile ? vsmile_keys : gamecom ? gamecom_keys : rzone ? rzone_keys : tiger ? tiger_keys : ball ? ball_keys : brick ? brick_keys : membrane;
    if (brick && (buttons & (1 << 4))) buttons |= 1 << 8; // Up doubles as Rotate.
    for (int i = 0; i < 16; ++i) {
        int mask = 1 << i;
        if (keys[i] && ((previous_keys ^ buttons) & mask))
            gameking_keyboard((buttons & mask) != 0, keys[i]);
    }
    previous_keys = buttons;
    if (!microvision) return;
    int direction = !!(buttons & (1 << 7)) - !!(buttons & (1 << 6));
    if (direction) {
        int value = atomic_load(&paddle_position) + direction * 4;
        atomic_store(&paddle_position, value < 0 ? 0 : value > 255 ? 255 : value);
    }
}
static short frontend_input(unsigned port, unsigned device, unsigned index, unsigned id) {
    if (microvision && port == 0 && device == 5 && index == 0 && id == 0)
        return (short)(atomic_load(&paddle_position) * 257 - 32768);
    return 0;
}
JNIEXPORT void JNICALL JNI_METHOD(paddle)(JNIEnv *env, jclass cls, jint position) {
    atomic_store(&paddle_position, position);
}
