// SPDX-License-Identifier: GPL-3.0-or-later
#include <jni.h>
#include <algorithm>
#include <array>
#include <atomic>
#include <deque>
#include <memory>
#include <mutex>
#include <string>
#include <thread>
#include <unistd.h>
#include "Emulator/TEmulator.h"
#include "Emulator/ROM/TFlatROMImageWithREX.h"
#include "Emulator/Screen/TNullScreenManager.h"
#include "Emulator/Sound/TBufferedSoundManager.h"
#include "Emulator/Network/TUsermodeNetwork.h"
#include "Emulator/Platform/TPlatformManager.h"

namespace {
constexpr int width = 320, height = 480;
struct Screen : TNullScreenManager {
    Screen() : TNullScreenManager(nullptr, width, height, false, false) {}
    std::array<jint, width * height> pixels{};
    std::mutex lock;
    bool dirty = false;
    void UpdateScreenRect(SRect* rect) override {
        const int w = GetScreenWidth(), h = GetScreenHeight();
        auto* buf = GetScreenBuffer();
        if (!buf || w * h != width * height)
            return;
        std::lock_guard guard(lock);
        for (int y = rect->fTop; y < std::min<int>(rect->fBottom, h); ++y)
            for (int x = rect->fLeft; x < std::min<int>(rect->fRight, w); ++x) {
                unsigned byte = buf[(y * w + x) / 2];
                unsigned shade = 17 * ((x & 1) ? byte & 15 : byte >> 4);
                int pos = w == width ? y * w + x : (w - 1 - x) * width + y;
                pixels[pos] = 0xff000000u | shade * 0x10101;
            }
        dirty = true;
    }
    void refresh() {
        SRect r{0, 0, (KUInt16)GetScreenHeight(), (KUInt16)GetScreenWidth()};
        UpdateScreenRect(&r);
    }
};
struct Sound : TBufferedSoundManager {
    std::mutex lock;
    std::deque<jshort> samples;
    bool playing = false, pending = false;
    void request() {
        if (playing && !pending && samples.size() < 2 * kNewtonBufferSizeInFrames) {
            pending = true;
            RaiseOutputInterrupt();
        }
    }
    void StartOutput() override {
        std::lock_guard g(lock);
        playing = true;
        pending = false;
        request();
    }
    void StopOutput() override {
        std::lock_guard g(lock);
        playing = pending = false;
    }
    bool OutputIsRunning() override {
        std::lock_guard g(lock);
        return playing;
    }
    void ScheduleOutput(const KUInt8* data, KUInt32 bytes) override {
        std::lock_guard g(lock);
        pending = false;
        if (!bytes) {
            playing = false;
            return;
        }
        const float volume = OutputVolumeNormalized();
        for (unsigned i = 0; i + 1 < std::min<unsigned>(bytes, kNewtonBufferSize); i += 2)
            samples.push_back(static_cast<int16_t>((data[i] << 8) | data[i + 1]) * volume);
        request();
    }
};
struct Machine {
    std::unique_ptr<TFlatROMImageWithREX> rom;
    Screen screen;
    Sound sound;
    TUsermodeNetwork network{nullptr};
    std::unique_ptr<TEmulator> core;
    std::string state, pkg;
    std::thread cpu;
    bool changed = false;
    void resume() {
        if (cpu.joinable())
            return;
        if (!core->GetPlatformManager()->IsPowerOn())
            core->GetPlatformManager()->SendPowerSwitchEvent();
        changed = true;
        auto generation = core->GetStopCount();
        cpu = std::thread([this, generation] { core->Run(generation); });
    }
    void halt() {
        if (cpu.joinable()) {
            core->Stop();
            cpu.join();
        }
    }
    ~Machine() {
        halt();
    }
};
std::string path(JNIEnv* e, jstring arg) {
    const char* p = e->GetStringUTFChars(arg, nullptr);
    std::string s(p);
    e->ReleaseStringUTFChars(arg, p);
    return s;
}
void error(JNIEnv* e, const char* msg) {
    e->ThrowNew(e->FindClass("java/io/IOException"), msg);
}
Machine& m(jlong h) {
    return *reinterpret_cast<Machine*>(h);
}
}  // namespace
#define N(name) Java_io_github_eriark_abyssme_newton_NewtonGuest_##name
extern "C" JNIEXPORT jlong JNICALL N(open)(JNIEnv* e, jclass, jstring rom, jstring directory,
                                           jstring pkg) {
    try {
        auto s = std::make_unique<Machine>();
        auto dir = path(e, directory), flash = dir + "/internal.flash";
        s->state = dir + "/session.state";
        s->pkg = path(e, pkg);
        s->rom = std::make_unique<TFlatROMImageWithREX>(path(e, rom).c_str(), nullptr);
        if (s->rom->GetErrorCode()) {
            error(e, "Einstein could not open the Newton ROM");
            return 0;
        }
        s->core = std::make_unique<TEmulator>(nullptr, s->rom.get(), flash.c_str(), &s->sound, &s->screen,
                                              &s->network, 4 * 1024 * 1024, nullptr);
        auto off = TSerialPorts::kNullDriver;
        s->core->SerialPorts.Initialize(off, off, off, off);
        if (access(s->state.c_str(), F_OK) == 0) {
            if (!s->core->LoadState(s->state.c_str())) {
                error(e, s->core->GetLastStateError().c_str());
                return 0;
            }
            s->screen.refresh();
        } else
            s->core->GetPlatformManager()->InstallPackage(s->pkg.c_str());
        return reinterpret_cast<jlong>(s.release());
    } catch (const std::exception& ex) {
        error(e, ex.what());
        return 0;
    }
}
extern "C" JNIEXPORT void JNICALL N(run)(JNIEnv*, jclass, jlong h, jboolean on) {
    if (on)
        m(h).resume();
    else
        m(h).halt();
}
extern "C" JNIEXPORT void JNICALL N(save)(JNIEnv* e, jclass, jlong h) {
    auto& s = m(h);
    s.halt();
    if (s.changed && !s.core->SaveState(s.state.c_str(), TEmulator::kDebugState))
        error(e, s.core->GetLastStateError().c_str());
    else
        s.changed = false;
}
extern "C" JNIEXPORT void JNICALL N(close)(JNIEnv*, jclass, jlong h) {
    delete &m(h);
}
extern "C" JNIEXPORT jboolean JNICALL N(frame)(JNIEnv* e, jclass, jlong h, jintArray out) {
    auto& screen = m(h).screen;
    std::lock_guard g(screen.lock);
    if (!screen.dirty)
        return false;
    screen.dirty = false;
    e->SetIntArrayRegion(out, 0, screen.pixels.size(), screen.pixels.data());
    return true;
}
extern "C" JNIEXPORT jint JNICALL N(audio)(JNIEnv* e, jclass, jlong h, jshortArray out) {
    auto& s = m(h).sound;
    std::lock_guard g(s.lock);
    std::array<jshort, 1024> block;
    int n = std::min({s.samples.size(), block.size(), static_cast<size_t>(e->GetArrayLength(out))});
    std::copy_n(s.samples.begin(), n, block.begin());
    s.samples.erase(s.samples.begin(), s.samples.begin() + n);
    if (n)
        e->SetShortArrayRegion(out, 0, n, block.data());
    s.request();
    return n;
}
extern "C" JNIEXPORT void JNICALL N(pen)(JNIEnv*, jclass, jlong h, jint x, jint y, jboolean down) {
    auto& s = m(h).screen;
    if (!down)
        s.PenUp();
    else if (s.GetScreenWidth() == width)
        s.PenDown(x, y);
    else
        s.PenDown(height - 1 - y, x);
}
extern "C" JNIEXPORT void JNICALL N(key)(JNIEnv*, jclass, jlong h, jint code, jboolean down) {
    auto& s = m(h).screen;
    if (down)
        s.KeyDown(code);
    else
        s.KeyUp(code);
}
extern "C" JNIEXPORT void JNICALL N(install)(JNIEnv*, jclass, jlong h) {
    auto& s = m(h);
    s.core->GetPlatformManager()->InstallPackage(s.pkg.c_str());
}
// ART looks up this symbol through dependencies too. The embedded core uses
// AbyssME input/audio and must not register the standalone SDLActivity front end.
extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM*, void*) {
    return JNI_VERSION_1_6;
}
