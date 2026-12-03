// SPDX-License-Identifier: GPL-3.0-only
// Standalone SL-C3000 process. The host sends three little-endian int32 words
// per input event and reads the framebuffer and PCM packets used by NativePalm.
#include <algorithm>
#include <cerrno>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <fstream>
#include <poll.h>
#include <stdexcept>
#include <unistd.h>
#include <vector>
#include "MainLoop.h"
#include "MachineSession.h"
#include "storage/ZaurusCf.h"
#include <fcntl.h>
#include "audio_queue.h"
#include "cputil.h"
#include "soc_PXA.h"
#include "spitz_nand.h"

static FILE* channel;
static void send(char type, const void* data, uint32_t length) {
    if (fputc(type, channel) == EOF || fwrite(&length, 4, 1, channel) != 1 ||
        (length && fwrite(data, 1, length, channel) != length) || fflush(channel))
        throw std::runtime_error("Zaurus host disconnected");
}

static void run(const char* nandFile, const char* driveFile) {
    std::ifstream file(nandFile, std::ios::binary | std::ios::ate);
    if (!file || (file.tellg() != 16 + 1024 * 16 + spitzNandRawSize && file.tellg() != spitzNandRawSize))
        throw std::runtime_error("Choose an SL-C3000 NAND backup");
    std::vector<uint8_t> image(static_cast<size_t>(file.tellg())), nand;
    file.seekg(0);
    if (!file.read(reinterpret_cast<char*>(image.data()), image.size()))
        throw std::runtime_error("Could not read Zaurus NAND");
    if (image.size() == spitzNandRawSize) nand.swap(image);
    else if (!spitzImportDbk(image.data(), image.size(), nand))
        throw std::runtime_error("Invalid SL-C3000 NAND backup");
    std::vector<uint8_t> kernel;
    if (!spitzExtractKernel(nand.data(), nand.size(), kernel))
        throw std::runtime_error("No SL-C3000 kernel found");
    std::vector<uint8_t> prom(deviceProfile5(deviceTypeSpitz)->norSize, 0xff);
    namespace fs = std::filesystem;
    const fs::path folder = fs::absolute(driveFile).parent_path();
    fs::path session = folder / (folder.filename().string() + ".frond");
    frondSession::Contents state;
    const bool resume = frondMachine::sessionFile(folder, session);
    if (!resume) session = folder / (folder.filename().string() + ".frond");
    if (resume) {
        fs::path loaded;
        if (!frondSession::loadPath(session, state, loaded) ||
            state.deviceName != deviceProfile5(deviceTypeSpitz)->name ||
            state.ramSize != 64 * 1024 * 1024 || state.savestate.empty())
            throw std::runtime_error("Invalid SL-C3000 checkpoint");
        frondNative::microdriveGeneration() = frondNative::parseSessionMetadata(state.metadata).microdrive;
    }
    std::string identity;
    if (!frondNative::microdriveIdFor(folder,identity))
        throw std::runtime_error("Could not identify the Zaurus disk");
    cpuSetFastEngine(true);
    SocPXA soc(deviceTypeSpitz, 64 * 1024 * 1024, prom.data(), prom.size(),
               nand.data(), nand.size(), -1, 2, resume);
    if (resume) {
        bool attached = false;
        for (const auto& media : state.media) if (media.kind == frondMachine::kindNand)
            attached = frondNand::attachFile(soc.GetNand(), folder, media);
        auto ram = soc.GetMemoryData();
        if (!attached || state.memory.size() != ram.size)
            throw std::runtime_error("Zaurus checkpoint is missing its matching NAND or RAM");
        memcpy(ram.data, state.memory.data(), ram.size);
    }
    if (!soc.MountMicrodrive(driveFile, true, identity.c_str()))
        throw std::runtime_error("Could not open the Zaurus internal disk");
    frondNative::managedMicrodriveFolder() = folder;
    if (resume && !soc.Load(state.savestate.size(), state.savestate.data()))
        throw std::runtime_error("Could not restore Zaurus CPU state");
    if (!frondNative::settleMicrodrive(folder, soc, frondNative::microdriveGeneration(), true))
        throw std::runtime_error("Could not recover the Zaurus disk checkpoint");
    state = {};
    auto save = [&]() { return frondNative::saveMachine(session, soc, session, folder); };
    std::vector<uint32_t> samples(7350), pixels(640 * 480);
    auto* audio = audioQueueCreate(samples.size());
    soc.SetAudioQueue(audio);
    soc.SetPcmOutputEnabled(true);
    MainLoop loop(&soc);
    loop.SetFollowCoreClock(true);
    int32_t dimensions[]{640, 480};
    send('R', dimensions, sizeof(dimensions));
    bool paused = false;
    for (;;) {
        const auto now = timestampUsec();
        loop.Cycle(now, paused);
        if (!paused) {
            uint32_t first, last;
            if (const uint32_t* frame = soc.GetPendingFrame(first, last)) {
                for (int y = 0; y < 480; ++y) for (int x = 0; x < 640; ++x) {
                    const uint32_t p = frame[x * 480 + 479 - y];
                    pixels[y * 640 + x] = 0xff000000u | ((p & 255) << 16) | (p & 0xff00) | ((p >> 16) & 255);
                }
                send('F', pixels.data(), pixels.size() * 4);
                soc.ResetPendingFrame();
            }
            auto count = audioQueuePopChunk(audio, samples.data(), std::min(samples.size(), audioQueuePendingSamples(audio)));
            if (count) send('A', samples.data(), count * 4);
        }
        pollfd fd{STDIN_FILENO, POLLIN, 0};
        const int delay = paused ? -1 : std::max<int64_t>(0, loop.GetSuggestedDelayUsec(timestampUsec())) / 1000;
        int result = poll(&fd, 1, delay);
        if (result < 0 && errno == EINTR) continue;
        if (result < 0 || (fd.revents & (POLLERR | POLLHUP))) break;
        if (!(fd.revents & POLLIN)) continue;
        int32_t cmd[3];
        if (fread(cmd, sizeof(cmd), 1, stdin) != 1) break;
        switch (cmd[0]) {
            case 'T': if (cmd[1] < 0) soc.PenUp(); else soc.PenDown(479 - cmd[2], cmd[1]); break;
            case 'K': if (cmd[2]) soc.KeyDown(KeyId(cmd[1])); else soc.KeyUp(KeyId(cmd[1])); break;
            case 'P': paused = cmd[1]; if (paused) send('P', nullptr, 0); break;
            case 'V': soc.SetClockMultiplier(std::clamp(cmd[1], 10, 800), 100); break;
            case 'S': {
                const char* error = save() ? "" : "Could not save the Zaurus checkpoint";
                send('s', error, strlen(error));
                break;
            }
            case 'Q':
                if (!save()) throw std::runtime_error("Could not save the Zaurus checkpoint");
                send('X',nullptr,0);
                return;
        }
    }
    save();
}

int main(int argc, char** argv) {
    if (argc == 4 && std::string(argv[1]) == "--prepare") {
        try {
            frondStorage::Fd archive(open(argv[2],O_RDONLY | O_CLOEXEC));
            frondStorage::Fd output(open(argv[3],O_WRONLY | O_TRUNC | O_CLOEXEC));
            if (archive.fd < 0 || output.fd < 0) throw std::runtime_error("Cannot open Zaurus disk files");
            frondZaurusCf::Request request;
            request.hdd1Fd = archive.fd;
            frondZaurusCf::buildToFd(request,output.fd);
            return 0;
        } catch (const std::exception& e) { fprintf(stderr,"%s\n",e.what()); return 1; }
    }
    if (argc != 3) return 2;
    channel = fdopen(dup(STDOUT_FILENO), "wb");
    if (!channel || dup2(STDERR_FILENO, STDOUT_FILENO) < 0) return 1;
    setvbuf(stdin, nullptr, _IONBF, 0);
    try { run(argv[1], argv[2]); }
    catch (const std::exception& e) { send('E', e.what(), strlen(e.what())); return 1; }
    return 0;
}
