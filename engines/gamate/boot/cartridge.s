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
        cli
        jmp $6020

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
.segment "VECTORS"
        .word nmi, reset, irq
