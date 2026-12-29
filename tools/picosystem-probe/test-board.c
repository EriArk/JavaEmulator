// SPDX-License-Identifier: GPL-3.0-only
// Synthetic Thumb code and ROM service entries only. No game or boot ROM.
/* From a scratch copy of the Pico subset with portable/pico.patch applied,
set root to the checkout and use the C units from portable/build.sh:
  cc -O2 -ffunction-sections -fdata-sections -Wl,--gc-sections \
    -Iinclude -Iinclude/rp2350_rv -Iinclude/rp2350_arm \
    src/{cpu,instructions,thumb32,membus,gpio,timer,uart,spi,i2c,pwm,adc,dma,pio,nvic,clocks,usb,rtc,devtools}.c \
    src/{rp2350_arm/m33_cpu,rp2350_rv/rp2350_periph}.c \
    "$root"/engines/picosystem/portable/{board,offline}.c \
    "$root"/tools/picosystem-probe/test-board.c -lm -o test-board && ./test-board
*/
#include "../../engines/picosystem/portable/board.h"
#include "emulator.h"
#include "gpio.h"
#include "pio.h"
#include "pwm.h"
#include "rom.h"
#include "timer.h"
#include <assert.h>
#include <stdio.h>
#include <string.h>

#ifdef NDEBUG
#error "Build the board checks with assertions enabled"
#endif

static const uint8_t boot[ROM_SIZE] = {
    [0x14] = 0x30,
    [0x30] = 'R', 'E', 0x81, 0, 'R', 'P', 0x85, 0, 'F', 'C', 0x89, 0,
};
static unsigned batches, rising;

void pico_pcm(const int16_t *pcm, size_t count) {
    assert(count == 768);
    ++batches;
    rising = 0;
    for (size_t i = 0; i < count; ++i) {
        assert(pcm[2*i] == pcm[2*i+1]);
        if (i && pcm[2*i] > 0 && pcm[2*i-2] <= 0) ++rising;
    }
}

static void step(int mask) {
    unsigned before = batches;
    pico_step(mask);
    assert(batches == before + 1);
}

static void flash(void) {
    uint8_t *data = pico_reset(boot);
    const uint32_t offset = FLASH_SIZE - 4096;
    data[offset] = 7;
    data[offset + 1] = 0x20; // movs r0, #7
    cpu.r[15] = FLASH_BASE + offset;
    cpu_step();
    assert(cpu.r[0] == 7);

    cpu.r[0] = offset;
    cpu.r[1] = 4096;
    assert(rom_intercept(0x80) && data[offset] == 255 && data[FLASH_SIZE-1] == 255);
    cpu.ram[0] = 42;
    cpu.ram[1] = 0x20;
    cpu.r[1] = RAM_BASE;
    cpu.r[2] = 256;
    assert(rom_intercept(0x84) && data[offset] == 42);
    cpu.ram[0] = 255;
    assert(rom_intercept(0x84) && data[offset] == 42); // NOR programming only clears bits.
    cpu.r[1] = 4097;
    assert(rom_intercept(0x80) && data[offset] == 42);
    assert(rom_intercept(0x88));
    cpu.r[15] = FLASH_BASE + offset;
    cpu_step();
    assert(cpu.r[0] == 42); // Fetch the new instruction at the same address.
}

static void timer(void) {
    uint8_t *data = pico_reset(boot);
    const uint32_t vectors[] = {RAM_TOP, FLASH_BASE + 0x109};
    // Write TIMEHW:TIMELW = 1:0, then spin on a branch to self.
    const uint16_t code[] = {0x4802, 0x2101, 0x6001, 0x2100, 0x6041, 0xe7fe};
    const uint32_t base = TIMER_BASE;
    memcpy(data + 0x100, vectors, sizeof(vectors));
    memcpy(data + 0x108, code, sizeof(code));
    memcpy(data + 0x114, &base, sizeof(base));
    assert(pico_boot());
    step(0);
    assert(timer_state.time_us >> 32 == 1);
    assert((uint32_t)timer_state.time_us >= 15990 && (uint32_t)timer_state.time_us <= 16010);
    timer_write32(TIMER_PAUSE, 1);
    const uint64_t paused = timer_state.time_us;
    const uint32_t steps = cores[0].step_count;
    step(0);
    assert(timer_state.time_us == paused);
    assert(cores[0].step_count > steps);
    timer_write32(TIMER_PAUSE, 0);
    timer_write32(TIMER_TIMEHW, 0);
    timer_write32(TIMER_TIMELW, 0);
    timer_write32(TIMER_ALARM0, 12000);
    step(0);
    assert(timer_state.time_us >= 15990 && timer_state.time_us <= 16010);
    assert(timer_read32(TIMER_INTR) & 1);
}

static void controls(void) {
    pico_reset(boot);
    cores[0].is_halted = 1;
    // PicoSystem Y, X, A, B, Down, Right, Left, Up on consecutive pins.
    const unsigned bits[] = {1, 9, 8, 0, 5, 7, 6, 4};
    for (unsigned i = 0; i < 8; ++i) {
        step(1 << bits[i]);
        assert(((~mem_read32(SIO_GPIO_IN) >> 16) & 255) == (1u << i));
    }
    step((1 << 8) | (1 << 6));
    assert(((~mem_read32(SIO_GPIO_IN) >> 16) & 255) == 0x44);
    step(0);
    assert(((~mem_read32(SIO_GPIO_IN) >> 16) & 255) == 0);
}

static void audio(void) {
    pico_reset(boot);
    cores[0].is_halted = 1;
    // 125 MHz / 5 / 25000 = 1 kHz. The piezo is channel B only.
    pwm_write32(5 * 0x14 + PWM_CH_DIV, 5 << 4);
    pwm_write32(5 * 0x14 + PWM_CH_TOP, 24999);
    pwm_write32(5 * 0x14 + PWM_CH_CC, 12500u << 16);
    pwm_write32(PWM_EN, 1 << 5);
    gpio_set_function(11, GPIO_FUNC_PWM);
    step(0);
    assert(rising == 16);
    gpio_set_function(11, GPIO_FUNC_SIO);
    step(0);
    assert(!rising);

    // Route PIO1 to GPIO 11 while the PWM slice remains enabled.
    pio_write32(1, PIO_SM0_PINCTRL, (2u << 29) | (11 << 10));
    pio_write32(1, PIO_SM0_EXECCTRL, 5 << 12);
    pio_write32(1, PIO_TXF0, 125000 - 3);
    pio_write32(1, PIO_CTRL, 1);
    gpio_set_function(11, GPIO_FUNC_PIO1);
    step(0);
    assert(rising == 8);
    gpio_set_function(11, GPIO_FUNC_PIO0);
    step(0);
    assert(!rising);
}

int main(void) {
    controls();
    flash();
    timer();
    audio();
    puts("PicoSystem board checks passed");
}
