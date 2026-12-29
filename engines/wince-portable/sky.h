/* SPDX-License-Identifier: GPL-3.0-only */
#ifndef ABYSSME_WINCE_SKY_H
#define ABYSSME_WINCE_SKY_H

#include <stdint.h>

/* A CPU and its private address space have one owner. No process-global bus. */
typedef struct WceCpu WceCpu;
typedef struct {
    uint32_t address, size;
} WceStop;

enum { WCE_READ = 1, WCE_WRITE = 2, WCE_EXEC = 4 };
enum { WCE_OK, WCE_MEMORY, WCE_NOMEM, WCE_INVALID, WCE_LIMIT, WCE_HOOK, WCE_OPCODE };

WceCpu *wce_new(void);
void wce_free(WceCpu *cpu);
int wce_map(WceCpu *cpu, uint32_t va, uint32_t size, uint32_t prot);
int wce_unmap(WceCpu *cpu, uint32_t va, uint32_t size);
int wce_protect(WceCpu *cpu, uint32_t va, uint32_t size, uint32_t prot);
int wce_make_executable(WceCpu *cpu, uint32_t va, uint32_t size);
int wce_check(const WceCpu *cpu, uint32_t va, uint32_t size, uint32_t required);
/* Host loader accesses bypass permissions but still require mapped memory. */
int wce_read(const WceCpu *cpu, uint32_t va, uint8_t *dst, uint32_t size);
int wce_write(WceCpu *cpu, uint32_t va, const uint8_t *src, uint32_t size);
int wce_set(WceCpu *cpu, uint32_t reg, uint32_t value);
uint32_t wce_get(const WceCpu *cpu, uint32_t reg);
int wce_hook(WceCpu *cpu, uint32_t first, uint32_t last);
int wce_run(WceCpu *cpu, uint32_t start, uint64_t budget, uint64_t timeout_us, WceStop *stop);
#endif
