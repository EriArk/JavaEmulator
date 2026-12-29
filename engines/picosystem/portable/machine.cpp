// SPDX-License-Identifier: GPL-3.0-only
#include "../native/flash.h"
#include "board.h"
#include <memory>

static std::unique_ptr<picosystem::FlashPages> pages;

extern "C" bool pico_open(const char *game, const char *dir, const uint8_t *boot) {
    if (pages || !boot) return false;
    auto session = std::make_unique<picosystem::FlashPages>();
    if (!session->open(game, dir, pico_reset(boot)) || !pico_boot()) return false;
    pages = std::move(session);
    return true;
}

extern "C" bool pico_flush() { return !pages || pages->flush(); }
extern "C" void pico_close() { pages.reset(); }
