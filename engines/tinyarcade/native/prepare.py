"""Bind the pinned SAMD21 backend to the TinyScreen+ board."""
import sys
from pathlib import Path

path = Path(sys.argv[1])
source = path.read_text()
def replace(old, new):
    global source
    if source.count(old) != 1:
        raise ValueError(old)
    source = source.replace(old, new)

replace("return 0b11010010u", "return 0b11010110u")  # board uses the internal 32 kHz oscillator
replace('vectorBase = 0x4000;', 'vectorBase = 0x10000;')
replace('static int sd_selected(void) { return (portA_out & (1u << 27)) == 0; }',
        'static int sd_selected(void) { return (portA_out & (1u << 18)) == 0; }')
replace('case 0x20: return (out & dir) | ~dir;', 'case 0x20: return ((out & dir) | ~dir) & tiny_inputs(group);')
replace('static uint32_t port_read(', 'static uint32_t tiny_inputs(int group);\nstatic uint32_t port_read(')
replace('static uint32_t periph_read(uint32_t a, uint32_t m) {', '#include "tiny-board.h"\nstatic uint32_t periph_read(uint32_t a, uint32_t m) {')
replace('    case P_SERCOM5:\n        return', '    case APB_PERIPH(0x42000c00u): return r == 0x18 ? 7 : r == 0x28 ? tiny_sd_reply : 0;\n    case P_SERCOM5:\n        return')
replace('return r == 0x18 ? 1u | ((m >> 16) ? adc_random() << 16 : 0) : 0;',
        'return r == 0x10 ? tiny_mux : r == 0x18 ? 1u | (tiny_adc() << 16) : 0;')
replace('    case P_DAC:\n        if (r', '''    case APB_PERIPH(0x42000c00u):
        if (r == 0x28) { ser4_data = 0xff; sd_byte((uint8_t)v); tiny_sd_reply = ser4_data; }
        return;
    case P_ADC:
        if (r == 0x10 && (m & 0xff)) tiny_mux = v & 31;
        return;
    case P_DAC:
        if (r''')
start = source.index('    st7735_byte(v);', source.index('static void sercom4_write(uint8_t v) {'))
end = source.index('    { /* temporisation',start)
source = source[:start] + '    tiny_display(v);\n' + source[end:]
path.write_text(source)
