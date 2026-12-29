// SPDX-License-Identifier: GPL-3.0-only
// A32 user-mode subset. Guest PCs are offsets in interpreted memory.
// Only a library gate established by the ELF loader can invoke the host ABI.
#include "phone.h"

namespace nokia {
Core core{};
static bool suspended;

void armFault(const char *message, U pc, U opcode) {
    char text[144];
    std::snprintf(text,sizeof(text),"%s at %08x (%08x)",message,pc,opcode);
    guest->fail(text);
}

namespace {
constexpr U N=1u<<31, Z=1u<<30, C=1u<<29, V=1u<<28;
bool passes(U cond) {
    U f = core.flags;
    bool equal = bool(f&N) == bool(f&V);
    switch (cond) {
        case 0: return f&Z;
        case 1: return !(f&Z);
        case 2: return f&C;
        case 3: return !(f&C);
        case 4: return f&N;
        case 5: return !(f&N);
        case 6: return f&V;
        case 7: return !(f&V);
        case 8: return (f&C) && !(f&Z);
        case 9: return !(f&C) || (f&Z);
        case 10: return equal;
        case 11: return !equal;
        case 12: return equal && !(f&Z);
        case 13: return !equal || (f&Z);
        default: return cond == 14;
    }
}
U rotate(U val, U n) {
    n &= 31;
    return (val>>n) | (val<<((-n)&31));
}
U shift(U input, U type, U bits, bool reg, bool &carry) {
    if (!bits) {
        if (reg || !type) return input;
        if (type == 3) {
            U result = (U(carry)<<31)|(input>>1);
            carry = input&1;
            return result;
        }
        bits = 32;
    }
    switch (type) {
        case 0:
            carry = bits <= 32 && (input & (1u<<(32-bits)));
            return bits >= 32 ? 0 : input<<bits;
        case 1:
            carry = bits <= 32 && ((input>>(bits-1))&1);
            return bits >= 32 ? 0 : input>>bits;
        case 2:
            carry = (input>>std::min(31u,bits-1))&1;
            return U(int32_t(input)>>std::min(bits,31u));
        default:
            U result = rotate(input,bits);
            carry = result&N;
            return result;
    }
}

bool instruction(U op, U pc) {
    U *r = core.r;
    auto reg = [&](U n) { return n == 15 ? pc+8 : r[n]; };
    U rd=(op>>12)&15, rn=(op>>16)&15, rm=op&15, rs=(op>>8)&15;
    bool set = op&(1u<<20), carry = core.flags&C;
    U x=reg(rn), y=reg(rm);
    if ((op&0x0fffffd0) == 0x012fff10) { // BX, BLX
        if (op&32) r[14]=pc+4;
        r[15]=y;
        return true;
    }
    if ((op&0x0e000000) == 0x0a000000) {
        if (op&(1u<<24)) r[14]=pc+4;
        r[15]=pc+8+U(int32_t(op<<8)>>6);
        return true;
    }
    if ((op&0x0e000000) == 0x08000000) { // Load/store multiple
        U count = __builtin_popcount(op&65535)*4;
        if (!count || (op&(1u<<22))) return false;
        bool up=op&(1u<<23), pre=op&(1u<<24);
        U addr = (up ? x : x-count) + (pre==up ? 4 : 0);
        if (!guest->valid(addr,count)) return false;
        for (U regs=op&65535; regs; regs&=regs-1, addr+=4) {
            U i=__builtin_ctz(regs);
            if (set) r[i]=little(guest->at(addr));
            else std::memcpy(guest->at(addr),r+i,4);
        }
        if (op&(1u<<21)) r[rn]=up ? x+count : x-count;
        return true;
    }
    if ((op&0x0fb00000) == 0x03000000) { // MOVW, MOVT
        U value=(rn<<12)|(op&4095);
        r[rd]=(op&(1u<<22)) ? (value<<16)|(r[rd]&65535) : value;
        return true;
    }
    if ((op&0x0fffffff) == 0x0320f000) return true;
    if ((op&0x0fff0ff0) == 0x016f0f10) {
        r[rd]=y ? __builtin_clz(y) : 32;
        return true;
    }
    if ((op&0x0f8003f0) == 0x06800070 && (op&(1u<<21))) {
        U val = rotate(y,((op>>10)&3)*8);
        bool half = op&(1u<<20);
        if (op&(1u<<22)) val &= half ? 65535u : 255u;
        else val=half ? U(int16_t(val)) : U(int8_t(val));
        r[rd]=val+(rn==15 ? 0 : x);
        return true;
    }
    if ((op&0x0fa00070) == 0x07a00050) {
        U pos=(op>>7)&31, width=rn+1;
        if (width+pos > 32) return false;
        U val=y<<(32-width-pos);
        r[rd]=(op&(1u<<22)) ? val>>(32-width) : U(int32_t(val)>>(32-width));
        return true;
    }
    if ((op&0x0fc000f0) == 0x00000090) {
        U value = y * reg(rs) + ((op&(1u<<21)) ? reg(rd) : 0);
        r[rn]=value;
        if (set) core.flags=(core.flags&(C|V))|(value&N)|(value ? 0 : Z);
        return true;
    }
    if ((op&0x0f8000f0) == 0x00800090) {
        uint64_t result = op&(1u<<22) ? uint64_t(int64_t(int32_t(y))*int32_t(reg(rs))) :
            uint64_t(y)*reg(rs);
        if (op&(1u<<21)) result+=(uint64_t(r[rn])<<32)|r[rd];
        r[rd]=U(result);
        r[rn]=U(result>>32);
        if (set) core.flags=(core.flags&(C|V))|(r[rn]&N)|(result ? 0 : Z);
        return true;
    }
    bool normal = (op&0x0c000000) == 0x04000000;
    if (normal || (op&0x0e000090) == 0x00000090) {
        U bytes, delta;
        bool sign = false;
        if (normal) {
            if ((op&0x02000010) == 0x02000010) return false;
            bytes=(op&(1u<<22)) ? 1 : 4;
            delta=(op&(1u<<25)) ? shift(y,(op>>5)&3,(op>>7)&31,false,carry) : op&4095;
        } else {
            U type=(op>>5)&3;
            if (!type) return false;
            bytes=type==2 ? 1 : 2;
            sign=type!=1;
            delta=(op&(1u<<22)) ? rs*16+rm : y;
        }
        U next=(op&(1u<<23)) ? x+delta : x-delta;
        bool pre=op&(1u<<24);
        U addr=pre ? next : x;
        if (set) {
            U value = guest->read(addr,bytes);
            if (sign) value=bytes==1 ? U(int8_t(value)) : U(int16_t(value));
            r[rd]=value;
        } else if (sign) {
            if (rd>=14 || !guest->valid(addr,8)) return false;
            if (bytes==1) std::memcpy(r+rd,guest->at(addr),8);
            else std::memcpy(guest->at(addr),r+rd,8);
        } else guest->write(addr,reg(rd),bytes);
        if (!pre || (op&(1u<<21))) r[rn]=next;
        return true;
    }
    if ((op&0x0c000000) == 0x0c000000) return vfp(op);
    if (op&(1u<<25)) {
        y=rotate(op&255,2*rs);
        if (rs) carry=y&N;
    } else {
        bool byReg = op&16;
        y=shift(y,(op>>5)&3,byReg ? reg(rs)&255 : (op>>7)&31,byReg,carry);
    }
    U alu=(op>>21)&15, value=0;
    bool overflow=core.flags&V;
    auto add = [&](U a,U b,bool cin) {
        uint64_t result=uint64_t(a)+b+U(cin);
        carry=result>>32;
        overflow=(~(a^b)&(a^U(result)))&N;
        return U(result);
    };
    switch (alu) {
        case 0: case 8: value=x&y; break;
        case 1: case 9: value=x^y; break;
        case 2: case 10: value=add(x,~y,true); break;
        case 3: value=add(y,~x,true); break;
        case 4: case 11: value=add(x,y,false); break;
        case 5: value=add(x,y,core.flags&C); break;
        case 6: value=add(x,~y,core.flags&C); break;
        case 7: value=add(y,~x,core.flags&C); break;
        case 12: value=x|y; break;
        case 13: value=y; break;
        case 14: value=x&~y; break;
        case 15: value=~y; break;
    }
    if (alu<8 || alu>11) r[rd]=value;
    else if (!set) return false;
    if (set) core.flags=(value&N)|(value ? 0 : Z)|(carry ? C : 0)|(overflow ? V : 0);
    return true;
}

void service(U pc) {
    U *r=core.r;
    if (pc == Gate+8*MaxSymbols && guest->inCallback) {
        guest->inCallback=false;
        arm_suspend();
        return;
    }
    if (pc == InitReturn && core.main) {
        r[0]=core.argc;
        r[1]=core.argv;
        r[2]=core.argv+4*(core.argc+1);
        r[14]=BiosExit;
        r[15]=core.main;
        core.main=0;
        return;
    }
    U id=(pc-Gate)/8;
    if ((pc&7) || id >= guest->imports.size()) {
        armFault("Invalid library gate",pc,id);
        return;
    }
    Name name = guest->imports[id];
    if ((name=="SDL_WaitEvent" || name=="SDL_PollEvent") && guest->s.eventCount) {
        auto &s=guest->s;
        U filter=guest->read(Input+600);
        if (filter && !s.events[0].bytes[20]) {
            if (guest->inCallback) { guest->fail("Recursive handset event filter"); return; }
            // Run the program's own filter on a guest copy, before the
            // application consumes a key. Keep queue bookkeeping private.
            Core saved=core;
            std::memcpy(guest->at(Input+640),s.events[0].bytes,20);
            r[0]=Input+640;
            r[13]=0x03f00000;
            r[14]=Gate+8*MaxSymbols;
            guest->inCallback=true;
            arm_jump(filter);
            arm_step(8192,false);
            bool accepted=r[0]!=0;
            core=saved;
            suspended=false;
            if (guest->inCallback || !s.eventCount) {
                guest->inCallback=false;
                guest->fail("Invalid handset event filter");
                return;
            }
            if (!accepted) {
                std::memmove(s.events,s.events+1,--s.eventCount*sizeof(Event));
                return; // Retry the same call with the next event.
            }
            s.events[0].bytes[20]=1;
        }
    }
    if (name=="SDL_WaitEvent" && !guest->s.eventCount) {
        // Leave the PC at the gate and preserve the destination register.
        arm_suspend();
        return;
    }
    if (name=="__libc_start_main") {
        core.main=r[0];
        core.argc=r[1];
        core.argv=r[2];
        r[0]=core.argc;
        r[1]=core.argv;
        r[2]=core.argv+4*(core.argc+1);
        r[14]=InitReturn;
        r[15]=r[3] ? r[3] : InitReturn;
        return;
    }
    U args[12]={r[0],r[1],r[2],r[3]};
    if (guest->valid(r[13],32)) std::memcpy(args+4,guest->at(r[13]),32);
    r[15]=r[14];
    r[0]=invoke(name,args);
}
}
}

// Match the shared mixer's callback and snapshot interface. This CPU uses
// its own fixed-width state inside the opaque space reserved for ArmState.
using namespace nokia;
void arm_jump(U address) { core.r[15]=address; suspended=false; }
U *arm_registers() { return core.r; }
void arm_suspend() { suspended=true; }
void arm_step(unsigned budget,bool) {
    suspended=false;
    U codeStart=0, codeEnd=0;
    while (budget-- && !suspended && !guest->stopped) {
        U pc=core.r[15];
        if (pc>=Gate) {
            service(pc);
            continue;
        }
        if (pc<codeStart || pc>=codeEnd || (pc&3)) {
            bool found=false;
            for (const auto &range : phone.code) {
                if (pc>=range.address && pc+4<=range.address+range.bytes && !(pc&3)) {
                    codeStart=range.address;
                    codeEnd=range.address+range.bytes-3;
                    found=true;
                    break;
                }
            }
            if (!found) { armFault("Invalid A32 instruction address",pc,core.r[14]); return; }
        }
        U op=little(guest->at(pc));
        core.r[15]+=4;
        if ((op>>28) != 14 && (op>>28) != 15 && !passes(op>>28)) continue;
        if ((op>>28) == 15 || !instruction(op,pc)) {
            armFault("Unsupported A32 instruction",pc,op);
            return;
        }
    }
}
void arm_save(ArmState *out) {
    static_assert(sizeof(Core)<=sizeof(*out));
    *out={};
    std::memcpy(out,&core,sizeof(core));
}
bool arm_restore(const ArmState *in) {
    Core next;
    std::memcpy(&next,in,sizeof(next));
    if ((next.flags&0x0fffffff) || (next.r[15]&3) || next.r[15]>InitReturn) return false;
    core=next;
    suspended=false;
    return true;
}
