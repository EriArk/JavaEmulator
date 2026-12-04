// SPDX-License-Identifier: GPL-3.0-only
// Firebird host for a single calculator. stdin carries commands; stdout carries RGB565 frames.
#include "core/debug.h"
#include "core/emu.h"
#include "core/flash.h"
#include "core/keypad.h"
#include "core/lcd.h"
#include "core/usblink_queue.h"
#include <algorithm>
#include <chrono>
#include <cstdio>
#include <deque>
#include <cstring>
#include <fcntl.h>
#include <unistd.h>
#include <sys/file.h>

static FILE *display;
static bool paused, freshFrame, transferring, resumeFromState;
static int speed = 100;
static std::string pending, serialLine;
using Clock = std::chrono::steady_clock;
static auto sendAt = Clock::time_point::max();
// Android can deliver both edges of a quick tap between guest keypad scans.
struct InputEdge { int key, down; float x, y; };
static std::deque<InputEdge> inputEdges;
static int ticksUntilEdge;
static void tickInput() {
    if (ticksUntilEdge > 0) { --ticksUntilEdge; return; }
    if (inputEdges.empty()) return;
    InputEdge edge = inputEdges.front();
    inputEdges.pop_front();
    if (edge.down && edge.key != 9 && (cpu_events & EVENT_SLEEP)) {
        keypad_on_pressed();
        inputEdges.push_front(edge);
        ticksUntilEdge = 20;
        return;
    }
    if (edge.key >= 0) keypad_set_key(edge.key / KEYPAD_COLS, edge.key % KEYPAD_COLS, edge.down);
    else touchpad_set_state(edge.x, edge.y, edge.down != 0, edge.down == 2);
    ticksUntilEdge = 2;
}
static const char document[] = "/Game.tns";

extern "C" void abyss_lcd_frame() { freshFrame = true; }

static void transfer(int progress, void *which) {
    if (progress != 100 && progress >= 0) return;
    transferring = false;
    if (which && progress == 100 && flash_save_changes()) {
        if (FILE *file = fopen("installed", "wb")) fclose(file);
    }
    fprintf(stderr, "Transfer %s %d\n", which ? "document" : "OS", progress);
}

static void saveState() {
    if (flash_save_changes() && emu_suspend("session.tmp"))
        rename("session.tmp", "session.gz");
}

static void command(const std::string &line) {
    int key, down, percent;
    float x, y;
    if (sscanf(line.c_str(), "key %d %d", &key, &down) == 2 && key >= 0 && key < KEYPAD_ROWS * KEYPAD_COLS)
        inputEdges.push_back({key, down, 0, 0});
    else if (sscanf(line.c_str(), "pad %f %f %d", &x, &y, &down) == 3)
        inputEdges.push_back({-1, down, x, y});
    else if (sscanf(line.c_str(), "speed %d", &percent) == 1)
        speed = std::max(25, std::min(400, percent));
    else if (line == "pause") {
        if (!paused) flash_save_changes();
        paused = true;
    } else if (line == "resume") paused = false;
    else if (line == "save") saveState();
    else if (line == "quit") exiting = true;
    else if (!transferring && (line == "resend" || (line == "game" && access("installed", F_OK) != 0))) {
        transferring = true;
        usblink_queue_put_file("game.tns", document, transfer, (void *)document);
    } else if (!transferring && line == "os") {
        transferring = true;
        usblink_queue_send_os("system.tcc2", transfer, nullptr);
    }
}

void gui_do_stuff(bool) {
    do {
        char input[512];
        ssize_t n = read(STDIN_FILENO, input, sizeof(input));
        if (n == 0) exiting = true;
        if (n > 0) {
            pending.append(input, n);
            size_t end;
            while ((end = pending.find('\n')) != std::string::npos) {
                command(pending.substr(0, end));
                pending.erase(0, end + 1);
            }
        }
        if (paused && !exiting) usleep(15000);
    } while (paused && !exiting);
    if (resumeFromState) {
        if (cpu_events & EVENT_SLEEP) keypad_on_pressed();
        resumeFromState = false;
    }
    tickInput();
    if (Clock::now() >= sendAt) {
        sendAt = Clock::time_point::max();
        command("game");
    }
    static auto last = std::chrono::steady_clock::time_point{};
    auto now = std::chrono::steady_clock::now();
    if (freshFrame && now - last >= std::chrono::milliseconds(20)) {
        static uint16_t pixels[320 * 240];
        freshFrame = false;
        lcd_cx_draw_frame(pixels);
        if (fwrite(pixels, sizeof(pixels), 1, display) != 1) exiting = true;
        last = now;
    }
}

void do_stuff(int) {}
void gui_debug_printf(const char *fmt, ...) { va_list a; va_start(a,fmt); vfprintf(stderr,fmt,a); va_end(a); }
void gui_debug_vprintf(const char *fmt,va_list a) { vfprintf(stderr,fmt,a); }
void gui_status_printf(const char *fmt, ...) { va_list a; va_start(a,fmt); vfprintf(stderr,fmt,a); va_end(a); fputc('\n',stderr); }
void gui_perror(const char *s) { perror(s); }
void gui_debugger_entered_or_left(bool) {}
void gui_debugger_request_input(debug_input_cb) { exiting = true; }
void gui_putchar(char c) {
    fputc(c,stderr);
    if (c == '\n') {
        if (serialLine.find("EchoUDPListenerThread") != std::string::npos)
            sendAt = Clock::now() + std::chrono::seconds(4);
        serialLine.clear();
    } else if (serialLine.size() < 256) serialLine += c;
}
int gui_getchar() { return -1; }
void gui_set_busy(bool) {}
void gui_show_speed(double) {}
void gui_usblink_changed(bool) {}
void throttle_timer_off() {}
void throttle_timer_on() {}
void throttle_timer_wait(unsigned int us) { usleep(us * 100 / speed); }

int main() {
    int lock = open("runtime.lock", O_CREAT | O_RDWR, 0600);
    if (lock < 0 || flock(lock, LOCK_EX) != 0) return 2;
    display = fdopen(dup(STDOUT_FILENO), "wb");
    if (!display || dup2(STDERR_FILENO, STDOUT_FILENO) < 0) return 2;
    setvbuf(display, nullptr, _IONBF, 0);
    fcntl(STDIN_FILENO, F_SETFL, O_NONBLOCK);
    path_boot1 = "boot.rom";
    path_flash = "flash.img";
    const char *state = access("session.gz", R_OK) == 0 ? "session.gz" : nullptr;
    if (!emu_start(0, 0, state)) return 1;
    if (state) {
        resumeFromState = true;
        sendAt = Clock::now() + std::chrono::seconds(8);
    }
    emu_loop(false);
    saveState();
    emu_cleanup();
    return 0;
}
