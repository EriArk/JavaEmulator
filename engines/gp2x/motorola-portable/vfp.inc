/* SPDX-License-Identifier: GPL-3.0-only */
#include <math.h>

/* Scalar VFP2 for soft-float ABI programs. The 16 D registers alias 32 S
 * registers. Like the SDL key array, the register bank lives in a reserved
 * page above the service gates so it follows the guest checkpoint. */
enum { VfpBase = 0x03c20000, Fpscr = 32 };
static uint32_t get_word(unsigned n) { return bus.read(VfpBase+4*n,4); }
static void put_word(unsigned n,uint32_t value) { bus.write(VfpBase+4*n,value,4); }

static double get_real(unsigned n,bool wide) {
    uint32_t words[2]={get_word(n),0};
    if (wide) {
        double value;
        words[1]=get_word(n+1);
        memcpy(&value,words,8);
        return value;
    }
    float value;
    memcpy(&value,words,4);
    return value;
}

static void put_real(unsigned n,bool wide,double value) {
    uint32_t words[2];
    if (wide) {
        memcpy(words,&value,8);
        put_word(n+1,words[1]);
    } else {
        float single=(float)value;
        memcpy(words,&single,4);
    }
    put_word(n,words[0]);
}

static uint32_t to_integer(double v,bool sign) {
    if (isnan(v)) return 0;
    if (sign) {
        if (v<=INT32_MIN) return (uint32_t)INT32_MIN;
        if (v>=INT32_MAX) return INT32_MAX;
        return (uint32_t)(int32_t)v;
    }
    if (v<=0) return 0;
    if (v>=UINT32_MAX) return UINT32_MAX;
    return (uint32_t)v;
}

static bool vfp(arm7_t *core,uint32_t word) {
    unsigned cp=(word>>8)&15;
    if (cp!=10 && cp!=11) return false;
    bool wide=cp==11, load=word&(1u<<20);
    unsigned d=(word>>12)&15, n=(word>>16)&15, m=word&15;
    unsigned sd=2*d+((word>>22)&1), sn=2*n+((word>>7)&1), sm=2*m+((word>>5)&1);
    unsigned dest=wide ? 2*d : sd, left=wide ? 2*n : sn, right=wide ? 2*m : sm;

    if (!(word&(1u<<25))) {
        /* The Linux soft-float ABI passes doubles in a pair of ARM
         * registers even when the caller computes with VFP hardware. */
        if ((word&0x0fe00ed0)==0x0c400a10) {
            if (d==15 || n==15 || right>=31 || (wide && (sm&1))) return false;
            if (load) {
                arm7_reg_write(core,d,get_word(right));
                arm7_reg_write(core,n,get_word(right+1));
            } else {
                put_word(right,arm7_reg_read(core,d));
                put_word(right+1,arm7_reg_read(core,n));
            }
            return true;
        }
        /* VLDR/VSTR, VLDM/VSTM and legacy FSTMDBX/FLDMIAX. The extra
         * format word in an X transfer counts towards stack writeback. */
        bool pre=word&(1u<<24), up=word&(1u<<23), wb=word&(1u<<21);
        if (wide && (sd&1)) return false;
        unsigned words=word&255;
        uint32_t base=arm7_reg_read_r15_adj(core,n,4);
        uint32_t next=up ? base+words*4 : base-words*4;
        uint32_t address=pre ? next : base;
        if (pre && !wb) words=wide ? 2 : 1;
        else {
            if (pre==up || !words || (wb && n==15)) return false;
            if (wide) words&=~1u;
        }
        if (!words || dest+words>32) return false;
        for (unsigned i=0;i<words;++i) {
            if (load) put_word(dest+i,bus.read(address+i*4,4));
            else bus.write(address+i*4,get_word(dest+i),4);
        }
        if (wb) arm7_reg_write(core,n,next);
        return true;
    }
    if (word&16) {
        if ((word&0x0fef0fff)==0x0ee10a10) {
            if (!load && d!=15) put_word(Fpscr,arm7_reg_read(core,d));
            else if (!load) return false;
            else if (d!=15) arm7_reg_write(core,d,get_word(Fpscr));
            else core->registers[CPSR]=(core->registers[CPSR]&0x0fffffff)|(get_word(Fpscr)&0xf0000000);
            return true;
        }
        if ((word&0x0fe00f7f)!=0x0e000a10 || d==15) return false;
        if (load) arm7_reg_write(core,d,get_word(sn));
        else put_word(sn,arm7_reg_read(core,d));
        return true;
    }
    unsigned op=(word>>20)&11;
    bool bit6=word&64, bit7=word&128;
    if (op==11) {
        if (!bit6) return false;
        /* VFP2 has no D16-D31. The integer side of a conversion still
         * uses a single S register and may have its low index bit set. */
        if (wide && n!=7 && n!=12 && n!=13 && (sd&1)) return false;
        if (wide && n!=8 && (sm&1)) return false;
        if (n==7 && !wide && (sd&1)) return false;
        if (n==7) {
            put_real(wide ? sd : 2*d,!wide,get_real(right,wide));
            return true;
        }
        if (n==8) {
            uint32_t input=get_word(sm);
            put_real(dest,wide,bit7 ? (double)(int32_t)input : (double)input);
            return true;
        }
        if (n==12 || n==13) {
            double input=get_real(right,wide);
            put_word(sd,to_integer(bit7 ? input : nearbyint(input),n==13));
            return true;
        }
        double x=get_real(right,wide);
        if (n==0) put_real(dest,wide,bit7 ? fabs(x) : x);
        else if (n==1) put_real(dest,wide,bit7 ? sqrt(x) : -x);
        else if (n==4 || n==5) {
            double a=get_real(dest,wide), b=n==5 ? 0.0 : x;
            uint32_t flags=a==b ? 6 : a<b ? 8 : a>b ? 2 : 3;
            put_word(Fpscr,(get_word(Fpscr)&0x0fffffff)|(flags<<28));
        } else return false;
        return true;
    }
    if (wide && ((sd|sn|sm)&1)) return false;
    double a=get_real(left,wide), b=get_real(right,wide), result;
    if (op==0 || op==1) {
        /* VMLA and VMLS round the product before the addition. */
        volatile double product=wide ? a*b : (float)(a*b);
        double c=get_real(dest,wide);
        if (op==1) c=-c;
        result=bit6 ? c-product : c+product;
    } else if (op==2) result=bit6 ? -a*b : a*b;
    else if (op==3) result=bit6 ? a-b : a+b;
    else if (op==8 && !bit6) result=a/b;
    else return false;
    put_real(dest,wide,result);
    return true;
}

static void scalar_instruction(arm7_t *core,uint32_t word) {
    if (vfp(core,word)) return;
    if ((word&0x0f000f10)==0x0e000f10) arm7_coproc_reg_transfer(core,word);
    else arm7_undefined(core,word);
}
