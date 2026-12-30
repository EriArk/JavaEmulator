// SPDX-License-Identifier: GPL-3.0-only
// The Spitz uses the PXA interpreter. It cannot execute Palm 68k instructions.
// Keep Frond's inactive PACE chunk in a whole-machine checkpoint without UAE.
#include "NetworkSimulation.h"
#include "native_boundary.h"
#include "net/WifiRouter.h"
#include "pace.h"
#include "pace_patch.h"
#include <algorithm>
#include <array>
#include <stdexcept>

extern "C" const char abyssme_zaurus_portable_v1[] = "Zaurus Spitz interpreter";

// The upstream monitor can query the Palm UI. Spitz has no Palm UI task.
std::string NativeBoundary::InspectUiApp(SoC&) {
    return R"({"available":false,"reason":"unsupported-profile"})";
}

namespace {
[[noreturn]] void unsupported() {
    throw std::runtime_error("Palm execution is unavailable on the SL-C3000");
}

// Frond 0.21.0, core/src/uarm/uarm/pace.cpp, paceDoSaveLoad.
// Reject an active Palm context instead of silently resetting it.
template<class Archive>
bool inactive(Archive &io, uint32_t version) {
    std::array<uint32_t, 16> registers{};
    uint32_t pc = 0, state = 0, opcode = 0;
    uint16_t flags = 0;
    bool privileged = false;
    io.DoBuffer32(registers.data(), registers.size()).Do32(pc).Do16(flags).Do32(state);
    io.Do(typename Archive::BoolPack() << privileged);
    if (version) io.Do32(opcode);
    return !pc && !state && !flags && !privileged && !opcode &&
           std::all_of(registers.begin(), registers.end(), [](uint32_t r) { return !r; });
}
} // namespace

template<class T>
void paceSave(T &state, bool hooks) {
    if (hooks) unsupported();
    auto *chunk = state.GetChunk(ChunkType::pace, 1);
    if (!chunk) throw std::runtime_error("Cannot allocate Zaurus checkpoint");
    SaveChunkHelper io(*chunk);
    inactive(io, 1);
}

template<class T>
void paceLoad(T &loader) {
    uint32_t version;
    auto *chunk = loader.GetChunkOrFail(ChunkType::pace, 1, "pace", version);
    if (!chunk) return;
    LoadChunkHelper io(*chunk);
    if (!inactive(io, version)) loader.NotifyError();
}

template void paceSave(Savestate<ChunkType>&, bool);
template void paceSave(SavestateProbe<ChunkType>&, bool);
template void paceLoad(SavestateLoader<ChunkType>&);

PacePatch *createPacePatch() { return new PacePatch{}; }
void pacePatchInit(PacePatch *, uint32_t, void *, size_t) { unsupported(); }
bool pacePatchInitTg50(PacePatch *, uint32_t, const void *, void *, size_t) { unsupported(); }
bool pacePatchOriginalTg50EntryForDiagnostic(PacePatch *, uint32_t, const void *, void *, size_t) {
    return false;
}
void paceInit(ArmMem *, ArmMmu *) {}
void paceInit(ArmMem *, ArmMpu *) {}
void paceSetPriviledged(bool) { unsupported(); }
void paceSetStatePtr(uint32_t) { unsupported(); }
void paceSetDreg(uint8_t, uint32_t) { unsupported(); }
void paceSetPC(uint32_t) { unsupported(); }
uint32_t paceGetStatePtr() { return 0; }
uint32_t paceGetPC() { return 0; }
uint16_t paceGetLastOpcode() { return 0; }
uint8_t paceGetFsr() { return 0; }
PaceDebugState paceDebugState() { return {}; }
bool paceLoad68kState() { unsupported(); }
bool paceSave68kState() { unsupported(); }
bool paceRestoreFaultedInstruction() { unsupported(); }
void paceGetMemeryFault(uint32_t *, bool *, uint_fast8_t *) { unsupported(); }
uint16_t paceReadTrapWord() { unsupported(); }
paceStatus paceExecute() { unsupported(); }

// No virtual router, Palm NetLib or host sockets in this adapter.
struct HostNetwork::Impl {};
HostNetwork::HostNetwork() = default;
HostNetwork::~HostNetwork() = default;
NetworkSimulation::NetworkSimulation() = default;
NetworkSimulation::~NetworkSimulation() = default;
const char *NetworkSimulation::GetModeName() const { return "disabled"; }
bool NetworkSimulation::SetMode(const std::string &name) { return name == "disabled"; }
void NetworkSimulation::Reset() { mode = disabled; opens = 0; sockets = {}; }
bool NetworkSimulation::Handle(ArmCpu *, uint16_t) { unsupported(); }
void NetworkSimulation::Load(SavestateLoader<ChunkType> &loader) {
    Reset();
    if (!loader.HasChunk(ChunkType::networkSimulation)) return;
    uint32_t version;
    auto *chunk = loader.GetChunkOrFail(ChunkType::networkSimulation, 1, "network", version);
    if (!chunk) return;
    LoadChunkHelper io(*chunk);
    Transfer(io, version);
    if (mode != disabled || opens ||
        std::any_of(sockets.begin(), sockets.end(), [](const Socket &s) {
            return s.used || s.connected || s.size;
        })) loader.NotifyError();
    Reset();
}

namespace frondNet {
struct WifiRouter::Impl {};
WifiRouter::WifiRouter() = default;
WifiRouter::~WifiRouter() = default;
bool WifiRouter::Valid() const { return false; }
void WifiRouter::Input(const uint8_t *, size_t, uint64_t) {}
void WifiRouter::Poll(uint64_t) {}
bool WifiRouter::Receive(std::vector<uint8_t> &) { return false; }
} // namespace frondNet
