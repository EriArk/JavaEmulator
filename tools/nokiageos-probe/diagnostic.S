// SPDX-License-Identifier: GPL-3.0-only
// Generated DOS MZ for a future check of the linked interpreter.
// A white dot at (10,10) indicates startup. Enter writes PROBE.SAV.
// A second dot at (11,10) indicates the file was found or just written.
.intel_syntax noprefix
.code16
.text
image:
.word 0x5a4d, end - image, 1, 0, 2, 0x100, 0xffff, 0
.word 0x1000, 0, 0, 0, 0x1c, 0, 0, 0
start:
    push cs
    pop ds
    mov ax, 0x12
    int 0x10
    mov cx, 10
    call dot
    mov dx, name - start
    mov ax, 0x3d00
    int 0x21
    jc wait_key
    mov bx, ax
    mov dx, data - start
    mov cx, 1
    mov ah, 0x3f
    int 0x21
    cmp ax, 1
    jne fail
    cmp byte ptr [data - start], 'G'
    jne fail
    jmp close
wait_key:
    xor ah, ah
    int 0x16
    cmp al, 13
    jne wait_key
    mov dx, name - start
    xor cx, cx
    mov ah, 0x3c
    int 0x21
    jc fail
    mov bx, ax
    mov dx, data - start
    mov cx, 1
    mov ah, 0x40
    int 0x21
    jc fail
    cmp ax, 1
    jne fail
close:
    mov ah, 0x3e
    int 0x21
    jc fail
    mov cx, 11
    call dot
    jmp wait_key
dot:
    mov ax, 0x0c0f
    xor bx, bx
    mov dx, 10
    int 0x10
    ret
fail:
    mov ax, 0x4c01
    int 0x21
name: .asciz "PROBE.SAV"
data: .byte 'G'
end:
