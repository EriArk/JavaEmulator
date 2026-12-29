/* SPDX-License-Identifier: GPL-3.0-only */
/* A single silent 4-channel pattern, generated without any song data. */
#include <xmp.h>
#include <assert.h>
#include <stdio.h>
#include <string.h>

int main(void) {
    unsigned char mod[1084 + 1024] = {0};
    mod[950] = 1;
    memcpy(&mod[1080], "M.K.", 4);
    xmp_context c = xmp_create_context();
    assert(c);
    assert(xmp_load_module_from_memory(c, mod, sizeof(mod)) == 0);
    assert(xmp_start_player(c, 22050, 0) == 0);
    short buffer[512];
    memset(buffer, 0xaf, sizeof(buffer));
    assert(xmp_play_buffer(c, buffer, sizeof(buffer), 0) == 0);
    for (int i = 0; i < 512; ++i) assert(buffer[i] == 0);
    xmp_restart_module(c);
    xmp_end_player(c);
    xmp_release_module(c);
    xmp_free_context(c);
    puts("xmp-lite synthetic silent MOD passed");
}
