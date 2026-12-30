// SPDX-License-Identifier: GPL-3.0-only
#include "cpu.h"
#include "devices.h"
#include <cctype>

namespace wave {
namespace {
// Give each contact its own Point and opaque TouchEventInfo while keeping
// the original sizes of the two guest allocations.
constexpr u32 contacts = 2, point_stride = 16, event_stride = 64;
}

Phone::Phone(const std::string& binary, const std::string& resources, const std::string& saves)
    : image(binary), ram(ram_end - base),
      display(std::make_unique<Surface>()), drive(std::make_unique<Drive>(resources, saves)) {
    // A small framework vtable for the launch list, controls and IAppFrame.
    // Slot numbers and the lifecycle follow mariotaku/bada-hle src/hle/osp.cpp.
    u32 empty = gate + 8 * (image.imports.size() + 1);
    for (const char* method : {"<empty>", "<get-frame>"}) {
        image.imports.push_back(method);
        image.import_is_data.push_back(false);
    }
    vtable = allocate(128 * 4);
    u32 frame_table = allocate(64 * 4);
    for (u32 i = 0; i < 128; ++i) write(vtable + i * 4, empty);
    for (u32 i = 0; i < 64; ++i) write(frame_table + i * 4, i == 9 ? empty + 8 : empty);
    app_frame = allocate(1024);
    write(app_frame, frame_table);
    write(app_frame + 512, vtable);
    registry = allocate(512);
    write(registry, vtable);
    point = allocate(contacts * point_stride);
    event = allocate(contacts * event_stride);
    for (u32 id = 0; id < contacts; ++id) {
        write(point + id * point_stride, vtable);
        write(event + id * event_stride, vtable);
    }
    newlib = allocate(4096);
    for (unsigned i = 1; i <= 3; ++i) write(newlib + i * 4, newlib + 256 * i);

    link();
    cpu = std::make_unique<Cpu>(*this);
    if (image.init) invoke(image.init);
    for (u32 slot : image.init_array) {
        u32 fn = read(slot);
        if (fn && fn != UINT32_MAX) invoke(fn);
    }
    jump(image.entry, ram_end - 256, 0, 0, 0, 0);
}
Phone::~Phone() = default;

u32 Phone::data_symbol(std::string_view name) {
    u32 slot = allocate(256);
    if (name == "_impure_ptr") write(slot, newlib);
    else if (name == "__ctype_ptr__") {
        u32 table = allocate(384) + 128;
        for (int i = 0; i < 128; ++i) {
            u8 flags = (std::isupper(i) ? 1 : 0) | (std::islower(i) ? 2 : 0) |
                (std::isdigit(i) ? 4 : 0) | (std::isspace(i) ? 8 : 0) |
                (std::ispunct(i) ? 16 : 0) | (std::iscntrl(i) ? 32 : 0) |
                (std::isxdigit(i) ? 64 : 0) | (i == ' ' ? 128 : 0);
            write<u8>(table + i, flags);
        }
        write(slot, table - 1);
    } else if (!name.starts_with("_ZTI") && !name.starts_with("_ZTV"))
        throw std::runtime_error("Unsupported OSP data symbol " + std::string(name));
    return slot;
}

bool Phone::frame(u32* pixels) {
    if (exited) return false;
    swapped = false;
    bool returned = execute(true);
    if (returned && factory && !application && !exited) {
        application = invoke(factory);
        require(application, "OSP application factory failed");
        u32 init = image.resolve_contains("17OnAppInitializingE");
        require(init && invoke(init, application, registry), "OSP initialization failed");
        if (u32 fg = image.resolve_contains("12OnForegroundEv")) invoke(fg, application);
        u32 run = image.resolve_contains("3RunEv");
        require(run && worker, "OSP application has no supported worker");
        jump(run, ram_end - 256, worker, 0, 0, 0);
        returned = !swapped && execute(true);
    }
    if (returned) {
        // A normal worker return can still save in OnAppTerminating. An
        // explicit guest exit has already set exited and skips the callback.
        stop();
        return false;
    }
    display->capture(pixels);
    ++frames;
    millis += 16 + (frames % 3 != 0);
    return true;
}

void Phone::touch(unsigned type, int x, int y, unsigned contact) {
    if (exited || !listener || type >= 3 || contact >= contacts ||
            unsigned(x) >= width || unsigned(y) >= height) return;
    static const char* names[] = {"14OnTouchPressedE", "12OnTouchMovedE", "15OnTouchReleasedE"};
    u32 fn = image.resolve_contains(names[type]);
    if (!fn) return;
    // Osp::Graphics::Point starts with the Object vptr.
    u32 position = point + contact * point_stride;
    write(position + 4, u32(x));
    write(position + 8, u32(y));
    // Deliver the event on a separate callback stack. Direct methods expect
    // the original control when the listener is one of its secondary bases.
    u32 self = listener >= touch_control && listener - touch_control < 4096 ? touch_control : listener;
    invoke(fn, self, touch_control, position, event + contact * event_stride);
}

// Some DoomGeneric ports export their input queue as a C ABI. Touch-only
// applications without the full set of symbols do not receive text.
bool Phone::has_keyboard() const {
    return image.executable(image.resolve("DG_GetKey")) &&
           image.executable(image.resolve("PopKeyEvent")) &&
           image.executable(image.resolve("PushKeyEvent"));
}

void Phone::key(unsigned value, bool down) {
    if (exited || !has_keyboard() || (value != 13 && (value < 32 || value > 126))) return;
    // DoomGeneric expects the unshifted letter key on both edges. The game
    // handles text casing itself and compares menu shortcuts to lowercase keys.
    if (value >= 'A' && value <= 'Z') value += 'a' - 'A';
    invoke(image.resolve("PushKeyEvent"), down, value);
}

void Phone::stop() {
    if (stopped) return;
    stopped = true;
    if (application && !exited && !cpu->failure) {
        u32 fn = image.resolve_contains("16OnAppTerminatingE");
        if (fn) invoke(fn, application, registry, 0);
    }
    exited = true;
}

u32 Phone::dispatch(std::string_view name, const Args& a) {
    if (name == "<empty>") return 0;
    if (name == "<get-frame>") return app_frame + 512;
    if (name == "sglSwapBuffers") { swapped = true; return 1; }
    if (name.starts_with("gl") || name.starts_with("sgl")) return display->call(*this, name, a);
    if (name == "__App_info" || name == "_Z18MemUsageCheckerEndv" ||
        name == "_Z20MemUsageCheckerBeginv") return 0;
    if (name.starts_with("_ZN3Osp") || name.starts_with("_ZNK3Osp")) {
        if (name.starts_with("_ZN3Osp3App11Application7ExecuteE")) {
            require(image.executable(a[0]) && !factory, "Invalid OSP factory");
            factory = a[0];
        } else if (name.ends_with("11GetAppFrameEv")) return app_frame;
        else if (name.ends_with("8GetWidthEv")) return width;
        else if (name.ends_with("9GetHeightEv")) return height;
        else if (name.ends_with("13GetPeerHandleEv")) return a[0];
        else if (name.ends_with("10GetPointIdEv")) {
            for (u32 id = 0; id < contacts; ++id)
                if (a[0] == event + id * event_stride) return id;
            return 0;
        }
        else if (name.ends_with("8GetTicksERx")) write<u64>(a[0], millis);
        else if (name.ends_with("6Thread5SleepEl")) millis += std::min(a[0], 1000u);
        else if (name.ends_with("6Thread5StartEv")) {
            require(!worker, "Only one OSP worker is supported");
            worker = a[0];
        } else if (name.find("21AddTouchEventListenerE") != name.npos) {
            touch_control = a[0];
            listener = a[1];
        } else if (name.find("14SetCurrentFormE") != name.npos) form = a[1];
        else if (name.ends_with("C1Ev") || name.ends_with("C2Ev") ||
                 name.find("6StringC1E") != name.npos) write(a[0], vtable);
        else if (name.ends_with("D1Ev") || name.ends_with("D2Ev") ||
                 name.find("9ConstructE") != name.npos || name.find("10AddControlE") != name.npos ||
                 name.find("14SetOrientationE") != name.npos || name.ends_with("4DrawEv") ||
                 name.ends_with("4ShowEv") || name.ends_with("4JoinEv")) return 0;
        else throw std::runtime_error("Unsupported OSP method " + std::string(name));
        return 0;
    }
    return runtime(name, a);
}
} // namespace wave
