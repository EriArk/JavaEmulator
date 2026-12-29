/* SPDX-License-Identifier: GPL-2.0-or-later */
/* AbyssME, 2026-12-29. File-backed inputs for the separate QEMU process.
 * Keep the original ROM interfaces and the board reset path. Each process
 * owns one phone, and the DSP retains these pointers across guest resets.
 */
#include "qemu/osdep.h"
#include "hw/arm/pmb887x/gen/brom.h"
#include "hw/arm/pmb887x/gen/cpu_regs.h"
#include "hw/arm/pmb887x/gen/dsp_rom.h"

typedef struct {
    uint32_t cpu, revision;
    uint16_t dsp;
    const char *boot, *program, *data;
    size_t boot_size, program_size, data_size;
} PhoneRoms;

static const PhoneRoms profiles[] = {
    { CPU_PMB8875, 5, 0x0602, "pmb8875-r5.brom", "0602.prom", "0602.drom",
      8192, 163840, 98304 },
    { CPU_PMB8876, 16, 0x0801, "pmb8876-r16.brom", "0801.prom", "0801.drom",
      32768, 262144, 163840 },
};

static const PhoneRoms *loaded;
static uint8_t boot[32768], program[262144], data[163840];
static pmb887x_dsp_rom_t images;

static void fail_rom(const char *name)
{
    fprintf(stderr, "abyssme_pmb_external_rom_v1: missing or invalid %s\n", name);
    exit(EXIT_FAILURE);
}

static void load_file(int dir, const char *name, uint8_t *out, size_t size)
{
    struct stat st;
    uint8_t extra;
    int fd = openat(dir, name, O_RDONLY | O_CLOEXEC | O_NOFOLLOW | O_NONBLOCK);
    if (fd < 0 || fstat(fd, &st) || !S_ISREG(st.st_mode) ||
        st.st_size != (off_t)size) {
        fail_rom(name);
    }
    while (size) {
        ssize_t n = read(fd, out, size);
        if (n == -1 && errno == EINTR) {
            continue;
        }
        if (n <= 0) {
            fail_rom(name);
        }
        out += n;
        size -= n;
    }
    if (read(fd, &extra, 1) != 0 || close(fd)) {
        fail_rom(name);
    }
}

static void load_profile(const PhoneRoms *profile)
{
    const char *path;
    int dir;

    if (loaded == profile) {
        return;
    }
    if (loaded) {
        fail_rom("CPU and DSP combination");
    }
    path = getenv("ABYSSME_PMB_ROM_DIR");
    if (!path || *path != '/') {
        fail_rom("ROM directory");
    }
    dir = open(path, O_RDONLY | O_CLOEXEC | O_DIRECTORY | O_NOFOLLOW);
    if (dir < 0) {
        fail_rom("ROM directory");
    }
    load_file(dir, profile->boot, boot, profile->boot_size);
    load_file(dir, profile->program, program, profile->program_size);
    load_file(dir, profile->data, data, profile->data_size);
    close(dir);
    images = (pmb887x_dsp_rom_t) {
        .rom_version = profile->dsp, .program_rom = program, .data_rom = data,
    };
    loaded = profile;
}

const uint8_t *pmb887x_get_brom_image(uint32_t cpu_id, size_t *size, uint32_t rev)
{
    for (size_t i = 0; i < ARRAY_SIZE(profiles); i++) {
        if (profiles[i].cpu == cpu_id && profiles[i].revision == rev) {
            load_profile(&profiles[i]);
            *size = loaded->boot_size;
            return boot;
        }
    }
    fail_rom("CPU revision");
    return NULL;
}

const pmb887x_dsp_rom_t *pmb887x_dsp_rom_find(uint16_t rom_version)
{
    for (size_t i = 0; i < ARRAY_SIZE(profiles); i++) {
        if (profiles[i].dsp == rom_version) {
            load_profile(&profiles[i]);
            return &images;
        }
    }
    fail_rom("DSP version");
    return NULL;
}
