// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>

enum {
    RAM = 0x10000000, RAM_SIZE = 64 << 20, STACK = RAM + RAM_SIZE,
    GLUE = RAM, STATE = RAM + 0x1000, CODE = RAM + 0x10000,
    DISPLAY = 0x30000000, WIDTH = 480, HEIGHT = 320, PIXELS = WIDTH * HEIGHT,
    SLOTS = 612, RETURN = SLOTS, CALL68K, BOOT = 1024, DAL = 2048,
    GATES = 0x70000000,
    SCVM = 0x5363564d, SCMD = 0x53634d44
};

extern uint8_t memory[RAM_SIZE];
extern uint16_t display[PIXELS];
extern bool trace, scumm;
extern uint32_t creator;
extern char title[33];

_Noreturn void fail(const char *format, ...) __attribute__((format(printf, 1, 2)));
void packet(int type, const void *data, unsigned length);
void *span(uint32_t address, uint32_t size);
uint32_t read32(uint32_t address);
uint16_t read16(uint32_t address);
void write32(uint32_t address, uint32_t value);
void write16(uint32_t address, uint16_t value);
uint32_t reserve(uint32_t size);
void release(uint32_t address);
uint32_t allocation_size(uint32_t address);
uint32_t resource(uint32_t type, uint16_t id);
uint32_t invoke(uint32_t fn, uint32_t a, uint32_t b, uint32_t c, uint32_t d);
uint32_t dispatch(unsigned id, const uint32_t *a);
uint32_t palm_window(unsigned id, const uint32_t *a);
uint32_t graphics(unsigned id, const uint32_t *a);
uint32_t storage(unsigned id, const uint32_t *a);
void open_storage(const char *path);
bool flush_storage(void);
bool finish_storage(void);
bool slot_busy(void);
void pump(int timeout);
void present(void);
uint32_t ticks(void);
void init_services(const char *argument);
uint32_t controls(unsigned id, const uint32_t *a);
uint32_t sound(unsigned id, const uint32_t *a);
const char *string_at(uint32_t address);
void callbacks(void);
void mix(void);
