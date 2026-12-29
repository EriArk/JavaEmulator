/* SPDX-License-Identifier: GPL-3.0-only */
/* Keep the shared ARM adapter unchanged. Install the MAGX integer extensions
 * only in this shared object's private interpreter dispatch table. */
#define arm_begin base_arm_begin
#include "../../arm/sky/arm.c"
#undef arm_begin
#include "vfp.inc"

static void media_instruction(arm7_t *core, uint32_t word) {
    const unsigned rd=(word>>12)&15, rn=(word>>16)&15, rm=word&15;
    const unsigned op=(word>>20)&7;
    if ((word&0x0f8003f0)==0x06800070 && rd!=15 && rm!=15 && (op&3)>=2) {
        /* SXTB, SXTH, UXTB, UXTH and their accumulate forms. */
        const unsigned rotate=((word>>10)&3)*8;
        uint32_t v=arm7_reg_read(core,rm);
        if (rotate) v=(v>>rotate)|(v<<(32-rotate));
        if (op&4) v=op&1 ? (uint16_t)v : (uint8_t)v;
        else v=op&1 ? (uint32_t)(int16_t)v : (uint32_t)(int8_t)v;
        if (rn!=15) v+=arm7_reg_read(core,rn);
        arm7_reg_write(core,rd,v);
        return;
    }
    arm7_undefined(core,word);
}

void arm_begin(ArmBus bindings,uint32_t entry,uint32_t mode,uint32_t stack) {
    base_arm_begin(bindings,entry,mode,stack);
    for (unsigned i=0x600;i<0x800;++i)
        if (arm9_lookup_table[i]==arm7_undefined) arm9_lookup_table[i]=media_instruction;
    for (unsigned i=0xc00;i<0xf00;++i) {
        arm7_handler_t h=arm9_lookup_table[i];
        if (h==arm7_coproc_data_transfer || h==arm7_coproc_data_op || h==arm7_coproc_reg_transfer)
            arm9_lookup_table[i]=scalar_instruction;
    }
}
