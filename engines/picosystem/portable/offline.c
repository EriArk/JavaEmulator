// SPDX-License-Identifier: GPL-3.0-only
// No radio, Ethernet, debug socket, UART host, virtual I2C slaves or host threads.
// The interpreter steps both M0+ cores cooperatively in the frontend game thread.
#include "emulator.h"
#include "cyw43.h"
#include "w5500.h"
#include "w6300.h"
#include "wire.h"
#include "netbridge.h"
#include "gdb.h"
#include "corepool.h"
#include "i2c_bitbang.h"

gdb_state_t gdb;
cyw43_state_t cyw43;
uint64_t picoemu_nd_wait_until_ms;
int gdb_check_watchpoint_read(uint32_t address, uint32_t size) { return 0; }
int gdb_check_watchpoint_write(uint32_t address, uint32_t size) { return 0; }
void corepool_start_core_thread(int id) {}
void corepool_wake_cores(void) {}
void i2c_bb_observe(uint32_t before, uint32_t after) {}
void i2c_bb_reset(void) {}
int cyw43_pio_phase_is_idle(void) { return 1; }
uint32_t cyw43_pio_rx_read(void) { return 0; }
int cyw43_pio_rx_ready(void) { return 0; }
void cyw43_pio_sm_restart(void) {}
void cyw43_pio_tx_write(uint32_t word) {}
int wire_uart_active(int id) { return 0; }
void wire_send_uart(int id, uint8_t data) {}
int net_bridge_uart_active(int id) { return 0; }
void net_bridge_uart_tx(int id, uint8_t data) {}
int w5500_board_enabled(void) { return 0; }
void w5500_board_gpio_write(uint32_t pin, uint32_t level) {}
int w6300_board_enabled(void) { return 0; }
void w6300_board_gpio_write(uint32_t pin, uint32_t level) {}
int w6300_pio_exec_out_drop(int block, int sm) { return 0; }
int w6300_pio_is_armed(int block, int sm) { return 0; }
void w6300_pio_pinctrl(int block, int sm) {}
int w6300_pio_rx_level(int block, int sm) { return 0; }
uint32_t w6300_pio_rx_read(int block, int sm) { return 0; }
int w6300_pio_rx_ready(int block, int sm) { return 0; }
void w6300_pio_sm_restart(int block, int sm) {}
void w6300_pio_tx_write(int block, int sm, uint32_t word) {}
