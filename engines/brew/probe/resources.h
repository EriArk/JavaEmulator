// SPDX-License-Identifier: GPL-3.0-only
#ifndef ABYSS_BREW_RESOURCES_H
#define ABYSS_BREW_RESOURCES_H
#include <stddef.h>
#include <stdint.h>

typedef struct {
    uint8_t *bytes;
    size_t size;
} Image;

static inline uint16_t le16(const uint8_t *p) { return p[0] | ((uint16_t)p[1] << 8); }
static inline uint32_t le32(const uint8_t *p) { return le16(p) | ((uint32_t)le16(p + 2) << 16); }
Image resource(Image archive, unsigned type, unsigned id);
#endif
