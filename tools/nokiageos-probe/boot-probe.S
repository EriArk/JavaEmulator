// SPDX-License-Identifier: GPL-3.0-only
// Replace the first sector of GeosProbe's generated 80,001-byte pattern.
// No DOS services are available on this path.
.intel_syntax noprefix
.code16
.text
start:
    mov ax, cs
    cmp ax, 0x60
    jne fail
    cmp bx, 0x80
    jne fail
    cmp dx, bx
    jne fail
    test bp, bp
    jnz fail

    // Check all subsequent bytes, including the part past the 64 KiB boundary.
    mov ax, 0x80
    mov di, 156
next_sector:
    mov ds, ax
    xor si, si
    mov bl, 7
    mov cx, 512
    cmp di, 1
    jne compare
    mov cx, 129
compare:
    cmp [si], bl
    jne fail
    inc si
    add bl, 31
    loop compare
    add ax, 32
    dec di
    jnz next_sector

    mov ax, 0x12
    int 0x10
    // PIT channel 2, square wave near 1 kHz for four BIOS ticks.
    mov al, 0xb6
    out 0x43, al
    mov ax, 1193
    out 0x42, al
    mov al, ah
    out 0x42, al
    in al, 0x61
    or al, 3
    out 0x61, al
    xor ah, ah
    int 0x1a
    mov si, dx
tone:
    xor ah, ah
    int 0x1a
    sub dx, si
    cmp dx, 4
    jb tone
    in al, 0x61
    and al, 0xfc
    out 0x61, al
    mov cx, 20
    call dot

    // Up and Enter arrive with left Shift held. Pause should release Shift
    // and suppress Escape. F1 should be the next key after resume.
    xor ah, ah
    int 0x16
    cmp ah, 0x48
    jne fail
    xor ah, ah
    int 0x16
    cmp ax, 0x1c0d
    jne fail
    mov ah, 2
    int 0x16
    test al, 2
    jz fail
    mov cx, 21
    call dot
    xor ah, ah
    int 0x16
    cmp ax, 0x3b00
    jne fail
    mov ah, 2
    int 0x16
    test al, 2
    jnz fail
    mov cx, 22
    call dot
done:
    hlt
    jmp done
fail:
    mov ax, 0x12
    int 0x10
    mov cx, 23
    call dot
    jmp done
dot:
    mov ax, 0x0c0f
    xor bx, bx
    mov dx, 10
    int 0x10
    ret
