// SPDX-License-Identifier: GPL-3.0-only
#include "guest.h"
extern "C" {
#define STB_VORBIS_NO_STDIO
#define STB_VORBIS_NO_PUSHDATA_API
#define STB_VORBIS_HEADER_ONLY
#include "stb_vorbis.c"
}

namespace gph {
namespace {
bool validRate(U rate) { return rate>=4000 && rate<=96000; }
bool wav(const Bytes &raw, Sample &clip, size_t budget) {
    if (raw.size()<44 || std::memcmp(raw.data(),"RIFF",4) || std::memcmp(raw.data()+8,"WAVE",4)) return false;
    U channels=0,bits=0;
    for (size_t i=12; i+8<=raw.size();) {
        auto *chunk=raw.data()+i;
        size_t n=little(chunk+4);
        if (n>raw.size()-i-8) return false;
        if (!std::memcmp(chunk,"fmt ",4)) {
            if (n<16 || little(chunk+8,2)!=1) return false;
            channels=little(chunk+10,2);
            clip.rate=little(chunk+12);
            bits=little(chunk+22,2);
            if (!validRate(clip.rate) || (channels!=1 && channels!=2) || (bits!=8 && bits!=16)) return false;
        } else if (channels && !std::memcmp(chunk,"data",4)) {
            U stride=channels*(bits/8);
            size_t frames=n/stride;
            if (!frames || frames>budget/2) return false;
            clip.stereo.resize(frames*2);
            for (size_t f=0; f<frames; ++f) for (U c=0; c<2; ++c) {
                auto *p=chunk+8+f*stride+(channels==1 ? 0 : c*(bits/8));
                clip.stereo[2*f+c]=bits==8 ? (int(*p)-128)*256 : int16_t(little(p,2));
            }
            return true;
        }
        i+=8+n+(n&1);
    }
    return false;
}
bool vorbis(const Bytes &raw, Sample &clip, size_t budget) {
    if (raw.size()<64 || std::memcmp(raw.data(),"OggS",4)) return false;
    // Keep the decoder and its temporary allocations within one bounded arena.
    std::vector<char> memory(2u<<20);
    stb_vorbis_alloc arena{memory.data(),int(memory.size())};
    std::unique_ptr<stb_vorbis,decltype(&stb_vorbis_close)> stream(
        stb_vorbis_open_memory(raw.data(),int(raw.size()),nullptr,&arena),stb_vorbis_close);
    if (!stream) return false;
    auto info=stb_vorbis_get_info(stream.get());
    if (info.channels<1 || info.channels>2 || !validRate(info.sample_rate)) return false;
    clip.rate=info.sample_rate;
    int16_t block[4096];
    for (;;) {
        int n=stb_vorbis_get_samples_short_interleaved(stream.get(),2,block,4096);
        if (n<=0) break;
        if (clip.stereo.size()+2*n>budget) return false;
        clip.stereo.insert(clip.stereo.end(),block,block+2*n);
    }
    return !clip.stereo.empty();
}
}

bool decodeSample(std::map<U,Sample> &bank, U id, Bytes raw) {
    size_t encoded=raw.size(), total=0;
    for (const auto &pair:bank) {
        encoded+=pair.second.raw.size();
        total+=pair.second.stereo.size();
    }
    if (encoded>MaxAudioData || id==0 || id>MaxSounds || bank.count(id)) return false;
    Sample clip{};
    if (!wav(raw,clip,MaxPCM-total) && !vorbis(raw,clip,MaxPCM-total)) return false;
    clip.raw=std::move(raw);
    bank.emplace(id,std::move(clip));
    return true;
}

U Guest::sound(Name name, const U *a) {
    constexpr U Music=16;
    if (name=="Mix_ChannelFinished") {
        if (!a[0] || valid(a[0]&~1u,4)) write(FinishedHook,a[0]);
        return 0;
    }
    if (name=="Mix_OpenAudio") {
        if (!validRate(a[0]) || a[1]!=0x8010 || (a[2]!=1 && a[2]!=2)) return ~0u;
        s.mixRate=a[0];
        s.mixChannels=a[2];
        s.channelCount=8;
        for (auto &channel:s.channels) channel={0,0,0,128};
        return 0;
    }
    if (name=="Mix_QuerySpec") {
        if (!s.mixRate) return 0;
        if (a[0]) write(a[0],s.mixRate);
        if (a[1]) write(a[1],0x8010,2);
        if (a[2]) write(a[2],s.mixChannels);
        return 1;
    }
    if (name=="Mix_CloseAudio") {
        write(FinishedHook,0);
        s.mixRate=s.hook=0;
        for (auto &channel:s.channels) channel.clip=0;
        return 0;
    }
    if (name=="Mix_AllocateChannels") {
        if (a[0]!=~0u) s.channelCount=std::min(a[0],Music);
        for (U n=s.channelCount;n<Music;++n) s.channels[n].clip=0;
        return s.channelCount;
    }
    if (name=="Mix_HookMusic") {
        if (a[0] && !valid(a[0]&~1u,4)) return ~0u;
        s.hook=a[0];
        s.hookData=a[1];
        s.hookRemainder=0;
        return 0;
    }
    if (name=="Mix_LoadWAV_RW" || name=="Mix_LoadMUS") {
        U id=1;
        while (samples.count(id)) ++id;
        if (id>MaxSounds) return 0;
        Bytes raw=resource(name=="Mix_LoadMUS" ? fileIndex(stringAt(a[0])) : a[0]);
        if (name=="Mix_LoadWAV_RW" && a[1]) release(a[0]);
        return decodeSample(samples,id,std::move(raw)) ? id : 0;
    }
    if (name=="Mix_FreeChunk" || name=="Mix_FreeMusic") {
        for (auto &channel:s.channels) if (channel.clip==a[0]) channel.clip=0;
        samples.erase(a[0]);
        return 0;
    }
    if (name=="Mix_PlayChannelTimed" || name=="Mix_PlayMusic") {
        bool music=name=="Mix_PlayMusic";
        U id=music ? a[0] : a[1], n=music ? Music : a[0];
        if (!s.mixRate || !samples.count(id)) return ~0u;
        if (n==~0u) {
            for (n=0;n<s.channelCount && s.channels[n].clip;++n) {}
        }
        if (!music && n>=s.channelCount) return ~0u;
        auto &channel=s.channels[n];
        channel={id,0,music ? a[1] : a[2],channel.volume};
        return music ? 0 : n;
    }
    if (name=="Mix_HaltMusic" || name=="Mix_HaltChannel" || name=="Mix_VolumeMusic" ||
        name=="Mix_Volume" || name=="Mix_Playing" || name=="Mix_PlayingMusic") {
        bool music=name=="Mix_HaltMusic" || name=="Mix_VolumeMusic" || name=="Mix_PlayingMusic";
        U select=music ? Music : a[0], value=music ? a[0] : a[1];
        U count=0,sum=0,playing=0;
        for (U i=music ? Music : 0; i<(music ? Music+1 : s.channelCount); ++i) {
            if (select!=~0u && select!=i) continue;
            auto &ch=s.channels[i];
            ++count;
            sum+=ch.volume;
            if (ch.clip) ++playing;
            if (starts(name,"Mix_Halt")) ch.clip=0;
            if (starts(name,"Mix_Volume") && int32_t(value)>=0) ch.volume=std::min(value,128u);
        }
        if (starts(name,"Mix_Volume")) return count ? sum/count : ~0u;
        return starts(name,"Mix_Playing") ? playing : 0;
    }
    fail("Unsupported audio call: "+std::string(name));
    return ~0u;
}

void Guest::mix(int16_t *pcm) {
    constexpr U Frames=Rate/60;
    constexpr U Buffer=Input+8192, Callback=Gate+MaxSymbols*8;
    std::fill_n(pcm,Frames*2,0);
    if (stopped) return;
    if (!s.mixRate) {
        if (!s.queued) return;
        U bytes=s.dspFormat/8, stride=bytes*s.dspChannels, pos=0;
        for (U i=0; i<Frames && pos+stride<=s.queued; ++i) {
            for (U c=0;c<2;++c) {
                U offset=pos+(s.dspChannels==1 ? 0 : c*bytes);
                U value=read(AudioBuffer+offset,bytes);
                pcm[i*2+c]=bytes==1 ? int16_t((int(value)-128)*256) : int16_t(value);
            }
            s.dspPhase+=s.dspRate;
            pos+=stride*(s.dspPhase/Rate);
            s.dspPhase%=Rate;
        }
        s.queued-=std::min(pos,s.queued);
        if (s.queued) std::memmove(at(AudioBuffer),at(AudioBuffer+pos),s.queued);
        return;
    }
    int accum[Frames*2]{};
    auto call=[&](U hook,U arg,U bytes) {
        ArmState saved;
        arm_save(&saved);
        U *r=arm_registers();
        write(Callback,0xef000000|(Service+MaxSymbols));
        r[0]=arg;
        r[1]=Buffer;
        r[2]=bytes;
        r[13]=0x03f00000;
        r[14]=Callback;
        inCallback=true;
        arm_jump(hook);
        arm_step(750000,false);
        bool finished=!inCallback;
        inCallback=false;
        if (!arm_restore(&saved) || !finished) {
            fail("ARM audio callback did not return");
        }
    };
    if (s.hook) {
        U n=(s.mixRate+s.hookRemainder)/60;
        U channels=s.mixChannels;
        s.hookRemainder=(s.mixRate+s.hookRemainder)%60;
        U bytes=n*channels*2;
        std::memset(at(Buffer),0,bytes);
        call(s.hook,s.hookData,bytes);
        if (stopped) return;
        for (U i=0; i<Frames; ++i) for (U c=0; c<2; ++c) {
            U source=(i*n/Frames)*channels+(channels==1 ? 0 : c);
            accum[2*i+c]=int16_t(read(Buffer+source*2,2));
        }
    }
    U finishedChannels=0;
    for (auto &ch:s.channels) {
        if (!ch.clip) continue;
        const auto &clip=samples.at(ch.clip);
        for (U i=0; i<Frames; ++i) {
            size_t pos=uint64_t(ch.position)*clip.rate/Rate;
            if (pos>=clip.stereo.size()/2) {
                if (!ch.loops) {
                    ch.clip=0;
                    if (&ch!=&s.channels[16]) finishedChannels|=1u<<(&ch-s.channels);
                    break;
                }
                if (ch.loops!=~0u) --ch.loops;
                pos=ch.position=0;
            }
            for (U c=0; c<2; ++c) accum[2*i+c]+=clip.stereo[2*pos+c]*int(ch.volume)/128;
            ++ch.position;
        }
    }
    for (U i=0; finishedChannels && i<16 && !stopped; ++i) {
        if ((finishedChannels&(1u<<i)) && read(FinishedHook)) call(read(FinishedHook),i,0);
    }
    for (U i=0; i<Frames*2; ++i) pcm[i]=int16_t(std::clamp(accum[i],-32768,32767));
}
}
