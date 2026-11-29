"""Build a small original SGS save regression fixture. Pass the output filename."""
from pathlib import Path
import struct
import sys

# PUSHC pointer, PUSHC count, CALLS GetUserNV/PutUserNV.
def transfer(function):
    return [5, 1, 5, 1, 0x92, function]

start = transfer(0x93) + transfer(0x94) + [0x86]
# ZSETC variable 1 to 42, then persist that word.
key = [0x75, 1, 42] + transfer(0x94) + [0x86]
code = struct.pack('<' + 'H' * (len(start) + len(key)), *start, *key)
header = bytearray(128)
header[0] = 4
header[10:18] = b'NV probe'
struct.pack_into('<I', header, 28, 128)
struct.pack_into('<I', header, 40, 128 + len(start) * 2)
a = len(header) + len(code)
variables = struct.pack('<HHI', 1, 1, 0) * 2
data = struct.pack('<II', 0, 17)
end = a + len(variables) + len(data)
struct.pack_into('<4I', header, 72, a, a + len(variables), end, end)
for offset in (108, 120):
    struct.pack_into('<I', header, offset, end)
Path(sys.argv[1]).write_bytes(header + code + variables + data)
