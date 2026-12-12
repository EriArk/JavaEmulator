ENTRY(start)
SECTIONS {
    . = 0;
    .text : { KEEP(*(.vectors)) *(.text*) *(.rodata*) }
    .bss 0x10000000 (NOLOAD) : { *(.bss*) }
    /DISCARD/ : { *(.ARM.exidx*) *(.comment*) }
}
