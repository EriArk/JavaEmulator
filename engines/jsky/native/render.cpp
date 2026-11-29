// SPDX-License-Identifier: GPL-3.0-only
#include <jni.h>
#include <cstdio>
#include <memory>
#include <algorithm>
#include <cmath>
#include "smaf/ma_player.h"

// The destination is a private cache file created by the Android host.
extern "C" JNIEXPORT jboolean JNICALL
Java_com_jblend_media_smaf_SmafData_render(JNIEnv* env, jclass, jbyteArray input, jstring path) {
    constexpr unsigned rate = 22050;
    try {
        std::vector<uint8_t> bytes(env->GetArrayLength(input));
        env->GetByteArrayRegion(input, 0, bytes.size(), reinterpret_cast<jbyte*>(bytes.data()));
        if (env->ExceptionCheck()) return false;
        fxchain::smaf::SmafFile song;
        fxchain::smaf::MaPlayer player;
        if (!song.parse(bytes.data(), bytes.size()) || !player.init(song, rate)) return false;
        const char* name = env->GetStringUTFChars(path, nullptr);
        if (!name) return false;
        std::unique_ptr<FILE, decltype(&fclose)> out(fopen(name, "wb"), fclose);
        env->ReleaseStringUTFChars(path, name);
        if (!out || fseek(out.get(), 44, SEEK_SET) != 0) return false;
        float samples[2048];
        int16_t pcm[2048];
        uint32_t frames = 0;
        const auto limit = player.totalSamples() + 2 * rate;
        while (frames < limit && !player.finished()) {
            int n = player.render(samples, std::min<uint64_t>(1024, limit - frames));
            if (n <= 0) break;
            for (int i = 0; i < 2*n; ++i)
                pcm[i] = static_cast<int16_t>(std::lrint(std::clamp(samples[i], -1.f, 1.f) * 32767));
            if (fwrite(pcm, 4, n, out.get()) != static_cast<size_t>(n)) return false;
            frames += n;
        }
        if (!frames || fseek(out.get(), 0, SEEK_SET) != 0) return false;
        uint32_t sizes[] = {36 + frames*4, 16, rate, rate*4, frames*4};
        uint16_t format[] = {1, 2, 4, 16};
        FILE* f = out.get();
        fwrite("RIFF",1,4,f); fwrite(sizes,4,1,f); fwrite("WAVEfmt ",1,8,f);
        fwrite(sizes+1,4,1,f); fwrite(format,2,2,f); fwrite(sizes+2,4,2,f);
        fwrite(format+2,2,2,f); fwrite("data",1,4,f); fwrite(sizes+4,4,1,f);
        return !ferror(f) && fflush(f) == 0;
    } catch (const std::exception&) { return false; }
}
