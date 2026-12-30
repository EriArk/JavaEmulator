/* SPDX-License-Identifier: GPL-3.0-only */
#include "api.h"
#include <assert.h>
#include <stdio.h>
#include <stdlib.h>
#include <unistd.h>

#define SYS(id, ...) storage(API_##id, (uint32_t[]){__VA_ARGS__})
static uint32_t path(const char *name) {
    uint32_t target = VM_BASE + 1024;
    for (unsigned i = 0; i <= strlen(name); ++i) write16(target + i * 2, name[i]);
    return target;
}

static uint32_t wide_path(const uint16_t *name) {
    uint32_t target = VM_BASE + 1024;
    for (unsigned i = 0; ; ++i) {
        write16(target + 2 * i, name[i]);
        if (!name[i]) return target;
    }
}

static void companion_files(const char *root) {
    assert(drives_open(root));
    unsigned data = VM_BASE + 2048, count = data + 4;
    assert(!SYS(file_mkdir, path("d:/Album")));
    const uint16_t *names[] = {u"d:/Album/Ж.LrC", u"d:/Album/Ж.LRC"};
    for (unsigned i = 0; i < 2; ++i) {
        // Creating the second spelling must not truncate the first file.
        unsigned f = SYS(file_open, wide_path(names[i]), 4);
        write32(data, 100 + i);
        assert(f == 1 && SYS(file_write, f, data, 4, count) == 4 && !SYS(file_close, f));
        uint32_t alternate = wide_path(u"D:\\Album\\Ж.lrc");
        assert(SYS(file_delete, alternate) == UINT32_MAX);
        if (!i) {
            assert(SYS(file_get_attributes, alternate) == 0x20);
            f = SYS(file_open, alternate, 1);
            write32(data, 0);
            assert(f == 1 && SYS(file_read, f, data, 4, count) == 4 && read32(data) == 100);
            assert(!SYS(file_close, f));
            assert(SYS(file_open, wide_path(u"d:/Album/ж.lrc"), 1) == UINT32_MAX);
            assert(SYS(file_open, wide_path(u"d:/album/Ж.lrc"), 1) == UINT32_MAX);
        } else {
            assert(SYS(file_get_attributes, alternate) == UINT32_MAX);
            assert(SYS(file_open, alternate, 1) == UINT32_MAX);
        }
    }
    for (unsigned i = 0; i < 2; ++i) {
        unsigned f = SYS(file_open, wide_path(names[i]), 1);
        assert(f == 1 && SYS(file_read, f, data, 4, count) == 4 && read32(data) == 100 + i);
        assert(!SYS(file_close, f));
    }
    char link[4096];
    int n = snprintf(link, sizeof(link), "%s/fs/d/Album/Link", root);
    assert(n > 0 && (unsigned)n < sizeof(link) && !symlink("Ж.LrC", link));
    assert(SYS(file_open, path("d:/Album/link"), 1) == UINT32_MAX);
    assert(SYS(file_get_attributes, path("d:/Album/link")) == UINT32_MAX);
    assert(SYS(file_get_attributes, path("d:/album")) == UINT32_MAX);
    assert(!drives_busy() && drives_close());
}

static void signed_format(void) {
    uint32_t dst = VM_BASE + 2048, fmt = VM_BASE + 1024, list = VM_BASE + 4100;
    uint32_t args[8] = {dst, fmt, (uint32_t)-25};
    double half = 0.5, zero = 0;
    strcpy((char *)mem(fmt), "%+05d/%0+6.1f/%+g");
    memcpy(args + 4, &half, 8);
    memcpy(args + 6, &zero, 8);
    const char direct[] = "-0025/+000.5/+0";
    assert(standard(API_sprintf, args) == sizeof(direct) - 1);
    assert(!memcmp(mem(dst), direct, sizeof(direct)));

    // A va_list starting on an odd word skips it before the first double.
    args[2] = list;
    half = -half;
    memcpy(mem(list + 4), &half, 8);
    write32(list + 12, 4);
    write32(list + 16, 3);
    strcpy((char *)mem(fmt), "%+.1f/%+i/%02d%%");
    const char via_list[] = "-0.5/+4/03%";
    assert(standard(API_vsprintf, args) == sizeof(via_list) - 1);
    assert(!memcmp(mem(dst), via_list, sizeof(via_list)));
    strcpy((char *)mem(fmt), "%+257d");
    assert(standard(API_sprintf, args) == UINT32_MAX);
    strcpy((char *)mem(fmt), "%+.21f");
    assert(standard(API_vsprintf, args) == UINT32_MAX);
    strcpy((char *)mem(fmt), "%+s");
    assert(standard(API_sprintf, args) == UINT32_MAX);
    assert(!memcmp(mem(dst), via_list, sizeof(via_list)));
}

static void unicode_files(const char *root) {
    assert(drives_open(root));
    unsigned out = VM_BASE + 2048, count = out + 1024;
    DriveOutput output;
    assert(!SYS(file_mkdir, wide_path(u"d:\\Ж\\")));
    unsigned f = SYS(file_open, wide_path(u"d:\\Ж\\一é.WAV"), 4);
    write32(out, 0x12345678);
    assert(f == 1 && SYS(file_write, f, out, 4, count) == 4 && !SYS(file_commit, f));
    drives_started();
    assert(drives_checkpoint(&output) && output.handle == f && !strcmp(output.path, "d:/Ж/一é.WAV"));
    assert(!SYS(file_close, f));
    assert(SYS(find_first, wide_path(u"d:/Ж/?.wav"), out) == UINT32_MAX);
    unsigned h = SYS(find_first, wide_path(u"d:/Ж/??.wav"), out);
    assert(h != UINT32_MAX && !memcmp(mem(out), u"一é.WAV", sizeof(u"一é.WAV")));
    assert(read32(out + 520) == 4 && !SYS(find_close, h));
    h = SYS(find_first_ext, wide_path(u"d:/Ж/*é.wav"), out);
    assert(h != UINT32_MAX && !memcmp(mem(out), u"一é.WAV", sizeof(u"一é.WAV")));
    for (unsigned i = 520; i < 531; ++i) assert(!mem(out)[i]);  // No invented 8.3 alias.
    assert(mem(out)[531] == 0x20 && read32(out + 580) == 4 && !SYS(find_close_ext, h));
    f = SYS(file_open, wide_path(u"d:/Ж/一é.WAV"), 1);
    assert(f == 1 && SYS(file_read, f, out, 4, count) == 4 && read32(out) == 0x12345678);
    assert(!SYS(file_close, f) && !SYS(file_delete, wide_path(u"d:/Ж/一é.WAV")));

    // Host-only names must not be returned with a replacement character.
    const char *invalid[] = {"\xc1\x81", "\xe0\x81\x81", "\xe1\x80", "\xed\xa0\x80", "\xf0\x90\x80\x80"};
    for (unsigned i = 0; i < sizeof(invalid) / sizeof(invalid[0]); ++i) {
        char file[4096];
        int n = snprintf(file, sizeof(file), "%s/fs/d/Ж/%s", root, invalid[i]);
        assert(n > 0 && (unsigned)n < sizeof(file));
        FILE *fp = fopen(file, "wbx");
        assert(fp && !fclose(fp));
    }
    assert(SYS(find_first_ext, wide_path(u"d:/Ж/*.*"), out) == UINT32_MAX);

    // A 255-byte component fits on disk, but its drive prefix no longer
    // fits in a live-output record. One more byte must fail before creating it.
    uint32_t name = path("d:/");
    for (unsigned i = 3; i < 88; ++i) write16(name + 2 * i, 0x4e00);
    write16(name + 176, 0);
    f = SYS(file_open, name, 4);
    assert(f == 1 && SYS(file_write, f, out, 4, count) == 4 && !SYS(file_commit, f));
    drives_started();
    assert(!drives_checkpoint(&output) && !SYS(file_close, f));
    write16(name + 176, 'x');
    write16(name + 178, 0);
    assert(SYS(file_open, name, 4) == UINT32_MAX);
    write16(name + 6, 0xd800);
    write16(name + 8, 0);
    assert(SYS(file_open, name, 4) == UINT32_MAX);
    assert(!drives_busy() && drives_close());
}

static void search_files(const char *root) {
    assert(drives_open(root));
    unsigned out = VM_BASE + 2048, other = out + 1024;
    assert(SYS(get_exec_filename, out) == 0);
    assert(!memcmp(mem(out), mem(path("C:\\game.vxp")), 24));
    assert(SYS(get_path, out, other) == 0 && !memcmp(mem(other), mem(path("C:\\")), 8));
    assert(SYS(get_path, out, VM_TOP - 6) == UINT32_MAX);
    assert(SYS(get_exec_filename, VM_TOP - 2) == UINT32_MAX);
    assert(SYS(file_mkdir, path("d:\\songs\\")) == 0);
    assert(SYS(file_mkdir, path("d:/songs/empty")) == 0);
    unsigned f = SYS(file_open, path("d:/songs/a.WAV"), 4);
    assert(f == 1 && SYS(file_write, f, out, 24, other) == 24 && SYS(file_close, f) == 0);
    assert(SYS(find_first, path("C:/*"), out) == UINT32_MAX); // only a symlink
    assert(SYS(find_first, path("E:/link/*"), out) == UINT32_MAX);
    assert(SYS(find_first_ext, path("E:/../*"), out) == UINT32_MAX);
    assert(SYS(find_first, path("D:/songs/*.wav"), VM_TOP - 523) == UINT32_MAX);
    assert(SYS(find_first_ext, path("D:/songs/*"), VM_TOP - 591) == UINT32_MAX);
    assert(!drives_busy());
    write32(out + 524, 0xdeadcafe);
    unsigned a = SYS(find_first, path("d:/songs/*.wa*"), out);
    assert(a != UINT32_MAX && !memcmp(mem(out), mem(path("a.WAV")), 12));
    assert(read32(out + 520) == 24 && read32(out + 524) == 0xdeadcafe);
    assert(SYS(find_next, a, out) == UINT32_MAX && drives_busy());
    assert(SYS(find_close_ext, a) == UINT32_MAX);
    unsigned b = SYS(find_first_ext, path("D:\\songs\\*.*"), other);
    assert(b != UINT32_MAX && a != b);
    assert(SYS(find_close, a) == 0 && SYS(find_close, a) == UINT32_MAX && drives_busy());
    assert(SYS(find_next_ext, b, VM_TOP - 2) == UINT32_MAX);
    unsigned found = 0;
    for (int i = 0; i < 2; i++) {
        if (i) assert(SYS(find_next_ext, b, other) == 0);
        assert(read32(other + 584) == 'D');
        if (mem(other)[531] == 0x10) {
            assert(!memcmp(mem(other), mem(path("empty")), 12) && !read32(other + 580));
            found |= 1;
        } else {
            assert(mem(other)[531] == 0x20 && read32(other + 580) == 24);
            assert(!memcmp(mem(other + 528), "WAV", 3));
            found |= 2;
        }
    }
    assert(found == 3 && SYS(find_next_ext, b, other) == UINT32_MAX);
    assert(SYS(find_close_ext, b) == 0 && !drives_busy());
    assert(SYS(find_first_ext, path("D:/songs/?.wav"), other) != UINT32_MAX);
    assert(drives_close() && !drives_busy()); // abandoned cursor
    assert(drives_open(root) && SYS(find_next_ext, b, other) == UINT32_MAX);
    assert(drives_close());
    assert(standard(API_wstrcpy, (uint32_t[]){out, path("abc")}) == 3);
    assert(standard(API_wstrcat, (uint32_t[]){out, path("def")}) == 6);
    assert(!standard(API_wstrcmp, (uint32_t[]){out, path("abcdef")}));
    assert(standard(API_wstrcmp, (uint32_t[]){out, path("abcd")}));
    write16(VM_TOP - 2, 'x');
    assert(standard(API_wstrcat, (uint32_t[]){VM_TOP - 2, out}) == UINT32_MAX);
    assert(standard(API_wstrcpy, (uint32_t[]){out, VM_TOP - 2}) == UINT32_MAX);
    assert(standard(API_wstrcpy, (uint32_t[]){VM_TOP - 2, out}) == UINT32_MAX);
    assert(read16(VM_TOP - 2) == 'x');
}

static void checkpoint_output(const char *root) {
    assert(drives_open(root));
    DriveOutput output;
    unsigned data = VM_BASE + 4096, count = data + 8;
    write32(data, 0x12345678);
    assert(drives_checkpoint(&output) && !output.handle);
    unsigned f = SYS(file_open, path("e:\\events.txt"), 4);
    assert(f == 1 && SYS(file_write, f, data, 4, count) == 4);
    assert(SYS(file_commit, f) == 0);
    drives_started();
    assert(drives_checkpoint(&output) && output.handle == f);
    assert(!strcmp(output.path, "e:/events.txt"));
    unsigned other = SYS(file_open, path("e:/events.txt"), 1);
    assert(other == 2 && !drives_checkpoint(&output));
    assert(SYS(file_close, other) == 0);
    unsigned search = SYS(find_first, path("e:/*.txt"), data + 64);
    assert(search != UINT32_MAX && !drives_checkpoint(&output));
    assert(SYS(find_close, search) == 0 && drives_checkpoint(&output));
    assert(SYS(file_write, f, data, 4, count) == 4 && !drives_checkpoint(&output));
    assert(SYS(file_commit, f) == 0 && drives_checkpoint(&output));
    assert(SYS(file_seek, f, 0, 3) == 0 && !drives_checkpoint(&output));
    assert(SYS(file_close, f) == 0 && drives_checkpoint(&output) && !output.handle);
    // Reopening the same path and reusing its handle cannot inherit eligibility.
    assert(SYS(file_open, path("e:/events.txt"), 4) == f);
    assert(SYS(file_write, f, data, 4, count) == 4 && SYS(file_commit, f) == 0);
    assert(!drives_checkpoint(&output) && drives_close());

    assert(drives_open(root));
    assert(SYS(file_open, path("e:/events.txt"), 4) == f);
    assert(SYS(file_write, f, data, 4, count) == 4 && SYS(file_commit, f) == 0);
    drives_started();
    assert(SYS(file_write, f, VM_TOP - 2, 4, count) == 0 && !drives_checkpoint(&output));
    assert(!drives_close());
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

static unsigned restarts;

static bool repeat_sample(uint32_t callback) {
    assert(callback == VM_BASE && !vm.voice.length && !vm.voice.position);
    ++restarts;
    vm.voice.length = 1;
    vm.voice.callback = callback;
    vm.voice.stereo[0] = 100 + restarts;
    vm.voice.stereo[1] = -vm.voice.stereo[0];
    return true;
}

// Reuse the mono 8-bit, 8 kHz header with generated samples in guest RAM.
static void wave_limits(uint32_t a) {
    const unsigned boundary = 16 * 8000, capacity = sizeof(vm.voice.wave.data);
    uint8_t *samples = mem(a + 44);
    int16_t pcm[2 * MRE_SAMPLES];
    uint32_t args[] = {a, 0, 13, 0, 0, 0};
    const unsigned sizes[] = {boundary, boundary + 1, capacity, capacity + 1};
    for (unsigned i = 0; i < sizeof(sizes) / sizeof(sizes[0]); ++i) {
        unsigned n = sizes[i];
        args[1] = n + 44;
        write32(a + 4, n + 36);
        write32(a + 40, n);
        if (n > capacity) {
            assert(sound(API_audio_bytes_duration, args) == UINT32_MAX);
            assert(sound(API_audio_play_bytes, args) == UINT32_MAX);
            continue;
        }
        unsigned frames = (uint64_t)n * 44100 / 8000;
        unsigned ms = (uint64_t)frames * 1000 / 44100;
        assert(sound(API_audio_bytes_duration, args) == ms);
        args[3] = n == boundary + 1 ? 16000 : ms - 1;
        unsigned start = (uint64_t)args[3] * 44100 / 1000;
        memset(samples + n - 32, 160, 32);
        assert(!sound(API_audio_play_bytes, args) && valid_voice(&vm.voice));
        assert(vm.voice.position == start && vm.voice.length == frames);
        assert(sound(API_audio_get_time, args) == (uint64_t)start * 1000 / 44100);
        // Changes to the guest source must not affect an active voice.
        memset(samples + n - 32, 0, 32);
        assert(!sound(API_set_volume, (uint32_t[]){3}));
        mix_frame(pcm, repeat_sample);
        for (unsigned j = 0; j < 2 * MRE_SAMPLES; ++j)
            assert(pcm[j] == (j < 2 * (frames - start) ? 4096 : 0));
        assert(!vm.voice.length && vm.voice.volume == 3);
    }
    assert(!sound(API_set_volume, (uint32_t[]){6}));
}

static void audio(const char *root) {
    uint32_t a = VM_BASE + 4096;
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
    mix_frame(pcm, repeat_sample);
    assert(pcm[0] == -32768 && pcm[0] == pcm[1] && pcm[40] != pcm[0]);
    assert(!sound(API_audio_pause, args));
    mix_frame(pcm, repeat_sample);
    assert(!pcm[0] && vm.voice.position == MRE_SAMPLES);
    assert(!sound(API_audio_resume, args));
    mix_frame(pcm, repeat_sample);
    assert(vm.voice.position == 2 * MRE_SAMPLES && !restarts);
    assert(!sound(API_audio_stop_all, args));
    assert(!vm.voice.length);
    assert(drives_open(root));
    unsigned f = SYS(file_open, path("c:/tone.wav"), 4);
    assert(f == 1 && SYS(file_write, f, a, samples + 44, VM_BASE) == samples + 44);
    assert(!SYS(file_close, f));
    assert(sound(API_audio_play_file, (uint32_t[]){path("C:/link"), 0}) == UINT32_MAX);
    assert(sound(API_audio_play_file, (uint32_t[]){path("E:/link/file"), 0}) == UINT32_MAX);
    assert(sound(API_audio_play_file, (uint32_t[]){path("C:/../file"), 0}) == UINT32_MAX);
    assert(!sound(API_audio_play_file, (uint32_t[]){path("C:/tone.wav"), 0}));
    assert(!drives_busy() && vm.voice.length == 8820 && !vm.voice.position);
    assert(!sound(API_audio_play_file_ex, (uint32_t[]){path("C:/tone.wav"), 100, 4, 0}));
    assert(!drives_busy() && vm.voice.position == 4410);
    assert(sound(API_audio_play_file_ex, (uint32_t[]){path("C:/tone.wav"), 200, 4, 0}) == UINT32_MAX);
    assert(drives_close());
    write32(a + 40, samples + 1);
    assert(sound(API_audio_play_bytes, args) == UINT32_MAX);
    wave_limits(a);

    // Even a one-sample guest loop gets bounded work and retains the next voice.
    assert(!sound(API_audio_stop_all, args));
    vm.voice.length = 1;
    vm.voice.callback = VM_BASE;
    vm.voice.stereo[0] = 100;
    vm.voice.stereo[1] = -100;
    for (int tick = 0; tick < 2; ++tick) {
        mix_frame(pcm, repeat_sample);
        assert(restarts == 4u * (tick + 1) && vm.voice.length == 1 && !vm.voice.position);
        for (int i = 0; i < MRE_SAMPLES; ++i) {
            int value = i < 4 ? 100 + 4 * tick + i : 0;
            assert(pcm[2 * i] == value && pcm[2 * i + 1] == -value);
        }
    }
    assert(!sound(API_audio_stop_all, args));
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

static void canvas(void) {
    unsigned h = graphics(API_graphic_create_canvas_cf, (uint32_t[]){0, 8, 4});
    assert(h == 1 && vm.count == 1 && valid_layers(&vm));
    uint32_t buf = graphics(API_graphic_get_canvas_buffer, &h);
    assert(graphics(API_graphic_get_canvas_buffer_size, &h) == 32 + 64);
    uint32_t args[] = {0, 6, 8, 8, 4, UINT32_MAX, 3, buf + 32, 63};
    assert(graphics(API_graphic_create_layer_cf, args) == UINT32_MAX);
    args[8] = 64;
    args[7] = buf + 34;
    assert(graphics(API_graphic_create_layer_cf, args) == UINT32_MAX);
    args[7] = buf + 32;
    unsigned view = graphics(API_graphic_create_layer_cf, args);
    assert(view == 2 && vm.count == 1 && valid_layers(&vm));
    assert(graphics(API_graphic_create_layer_cf, args) == UINT32_MAX);
    assert(graphics(API_graphic_release_canvas, &h) == UINT32_MAX);
    assert(!vm_resize(buf, 2048));
    vm_free(buf);
    write16(buf + 32, 0xf800);
    write16(buf + 94, 0x001f);
    write32(VM_BASE, view);
    assert(!graphics(API_graphic_flush_layer, (uint32_t[]){VM_BASE, 1}));
    assert(vm.frame[8 * MRE_WIDTH + 6] == 0xf800 && vm.frame[11 * MRE_WIDTH + 13] == 0x001f);
    vm.layer[1].owner = 2;
    assert(!valid_layers(&vm));
    vm.layer[1].owner = 1;
    vm.layer[1].data += 2;
    assert(!valid_layers(&vm));
    vm.layer[1].data -= 2;
    vm.blocks[0].size -= 8;
    assert(!valid_layers(&vm));
    vm.blocks[0].size += 8;
    assert(valid_layers(&vm));
    assert(!graphics(API_graphic_delete_layer, &view) && vm.count == 1);
    assert(!graphics(API_graphic_release_canvas, &h) && !vm.count);
}

int main(int argc, char **argv) {
    if (argc == 3 && !strcmp(argv[2], "--karaoke")) {
        companion_files(argv[1]);
        signed_format();
        puts("MRE companion file and signed format checks passed");
        return 0;
    }
    if (argc == 3 && !strcmp(argv[2], "--names")) {
        unicode_files(argv[1]);
        puts("MRE UCS-2 drive checks passed");
        return 0;
    }
    if (argc == 3 && !strcmp(argv[2], "--audio")) {
        audio(argv[1]);
        puts("MRE audio checks passed");
        return 0;
    }
    if (argc == 3 && !strcmp(argv[2], "--checkpoint")) {
        checkpoint_output(argv[1]);
        puts("MRE checkpoint output checks passed");
        return 0;
    }
    assert(argc == 2);
    search_files(argv[1]);
    unicode_files(argv[1]);
    companion_files(argv[1]);
    signed_format();
    checkpoint_output(argv[1]);
    audio(argv[1]);
    files(argv[1]);
    layers();
    canvas();
    puts("MRE drives, searches, strings, guest memory, RGB565 views, images and WAV passed");
    return 0;
}
