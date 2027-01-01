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
#include "nvic.h"
#include "pio.h"
#include "pwm.h"
#include "rom.h"
#include "spi.h"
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

// Compare instruction timing against the full NVIC path on each core.
// A branch to itself takes two cycles. Keep interrupts pending for inspection.
static void systick(void) {
    uint8_t *data = pico_reset(boot);
    const uint16_t branch = 0xe7fe;
    memcpy(data + 0x108, &branch, sizeof(branch));
    cpu.primask = 1;
    cpu.r[15] = FLASH_BASE + 0x108;
    num_active_cores = 2;
    const systick_state_t cases[] = {
        {.csr = 0, .rvr = 9, .cvr = 5}, // disabled
        {.csr = 7, .rvr = 9, .cvr = 3}, // one cycle left
        {.csr = 7, .rvr = 9, .cvr = 2}, // exact expiry
        {.csr = 1, .rvr = 9, .cvr = 1}, // reload without interrupt
        {.csr = 3, .rvr = 1, .cvr = 0}, // multiple expiries
        {.csr = 3, .rvr = 0, .cvr = 0}, // fire once
        {.csr = 3, .zero_fired = 1},
        {.csr = 0x10007, .rvr = 9, .cvr = 8, .pending = 1},
    };
    for (int core = 0; core < NUM_CORES; ++core) {
        set_active_core(core);
        for (unsigned i = 0; i < sizeof(cases) / sizeof(cases[0]); ++i) {
            systick_states[core ^ 1] = cases[1];
            systick_states[core] = cases[i];
            systick_tick(2);
            const systick_state_t expected = systick_states[core];
            systick_states[core] = cases[i];
            cpu_step();
            assert(!memcmp(&systick_states[core], &expected, sizeof(expected)));
            assert(!memcmp(&systick_states[core ^ 1], &cases[1], sizeof(expected)));
        }
    }
    set_active_core(CORE0);
    num_active_cores = 1;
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

// Finish one transfer, then overwrite the start of the next one before
// pico_step returns to the host. A second step must report no new frame.
static const uint32_t *two_writes(uint8_t *data, uint32_t port, uint32_t last, uint32_t next) {
    const uint32_t vectors[] = {RAM_TOP, FLASH_BASE + 0x109};
    const uint16_t code[] = {0x6001, 0x6002, 0xe7fe}; // str r1,[r0] / str r2,[r0] / b .
    memcpy(data + 0x100, vectors, sizeof(vectors));
    memcpy(data + 0x108, code, sizeof(code));
    assert(pico_boot());
    cores[0].r[0] = port;
    cores[0].r[1] = last;
    cores[0].r[2] = next;
    const uint32_t *frame = pico_step(0);
    assert(frame && !pico_step(0));
    return frame;
}

static void spi_command(unsigned cmd) {
    gpio_state.gpio_out &= ~(1u << 9);
    spi_write32(0, SPI_SSPDR, cmd);
    gpio_state.gpio_out |= 1u << 9;
}

static void spi_range(unsigned cmd, unsigned first, unsigned last) {
    spi_command(cmd);
    spi_write32(0, SPI_SSPDR, first >> 8);
    spi_write32(0, SPI_SSPDR, first & 255);
    spi_write32(0, SPI_SSPDR, last >> 8);
    spi_write32(0, SPI_SSPDR, last & 255);
}

static void display(void) {
    uint8_t *data = pico_reset(boot);
    pio_write32(0, PIO_SM0_EXECCTRL, 14 << 12);
    pio_write32(0, PIO_INSTR_MEM0, 0x80a0);
    for (unsigned i = 1; i <= 14; ++i) pio_write32(0, PIO_INSTR_MEM0 + i * 4, 0xa042);

    // A disabled SM and a different loop of the same length keep their data.
    pio_write32(0, PIO_TXF0, 1);
    assert(pio_read32(0, PIO_FLEVEL) == 1);
    pio_write32(0, PIO_CTRL, 1);
    pio_write32(0, PIO_INSTR_MEM0 + 14 * 4, 0);
    pio_write32(0, PIO_TXF0, 2);
    assert(pio_read32(0, PIO_FLEVEL) == 2);
    pio_write32(0, PIO_CTRL, 0x11); // Restart and enable SM0.
    pio_write32(0, PIO_INSTR_MEM0 + 14 * 4, 0xa042);
    for (unsigned i = 0; i < 240 * 240 / 4 - 1; ++i) pio_write32(0, PIO_TXF0, 0xf123f456);
    assert(pio_read32(0, PIO_FLEVEL) == 0);
    const uint32_t *frame = two_writes(data, PIO0_BASE + PIO_TXF0, 0xf789fabc, 0);
    assert(frame[0] == 0x112233 && frame[1] == frame[0]);
    assert(frame[2] == 0x445566 && frame[3] == frame[2]);
    assert(frame[240 * 240 - 3] == 0x778899 && frame[240 * 240 - 1] == 0xaabbcc);

    // Replace two pixels through SPI0, keeping the full frame around them.
    spi_range(0x2a, 5, 6);
    spi_range(0x2b, 8, 8);
    spi_command(0x2c);
    spi_write32(0, SPI_SSPCR0, 15);
    spi_write32(0, SPI_SSPDR, 0xf800);
    frame = two_writes(data, SPI0_BASE + SPI_SSPDR, 0x07e0, 0x001f);
    const unsigned pos = 8 * 240 + 5;
    assert(frame[pos] == 0xff0000 && frame[pos+1] == 0x00ff00);
    assert(frame[pos-1] == 0x112233 && frame[pos+2] == 0x445566);

    // The RGB565 window extends past both edges of the panel.
    spi_write32(0, SPI_SSPCR0, 7);
    spi_range(0x2a, 239, 240);
    spi_range(0x2b, 239, 240);
    spi_command(0x2c);
    spi_write32(0, SPI_SSPCR0, 15);
    spi_write32(0, SPI_SSPDR, 0x001f);
    spi_write32(0, SPI_SSPDR, 0);
    spi_write32(0, SPI_SSPDR, 0);
    frame = two_writes(data, SPI0_BASE + SPI_SSPDR, 0, 0);
    assert(frame[240 * 240 - 1] == 0x0000ff && frame[pos] == 0xff0000);

    // Original 32blit low-half-first RGB565 on GPIO 7.
    data = pico_reset(boot);
    pio_write32(0, PIO_SM0_PINCTRL, 7);
    pio_write32(0, PIO_SM0_EXECCTRL, 18 << 12);
    pio_write32(0, PIO_INSTR_MEM0 + 4, 0x6050);
    for (unsigned i = 0; i < 240 * 240 / 4 - 1; ++i) pio_write32(0, PIO_TXF0, 0x001ff800);
    frame = two_writes(data, PIO0_BASE + PIO_TXF0, 0x07e0ffff, 0);
    assert(frame[0] == 0xff0000 && frame[2] == 0x0000ff);
    assert(frame[240 * 240 - 4] == 0xffffff && frame[240 * 240 - 1] == 0x00ff00);

    // The SDK can also send full resolution RGB444 pairs on the same pin.
    data = pico_reset(boot);
    pio_write32(0, PIO_SM0_PINCTRL, 7);
    pio_write32(0, PIO_SM0_EXECCTRL, 8 << 12);
    for (unsigned i = 0; i < 240 * 240 / 2 - 1; ++i) pio_write32(0, PIO_TXF0, 0xff00f00f);
    frame = two_writes(data, PIO0_BASE + PIO_TXF0, 0xf123f456, 0);
    assert(frame[0] == 0xff0000 && frame[1] == 0x0000ff);
    assert(frame[240 * 240 - 2] == 0x112233 && frame[240 * 240 - 1] == 0x445566);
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
    systick();
    display();
    audio();
    puts("PicoSystem board checks passed");
}
