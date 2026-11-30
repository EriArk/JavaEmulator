# SPDX-License-Identifier: GPL-3.0-only
"""Serve byte-at-a-time guest reads from the current immutable host file."""

import struct


def install(host, emu, image, routine):
    symbol = "s3eFileGetChar"
    if symbol not in image["names"]:
        return
    index = image["names"].index(symbol)
    code = routine.read_bytes()
    base = 0x40000000
    window = base + 4096
    desc = base + len(code)
    fallback = host.TRAPS + index * 4
    uc = emu.uc
    uc.mem_map(base, 4096)
    uc.mem_write(base, code + struct.pack("<5I", 0xFFFFFFFF, window, 0, 0, fallback))
    for offset, name_index in image["binds"]:
        if name_index == index:
            uc.mem_write(host.IMAGE + offset, struct.pack("<I", base))
    original = emu.handlers[symbol]
    active = None

    class WindowFile:
        def __init__(self, file, data, mapped):
            self.file = file
            self.data = data
            self.mapped = mapped

        def length(self):
            return len(self.data)

        def tell(self):
            return struct.unpack("<I", uc.mem_read(desc + 8, 4))[0]

        def seek(self, offset, whence):
            pos = (0, self.tell(), self.length())[whence] + offset
            if pos < 0 or pos > 0xFFFFFFFF:
                raise ValueError("Invalid guest file position")
            uc.mem_write(desc + 8, struct.pack("<I", pos))

        def read(self, count):
            start = self.tell()
            result = self.data[start : start + count]
            self.seek(start + len(result), 0)
            return result

        def close(self):
            nonlocal active
            uc.mem_write(desc, struct.pack("<4I", 0xFFFFFFFF, window, 0, 0))
            uc.mem_unmap(window, self.mapped)
            self.file.close()
            active = None

    def get_char(g):
        nonlocal active
        handle = g.reg(0)
        f = host.files.get(handle)
        if active is None and isinstance(f, host.HostFile) and f.f.mode == "rb":
            pos, size = f.tell(), f.length()
            # Larger streams retain the original streaming implementation.
            if 0 < size < host.IMAGE - window:
                f.seek(0, 0)
                data = f.read(size)
                mapped = (len(data) + 4095) & ~4095
                uc.mem_map(window, mapped)
                uc.mem_write(window, data)
                uc.mem_protect(window, mapped, 1)
                uc.mem_write(desc, struct.pack("<4I", handle, window, pos, len(data)))
                active = WindowFile(f, data, mapped)
                host.files[handle] = active
                byte = active.read(1)
                return byte[0] if byte else 0xFFFFFFFF
        return (yield from original(g))

    emu.handlers[symbol] = get_char
