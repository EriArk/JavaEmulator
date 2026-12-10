// SPDX-License-Identifier: GPL-2.0-only
// Include the copyright owner's unmodified, software-only Qfplib release.
.global qfp_lib_start
.include "qfplib-m0-full.s"

// The RP2040 ABI returns sine and cosine in r0:r1 and r2:r3.
.global guest_dsincos
.thumb_func
guest_dsincos:
    push {r0,r1,r4,r5,r6,lr}
    bl qfp_dsin
    mov r4, r0
    mov r5, r1
    ldr r0, [sp]
    ldr r1, [sp,#4]
    bl qfp_dcos
    mov r2, r0
    mov r3, r1
    mov r0, r4
    mov r1, r5
    add sp, #8
    pop {r4,r5,r6,pc}
.global guest_math_end
guest_math_end:
