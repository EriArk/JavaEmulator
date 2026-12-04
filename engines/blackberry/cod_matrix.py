# SPDX-License-Identifier: GPL-3.0-only
"""Recognize an unrolled float[16] product without assuming guest method names."""

import ctypes
import struct

WORDS = struct.Struct(">16i")
FLOATS = struct.Struct(">16f")


def index_code(index):
    if index < 2:
        return bytes((0x23 if index == 0 else 0x2c,))
    return bytes((0x24, index))


def product_code():
    # Three array locals hold the two inputs and the destination. Verify every
    # operand, index and operation, including the order of single-precision sums.
    code = bytearray()
    for row in range(4):
        for col in range(4):
            code.extend(b"\x44" + index_code(4 * row + col))
            for k in range(4):
                code.extend(b"\x42" + index_code(4 * row + k) + b"\xd7\xaf")
                code.extend(b"\x43" + index_code(4 * k + col) + b"\xd7\xaf\xd8\x04")
                if k:
                    code.extend(b"\xd8\x00")
            code.extend(b"\xd7\xb5")
    return bytes(code) + b"\x1f"


BODY = product_code()


def matrix_methods(module):
    result = {}
    for method in module.methods.values():
        start = method.entry
        if method.end - start != 12 + len(BODY):
            continue
        head = module.code[start:start + 12]
        if (head[:3] == b"\x0e\x40\x63" and head[4:7] == b"\x58\x41\x63"
                and head[8:10] == b"\x59\x67" and head[11] == 0x5a
                and module.code.startswith(BODY, start + 12)):
            result[start] = tuple(module.relocations.get(start + i, head[i]) for i in (3, 7, 10))
    return result


def multiply(arrays):
    left, right, out = arrays
    if not all(isinstance(a, list) and len(a) >= 16 for a in arrays) or out is left or out is right:
        return False
    a = FLOATS.unpack(WORDS.pack(*left[:16]))
    b = FLOATS.unpack(WORDS.pack(*right[:16]))
    values = []
    f32 = ctypes.c_float
    for row in range(0, 16, 4):
        for col in range(4):
            value = f32(a[row] * b[col]).value
            for k in (1, 2, 3):
                value = f32(value + f32(a[row+k] * b[col+4*k]).value).value
            values.append(value)
    out[:16] = WORDS.unpack(FLOATS.pack(*values))
    return True
