// SPDX-License-Identifier: GPL-3.0-only
#include "phone.h"

namespace nokia {
namespace {
// Store extra SDL_mixer state beyond the panel and C++ pool in guest RAM.
// Durations advance on the guest's 60 Hz clock.
constexpr U Music=16, Reserve=Vram+(16u<<20), Volume=Reserve+4, Timers=Volume+256;
constexpr U Expire=0, FadeIn=4, FadeOut=8, Duration=12;
constexpr U timer(U channel) { return Timers+16*channel; }
static_assert(MaxSounds<256 && timer(Music+1)<=RamEnd);

U frames(U millis) {
    return int32_t(millis)<=0 ? 0 : U((uint64_t(millis)*60+999)/1000);
}
void start(U n,U limit,U fade) {
    U p=timer(n);
    guest->write(p+Expire,frames(limit));
    guest->write(p+FadeIn,frames(fade));
    guest->write(p+FadeOut,0);
    guest->write(p+Duration,frames(fade));
}
}

U mixer(Name name,const U *a) {
    auto &g=*guest;
    auto &s=g.s;
    if (name=="Mix_OpenAudio") g.write(Reserve,0);
    if (name=="Mix_LoadWAV_RW") {
        U id=g.sound(name,a);
        if (id) g.write(Volume+id,128,1);
        return id;
    }
    if (name=="Mix_VolumeChunk") {
        if (!g.samples.count(a[0])) return ~0u;
        U old=g.read(Volume+a[0],1);
        if (int32_t(a[1])>=0) g.write(Volume+a[0],std::min(a[1],128u),1);
        return old;
    }
    if (name=="Mix_ReserveChannels") {
        U n=int32_t(a[0])<0 ? 0 : std::min(a[0],s.channelCount);
        g.write(Reserve,n);
        return n;
    }
    if (name=="Mix_PlayChannelTimed") {
        U n=a[0];
        if (n==~0u) {
            n=std::min(g.read(Reserve),s.channelCount);
            while (n<s.channelCount && s.channels[n].clip) ++n;
        }
        U args[]={n,a[1],a[2],a[3]};
        U result=g.sound(name,args);
        if (result<Music) start(result,a[3],0);
        return result;
    }
    if (name=="Mix_PlayMusic" || name=="Mix_FadeInMusic") {
        U result=g.sound("Mix_PlayMusic",a);
        if (!result) start(Music,0,name=="Mix_FadeInMusic" ? a[2] : 0);
        return result;
    }
    if (name=="Mix_FadeOutMusic" || name=="Mix_FadeOutChannel" || name=="Mix_ExpireChannel") {
        bool music=name=="Mix_FadeOutMusic";
        U duration=frames(music ? a[0] : a[1]), count=0;
        for (U i=music ? Music : 0;i<(music ? Music+1 : s.channelCount);++i) {
            if ((!music && a[0]!=~0u && a[0]!=i) || !s.channels[i].clip) continue;
            ++count;
            if (name=="Mix_ExpireChannel") g.write(timer(i)+Expire,duration);
            else if (!duration) s.channels[i].clip=0;
            else {
                g.write(timer(i)+FadeIn,0);
                g.write(timer(i)+FadeOut,duration);
                g.write(timer(i)+Duration,duration);
            }
        }
        return count;
    }
    return g.sound(name,a);
}

void mix(int16_t *pcm) {
    auto &g=*guest;
    auto &s=g.s;
    U original[Music+1];
    for (U i=0;i<=Music;++i) {
        auto &ch=s.channels[i];
        original[i]=ch.volume;
        if (!ch.clip) continue;
        if (i<Music) ch.volume=ch.volume*std::min(g.read(Volume+ch.clip,1),128u)/128;
        U p=timer(i), total=g.read(p+Duration);
        U up=g.read(p+FadeIn), down=g.read(p+FadeOut);
        if (up && up<=total) {
            ch.volume=U(uint64_t(ch.volume)*(total-up+1)/total);
            g.write(p+FadeIn,up-1);
        } else if (down && down<=total) ch.volume=U(uint64_t(ch.volume)*down/total);
    }
    g.mix(pcm);
    for (U i=0;i<=Music;++i) {
        auto &ch=s.channels[i];
        ch.volume=original[i];
        if (!ch.clip) continue;
        for (U field : {Expire,FadeOut}) {
            U p=timer(i)+field, n=g.read(p);
            if (n) g.write(p,n-1);
            if (n==1) ch.clip=0;
        }
    }
}
}
