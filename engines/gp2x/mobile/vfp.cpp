// SPDX-License-Identifier: GPL-3.0-only
#include "phone.h"
#include <cmath>

namespace nokia {
namespace {
template<class T> T get(U i) {
    T result;
    std::memcpy(&result,&core.fp[i],sizeof(T));
    return result;
}
template<class T> void put(U i,T value) {
    std::memcpy(&core.fp[i],&value,sizeof(T));
}
template<class T> bool arithmetic(U op,U dest,U left,U right) {
    T x=get<T>(left), y=get<T>(right);
    bool sub=op&64;
    switch ((op>>20)&11) {
        case 0: put(dest,get<T>(dest)+(sub ? -x*y : x*y)); break;
        case 2: put(dest,sub ? -x*y : x*y); break;
        case 3: put(dest,sub ? x-y : x+y); break;
        case 8: put(dest,x/y); break;
        default: return false;
    }
    return true;
}
}

// VFPv3 scalar operations on d0..d15, also addressable as s0..s31.
// The armel calling convention still passes floating arguments in r0..r3.
bool vfp(U op) {
    if ((op&0xe00)!=0xa00) return false;
    bool wide=op&256, d=op&(1u<<22), n=op&128, m=op&32, load=op&(1u<<20);
    U vd=(op>>12)&15, vn=(op>>16)&15, vm=op&15;
    U sd=vd*2+d, sm=vm*2+m, sn=vn*2+n;
    U dest=wide ? 2*vd : sd, left=wide ? 2*vn : sn, right=wide ? 2*vm : sm;
    auto &r=core.r;
    if ((op&0x0fe00fd0)==0x0c400b10) {
        if (m || vn==15 || vd==15) return false;
        if (load) { r[vd]=core.fp[right]; r[vn]=core.fp[right+1]; }
        else { core.fp[right]=r[vd]; core.fp[right+1]=r[vn]; }
        return true;
    }
    if ((op&0x0e000000)==0x0c000000) {
        bool up=op&(1u<<23), pre=op&(1u<<24), update=op&(1u<<21);
        U base=vn==15 ? r[15]+4 : r[vn], count=op&255;
        if (wide && d) return false;
        U next=up ? base+count*4 : base-count*4;
        U addr=pre ? next : base;
        if (pre && !update) count=wide ? 2 : 1;
        else if (up==pre || !count || count>32-dest) return false;
        if (!guest->valid(addr,count*4)) return false;
        if (load) std::memcpy(core.fp+dest,guest->at(addr),count*4);
        else std::memcpy(guest->at(addr),core.fp+dest,count*4);
        if (update) r[vn]=next;
        return true;
    }
    if ((op&0x0f000000)!=0x0e000000) return false;
    if ((op&0x0fff0fff)==0x0ef10a10) {
        if (vd==15) core.flags=core.fpscr&0xf0000000;
        else r[vd]=core.fpscr;
        return true;
    }
    if ((op&0x0fe00f7f)==0x0e000a10) {
        if (load) r[vd]=core.fp[sn];
        else core.fp[sn]=r[vd];
        return true;
    }
    if (op&16) return false;
    if (((op>>20)&11)!=11) {
        if (wide && (d || n || m)) return false;
        return wide ? arithmetic<double>(op,dest,left,right) : arithmetic<float>(op,dest,left,right);
    }
    if (!(op&64)) {
        if (wide && d) return false;
        U bits=((vn&8)<<28) | ((vn&4) ? 0x3e000000u : 0x40000000u) |
            ((vn&3)<<23) | (vm<<19);
        float value;
        std::memcpy(&value,&bits,4);
        if (wide) put(dest,double(value)); else put(dest,value);
        return true;
    }
    if (vn==7) {
        if (wide && !m) put(sd,float(get<double>(right)));
        else if (!wide && !d) put(2*vd,double(get<float>(sm)));
        else return false;
        return true;
    }
    if (vn==8) {
        if (wide && d) return false;
        double value=n ? double(int32_t(core.fp[sm])) : double(core.fp[sm]);
        if (wide) put(dest,value); else put(dest,float(value));
        return true;
    }
    if (wide && m) return false;
    double value=wide ? get<double>(right) : double(get<float>(right));
    if (vn==12 || vn==13) {
        double x=n ? std::trunc(value) : std::nearbyint(value);
        if (std::isnan(x)) x=0;
        core.fp[sd]=vn==13 ? U(int32_t(std::clamp(x,double(INT32_MIN),double(INT32_MAX)))) :
                              U(std::clamp(x,0.,double(UINT32_MAX)));
        return true;
    }
    if (wide && d) return false;
    if (vn==4 || vn==5) {
        double x=wide ? get<double>(dest) : double(get<float>(dest));
        double y=vn==5 ? 0 : value;
        core.fpscr=(std::isnan(x) || std::isnan(y)) ? 0x30000000 :
            x==y ? 0x60000000 : x<y ? 0x80000000 : 0x20000000;
        return true;
    }
    if (vn==0) { if (n) value=std::abs(value); }
    else if (vn==1) value=n ? std::sqrt(value) : -value;
    else return false;
    if (wide) put(dest,value); else put(dest,float(value));
    return true;
}
}
