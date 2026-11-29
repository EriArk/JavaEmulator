// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include <algorithm>
#include <cstdint>
#include <stdexcept>
#include <string>
#include <strings.h>
#include <vector>

namespace psion {
// Give the EPOC window server its documented WINDOWMODE setting in the
// session's private ROM buffer. Keep the imported firmware byte-for-byte intact.
inline void configureGray16(std::vector<uint8_t>& rom) {
    const auto invalid = [] { throw std::runtime_error(
        "Cannot configure 16 greys on this ROM. Choose Series 5mx with firmware defaults."); };
    const auto word = [&](size_t at) -> uint32_t {
        if (at > rom.size() || rom.size()-at < 4) invalid();
        return rom[at] | (uint32_t(rom[at+1])<<8) | (uint32_t(rom[at+2])<<16) | (uint32_t(rom[at+3])<<24);
    };
    const uint32_t base = word(0x8c);
    const auto offset = [&](uint32_t address) -> size_t {
        if (address < base || address-base >= rom.size()) invalid();
        return address-base;
    };
    const size_t roots = offset(word(0x94));
    if (!word(roots)) invalid();
    size_t directory = offset(word(roots+8));
    size_t entry = 0;
    for (const std::string name : {"System", "Data", "Wsini.ini"}) {
        const size_t bytes = word(directory);
        size_t pos = directory+4;
        if (bytes > rom.size()-pos) invalid();
        const size_t end = pos+bytes;
        entry = 0;
        while (end-pos >= 10) {
            const size_t len = rom[pos+9], stride = (10+len+3)&~size_t(3);
            if (stride > end-pos) invalid();
            if (len == name.size() && !strncasecmp(reinterpret_cast<const char*>(&rom[pos+10]),name.data(),len)) {
                if (bool(rom[pos+8]&0x10) != (name!="Wsini.ini")) invalid();
                entry = pos;
                break;
            }
            pos += stride;
        }
        if (!entry) invalid();
        directory = offset(word(entry+4));
    }
    size_t len = word(entry);
    if (len > rom.size()-directory) invalid();
    const std::string original(reinterpret_cast<const char*>(rom.data()+directory),len);
    std::string config;
    for (size_t pos=0; pos<len;) {
        size_t end = original.find('\n',pos);
        size_t next = end == std::string::npos ? len : end+1;
        std::string line = original.substr(pos,next-pos);
        size_t key = line.find_first_not_of(" \t");
        const size_t stop = line.find_first_of(" \t\r\n",key);
        if (key==std::string::npos || line.substr(key,stop-key).size()!=10 ||
            strncasecmp(line.c_str()+key,"WINDOWMODE",10))
            config += line;
        pos = next;
    }
    if (!config.empty() && config.back()!='\n') config += "\r\n";
    config += "WINDOWMODE Gray16\r\n";
    if (config.size() > rom.size()) invalid();
    const size_t dest = (rom.size()-config.size()) & ~size_t(3);
    if (dest > UINT32_MAX-base || !std::all_of(rom.begin()+dest,rom.end(),[](uint8_t v){return v==0xff;})) invalid();
    std::copy(config.begin(),config.end(),rom.begin()+dest);
    for (unsigned i=0;i<4;++i) {
        rom[entry+i] = uint8_t(config.size()>>(8*i));
        rom[entry+4+i] = uint8_t((base+dest)>>(8*i));
    }
}
}
