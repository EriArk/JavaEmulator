// SPDX-License-Identifier: BSD-3-Clause
.syntax unified
.cpu cortex-m0plus
.thumb
// The emulator has already populated XIP memory with a validated UF2.
// Let the game's second-stage loader configure XIP and enter its vectors.
.global main
.thumb_func
main:
    ldr r0, =0x10000001
    movs r1, #0
    mov lr, r1
    bx r0

.section .text.thumby_flash,"ax",%progbits
// The TinyCircuits JS board exposes flash writes through its breakpoint ABI.
.global thumby_program, thumby_erase
.thumb_func
thumby_program:
    bkpt #27
    bx lr
.thumb_func
thumby_erase:
    bkpt #31
    bx lr
.text

// A USB disk boot has no host transport in either emulator.
.global reset_usb_boot, isr_irq5, async_task_worker
.thumb_func
reset_usb_boot:
.thumb_func
isr_irq5:
.thumb_func
async_task_worker:
    wfe
    b async_task_worker
