# SPDX-License-Identifier: GPL-3.0-only
"""Private stdio transport between the guest process and the Android game screen."""
import os
import sys
import threading
import time
from pathlib import Path

from pointer import Pointer
from trace_s3e import trace


class Player(Pointer):
    def __init__(self, stream):
        super().__init__()
        self.stream = stream
        self.sound = None
        self.closed = False
        self.paused = True
        self.clock_ns = 0
        self.anchor = time.monotonic_ns()
        self.speed = 100
        self.reported_audio = False
        self.condition = threading.Condition()
        threading.Thread(target=self.read_commands, daemon=True).start()

    def clock_at(self, now):
        return self.clock_ns if self.paused else self.clock_ns + (now - self.anchor) * self.speed // 100

    def elapsed_ms(self):
        with self.condition:
            return self.clock_at(time.monotonic_ns()) // 1_000_000

    def read_commands(self):
        try:
            for line in sys.stdin:
                fields = line.split()
                if not fields:
                    continue
                if fields[0] in ("pause", "resume", "speed"):
                    with self.condition:
                        now = time.monotonic_ns()
                        self.clock_ns = self.clock_at(now)
                        self.anchor = now
                        if fields[0] == "speed":
                            self.speed = max(1, int(fields[1]))
                        else:
                            self.paused = fields[0] == "pause"
                        self.condition.notify_all()
                elif fields[0] in ("down", "move", "up"):
                    self.events.put((fields[0], int(fields[1]), int(fields[2])))
                elif fields[0] == "quit":
                    break
        finally:
            with self.condition:
                self.closed = True
                self.condition.notify_all()

    def present(self, number, pixels):
        with self.condition:
            if self.paused and not self.closed:
                if self.sound:
                    self.sound.lib.audio_suspend(1)
                self.condition.wait_for(lambda: self.closed or not self.paused)
                if self.sound:
                    self.sound.lib.audio_suspend(0)
        if self.closed:
            self.emu.uc.emu_stop()
        else:
            if self.sound and not self.reported_audio and number % 30 == 0:
                peak = self.sound.lib.audio_peak()
                if peak:
                    print("Audio mixer active, peak:", peak, file=sys.stderr)
                    self.reported_audio = True
            self.stream.write(pixels)
            self.stream.flush()

    def install(self, host, emu):
        super().install(host, emu)
        self.emu = emu
        emu.handlers["s3eDeviceCheckQuitRequest"] = lambda guest: int(self.closed)


if __name__ == "__main__":
    # Keep diagnostic text (including output from the external host) off the frame pipe.
    frames = os.fdopen(os.dup(1), "wb")
    os.dup2(2, 1)
    base = Path(__file__).parent
    package, saves, width, height = sys.argv[1:]
    ok = trace(Path(package), base / "emu_boot.py", sys.maxsize, sys.maxsize, None,
               audio_lib=base / "audio.so", size=(int(width), int(height)),
               getc_bridge=base / "getc.bin", save_dir=Path(saves), player=Player(frames))
    sys.exit(0 if ok else 1)
