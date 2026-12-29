// SPDX-License-Identifier: GPL-3.0-only
#include "phone.h"
#include <zlib.h>

namespace gph {
bool pathOk(Name name) {
    if (name.empty() || name.size() > 1024) return false;
    for (unsigned char c : name) if (c < 32 || c == 127 || c == '\\') return false;
    for (;;) {
        size_t slash = name.find('/');
        Name part = name.substr(0, slash);
        if (part.empty() || part == "." || part == "..") return false;
        if (slash == name.npos) return true;
        name.remove_prefix(slash + 1);
    }
}

bool symbolOk(Name name) {
    if (name.empty() || name.size() > 255) return false;
    for (unsigned char c : name) if (c < 33 || c > 126) return false;
    return true;
}

U Guest::fileIndex(Name name) const {
    if (name == "/proc/self/exe") return 1;
    std::string key = nokia::path(name);
    if (key.empty()) return 0;
    for (U i = 0; i < changes.size(); ++i)
        if (changes[i].first == key) return MaxFiles + i + 1;
    auto it = directory.find(key);
    return it == directory.end() ? 0 : it->second.index;
}

Bytes Guest::content(U index) {
    if (index > MaxFiles && index - MaxFiles - 1 < changes.size())
        return changes[index - MaxFiles - 1].second;
    if (!index || index >= paths.size()) return {};
    auto &m = directory.at(paths[index]);
    auto begin = nokia::phone.tar.begin() + m.offset;
    return Bytes(begin, begin + m.bytes);
}
}

namespace nokia {
std::string path(Name raw) {
    if (raw.empty()) return {};
    bool absolute = raw.front() == '/';
    if (absolute) raw.remove_prefix(1);
    while (starts(raw, "./")) raw.remove_prefix(2);
    // Normalized overlay names also pass through Guest::openFile.
    if (!absolute && !starts(raw, "opt/") && !starts(raw, "home/user/") &&
            !starts(raw, "usr/") && !starts(raw, "var/")) {
        std::string file = phone.cwd + "/" + std::string(raw);
        return pathOk(file) ? file : std::string();
    }
    return pathOk(raw) ? std::string(raw) : std::string();
}

namespace {
constexpr U MiB = 1u << 20;
using Members = std::map<std::string, Member, std::less<>>;
bool number(Name digits, U base, U &value) {
    while (!digits.empty() && (digits.back() == 0 || digits.back() == ' ')) digits.remove_suffix(1);
    while (!digits.empty() && digits.front() == ' ') digits.remove_prefix(1);
    if (digits.empty()) return false;
    value = 0;
    for (char c : digits) {
        U digit = U(c - '0');
        if (digit >= base || value > (UINT32_MAX - digit) / base) return false;
        value = value * base + digit;
    }
    return true;
}

bool unpack(Name compressed, U limit, Bytes &out) {
    z_stream stream{};
    if (inflateInit2(&stream, MAX_WBITS + 16) != Z_OK) return false;
    struct Cleanup {
        z_stream *stream;
        ~Cleanup() { inflateEnd(stream); }
    } cleanup{&stream};
    stream.avail_in = compressed.size();
    stream.next_in = reinterpret_cast<Bytef *>(const_cast<char *>(compressed.data()));
    int rc;
    do {
        if (out.size() == limit) return false;
        size_t offset = out.size();
        out.resize(offset + 32768);
        stream.avail_out = 32768;
        stream.next_out = out.data() + offset;
        rc = inflate(&stream, Z_NO_FLUSH);
        out.resize(out.size() - stream.avail_out);
    } while (rc == Z_OK);
    return rc == Z_STREAM_END && !stream.avail_in;
}

Name field(Name header, U offset, U length) {
    Name value = header.substr(offset, length);
    return value.substr(0, value.find('\0'));
}

bool parseTar(const Bytes &raw, Members &files) {
    Name data(reinterpret_cast<const char *>(raw.data()), raw.size());
    for (U entries = 0; data.size() >= 512 && entries < 4096; ++entries) {
        Name header = data.substr(0, 512);
        if (!header.front()) {
            return data.size() >= 1024 && !(data.size() % 512) &&
                data.find_first_not_of('\0') == Name::npos;
        }
        U length, checksum;
        if (!number(header.substr(124,12),8,length) || length > 16 * MiB ||
                !number(header.substr(148,8),8,checksum)) return false;
        U sum = 0;
        for (U i = 0; i < 512; ++i)
            sum += i >= 148 && i < 156 ? 32 : uint8_t(header[i]);
        if (sum != checksum) return false;
        std::string name(field(header,0,100));
        if (header.substr(257,6) == Name("ustar\0",6) && header[345])
            name = std::string(field(header,345,155)) + "/" + name;
        while (starts(name,"./")) name.erase(0,2);
        data.remove_prefix(512);
        U padded = (length + 511) & ~511u;
        if (padded > data.size()) return false;
        // Do not materialize paths or follow links, even inside a guest.
        if (header[156] == '5') {
            if (!name.empty() && name.back() == '/') name.pop_back();
            if (length || (!name.empty() && !pathOk(name))) return false;
        } else {
            if ((header[156] && header[156] != '0') || !pathOk(name) || files.size() >= MaxFiles)
                return false;
            Member m{0, U(raw.size() - data.size()), length};
            if (!files.emplace(name,m).second) return false;
        }
        data.remove_prefix(padded);
    }
    return false;
}

bool deb(Name input, Bytes &control) {
    if (!starts(input,"!<arch>\n")) return false;
    input.remove_prefix(8);
    bool version = false;
    for (U n = 0; n < 3; ++n) {
        if (input.size() < 60 || input.substr(58,2) != "\x60\n") return false;
        Name part = input.substr(0,16);
        while (!part.empty() && (part.back() == '/' || part.back() == ' ')) part.remove_suffix(1);
        U size;
        if (!number(input.substr(48,10),10,size)) return false;
        input.remove_prefix(60);
        if (!size || size > input.size()) return false;
        Name body = input.substr(0,size);
        input.remove_prefix(size);
        if (size & 1) {
            if (input.empty() || input.front() != '\n') return false;
            input.remove_prefix(1);
        }
        if (n == 0) {
            version = part == "debian-binary" && body == "2.0\n";
            continue;
        }
        Name base = n == 1 ? "control.tar" : "data.tar";
        auto &out = n == 1 ? control : phone.tar;
        U limit = (n == 1 ? 1 : 48) * MiB;
        if (part == base && body.size() <= limit) out.assign(body.begin(),body.end());
        else if (part != std::string(base) + ".gz" || !unpack(body,limit,out)) return false;
    }
    return version && input.empty();
}

Name member(const Bytes &raw, const Members &files, Name name) {
    auto it = files.find(name);
    if (it == files.end()) return {};
    return Name(reinterpret_cast<const char *>(raw.data()) + it->second.offset, it->second.bytes);
}

Name trim(Name line) {
    while (!line.empty() && (line.front() == ' ' || line.front() == '\t')) line.remove_prefix(1);
    while (!line.empty() && (line.back() == ' ' || line.back() == '\t' || line.back() == '\r'))
        line.remove_suffix(1);
    return line;
}

// Read only literal working directories and a single executable. There is
// no shell, environment expansion, pipe, redirection or command invocation.
std::string launcher(const Members &files) {
    std::string target;
    auto &first = phone.args.front();
    if (starts(first,"/")) target = path(first);
    else for (auto prefix : {"usr/bin/","usr/games/"}) {
        if (files.count(prefix + first)) { target = prefix + first; break; }
    }
    auto program = member(phone.tar,files,target);
    if (starts(program,"\177ELF")) return target;
    if (!starts(program,"#!/bin/sh\n") || program.size() > 4096) return {};
    program.remove_prefix(10);
    target.clear();
    while (!program.empty()) {
        auto end = program.find_first_of("\n;");
        auto line = trim(program.substr(0,end));
        program.remove_prefix(end == Name::npos ? program.size() : end + 1);
        if (line.empty() || line.front() == '#' || line == "exit 0") continue;
        if (starts(line,"cd /") && target.empty()) {
            phone.cwd = std::string(line.substr(4));
            if (!pathOk(phone.cwd)) return {};
            continue;
        }
        if (starts(line,"exec ")) line.remove_prefix(5);
        if (!target.empty() || (!starts(line,"./") && !starts(line,"/")) ||
            line.find_first_not_of("abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789_+-./") != Name::npos)
            return {};
        target = path(line);
        if (target.empty()) return {};
    }
    return target;
}

// Treat the common cp -rf /opt/<app>/cfg/* /home/user/.<app>/ as
// immutable defaults. Never execute package maintainer scripts.
bool defaults(Members &files, Name script) {
    if (!starts(phone.cwd,"opt/") || phone.cwd.find('/',4) != std::string::npos) return true;
    auto prefix = phone.cwd + "/cfg/";
    auto home = "home/user/." + phone.cwd.substr(4) + "/";
    auto line = "\ncp -rf /" + prefix + "* /" + home + "\n";
    if (script.find(line) == Name::npos) return true;
    for (auto it = files.lower_bound(prefix); it != files.end() && starts(it->first,prefix); ++it) {
        auto name = home + it->first.substr(prefix.size());
        if (!pathOk(name) || files.size() >= MaxFiles || !files.emplace(name,it->second).second)
            return false;
    }
    return true;
}
}

bool package(const char *file, const char *arguments) {
    auto &g = *guest;
    Name args(arguments);
    if (args.empty() || args.size() > TextLimit) return false;
    g.identity = crc32(0,reinterpret_cast<const uint8_t *>(arguments),args.size());
    while (!args.empty()) {
        auto end = args.find('\n');
        Name arg = args.substr(0,end);
        if (phone.args.size() >= 32 || arg.empty() || arg.size() > 1024) return false;
        for (unsigned char c : arg) if (c < 32 || c == 127) return false;
        phone.args.emplace_back(arg);
        args.remove_prefix(end == Name::npos ? args.size() : end + 1);
    }
    phone.cwd = "home/user";
    Bytes control;
    {
        std::unique_ptr<FILE,int(*)(FILE*)> in(std::fopen(file,"rb"),fclose);
        if (!in || std::fseek(in.get(),0,SEEK_END)) return false;
        long length = std::ftell(in.get());
        if (length <= 0 || length > 32 * MiB || std::fseek(in.get(),0,SEEK_SET)) return false;
        std::string data(length,'\0');
        if (std::fread(data.data(),1,data.size(),in.get()) != data.size() || !deb(data,control)) return false;
        g.identity = crc32(g.identity,reinterpret_cast<const uint8_t *>(data.data()),data.size());
    }
    Members info;
    if (!parseTar(control,info) || !parseTar(phone.tar,g.directory)) return false;
    std::string fields = "\n" + std::string(member(control,info,"control")) + "\n";
    if (fields.find("\nArchitecture: armel\n") == Name::npos &&
            fields.find("\nArchitecture: all\n") == Name::npos) return false;
    auto entry = launcher(g.directory);
    if (!g.directory.count(entry) || !defaults(g.directory,member(control,info,"postinst"))) {
        g.error = "Expected a direct ARM program or a simple handset launcher";
        return false;
    }
    g.paths = {"",entry};
    g.directory.at(entry).index = 1;
    for (auto &item : g.directory) {
        if (item.first == entry) continue;
        item.second.index = g.paths.size();
        g.paths.push_back(item.first);
    }
    // Existing GamePark file operations need a seekable read-only stream.
    g.pack.reset(fmemopen(phone.tar.data(),phone.tar.size(),"rb"));
    g.ram.reset(static_cast<uint8_t *>(std::calloc(RamEnd,1)));
    return g.pack && g.ram && image(g.content(1)) && g.mount();
}
}
