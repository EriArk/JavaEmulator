@ SPDX-License-Identifier: GPL-3.0-only
@ Original, position independent ARMv4T guest. No SDK, startup object or firmware.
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
    push {r4-r11,lr}
    sub sp, sp, #164
    add r5, sp, #32
    ldr r4, glue

    @ Read independent PRC and companion database resources.
    ldr r0, =0x54455354
    mov r1, #7
    call 25
    call 131
    ldrh r7, [r0]
    ldr r0, =0x54455354
    mov r1, #8
    call 25
    call 131
    ldrh r8, [r0]

    @ A separate RGB565 surface is filled by the accelerator and blitted.
    mov r0, r5
    mov r1, #0
    call 350
    ldr r0, [r5]
    add r1, r5, #4
    call 354
    ldr r0, [r5]
    add r1, r5, #8
    adr r2, description
    call 357
    ldr r0, [r5, #8]
    adr r1, full
    ldr r2, =0x0000ff00
    call 374
    ldr r0, [r5, #4]
    adr r1, destination
    ldr r2, [r5, #8]
    adr r3, full
    call 367
    ldr r0, [r5, #4]
    add r1, r5, #12
    call 362
    ldr r6, [r5, #12]
    strh r7, [r6, #0]
    strh r8, [r6, #2]

    @ A versioned guest preference records the last completed input check.
    mov r0, #2
    strh r0, [r5, #16]
    mov r0, #0
    strh r0, [r5, #20]
    mov r0, #1
    str r0, [sp]
    ldr r0, =0x41595a44
    mov r1, #7
    add r2, r5, #20
    add r3, r5, #16
    call 140
    ldrh r7, [r5, #20]
    strh r7, [r6, #4]

    @ Read an installer asset, then confirm that parent paths are refused.
    mov r0, #2
    adr r1, asset
    mov r2, #2
    add r3, r5, #24
    call 223
    cmp r0, #0
    bne failed
    ldr r0, [r5, #24]
    mov r1, #2
    add r2, r5, #28
    mov r3, #0
    call 224
    ldrh r0, [r5, #28]
    strh r0, [r6, #6]
    ldr r0, [r5, #24]
    call 217
    mov r0, #2
    adr r1, parent
    call 218
    cmp r0, #0
    beq failed

    @ Use a writable SD record independently of the preferences database.
    mov r0, #2
    adr r1, score
    mov r2, #6
    add r3, r5, #64
    call 223
    cmp r0, #0
    bne failed
    ldr r0, [r5, #64]
    mov r1, #1
    add r2, r5, #68
    mov r3, #0
    call 224
    cmp r0, #0
    bne failed
    ldrb r0, [r5, #68]
    cmp r0, #5
    moveq r0, #0xf800
    movne r0, #0
    strh r0, [r6, #12]
    @ A symlink on the card must not expose a different directory.
    mov r0, #2
    adr r1, linked
    call 218
    cmp r0, #0
    beq failed

    @ Set up TwInput and a fixed-length stereo sound callback.
    add r0, r5, #32
    call 324
    ldr r0, [r5, #32]
    adr r1, format
    mov r2, #20
    call 333
    mov r0, #1
    str r0, [sp]
    adr r0, audio
    str r0, [sp, #4]
    mov r0, #0
    str r0, [sp, #8]
    mov r0, #512
    str r0, [sp, #12]
    add r0, r5, #36
    mov r1, #1
    ldr r2, =44100
    mov r3, #0x12
    call 147
    ldr r0, [r5, #36]
    call 154

    @ The ARM caller enters Thumb code and returns to ARM via BX.
    adr r0, thumb_color
    add r0, r0, #1
    mov lr, pc
    bx r0
    strh r0, [r6, #8]
    mov r8, #0
loop:
    ldr r0, [r5, #4]
    mov r1, #0
    call 363
    ldr r0, [r5]
    call 356
    call 125
    tst r0, #0x20000000
    bne done
    mov r10, r0
    ldr r0, [r5, #32]
    add r1, r5, #40
    mov r2, #20
    call 336
    mov r0, #0
    strh r0, [r6, #10]
    ldr r1, =0x10040000
    cmp r10, r1
    bne loop
    ldr r0, [r5, #40]
    cmp r0, #77
    bne loop
    ldr r0, [r5, #44]
    cmp r0, #113
    bne loop
    ldr r0, [r5, #48]
    cmp r0, #0
    beq loop
    ldr r0, [r5, #52]
    cmn r0, #8192
    bne loop
    ldr r0, [r5, #56]
    cmp r0, #4096
    bne loop
    ldr r0, =0xffff
    strh r0, [r6, #10]
    cmp r8, #0
    bne loop
    mov r8, #1
    mov r0, #2
    str r0, [sp]
    mov r0, #1
    str r0, [sp, #4]
    eor r7, r7, #31
    strh r7, [r5, #20]
    ldr r0, =0x41595a44
    mov r1, #7
    mov r2, #3
    add r3, r5, #20
    call 142
    ldr r0, [r5, #64]
    mov r1, #0
    mov r2, #0
    call 228
    mov r0, #5
    strb r0, [r5, #68]
    ldr r0, [r5, #64]
    mov r1, #1
    add r2, r5, #68
    mov r3, #0
    call 233
    cmp r0, #0
    bne failed
    b loop

failed:
    mov r0, #1
    b finish
done:
    ldr r0, [r5, #64]
    call 217
    ldr r0, [r5, #36]
    call 148
    mov r0, #0
finish:
    add sp, sp, #164
    pop {r4-r11,lr}
    bx lr

audio:
    ldr r0, =0xc0002000
1:  str r0, [r2], #4
    subs r3, r3, #1
    bne 1b
    mov r0, #0
    bx lr
.thumb
thumb_color:
    movs r0, #31
    bx lr
.arm
.balign 4
description: .word 24, 16, 8, 0, 1, 1
full: .word 0, 0, 16, 8
destination: .word 464, 312
format: .word 256, 257, 258, 259, 260
asset: .asciz "/PALM/Programs/Probe/pixel.bin"
.balign 4
score: .asciz "/PALM/Programs/Probe/record"
.balign 4
linked: .asciz "/link/outside.bin"
.balign 4
parent: .asciz "/../outside.bin"
.balign 4
.ltorg
