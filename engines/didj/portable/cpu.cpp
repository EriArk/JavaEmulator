// SPDX-License-Identifier: GPL-3.0-only
// One Didj process owns the interpreter. Guest threads switch at SVC boundaries.
#include "emu.h"
#include <cstdlib>
#include <cstring>

// Export this identity only from the standalone portable runner.
extern "C" const char abyssme_didj_portable_v1[] = "Didj SkyEmu";

namespace {
Emu *active;

void fault(uint32_t address) {
    LOG("Didj ARM fault at %08x (pc=%08x)\n", address, arm_registers()[15]);
    active->exited = true;
    active->exitCode = 139;
    arm_suspend();
}

uint32_t readBus(uint32_t address, unsigned size) {
    uint32_t value = 0;
    auto *p = active->g2h(address & ~(size - 1), size);
    if (p) std::memcpy(&value, p, size);
    else fault(address);
    return value;
}

void writeBus(uint32_t address, uint32_t value, unsigned size) {
    auto *p = active->g2h(address & ~(size - 1), size);
    if (p && address < THUNK_BASE) std::memcpy(p, &value, size);
    else fault(address);
}

bool service(uint32_t number, uint32_t *regs) {
    const bool thumb = regs[16] & 0x20;
    const uint32_t pc = regs[15] - (thumb ? 2 : 4);
    const uint32_t offset = pc - THUNK_BASE;
    if (number || (regs[16] & 31) != 0x10) {
        fault(pc);
    } else if (offset < THUNK_SIZE) {
        if (thumb || (offset & 7) || offset / 8 >= active->thunks.size()) fault(pc);
        else active->pendingThunk = int(offset / 8);
    } else {
        active->pendingThunk = -2; // Linux EABI, syscall number in r7
    }
    // Dispatch outside the CPU. A system call may switch threads or call the guest.
    arm_suspend();
    return true;
}
} // namespace

Emu::~Emu() {
    if (active == this) active = nullptr;
    for (auto &r : regions) std::free(r.host);
}

bool Emu::startCpu() {
    if (active) return false;
    active = this;
    arm_begin({readBus, writeBus, service}, 0, 0x10, STACK_BASE + STACK_SIZE);
    return true;
}

uint32_t Emu::reg(int r) { return arm_registers()[r]; }

void Emu::setReg(int r, uint32_t value) {
    if (r == 15) arm_jump(value);
    else arm_registers()[r] = value;
}

bool Emu::runCpu() {
    if (exited) return false;
    const uint32_t pc = reg(15);
    if (traceBlocks) blockRing[blockPos++ & 63] = pc;
    pendingThunk = -1;
    arm_jump(pc | ((arm_registers()[16] >> 5) & 1));
    // Bound broken guests that never reach a syscall or return gate.
    arm_step(128000000, false);
    if (!exited && pendingThunk == -1) {
        LOG("Didj guest stalled at %08x\n", reg(15));
        exited = true;
        exitCode = 124;
    }
    return !exited;
}

void Emu::restoreCpu(const ArmState &state) {
    if (!arm_restore(&state)) fault(state.reg[15]);
}
