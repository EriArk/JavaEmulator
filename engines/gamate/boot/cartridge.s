; SPDX-License-Identifier: GPL-3.0-only
; AbyssME Gamate cartridge bootstrap. ABI references: cc65 gamate.h,
; libsrc/gamate/{header,irq,nmi}.s and the cartridge bus in machine.c.
.segment "CODE"
reset:
        sei
        cld
        ldx #$ff
        txs
        lda #0
        tax
clear:  sta $0000,x
        sta $0100,x
        sta $0200,x
        sta $0300,x
        inx
        bne clear

        ; Select the card and clock its serial identification on data line 2.
        lda $5800
        ldx #0
next:   lda signature,x
        sta $00
        ldy #8
send_bit:    asl $00
        lda #0
        rol a
        asl a
        asl a
        sta $6000
        dey
        bne send_bit
        sta $6000
        inx
        cpx #signature_end-signature
        bne next
        ldy #8
reply:  lda $6000
        dey
        bne reply
        jmp start_card

signature: .byte "BIT CORPORATION"
signature_end:

irq:    pha
        tya
        pha
        inc $0b
        inc $0e
        inc $0f
        inc $10
        inc $11
        lda $0c
        beq irq_done
        jsr $6026
irq_done:
        pla
        tay
        pla
        rti

nmi:    pha
        lda $4800
        sta $0a
        lda #$ff
        sta $e8
        lda $0c
        beq nmi_done
        jsr $6023
nmi_done:
        pla
        rti
; BIOS entry table. Graphics calls return through RTS after the emulated
; board applies the corresponding operation to this cartridge's LCD memory.
.segment "SERVICES"
.macro graphics_entry
        .byte $60, 0, 0
.endmacro
        graphics_entry          ; f000 copyright mark
        jmp wait8
        jmp wait5
        jmp wait24
        graphics_entry          ; f00c clear display
        graphics_entry          ; f00f clear background tile map
        graphics_entry          ; f012 draw counted string
        graphics_entry          ; f015 draw two-plane bitmap
        graphics_entry          ; f018 render run-length tile map
        graphics_entry          ; f01b store run-length tile map
        .res 3                  ; f01e
        graphics_entry          ; f021 store uncompressed tile map
        graphics_entry          ; f024 initialize sprite slots
        graphics_entry          ; f027 repaint sprites
        graphics_entry          ; f02a fill rectangle
        .res 3                  ; f02d
        jmp random
        graphics_entry          ; f033 format six BCD digits

start_card:
        lda #1
        sta $0c
        cli
        jmp $6020

wait5:  lda $0b
        cmp #5
        bcc wait5
        bcs reset_wait
wait8:  lda $0b
        cmp #8
        bcc wait8
        bcs reset_wait
wait24: lda $0b
        cmp #24
        bcc wait24
reset_wait:
        lda #0
        sta $0b
        rts

; A 16-bit Galois LFSR, using the game's writable two-byte seed.
random: lda $12
        ora $13
        bne advance
        inc $12
advance:lsr $13
        ror $12
        bcc result
        lda $13
        eor #$b4
        sta $13
result: lda $12
        rts
.segment "VECTORS"
        .word nmi, reset, irq
