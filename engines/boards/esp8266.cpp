// SPDX-License-Identifier: GPL-3.0-only
#include "esp/esp_machine.h"
#include "panel.h"
#include "speaker.h"

static EspMachine *machine;
static unsigned pressed;

// ESP8266 Wire bit-bangs SDA4/SCL5. Sample the master's open-drain
// outputs separately from the slave driving ACK and read-data bits.
class EspboyMachine : public EspMachine {
    enum Phase { Idle, Receive, Ack, Send, MasterAck } phase = Idle;
    bool clock = true, data = true, address = true, first = true;
    bool reading = false, selected = false, driveLow = false, ackClock = false;
    unsigned bits = 0, byte = 0, device = 0, reg = 0;
    unsigned char regs[32] = {};

    unsigned outgoing() const {
        if (device == 0x60) return 0x80; // MCP4725 ready flag
        if (reg == 0x12) return ((~pressed & regs[0]) | (regs[0x14] & ~regs[0])) & 255;
        if (reg == 0x13) return (regs[1] | regs[0x15]) & 255;
        return regs[reg & 31];
    }
    void advance() { if (!(regs[0x0a] & 0x20)) reg = (reg + 1) % 22; }
    void transfer(bool scl, bool sda) {
        if (clock && scl && data != sda) {
            phase = sda ? Idle : Receive;
            address = true; driveLow = false; bits = byte = 0;
        } else if (!clock && scl) {
            if (phase == Receive) {
                byte = (byte << 1) | sda;
                if (++bits == 8) {
                    if (address) {
                        device = byte >> 1; selected = device == 0x20 || device == 0x60;
                        reading = byte & 1; first = true; address = false;
                    } else if (device == 0x20) {
                        if (first) { reg = byte & 31; first = false; }
                        else { regs[reg] = byte; advance(); }
                    }
                    phase = Ack; ackClock = false;
                }
            } else if (phase == Ack) ackClock = true;
            else if (phase == Send) ++bits;
            else if (phase == MasterAck) { selected = !sda; ackClock = true; }
        } else if (clock && !scl) {
            if (phase == Ack && !ackClock) driveLow = selected;
            else if (phase == Ack || (phase == MasterAck && ackClock)) {
                phase = !selected ? Idle : reading ? Send : Receive;
                byte = bits = 0;
                driveLow = phase == Send && !(outgoing() & 0x80);
            } else if (phase == Send) {
                if (bits == 8) { phase = MasterAck; driveLow = false; ackClock = false; advance(); }
                else driveLow = !(outgoing() & (0x80u >> bits));
            }
        }
        clock = scl; data = sda;
        set_gpio_input(4, sda && !driveLow);
        set_gpio_input(5, scl);
    }
public:
    EspboyMachine() : EspMachine(esp::CHIP_ESP8266) { regs[0] = regs[1] = 255; }
    bool write(u32 addr, unsigned size, u32 value) override {
        bool ok = EspMachine::write(addr, size, value);
        if (ok && addr >= 0x60000300 && addr <= 0x60000314) {
            bool in, out, enabled;
            gpio_state(0, in, out, enabled);
            speaker_update(elapsed_us(), enabled && out ? 200 : 0);
            gpio_state(4, in, out, enabled);
            bool sda = !enabled || out;
            gpio_state(5, in, out, enabled);
            transfer(!enabled || out, sda);
        }
        return ok;
    }
};

class PanelBus : public Esp32Spi::Bus {
    void select(unsigned, unsigned, unsigned, u64) {}
    void deselect(u64) {}
    void exchange(const Esp32Spi::Transfer &t, Bytes &, u64) {
        bool input, dc, enabled;
        machine->gpio_state(16, input, dc, enabled);
        for (size_t i = 0; i < t.tx.size(); ++i) panel_byte(dc, t.tx[i]);
    }
};

extern "C" int board_open(unsigned char *game, int length, unsigned char *rom, int rom_length) {
    if (machine || length <= 0 || length > 4 * 1024 * 1024 || rom_length != 65536) return 0;
    Bytes flash((char *)game, length);
    flash.resize(4 * 1024 * 1024, (char)0xff);
    esp::FlashImage layout;
    std::string error;
    if (!esp::parse_flash(flash, esp::CHIP_ESP8266, layout, &error)) return 0;
    machine = new EspboyMachine();
    if (!machine->load(flash, layout, false, &error)
            || !machine->load_rom(Bytes((char *)rom, rom_length), &error)) return 0;
    panel_origin(2, 3); // ST7735 128x128 green-tab panel RAM offset
    static PanelBus panel;
    machine->set_spi_bus(1, &panel);
    return 1;
}
extern "C" int board_step(unsigned budget) {
    // Firmware calibrates the SDK and flash timing against CCOUNT during boot.
    if (board_generation() < 128 * 128) {
        XtensaResult result = machine->run(budget);
        speaker_update(machine->elapsed_us(), level);
        return result == XTENSA_OK || result == XTENSA_WAIT;
    }
    // Pace the 80 MHz guest's timers separately from interpreter throughput.
    // Small quanta keep GPIO, CCOUNT and peripheral deadlines progressing together.
    while (budget) {
        unsigned steps = budget < 128 ? budget : 128;
        u64 start = machine->elapsed_us();
        XtensaResult result = machine->run(steps);
        if (result != XTENSA_OK && result != XTENSA_WAIT) return 0;
        unsigned minimum = steps / 8;
        u64 elapsed = machine->elapsed_us() - start;
        if (elapsed < minimum) machine->advance_board_us(minimum - (unsigned)elapsed);
        budget -= steps;
    }
    speaker_update(machine->elapsed_us(), level);
    return 1;
}
extern "C" void board_keys(unsigned keys) { pressed = keys; }

extern "C" const char *board_flash() { return machine->flash().data(); }

extern "C" double board_time_ms() { return machine->elapsed_us() / 1000.0; }
