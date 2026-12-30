/* SPDX-License-Identifier: GPL-3.0-only */
ENTRY(start)
SECTIONS {
    .text 0x11000 : { *(.text.start) *(.text*) *(.rodata*) }
    ASSERT(start == 0x11000 && SIZEOF(.text) <= 0x2000, "unexpected entry or text size")
    imports = 0x13080;
    .data 0x14000 : { *(.data*) }
    ASSERT(SIZEOF(.data) == 0, "expected zero-initialized data only")
    .bss 0x14000 (NOLOAD) : { *(.bss*) *(COMMON) }
    ASSERT(SIZEOF(.bss) <= 0x2000, "data exceeds PE mapping")
    /DISCARD/ : { *(.ARM.exidx*) *(.ARM.extab*) *(.comment) *(.ARM.attributes) }
}
