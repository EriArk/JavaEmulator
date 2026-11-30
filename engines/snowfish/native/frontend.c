/* SPDX-License-Identifier: GPL-3.0-only */
#include <stdbool.h>
#include <stdint.h>
#include <stdatomic.h>
static int16_t frontend_input(unsigned, unsigned, unsigned, unsigned);
static void poll_phone(unsigned);
static bool open_game(const char *, const char *);
#define JNI_METHOD(name) Java_io_github_eriark_abyssme_snowfish_SnowFishCore_##name
#define CORE_TAG "AbyssSnowFish"
#define FRONTEND_XRGB8888
#define FRONTEND_INPUT 1
#define FRONTEND_POLL poll_phone
#define FRONTEND_OPEN_CARTRIDGE open_game
#define FRONTEND_STATE_FILE "slot.sfastate"
enum { W = 240, H = 320, RATE = 44100 };
#include "../../handheld/native/frontend.h"
#include "../../handheld/native/checkpoint.h"

/* SDL/libretro keyboard identifiers for Up, Down, Left, Right, OK, LSK, RSK and Menu. */
static const int phone_symbols[] = {273,274,276,275,13,'z','x','m'};
static atomic_uint held_keys, tapped_keys;
static unsigned sampled_keys;

static bool open_game(const char *path, const char *dir) {
    atomic_store(&held_keys,0);
    atomic_store(&tapped_keys,0);
    sampled_keys = 0;
    if (setenv("SF_FREE_PLAY","0",1) || setenv("SF_OFFLINE_HTTP","0",1) || setenv("TMPDIR",dir,1)) return false;
    return retro_load_game(&(struct retro_game_info){.path=path});
}
static void poll_phone(unsigned unused) {
    sampled_keys = atomic_load(&held_keys) | atomic_exchange(&tapped_keys,0);
}
static int16_t frontend_input(unsigned port, unsigned device, unsigned index, unsigned key) {
    if (port || index || device != 3) return 0;
    if (key >= '0' && key <= '9') return (sampled_keys >> (key-'0')) & 1;
    for (unsigned i=0; i<sizeof(phone_symbols)/sizeof(*phone_symbols); i++)
        if (key == (unsigned)phone_symbols[i]) return (sampled_keys >> (10+i)) & 1;
    return 0;
}
JNIEXPORT void JNICALL JNI_METHOD(phoneKey)(JNIEnv *env,jclass cls,jint key,jboolean down) {
    unsigned id;
    if (key >= '0' && key <= '9') id = key-'0';
    else if (key >= -8 && key <= -1) id = 10+(-1-key);
    else return;
    unsigned bit = 1u << id;
    if (down) {
        atomic_fetch_or(&held_keys,bit);
        atomic_fetch_or(&tapped_keys,bit);
    } else atomic_fetch_and(&held_keys,~bit);
}
