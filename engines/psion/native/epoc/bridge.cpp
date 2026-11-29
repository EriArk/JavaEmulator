// SPDX-License-Identifier: GPL-3.0-only
// Private adapter for Psion Web Emulator by Joe Haines, https://joehaines.com/psion
#include "series7.h"
#include "windermere.h"
#include "gray16.h"
#include <cmath>
#include <jni.h>
#include <fstream>
#include <vector>
#include <memory>
#include <stdexcept>
#include <cstring>

namespace {
std::vector<uint8_t> readFile(JNIEnv *env, jstring name) {
    const char *path = env->GetStringUTFChars(name, nullptr);
    std::ifstream file(path, std::ios::binary | std::ios::ate);
    env->ReleaseStringUTFChars(name, path);
    auto size = file.tellg();
    if (size <= 0 || size > 128 * 1024 * 1024) throw std::runtime_error("Invalid Psion image size");
    std::vector<uint8_t> data(static_cast<size_t>(size));
    file.seekg(0);
    if (!file.read(reinterpret_cast<char *>(data.data()), size)) throw std::runtime_error("Cannot read Psion image");
    return data;
}
struct Session {
    std::unique_ptr<EmuBase> machine;
    std::vector<uint8_t> rom, card;
    std::vector<uint32_t> pixels;
    std::vector<uint8_t *> rows;
    std::vector<uint8_t> grayPixels;
    uint32_t grayPalette[256]{};
};
Session &session(jlong handle) { return *reinterpret_cast<Session *>(handle); }
}
#define N(name) Java_io_github_eriark_abyssme_psion_EpocGuest_##name
extern "C" JNIEXPORT jlong JNICALL N(open)(JNIEnv *env, jclass, jboolean color, jboolean gray16, jstring rom, jstring card) {
    try {
        setenv("PSION_RTC_SEED", "30000000", 1);
        setenv("PSION_S7_LEGACY_TOUCH", "1", 1);
        auto s = std::make_unique<Session>();
        s->rom = readFile(env, rom);
        s->card = readFile(env, card);
        if (color) s->machine = std::make_unique<Series7::Emulator>();
        else {
            if (gray16) psion::configureGray16(s->rom);
            auto mx = std::make_unique<Windermere::Emulator>();
            mx->setVariant(Windermere::Variant::Mx5);
            mx->setPromDeviceName("SERIES5 MX");
            s->machine = std::move(mx);
        }
        auto &m = *s->machine;
        m.setLoggingEnabled(false);
        m.loadROM(s->rom.data(), s->rom.size());
        m.setHostAudioEnabled(true, false);
        s->pixels.resize(m.getLCDWidth() * m.getLCDHeight());
        if (gray16) {
            s->grayPixels.resize(s->pixels.size());
            // Expand the dark end of the LCD range for a backlit display.
            for (int i=0;i<256;++i) {
                double level=std::max(0,i-17)/238.0;
                auto shade=static_cast<uint32_t>(i<=17 ? i : std::lround(17+238*std::sqrt(level)));
                s->grayPalette[i]=0xff000000u | shade*0x010101u;
            }
        }
        for (int y = 0; y < m.getLCDHeight(); ++y)
            s->rows.push_back(gray16 ? s->grayPixels.data()+y*m.getLCDWidth() : reinterpret_cast<uint8_t *>(s->pixels.data() + y * m.getLCDWidth()));
        return reinterpret_cast<jlong>(s.release());
    } catch (const std::exception &e) {
        env->ThrowNew(env->FindClass("java/io/IOException"), e.what());
        return 0;
    }
}
extern "C" JNIEXPORT void JNICALL N(mount)(JNIEnv *env, jclass, jlong h) {
    auto &s = session(h);
    if (!s.machine->attachCard(s.card.data(), s.card.size()))
        env->ThrowNew(env->FindClass("java/io/IOException"), "Cannot mount the SIS card");
}
extern "C" JNIEXPORT jint JNICALL N(step)(JNIEnv *env, jclass, jlong h, jshortArray output) {
    auto &m = *session(h).machine;
    m.executeUntil(m.currentCycles() + m.getClockSpeed() / 64);
    int16_t samples[1024];
    auto count = m.readAudioOutput(samples, 1024);
    if (output && count) env->SetShortArrayRegion(output, 0, count, samples);
    return count;
}
extern "C" JNIEXPORT void JNICALL N(frame)(JNIEnv *env, jclass, jlong h, jintArray output) {
    auto &s = session(h);
    if (!s.grayPixels.empty()) {
        s.machine->readLCDIntoBuffer(s.rows.data(), false);
        std::transform(s.grayPixels.begin(),s.grayPixels.end(),s.pixels.begin(),
                       [&](uint8_t shade){ return s.grayPalette[shade]; });
    } else {
        s.machine->readLCDIntoBuffer(s.rows.data(), true);
        for (auto &p : s.pixels)
            p = 0xff000000u | ((p & 255) << 16) | (p & 0xff00) | ((p >> 16) & 255);
    }
    env->SetIntArrayRegion(output, 0, s.pixels.size(), reinterpret_cast<jint *>(s.pixels.data()));
}
extern "C" JNIEXPORT void JNICALL N(input)(JNIEnv *, jclass, jlong h, jint type, jint x, jint y, jboolean down) {
    auto &m = *session(h).machine;
    if (type == 2) m.updateTouchInput(x+m.getLCDOffsetX(),y+m.getLCDOffsetY(),down);
    else if (type == 1) m.updateTouchInput(x, y, down);
    else m.setKeyboardKey(static_cast<EpocKey>(x), down);
}
extern "C" JNIEXPORT void JNICALL N(close)(JNIEnv *, jclass, jlong h) { delete &session(h); }
