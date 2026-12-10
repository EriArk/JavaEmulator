// SPDX-License-Identifier: GPL-3.0-only
#include "emulator.h"
#include "gpio.h"
#include "pio.h"
#include "usb.h"
#include "uart.h"
#include "panel.h"
#include "speaker.h"
#include "timer.h"
#include "pwm.h"

int picoemu_init(int arch);
int picoemu_load_uf2(const uint8_t *data, int length);
void picoemu_set_cores(int count);
void picoemu_set_semihosting(int enabled);
void picoemu_set_clock(int mhz);

void board_keys(unsigned pressed) {
    static const unsigned pins[] = {0, 1, 3, 2, 21, 25, 6, 22, 26};
    for (unsigned i = 0; i < sizeof(pins) / sizeof(pins[0]); ++i)
        gpio_inject_level(pins[i], !(pressed & (1u << i)));
}

int board_open(uint8_t *game, int size, uint8_t *rom, int rom_size) {
    (void)rom; (void)rom_size;
    picoemu_init(2); // ARCH_M33
    picoemu_set_semihosting(0);
    if (!picoemu_load_uf2(game, size)) return 0;
    dual_core_init();
    // Standalone ARM images carry their vector table at the XIP base.
    uint32_t sp = mem_read32(FLASH_BASE), reset = mem_read32(FLASH_BASE + 4);
    if (sp <= 0x20000000 || sp > 0x20082000 || !(reset & 1)
            || reset < FLASH_BASE || reset >= FLASH_BASE + FLASH_SIZE_MAX) return 0;
    cores[0].vtor = FLASH_BASE;
    cores[0].r[13] = sp;
    cores[0].r[15] = reset & ~1u;
    // Four interpreted cycles per microsecond keeps guest timers usable on handheld CPUs.
    picoemu_set_clock(4);
    picoemu_set_cores(2);
    board_keys(0);
    return 1;
}

int board_step(unsigned budget) {
    for (unsigned i = 0; i < budget; ++i) {
        dual_core_step();
        pio_step();
        usb_step();
        uart_tick();
        if ((i & 63) == 0) {
            const pwm_slice_t *slice = &pwm_state.slice[3]; // GPIO23 maps to PWM3 B
            unsigned duty = (slice->cc >> 16) * 255 / ((slice->top & 65535) + 1);
            speaker_update(timer_state.time_us, (gpio_state.gpio_out & (1u << 20))
                    && (slice->csr & PWM_CSR_EN) ? (duty > 255 ? 255 : duty) : 0);
        }
    }
    return !cores[0].is_halted || !cores[1].is_halted;
}

uint8_t *board_flash(void) { return cpu.flash; }

double board_time_ms(void) { return timer_state.time_us / 1000.0; }
