@ SPDX-License-Identifier: GPL-3.0-only
.syntax unified
.thumb
.cpu cortex-m33
.section .text
.word 0x20020000
.word 0x10000041
.org 0x40
reset:
    ldr r1, =0x40080008   @ SPI0 DR
    movs r0, #0x2c        @ RAMWR
    str r0, [r1]
    ldr r2, =0xd0000014   @ GPIO_OUT_SET
    movs r0, #1
    lsls r0, r0, #16
    str r0, [r2]
    ldr r2, =0x10fff000   @ high flash page
    ldrb r0, [r2]
    str r0, [r1]
    ldrb r0, [r2, #1]
    str r0, [r1]
    ldr r2, =0xd0000004   @ GPIO_IN
    movs r4, #1
    lsls r4, r4, #21      @ A is active low
wait_down:
    ldr r0, [r2]
    tst r0, r4
    bne wait_down
    movs r0, #7
    str r0, [r1]
    movs r0, #0xe0
    str r0, [r1]
wait_up:
    ldr r0, [r2]
    tst r0, r4
    beq wait_up
    movs r0, #0xf8
    str r0, [r1]
    movs r0, #0
    str r0, [r1]
halt:
    b halt
.ltorg
