// SPDX-License-Identifier: GPL-3.0-only
// SPMP8000 NativeGE sound check. The handoff supplies the function table in r0.
.syntax unified
.arm
.text
.global _start
_start:
    mov r4, r0
    mov r0, #2          @ MIDI resource
    mov r1, #0          @ repeat
    ldr r2, =resource
    ldr r3, [r4, #0xdc] @ NativeGE_playRes
    blx r3
wait:
    mov r0, #1
    ldr r3, [r4, #0x11c] @ cyg_thread_delay
    blx r3
    b wait
.balign 4
resource:
    .word midi, endmidi-midi
midi:
    .ascii "MThd"
    .byte 0,0,0,6,0,0,0,1,0,96
    .ascii "MTrk"
    .byte 0,0,0,15,0,0xc0,48,0,0x90,60,100,96,0x80,60,0,0,0xff,0x2f,0
endmidi:
