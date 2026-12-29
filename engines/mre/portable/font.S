/* SPDX-License-Identifier: GPL-3.0-only */
/* Include only the verified BMP glyph stream. Its OFL travels in assets. */
.section .rodata
.balign 4
.global mre_glyphs
.hidden mre_glyphs
mre_glyphs:
.incbin "bmp.bin"
.section .note.GNU-stack,"",%progbits
