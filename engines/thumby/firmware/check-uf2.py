"""Check that the source-built RP2040 image fits below the original Thumby LittleFS."""
import struct
import sys
from pathlib import Path

data = Path(sys.argv[1]).read_bytes()
if not data or len(data) % 512:
    sys.exit("Incomplete UF2 image")
for index, offset in enumerate(range(0, len(data), 512)):
    header = struct.unpack_from("<8I", data, offset)
    expected = (0x0A324655, 0x9E5D5157, 0x2000, 0x10000000 + index * 256,
                256, index, len(data) // 512, 0xE48BFF56)
    if header != expected or data[offset + 508:offset + 512] != bytes.fromhex("306fb10a"):
        sys.exit(f"Unexpected RP2040 UF2 record {index}")
    if (index + 1) * 256 > 0xa0000:
        sys.exit("Firmware overlaps the game's filesystem")
