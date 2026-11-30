# SPDX-License-Identifier: GPL-3.0-only
"""Reusable ARM guest allocations for the diagnostic host's S3E memory services."""

from collections import defaultdict


def install(emu, sizes):
    freed = defaultdict(list)
    capacities = {}

    def allocate(n):
        cap = (max(1, n) + 15) & ~15
        addr = freed[cap].pop() if freed[cap] else emu.malloc(cap)
        sizes[addr] = n
        capacities[addr] = cap
        return addr

    def release(addr):
        if addr in capacities:
            freed[capacities.pop(addr)].append(addr)
            sizes.pop(addr, None)

    def resize(guest):
        addr, size = guest.args(2)
        if not addr:
            return allocate(size)
        if size <= capacities.get(addr, 0):
            sizes[addr] = size
            return addr
        new = allocate(size)
        length = min(sizes.get(addr, 0), size)
        if length:
            guest.uc.mem_write(new, bytes(guest.uc.mem_read(addr, length)))
        release(addr)
        return new

    emu.handlers["s3eMallocBase"] = lambda g: allocate(g.reg(0))
    emu.handlers["s3eReallocBase"] = resize
    emu.handlers["s3eFreeBase"] = lambda g: release(g.reg(0))
    return allocate
