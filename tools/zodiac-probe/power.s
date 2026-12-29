@ SPDX-License-Identifier: GPL-3.0-only
@ Exercise the periodic Palm battery query without waiting for a game timer.
.syntax unified
.cpu arm920t
.arm
.text
    b entry
    .space 24
    .ascii "ANWT"
    .word 1
    .ascii "rwdc"
    .space 32
entry:
    cmp r0, #0
    bxeq lr
    push {r4,lr}
    sub sp, sp, #16
    mov r0, #0
    str r0, [sp]
    add r1, sp, #8
    str r1, [sp, #4]
    ldr r1, =0xa5a5a5a5
    str r1, [sp, #8]
    str r1, [sp, #12]
    add r1, sp, #10
    add r2, sp, #12
    mov r3, #0
.ifdef SET_POWER
    mov r0, #1
.endif
    ldr ip, [r9, #-8]
    ldr ip, [ip, #(503 * 4)]
    mov lr, pc
    bx ip
    @ A one-byte plugged flag and two halfword thresholds. The bytes
    @ between and after the outputs must retain their sentinel values.
    cmp r0, #400
    ldr r1, [sp, #8]
    ldr r2, =0x015ea501
    cmpeq r1, r2
    ldr r1, [sp, #12]
    ldr r2, =0xa5a5014a
    cmpeq r1, r2
    moveq r0, #0
    movne r0, #1
    add sp, sp, #16
    pop {r4,lr}
    bx lr
