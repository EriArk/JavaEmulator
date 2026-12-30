/* SPDX-License-Identifier: GPL-3.0-only */
#pragma once
#include <stdint.h>
#include <stdbool.h>

enum { GP_PAGE = 528 };
typedef struct {
    uint32_t row, column, area, cycles;
    uint8_t command, rx, error, reserved;
    uint8_t page[GP_PAGE];
} GpNand;

bool card_open(const char *path, const char *saves);
bool card_open_homebrew(const char *saves);
bool card_present(void);
bool card_flush(void);
bool card_checkpoint(void);
void card_close(void);
uint32_t card_crc(void);
void card_signal(GpNand *chip, const uint32_t *gpio, unsigned word, uint32_t old);
