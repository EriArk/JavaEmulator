/* SPDX-License-Identifier: GPL-3.0-only */
#include "api.h"
#include <assert.h>
#include <stdio.h>
#include <stdlib.h>

#define SYS(id, ...) storage(API_##id, (uint32_t[]){__VA_ARGS__})
static uint32_t path(const char *name) {
    uint32_t target = VM_BASE + 1024;
    for (unsigned i = 0; i <= strlen(name); ++i) write16(target + i * 2, name[i]);
    return target;
}

static void files(const char *root) {
    assert(drives_open(root));
    assert(SYS(file_open, path("C:\\..\\outside"), 4) == UINT32_MAX);
    assert(SYS(file_open, path("Z:/outside"), 1) == UINT32_MAX);
    assert(SYS(file_open, path("e:/link/file"), 4) == UINT32_MAX);
    assert(SYS(file_open, path("c:/link"), 4) == UINT32_MAX);
    assert(SYS(file_open, path("c:/missing/file"), 4) == UINT32_MAX);
    assert(SYS(file_mkdir, path("d:/games")) == 0);
    unsigned handle = SYS(file_open, path("D:\\games\\save.dat"), 4);
    assert(handle == 1);
    uint32_t src = VM_BASE, count = VM_BASE + 16;
    write32(src, 0x12345678);
    assert(SYS(file_write, handle, VM_TOP - 2, 4, count) == 0);
    assert(!read32(count));
    assert(SYS(file_close, handle) == UINT32_MAX && !drives_busy());
    handle = SYS(file_open, path("D:\\games\\save.dat"), 4);
    assert(handle == 1);
    assert(SYS(file_write, handle, src, 4, count) == 4 && read32(count) == 4);
    assert(SYS(file_commit, handle) == 0);
    assert(SYS(file_seek, handle, -2, 3) == 0);
    assert(SYS(file_tell, handle) == 2);
    assert(SYS(file_seek, handle, -7, 2) == UINT32_MAX);
    assert(SYS(file_close, handle) == 0);
    assert(!drives_busy());
    assert(drives_close());
    // A replacement that exceeds the file cap must not publish even its valid prefix.
    assert(drives_open(root));
    handle = SYS(file_open, path("d:/games/save.dat"), 4);
    assert(handle == 1 && SYS(file_write, handle, src, 2, count) == 2);
    assert(SYS(file_seek, handle, 8 * 1024 * 1024, 1) == 0);
    assert(SYS(file_write, handle, src, 4, count) == 0 && !read32(count));
    assert(SYS(file_commit, handle) == UINT32_MAX);
    assert(!drives_close() && !drives_busy());
    assert(drives_open(root));
    handle = SYS(file_open, path("d:/games/save.dat"), 1);
    assert(handle == 1 && drives_busy());
    assert(SYS(file_write, handle, src, 4, count) == 0);
    assert(SYS(file_getfilesize, handle, count) == 0 && read32(count) == 4);
    assert(SYS(file_read, handle, src + 4, 16, count) == 4);
    assert(read32(src + 4) == 0x12345678);
    assert(SYS(file_read, handle, src + 4, 16, count) == 0);
    assert(SYS(file_close, handle) == 0);
    assert(SYS(file_delete, path("d:/games/save.dat")) == 0);
    assert(SYS(file_get_attributes, path("d:/games/save.dat")) == UINT32_MAX);
    // A conflicting directory must not be overwritten, or reported as a successful save.
    handle = SYS(file_open, path("d:/games/busy"), 4);
    assert(handle == 1 && SYS(file_mkdir, path("d:/games/busy")) == 0);
    assert(SYS(file_close, handle) == UINT32_MAX && drives_busy());
    assert(!drives_close() && !drives_busy());

    // A guest fault is not a clean exit. Discard the unfinished replacement.
    assert(drives_open(root));
    handle = SYS(file_open, path("c:/current"), 4);
    assert(handle == 1 && SYS(file_write, handle, src, 4, count) == 4);
    assert(drives_close() && !drives_busy());
    assert(drives_open(root));
    handle = SYS(file_open, path("c:/current"), 4);
    assert(handle == 1 && SYS(file_write, handle, src, 2, count) == 2);
    vm_fail("Test guest fault");
    assert(!drives_close() && !drives_busy());
    assert(drives_open(root));
    handle = SYS(file_open, path("c:/current"), 1);
    assert(handle == 1 && SYS(file_getfilesize, handle, count) == 0 && read32(count) == 4);
    assert(drives_close());
}

static void audio(void) {
    uint32_t a = VM_BASE;
    uint32_t samples = 1600;
    uint8_t *p = mem(a);
    memcpy(p, "RIFF", 4);
    write32(a + 4, 36 + samples);
    memcpy(p + 8, "WAVEfmt ", 8);
    write32(a + 16, 16);
    write16(a + 20, 1);
    write16(a + 22, 1);
    write32(a + 24, 8000);
    write32(a + 28, 8000);
    write16(a + 32, 1);
    write16(a + 34, 8);
    memcpy(p + 36, "data", 4);
    write32(a + 40, samples);
    for (unsigned i = 0; i < samples; ++i) p[44 + i] = i;
    uint32_t args[] = {a, samples + 44, 13, 0, 0, 0};
    assert(sound(API_audio_bytes_duration, args) == 200);
    vm.voice.volume = 6;
    assert(sound(API_audio_play_bytes, args) == 0);
    int16_t pcm[2 * MRE_SAMPLES];
    assert(!mix_frame(pcm));
    assert(pcm[0] == -32768 && pcm[0] == pcm[1] && pcm[40] != pcm[0]);
    assert(!sound(API_audio_pause, args));
    assert(!mix_frame(pcm) && !pcm[0] && vm.voice.position == MRE_SAMPLES);
    assert(!sound(API_audio_resume, args));
    assert(!mix_frame(pcm) && vm.voice.position == 2 * MRE_SAMPLES);
    assert(!sound(API_audio_stop_all, args));
    assert(!vm.voice.length);
    write32(a + 40, samples + 1);
    assert(sound(API_audio_play_bytes, args) == UINT32_MAX);
}

static void layers(void) {
    vm.heap = VM_BASE + 4096;
    assert(!vm_alloc(UINT32_MAX));
    uint32_t memory = vm_alloc(16);
    write32(memory, 42);
    uint32_t moved = vm_resize(memory, 128);
    assert(moved && read32(moved) == 42 && vm_allocations_valid(&vm));
    vm_free(moved);
    assert(vm.count == 0);
    uint32_t a[] = {0, 0, 8, 8, UINT32_MAX};
    uint32_t h = graphics(API_graphic_create_layer, a);
    uint32_t buf = graphics(API_graphic_get_layer_buffer, &h);
    vm_free(buf); // a live graphics allocation cannot be freed through libc
    assert(vm.count == 1 && valid_layers(&vm));
    graphics(API_graphic_reset_clip, a);
    uint32_t draw[] = {buf, -2, -2, 5, 5, 0x1234, 0xabcd};
    graphics(API_graphic_fill_rect, draw);
    assert(read16(buf) == 0xabcd && read16(buf + 4) == 0x1234 && !read16(buf + 6));
    graphics(API_graphic_delete_layer, &h);
    assert(!vm.count);
    assert(resources(API_graphic_load_image, (uint32_t[]){VM_TOP - 1, 16}) == UINT32_MAX);
    // 2x1, one-bit index, run of two yellow pixels.
    uint8_t test[] = {0x34,1,16,0,0,1,32,0,2,128,2,0,0,0,0,0,1,0,0,0,224,255,1,1};
    memcpy(mem(VM_BASE), test, sizeof(test));
    uint32_t req[] = {VM_BASE, sizeof(test)};
    h = resources(API_graphic_load_image, req);
    assert(h == 1 && read32(vm.layer[0].data) == 0xffe0ffe0);
    graphics(API_graphic_release_canvas, &h);
    mem(VM_BASE)[22] = 2; // runs past the last pixel
    assert(resources(API_graphic_load_image, req) == UINT32_MAX);
    assert(!vm.count);
}

int main(int argc, char **argv) {
    assert(argc == 2);
    files(argv[1]);
    layers();
    audio();
    puts("MRE storage, guest memory, clipped RGB565, indexed images and WAV passed");
    return 0;
}
