@ SPDX-License-Identifier: GPL-3.0-only
@ Standalone ARM926 diagnostic. The reset vector writes one line to the CX UART.
.syntax unified
.cpu arm926ej-s
.arm
.global _start
_start:
    ldr r0, =0x90020000
    adr r1, message
write:
    ldrb r2, [r1], #1
    cmp r2, #0
    strne r2, [r0]
    bne write
idle:
    b idle
message:
    .asciz "AbyssME TI-Nspire CX UART OK\n"
