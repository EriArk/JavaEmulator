ENTRY(start)
SECTIONS {
    . = ORIGIN_ADDR;
    .text : { KEEP(*(.boot)) KEEP(*(.vectors)) *(.text*) *(.rodata*) }
    .bss 0x20000000 (NOLOAD) : { *(.bss*) }
    /DISCARD/ : { *(.ARM.exidx*) *(.comment*) }
}
