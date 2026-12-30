// SPDX-License-Identifier: GPL-3.0-only
// Host-only replacement for the guest. Compile together with the real JNI frontend.
#include "../../osp/frontend.cpp"

namespace {
JavaVM* vm;
thread_local std::string events;

void report(bool stopped) {
    JNIEnv* env = nullptr;
    wave::require(vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) == JNI_OK, "No JVM");
    auto cls = env->FindClass("io/github/eriark/abyssme/bada/RoutingProbe");
    wave::require(cls, "No probe");
    auto method = env->GetStaticMethodID(cls, "report", "(Ljava/lang/String;Z)V");
    wave::require(method, "No frame sink");
    env->CallStaticVoidMethod(cls, method, env->NewStringUTF(events.c_str()), stopped);
    events.clear();
    wave::require(!env->ExceptionCheck(), "Frame sink failed");
}
}

extern "C" JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* machine, void*) {
    vm = machine;
    return JNI_VERSION_1_6;
}

namespace wave {
class Cpu {};
class Surface {};
class Drive {};
Program::Program(const std::string&) {}
Phone::Phone(const std::string& path, const std::string&, const std::string&) : image(path) {}
Phone::~Phone() = default;
bool Phone::has_keyboard() const { return true; }
void Phone::touch(unsigned type, int x, int y, unsigned contact) {
    require(type < 3 && contact < 2 && unsigned(x) < width && unsigned(y) < height, "Invalid point");
    events += "DMU"[type] + std::to_string(contact) + " " + std::to_string(x) + " " + std::to_string(y);
}
void Phone::key(unsigned value, bool down) { events += std::string(down ? "+" : "-") + char(value); }
bool Phone::frame(u32*) { report(false); return true; }
void Phone::stop() { report(true); }
}
