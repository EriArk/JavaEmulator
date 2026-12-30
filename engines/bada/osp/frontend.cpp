// SPDX-License-Identifier: GPL-3.0-only
#include "phone.h"
#include <jni.h>

namespace {
using namespace wave;
thread_local std::unique_ptr<Phone> phone;
thread_local std::vector<u32> frame;

std::string path(JNIEnv* env, jstring input) {
    require(input, "Missing OSP path");
    const char* p = env->GetStringUTFChars(input, nullptr);
    require(p, "Cannot read OSP path");
    std::string result(p);
    env->ReleaseStringUTFChars(input, p);
    return result;
}

void error(JNIEnv* env, const std::exception& e) {
    if (env->ExceptionCheck()) return;
    std::string text(e.what(), strnlen(e.what(), 240));
    for (char& c : text) if (c < 32 || c > 126) c = '?';
    auto cls = env->FindClass("java/io/IOException");
    if (cls) env->ThrowNew(cls, text.c_str());
}
} // namespace

#define METHOD(fn) Java_io_github_eriark_abyssme_bada_OspCore_##fn
extern "C" {
JNIEXPORT jboolean JNICALL METHOD(inspect)(JNIEnv* env, jclass, jstring program) {
    try { return Program(path(env, program)).hard_float; }
    catch (const std::exception& e) { error(env, e); return false; }
}

JNIEXPORT jboolean JNICALL METHOD(start)(JNIEnv* env, jclass, jstring program, jstring res, jstring home) {
    try {
        require(!phone, "An OSP session is already running");
        frame.resize(width * height);
        phone = std::make_unique<Phone>(path(env, program), path(env, res), path(env, home));
        return phone->has_keyboard();
    } catch (const std::exception& e) { error(env, e); return false; }
}

JNIEXPORT jboolean JNICALL METHOD(frame)(JNIEnv* env, jclass, jintArray pixels) {
    try {
        require(phone && pixels && unsigned(env->GetArrayLength(pixels)) == frame.size(), "Invalid OSP frame");
        if (!phone->frame(frame.data())) return false;
        env->SetIntArrayRegion(pixels, 0, frame.size(), reinterpret_cast<const jint*>(frame.data()));
        return true;
    } catch (const std::exception& e) { error(env, e); return false; }
}

JNIEXPORT void JNICALL METHOD(finger)(JNIEnv* env, jclass, jint contact, jint type, jint x, jint y) {
    try { if (phone) phone->touch(type, x, y, contact); }
    catch (const std::exception& e) { error(env, e); }
}
JNIEXPORT void JNICALL METHOD(key)(JNIEnv* env, jclass, jint code, jboolean down) {
    try { if (phone) phone->key(code, down); }
    catch (const std::exception& e) { error(env, e); }
}
JNIEXPORT void JNICALL METHOD(stop)(JNIEnv* env, jclass) {
    auto closing = std::move(phone);
    std::vector<u32>().swap(frame);
    try { if (closing) closing->stop(); }
    catch (const std::exception& e) { error(env, e); }
}
}
