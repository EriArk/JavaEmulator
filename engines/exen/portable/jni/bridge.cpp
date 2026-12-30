// SPDX-License-Identifier: GPL-3.0-only
#include "session.h"

#include <chrono>
#include <condition_variable>
#include <cstdio>
#include <jni.h>
#include <memory>
#include <mutex>
#include <thread>

#ifdef __ANDROID__
#include <aaudio/AAudio.h>
#include <android/log.h>
#ifdef EXEN_HOST_TEST
#error The ExEn host test clock must never be linked into Android
#endif
#endif

namespace {
using namespace exn;
using Clock = std::chrono::steady_clock;
using namespace std::chrono_literals;

void failure(const char *operation) {
    const char *reason = "Unhandled guest error";
    try { throw; }
    catch (const std::exception &e) { reason = e.what(); }
    catch (...) {}
#ifdef __ANDROID__
    __android_log_print(ANDROID_LOG_WARN, "ExEn", "%s: %s", operation, reason);
#else
    std::fprintf(stderr, "ExEn %s: %s\n", operation, reason);
#endif
}

Path path(JNIEnv *env, jstring value) {
    require(value, "Missing ExEn path");
    const char *bytes = env->GetStringUTFChars(value, nullptr);
    require(bytes, "Unreadable ExEn path");
    struct Release {
        JNIEnv *env;
        jstring value;
        const char *bytes;
        ~Release() { env->ReleaseStringUTFChars(value, bytes); }
    } release{env, value, bytes};
    require(*bytes, "Empty ExEn path");
    return Path(bytes);
}

// Only the timer thread touches the stream. Discard buffered sound at pause,
// restore and shutdown. Continue clocking the guest through route changes.
class Output {
#ifdef __ANDROID__
    AAudioStream *stream = nullptr;
    Clock::time_point retry{};
public:
    ~Output() { reset(); }
    void reset() {
        if (stream) {
            AAudioStream_requestStop(stream);
            AAudioStream_close(stream);
            stream = nullptr;
        }
        retry = {};
    }
    void write(Pcm samples) {
        if (!stream) {
            if (Clock::now() < retry) return;
            retry = Clock::now() + 1s;
            AAudioStreamBuilder *builder = nullptr;
            if (AAudio_createStreamBuilder(&builder) != AAUDIO_OK) return;
            AAudioStreamBuilder_setFormat(builder, AAUDIO_FORMAT_PCM_I16);
            AAudioStreamBuilder_setSampleRate(builder, Melody::rate);
            AAudioStreamBuilder_setChannelCount(builder, 2);
            const auto opened = AAudioStreamBuilder_openStream(builder, &stream);
            AAudioStreamBuilder_delete(builder);
            if (opened != AAUDIO_OK) return;
            if (AAudioStream_requestStart(stream) != AAUDIO_OK) {
                reset();
                retry = Clock::now() + 1s;
                return;
            }
        }
        const auto n = AAudioStream_write(stream, samples.data(), samples.size() / 2, 5000000);
        if (n < 0) {
            reset();
            retry = Clock::now() + 250ms;
        }
    }
#else
public:
    void reset() {}
    void write(Pcm) {}
#endif
};

class Player {
    std::condition_variable wake;
    std::thread worker;
    bool quitting = false, reset = false;
    void run() {
        Output output;
        std::array<std::int16_t, 10 * Melody::samplesPerMs> sound;
        std::unique_lock lock(mutex);
        auto due = Clock::now() + 10ms;
        while (!quitting) {
            if (reset || session->paused() || session->vm.state.done) {
                reset = false;
                lock.unlock();
                output.reset();
                lock.lock();
                wake.wait(lock, [&] {
                    return quitting || (!session->paused() && !session->vm.state.done);
                });
                due = Clock::now() + 10ms;
                continue;
            }
            if (wake.wait_until(lock, due) != std::cv_status::timeout) continue;
            try {
                session->advance(10, sound);
            } catch (...) {
                failure("tick");
                session->vm.state.done = true;
                continue;
            }
            lock.unlock();
            output.write(sound);
            lock.lock();
            due += 10ms;
            // Do not queue a burst of stale callbacks after a slow game or host stall.
            if (due + 30ms < Clock::now()) due = Clock::now() + 10ms;
        }
    }
public:
    std::mutex mutex;
    std::unique_ptr<Session> session;
    Words pixels;
#ifdef EXEN_HOST_TEST
    bool manual = false;
#endif
    ~Player() { stop(); }
    bool start(const Path &game, const Path &saves) {
        std::lock_guard lock(mutex);
        if (session) return false;
        try {
            session = std::make_unique<Session>(game, saves, saves.parent_path().parent_path() / "system");
            pixels.resize(session->vm.state.lcd.size());
            quitting = reset = false;
#ifdef EXEN_HOST_TEST
            if (manual) return true;
#endif
            worker = std::thread(&Player::run, this);
            return true;
        } catch (...) {
            session.reset();
            throw;
        }
    }
    // ExenCore serializes start, stop and checkpoint. Never join under mutex.
    void stop() {
        std::unique_lock lock(mutex);
        if (!session) return;
        quitting = true;
        wake.notify_one();
        lock.unlock();
        if (worker.joinable()) worker.join();
        lock.lock();
        try { session->stop(); } catch (...) { failure("stop"); }
        session.reset();
    }
    void resync() {
        reset = true;
        wake.notify_one();
    }
};
Player player;

#define CORE(method) Java_io_github_eriark_abyssme_exen_ExenCore_##method
} // namespace

extern "C" JNIEXPORT jboolean JNICALL CORE(start)(JNIEnv *env, jclass, jstring game, jstring saves) {
    try { return player.start(path(env, game), path(env, saves)); }
    catch (...) { failure("start"); return false; }
}

extern "C" JNIEXPORT jint JNICALL CORE(priorProgress)(JNIEnv *, jclass) {
    std::lock_guard lock(player.mutex);
    return player.session ? static_cast<jint>(player.session->priorProgress) : 0;
}

extern "C" JNIEXPORT void JNICALL CORE(stop)(JNIEnv *, jclass) {
    player.stop();
}

extern "C" JNIEXPORT jboolean JNICALL CORE(checkpoint)(JNIEnv *env, jclass, jstring directory,
                                                       jboolean save) {
    std::lock_guard lock(player.mutex);
    try {
        if (!player.session || player.session->directory != path(env, directory)) return false;
        player.session->checkpoint(save);
        if (!save) player.resync();
        return true;
    } catch (...) { failure("checkpoint"); return false; }
}

extern "C" JNIEXPORT void JNICALL CORE(speed)(JNIEnv *, jclass, jint percent) {
    std::lock_guard lock(player.mutex);
    if (player.session) player.session->speed(percent);
}

extern "C" JNIEXPORT void JNICALL CORE(pause)(JNIEnv *, jclass, jboolean paused) {
    std::lock_guard lock(player.mutex);
    if (!player.session || player.session->paused() == bool(paused)) return;
    try { player.session->pause(paused); }
    catch (...) { failure("pause"); player.session->vm.state.done = true; }
    player.resync();
}

extern "C" JNIEXPORT void JNICALL CORE(button)(JNIEnv *, jclass, jint id, jboolean pressed) {
    std::lock_guard lock(player.mutex);
    if (!player.session) return;
    try { player.session->button(id, pressed); }
    catch (...) { failure("input"); player.session->vm.state.done = true; }
}

extern "C" JNIEXPORT jboolean JNICALL CORE(exited)(JNIEnv *, jclass) {
    std::lock_guard lock(player.mutex);
    return !player.session || player.session->vm.state.done;
}

extern "C" JNIEXPORT jint JNICALL CORE(geometry)(JNIEnv *, jclass) {
    std::lock_guard lock(player.mutex);
    if (!player.session) return (132 << 16) | 176;
    const auto &state = player.session->vm.state;
    return jint((state.width << 16) | state.height);
}

extern "C" JNIEXPORT jboolean JNICALL CORE(frame)(JNIEnv *env, jclass, jintArray output) {
    std::lock_guard lock(player.mutex);
    if (!player.session || !output || env->GetArrayLength(output) < jsize(player.pixels.size()) ||
        !player.session->frame(player.pixels)) return false;
    env->SetIntArrayRegion(output, 0, jsize(player.pixels.size()),
                           reinterpret_cast<const jint *>(player.pixels.data()));
    return !env->ExceptionCheck();
}

extern "C" JNIEXPORT jintArray JNICALL CORE(icon)(JNIEnv *env, jclass, jstring file) {
    try {
        Words pixels(2 + 512 * 512);
        const auto count = icon(readGame(path(env, file)), pixels.data(), pixels.size());
        if (!count || pixels[0] > 512 || pixels[1] > 512) return nullptr;
        const auto result = env->NewIntArray(jsize(count));
        if (result)
            env->SetIntArrayRegion(result, 0, jsize(count), reinterpret_cast<const jint *>(pixels.data()));
        return result;
    } catch (...) { failure("icon"); return nullptr; }
}

#ifdef EXEN_HOST_TEST
// Only the separately built Linux probe can advance real session code in exact increments.
extern "C" JNIEXPORT void JNICALL Java_io_github_eriark_abyssme_exen_JniProbe_manual(
        JNIEnv *, jclass, jboolean value) {
    std::lock_guard lock(player.mutex);
    if (!player.session) player.manual = value;
}
extern "C" JNIEXPORT jint JNICALL Java_io_github_eriark_abyssme_exen_JniProbe_advance(
        JNIEnv *env, jclass, jint ms, jshortArray output) {
    std::lock_guard lock(player.mutex);
    if (!player.manual || !player.session || ms < 1 || ms > 250 || !output ||
        env->GetArrayLength(output) != ms * jint(Melody::samplesPerMs)) return -1;
    try {
        std::vector<std::int16_t> sound(ms * Melody::samplesPerMs);
        player.session->advance(ms, sound);
        env->SetShortArrayRegion(output, 0, jsize(sound.size()), sound.data());
        return jint(player.session->vm.state.now);
    } catch (...) { failure("host advance"); return -1; }
}
#endif
