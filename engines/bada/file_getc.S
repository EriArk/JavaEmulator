// SPDX-License-Identifier: GPL-3.0-only
// Guest-side fast path for s3eFileGetChar. The linker supplies a descriptor
// immediately after this routine: handle, source address, cursor, length, fallback.
.syntax unified
.arm
.text
.global file_getc
file_getc:
    adr r1, descriptor
    ldr r2, [r1]
    cmp r0, r2
    ldrne pc, [r1, #16]
    ldr r2, [r1, #8]
    ldr r3, [r1, #12]
    cmp r2, r3
    mvnhs r0, #0
    bxhs lr
    ldr r3, [r1, #4]
    ldrb r0, [r3, r2]
    add r2, r2, #1
    str r2, [r1, #8]
    bx lr
descriptor:
