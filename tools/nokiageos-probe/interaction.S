// SPDX-License-Identifier: GPL-3.0-only
// Standalone test sector. Report BIOS key presses and elapsed ticks through VGA.
.intel_syntax noprefix
.code16
.text
    cli
    xor ax, ax
    mov ss, ax
    mov sp, 0x7c00
    mov ds, ax
    sti
    mov ax, 0x12
    int 0x10
    mov ax, 0x0305
    xor bx, bx                  # 250 ms before repeat, then 33 ms
    int 0x16
    mov bp, 300
    mov di, 12
ready:
    mov cx, bp
    mov dx, 10
    call dot
    inc bp
    // Discard any trailing repeats while waiting for the next F1 delimiter.
wait_f1:
    xor ah, ah
    int 0x16
    cmp ax, 0x3b00
    jne wait_f1
    mov si, [0x46c]
    mov dx, di
    add di, 16
poll:
    mov ax, [0x46c]
    sub ax, si
    cmp ax, 8
    jae ready
    mov ah, 1
    int 0x16
    jnz record
    hlt
    jmp poll
record:
    xor ah, ah
    int 0x16
    movzx cx, ah                # scan code
    call dot
    mov cx, [0x46c]
    sub cx, si
    add cx, 256                 # tick offset on the same row
    call dot
    inc dx
    cmp dx, di
    jb poll
    jmp ready
dot:
    mov ax, 0x0c0f
    xor bx, bx
    int 0x10
    ret
.org 510
.word 0xaa55
