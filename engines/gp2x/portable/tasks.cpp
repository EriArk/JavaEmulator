// SPDX-License-Identifier: GPL-3.0-only
#include "guest.h"

namespace gph {
// SDL 1.2 workers run on the same bounded interpreter as LinuxThreads.
// Keep a completed worker's status until the guest joins it.
U Guest::sdlThread(Name name,const U *a) {
    if (inCallback) return 0;
    for (U i=1;i<MaxThreads;++i) {
        if (i==s.current) continue;
        U slot=ThreadHandles+i*4;
        auto &task=s.tasks[i];
        if (name=="SDL_CreateThread") {
            if (task.active || read(slot)) continue;
            if (!valid(a[0]&~1u,4)) return 0;
            constexpr U bytes=256*1024;
            U handle=alloc(bytes);
            if (!handle) return 0;
            write(slot,handle);
            write(Gate+8*ThreadReturn,0xef000000|(Service+ThreadReturn));
            task={};
            arm_save(&task.cpu);
            task.cpu.reg[0]=a[1];
            task.cpu.reg[13]=handle+bytes;
            task.cpu.reg[14]=Gate+8*ThreadReturn;
            task.resume=a[0];
            task.active=1;
            return handle;
        }
        if (a[0] && read(slot)==a[0]) {
            if (task.active) { suspend(1,true); return a[0]; }
            if (a[1]) write(a[1],read(a[0]));
            write(slot,0);
            release(a[0]);
            return 0;
        }
    }
    return 0;
}

U Guest::semaphore(Name name,U arg) {
    constexpr U magic=0x4d455347;
    if (name=="SDL_CreateSemaphore") {
        U sem=alloc(8);
        if (sem) { write(sem,magic); write(sem+4,arg); }
        return sem;
    }
    if (!valid(arg,8) || read(arg)!=magic) return ~0u;
    if (name=="SDL_DestroySemaphore") { write(arg,0); release(arg); return 0; }
    U count=read(arg+4);
    if (name=="SDL_SemPost") {
        if (count==~0u) return ~0u;
        write(arg+4,count+1);
    } else if (count) write(arg+4,count-1);
    else {
        if (inCallback) return ~0u;
        suspend(1,true);
        return arg; // Retry the service with the original guest r0.
    }
    return 0;
}

// Old statically linked SDL titles use LinuxThreads for the audio pump.
// Schedule bounded ARM contexts sharing one guest bus. No host thread,
// host pipes, signals or guest-native calls are involved.
void Guest::suspend(U ticks,bool retry) {
    auto &task=s.tasks[s.current];
    U *r=arm_registers();
    bool thumb=r[16]&32;
    task.resume=(r[15]-(retry ? (thumb ? 2 : 4) : 0))|U(thumb);
    task.wake=s.frames+ticks;
    arm_suspend();
}

void Guest::execute() {
    for (U slice=0;slice<10 && !stopped;++slice) {
        U id=s.current;
        bool ready=false;
        for (U tried=0; tried<MaxThreads; ++tried) {
            id=(id+1)%MaxThreads;
            auto &task=s.tasks[id];
            if (task.active && !task.suspended && int32_t(s.frames-task.wake)>=0) {
                ready=true;
                break;
            }
        }
        if (!ready) break;
        auto &task=s.tasks[id];
        if (id!=s.current) {
            arm_save(&s.tasks[s.current].cpu);
            if (!arm_restore(&task.cpu)) { fail("Invalid guest task context"); return; }
            s.current=id;
        }
        if (task.returning) {
            if (!arm_restore(&task.interrupted)) { fail("Invalid guest signal context"); return; }
            task.returning=0;
            task.resume=task.interruptedPc;
            task.interruptedPc=0;
        }
        if (task.deliver) {
            U handler=s.actions[task.deliver-1][0];
            if (handler>1 && task.resume && valid(handler&~1u,4)) {
                constexpr U SignalReturn=Gate+8*(MaxSymbols+1);
                write(SignalReturn,0xef000000|(Service+MaxSymbols+1));
                arm_save(&task.interrupted);
                task.interruptedPc=task.resume;
                U *r=arm_registers();
                r[14]=SignalReturn;
                r[0]=task.deliver;
                r[1]=r[2]=0;
                task.resume=handler;
            }
            task.deliver=0;
        }
        if (task.resume) {
            arm_jump(task.resume);
            task.resume=0;
        }
        arm_step(75000,false);
        if (s.resume) break;
    }
}

U Guest::threadCall(U number,U *r) {
    auto &self=s.tasks[s.current];
    if (number==174 || number==67) {
        if (r[0]-1>=64) return U(-22);
        U n=number==174 ? 20 : 16;
        if ((r[1] && !valid(r[1],n)) || (r[2] && !valid(r[2],n))) return U(-14);
        auto &action=s.actions[r[0]-1];
        U next[5]{};
        if (r[1]) std::memcpy(next,at(r[1]),n);
        if (r[2]) std::memcpy(at(r[2]),action,n);
        if (r[1]) std::memcpy(action,next,n);
        return 0;
    }
    if (number==120) {
        if (!(r[0]&256) || r[1]<4096 || !valid(r[1]-4,4)) return U(-22);
        for (U i=1; i<MaxThreads; ++i) if (!s.tasks[i].active && i!=s.current) {
            auto &child=s.tasks[i];
            child={};
            arm_save(&child.cpu);
            child.cpu.reg[0]=0;
            child.cpu.reg[13]=r[1];
            child.resume=r[15]|U(bool(r[16]&32));
            child.active=1;
            return 100+i;
        }
        return U(-11);
    }
    if (number==1) {
        self.active=0;
        arm_suspend();
        return 0;
    }
    if (number==42) {
        if (!valid(r[0],8)) return U(-14);
        for (U i=0; i<MaxPipes; ++i) if (!s.pipes[i].ends) {
            s.pipes[i]={};
            s.pipes[i].ends=3;
            write(r[0],PipeFd+i*2);
            write(r[0]+4,PipeFd+i*2+1);
            return 0;
        }
        return U(-24);
    }
    if (number==3 || number==4 || number==6) {
        auto &pipe=s.pipes[(r[0]-PipeFd)/2];
        U end=1u<<(r[0]&1);
        if (!(pipe.ends & end)) return U(-9);
        if (number==6) { pipe.ends&=~end; return 0; }
        if (!r[2]) return 0;
        bool sending=number==4;
        if (sending!=(end==2)) return U(-9);
        if (sending && !(pipe.ends&1)) return U(-32);
        U n=std::min(r[2],sending ? U(sizeof(pipe.bytes))-pipe.used : pipe.used);
        if (!n) {
            if (!sending && !(pipe.ends&2)) return 0;
            suspend(1,true);
            return r[0];
        }
        if (!valid(r[1],n)) return U(-14);
        if (sending) {
            std::memcpy(pipe.bytes+pipe.used,at(r[1]),n);
            pipe.used+=n;
        } else {
            std::memcpy(at(r[1]),pipe.bytes,n);
            pipe.used-=n;
            std::memmove(pipe.bytes,pipe.bytes+n,pipe.used);
        }
        return n;
    }
    if (number==168) {
        if (r[1]>64 || (r[1] && !valid(r[0],r[1]*8))) return U(-14);
        U count=0;
        for (U i=0; i<r[1]; ++i) {
            U p=r[0]+8*i,fd=read(p),asked=read(p+4,2),reported=0;
            if (fd>=PipeFd && fd<PipeFd+2*MaxPipes) {
                auto &pipe=s.pipes[(fd-PipeFd)/2];
                if (fd&1) reported=pipe.used<sizeof(pipe.bytes) ? asked&4 : 0;
                else reported=pipe.used ? asked&1 : 0;
            } else if (fd==SoundFd) reported=s.queued<AudioCapacity ? asked&4 : 0;
            else if (fd==KeysFd) reported=asked&1;
            write(p+6,reported,2);
            if (reported) ++count;
        }
        if (!count && r[2]) {
            suspend(1,int32_t(r[2])<0);
            if (int32_t(r[2])<0) return r[0];
        }
        return count;
    }
    if (number==37) {
        U id=r[0]-100,signum=r[1]-1;
        if (id>=MaxThreads || !s.tasks[id].active) return U(-3);
        if (!r[1]) return 0;
        if (signum>=64) return U(-22);
        auto &target=s.tasks[id];
        if (target.suspended) {
            target.suspended=0;
            target.deliver=signum+1;
        }
        else target.signals[signum/32]|=1u<<(signum&31);
        return 0;
    }
    if (number==179 || number==72 || number==29) {
        for (U i=0;i<2;++i) if (self.signals[i]) {
            self.deliver=1+32*i+__builtin_ctz(self.signals[i]);
            self.signals[i]&=self.signals[i]-1;
            suspend(0,false);
            return U(-4);
        }
        self.suspended=1;
        suspend(0,false);
        return U(-4);
    }
    if (number==162) {
        if (!valid(r[0],8)) return U(-14);
        U seconds=read(r[0]),ns=read(r[0]+4);
        if (seconds>3600 || ns>=1000000000) return U(-22);
        suspend(seconds*60+U((uint64_t(ns)*60+999999999)/1000000000),false);
        return 0;
    }
    if (number==158) {
        for (auto &task:s.tasks) if (&task!=&self && task.active && !task.suspended &&
                int32_t(s.frames-task.wake)>=0) { suspend(0,false); break; }
        return 0;
    }
    return U(-10);
}
}
