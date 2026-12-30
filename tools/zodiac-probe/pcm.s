@ SPDX-License-Identifier: GPL-3.0-only
@ Number the input frames so the host can check the exact resampling sequence.
.syntax unified
.cpu arm920t
.arm
.text
.macro call slot
    ldr ip, [r4, #(4 * \slot)]
    mov lr, pc
    bx ip
.endm
    b entry
    .space 24
    .ascii "ANWT"
    .word 1
    .ascii "rwdc"
    .space 32
glue: .word 0
entry:
    cmp r0, #0
    streq r1, glue
    bxeq lr
    push {r4,lr}
    sub sp, sp, #32
    ldr r4, glue
    mov r1, #1
    ldr r2, =RATE
    mov r3, #0x12
.ifdef EXTENDED
    @ SndStreamCreateExtended takes an extra encoding and a byte count.
    str r3, [sp]
    mov r3, r2
    mov r2, #0
    add ip, sp, #4
    mov r0, #96
.else
    mov ip, sp
    mov r0, #24
.endif
    str r0, [ip, #12]
    str r1, [ip]
    adr r0, callback
    str r0, [ip, #4]
    add r0, sp, #28
    str r0, [ip, #8]
    mov r0, #0
    str r0, [sp, #28]
    str r0, [ip, #16]
    add r0, sp, #24
.ifdef EXTENDED
    call 501
.else
    call 147
.endif
    cmp r0, #0
    bne done
    ldr r0, [sp, #24]
    call 154
    cmp r0, #0
    bne done
    mov r0, #32
    call 161
    ldr r0, [sp, #24]
    call 148
done:
    add sp, sp, #32
    pop {r4,lr}
    bx lr

callback:
    ldr r1, [r0]
.ifdef EXTENDED
    ldr ip, [r3]
    cmp r1, #24
.ifdef GAP_STATUS
    @ Refuse one refill. Bit 16 marks the attempt outside the emitted halfwords.
    bne 2f
    orr r1, r1, #65536
    str r1, [r0]
    mov ip, #0
    str ip, [r3]
    mov r0, #GAP_STATUS
    bx lr
2:
.else
    @ Return just the one frame skipped at the first 48 kHz boundary.
    moveq ip, #4
.endif
    str ip, [r3]
    lsr r3, ip, #2
.endif
1:  add r1, r1, #1
    rsb ip, r1, #0
    strh r1, [r2], #2
    strh ip, [r2], #2
    subs r3, r3, #1
    bne 1b
    str r1, [r0]
    mov r0, #0
    bx lr
