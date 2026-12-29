// SPDX-License-Identifier: GPL-3.0-only
#include "devices.h"
#include <cerrno>
#include <dirent.h>
#include <fcntl.h>
#include <sys/stat.h>
#include <unistd.h>

namespace wave {
namespace {
constexpr int directory_flags = O_RDONLY | O_DIRECTORY | O_NOFOLLOW | O_CLOEXEC;
constexpr u32 first_handle = Phone::gate + 0x21000, stride = 256;
constexpr u32 handle_count = 32;

bool same_resource_name(std::string_view a, std::string_view b) {
    auto lower = [](char c) { return c >= 'A' && c <= 'Z' ? c + ('a' - 'A') : c; };
    if (a.size() != b.size()) return false;
    for (size_t i = 0; i < a.size(); ++i)
        if (lower(a[i]) != lower(b[i])) return false;
    return true;
}

struct Location {
    int dir = -1;
    bool writable = false;
    std::string name;
    ~Location() { if (dir >= 0) ::close(dir); }

    int open_component(int flags) const {
        int fd = openat(dir, name.c_str(), flags, 0600);
        if (fd >= 0 || writable || errno != ENOENT) return fd;

        // OspArchive preserves resource spelling. Retry a missing component
        // only for a unique ASCII case match, with the same no-follow flags.
        // A dup would share the directory position with subsequent opens.
        int scan = openat(dir, ".", directory_flags);
        if (scan < 0) return -1;
        DIR* entries = fdopendir(scan);
        if (!entries) {
            ::close(scan);
            return -1;
        }
        char match[256] = {};
        constexpr unsigned max_entries = 16384 + 2; // Archive entry limit plus . and ..
        unsigned seen = 0;
        errno = 0;
        while (auto entry = readdir(entries)) {
            bool matches = same_resource_name(name, entry->d_name);
            if (++seen > max_entries || (matches && match[0])) {
                match[0] = 0;
                break;
            }
            if (matches) memcpy(match, entry->d_name, name.size() + 1);
        }
        bool found = match[0] && !errno;
        closedir(entries);
        return found ? openat(dir, match, flags) : -1;
    }

    bool resolve(int res, int home, std::string_view path) {
        if (path.empty() || path.size() >= 1024 || path.find('\\') != path.npos ||
            path.find(':') != path.npos || path.find('\0') != path.npos) return false;
        int root = home;
        if (path.starts_with("/Res/")) {
            root = res;
            path.remove_prefix(5);
        } else {
            writable = true;
            if (path.starts_with("/Home/")) path.remove_prefix(6);
            else if (path[0] == '/') return false;
            else if (path.starts_with("./")) path.remove_prefix(2);
        }
        dir = dup(root);
        while (dir >= 0) {
            auto slash = path.find('/');
            name = path.substr(0, slash);
            if (name.empty() || name == "." || name == ".." || name.size() > 255) return false;
            if (slash == path.npos) return true;
            int next = open_component(directory_flags);
            ::close(dir);
            dir = next;
            path.remove_prefix(slash + 1);
        }
        return false;
    }
};
} // namespace

Drive::Drive(const std::string& resources, const std::string& saves)
    : res(::open(resources.c_str(), directory_flags)), home(::open(saves.c_str(), directory_flags)) {
    if (res >= 0 && home >= 0) return;
    if (res >= 0) ::close(res);
    if (home >= 0) ::close(home);
    throw std::runtime_error("Cannot open the OSP data directories");
}
Drive::~Drive() {
    for (auto f : handles) if (f) fclose(f);
    ::close(res);
    ::close(home);
}

u32 Drive::open(std::string_view path, std::string_view mode) {
    size_t id = 0;
    while (id < handles.size() && handles[id]) ++id;
    Location file;
    if (id == handles.size() || !file.resolve(res, home, path)) return 0;
    if (mode.empty() || mode.size() > 3 || mode.find_first_not_of("+b", 1) != mode.npos) return 0;
    bool rw = mode.find('+') != mode.npos;
    if (!file.writable && (mode[0] != 'r' || rw)) return 0;
    int flags = O_CLOEXEC | O_NOFOLLOW | O_NONBLOCK;
    if (mode[0] == 'r') flags |= rw ? O_RDWR : O_RDONLY;
    else if (mode[0] == 'w' || mode[0] == 'a')
        flags |= O_CREAT | (rw ? O_RDWR : O_WRONLY) | (mode[0] == 'a' ? O_APPEND : 0);
    else return 0;
    int fd = file.open_component(flags);
    if (fd < 0) return 0;
    struct stat info{};
    if (!fstat(fd, &info) && S_ISREG(info.st_mode) && info.st_nlink == 1 &&
            (mode[0] != 'w' || !ftruncate(fd, 0))) {
        handles[id] = fdopen(fd, std::string(mode).c_str());
        if (handles[id]) return first_handle + id * stride;
    }
    ::close(fd);
    return 0;
}

FILE* Drive::get(u32 handle) {
    static_assert(std::tuple_size_v<decltype(handles)> == handle_count);
    u32 off = handle - first_handle;
    return !(off % stride) && off / stride < handles.size() ? handles[off / stride] : nullptr;
}
int Drive::close(u32 handle) {
    FILE* f = get(handle);
    if (!f) return -1;
    handles[(handle - first_handle) / stride] = nullptr;
    return fclose(f);
}
int Drive::modify(std::string_view op, std::string_view path, std::string_view to) {
    Location src, dst;
    if (op == "mkdir" && path.ends_with("/")) path.remove_suffix(1);
    if (!src.resolve(res, home, path) || !src.writable) return -1;
    if (op == "mkdir") return mkdirat(src.dir, src.name.c_str(), 0700);
    struct stat info{};
    if (fstatat(src.dir, src.name.c_str(), &info, AT_SYMLINK_NOFOLLOW) || !S_ISREG(info.st_mode))
        return -1;
    if (op == "remove") return unlinkat(src.dir, src.name.c_str(), 0);
    if (op != "rename" || !dst.resolve(res, home, to) || !dst.writable) return -1;
    return renameat(src.dir, src.name.c_str(), dst.dir, dst.name.c_str());
}

u32 Phone::stream(std::string_view name, const Args& a) {
    if (name == "fopen") return drive->open(string(a[0]), string(a[1]));
    if (name == "fclose") return drive->close(a[0]);
    if (name == "mkdir" || name == "remove") return drive->modify(name, string(a[0]));
    if (name == "rename") return drive->modify(name, string(a[0]), string(a[1]));
    if (name == "fflush") {
        if (!a[0]) {
            // fflush(NULL) must affect this guest's streams only.
            int status = 0;
            for (u32 i = 0; i < handle_count; ++i) {
                auto f = drive->get(first_handle + i * stride);
                if (f && fflush(f)) status = EOF;
            }
            return status;
        }
        auto f = drive->get(a[0]);
        return f ? fflush(f) : 0;
    }
    if (name == "fseek" || name == "ftell") {
        auto f = drive->get(a[0]);
        if (!f) return -1;
        if (name == "ftell") return ftell(f);
        return a[2] <= 2 ? fseek(f, int32_t(a[1]), a[2]) : -1;
    }
    if (name == "fwrite" || name == "fread") {
        auto f = drive->get(a[3]);
        u64 bytes = u64(a[1]) * a[2];
        if (!bytes || !f || bytes > ram_end - base) return 0;
        auto buf = memory(a[0], bytes);
        return name == "fread" ? fread(buf, a[1], a[2], f) : fwrite(buf, a[1], a[2], f);
    }
    throw std::runtime_error("Unsupported OSP import " + std::string(name));
}
} // namespace wave
