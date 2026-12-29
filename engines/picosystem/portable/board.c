// SPDX-License-Identifier: GPL-3.0-only
#include "board.h"
#include <string.h>
#include "emulator.h"
#include "gpio.h"
#include "timer.h"
#include "nvic.h"
#include "clocks.h"
#include "adc.h"
#include "rom.h"
#include "uart.h"
#include "spi.h"
#include "i2c.h"
#include "pwm.h"
#include "dma.h"
#include "pio.h"
#include "usb.h"
#include "rtc.h"
#include "devtools.h"

// The RP2040 SDK looks up functions by two-character code, including on
// different boot ROM revisions. Run the guest ROM for memory and maths.
// Only the QSPI operations need the board's own flash backing.
uint8_t rom_image[ROM_SIZE];
static uint16_t erase_pc, program_pc, connect_pc, exit_pc, flush_pc, enter_pc;
uint8_t rom_read8(uint32_t addr) { return addr < ROM_SIZE ? rom_image[addr] : 0; }
uint16_t rom_read16(uint32_t addr) {
    return rom_read8(addr) | (uint16_t)rom_read8(addr + 1) << 8;
}
uint32_t rom_read32(uint32_t addr) {
    return rom_read16(addr) | (uint32_t)rom_read16(addr + 2) << 16;
}
static uint16_t service(const char *code) {
    for (unsigned i = rom_read16(0x14); i + 4 <= ROM_SIZE && rom_read16(i); i += 4)
        if (rom_image[i] == code[0] && rom_image[i+1] == code[1])
            return rom_read16(i+2) & ~1u;
    return UINT16_MAX;
}

int rom_intercept(uint32_t pc) {
    if (pc == erase_pc || pc == program_pc) {
        const uint32_t offset = cpu.r[0], count = cpu.r[pc == erase_pc ? 1 : 2];
        if (offset <= FLASH_SIZE_MAX && count <= FLASH_SIZE_MAX - offset) {
            if (pc == erase_pc) memset(cpu.flash + offset, 255, count);
            else for (uint32_t i = 0; i < count; ++i)
                cpu.flash[offset + i] &= mem_read8(cpu.r[1] + i);
            // ROM services write the backing store directly, outside the bus.
            icache_invalidate_range(FLASH_BASE + offset, count);
        }
    } else if (pc != connect_pc && pc != exit_pc && pc != flush_pc && pc != enter_pc) {
        return 0;
    }
    cpu.r[15] = cpu.r[14] & ~1u;
    return 1;
}

enum { SIDE = 240, SAMPLES = 768 };
static struct {
    uint32_t pixels[2][SIDE * SIDE];
    unsigned front;
    uint32_t x0, y0, x1, y1, x, y;
    unsigned command, bytes, data;
    uint64_t pwm_phase, tone_phase;
    bool frame;
    int32_t dc;
    uint64_t sample, elapsed_us;
} lcd;
extern void pico_pcm(const int16_t *, size_t);

static uint32_t rgb565(unsigned v) {
    return ((v >> 11) * 255 / 31 << 16) | (((v >> 5) & 63) * 255 / 63 << 8) | ((v & 31) * 255 / 31);
}

// One step can finish a window and start the next. Keep the completed
// image intact until the frontend polls it, even when another write starts.
static void finish_window(void) {
    if (!lcd.x0 && !lcd.y0 && lcd.x1 == SIDE - 1 && lcd.y1 == SIDE - 1) {
        lcd.front ^= 1;
    } else {
        // SPI updates can cover just a rectangle. Keep the previous border.
        const unsigned right = lcd.x1 < SIDE ? lcd.x1 + 1 : SIDE;
        const unsigned bottom = lcd.y1 < SIDE ? lcd.y1 + 1 : SIDE;
        if (lcd.x0 >= right || lcd.y0 >= bottom) return;
        for (unsigned y = lcd.y0; y < bottom; ++y) {
            const unsigned offset = y * SIDE + lcd.x0;
            memcpy(lcd.pixels[lcd.front] + offset, lcd.pixels[lcd.front ^ 1] + offset,
                   (right - lcd.x0) * sizeof(uint32_t));
        }
    }
    lcd.frame = true;
}

static void pixel(uint32_t rgb) {
    if (lcd.x < SIDE && lcd.y < SIDE) lcd.pixels[lcd.front ^ 1][lcd.y * SIDE + lcd.x] = rgb;
    if (++lcd.x > lcd.x1) {
        lcd.x = lcd.x0;
        if (++lcd.y > lcd.y1) {
            lcd.y = lcd.y0;
            finish_window();
        }
    }
}

// ST7789 SPI0. D/C is GPIO 9. Honour a partial display window as well as
// a full frame so unscaled Arduino images retain their border.
void picosystem_spi(uint8_t byte) {
    if (!(gpio_state.gpio_out & (1u << 9))) {
        lcd.command = byte;
        lcd.data = lcd.bytes = 0;
        if (byte == 0x2c) {
            lcd.x = lcd.x0;
            lcd.y = lcd.y0;
        }
    } else if ((lcd.command == 0x2a || lcd.command == 0x2b) && lcd.bytes < 4) {
        lcd.data = (lcd.data << 8) | byte;
        if (++lcd.bytes == 4) {
            const unsigned lo = lcd.data >> 16, hi = lcd.data & 65535;
            if (lcd.command == 0x2a) { lcd.x0 = lo; lcd.x1 = hi; }
            else { lcd.y0 = lo; lcd.y1 = hi; }
        }
    } else if (lcd.command == 0x2c || lcd.command == 0x3c) {
        if (!lcd.bytes) { lcd.data = byte << 8; lcd.bytes = 1; }
        else { pixel(rgb565(lcd.data | byte)); lcd.bytes = 0; }
    }
}

// The direct-boot colour cartridges in archive/games/microkit send pairs
// to the output shift register without configuring GPIO. Only consume the
// enabled PULL BLOCK + 14 NOP loop. Other programs still own their FIFO.
static bool direct_rgb444(const pio_block_t *pio) {
    const pio_sm_t *sm = &pio->sm[0];
    if (sm->pinctrl || !(pio->ctrl & 1) || sm->execctrl != (14u << 12) ||
        pio->instr_mem[0] != 0x80a0) return false;
    for (unsigned i = 1; i <= 14; ++i)
        if (pio->instr_mem[i] != 0xa042) return false;
    return true;
}

// Stream complete pixels at the PIO output. The sender already expands rows.
// The PicoSystem SDK uses byte-swapped RGB444. 32blit uses RGB565, either
// 16-bit autopull for high resolution or two low-half-first pixels per word.
int picosystem_tx(uint32_t word) {
    const pio_block_t *pio = &pio_state[0];
    const pio_sm_t *sm = &pio->sm[0];
    const bool direct = direct_rgb444(pio);
    if (!direct && (sm->pinctrl & 31) != 7) return 0;
    const unsigned pull = (sm->shiftctrl >> 25) & 31;
    const unsigned start = (sm->execctrl >> 7) & 31;
    const unsigned wrap = ((sm->execctrl >> 12) & 31) - start;
    const bool hires = wrap == 1 && pull == 16;
    const bool packed565 = wrap == 18 && pio->instr_mem[(start+1) & 31] == 0x6050;
    if (wrap == 1 && pull == 8) {
        picosystem_spi(word & 255);
        return 1;
    }
    const bool doubled = direct || wrap == 18;
    if (!hires && wrap != 8 && !doubled) return 1;
    for (unsigned index = 0; index < (hires ? 1u : 2u); ++index) {
        const unsigned shift = (hires || packed565 ? index : 1 - index) * 16;
        const uint32_t v = (word >> shift) & 65535;
        const uint32_t rgb = hires || packed565 ? rgb565(v) :
            (((v >> 8) & 15) << 16 | ((v >> 4) & 15) << 8 | (v & 15)) * 17;
        pixel(rgb);
        if (doubled) pixel(rgb);
    }
    return 1;
}

uint8_t *pico_reset(const uint8_t *boot) {
    memset(&lcd, 0, sizeof(lcd));
    lcd.x1 = lcd.y1 = SIDE - 1;
    memcpy(rom_image, boot, ROM_SIZE);
    erase_pc = service("RE");
    program_pc = service("RP");
    connect_pc = service("IF");
    exit_pc = service("EX");
    flush_pc = service("FC");
    enter_pc = service("CX");

    num_active_cores = 1;
    cpu_init();
    memset(cpu.ram, 0, RAM_SIZE);
    // Model timer progress at a lower instruction budget than the PLL.
    // The buzzer runs in its own clock domain.
    timing_set_clock_mhz(24);
    timing_config.cycle_accumulator = 0;
    gpio_init();
    timer_init();
    nvic_init();
    uart_init();
    spi_init();
    i2c_init();
    pwm_init();
    dma_init();
    pio_init();
    clocks_init();
    adc_init();
    usb_init();
    rtc_init();
    semihosting_enabled = 0;
    return cpu.flash;
}

bool pico_boot(void) {
    uint32_t sp = mem_read32(FLASH_BASE + 0x100);
    uint32_t pc = mem_read32(FLASH_BASE + 0x104);
    if (sp <= RAM_BASE || sp > RAM_TOP || !(pc & 1) ||
        pc < FLASH_BASE || pc >= FLASH_BASE + FLASH_SIZE_MAX) return false;
    dual_core_init();
    return true;
}

static uint64_t clock_hz(void) {
    return (clocks_read32(CLK_FC0_RESULT) >> 5) * 1000ull;
}

static int pio_tone(unsigned block) {
    // Arduino's tone() uses an optional side-set on the piezo pin. The
    // six-instruction loop consumes one half-period count per update.
    pio_block_t *pio = &pio_state[block];
    for (unsigned i = 0; i < PIO_NUM_SM; ++i) {
        pio_sm_t *sm = &pio->sm[i];
        if (!(pio->ctrl & (1u << i)) || ((sm->pinctrl >> 10) & 31) != 11 ||
            sm->clkdiv != 0x10000 || sm->pinctrl >> 29 != 2 ||
            ((sm->execctrl >> 12) & 31) - ((sm->execctrl >> 7) & 31) != 5) continue;
        pio_fifo_t *fifo = &sm->tx_fifo;
        while (fifo->count) {
            sm->x = fifo->data[fifo->rd];
            fifo->rd = (fifo->rd + 1) % PIO_FIFO_DEPTH;
            --fifo->count;
        }
        if (!sm->x) return 0;
        const uint64_t half = 48000ull * (sm->x + 3ull);
        lcd.tone_phase = (lcd.tone_phase + clock_hz()) % (2 * half);
        return lcd.tone_phase < half ? 16384 : 0;
    }
    return 0;
}

static int16_t sample(void) {
    // GPIO 11 is PWM5 B, the upper half of CC. Use the actual divider and
    // counter period to synthesise the piezo waveform at 48 kHz.
    const pwm_slice_t *buzzer = &pwm_state.slice[5];
    unsigned divider = buzzer->div & 4095;
    if (!divider) divider = 4096;
    const uint64_t scale = 48000ull * divider;
    const uint64_t period = scale * ((buzzer->top & 65535) + 1);
    const unsigned function = gpio_state.pins[11].ctrl & 31;
    int level = 0;
    if (function == GPIO_FUNC_PWM && (buzzer->csr & PWM_CSR_EN)) {
        lcd.pwm_phase = (lcd.pwm_phase + 16 * clock_hz()) % period;
        if (lcd.pwm_phase < scale * (buzzer->cc >> 16)) level = 16384;
    } else if (function == GPIO_FUNC_PIO0 || function == GPIO_FUNC_PIO1) {
        level = pio_tone(function - GPIO_FUNC_PIO0);
    }
    lcd.dc += (level * 256 - lcd.dc) / 256;
    return (int16_t)(level - lcd.dc / 256);
}

const uint32_t *pico_step(int mask) {
    // Libretro B/Y/Up/Down/Left/Right/A/X to active-low GPIO.
    static const uint8_t pin[] = {19, 16, 0, 0, 23, 20, 22, 21, 18, 17};
    for (unsigned i = 0; i < sizeof(pin); ++i)
        if (pin[i]) gpio_set_input_pin(pin[i], !(mask & (1 << i)));
    int16_t pcm[SAMPLES * 2];
    lcd.frame = false;
    for (unsigned i = 0; i < SAMPLES; ++i) {
        uint64_t target = ++lcd.sample * 1000 / 48;
        gpio_set_input_pin(8, target % 16667 < 500);
        // Bound a stalled guest and keep 60 Hz VSYNC edges visible even
        // while it sleeps. A single call may service both Cortex-M0+ cores.
        for (unsigned n = 0; n < 128 && lcd.elapsed_us < target; ++n) {
            if (cores[0].is_halted && (num_active_cores == 1 || cores[1].is_halted)) break;
            const uint64_t before = timer_state.time_us;
            dual_core_step();
            // TIMEHW/TIMELW and PAUSE belong to the guest. A timer rebase
            // must neither freeze execution nor create a catch-up backlog.
            // Normal steps include at most 20 us of sleep plus a CPU batch.
            // Estimate a 32-instruction batch at 24 MHz when timing is lost.
            const uint64_t delta = timer_state.time_us - before;
            lcd.elapsed_us += timer_state.paused || delta > 64 ? 2 : delta;
        }
        if (lcd.elapsed_us < target) lcd.elapsed_us = target;
        pcm[2*i] = pcm[2*i+1] = sample();
    }
    pico_pcm(pcm, SAMPLES);
    return lcd.frame ? lcd.pixels[lcd.front] : NULL;
}
