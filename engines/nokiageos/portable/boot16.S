// SPDX-License-Identifier: GPL-3.0-only
// Original 16-bit MBR for a disk made by GeosFat16. The installer reserves
// a contiguous extent for the player's KERNEL.SYS and writes its LBA/count.
// DOSBox starts us at 0000:7c00, sometimes with DL set to a floppy drive.
.intel_syntax noprefix
.code16
.text
.global _start
_start:
    cli
    xor ax, ax
    mov ds, ax
    mov ax, 0x9000
    mov es, ax
    mov ss, ax
    mov sp, 0x8000
    cld
    mov si, 0x7c00
    xor di, di
    mov cx, 256
    rep movsw
    ljmp 0x9000, relocated - _start
relocated:
    sti
    push cs
    pop ds
    mov si, word ptr [432]
    mov di, word ptr [434]
    mov ax, 0x60
    mov es, ax
next:
    // Convert LBA to cylinder/head/sector for 16 heads, 63 sectors.
    mov ax, si
    xor dx, dx
    mov bx, 63
    div bx
    mov cl, dl
    inc cl
    mov dh, al
    and dh, 15
    shr ax, 4
    mov ch, al
    mov dl, 0x80
    xor bx, bx
    mov ax, 0x0201
    int 0x13
    jc failed
    mov ax, es
    add ax, 32
    mov es, ax
    inc si
    dec di
    jnz next
    xor bp, bp
    mov bx, 0x80
    mov dx, bx
    ljmp 0x60, 0
failed:
    int 0x18
    jmp failed
