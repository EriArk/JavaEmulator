// SPDX-License-Identifier: GPL-3.0-only
#pragma once
#include "guest.h"
#include "nokia_linux.h"

namespace nokia {
using namespace gph;
constexpr U Panel = Vram;
constexpr U Scratch = Input + 4096;
constexpr U Keys = Input + 256;
constexpr U InitReturn = Gate + (MaxSymbols + 2) * 8;
constexpr U TextLimit = 4096;
struct Core {
    U r[16], flags, fp[32], fpscr;
    U main, argc, argv;
};
struct Phone {
    Bytes tar;
    std::string cwd;
    std::vector<std::string> args;
    std::vector<Block> code;
    bool paused = false;
    uint64_t presented = 0;
};
extern Phone phone;
extern Core core;
std::string path(Name raw);
bool package(const char *file, const char *arguments);
bool image(const Bytes &elf);
void armFault(const char *message, U pc, U opcode);
bool vfp(U op);
U invoke(Name name, const U *args);
U cpp(Name name, const U *args);
U media(Name name, const U *args);
U mixer(Name name, const U *args);
void mix(int16_t *pcm);
void releaseInputs();
}
