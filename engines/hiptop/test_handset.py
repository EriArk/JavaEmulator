# SPDX-License-Identifier: GPL-3.0-only
"""Regression checks for linked code without game or SDK files."""
import struct
import unittest
import zlib

from handset import Handset


def fixture(code):
    pool = [0]
    body = bytearray()
    # Entries: this class, Object, three local names, the guest method.
    def add(tag, data):
        pool.append(tag << 24 | (28 + len(body)))
        body.extend(data)
    add(1, bytes(8) + struct.pack("<HHH", 3, 2, 0x21) + bytes(14))
    pool.append(0x81000001)
    for text in (b"example/Counter", b"count", b"()I"):
        add(4, bytes(4) + text + b"\0")
    add(2, struct.pack("<I10H", 1, 9, 4, 5, 0, 1, 0, 0, 1, len(code), 0) + code)
    main = struct.pack("<7I", *pool) + body
    payload = zlib.compress(main)
    header = bytearray(256)
    struct.pack_into("<H", header, 252, len(pool))
    raw = header + payload
    struct.pack_into("<I", raw, 12, zlib.adler32(raw[16:]))
    info = dict(version="V1.d", sections={
        "MAIN": dict(codec="ZLIB", stored=len(payload), expanded=len(main)),
        "RSRC": dict(codec="NONE", stored=0, expanded=0),
    })
    listing = ("[Constant Pool]\n 2:SYS CLASS @000001 'java/lang/Object'\n"
               + ("MD5: " + "00 " * 16 + "\nSYS: " + "00 " * 16 + "\n"))
    return raw, info, listing


class HandsetTests(unittest.TestCase):
    def test_guest_method_is_read_from_main(self):
        # The listing contains only the host class symbol, no instructions.
        def translated(op):
            guest = Handset(*fixture(bytes((op, 0xac))))
            guest.translate()
            return guest.classes["example/Counter"].methods[0][5]
        self.assertEqual(translated(0x04), b"\x04\xac")
        self.assertEqual(translated(0x05), b"\x05\xac")

    def test_remap_branch_across_expanded_local(self):
        code = bytes.fromhex("a7 00 04 d0 ac")
        guest = Handset(*fixture(code))
        guest.translate()
        self.assertEqual(guest.classes["example/Counter"].methods[0][5], bytes.fromhex("a7 00 05 15 04 ac"))

    def test_reject_wrong_listing_and_damaged_payload(self):
        raw, info, listing = fixture(b"\xb1")
        with self.assertRaisesRegex(ValueError, "different handset"):
            Handset(raw, info, listing.replace("MD5: 00", "MD5: 01"))
        raw[-1] ^= 1
        with self.assertRaisesRegex(ValueError, "Adler-32"):
            Handset(raw, info, listing)


if __name__ == "__main__":
    unittest.main()
