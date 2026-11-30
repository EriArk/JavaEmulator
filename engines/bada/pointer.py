# SPDX-License-Identifier: GPL-3.0-only
import queue
import struct


class Pointer:
    def __init__(self):
        self.events = queue.Queue()
        self.contact = (False, 0, 0)

    def install(self, host, emu):
        event = emu.malloc(16)
        last_frame = -1

        def update(g):
            nonlocal last_frame
            if last_frame == g.frames:
                return 0
            try:
                kind, x, y = self.events.get_nowait()
            except queue.Empty:
                return 0
            last_frame = g.frames
            pressed = kind != "up"
            self.contact = pressed, x, y
            motion = kind == "move"
            pair = host.callbacks.get(("s3ePointerRegister", int(motion)))
            if pair and pair[0]:
                payload = (
                    struct.pack("<ii", x, y)
                    if motion
                    else struct.pack("<iiii", 0, pressed, x, y)
                )
                g.uc.mem_write(event, payload)
                yield (pair[0], (event, pair[1]))
            return 0

        device_yield = emu.handlers["s3eDeviceYield"]

        def pump(g):
            device_yield(g)
            return (yield from update(g))

        emu.handlers["s3eDeviceYield"] = pump
        emu.handlers["s3ePointerUpdate"] = update
        emu.handlers["s3ePointerGetX"] = lambda g: self.contact[1]
        emu.handlers["s3ePointerGetY"] = lambda g: self.contact[2]
        emu.handlers["s3ePointerGetState"] = lambda g: int(self.contact[0])
