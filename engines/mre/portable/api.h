/* SPDX-License-Identifier: GPL-3.0-only */
#pragma once
#include "vm.h"

typedef enum {
    RESOLVE, RETURN_GATE,
#define VM_SERVICE(name, impl) API_##name,
#include "services.def"
#undef VM_SERVICE
    NUM_SERVICES
} Service;

uint32_t standard(Service id, const uint32_t *args);
uint32_t graphics(Service id, const uint32_t *args);
uint32_t sound(Service id, const uint32_t *args);
bool valid_voice(const Voice *voice);
uint32_t resources(Service id, const uint32_t *args);
void mix_frame(int16_t *stereo, bool (*on_end)(uint32_t callback));
unsigned vm_length(uint32_t addr, unsigned unit);
bool valid_layers(const Machine *m);
uint32_t storage(Service id, const uint32_t *args);
uint8_t *read_drive_file(uint32_t path, unsigned *length);
bool drives_open(const char *path);
unsigned drives_created_bytes(void);
void drives_started(void);
bool drives_close(void);
bool drives_busy(void);
// A slot can identify one live output stream. Never serialize a host handle.
enum { DRIVE_PATH_BYTES = 256 };
typedef struct {
    uint32_t handle;
    char path[DRIVE_PATH_BYTES];
} DriveOutput;
bool drives_checkpoint(DriveOutput *output);
uint32_t phone_clock(void);
