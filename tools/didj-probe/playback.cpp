// SPDX-License-Identifier: GPL-3.0-only
// Exercise the portable guest audio calls and the actual host PCM packet writer.
// Include the host to drive its private clock and output without opening EGL.
#include "../../engines/didj/native/host.cpp"
#include "vfs.h"
#include <cassert>
#include <string>

#ifdef NDEBUG
#error This probe needs assertions
#endif

void hle_register_audio(Emu &);
void brio_post_button(uint32_t, uint32_t) { std::abort(); }

constexpr gaddr listener = HEAP_BASE + 128;
constexpr gaddr notify = HEAP_BASE + 192;
static uint32_t completion;
static unsigned packets, failures;

// Observe the queue boundary without starting a firmware pthread.
void brio_deliver(Emu &e, gaddr fn, gaddr obj, gaddr msg) {
    assert(fn == notify && obj == listener && !completion);
    assert(e.r32(msg + 4) == 0x10000401 && e.r32(msg + 12) == 42);
    completion = e.r32(msg + 8);
}

static void checkPacket(Emu &e, const char *label, int16_t expected) {
    // Force the host's 4096-frame cap independently of CPU scheduling.
    audioTime = Clock::now() - std::chrono::milliseconds(100);
    std::rewind(channel);
    host_keepalive(e);
    assert(!e.exited);
    std::array<int16_t, 8192> pcm{};
    assert(std::ftell(channel) == 5 + sizeof(pcm));
    std::rewind(channel);
    uint32_t size;
    assert(std::fgetc(channel) == 'A');
    assert(std::fread(&size, sizeof(size), 1, channel) == 1 && size == sizeof(pcm));
    assert(std::fread(pcm.data(), size, 1, channel) == 1);
    auto wrong = pcm.size() - std::count(pcm.begin(), pcm.end(), expected);
    if (wrong) {
        std::fprintf(stderr, "%s: %zu mismatched samples, first %d, expected %d\n",
                     label, wrong, pcm.front(), expected);
        failures++;
    }
    packets++;
}

int main(int argc, char **argv) {
    assert(argc == 2);
    int input[2];
    assert(pipe(input) == 0 && dup2(input[0], STDIN_FILENO) == STDIN_FILENO);
    channel = std::tmpfile();
    assert(channel);
    Emu e;
    assert(e.init() && audio_init());
    Loader loader(e);
    g_ld = &loader;
    hle_register_audio(e);
    g_vfs.mounts.push_back({"/Cart", argv[1]});
    g_vfs.overlay = std::string(argv[1]) + "/userdata";
    const std::string path = "/Cart/track.wav";
    constexpr gaddr name = HEAP_BASE, chars = name + 32;
    e.w32(name, chars);
    e.w32(chars - 12, path.size());
    e.wstr(chars, path);
    e.w32(listener, listener + 16);
    e.w32(listener + 16 + 8, notify);

    auto audio = [&](const char *method) {
        const std::string symbol = std::string("_ZN8LeapFrog4Brio9CAudioMPI") + method;
        assert(e.hleTable.at(symbol));
        return e.addThunk(symbol);
    };
    auto start = audio("10StartAudioERKN4Glib7ustringEhhaPKNS0_14IEventListenerEmm");
    auto stop = audio("9StopAudioEmh");
    auto playing = audio("14IsAudioPlayingEm");
    auto pause = audio("10PauseAudioEm");
    auto resume = audio("11ResumeAudioEm");
    auto play = [&]() {
        auto id = e.call(start, {0, name, 100, 0, 0, listener, 42, 1});
        assert(id && id != UINT32_MAX && e.call(playing, {0, id}) == 1);
        return id;
    };

    auto id = play();
    checkPacket(e, "play", 4096);
    e.call(pause, {0, id});
    checkPacket(e, "pause", 0);
    e.call(resume, {0, id});
    checkPacket(e, "resume", -2048);
    e.call(stop, {0, id, 1});
    assert(e.call(playing, {0, id}) == 0);
    checkPacket(e, "suppressed stop before pump", 0);
    audio_pump(e);
    assert(!completion);
    checkPacket(e, "after pump", 0);

    id = play();
    e.call(stop, {0, id, 0});
    checkPacket(e, "stop with notification", 0);
    audio_pump(e);
    audio_pump(e);
    assert(completion == id);

    auto movie = audio_play_file(e, path);
    assert(movie);
    checkPacket(e, "movie", 4096);
    audio_stop_id(movie);
    auto replacement = audio_play_file(e, path);
    assert(replacement && replacement != movie);
    checkPacket(e, "movie restart before pump", 4096);
    audio_pump(e);
    checkPacket(e, "replacement after pump", -2048);
    audio_stop_id(replacement);
    checkPacket(e, "movie stop before pump", 0);
    audio_pump(e);
    assert(!e.exited);
    std::fclose(channel);
    close(input[0]);
    close(input[1]);
    std::printf("Didj PCM: %u packets, %u failures\n", packets, failures);
    return failures ? 1 : 0;
}
