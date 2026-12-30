/* SPDX-License-Identifier: GPL-3.0-only */
#include "api.h"
#include <stdio.h>
#include <time.h>
#include <zlib.h>

Machine vm;
static uint32_t identity;
static bool active, done, returned;
static char error[160];

typedef uint32_t (*Handler)(Service, const uint32_t *);
static uint32_t system_call(Service id, const uint32_t *args);
static const struct { const char *name; Handler fn; } table[NUM_SERVICES] = {
#define VM_SERVICE(name, impl) [API_##name] = {"vm_" #name, impl},
#include "services.def"
#undef VM_SERVICE
};

const char *mre_error(void) { return error; }

void vm_fail(const char *message) {
    if (!error[0]) snprintf(error, sizeof(error), "%s", message);
    done = true;
    arm_suspend();
}

static uint32_t bus_read(uint32_t address, unsigned bytes) {
    uint32_t addr = address & ~(bytes - 1);
    // Keep the interpreter's instruction fetch a fixed-width load.
    if (bytes == 4 && range(addr, 4)) return u32(mem(addr));
    if (bytes == 2 && range(addr, 2)) return u16(mem(addr));
    if (bytes == 1 && range(addr, 1)) return *mem(addr);
    if (addr - VM_GATE < NUM_SERVICES * 8u && bytes == 4)
        return (addr & 4) ? 0xe12fff1e : 0xef000000 | ((addr - VM_GATE) / 8);
    // The ARM9 pipeline fetches ahead of the last BX LR.
    if (addr - (VM_GATE + NUM_SERVICES * 8u) < 16 && bytes == 4) return 0xe1a00000;
    vm_fail("Invalid guest read");
    return 0;
}

static void bus_write(uint32_t address, uint32_t value, unsigned bytes) {
    uint32_t addr = address & ~(bytes - 1);
    if (bytes == 4 && range(addr, 4)) write32(addr, value);
    else if (bytes == 2 && range(addr, 2)) write16(addr, value);
    else if (bytes == 1 && range(addr, 1)) *mem(addr) = value;
    else vm_fail("Invalid guest write");
}

static uint32_t resolve(uint32_t name) {
    if (!range(name, 1)) return 0;
    unsigned bytes = VM_TOP - name;
    if (!memchr(mem(name), 0, bytes > 128 ? 128 : bytes)) return 0;
    const char *symbol = (const char *)mem(name);
#ifdef MRE_TRACE
    fprintf(stderr, "resolve %.120s\n", symbol);
#endif
    for (unsigned i = 2; i < NUM_SERVICES; ++i)
        if (!strcmp(symbol, table[i].name) ||
            (table[i].fn == standard && !strcmp(symbol, table[i].name + 3))) return VM_GATE + i * 8;
    return 0;
}

static bool service(uint32_t id, uint32_t *r) {
    if (id >= NUM_SERVICES || r[15] != VM_GATE + 8 * id + 4) {
        vm_fail("Unknown guest service");
    } else if (id == RETURN_GATE) {
        returned = true;
        arm_suspend();
    } else if (!id) {
        r[0] = resolve(r[0]);
    } else {
        uint32_t args[9] = {r[0], r[1], r[2], r[3]};
        if (range(r[13], 16)) memcpy(args + 4, mem(r[13]), 16);
        if (id == API_graphic_create_layer_cf && range(r[13], 20)) args[8] = read32(r[13] + 16);
#ifdef MRE_TRACE
        static unsigned calls;
        if (calls++ < 60) fprintf(stderr, "%s %08x %08x %08x %08x sp=%08x\n",
                table[id].name, r[0], r[1], r[2], r[3], r[13]);
#endif
        r[0] = table[id].fn((Service)id, args);
    }
    return true;
}

static bool invoke(uint32_t function, uint32_t a, uint32_t b, uint32_t c, unsigned slices) {
    if (done || !program(function)) return false;
    uint32_t *r = arm_registers();
    r[0] = a; r[1] = b; r[2] = c; r[3] = 0;
    r[13] = VM_TOP - 32;
    r[14] = VM_GATE + RETURN_GATE * 8;
    returned = false;
    arm_jump(function);
    // Some entry points generate data before registering any callbacks.
    // Continue the same invocation only while new sequential output grows.
    unsigned previous = 0;
    for (;;) {
        arm_step(128000000, false);
        if (returned || done || --slices == 0) break;
        unsigned bytes = drives_created_bytes();
        if (bytes <= previous) break;
        previous = bytes;
    }
    if (!returned && !done) vm_fail("Guest callback exceeded its execution budget");
    return !done;
}

static bool call(uint32_t function, uint32_t a, uint32_t b, uint32_t c) {
    return invoke(function, a, b, c, 1);
}

static uint32_t system_call(Service id, const uint32_t *a) {
    switch (id) {
        case API_reg_sysevt_callback:
        case API_reg_keyboard_callback:
        case API_reg_pen_callback:
            if (*a && !program(*a)) return -1;
            if (id == API_reg_sysevt_callback) vm.system = *a;
            else if (id == API_reg_keyboard_callback) vm.key = *a;
            else vm.pen = *a;
            return 0;
        case API_create_timer:
        case API_create_timer_ex:
            if (!program(a[1]) || !a[0]) return -1;
            for (unsigned i = 0; i < TIMERS; ++i) {
                if (vm.timer[i].callback) continue;
                vm.timer[i] = (Timer){a[0], a[1], vm.elapsed + 30ull * a[0]};
                return i + 1;
            }
            return -1;
        case API_delete_timer:
        case API_delete_timer_ex:
            if (a[0] - 1 >= TIMERS) return -1;
            vm.timer[a[0] - 1] = (Timer){0};
            return 0;
        case API_get_tick_count: return vm.elapsed / 30;
        case API_get_time: case API_get_curr_utc: {
            time_t now = phone_clock();
            if (id == API_get_curr_utc) {
                if (!range(a[0], 4)) return -1;
                write32(a[0], now);
            } else {
                struct tm fields;
                if (!range(a[0], 24) || !localtime_r(&now, &fields)) return -1;
                uint32_t values[] = {fields.tm_year + 1900, fields.tm_mon + 1, fields.tm_mday,
                                     fields.tm_hour, fields.tm_min, fields.tm_sec};
                memcpy(mem(a[0]), values, sizeof(values));
            }
            return 0;
        }
        case API_exit_app:
            done = true;
            arm_suspend();
            return 0;
        case API_res_init: case API_res_deinit: return 0;
        default: return -1;
    }
}

void mre_close(void) {
    if (active && !error[0]) {
        done = false;
        call(vm.system, 5, 0, 0);
    }
    if (!drives_close()) vm_fail("Could not save the MRE drive contents");
    active = false;
}

bool mre_open(const char *file, const char *saves) {
    if (active || !file || !saves) return false;
    error[0] = 0;
    done = false;
    memset(&vm, 0, sizeof(vm));
    uint32_t entry;
    if (!vm_load(file, &entry, &identity)) {
        vm_fail("Unsupported ARM VXP image");
        return false;
    }
    vm.random = 1;
    vm.voice.volume = 6;
    vm.clip[2] = MRE_WIDTH - 1;
    vm.clip[3] = MRE_HEIGHT - 1;
    arm_begin((ArmBus){bus_read, bus_write, service}, entry, 0x10, VM_TOP - 32);
    if (vm.rw_base) {
        arm_registers()[9] = vm.rw_base;
        write32(vm.rw_base - 128, VM_TOP - 16);
        write32(vm.rw_base - 124, VM_GATE);
        write32(VM_TOP - 12, VM_GATE + RETURN_GATE * 8);
    }
    if (!drives_open(saves)) {
        vm_fail("Could not open the MRE drives");
        return false;
    }
    if (!invoke(entry, VM_GATE, 0, 0, 8) || !vm.system) {
        if (!done) vm_fail("No MRE system event handler");
        drives_close();
        return false;
    }
    // CREATE, ACTIVE and PAINT are separate events on an MRE phone.
    active = call(vm.system, 4, 0, 0) && call(vm.system, 2, 0, 0) && call(vm.system, 1, 0, 0);
    if (active) drives_started();
    else drives_close();
    return active;
}

void mre_key(unsigned event, int code) {
    if (active && vm.key) call(vm.key, event, code, 0);
}
void mre_pen(unsigned event, int x, int y) {
    if (active && vm.pen) call(vm.pen, event, x, y);
}

static bool audio_ended(uint32_t callback) {
    return call(callback, 5, 0, 0); // VM_AUDIO_RESULT_END_OF_FILE
}

bool mre_frame(uint16_t *pixels, int16_t *audio) {
    if (!active || done) return false;
    vm.elapsed += 1000;
    for (unsigned i = 0; i < TIMERS && !done; ++i) {
        Timer *timer = vm.timer + i;
        if (!timer->callback || timer->next > vm.elapsed) continue;
        // Coalesce missed deadlines instead of running an unbounded callback backlog.
        uint64_t interval = timer->period * 30ull;
        timer->next += (1 + (vm.elapsed - timer->next) / interval) * interval;
        call(timer->callback, i + 1, 0, 0);
    }
    memcpy(pixels, vm.frame, sizeof(vm.frame));
    mix_frame(audio, audio_ended);
    return !done;
}

typedef struct {
    uint32_t magic, version, image, size, checksum, reserved;
} Header;

// Long WAVs use v3 to distinguish source PCM from the old stereo buffer.
// The optional live output record is still compared without opening a file.
static unsigned checkpoint_version(const Voice *voice, const DriveOutput *output) {
    if (voice->length > SOUND_FRAMES) return 3;
    return output->handle ? 2 : 1;
}

static size_t checkpoint_size(DriveOutput *output) {
    if (!active || !drives_checkpoint(output)) return 0;
    return sizeof(Header) + sizeof(vm) + (output->handle ? sizeof(*output) : 0);
}

size_t retro_serialize_size(void) {
    DriveOutput output;
    return checkpoint_size(&output);
}

bool retro_serialize(void *out, size_t size) {
    DriveOutput output;
    if (done || !out || !size || size != checkpoint_size(&output)) return false;
    arm_save(&vm.cpu);
    uint8_t *data = (uint8_t *)out + sizeof(Header);
    memcpy(data, &vm, sizeof(vm));
    if (output.handle) memcpy(data + sizeof(vm), &output, sizeof(output));
    uint32_t bytes = size - sizeof(Header);
    Header h = {0x45524d41, checkpoint_version(&vm.voice, &output), identity, bytes, crc32(0, data, bytes), 0};
    memcpy(out, &h, sizeof(h));
    return true;
}

bool retro_unserialize(const void *src, size_t size) {
    DriveOutput output;
    if (!src || !size || size != checkpoint_size(&output)) return false;
    Header h;
    memcpy(&h, src, sizeof(h));
    const uint8_t *data = (const uint8_t *)src + sizeof(h);
    if (h.magic != 0x45524d41 || h.image != identity ||
        h.size != size - sizeof(h) || h.reserved || h.checksum != crc32(0, data, h.size) ||
        (output.handle && memcmp(data + sizeof(vm), &output, sizeof(output))) ||
        (uintptr_t)data % _Alignof(Machine)) return false;
    const Machine *m = (const Machine *)data;
    if (m->image_end != vm.image_end || m->rw_base != vm.rw_base || m->heap != vm.heap || !program(m->system) ||
        m->resources != vm.resources || m->resource_size != vm.resource_size ||
        m->resource_offset != vm.resource_offset ||
        (m->pen && !program(m->pen)) || (m->key && !program(m->key)) ||
        !vm_allocations_valid(m) || !valid_layers(m)) return false;
    for (unsigned i = 0; i < TIMERS; ++i) {
        const Timer *t = &m->timer[i];
        if (t->callback && (!program(t->callback) || !t->period)) return false;
    }
    if (h.version != checkpoint_version(&m->voice, &output) || !valid_voice(&m->voice)) return false;
    if (!arm_restore(&m->cpu)) return false;
    memcpy(&vm, data, sizeof(vm));
    error[0] = 0;
    done = false;
    return true;
}
