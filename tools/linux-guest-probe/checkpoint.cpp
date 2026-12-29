// SPDX-License-Identifier: GPL-3.0-only
// Frond chunk serialization only. No device state or firmware is needed.
#include "NetworkSimulation.h"
#include "net/WifiRouter.h"
#include "pace.h"
#include <cassert>
#include <cstdio>
#include <stdexcept>

struct OfflineState {
    NetworkSimulation network;
    template<class T> void Save(T &archive) {
        paceSave(archive, false);
        network.Save(archive);
    }
    void Load(SavestateLoader<ChunkType> &loader) {
        paceLoad(loader);
        network.Load(loader);
    }
};

int main() {
    OfflineState source, restored;
    assert(source.network.SetMode("disabled") && !source.network.SetMode("internet"));
    assert(!frondNet::WifiRouter().Valid());
    Savestate<ChunkType> state;
    SavestateLoader<ChunkType> loader;
    assert(state.Save(source));
    assert(loader.Load(state.GetBuffer(), state.GetSize(), restored));
    assert(!loader.Load(state.GetBuffer(), state.GetSize() - 4, restored));
    for (auto type : {ChunkType::pace, ChunkType::networkSimulation}) {
        auto *chunk = state.GetChunk(type);
        assert(chunk);
        chunk->Reset();
        chunk->Put32(1); // version
        chunk->Put32(1); // active register or network mode
        assert(!loader.Load(state.GetBuffer(), state.GetSize(), restored));
        assert(state.Save(source));
        assert(loader.Load(state.GetBuffer(), state.GetSize(), restored));
    }
    try {
        paceExecute();
        assert(false);
    } catch (const std::runtime_error &) {}
    puts("Zaurus inactive chunks restored and incompatible state refused");
}
